#include <Adafruit_MPU6050.h>
#include <BluetoothSerial.h>
#include <HX711_ADC.h>
#include <Wire.h>
#include <Preferences.h>

/**
 * ChairAid Sentinel - Production Firmware (Block Transmission Mode)
 * 
 * Features:
 * 1. 3-Second Windowing: Collects 120 samples and sends as a JSON Block.
 * 2. Weight Calibration: Remote TARE and CALIBRATION via Bluetooth commands.
 * 3. Persistence: Saves calibration factors to ESP32 Flash memory.
 * 4. Panic Switch: Real-time emergency interrupt on Pin 4.
 */

// --- Pins ---
const int PANIC_BUTTON_PIN = 4;
const int HX711_DOUT = 18;
const int HX711_SCK = 19;

// --- Settings ---
const int SAMPLE_RATE_HZ = 40;
const int BLOCK_SIZE = 120; // 3 seconds of data
const int INTERVAL_MS = 1000 / SAMPLE_RATE_HZ;
const char* DEVICE_NAME = "ChairAid_Sentinel";

// --- Data Structure ---
struct DataPoint {
  float ax, ay, az;
  float gx, gy, gz;
  float weight;
};

// --- Buffers ---
DataPoint sampleBuffer[BLOCK_SIZE];
volatile int sampleIdx = 0;
volatile bool blockReady = false;

// --- Global Objects ---
BluetoothSerial SerialBT;
Adafruit_MPU6050 mpu;
HX711_ADC LoadCell(HX711_DOUT, HX711_SCK);
Preferences preferences;

// --- Panic Alert State ---
volatile bool panicTriggered = false;
unsigned long lastPanicTime = 0;
const unsigned long PANIC_DEBOUNCE_MS = 2000;

void IRAM_ATTR handlePanicInterrupt() {
    unsigned long now = millis();
    if (now - lastPanicTime > PANIC_DEBOUNCE_MS) {
        panicTriggered = true;
        lastPanicTime = now;
    }
}

// --- CORE 0: HIGH-PRECISION SENSOR ACQUISITION ---
void sensorLoop(void *pvParameters) {
    TickType_t xLastWakeTime = xTaskGetTickCount();
    const TickType_t xFrequency = pdMS_TO_TICKS(INTERVAL_MS);

    for (;;) {
        vTaskDelayUntil(&xLastWakeTime, xFrequency);

        LoadCell.update();
        
        sensors_event_t a, g, temp;
        if (mpu.getEvent(&a, &g, &temp)) {
            if (!blockReady) { // Don't overwrite if sending is slow
                sampleBuffer[sampleIdx] = {
                    a.acceleration.x, a.acceleration.y, a.acceleration.z,
                    g.gyro.x, g.gyro.y, g.gyro.z,
                    LoadCell.getData()
                };
                sampleIdx++;
                
                if (sampleIdx >= BLOCK_SIZE) {
                    blockReady = true;
                    // Reset index for next block AFTER sending core confirms
                }
            }
        }
    }
}

// --- COMMAND HANDLING (Core 1) ---
void processCommands() {
    if (SerialBT.available()) {
        String msg = SerialBT.readStringUntil('\n');
        msg.trim();
        
        if (msg == "TARE") {
            LoadCell.tareNoDelay();
            SerialBT.println("{\"type\":\"STATUS\",\"val\":\"TARED\"}");
            Serial.println("Command: TARE executed.");
        } 
        else if (msg.startsWith("CAL:")) {
            float knownWeight = msg.substring(4).toFloat(); 
            if (knownWeight > 0) {
                // Perform calibration calculation based on current readings
                LoadCell.refreshDataSet();
                float newFactor = LoadCell.getNewCalibration(knownWeight);
                LoadCell.setCalFactor(newFactor);
                
                // Store to Flash
                preferences.putFloat("calFactor", newFactor);
                
                SerialBT.printf("{\"type\":\"STATUS\",\"val\":\"CALIBRATED\",\"factor\":%.2f}\n", newFactor);
                Serial.printf("Command: CALIBRATED with factor %.2f\n", newFactor);
            }
        }
    }
}

// --- CORE 1: TRANSMISSION & LOGIC ---
void bluetoothLoop(void *pvParameters) {
    for (;;) {
        // 1. High-Priority Panic Alert
        if (panicTriggered) {
            if (SerialBT.connected()) {
                SerialBT.println("{\"type\":\"ALERT\",\"val\":\"PANIC_PRESSED\"}");
                Serial.println("ALERT: Panic Button Pressed!");
            }
            panicTriggered = false;
        }

        // 2. Command Processing
        processCommands();

        // 3. Block Data Transmission
        if (blockReady) {
            if (SerialBT.connected()) {
                // Send as single JSON line containing the array
                SerialBT.print("{\"type\":\"BLOCK\",\"data\":[");
                for (int i = 0; i < BLOCK_SIZE; i++) {
                    SerialBT.printf("{\"ax\":%.2f,\"ay\":%.2f,\"az\":%.2f,\"gx\":%.2f,\"gy\":%.2f,\"gz\":%.2f,\"w\":%.2f}",
                                    sampleBuffer[i].ax, sampleBuffer[i].ay, sampleBuffer[i].az,
                                    sampleBuffer[i].gx, sampleBuffer[i].gy, sampleBuffer[i].gz,
                                    sampleBuffer[i].weight);
                    if (i < BLOCK_SIZE - 1) SerialBT.print(",");
                }
                SerialBT.println("]}");
                Serial.println("Sent 3-second data block.");
            }
            // Release buffer for sensor task
            sampleIdx = 0;
            blockReady = false;
        }
        
        vTaskDelay(10 / portTICK_PERIOD_MS); 
    }
}

void setup() {
    Serial.begin(115200);
    
    // Setup Panic Switch
    pinMode(PANIC_BUTTON_PIN, INPUT_PULLUP);
    attachInterrupt(digitalPinToInterrupt(PANIC_BUTTON_PIN), handlePanicInterrupt, FALLING);

    // Initialise Persistence (Save Calibration)
    preferences.begin("chairaid", false);
    float savedFactor = preferences.getFloat("calFactor", 15.47);

    // Initialise Sensors
    Wire.begin(22, 21);
    if (mpu.begin()) {
        Serial.println("MPU6050 OK");
    }

    LoadCell.begin();
    LoadCell.start(2000, true);
    LoadCell.setCalFactor(savedFactor);
    Serial.println("HX711 OK");

    // Bluetooth
    SerialBT.begin(DEVICE_NAME);
    Serial.printf("Online as %s. Continuous mode disabled. Block mode active.\n", DEVICE_NAME);

    // FreeRTOS Tasks
    xTaskCreatePinnedToCore(sensorLoop, "SensorTask", 8192, NULL, 2, NULL, 0);
    xTaskCreatePinnedToCore(bluetoothLoop, "BTTask", 8192, NULL, 1, NULL, 1);
}

void loop() {
    vTaskDelay(1000 / portTICK_PERIOD_MS);
}

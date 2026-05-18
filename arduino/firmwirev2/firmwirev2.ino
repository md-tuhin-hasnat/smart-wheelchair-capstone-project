#include <Adafruit_MPU6050.h>
#include <BluetoothSerial.h>
#include <HX711_ADC.h>
#include <Wire.h>
#include <Preferences.h>

/**
 * ChairAid Sentinel - Production Firmware v2.1
 *
 * Architecture:
 *   - Core 0: High-precision sensor acquisition at 40Hz (FreeRTOS Task)
 *   - Core 1: Bluetooth transmission + command handling (FreeRTOS Task)
 *
 * Features:
 *   1. 3-Second windowing: Buffers 120 samples then sends a JSON block.
 *   2. Pin 4 button with dual function:
 *      - Single press: Emergency panic alert (sent over Bluetooth).
 *      - Double press: Toggle sensor data collection ON/OFF.
 *   3. Remote weight calibration from the mobile app (TARE / CAL:<grams>).
 *   4. Calibration factor persisted to ESP32 flash (survives reboot).
 *
 * Pin 4 Behavior:
 *   - Single press:  Sends PANIC_PRESSED alert over Bluetooth.
 *   - Double-press (two presses within 500ms): Toggles sensing ON/OFF.
 *   - Built-in LED indicates sensing state: ON = active, OFF = paused.
 *
 * Mobile App Bluetooth Protocol:
 *   ESP32 sends:
 *     BLOCK:<840 comma-separated floats>\n
 *     {"type":"ALERT","val":"PANIC_PRESSED"}
 *     {"type":"STATUS","val":"TARED"}
 *     {"type":"STATUS","val":"CALIBRATED","factor":XX.XX}
 *     {"type":"STATUS","val":"SENSING_STARTED"}
 *     {"type":"STATUS","val":"SENSING_STOPPED"}
 *
 *   App sends:
 *     TARE              -> zeros the scale
 *     CAL:<grams>       -> calibrates using the given known weight (e.g. CAL:200.0)
 *     START             -> start sensing (same as double-press ON)
 *     STOP              -> stop sensing (same as double-press OFF)
 *
 * Library Dependencies (install via Arduino Library Manager):
 *   - Adafruit MPU6050
 *   - HX711_ADC by Olav Kallhovd
 *   - BluetoothSerial (included in ESP32 Arduino Core)
 */

// ─── Pin Configuration ────────────────────────────────────────────────────────
const int BUTTON_PIN  = 4;
const int LED_PIN     = 2;          // Built-in LED on most ESP32 dev boards
const int HX711_DOUT  = 18;
const int HX711_SCK   = 19;
// I2C: SDA=21, SCL=22 (ESP32 defaults, set in Wire.begin)

// ─── Sampling Settings ────────────────────────────────────────────────────────
const int    SAMPLE_RATE_HZ = 40;           // 40 samples per second
const int    BLOCK_SIZE     = 120;          // 120 samples = 3 seconds per block
const int    INTERVAL_MS    = 1000 / SAMPLE_RATE_HZ; // 25 ms per sample
const char*  DEVICE_NAME    = "ChairAid_Sentinel";

// ─── Button Detection Settings ───────────────────────────────────────────────
const unsigned long DEBOUNCE_MS     = 50;    // Debounce window
const unsigned long DOUBLE_PRESS_MS = 500;   // Max gap between two presses

// ─── Data Structure ───────────────────────────────────────────────────────────
struct DataPoint {
    float ax, ay, az;  // Accelerometer (m/s²)
    float gx, gy, gz;  // Gyroscope (rad/s)
    float weight;       // Load Cell (grams)
};

// ─── Shared State ─────────────────────────────────────────────────────────────
DataPoint        sampleBuffer[BLOCK_SIZE];
volatile int     sampleIdx  = 0;
volatile bool    blockReady = false;
volatile bool    sensingActive = false; // Boot with sensing OFF by default

// ─── Global Objects ───────────────────────────────────────────────────────────
BluetoothSerial  SerialBT;
Adafruit_MPU6050 mpu;
HX711_ADC        LoadCell(HX711_DOUT, HX711_SCK);
Preferences      preferences;

// ─── Button Polling State ────────────────────────────────────────────────────
bool                   lastButtonState  = HIGH;
unsigned long          lastPressTime    = 0;
unsigned long          lastReleaseTime  = 0;
int                    pressCount       = 0;
bool                   panicTriggered   = false;
bool                   toggleRequested  = false;

// ─────────────────────────────────────────────────────────────────────────────
// CORE 0 TASK: Sensor Acquisition (40 Hz, drift-free with vTaskDelayUntil)
// ─────────────────────────────────────────────────────────────────────────────
void sensorLoop(void* pvParameters) {
    TickType_t       xLastWakeTime = xTaskGetTickCount();
    const TickType_t xFrequency    = pdMS_TO_TICKS(INTERVAL_MS);

    for (;;) {
        // Block this task until exactly INTERVAL_MS has elapsed.
        // This prevents sampling drift without burning CPU.
        vTaskDelayUntil(&xLastWakeTime, xFrequency);

        // Must call update() regularly for HX711_ADC non-blocking mode
        LoadCell.update();

        // Skip if sensing is paused or previous block hasn't been sent
        if (!sensingActive || blockReady) continue;

        sensors_event_t a, g, temp;
        if (mpu.getEvent(&a, &g, &temp)) {
            sampleBuffer[sampleIdx++] = {
                a.acceleration.x, a.acceleration.y, a.acceleration.z,
                g.gyro.x,         g.gyro.y,         g.gyro.z,
                LoadCell.getData()
            };

            if (sampleIdx >= BLOCK_SIZE) {
                blockReady = true; // Signal Core 1 to transmit
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// COMMAND PROCESSING: Handles TARE, CAL, START, STOP commands from the mobile app
// ─────────────────────────────────────────────────────────────────────────────
void processCommands() {
    if (!SerialBT.available()) return;

    String cmd = SerialBT.readStringUntil('\n');
    cmd.trim();

    if (cmd.equalsIgnoreCase("TARE")) {
        LoadCell.tareNoDelay();
        SerialBT.println("{\"type\":\"STATUS\",\"val\":\"TARED\"}");
        Serial.println("[CMD] TARE executed.");
    }
    else if (cmd.startsWith("CAL:")) {
        float knownWeight = cmd.substring(4).toFloat();
        if (knownWeight > 0.0f) {
            LoadCell.refreshDataSet();
            float newFactor = LoadCell.getNewCalibration(knownWeight);
            LoadCell.setCalFactor(newFactor);
            preferences.putFloat("calFactor", newFactor); // Save to flash

            SerialBT.printf("{\"type\":\"STATUS\",\"val\":\"CALIBRATED\",\"factor\":%.4f}\n", newFactor);
            Serial.printf("[CMD] Calibrated. Known=%.1fg, Factor=%.4f\n", knownWeight, newFactor);
        } else {
            SerialBT.println("{\"type\":\"STATUS\",\"val\":\"CAL_INVALID\"}");
        }
    }
    else if (cmd.equalsIgnoreCase("START")) {
        if (!sensingActive) {
            sensingActive = true;
            sampleIdx  = 0;
            blockReady = false;
            digitalWrite(LED_PIN, HIGH);
            SerialBT.println("{\"type\":\"STATUS\",\"val\":\"SENSING_STARTED\"}");
            Serial.println("[CMD] Sensing STARTED via BT command.");
        }
    }
    else if (cmd.equalsIgnoreCase("STOP")) {
        if (sensingActive) {
            sensingActive = false;
            sampleIdx  = 0;
            blockReady = false;
            digitalWrite(LED_PIN, LOW);
            SerialBT.println("{\"type\":\"STATUS\",\"val\":\"SENSING_STOPPED\"}");
            Serial.println("[CMD] Sensing STOPPED via BT command.");
        }
    }
    else {
        Serial.printf("[CMD] Unknown command: %s\n", cmd.c_str());
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CORE 1 TASK: Bluetooth Transmission + Command Handling + Toggle Processing
// ─────────────────────────────────────────────────────────────────────────────
void bluetoothLoop(void* pvParameters) {
    for (;;) {
        unsigned long now = millis();

        // ── Priority 0: Evaluate button press pattern (Robust Polling) ───────
        bool currentButtonState = digitalRead(BUTTON_PIN);

        // Detect button press (FALLING edge)
        if (currentButtonState == LOW && lastButtonState == HIGH) {
            // Check debounce (must be released for at least DEBOUNCE_MS)
            if (now - lastReleaseTime > DEBOUNCE_MS) {
                pressCount++;
                lastPressTime = now;
            }
        }
        
        // Detect button release (RISING edge)
        if (currentButtonState == HIGH && lastButtonState == LOW) {
            lastReleaseTime = now;
        }

        lastButtonState = currentButtonState;

        // Wait until the double-press window has expired before deciding.
        if (pressCount > 0 && (now - lastPressTime > DOUBLE_PRESS_MS)) {
            // Ensure the button is actually released before firing
            if (currentButtonState == HIGH) {
                if (pressCount >= 2) {
                    // Double press detected → toggle sensing
                    toggleRequested = true;
                } else {
                    // Single press confirmed → panic alert
                    panicTriggered = true;
                }
                pressCount = 0;  // Reset for next gesture
            }
        }

        // ── Priority 1a: Handle Panic Alert (single press) ───────────────────
        if (panicTriggered) {
            panicTriggered = false;
            SerialBT.println("{\"type\":\"ALERT\",\"val\":\"PANIC_PRESSED\"}");
            Serial.println("[ALERT] Panic button pressed! (single press)");
        }

        // ── Priority 1b: Handle Sensing Toggle (double press) ────────────────
        if (toggleRequested) {
            toggleRequested = false;
            sensingActive = !sensingActive;

            if (sensingActive) {
                // Starting: reset buffer for a clean start
                sampleIdx  = 0;
                blockReady = false;
                digitalWrite(LED_PIN, HIGH);
                SerialBT.println("{\"type\":\"STATUS\",\"val\":\"SENSING_STARTED\"}");
                Serial.println("[TOGGLE] Sensing STARTED (double-press).");
            } else {
                // Stopping: discard any partial block
                sampleIdx  = 0;
                blockReady = false;
                digitalWrite(LED_PIN, LOW);
                SerialBT.println("{\"type\":\"STATUS\",\"val\":\"SENSING_STOPPED\"}");
                Serial.println("[TOGGLE] Sensing STOPPED (double-press).");
            }
        }

        // ── Priority 2: Incoming Commands from App ────────────────────────────
        processCommands();

        // ── Priority 3: Block Data Transmission ──────────────────────────────
        if (blockReady) {
            if (SerialBT.connected()) {
                SerialBT.print("BLOCK:");
                for (int i = 0; i < BLOCK_SIZE; i++) {
                    SerialBT.printf("%.3f,%.3f,%.3f,%.4f,%.4f,%.4f,%.2f",
                        sampleBuffer[i].ax, sampleBuffer[i].ay, sampleBuffer[i].az,
                        sampleBuffer[i].gx, sampleBuffer[i].gy, sampleBuffer[i].gz,
                        sampleBuffer[i].weight);

                    if (i < BLOCK_SIZE - 1) SerialBT.print(",");

                    // Yield occasionally to watchdog
                    if (i % 30 == 29) vTaskDelay(5 / portTICK_PERIOD_MS);
                }
                SerialBT.print("\n");
                Serial.printf("[BT] Sent CSV block of %d samples.\n", BLOCK_SIZE);
            }

            // Reset for next block
            sampleIdx  = 0;
            blockReady = false;
        }

        vTaskDelay(10 / portTICK_PERIOD_MS);
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SETUP
// ─────────────────────────────────────────────────────────────────────────────
void setup() {
    Serial.begin(115200);
    Serial.println("\n[BOOT] ChairAid Sentinel Firmware v2.1 starting...");

    // 1. Setup Status LED & Button
    pinMode(LED_PIN, OUTPUT);
    digitalWrite(LED_PIN, LOW); // Start with sensing OFF
    pinMode(BUTTON_PIN, INPUT_PULLUP);
    Serial.println("[BOOT] Button ready on Pin 4.");

    // 2. Load saved calibration factor from flash
    preferences.begin("chairaid", false);
    float calFactor = preferences.getFloat("calFactor", 15.47f);
    Serial.printf("[BOOT] Loaded calibration factor: %.4f\n", calFactor);

    // 3. I2C + MPU6050
    Wire.begin(22, 21);
    if (!mpu.begin()) {
        Serial.println("[ERROR] MPU6050 not found! Check wiring.");
        while (1) vTaskDelay(100);
    }
    mpu.setAccelerometerRange(MPU6050_RANGE_8_G);
    mpu.setGyroRange(MPU6050_RANGE_500_DEG);
    mpu.setFilterBandwidth(MPU6050_BAND_21_HZ);
    Serial.println("[BOOT] MPU6050 OK.");

    // 4. HX711 Load Cell
    LoadCell.begin();
    LoadCell.start(2000, true);
    if (LoadCell.getTareTimeoutFlag()) {
        Serial.println("[WARN] HX711 tare timeout. Check wiring/power.");
    }
    LoadCell.setCalFactor(calFactor);
    Serial.println("[BOOT] HX711 OK.");

    // 5. Bluetooth Serial
    SerialBT.begin(DEVICE_NAME);
    Serial.printf("[BOOT] Bluetooth ready as '%s'.\n", DEVICE_NAME);

    // 6. Launch FreeRTOS tasks on separate cores
    xTaskCreatePinnedToCore(sensorLoop,    "SensorTask", 8192, NULL, 2, NULL, 0);
    xTaskCreatePinnedToCore(bluetoothLoop, "BTTask",     8192, NULL, 1, NULL, 1);

    Serial.printf("[BOOT] System online. Block size=%d samples, Rate=%dHz.\n",
                  BLOCK_SIZE, SAMPLE_RATE_HZ);
    Serial.println("[BOOT] Sensing is initially OFF. Double-press switch to start.");
}

// loop() is unused — all logic runs in FreeRTOS tasks
void loop() {
    vTaskDelay(pdMS_TO_TICKS(10000));
}

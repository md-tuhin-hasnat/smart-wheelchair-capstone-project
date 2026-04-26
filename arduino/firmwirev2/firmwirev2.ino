#include <Adafruit_MPU6050.h>
#include <BluetoothSerial.h>
#include <HX711_ADC.h>
#include <Wire.h>
#include <Preferences.h>

/**
 * ChairAid Sentinel - Production Firmware v2
 *
 * Architecture:
 *   - Core 0: High-precision sensor acquisition at 40Hz (FreeRTOS Task)
 *   - Core 1: Bluetooth transmission + command handling (FreeRTOS Task)
 *
 * Features:
 *   1. 3-Second windowing: Buffers 120 samples then sends a JSON block.
 *   2. Emergency panic switch on Pin 4 (hardware interrupt, always-ready).
 *   3. Remote weight calibration from the mobile app (TARE / CAL:<grams>).
 *   4. Calibration factor persisted to ESP32 flash (survives reboot).
 *
 * Mobile App Bluetooth Protocol:
 *   ESP32 sends:
 *     {"type":"BLOCK","data":[{"ax":X,"ay":Y,"az":Z,"gx":X,"gy":Y,"gz":Z,"w":X}, ...]}
 *     {"type":"ALERT","val":"PANIC_PRESSED"}
 *     {"type":"STATUS","val":"TARED"}
 *     {"type":"STATUS","val":"CALIBRATED","factor":XX.XX}
 *
 *   App sends:
 *     TARE              -> zeros the scale
 *     CAL:<grams>       -> calibrates using the given known weight (e.g. CAL:200.0)
 *
 * Library Dependencies (install via Arduino Library Manager):
 *   - Adafruit MPU6050
 *   - HX711_ADC by Olav Kallhovd
 *   - BluetoothSerial (included in ESP32 Arduino Core)
 */

// ─── Pin Configuration ────────────────────────────────────────────────────────
const int PANIC_BUTTON_PIN = 4;
const int HX711_DOUT       = 18;
const int HX711_SCK        = 19;
// I2C: SDA=21, SCL=22 (ESP32 defaults, set in Wire.begin)

// ─── Sampling Settings ────────────────────────────────────────────────────────
const int    SAMPLE_RATE_HZ = 40;           // 40 samples per second
const int    BLOCK_SIZE     = 120;          // 120 samples = 3 seconds per block
const int    INTERVAL_MS    = 1000 / SAMPLE_RATE_HZ; // 25 ms per sample
const char*  DEVICE_NAME    = "ChairAid_Sentinel";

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

// ─── Global Objects ───────────────────────────────────────────────────────────
BluetoothSerial  SerialBT;
Adafruit_MPU6050 mpu;
HX711_ADC        LoadCell(HX711_DOUT, HX711_SCK);
Preferences      preferences;

// ─── Panic Button State ───────────────────────────────────────────────────────
volatile bool         panicTriggered  = false;
volatile unsigned long lastPanicTime  = 0;
const unsigned long   PANIC_DEBOUNCE = 2000; // ms cooldown between alerts

/**
 * Hardware Interrupt Service Routine — called immediately when Pin 4 goes LOW.
 * IRAM_ATTR ensures the ISR runs from RAM, not flash (required for ESP32).
 */
void IRAM_ATTR handlePanicInterrupt() {
    unsigned long now = millis();
    if (now - lastPanicTime > PANIC_DEBOUNCE) {
        panicTriggered = true;
        lastPanicTime  = now;
    }
}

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

        // Skip if the previous block hasn't been transmitted yet
        if (blockReady) continue;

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
// COMMAND PROCESSING: Handles TARE and CAL commands from the mobile app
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
    else {
        Serial.printf("[CMD] Unknown command: %s\n", cmd.c_str());
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CORE 1 TASK: Bluetooth Transmission + Command Handling
// ─────────────────────────────────────────────────────────────────────────────
void bluetoothLoop(void* pvParameters) {
    for (;;) {
        // ── Priority 1: Emergency Panic Alert ────────────────────────────────
        if (panicTriggered) {
            SerialBT.println("{\"type\":\"ALERT\",\"val\":\"PANIC_PRESSED\"}");
            Serial.println("[ALERT] Panic button pressed!");
            panicTriggered = false;
        }

        // ── Priority 2: Incoming Commands from App ────────────────────────────
        processCommands();

        // ── Priority 3: Block Data Transmission ──────────────────────────────
        if (blockReady) {
            if (SerialBT.connected()) {
                // Compact flat CSV: BLOCK:<840 comma-separated floats>\n
                // Format per sample: ax,ay,az,gx,gy,gz,w (7 values × 120 samples)
                SerialBT.print("BLOCK:");
                for (int i = 0; i < BLOCK_SIZE; i++) {
                    SerialBT.printf("%.3f,%.3f,%.3f,%.4f,%.4f,%.4f,%.2f",
                        sampleBuffer[i].ax, sampleBuffer[i].ay, sampleBuffer[i].az,
                        sampleBuffer[i].gx, sampleBuffer[i].gy, sampleBuffer[i].gz,
                        sampleBuffer[i].weight);
                    if (i < BLOCK_SIZE - 1) SerialBT.print(",");

                    // Yield every 30 samples to feed the Bluetooth stack
                    if (i % 30 == 29) vTaskDelay(5 / portTICK_PERIOD_MS);
                }
                SerialBT.print("\n");
                Serial.printf("[BT] Sent CSV block of %d samples.\n", BLOCK_SIZE);
            }

            // Release buffer for sensor core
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
    Serial.println("\n[BOOT] ChairAid Sentinel Firmware v2 starting...");

    // 1. Emergency switch (hardware interrupt, FALLING = button pressed)
    pinMode(PANIC_BUTTON_PIN, INPUT_PULLUP);
    attachInterrupt(digitalPinToInterrupt(PANIC_BUTTON_PIN), handlePanicInterrupt, FALLING);
    Serial.println("[BOOT] Panic switch ready on Pin 4.");

    // 2. Load saved calibration factor from flash
    preferences.begin("chairaid", false);
    float calFactor = preferences.getFloat("calFactor", 15.47f);
    Serial.printf("[BOOT] Loaded calibration factor: %.4f\n", calFactor);

    // 3. I2C + MPU6050
    Wire.begin(22, 21); // SDA=21, SCL=22
    if (!mpu.begin()) {
        Serial.println("[ERROR] MPU6050 not found! Check wiring.");
        // Blink or halt — in production you may want a buzzer here
    } else {
        // Optional: configure range for wheelchair motion (~8g, ~500 deg/s)
        mpu.setAccelerometerRange(MPU6050_RANGE_8_G);
        mpu.setGyroRange(MPU6050_RANGE_500_DEG);
        mpu.setFilterBandwidth(MPU6050_BAND_21_HZ);
        Serial.println("[BOOT] MPU6050 OK.");
    }

    // 4. HX711 Load Cell
    LoadCell.begin();
    LoadCell.start(2000, true); // 2s stabilisation + auto-tare
    if (LoadCell.getTareTimeoutFlag()) {
        Serial.println("[WARN] HX711 tare timeout. Check wiring/power.");
    }
    LoadCell.setCalFactor(calFactor);
    Serial.println("[BOOT] HX711 OK.");

    // 5. Bluetooth Serial
    SerialBT.begin(DEVICE_NAME);
    Serial.printf("[BOOT] Bluetooth ready as '%s'.\n", DEVICE_NAME);

    // 6. Launch FreeRTOS tasks
    xTaskCreatePinnedToCore(sensorLoop,    "SensorTask", 8192, NULL, 2, NULL, 0);
    xTaskCreatePinnedToCore(bluetoothLoop, "BTTask",     8192, NULL, 1, NULL, 1);

    Serial.printf("[BOOT] System online. Block size=%d samples, Rate=%dHz.\n",
                  BLOCK_SIZE, SAMPLE_RATE_HZ);
}

// loop() is unused — all logic runs in FreeRTOS tasks
void loop() {
    vTaskDelay(pdMS_TO_TICKS(10000));
}

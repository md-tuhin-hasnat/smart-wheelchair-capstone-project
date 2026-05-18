package com.wheelguard.manager.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import com.wheelguard.manager.data.model.SensorData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BluetoothClassicManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "BluetoothClassicManager"
        // Standard SPP UUID
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val bluetoothAdapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    
    private val prefs = context.getSharedPreferences("wheelguard_prefs", Context.MODE_PRIVATE)
    private var bluetoothSocket: BluetoothSocket? = null
    private var listenJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _connectionState = MutableSharedFlow<Boolean>(replay = 1)
    val connectionState: SharedFlow<Boolean> = _connectionState.asSharedFlow()

    private val _sensorData = MutableSharedFlow<SensorData>(replay = 1, extraBufferCapacity = 64)
    val sensorData: SharedFlow<SensorData> = _sensorData.asSharedFlow()

    private val _panicAlerts = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val panicAlerts: SharedFlow<Boolean> = _panicAlerts.asSharedFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    /** Emits true when ESP32 starts sensing (double-press ON), false when stopped (double-press OFF) */
    private val _sensingToggle = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val sensingToggle: SharedFlow<Boolean> = _sensingToggle.asSharedFlow()

    private val _rawPayloads = MutableSharedFlow<String>(replay = 5, extraBufferCapacity = 10)
    val rawPayloads: SharedFlow<String> = _rawPayloads.asSharedFlow()

    init {
        scope.launch {
            _connectionState.emit(false)
        }
    }

    /**
     * Gets a list of previously paired (bonded) devices.
     */
    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothDevice> {
        val adapter = bluetoothAdapter ?: return emptyList()
        return adapter.bondedDevices?.toList() ?: emptyList()
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(deviceAddress: String) {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            Log.e(TAG, "Bluetooth not enabled or not available")
            return
        }

        scope.launch {
            disconnect() // Ensure previous connection is closed
            
            try {
                val device = adapter.getRemoteDevice(deviceAddress)
                // Use fallback reflection for better success rate on some devices if standard createRfcommSocketToServiceRecord fails
                bluetoothSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                
                // Cancel discovery because it otherwise slows down the connection.
                adapter.cancelDiscovery()
                
                bluetoothSocket?.connect()
                Log.d(TAG, "Connected to ${device.name} ($deviceAddress)")
                
                // Save successful connection for auto-reconnect
                prefs.edit().putString("LAST_CONNECTED_MAC", deviceAddress).apply()
                
                _connectionState.emit(true)
                
                startListening()
            } catch (e: Exception) {
                Log.e(TAG, "Connection failed", e)
                _connectionState.emit(false)
                disconnect()
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun reconnectLastDevice() {
        if (bluetoothSocket?.isConnected == true) return
        
        val lastMac = prefs.getString("LAST_CONNECTED_MAC", null)
        if (lastMac != null) {
            Log.d(TAG, "Auto-reconnecting to last known device: $lastMac")
            connectToDevice(lastMac)
        } else {
            Log.d(TAG, "No previous device MAC to auto-reconnect")
        }
    }

    private fun startListening() {
        val socket = bluetoothSocket ?: return
        
        listenJob = scope.launch {
            try {
                val inputStream = socket.inputStream
                val reader = BufferedReader(InputStreamReader(inputStream))
                
                Log.d(TAG, "Started listening to Bluetooth InputStream")
                
                while (isActive) {
                    // Block until a line is available
                    val line = reader.readLine()
                    if (line != null) {
                        _rawPayloads.tryEmit(line)
                        parsePayload(line)
                    } else {
                        throw IOException("InputStream reached end-of-file")
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Log.e(TAG, "Error reading from Bluetooth socket", e)
                }
            } finally {
                Log.d(TAG, "Listen job finished")
                _connectionState.emit(false)
                disconnect()
            }
        }
    }

    private fun parsePayload(line: String) {
        when {
            // ── Compact CSV Block: "BLOCK:<840 comma-separated floats>" ─────────
            line.startsWith("BLOCK:") -> parseCsvBlock(line.removePrefix("BLOCK:"))

            // ── JSON packets: ALERT, STATUS, DATA ────────────────────────────────
            line.startsWith("{") -> parseJsonPacket(line)

            else -> Log.d(TAG, "Unknown payload: ${line.take(80)}")
        }
    }

    /**
     * Parses the flat CSV block of 120 × 7 = 840 comma-separated floats.
     * Layout per sample (7 values): ax, ay, az, gx, gy, gz, weight
     */
    private fun parseCsvBlock(csv: String) {
        try {
            val parts = csv.split(",")
            val valuesPerSample = 7
            val expectedLength  = 120 * valuesPerSample // 840

            if (parts.size < expectedLength) {
                Log.e(TAG, "CSV block too short: got ${parts.size}, expected $expectedLength")
                return
            }

            for (i in 0 until 120) {
                val base = i * valuesPerSample
                val data = SensorData(
                    accX   = parts[base + 0].toFloat(),
                    accY   = parts[base + 1].toFloat(),
                    accZ   = parts[base + 2].toFloat(),
                    gyroX  = parts[base + 3].toFloat(),
                    gyroY  = parts[base + 4].toFloat(),
                    gyroZ  = parts[base + 5].toFloat(),
                    weight = parts[base + 6].toFloat()
                )
                _sensorData.tryEmit(data)
            }

            Log.d(TAG, "Parsed CSV block of 120 samples.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse CSV block", e)
        }
    }

    /**
     * Parses JSON-based packets (ALERT, STATUS, single DATA).
     */
    private fun parseJsonPacket(jsonString: String) {
        try {
            val json = JSONObject(jsonString)
            when (json.optString("type")) {
                "DATA" -> {
                    val data = SensorData(
                        gyroX     = json.optDouble("gx", 0.0).toFloat(),
                        gyroY     = json.optDouble("gy", 0.0).toFloat(),
                        gyroZ     = json.optDouble("gz", 0.0).toFloat(),
                        accX      = json.optDouble("ax", 0.0).toFloat(),
                        accY      = json.optDouble("ay", 0.0).toFloat(),
                        accZ      = json.optDouble("az", 0.0).toFloat(),
                        weight    = json.optDouble("w", 0.0).toFloat(),
                        heartRate = json.optInt("hr", 0),
                        spo2      = json.optInt("spo2", 0)
                    )
                    _sensorData.tryEmit(data)
                }
                "ALERT" -> {
                    if (json.optString("val") == "PANIC_PRESSED") {
                        Log.w(TAG, "PANIC BUTTON PRESSED via Bluetooth!")
                        _panicAlerts.tryEmit(true)
                    }
                }
                "STATUS" -> {
                    val status = json.optString("val")
                    val message = when (status) {
                        "TARED"           -> "✓ Scale zeroed (tared) successfully"
                        "CALIBRATED"      -> "✓ Calibrated! Factor: ${json.optString("factor")}"
                        "CAL_INVALID"     -> "⚠ Invalid weight entered for calibration"
                        "SENSING_STARTED" -> "▶ Sensor data collection started"
                        "SENSING_STOPPED" -> "⏹ Sensor data collection stopped"
                        else              -> "ESP32: $status"
                    }
                    // Emit sensing toggle events for the monitoring service
                    when (status) {
                        "SENSING_STARTED" -> _sensingToggle.tryEmit(true)
                        "SENSING_STOPPED" -> _sensingToggle.tryEmit(false)
                    }
                    Log.d(TAG, "ESP32 Status: $status")
                    _statusMessages.tryEmit(message)
                }
                else -> Log.d(TAG, "Unknown JSON type: $jsonString")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse JSON: ${jsonString.take(80)}", e)
        }
    }

    suspend fun sendCommand(command: String): Boolean {
        val socket = bluetoothSocket
        if (socket?.isConnected != true) {
            Log.e(TAG, "Cannot send command: Socket not connected")
            return false
        }
        
        return withContext(Dispatchers.IO) {
            try {
                val outputStream = socket.outputStream
                outputStream.write((command + "\n").toByteArray())
                outputStream.flush()
                Log.d(TAG, "Command sent: $command")
                true
            } catch (e: IOException) {
                Log.e(TAG, "Failed to send command", e)
                false
            }
        }
    }

    fun disconnect() {
        try {
            listenJob?.cancel()
            listenJob = null
            
            bluetoothSocket?.close()
            bluetoothSocket = null
            
            scope.launch {
                _connectionState.emit(false)
            }
            Log.d(TAG, "Disconnected")
        } catch (e: Exception) {
            Log.e(TAG, "Error while disconnecting", e)
        }
    }
}

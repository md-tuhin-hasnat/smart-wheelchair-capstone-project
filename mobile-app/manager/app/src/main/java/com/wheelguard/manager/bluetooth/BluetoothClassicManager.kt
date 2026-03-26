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

    private fun parsePayload(jsonString: String) {
        try {
            val json = JSONObject(jsonString)
            when (json.optString("type")) {
                "DATA" -> {
                    val data = SensorData(
                        gyroX = json.optDouble("gx", 0.0).toFloat(),
                        gyroY = json.optDouble("gy", 0.0).toFloat(),
                        gyroZ = json.optDouble("gz", 0.0).toFloat(),
                        accX = json.optDouble("ax", 0.0).toFloat(),
                        accY = json.optDouble("ay", 0.0).toFloat(),
                        accZ = json.optDouble("az", 0.0).toFloat(),
                        weight = json.optDouble("w", 0.0).toFloat(),
                        heartRate = json.optInt("hr", 0),
                        spo2 = json.optInt("spo2", 0)
                    )
                    _sensorData.tryEmit(data)
                }
                "ALERT" -> {
                    if (json.optString("val") == "PANIC_PRESSED") {
                        Log.w(TAG, "PANIC BUTTON PRESSED via Bluetooth!")
                        _panicAlerts.tryEmit(true)
                    }
                }
                else -> {
                    Log.d(TAG, "Unknown payload type: $jsonString")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse JSON: $jsonString", e)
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

package com.wheelguard.manager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wheelguard.manager.bluetooth.BluetoothClassicManager
import com.wheelguard.manager.data.model.SensorData
import com.wheelguard.manager.ml.FallDetectionModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

enum class LogCategory {
    BLOCK, ALERT, STATUS, UNKNOWN
}

data class DevLogEntry(
    val id: Long = System.currentTimeMillis(),
    val timestamp: String,
    val category: LogCategory,
    val title: String,
    val subtitle: String,
    val rawPayloadSize: Int
)

data class DevUiState(
    val payloads: List<DevLogEntry> = emptyList()
)

@HiltViewModel
class DevViewModel @Inject constructor(
    private val bluetoothManager: BluetoothClassicManager,
    private val fallDetectionModel: FallDetectionModel
) : ViewModel() {

    private val _uiState = MutableStateFlow(DevUiState())
    val uiState: StateFlow<DevUiState> = _uiState.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    init {
        fallDetectionModel.initialize()

        bluetoothManager.rawPayloads
            .onEach { raw ->
                val entry = parseRawPayload(raw)
                _uiState.update { currentState ->
                    val updatedList = listOf(entry) + currentState.payloads
                    currentState.copy(payloads = updatedList.take(20)) // Keep last 20 now that it's pretty
                }
            }
            .launchIn(viewModelScope)
    }

    private fun parseRawPayload(raw: String): DevLogEntry {
        val timeStr = timeFormat.format(Date())
        val size = raw.toByteArray().size

        if (raw.startsWith("BLOCK:")) {
            val unparsed = raw.removePrefix("BLOCK:")
            val parts = unparsed.split(",")
            val samplesCount = parts.size / 7
            
            var probabilityStr = "N/A"
            if (samplesCount == 120) {
                // Parse to List<SensorData> to feed into the model
                try {
                    val sensors = mutableListOf<SensorData>()
                    for (i in 0 until 120) {
                        val base = i * 7
                        sensors.add(
                            SensorData(
                                accX = parts[base].toFloat(),
                                accY = parts[base+1].toFloat(),
                                accZ = parts[base+2].toFloat(),
                                gyroX = parts[base+3].toFloat(),
                                gyroY = parts[base+4].toFloat(),
                                gyroZ = parts[base+5].toFloat(),
                                weight = parts[base+6].toFloat()
                            )
                        )
                    }
                    val prob = fallDetectionModel.getFallProbabilityForBlock(sensors)
                    probabilityStr = when {
                        prob == -100f -> "Error: Block < 120 samples"
                        prob == -200f -> "Error: Initializer failed -> ${fallDetectionModel.initializationError ?: "Unknown"}"
                        prob == -300f -> "Error: Size mismatched in window"
                        prob == -400f -> "Error: Exception inside inference"
                        prob > 0.7f -> "⚠️ FALL LIKELY (${String.format("%.2f%%", prob * 100)})"
                        else -> "✅ SAFE (${String.format("%.2f%%", prob * 100)})"
                    }
                } catch (e: Exception) {
                    probabilityStr = "Parse Error: ${e.message}"
                }
            }

            return DevLogEntry(
                timestamp = timeStr,
                category = LogCategory.BLOCK,
                title = "📦 SENSOR DATA BLOCK",
                subtitle = "Contains $samplesCount samples.\nModel Prediction: $probabilityStr",
                rawPayloadSize = size
            )
        }
        
        if (raw.startsWith("{")) {
            try {
                val json = JSONObject(raw)
                val type = json.optString("type")
                val value = json.optString("val")
                
                return when (type) {
                    "ALERT" -> DevLogEntry(
                        timestamp = timeStr,
                        category = LogCategory.ALERT,
                        title = "🚨 EMERGENCY ALERT",
                        subtitle = "Alert trigger: $value",
                        rawPayloadSize = size
                    )
                    "STATUS" -> {
                        val factor = json.optString("factor", "N/A")
                        DevLogEntry(
                            timestamp = timeStr,
                            category = LogCategory.STATUS,
                            title = "ℹ️ SYSTEM STATUS",
                            subtitle = "Status: $value | Factor: $factor",
                            rawPayloadSize = size
                        )
                    }
                    else -> DevLogEntry(
                        timestamp = timeStr,
                        category = LogCategory.UNKNOWN,
                        title = "❔ JSON PACKET",
                        subtitle = "Type: $type | Raw: ${raw.take(50)}...",
                        rawPayloadSize = size
                    )
                }
            } catch (e: Exception) {
                // Return fallback unknown
            }
        }

        return DevLogEntry(
            timestamp = timeStr,
            category = LogCategory.UNKNOWN,
            title = "❔ UNKNOWN OR CORRUPT",
            subtitle = raw.take(60) + if (raw.length > 60) "..." else "",
            rawPayloadSize = size
        )
    }
}

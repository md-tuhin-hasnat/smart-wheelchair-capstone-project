package com.wheelguard.manager.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wheelguard.manager.bluetooth.BluetoothClassicManager
import com.wheelguard.manager.data.model.SensorData
import com.wheelguard.manager.service.MonitoringService
import com.wheelguard.manager.service.ServiceStateTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class DashboardUiState(
    val sensorData: SensorData = SensorData(),
    val sensorHistory: List<SensorData> = emptyList(),
    val isConnected: Boolean = false,
    val isMonitoring: Boolean = false,
    val statusMessage: String? = null   // One-shot snackbar message
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    application: Application,
    private val bluetoothManager: BluetoothClassicManager,
    private val serviceStateTracker: ServiceStateTracker
) : AndroidViewModel(application) {

    companion object {
        private const val MAX_HISTORY_SIZE = 120
    }

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        bluetoothManager.connectionState
            .onEach { state ->
                _uiState.update { it.copy(isConnected = state) }
            }
            .launchIn(viewModelScope)

        bluetoothManager.sensorData
            .onEach { data ->
                _uiState.update { prevState ->
                    val newHistory = (prevState.sensorHistory + data).takeLast(MAX_HISTORY_SIZE)
                    prevState.copy(
                        sensorData = data,
                        sensorHistory = newHistory
                    )
                }
            }
            .launchIn(viewModelScope)

        // Show a snackbar when the ESP32 confirms TARE or CALIBRATE
        bluetoothManager.statusMessages
            .onEach { message ->
                _uiState.update { it.copy(statusMessage = message) }
            }
            .launchIn(viewModelScope)

        serviceStateTracker.isMonitoringActive
            .onEach { isActive ->
                _uiState.update { it.copy(isMonitoring = isActive) }
            }
            .launchIn(viewModelScope)
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun startMonitoring() {
        MonitoringService.startService(getApplication())
    }

    fun stopMonitoring() {
        MonitoringService.stopService(getApplication())
    }

    fun tare() {
        bluetoothManager.sendCommand("TARE")
    }

    fun calibrate(weightGrams: Float) {
        bluetoothManager.sendCommand("CAL:$weightGrams")
    }
}

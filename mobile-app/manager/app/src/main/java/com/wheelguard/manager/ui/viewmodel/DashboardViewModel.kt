package com.wheelguard.manager.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wheelguard.manager.bluetooth.BluetoothClassicManager
import com.wheelguard.manager.data.model.SensorData
import com.wheelguard.manager.service.MonitoringService
import com.wheelguard.manager.service.ServiceStateTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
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

        // Start/stop monitoring when ESP32 toggle button (double-press) fires
        bluetoothManager.sensingToggle
            .onEach { sensingActive ->
                if (sensingActive) {
                    MonitoringService.startService(getApplication())
                } else {
                    MonitoringService.stopService(getApplication())
                }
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

    fun reconnectBluetooth() {
        bluetoothManager.reconnectLastDevice()
        _uiState.update { it.copy(statusMessage = "Connecting to last device…") }
    }

    fun tare() {
        viewModelScope.launch {
            val sent = bluetoothManager.sendCommand("TARE")
            if (!sent) {
                _uiState.update { it.copy(statusMessage = "⚠ Not connected — connect to device first") }
            }
        }
    }

    fun calibrate(weightGrams: Float) {
        viewModelScope.launch {
            val sent = bluetoothManager.sendCommand("CAL:$weightGrams")
            if (!sent) {
                _uiState.update { it.copy(statusMessage = "⚠ Not connected — connect to device first") }
            }
        }
    }
}

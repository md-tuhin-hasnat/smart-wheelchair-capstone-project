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
    val isConnected: Boolean = false,
    val isMonitoring: Boolean = false
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    application: Application,
    private val bluetoothManager: BluetoothClassicManager,
    private val serviceStateTracker: ServiceStateTracker
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        // Observe Classic BT connection state
        bluetoothManager.connectionState
            .onEach { state ->
                _uiState.update { it.copy(isConnected = state) }
            }
            .launchIn(viewModelScope)

        // Observe sensor data
        bluetoothManager.sensorData
            .onEach { data ->
                _uiState.update { it.copy(sensorData = data) }
            }
            .launchIn(viewModelScope)

        // Observe monitoring state from the tracker
        serviceStateTracker.isMonitoringActive
            .onEach { isActive ->
                _uiState.update { it.copy(isMonitoring = isActive) }
            }
            .launchIn(viewModelScope)
    }

    fun startMonitoring() {
        MonitoringService.startService(getApplication())
    }

    fun stopMonitoring() {
        MonitoringService.stopService(getApplication())
    }
}

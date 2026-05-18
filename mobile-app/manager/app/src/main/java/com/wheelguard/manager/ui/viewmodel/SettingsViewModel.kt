package com.wheelguard.manager.ui.viewmodel

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wheelguard.manager.bluetooth.BluetoothClassicManager
import com.wheelguard.manager.data.repository.ThemePreferences
import com.wheelguard.manager.data.repository.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val isConnected: Boolean = false,
    val pairedDevices: List<BluetoothDevice> = emptyList(),
    val connectedDeviceName: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val statusMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val bluetoothManager: BluetoothClassicManager,
    private val themePrefs: ThemePreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        bluetoothManager.connectionState
            .onEach { state ->
                _uiState.update { it.copy(isConnected = state) }
                if (!state) {
                    _uiState.update { it.copy(connectedDeviceName = "") }
                }
            }
            .launchIn(viewModelScope)

        themePrefs.themeMode
            .onEach { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
            .launchIn(viewModelScope)

        bluetoothManager.statusMessages
            .onEach { message ->
                _uiState.update { it.copy(statusMessage = message) }
            }
            .launchIn(viewModelScope)
            
        fetchPairedDevices()
    }

    fun fetchPairedDevices() {
        val devices = bluetoothManager.getPairedDevices()
        _uiState.update { it.copy(pairedDevices = devices) }
    }

    @SuppressLint("MissingPermission")
    fun connectDevice(device: BluetoothDevice) {
        _uiState.update { it.copy(connectedDeviceName = device.name ?: device.address) }
        bluetoothManager.connectToDevice(device.address)
    }

    fun disconnect() {
        bluetoothManager.disconnect()
        _uiState.update { it.copy(connectedDeviceName = "") }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch {
            themePrefs.setThemeMode(mode)
        }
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
        if (weightGrams <= 0f) {
            _uiState.update { it.copy(statusMessage = "⚠ Enter a valid weight greater than 0") }
            return
        }
        viewModelScope.launch {
            val sent = bluetoothManager.sendCommand("CAL:$weightGrams")
            if (!sent) {
                _uiState.update { it.copy(statusMessage = "⚠ Not connected — connect to device first") }
            }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}

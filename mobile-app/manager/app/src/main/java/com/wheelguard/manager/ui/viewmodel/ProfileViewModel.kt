package com.wheelguard.manager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wheelguard.manager.data.model.PatientProfile
import com.wheelguard.manager.data.repository.PatientRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val profile: PatientProfile = PatientProfile(),
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val patientRepository: PatientRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _uiEvent = MutableSharedFlow<UiEvent>(replay = 0)
    val uiEvent: SharedFlow<UiEvent> = _uiEvent.asSharedFlow()

    sealed class UiEvent {
        data object SaveSuccess : UiEvent()
        data class SaveError(val message: String) : UiEvent()
    }

    init {
        // Load existing profile
        patientRepository.profileStream
            .onEach { profile ->
                if (profile != null) {
                    _uiState.update { it.copy(profile = profile) }
                }
            }
            .launchIn(viewModelScope)
    }

    fun updateProfile(profile: PatientProfile) {
        _uiState.update { it.copy(profile = profile) }
    }

    fun saveProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                patientRepository.saveProfile(_uiState.value.profile)
                _uiState.update { it.copy(isSaving = false, saveSuccess = true) }
                _uiEvent.emit(UiEvent.SaveSuccess)
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _uiEvent.emit(UiEvent.SaveError(e.message ?: "Failed to save"))
            }
        }
    }
}

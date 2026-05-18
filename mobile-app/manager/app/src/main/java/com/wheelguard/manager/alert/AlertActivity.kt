package com.wheelguard.manager.alert

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.*
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.wheelguard.manager.data.local.AppDatabase
import com.wheelguard.manager.data.model.PatientProfile
import com.wheelguard.manager.ui.theme.ChairAidTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@AndroidEntryPoint
class AlertActivity : ComponentActivity() {

    @Inject lateinit var database: AppDatabase

    private val _countdownSeconds = MutableStateFlow(20)
    val countdownSeconds = _countdownSeconds.asStateFlow()

    private val _patientProfile = MutableStateFlow(PatientProfile())
    val patientProfile = _patientProfile.asStateFlow()

    private val _currentLocation = MutableStateFlow<Location?>(null)
    val currentLocation = _currentLocation.asStateFlow()

    private val _alertType = MutableStateFlow("FALL_DETECTED")
    val alertType = _alertType.asStateFlow()

    private val _alertDismissed = MutableStateFlow(false)

    private var countdownJob: Job? = null
    private var vibrator: Vibrator? = null
    private var mediaPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show over lock screen
        setupLockScreenFlags()

        enableEdgeToEdge()

        // Get alert type from intent
        intent?.getStringExtra("alert_type")?.let { type ->
            _alertType.update { type }
        }

        // Load profile and location
        lifecycleScope.launch {
            loadPatientProfile()
            fetchLocation()
            startCountdown()
        }

        // Start alarm sound & vibration
        startAlarm()

        setContent {
            ChairAidTheme {
                AlertScreen(
                    countdownSeconds = countdownSeconds,
                    patientProfile = patientProfile,
                    currentLocation = currentLocation,
                    alertType = alertType,
                    onDismiss = { dismissAlert() },
                    onCallNow = { callEmergencyNow() }
                )
            }
        }
    }

    private fun setupLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)

            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private suspend fun loadPatientProfile() {
        withContext(Dispatchers.IO) {
            database.patientProfileDao().getProfileSync()?.let { profile ->
                _patientProfile.update { profile }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) return

        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
            val cancellationToken = CancellationTokenSource()

            val location = fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                cancellationToken.token
            ).await()

            if (location != null) {
                _currentLocation.update { location }
            } else {
                // Fallback to last known location
                val lastLocation = fusedLocationClient.lastLocation.await()
                _currentLocation.update { lastLocation }
            }
        } catch (e: Exception) {
            // Silently fail — location is best-effort
        }
    }

    private fun startCountdown() {
        countdownJob = lifecycleScope.launch {
            for (i in 20 downTo 0) {
                if (_alertDismissed.value) return@launch
                _countdownSeconds.update { i }
                if (i == 0) {
                    // Countdown expired — trigger emergency actions
                    executeEmergencyActions()
                    return@launch
                }
                delay(1000)
            }
        }
    }

    private fun dismissAlert() {
        _alertDismissed.update { true }
        countdownJob?.cancel()
        stopAlarm()
        finish()
    }

    private fun callEmergencyNow() {
        countdownJob?.cancel()
        stopAlarm()
        executeEmergencyActions()
    }

    private fun executeEmergencyActions() {
        val profile = _patientProfile.value
        val location = _currentLocation.value

        val locationUrl = if (location != null) {
            EmergencyActions.getLocationUrl(location.latitude, location.longitude)
        } else {
            "Location unavailable"
        }

        val alertTypeText = when (_alertType.value) {
            "FALL_DETECTED" -> "Fall detected"
            "PANIC_ALERT" -> "Panic button activated"
            "LOW_HEART_RATE" -> "Low heart rate detected"
            "HIGH_HEART_RATE" -> "High heart rate detected"
            "LOW_SPO2" -> "Low SpO2 detected"
            else -> "Emergency alert"
        }

        val message = EmergencyActions.buildEmergencyMessage(
            patientName = profile.fullName,
            medicalConditions = profile.medicalConditions,
            address = profile.address,
            alertType = alertTypeText,
            locationUrl = locationUrl
        )

        // Send SMS to emergency contact
        if (profile.emergencyPhone.isNotBlank()) {
            EmergencyActions.sendEmergencySms(this, profile.emergencyPhone, message)
        }

        // Also send to secondary contact if available
        if (profile.secondaryEmergencyPhone.isNotBlank()) {
            EmergencyActions.sendEmergencySms(this, profile.secondaryEmergencyPhone, message)
        }

        // Call primary emergency contact
        if (profile.emergencyPhone.isNotBlank()) {
            EmergencyActions.makeEmergencyCall(this, profile.emergencyPhone)
        }

        finish()
    }

    private fun startAlarm() {
        // Vibration pattern: vibrate 1s, pause 0.5s, repeat
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 1000, 500, 1000, 500, 1000)
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))

        // Play custom alert.mp3 from assets, looping until stopped
        try {
            val afd = assets.openFd("alert.mp3")
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            // Silently handle — alert still has vibration
        }
    }

    private fun stopAlarm() {
        vibrator?.cancel()
        vibrator = null

        mediaPlayer?.let {
            if (it.isPlaying) it.stop()
            it.release()
        }
        mediaPlayer = null
    }

    override fun onDestroy() {
        super.onDestroy()
        countdownJob?.cancel()
        stopAlarm()
    }

    // Prevent back button from dismissing alert
    @Deprecated("Deprecated in API 33")
    override fun onBackPressed() {
        // Block back button during emergency
    }
}

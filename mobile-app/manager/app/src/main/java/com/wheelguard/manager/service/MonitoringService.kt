package com.wheelguard.manager.service

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.wheelguard.manager.MainActivity
import com.wheelguard.manager.R
import com.wheelguard.manager.alert.AlertActivity
import com.wheelguard.manager.bluetooth.BluetoothClassicManager
import com.wheelguard.manager.data.model.AlertType
import com.wheelguard.manager.data.model.SensorData
import com.wheelguard.manager.data.repository.PatientRepository
import com.wheelguard.manager.ml.FallDetectionModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@AndroidEntryPoint
class MonitoringService : Service() {

    companion object {
        private const val TAG = "MonitoringService"
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID_MONITORING = "monitoring_channel"
        const val CHANNEL_ID_ALERT = "alert_channel"
        const val ACTION_STOP = "com.chairaid.manager.STOP_SERVICE"

        // Health thresholds
        const val HR_LOW = 40
        const val HR_HIGH = 150
        const val SPO2_LOW = 90

        // Weight-based fall detection thresholds
        const val WEIGHT_FALL_THRESHOLD = 3000f  // grams
        const val WEIGHT_FALL_CONSECUTIVE_COUNT = 10  // consecutive timesteps below threshold

        fun startService(context: Context) {
            try {
                val intent = Intent(context, MonitoringService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start service from background", e)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                // Sending startService with ACTION_STOP allows onStartCommand to intercept
                // the voluntary stop and set the flag before stopping itself.
                context.startService(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send stop intent", e)
                context.stopService(Intent(context, MonitoringService::class.java))
            }
        }
    }

    @Inject lateinit var bluetoothManager: BluetoothClassicManager
    @Inject lateinit var fallDetectionModel: FallDetectionModel
    @Inject lateinit var patientRepository: PatientRepository
    @Inject lateinit var serviceStateTracker: ServiceStateTracker

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null

    private val _latestSensorData = MutableStateFlow(SensorData())
    val latestSensorData: StateFlow<SensorData> = _latestSensorData.asStateFlow()

    private var isVoluntarilyStopped = false

    /** Counter for consecutive weight readings below WEIGHT_FALL_THRESHOLD */
    private var consecutiveLowWeightCount = 0
    /** Flag to prevent repeated fall alerts until weight recovers above threshold */
    private var weightFallAlertFired = false

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "MonitoringService created")
        createNotificationChannels()
        acquireWakeLock()
        fallDetectionModel.initialize()
    }

    @SuppressLint("ForegroundServiceType")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isVoluntarilyStopped = true
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = createMonitoringNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceStateTracker.setMonitoringState(true)
        bluetoothManager.reconnectLastDevice()
        startSensorCollecting()

        return START_STICKY // Restart service if killed
    }

    private fun startSensorCollecting() {
        serviceScope.launch {
            bluetoothManager.sensorData.collect { sensorData ->
                _latestSensorData.update { sensorData }

                // ── Weight-based fall detection ──────────────────────────────
                // If weight drops below 3000g for 10 consecutive readings,
                // the person has likely fallen off the wheelchair.
                checkWeightFallDetection(sensorData)

                // Check health thresholds
                checkHealthThresholds(sensorData)
            }
        }

        serviceScope.launch {
            bluetoothManager.panicAlerts.collect {
                Log.w(TAG, "🚨 PANIC BUTTON ACTIVATED. Triggering Alert!")
                triggerAlert(AlertType.PanicAlert())
            }
        }
    }

    /**
     * Weight-based fall detection.
     * If the weight reading stays below [WEIGHT_FALL_THRESHOLD] (3000g) for
     * [WEIGHT_FALL_CONSECUTIVE_COUNT] (10) consecutive sensor readings, a
     * fall alert is triggered.
     *
     * Once fired, no repeat alert is sent until the weight recovers above the
     * threshold — at which point the counter and flag reset.
     */
    private fun checkWeightFallDetection(data: SensorData) {
        if (data.weight < WEIGHT_FALL_THRESHOLD) {
            consecutiveLowWeightCount++
            Log.d(TAG, "Low weight detected: ${data.weight}g (${consecutiveLowWeightCount}/$WEIGHT_FALL_CONSECUTIVE_COUNT)")

            if (consecutiveLowWeightCount >= WEIGHT_FALL_CONSECUTIVE_COUNT && !weightFallAlertFired) {
                Log.w(TAG, "⚠️ FALL DETECTED! Weight below ${WEIGHT_FALL_THRESHOLD}g for $WEIGHT_FALL_CONSECUTIVE_COUNT consecutive readings.")
                weightFallAlertFired = true
                triggerAlert(AlertType.FallDetected())
            }
        } else {
            // Weight is back above threshold — reset
            if (consecutiveLowWeightCount > 0) {
                Log.d(TAG, "Weight recovered to ${data.weight}g — resetting fall counter.")
            }
            consecutiveLowWeightCount = 0
            weightFallAlertFired = false
        }
    }

    private fun checkHealthThresholds(data: SensorData) {
        when {
            data.heartRate > 0 && data.heartRate < HR_LOW -> {
                triggerAlert(AlertType.HealthAbnormality("LOW_HEART_RATE", data.heartRate, HR_LOW))
            }
            data.heartRate > HR_HIGH -> {
                triggerAlert(AlertType.HealthAbnormality("HIGH_HEART_RATE", data.heartRate, HR_HIGH))
            }
            data.spo2 > 0 && data.spo2 < SPO2_LOW -> {
                triggerAlert(AlertType.HealthAbnormality("LOW_SPO2", data.spo2, SPO2_LOW))
            }
        }
    }

    private fun triggerAlert(alertType: AlertType) {
        val alertMessage = when (alertType) {
            is AlertType.FallDetected -> "FALL_DETECTED"
            is AlertType.PanicAlert -> "PANIC_ALERT"
            is AlertType.HealthAbnormality -> alertType.type
        }

        val intent = Intent(this, AlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("alert_type", alertMessage)
            if (alertType is AlertType.HealthAbnormality) {
                putExtra("alert_value", alertType.value)
                putExtra("alert_threshold", alertType.threshold)
            }
        }

        // Try standard start Activity first (works if app is open or device allows it)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed standard activity start", e)
        }

        // Always fire a Full-Screen Intent Notification to bypass lock screen/background restrictions
        val pendingIntent = PendingIntent.getActivity(
            this,
            System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("EMERGENCY ALERT")
            .setContentText("Panic or critical health alert triggered!")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pendingIntent, true) // 'true' forces Android to launch it immediately!
            .setAutoCancel(true)
            .build()
            
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Use a unique ID so multiple alerts don't overwrite each other
        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val monitoringChannel = NotificationChannel(
                CHANNEL_ID_MONITORING,
                getString(R.string.notification_channel_monitoring),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows monitoring status"
                setShowBadge(false)
            }

            val alertChannel = NotificationChannel(
                CHANNEL_ID_ALERT,
                getString(R.string.notification_channel_alert),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Emergency alerts for falls and health issues"
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(monitoringChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    private fun createMonitoringNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MonitoringService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID_MONITORING)
            .setContentTitle(getString(R.string.monitoring_notification_title))
            .setContentText(getString(R.string.monitoring_notification_text))
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ChairAid::MonitoringWakeLock"
        ).apply {
            acquire()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceStateTracker.setMonitoringState(false)
        serviceScope.cancel()
        bluetoothManager.disconnect() // ALWAYS CLOSE SOCKET
        fallDetectionModel.release()
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        
        if (!isVoluntarilyStopped) {
            // Schedule restart via alarm only if killed by system
            scheduleRestart()
            Log.d(TAG, "MonitoringService destroyed by system, scheduling restart")
        } else {
            Log.d(TAG, "MonitoringService stopped explicitly by user. No restart.")
        }
    }

    private fun scheduleRestart() {
        Log.d(TAG, "Scheduling restart via direct Foreground Service PendingIntent")
        val restartIntent = Intent(this, MonitoringService::class.java)
        
        val pendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this, 0, restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this, 0, restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 2000,
                pendingIntent
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException: Cannot schedule exact alarm", e)
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 2000,
                1000,
                pendingIntent
            )
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Restart when user swipes app away
        scheduleRestart()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

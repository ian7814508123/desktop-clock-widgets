package com.ian.deskclockwidgets.tools

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.ClockToolsSettings
import com.ian.deskclockwidgets.data.RINGTONE_URI_SILENT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 計時器與鬧鐘到點響鈴前景服務：播放鈴聲（支援漸強音量與靜音設定）＋震動＋高優先級 Full-Screen Intent 通知。
 */
class ToolAlertService : Service() {

    private data class AlarmAlertPayload(
        val id: String,
        val label: String,
        val timeLabel: String,
        val ringtoneUri: String,
        val vibrate: Boolean
    )

    companion object {
        private const val TAG = "ToolAlertService"
        private const val AUTO_SILENCE_MS = 5 * 60 * 1000L

        const val ACTION_START_TIMER_ALERT = "com.ian.deskclockwidgets.ACTION_START_TIMER_ALERT"
        const val ACTION_DISMISS_TIMER_ALERT = "com.ian.deskclockwidgets.ACTION_DISMISS_TIMER_ALERT"
        const val ACTION_START_ALARM_ALERT = "com.ian.deskclockwidgets.ACTION_START_ALARM_ALERT"
        const val ACTION_DISMISS_ALARM_ALERT = "com.ian.deskclockwidgets.ACTION_DISMISS_ALARM_ALERT"
        const val ACTION_STOP_ALL_ALERTS = "com.ian.deskclockwidgets.ACTION_STOP_ALL_ALERTS"

        const val EXTRA_ALERT_ID = "extra_alert_id"
        const val EXTRA_ALERT_LABEL = "extra_alert_label"
        const val EXTRA_ALERT_TIME = "extra_alert_time"
        const val EXTRA_ALERT_RINGTONE_URI = "extra_alert_ringtone_uri"
        const val EXTRA_ALERT_VIBRATE = "extra_alert_vibrate"

        @Volatile
        private var isServiceRunning: Boolean = false

        fun startTimerAlert(context: Context, timerId: String, label: String) {
            val intent = Intent(context.applicationContext, ToolAlertService::class.java).apply {
                action = ACTION_START_TIMER_ALERT
                putExtra(EXTRA_ALERT_ID, timerId)
                putExtra(EXTRA_ALERT_LABEL, label)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start ToolAlertService for timer", e)
            }
        }

        fun dismissTimerAlert(context: Context, timerId: String) {
            if (!isServiceRunning) return
            val intent = Intent(context.applicationContext, ToolAlertService::class.java).apply {
                action = ACTION_DISMISS_TIMER_ALERT
                putExtra(EXTRA_ALERT_ID, timerId)
            }
            runCatching { context.applicationContext.startService(intent) }
        }

        fun startAlarmAlert(
            context: Context,
            alarmId: String,
            label: String,
            timeLabel: String,
            ringtoneUri: String,
            vibrate: Boolean
        ) {
            val intent = Intent(context.applicationContext, ToolAlertService::class.java).apply {
                action = ACTION_START_ALARM_ALERT
                putExtra(EXTRA_ALERT_ID, alarmId)
                putExtra(EXTRA_ALERT_LABEL, label)
                putExtra(EXTRA_ALERT_TIME, timeLabel)
                putExtra(EXTRA_ALERT_RINGTONE_URI, ringtoneUri)
                putExtra(EXTRA_ALERT_VIBRATE, vibrate)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start ToolAlertService for alarm", e)
            }
        }

        fun dismissAlarmAlert(context: Context, alarmId: String) {
            if (!isServiceRunning) return
            val intent = Intent(context.applicationContext, ToolAlertService::class.java).apply {
                action = ACTION_DISMISS_ALARM_ALERT
                putExtra(EXTRA_ALERT_ID, alarmId)
            }
            runCatching { context.applicationContext.startService(intent) }
        }

        fun stopAllAlerts(context: Context) {
            if (!isServiceRunning) return
            val intent = Intent(context.applicationContext, ToolAlertService::class.java).apply {
                action = ACTION_STOP_ALL_ALERTS
            }
            runCatching { context.applicationContext.startService(intent) }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val activeTimerAlerts = linkedMapOf<String, String>() // timerId -> label
    private val activeAlarmAlerts = linkedMapOf<String, AlarmAlertPayload>()
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var volumeRampJob: Job? = null
    private var autoSilenceJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        ToolNotificationManager.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_TIMER_ALERT -> {
                val id = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                val label = intent.getStringExtra(EXTRA_ALERT_LABEL).orEmpty()
                if (id.isNotBlank()) {
                    activeTimerAlerts[id] = label
                }
                promoteForegroundNotification()
                ensureAudioAndVibrationRunning(overrideRingtoneUri = null, overrideVibrate = null, isAlarm = false)
                scheduleAutoSilence()
            }
            ACTION_DISMISS_TIMER_ALERT -> {
                val id = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                activeTimerAlerts.remove(id)
                if (activeTimerAlerts.isEmpty() && activeAlarmAlerts.isEmpty()) {
                    stopAlertAndSelf()
                } else {
                    promoteForegroundNotification()
                }
            }
            ACTION_START_ALARM_ALERT -> {
                val id = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                val label = intent.getStringExtra(EXTRA_ALERT_LABEL).orEmpty()
                val timeLabel = intent.getStringExtra(EXTRA_ALERT_TIME).orEmpty()
                val ringtoneUri = intent.getStringExtra(EXTRA_ALERT_RINGTONE_URI).orEmpty()
                val vibrate = intent.getBooleanExtra(EXTRA_ALERT_VIBRATE, true)
                if (id.isNotBlank()) {
                    activeAlarmAlerts[id] = AlarmAlertPayload(id, label, timeLabel, ringtoneUri, vibrate)
                }
                promoteForegroundNotification()
                // 鬧鐘優先於計時器重新套用專屬鈴聲與震動開關
                stopMediaPlayer()
                stopVibration()
                ensureAudioAndVibrationRunning(
                    overrideRingtoneUri = ringtoneUri,
                    overrideVibrate = vibrate,
                    isAlarm = true
                )
                scheduleAutoSilence()
            }
            ACTION_DISMISS_ALARM_ALERT -> {
                val id = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                activeAlarmAlerts.remove(id)
                if (activeAlarmAlerts.isEmpty() && activeTimerAlerts.isEmpty()) {
                    stopAlertAndSelf()
                } else {
                    promoteForegroundNotification()
                }
            }
            ACTION_STOP_ALL_ALERTS -> {
                activeAlarmAlerts.clear()
                activeTimerAlerts.clear()
                stopAlertAndSelf()
            }
            else -> {
                if (activeAlarmAlerts.isEmpty() && activeTimerAlerts.isEmpty()) {
                    stopAlertAndSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteForegroundNotification() {
        val activeAlarm = activeAlarmAlerts.values.lastOrNull()
        val notification = if (activeAlarm != null) {
            val title = activeAlarm.label.ifBlank { getString(R.string.tool_tab_alarm) }
            ToolNotificationManager.buildAlarmRingingNotification(
                context = this,
                alarmId = activeAlarm.id,
                title = title,
                timeLabel = activeAlarm.timeLabel
            )
        } else {
            val currentEntry = activeTimerAlerts.entries.lastOrNull()
            val primaryId = currentEntry?.key.orEmpty()
            val primaryLabel = currentEntry?.value.orEmpty()
            val title = primaryLabel.ifBlank { getString(R.string.timer_ringing_title) }
            val extraCount = (activeTimerAlerts.size - 1).coerceAtLeast(0)
            val contentText = if (extraCount > 0) {
                getString(R.string.timer_ringing_multi_desc, extraCount)
            } else {
                getString(R.string.timer_ringing_desc)
            }
            ToolNotificationManager.buildTimerRingingNotification(
                context = this,
                timerId = primaryId,
                title = title,
                contentText = contentText
            )
        }

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(
                this,
                ToolNotificationManager.NOTIFICATION_ID_ALERT,
                notification,
                fgsType
            )
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
        }
    }

    private fun ensureAudioAndVibrationRunning(
        overrideRingtoneUri: String?,
        overrideVibrate: Boolean?,
        isAlarm: Boolean
    ) {
        if (mediaPlayer?.isPlaying == true) return

        serviceScope.launch {
            val settings = try {
                ClockToolsRepository(this@ToolAlertService).settingsFlow.first()
            } catch (_: Exception) {
                ClockToolsSettings()
            }

            val effectiveRingtone = overrideRingtoneUri?.takeIf { it.isNotBlank() }
                ?: if (isAlarm) settings.defaultAlarmRingtoneUri else settings.defaultTimerRingtoneUri
            if (effectiveRingtone != RINGTONE_URI_SILENT) {
                startAlarmSound(effectiveRingtone, settings.gradualVolumeSeconds)
            }

            val shouldVibrate = overrideVibrate ?: settings.vibrateEnabled
            if (shouldVibrate) {
                startVibration()
            }
        }
    }

    private fun startAlarmSound(preferredUriStr: String, gradualVolumeSeconds: Int) {
        stopMediaPlayer()
        val customUri = preferredUriStr.takeIf { it.isNotBlank() && it != RINGTONE_URI_SILENT }?.let {
            runCatching { Uri.parse(it) }.getOrNull()
        }
        val candidates = listOfNotNull(
            customUri,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        )

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidates) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(this@ToolAlertService, uri)
                    isLooping = true
                    prepare()
                }
                mediaPlayer = player
                val rampSec = gradualVolumeSeconds.coerceIn(0, 60)
                if (rampSec > 0) {
                    player.setVolume(0.15f, 0.15f)
                    player.start()
                    volumeRampJob?.cancel()
                    volumeRampJob = serviceScope.launch {
                        val steps = (rampSec * 2).coerceAtLeast(1)
                        for (i in 1..steps) {
                            delay(500L)
                            val vol = (0.15f + 0.85f * (i.toFloat() / steps.toFloat())).coerceIn(0.15f, 1.0f)
                            runCatching { mediaPlayer?.setVolume(vol, vol) }
                        }
                    }
                } else {
                    player.setVolume(1f, 1f)
                    player.start()
                }
                return
            } catch (e: Exception) {
                Log.w(TAG, "Failed to play alert URI $uri", e)
            }
        }
    }

    private fun startVibration() {
        stopVibration()
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator = vib ?: return
        val pattern = longArrayOf(0L, 450L, 350L, 450L, 750L)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed", e)
        }
    }

    private fun scheduleAutoSilence() {
        autoSilenceJob?.cancel()
        autoSilenceJob = serviceScope.launch {
            delay(AUTO_SILENCE_MS)
            val repo = ClockToolsRepository(this@ToolAlertService)
            activeTimerAlerts.keys.toList().forEach { timerId ->
                runCatching { repo.stopRingingTimer(timerId) }
            }
            activeAlarmAlerts.keys.toList().forEach { alarmId ->
                runCatching { repo.dismissRingingAlarm(alarmId) }
            }
            activeTimerAlerts.clear()
            activeAlarmAlerts.clear()
            stopAlertAndSelf()
        }
    }

    private fun stopMediaPlayer() {
        volumeRampJob?.cancel()
        volumeRampJob = null
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
    }

    private fun stopVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun stopAlertAndSelf() {
        autoSilenceJob?.cancel()
        autoSilenceJob = null
        stopMediaPlayer()
        stopVibration()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isServiceRunning = false
        stopMediaPlayer()
        stopVibration()
        serviceScope.cancel()
        super.onDestroy()
    }
}

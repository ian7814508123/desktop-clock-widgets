package com.ian.deskclockwidgets.tools

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ian.deskclockwidgets.MainActivity
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.AlarmItem
import com.ian.deskclockwidgets.data.ClockToolTab
import com.ian.deskclockwidgets.data.StopwatchState
import com.ian.deskclockwidgets.data.TimerItem
import com.ian.deskclockwidgets.data.formatStopwatchMillis
import com.ian.deskclockwidgets.data.formatTimerMillis
import com.ian.deskclockwidgets.ui.AlarmRingingActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 統一管理鬧鐘／計時器／碼錶的 3 個通知頻道、進行中 Chronometer 通知與權限檢查工具。
 */
object ToolNotificationManager {

    const val CHANNEL_ALARM_RINGING = "channel_alarm_ringing"
    const val CHANNEL_ALARM_UPCOMING = "channel_alarm_upcoming"
    const val CHANNEL_ONGOING_TOOLS = "channel_ongoing_tools"

    const val NOTIFICATION_ID_STOPWATCH = 5101
    const val NOTIFICATION_ID_ALERT = 5199
    private const val TIMER_NOTIF_ID_BASE = 5300
    private const val ALARM_UPCOMING_NOTIF_ID_BASE = 5600
    private const val TIMER_NOTIF_PREFS = "desk_clock_tool_notif_ids"
    private const val KEY_ACTIVE_TIMER_NOTIF_IDS = "active_timer_notif_ids"
    private const val GROUP_TIMERS = "com.ian.deskclockwidgets.GROUP_TIMERS"

    private const val REQUEST_CODE_OPEN_STOPWATCH = 5201
    private const val REQUEST_CODE_STOPWATCH_TOGGLE = 5202
    private const val REQUEST_CODE_STOPWATCH_RESET = 5203
    private const val REQUEST_CODE_STOPWATCH_LAP = 5204
    private const val REQUEST_CODE_OPEN_TIMER = 5210
    private const val REQUEST_CODE_OPEN_ALARM = 5220
    private const val REQUEST_CODE_RINGING_ACTIVITY = 5230

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ringingChannel = NotificationChannel(
            CHANNEL_ALARM_RINGING,
            context.getString(R.string.notif_channel_ringing_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_ringing_desc)
            enableVibration(true)
            setBypassDnd(true)
        }

        val upcomingChannel = NotificationChannel(
            CHANNEL_ALARM_UPCOMING,
            context.getString(R.string.notif_channel_upcoming_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.notif_channel_upcoming_desc)
            setSound(null, null)
            enableVibration(false)
        }

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_TOOLS,
            context.getString(R.string.notif_channel_ongoing_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_ongoing_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        nm.createNotificationChannels(listOf(ringingChannel, upcomingChannel, ongoingChannel))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.canUseFullScreenIntent()
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun buildOpenToolIntent(context: Context, tab: ClockToolTab): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("deskclock://tool/${tab.routeKey}")
            putExtra(MainActivity.EXTRA_OPEN_TOOL_TAB, tab.routeKey)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    private fun buildReceiverPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
        timerId: String? = null,
        alarmId: String? = null
    ): PendingIntent {
        val intent = Intent(context.applicationContext, ToolActionReceiver::class.java).apply {
            this.action = action
            if (!timerId.isNullOrBlank()) {
                data = Uri.parse("deskclock://tool_action/$action/timer/$timerId")
                putExtra(ToolActionReceiver.EXTRA_TIMER_ID, timerId)
            } else if (!alarmId.isNullOrBlank()) {
                data = Uri.parse("deskclock://tool_action/$action/alarm/$alarmId")
                putExtra(ToolActionReceiver.EXTRA_ALARM_ID, alarmId)
            }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context.applicationContext, requestCode, intent, flags)
    }

    private fun timerNotificationId(timerId: String): Int {
        return TIMER_NOTIF_ID_BASE + (timerId.hashCode() and 0x0FFF)
    }

    private fun alarmUpcomingNotificationId(alarmId: String): Int {
        return ALARM_UPCOMING_NOTIF_ID_BASE + (alarmId.hashCode() and 0x0FFF)
    }

    /**
     * 顯示鬧鐘響鈴前 30 分鐘的靜音預告通知（附帶「提前關閉」快捷按鈕）。
     */
    @SuppressLint("MissingPermission")
    fun showUpcomingAlarmNotification(
        context: Context,
        alarm: AlarmItem,
        triggerAtMillis: Long
    ) {
        val appCtx = context.applicationContext
        if (!hasNotificationPermission(appCtx)) return
        ensureChannels(appCtx)

        val openAlarmPending = PendingIntent.getActivity(
            appCtx,
            REQUEST_CODE_OPEN_ALARM,
            buildOpenToolIntent(appCtx, ClockToolTab.ALARM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val baseCode = (alarm.id.hashCode() and 0x0FFF) * 4 + 90_000
        val dismissEarlyPending = buildReceiverPendingIntent(
            context = appCtx,
            action = ToolActionReceiver.ACTION_ALARM_DISMISS_UPCOMING,
            requestCode = baseCode + 1,
            alarmId = alarm.id
        )

        val timeText = SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date(triggerAtMillis))
        val title = if (alarm.label.isNotBlank()) {
            "${appCtx.getString(R.string.alarm_upcoming_title)} · ${alarm.label}"
        } else {
            appCtx.getString(R.string.alarm_upcoming_title)
        }

        val notif = NotificationCompat.Builder(appCtx, CHANNEL_ALARM_UPCOMING)
            .setSmallIcon(R.drawable.ic_tool_alarm)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentTitle(title)
            .setContentText(timeText)
            .setContentIntent(openAlarmPending)
            .addAction(0, appCtx.getString(R.string.alarm_action_dismiss_early), dismissEarlyPending)
            .build()

        try {
            NotificationManagerCompat.from(appCtx).notify(alarmUpcomingNotificationId(alarm.id), notif)
        } catch (_: SecurityException) {
            // 權限被收回時安全略過
        }
    }

    fun cancelUpcomingAlarmNotification(context: Context, alarmId: String) {
        NotificationManagerCompat.from(context.applicationContext)
            .cancel(alarmUpcomingNotificationId(alarmId))
    }

    /**
     * 建立鬧鐘到點響鈴前景通知（高優先級、Full-Screen Intent 喚起全螢幕鎖屏響鈴畫面、附「貪睡」與「關閉」按鈕）。
     */
    fun buildAlarmRingingNotification(
        context: Context,
        alarmId: String,
        title: String,
        timeLabel: String
    ): Notification {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)

        val fullScreenIntent = Intent(appCtx, AlarmRingingActivity::class.java).apply {
            data = Uri.parse("deskclock://alarm_ringing/$alarmId")
            putExtra(AlarmRingingActivity.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmRingingActivity.EXTRA_ALARM_LABEL, title)
            putExtra(AlarmRingingActivity.EXTRA_ALARM_TIME, timeLabel)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPending = PendingIntent.getActivity(
            appCtx,
            REQUEST_CODE_RINGING_ACTIVITY,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val baseCode = (alarmId.hashCode() and 0x0FFF) * 4 + 95_000
        val snoozePending = buildReceiverPendingIntent(
            context = appCtx,
            action = ToolActionReceiver.ACTION_ALARM_SNOOZE,
            requestCode = baseCode + 1,
            alarmId = alarmId
        )
        val dismissPending = buildReceiverPendingIntent(
            context = appCtx,
            action = ToolActionReceiver.ACTION_ALARM_DISMISS,
            requestCode = baseCode + 2,
            alarmId = alarmId
        )

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_ALARM_RINGING)
            .setSmallIcon(R.drawable.ic_tool_alarm)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentTitle(title)
            .setContentText(timeLabel)
            .setContentIntent(fullScreenPending)
            .addAction(0, appCtx.getString(R.string.alarm_action_snooze), snoozePending)
            .addAction(0, appCtx.getString(R.string.alarm_action_dismiss), dismissPending)

        if (canUseFullScreenIntent(appCtx)) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }
        return builder.build()
    }

    /**
     * 建立計時器到點響鈴前景服務通知（高優先級、Full-Screen Intent、附帶「停止」與「+1 分鐘」快捷按鈕）。
     */
    fun buildTimerRingingNotification(
        context: Context,
        timerId: String,
        title: String,
        contentText: String
    ): Notification {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)

        val openTimerPending = PendingIntent.getActivity(
            appCtx,
            REQUEST_CODE_OPEN_TIMER,
            buildOpenToolIntent(appCtx, ClockToolTab.TIMER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val baseCode = (timerId.hashCode() and 0x0FFF) * 4 + 70_000
        val stopPending = buildReceiverPendingIntent(
            appCtx,
            ToolActionReceiver.ACTION_TIMER_STOP_RINGING,
            baseCode + 1,
            timerId
        )
        val addMinPending = buildReceiverPendingIntent(
            appCtx,
            ToolActionReceiver.ACTION_TIMER_ADD_ONE_MIN,
            baseCode + 2,
            timerId
        )

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_ALARM_RINGING)
            .setSmallIcon(R.drawable.ic_tool_timer)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openTimerPending)
            .addAction(0, appCtx.getString(R.string.timer_action_stop), stopPending)
            .addAction(0, appCtx.getString(R.string.timer_action_add_one_min), addMinPending)

        if (canUseFullScreenIntent(appCtx)) {
            builder.setFullScreenIntent(openTimerPending, true)
        }

        return builder.build()
    }

    /**
     * 同步所有進行中／暫停中倒數計時器的通知列狀態（使用原生倒數 Chronometer 零耗電跳秒與快捷按鈕）。
     */
    @SuppressLint("MissingPermission")
    fun syncTimerNotifications(context: Context, timers: List<TimerItem>) {
        val appCtx = context.applicationContext
        val nm = NotificationManagerCompat.from(appCtx)
        val prefs = appCtx.getSharedPreferences(TIMER_NOTIF_PREFS, Context.MODE_PRIVATE)
        val prevIds = prefs.getStringSet(KEY_ACTIVE_TIMER_NOTIF_IDS, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()

        val activeOngoing = timers.filter { !it.isRinging && it.isActiveForBadge }
        if (activeOngoing.isEmpty() || !hasNotificationPermission(appCtx)) {
            prevIds.forEach { nm.cancel(it) }
            prefs.edit().putStringSet(KEY_ACTIVE_TIMER_NOTIF_IDS, emptySet()).apply()
            return
        }

        ensureChannels(appCtx)

        val openTimerPending = PendingIntent.getActivity(
            appCtx,
            REQUEST_CODE_OPEN_TIMER,
            buildOpenToolIntent(appCtx, ClockToolTab.TIMER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nextIds = mutableSetOf<Int>()
        activeOngoing.forEach { timer ->
            val notifId = timerNotificationId(timer.id)
            nextIds.add(notifId)
            val baseCode = (timer.id.hashCode() and 0x0FFF) * 4 + 80_000
            val remMs = timer.currentRemainingMillis()
            val title = timer.label.ifBlank { appCtx.getString(R.string.tool_tab_timer) }

            val builder = NotificationCompat.Builder(appCtx, CHANNEL_ONGOING_TOOLS)
                .setSmallIcon(R.drawable.ic_tool_timer)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setGroup(GROUP_TIMERS)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setOngoing(timer.isRunning)
                .setAutoCancel(false)
                .setContentTitle(title)
                .setContentIntent(openTimerPending)

            if (timer.isRunning && remMs > 0L) {
                builder
                    .setUsesChronometer(true)
                    .setShowWhen(true)
                    .setWhen(System.currentTimeMillis() + remMs)
                    .setContentText(appCtx.getString(R.string.timer_notif_running))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    builder.setChronometerCountDown(true)
                }
                builder
                    .addAction(
                        0,
                        appCtx.getString(R.string.timer_action_pause),
                        buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_TIMER_TOGGLE, baseCode + 1, timer.id)
                    )
                    .addAction(
                        0,
                        appCtx.getString(R.string.timer_action_add_one_min),
                        buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_TIMER_ADD_ONE_MIN, baseCode + 2, timer.id)
                    )
                    .addAction(
                        0,
                        appCtx.getString(R.string.timer_action_reset),
                        buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_TIMER_RESET, baseCode + 3, timer.id)
                    )
            } else {
                val remFormatted = formatTimerMillis(remMs)
                builder
                    .setUsesChronometer(false)
                    .setShowWhen(false)
                    .setContentText("$remFormatted · ${appCtx.getString(R.string.timer_notif_paused)}")
                    .addAction(
                        0,
                        appCtx.getString(R.string.timer_action_resume),
                        buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_TIMER_TOGGLE, baseCode + 1, timer.id)
                    )
                    .addAction(
                        0,
                        appCtx.getString(R.string.timer_action_add_one_min),
                        buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_TIMER_ADD_ONE_MIN, baseCode + 2, timer.id)
                    )
                    .addAction(
                        0,
                        appCtx.getString(R.string.timer_action_reset),
                        buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_TIMER_RESET, baseCode + 3, timer.id)
                    )
            }

            try {
                nm.notify(notifId, builder.build())
            } catch (_: SecurityException) {
                // Android 13+ 權限收回時安全略過
            }
        }

        // 清除已停止、重設、刪除或轉入響鈴前景服務的舊倒數通知
        (prevIds - nextIds).forEach { staleId -> nm.cancel(staleId) }
        prefs.edit().putStringSet(KEY_ACTIVE_TIMER_NOTIF_IDS, nextIds.map { it.toString() }.toSet()).apply()
    }

    /**
     * 依據碼錶狀態同步系統通知列常駐卡片（運行中使用原生 Chronometer 零耗電跳秒，附帶快捷控制鈕）。
     */
    @SuppressLint("MissingPermission")
    fun syncStopwatchNotification(context: Context, state: StopwatchState) {
        val appCtx = context.applicationContext
        val nm = NotificationManagerCompat.from(appCtx)

        if (!state.isActive) {
            nm.cancel(NOTIFICATION_ID_STOPWATCH)
            return
        }

        if (!hasNotificationPermission(appCtx)) {
            return
        }

        ensureChannels(appCtx)

        val elapsedMs = state.currentElapsedMillis()
        val contentIntent = PendingIntent.getActivity(
            appCtx,
            REQUEST_CODE_OPEN_STOPWATCH,
            buildOpenToolIntent(appCtx, ClockToolTab.STOPWATCH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lapSummary = if (state.laps.isNotEmpty()) {
            appCtx.getString(R.string.stopwatch_notif_lap_count, state.laps.size)
        } else {
            null
        }

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_ONGOING_TOOLS)
            .setSmallIcon(R.drawable.ic_tool_stopwatch)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(state.isRunning)
            .setAutoCancel(false)
            .setContentIntent(contentIntent)
            .setContentTitle(appCtx.getString(R.string.tool_tab_stopwatch))

        if (state.isRunning) {
            // Notification 原生 Chronometer 以 System.currentTimeMillis() 為基準，零耗電跳秒
            builder
                .setUsesChronometer(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() - elapsedMs)
                .setContentText(lapSummary ?: appCtx.getString(R.string.stopwatch_notif_running))
                .addAction(
                    0,
                    appCtx.getString(R.string.stopwatch_action_pause),
                    buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_STOPWATCH_TOGGLE, REQUEST_CODE_STOPWATCH_TOGGLE)
                )
                .addAction(
                    0,
                    appCtx.getString(R.string.stopwatch_action_lap),
                    buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_STOPWATCH_LAP, REQUEST_CODE_STOPWATCH_LAP)
                )
                .addAction(
                    0,
                    appCtx.getString(R.string.stopwatch_action_reset),
                    buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_STOPWATCH_RESET, REQUEST_CODE_STOPWATCH_RESET)
                )
        } else {
            val pausedTime = formatStopwatchMillis(elapsedMs, includeCentiseconds = false)
            val statusText = if (lapSummary != null) {
                "$pausedTime · ${appCtx.getString(R.string.stopwatch_notif_paused)} · $lapSummary"
            } else {
                "$pausedTime · ${appCtx.getString(R.string.stopwatch_notif_paused)}"
            }
            builder
                .setUsesChronometer(false)
                .setShowWhen(false)
                .setContentText(statusText)
                .addAction(
                    0,
                    appCtx.getString(R.string.stopwatch_action_start),
                    buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_STOPWATCH_TOGGLE, REQUEST_CODE_STOPWATCH_TOGGLE)
                )
                .addAction(
                    0,
                    appCtx.getString(R.string.stopwatch_action_reset),
                    buildReceiverPendingIntent(appCtx, ToolActionReceiver.ACTION_STOPWATCH_RESET, REQUEST_CODE_STOPWATCH_RESET)
                )
        }

        try {
            nm.notify(NOTIFICATION_ID_STOPWATCH, builder.build())
        } catch (_: SecurityException) {
            // Android 13+ 權限被收回時安全略過
        }
    }
}

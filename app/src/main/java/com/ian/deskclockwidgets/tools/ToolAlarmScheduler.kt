package com.ian.deskclockwidgets.tools

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.ian.deskclockwidgets.data.AlarmItem
import com.ian.deskclockwidgets.data.ClockToolTab
import com.ian.deskclockwidgets.data.TimerItem

/**
 * 封裝 AlarmManager 精準排程（計時器到點喚醒、鬧鐘 setAlarmClock 與前 30 分預告通知）。
 */
object ToolAlarmScheduler {

    private const val TAG = "ToolAlarmScheduler"
    private const val TIMER_REQ_CODE_BASE = 60_000
    private const val ALARM_REQ_CODE_BASE = 64_000
    private const val ALARM_UPCOMING_REQ_CODE_BASE = 68_000
    private const val ALARM_SHOW_REQ_CODE = 69_999
    private const val UPCOMING_LEAD_MS = 30 * 60_000L

    private fun timerRequestCode(timerId: String): Int {
        return TIMER_REQ_CODE_BASE + (timerId.hashCode() and 0x0FFF)
    }

    private fun alarmRequestCode(alarmId: String): Int {
        return ALARM_REQ_CODE_BASE + (alarmId.hashCode() and 0x0FFF)
    }

    private fun alarmUpcomingRequestCode(alarmId: String): Int {
        return ALARM_UPCOMING_REQ_CODE_BASE + (alarmId.hashCode() and 0x0FFF)
    }

    private fun buildAlarmTriggerPendingIntent(context: Context, alarmId: String): PendingIntent {
        val appCtx = context.applicationContext
        val intent = Intent(appCtx, ToolActionReceiver::class.java).apply {
            action = ToolActionReceiver.ACTION_ALARM_TRIGGERED
            data = Uri.parse("deskclock://alarm_trigger/$alarmId")
            putExtra(ToolActionReceiver.EXTRA_ALARM_ID, alarmId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(appCtx, alarmRequestCode(alarmId), intent, flags)
    }

    private fun buildAlarmUpcomingPendingIntent(context: Context, alarmId: String): PendingIntent {
        val appCtx = context.applicationContext
        val intent = Intent(appCtx, ToolActionReceiver::class.java).apply {
            action = ToolActionReceiver.ACTION_ALARM_UPCOMING
            data = Uri.parse("deskclock://alarm_upcoming/$alarmId")
            putExtra(ToolActionReceiver.EXTRA_ALARM_ID, alarmId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(appCtx, alarmUpcomingRequestCode(alarmId), intent, flags)
    }

    private fun buildShowAlarmsPendingIntent(context: Context): PendingIntent {
        val appCtx = context.applicationContext
        val openIntent = ToolNotificationManager.buildOpenToolIntent(appCtx, ClockToolTab.ALARM)
        return PendingIntent.getActivity(
            appCtx,
            ALARM_SHOW_REQ_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        val now = System.currentTimeMillis()
        val triggerAtWall = alarm.nextTriggerWallClockMillis(now)
        if (!alarm.enabled || triggerAtWall == null || alarm.isRinging) {
            cancelAlarm(context, alarm.id)
            ToolNotificationManager.cancelUpcomingAlarmNotification(context, alarm.id)
            return
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerPi = buildAlarmTriggerPendingIntent(context, alarm.id)
        val showPi = buildShowAlarmsPendingIntent(context)

        // 1. 註冊最高優先級 setAlarmClock（不受 Doze 限制，且系統狀態列顯示鬧鐘圖示）
        try {
            val info = AlarmManager.AlarmClockInfo(triggerAtWall, showPi)
            alarmManager.setAlarmClock(info, triggerPi)
        } catch (se: SecurityException) {
            Log.w(TAG, "setAlarmClock denied for alarm ${alarm.id}, falling back to inexact RTC", se)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWall, triggerPi)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule alarm ${alarm.id}", e)
        }

        // 2. 註冊前 30 分鐘預告通知（若距離響鈴已不足 30 分鐘且非貪睡中，直接顯示預告通知）
        val upcomingPi = buildAlarmUpcomingPendingIntent(context, alarm.id)
        val upcomingAt = triggerAtWall - UPCOMING_LEAD_MS
        if (alarm.isSnoozed(now)) {
            alarmManager.cancel(upcomingPi)
            ToolNotificationManager.cancelUpcomingAlarmNotification(context, alarm.id)
        } else if (upcomingAt > now) {
            ToolNotificationManager.cancelUpcomingAlarmNotification(context, alarm.id)
            try {
                val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, upcomingAt, upcomingPi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, upcomingAt, upcomingPi)
                }
            } catch (se: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, upcomingAt, upcomingPi)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to schedule upcoming preview for ${alarm.id}", e)
            }
        } else {
            alarmManager.cancel(upcomingPi)
            ToolNotificationManager.showUpcomingAlarmNotification(context, alarm, triggerAtWall)
        }
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildAlarmTriggerPendingIntent(context, alarmId))
        alarmManager.cancel(buildAlarmUpcomingPendingIntent(context, alarmId))
    }

    fun syncAllAlarmSchedules(context: Context, alarms: List<AlarmItem>) {
        alarms.forEach { alarm ->
            if (alarm.enabled && !alarm.isRinging) {
                scheduleAlarm(context, alarm)
            } else {
                cancelAlarm(context, alarm.id)
                ToolNotificationManager.cancelUpcomingAlarmNotification(context, alarm.id)
            }
        }
    }

    private fun buildTimerExpirePendingIntent(context: Context, timerId: String): PendingIntent {
        val appCtx = context.applicationContext
        val intent = Intent(appCtx, ToolActionReceiver::class.java).apply {
            action = ToolActionReceiver.ACTION_TIMER_EXPIRED
            data = Uri.parse("deskclock://timer_expire/$timerId")
            putExtra(ToolActionReceiver.EXTRA_TIMER_ID, timerId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(appCtx, timerRequestCode(timerId), intent, flags)
    }

    fun scheduleTimerExpiry(context: Context, timer: TimerItem) {
        if (!timer.isRunning || timer.isRinging) {
            cancelTimerExpiry(context, timer.id)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        val triggerAtElapsed = timer.endElapsedRealtime.coerceAtLeast(nowElapsed + 100L)
        val pi = buildTimerExpirePendingIntent(context, timer.id)

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsed,
                    pi
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsed,
                    pi
                )
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm denied for timer ${timer.id}, falling back to inexact", se)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsed,
                pi
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule timer expiry for ${timer.id}", e)
        }
    }

    fun cancelTimerExpiry(context: Context, timerId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildTimerExpirePendingIntent(context, timerId))
    }

    fun syncAllTimerSchedules(context: Context, timers: List<TimerItem>) {
        timers.forEach { timer ->
            if (timer.isRunning && !timer.isRinging) {
                scheduleTimerExpiry(context, timer)
            } else {
                cancelTimerExpiry(context, timer.id)
            }
        }
    }
}

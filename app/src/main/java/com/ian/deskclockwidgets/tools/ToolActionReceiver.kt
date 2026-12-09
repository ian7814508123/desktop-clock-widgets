package com.ian.deskclockwidgets.tools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.ian.deskclockwidgets.data.ClockToolsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 處理通知欄快捷控制按鈕（鬧鐘／計時器／碼錶）、AlarmManager 觸發廣播、重開機與時區變更恢復。
 */
class ToolActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ToolActionReceiver"
        const val EXTRA_TIMER_ID = "extra_timer_id"
        const val EXTRA_ALARM_ID = "extra_alarm_id"

        const val ACTION_STOPWATCH_TOGGLE = "com.ian.deskclockwidgets.ACTION_STOPWATCH_TOGGLE"
        const val ACTION_STOPWATCH_RESET = "com.ian.deskclockwidgets.ACTION_STOPWATCH_RESET"
        const val ACTION_STOPWATCH_LAP = "com.ian.deskclockwidgets.ACTION_STOPWATCH_LAP"

        const val ACTION_TIMER_EXPIRED = "com.ian.deskclockwidgets.ACTION_TIMER_EXPIRED"
        const val ACTION_TIMER_TOGGLE = "com.ian.deskclockwidgets.ACTION_TIMER_TOGGLE"
        const val ACTION_TIMER_ADD_ONE_MIN = "com.ian.deskclockwidgets.ACTION_TIMER_ADD_ONE_MIN"
        const val ACTION_TIMER_RESET = "com.ian.deskclockwidgets.ACTION_TIMER_RESET"
        const val ACTION_TIMER_STOP_RINGING = "com.ian.deskclockwidgets.ACTION_TIMER_STOP_RINGING"

        const val ACTION_ALARM_TRIGGERED = "com.ian.deskclockwidgets.ACTION_ALARM_TRIGGERED"
        const val ACTION_ALARM_UPCOMING = "com.ian.deskclockwidgets.ACTION_ALARM_UPCOMING"
        const val ACTION_ALARM_SNOOZE = "com.ian.deskclockwidgets.ACTION_ALARM_SNOOZE"
        const val ACTION_ALARM_DISMISS = "com.ian.deskclockwidgets.ACTION_ALARM_DISMISS"
        const val ACTION_ALARM_DISMISS_UPCOMING = "com.ian.deskclockwidgets.ACTION_ALARM_DISMISS_UPCOMING"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val timerId = intent.getStringExtra(EXTRA_TIMER_ID).orEmpty()
        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID).orEmpty()
        val pendingResult = goAsync()
        val appCtx = context.applicationContext

        CoroutineScope(Dispatchers.Default).launch {
            try {
                val repo = ClockToolsRepository(appCtx)
                when (action) {
                    ACTION_STOPWATCH_TOGGLE -> repo.toggleStopwatch()
                    ACTION_STOPWATCH_RESET -> repo.resetStopwatch()
                    ACTION_STOPWATCH_LAP -> repo.recordStopwatchLap()
                    ACTION_TIMER_EXPIRED -> if (timerId.isNotBlank()) repo.markTimerRinging(timerId)
                    ACTION_TIMER_TOGGLE -> if (timerId.isNotBlank()) repo.toggleTimer(timerId)
                    ACTION_TIMER_ADD_ONE_MIN -> if (timerId.isNotBlank()) repo.addOneMinuteToTimer(timerId)
                    ACTION_TIMER_RESET -> if (timerId.isNotBlank()) repo.resetTimer(timerId)
                    ACTION_TIMER_STOP_RINGING -> if (timerId.isNotBlank()) repo.stopRingingTimer(timerId)
                    ACTION_ALARM_TRIGGERED -> if (alarmId.isNotBlank()) repo.triggerAlarmRinging(alarmId)
                    ACTION_ALARM_UPCOMING -> if (alarmId.isNotBlank()) repo.handleAlarmUpcomingPreview(alarmId)
                    ACTION_ALARM_SNOOZE -> if (alarmId.isNotBlank()) repo.snoozeRingingAlarm(alarmId)
                    ACTION_ALARM_DISMISS -> if (alarmId.isNotBlank()) repo.dismissRingingAlarm(alarmId)
                    ACTION_ALARM_DISMISS_UPCOMING -> if (alarmId.isNotBlank()) repo.skipNextAlarmOccurrence(alarmId)
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> repo.handleTimeOrTimezoneChanged()
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED -> repo.handleDeviceBoot()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling action $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

package com.ian.deskclockwidgets.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 負責排程每分鐘準點更新桌面 Glance 時鐘 Widget。
 * 使用 AlarmManager.RTC（非 WAKEUP），螢幕休眠時不喚醒 CPU 以節省電量，
 * 螢幕點亮或喚醒當下若已跨分會立即觸發補刷，確保桌面時間隨時精準。
 */
object WidgetClockScheduler {

    const val ACTION_CLOCK_TICK = "com.ian.deskclockwidgets.ACTION_CLOCK_TICK"
    private const val REQUEST_CODE_TICK = 4001
    private const val TAG = "WidgetClockScheduler"

    private fun buildTickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, ClockTickReceiver::class.java).apply {
            action = ACTION_CLOCK_TICK
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context.applicationContext, REQUEST_CODE_TICK, intent, flags)
    }

    /**
     * 排程於「下一分鐘 00 秒」觸發一次桌面時鐘刷新。
     */
    fun scheduleNextMinute(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()
        // 下一分鐘整點 + 250ms 緩衝，避免系統時間微幅漂移導致提前 1ms 觸發仍畫到上一分鐘
        val nextMinuteTriggerMs = ((now / 60_000L) + 1L) * 60_000L + 250L
        val pi = buildTickPendingIntent(context)

        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }

            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, nextMinuteTriggerMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextMinuteTriggerMs, pi)
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm denied, falling back to inexact RTC alarm", se)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, nextMinuteTriggerMs, pi)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule next minute tick", e)
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildTickPendingIntent(context))
    }

    /**
     * 檢查是否仍有任一桌面時鐘 Widget 存在；若有則繼續排程下一分鐘，否則自動取消鬧鐘省電。
     */
    suspend fun rescheduleIfActive(context: Context) {
        val hasWidgets = try {
            GlanceAppWidgetManager(context)
                .getGlanceIds(DeskClockGlanceWidget::class.java)
                .isNotEmpty()
        } catch (_: Exception) {
            false
        }
        if (hasWidgets) {
            scheduleNextMinute(context)
        } else {
            cancel(context)
        }
    }
}

/**
 * 接收每分鐘準點鬧鐘與系統時間／時區／日期／開機廣播，即時刷新所有桌面時鐘 Widget。
 */
class ClockTickReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val validActions = setOf(
            WidgetClockScheduler.ACTION_CLOCK_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
        if (action !in validActions) return

        val pendingResult = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val ids = GlanceAppWidgetManager(appCtx)
                    .getGlanceIds(DeskClockGlanceWidget::class.java)
                if (ids.isNotEmpty()) {
                    DeskClockGlanceWidget().updateAll(appCtx)
                    WidgetClockScheduler.scheduleNextMinute(appCtx)
                } else {
                    WidgetClockScheduler.cancel(appCtx)
                }
            } catch (e: Exception) {
                Log.e("ClockTickReceiver", "Failed to refresh clock widgets on $action", e)
                // 即使本次刷新發生例外仍嘗試續排下一分鐘，避免時鐘永久停擺
                WidgetClockScheduler.scheduleNextMinute(appCtx)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

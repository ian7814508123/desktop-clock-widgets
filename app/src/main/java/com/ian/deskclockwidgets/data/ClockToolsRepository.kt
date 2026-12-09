package com.ian.deskclockwidgets.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import com.ian.deskclockwidgets.tools.ToolAlarmScheduler
import com.ian.deskclockwidgets.tools.ToolAlertService
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import com.ian.deskclockwidgets.widget.DeskClockGlanceWidget
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.clockToolsDataStore by preferencesDataStore(name = "desk_clock_tools_prefs")

/**
 * 持久化管理鬧鐘、計時器、碼錶與工具偏好設定，並提供 Flow 供主 APP 與桌面 Widget 同步訂閱。
 */
class ClockToolsRepository(private val context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private const val TAG = "ClockToolsRepository"
        private val KEY_SW_RUNNING = booleanPreferencesKey("sw_is_running")
        private val KEY_SW_START_ELAPSED = longPreferencesKey("sw_start_elapsed_realtime")
        private val KEY_SW_ACCUMULATED = longPreferencesKey("sw_accumulated_millis")
        private val KEY_SW_LAPS_JSON = stringPreferencesKey("sw_laps_json")
        private val KEY_TIMERS_JSON = stringPreferencesKey("timers_list_json")
        private val KEY_ALARMS_JSON = stringPreferencesKey("alarms_list_json")

        private val KEY_TOOL_VIBRATE = booleanPreferencesKey("tool_vibrate_enabled")
        private val KEY_TOOL_SNOOZE_MINUTES = intPreferencesKey("tool_snooze_minutes")
        private val KEY_TOOL_GRADUAL_VOL_SEC = intPreferencesKey("tool_gradual_volume_sec")
        private val KEY_TOOL_ALARM_RINGTONE = stringPreferencesKey("tool_alarm_ringtone_uri")
        private val KEY_TOOL_TIMER_RINGTONE = stringPreferencesKey("tool_timer_ringtone_uri")
    }

    val stopwatchFlow: Flow<StopwatchState> = appContext.clockToolsDataStore.data.map { prefs ->
        val rawRunning = prefs[KEY_SW_RUNNING] ?: false
        val startElapsed = prefs[KEY_SW_START_ELAPSED] ?: 0L
        val accumulated = (prefs[KEY_SW_ACCUMULATED] ?: 0L).coerceAtLeast(0L)
        val laps = decodeLaps(prefs[KEY_SW_LAPS_JSON].orEmpty())

        // 若裝置剛重開機導致 elapsedRealtime 歸零小於儲存值，安全降級為暫停狀態避免負數時間
        val nowElapsed = SystemClock.elapsedRealtime()
        val isRunning = rawRunning && startElapsed > 0L && startElapsed <= nowElapsed
        StopwatchState(
            isRunning = isRunning,
            startElapsedRealtime = if (isRunning) startElapsed else 0L,
            accumulatedMillis = accumulated,
            laps = laps
        )
    }

    val alarmsFlow: Flow<List<AlarmItem>> = appContext.clockToolsDataStore.data.map { prefs ->
        decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
    }

    val timersFlow: Flow<List<TimerItem>> = appContext.clockToolsDataStore.data.map { prefs ->
        decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), SystemClock.elapsedRealtime(), System.currentTimeMillis())
    }

    val settingsFlow: Flow<ClockToolsSettings> = appContext.clockToolsDataStore.data.map { prefs ->
        ClockToolsSettings(
            vibrateEnabled = prefs[KEY_TOOL_VIBRATE] ?: true,
            snoozeMinutes = (prefs[KEY_TOOL_SNOOZE_MINUTES] ?: 10).coerceIn(1, 30),
            gradualVolumeSeconds = (prefs[KEY_TOOL_GRADUAL_VOL_SEC] ?: 15).coerceIn(0, 60),
            defaultAlarmRingtoneUri = prefs[KEY_TOOL_ALARM_RINGTONE].orEmpty(),
            defaultTimerRingtoneUri = prefs[KEY_TOOL_TIMER_RINGTONE].orEmpty()
        )
    }

    /**
     * 彙總目前所有活躍中的計時工具（鬧鐘／計時器／碼錶三合一，2 項以上於 Widget 自動收合為圓形 Icon 列）。
     */
    val activeToolsSummaryFlow: Flow<ActiveToolsSummary> = combine(
        alarmsFlow,
        timersFlow,
        stopwatchFlow
    ) { alarms, timers, sw ->
        buildSummary(alarms, timers, sw)
    }

    suspend fun getStopwatchState(): StopwatchState = stopwatchFlow.first()

    suspend fun getAlarms(): List<AlarmItem> = alarmsFlow.first()

    suspend fun getTimers(): List<TimerItem> = timersFlow.first()

    suspend fun getActiveToolsSummary(): ActiveToolsSummary = activeToolsSummaryFlow.first()

    suspend fun startStopwatch(): StopwatchState {
        val now = SystemClock.elapsedRealtime()
        var updated = StopwatchState()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = readStopwatchFromPrefs(prefs, now)
            if (current.isRunning) {
                updated = current
                return@edit
            }
            updated = current.copy(
                isRunning = true,
                startElapsedRealtime = now
            )
            writeStopwatchToPrefs(prefs, updated)
        }
        onStopwatchStateChanged(updated)
        return updated
    }

    suspend fun pauseStopwatch(): StopwatchState {
        val now = SystemClock.elapsedRealtime()
        var updated = StopwatchState()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = readStopwatchFromPrefs(prefs, now)
            if (!current.isRunning) {
                updated = current
                return@edit
            }
            val total = current.currentElapsedMillis(now)
            updated = current.copy(
                isRunning = false,
                startElapsedRealtime = 0L,
                accumulatedMillis = total
            )
            writeStopwatchToPrefs(prefs, updated)
        }
        onStopwatchStateChanged(updated)
        return updated
    }

    suspend fun toggleStopwatch(): StopwatchState {
        val current = getStopwatchState()
        return if (current.isRunning) pauseStopwatch() else startStopwatch()
    }

    suspend fun resetStopwatch(): StopwatchState {
        val cleared = StopwatchState()
        appContext.clockToolsDataStore.edit { prefs ->
            writeStopwatchToPrefs(prefs, cleared)
        }
        onStopwatchStateChanged(cleared)
        return cleared
    }

    suspend fun recordStopwatchLap(): StopwatchState {
        val now = SystemClock.elapsedRealtime()
        var updated = StopwatchState()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = readStopwatchFromPrefs(prefs, now)
            if (!current.isRunning) {
                updated = current
                return@edit
            }
            val totalElapsed = current.currentElapsedMillis(now)
            val prevTotal = current.laps.firstOrNull()?.totalElapsedMillis ?: 0L
            val lapDuration = (totalElapsed - prevTotal).coerceAtLeast(0L)
            val newLap = StopwatchLap(
                lapNumber = current.laps.size + 1,
                lapDurationMillis = lapDuration,
                totalElapsedMillis = totalElapsed
            )
            val newLaps = listOf(newLap) + current.laps
            updated = current.copy(laps = newLaps)
            writeStopwatchToPrefs(prefs, updated)
        }
        onStopwatchStateChanged(updated)
        return updated
    }

    // ==========================================
    // 鬧鐘 CRUD、排程、前 30 分預告與響鈴控制
    // ==========================================

    suspend fun upsertAlarm(alarm: AlarmItem): List<AlarmItem> {
        var updatedList: List<AlarmItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            val exists = current.any { it.id == alarm.id }
            val next = if (exists) {
                current.map { if (it.id == alarm.id) alarm else it }
            } else {
                current + alarm
            }
            updatedList = next.sortedWith(compareBy<AlarmItem> { it.hour }.thenBy { it.minute }.thenBy { it.id })
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        onAlarmsChanged(updatedList)
        return updatedList
    }

    suspend fun toggleAlarmEnabled(alarmId: String, enabled: Boolean): List<AlarmItem> {
        var updatedList: List<AlarmItem> = emptyList()
        var wasRinging = false
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            updatedList = current.map { item ->
                if (item.id != alarmId) return@map item
                if (item.isRinging && !enabled) wasRinging = true
                item.copy(
                    enabled = enabled,
                    snoozeUntilMillis = 0L,
                    skipUntilMillis = if (enabled) 0L else item.skipUntilMillis,
                    isRinging = if (!enabled) false else item.isRinging
                )
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        if (!enabled) {
            ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
        }
        if (wasRinging) {
            ToolAlertService.dismissAlarmAlert(appContext, alarmId)
        }
        onAlarmsChanged(updatedList)
        return updatedList
    }

    suspend fun skipNextAlarmOccurrence(alarmId: String): List<AlarmItem> {
        val now = System.currentTimeMillis()
        var updatedList: List<AlarmItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            updatedList = current.map { item ->
                if (item.id != alarmId) return@map item
                val nextTrigger = item.nextTriggerWallClockMillis(now) ?: return@map item
                if (item.repeatDays.isEmpty()) {
                    // 單次鬧鐘「提前關閉／跳過」即直接關閉
                    item.copy(enabled = false, snoozeUntilMillis = 0L, skipUntilMillis = 0L, isRinging = false)
                } else {
                    item.copy(
                        snoozeUntilMillis = 0L,
                        skipUntilMillis = nextTrigger + 1_000L,
                        isRinging = false
                    )
                }
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
        onAlarmsChanged(updatedList)
        return updatedList
    }

    suspend fun pauseAlarmUntil(alarmId: String, pauseUntilMillis: Long): List<AlarmItem> {
        var updatedList: List<AlarmItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            updatedList = current.map { item ->
                if (item.id != alarmId) return@map item
                item.copy(
                    enabled = true,
                    snoozeUntilMillis = 0L,
                    skipUntilMillis = pauseUntilMillis.coerceAtLeast(0L)
                )
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
        onAlarmsChanged(updatedList)
        return updatedList
    }

    suspend fun deleteAlarm(alarmId: String): List<AlarmItem> {
        var updatedList: List<AlarmItem> = emptyList()
        var wasRinging = false
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            wasRinging = current.any { it.id == alarmId && it.isRinging }
            updatedList = current.filterNot { it.id == alarmId }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        ToolAlarmScheduler.cancelAlarm(appContext, alarmId)
        ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
        if (wasRinging) {
            ToolAlertService.dismissAlarmAlert(appContext, alarmId)
        }
        onAlarmsChanged(updatedList)
        return updatedList
    }

    /**
     * 前 30 分鐘預告排程觸發：若該鬧鐘仍啟用且即將在 35 分鐘內響鈴，發送靜音預告通知（附「提前關閉」按鈕）。
     */
    suspend fun handleAlarmUpcomingPreview(alarmId: String) {
        val now = System.currentTimeMillis()
        val alarm = getAlarms().firstOrNull { it.id == alarmId } ?: return
        if (!alarm.enabled || alarm.isRinging) {
            ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
            return
        }
        val nextTrigger = alarm.nextTriggerWallClockMillis(now) ?: return
        val delta = nextTrigger - now
        if (delta in 1L..(35 * 60_000L)) {
            ToolNotificationManager.showUpcomingAlarmNotification(appContext, alarm, nextTrigger)
        }
    }

    /**
     * AlarmManager 到點觸發鬧鐘響鈴。
     */
    suspend fun triggerAlarmRinging(alarmId: String): AlarmItem? {
        var target: AlarmItem? = null
        var updatedList: List<AlarmItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            updatedList = current.map { item ->
                if (item.id != alarmId || !item.enabled) return@map item
                val ringing = item.copy(
                    isRinging = true,
                    snoozeUntilMillis = 0L,
                    skipUntilMillis = 0L
                )
                target = ringing
                ringing
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
        onAlarmsChanged(updatedList)
        target?.let { alarm ->
            ToolAlertService.startAlarmAlert(
                context = appContext,
                alarmId = alarm.id,
                label = alarm.label,
                timeLabel = alarm.formattedTime(),
                ringtoneUri = alarm.ringtoneUri,
                vibrate = alarm.vibrate
            )
        }
        return target
    }

    suspend fun snoozeRingingAlarm(alarmId: String): List<AlarmItem> {
        val settings = settingsFlow.first()
        val snoozeTarget = System.currentTimeMillis() + settings.snoozeMinutes.coerceIn(1, 30) * 60_000L
        var updatedList: List<AlarmItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            updatedList = current.map { item ->
                if (item.id != alarmId) return@map item
                item.copy(
                    enabled = true,
                    isRinging = false,
                    snoozeUntilMillis = snoozeTarget
                )
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        ToolAlertService.dismissAlarmAlert(appContext, alarmId)
        onAlarmsChanged(updatedList)
        return updatedList
    }

    suspend fun dismissRingingAlarm(alarmId: String): List<AlarmItem> {
        var updatedList: List<AlarmItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty())
            updatedList = current.map { item ->
                if (item.id != alarmId) return@map item
                item.copy(
                    enabled = item.repeatDays.isNotEmpty(),
                    isRinging = false,
                    snoozeUntilMillis = 0L,
                    skipUntilMillis = 0L
                )
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updatedList)
        }
        ToolAlertService.dismissAlarmAlert(appContext, alarmId)
        ToolNotificationManager.cancelUpcomingAlarmNotification(appContext, alarmId)
        onAlarmsChanged(updatedList)
        return updatedList
    }

    suspend fun handleTimeOrTimezoneChanged() {
        val alarms = getAlarms()
        ToolAlarmScheduler.syncAllAlarmSchedules(appContext, alarms)
        refreshAllWidgets()
    }

    suspend fun createTimer(
        durationMillis: Long,
        label: String = "",
        autoStart: Boolean = true
    ): TimerItem {
        val safeDuration = durationMillis.coerceAtLeast(1_000L)
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val item = TimerItem(
            id = UUID.randomUUID().toString(),
            label = label.trim(),
            initialDurationMillis = safeDuration,
            remainingMillis = safeDuration,
            endElapsedRealtime = if (autoStart) nowElapsed + safeDuration else 0L,
            endWallClockMillis = if (autoStart) nowWall + safeDuration else 0L,
            isRunning = autoStart,
            isRinging = false
        )
        var updatedList: List<TimerItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            updatedList = listOf(item) + current
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        onTimersChanged(updatedList)
        return item
    }

    suspend fun toggleTimer(timerId: String): List<TimerItem> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var updatedList: List<TimerItem> = emptyList()
        var dismissedAlert = false
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            updatedList = current.map { item ->
                if (item.id != timerId) return@map item
                when {
                    item.isRinging -> {
                        dismissedAlert = true
                        item.copy(
                            isRinging = false,
                            isRunning = false,
                            remainingMillis = item.initialDurationMillis,
                            endElapsedRealtime = 0L,
                            endWallClockMillis = 0L
                        )
                    }
                    item.isRunning -> {
                        val rem = item.currentRemainingMillis(nowElapsed)
                        item.copy(
                            isRunning = false,
                            remainingMillis = rem,
                            endElapsedRealtime = 0L,
                            endWallClockMillis = 0L
                        )
                    }
                    else -> {
                        val baseRem = if (item.remainingMillis <= 0L) item.initialDurationMillis else item.remainingMillis
                        item.copy(
                            isRunning = true,
                            isRinging = false,
                            remainingMillis = baseRem,
                            endElapsedRealtime = nowElapsed + baseRem,
                            endWallClockMillis = nowWall + baseRem
                        )
                    }
                }
            }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        if (dismissedAlert) {
            ToolAlertService.dismissTimerAlert(appContext, timerId)
        }
        onTimersChanged(updatedList)
        return updatedList
    }

    suspend fun addOneMinuteToTimer(timerId: String): List<TimerItem> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var updatedList: List<TimerItem> = emptyList()
        var wasRinging = false
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            updatedList = current.map { item ->
                if (item.id != timerId) return@map item
                if (item.isRinging) {
                    wasRinging = true
                    val nextRem = 60_000L
                    item.copy(
                        initialDurationMillis = maxOf(item.initialDurationMillis, nextRem),
                        remainingMillis = nextRem,
                        endElapsedRealtime = nowElapsed + nextRem,
                        endWallClockMillis = nowWall + nextRem,
                        isRunning = true,
                        isRinging = false
                    )
                } else if (item.isRunning) {
                    val curRem = item.currentRemainingMillis(nowElapsed)
                    val nextRem = curRem + 60_000L
                    item.copy(
                        initialDurationMillis = maxOf(item.initialDurationMillis, nextRem),
                        remainingMillis = nextRem,
                        endElapsedRealtime = nowElapsed + nextRem,
                        endWallClockMillis = nowWall + nextRem,
                        isRunning = true
                    )
                } else {
                    val nextRem = item.remainingMillis.coerceAtLeast(0L) + 60_000L
                    item.copy(
                        initialDurationMillis = maxOf(item.initialDurationMillis, nextRem),
                        remainingMillis = nextRem
                    )
                }
            }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        if (wasRinging) {
            ToolAlertService.dismissTimerAlert(appContext, timerId)
        }
        onTimersChanged(updatedList)
        return updatedList
    }

    suspend fun resetTimer(timerId: String): List<TimerItem> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var updatedList: List<TimerItem> = emptyList()
        var wasRinging = false
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            updatedList = current.map { item ->
                if (item.id != timerId) return@map item
                if (item.isRinging) wasRinging = true
                item.copy(
                    remainingMillis = item.initialDurationMillis,
                    endElapsedRealtime = 0L,
                    endWallClockMillis = 0L,
                    isRunning = false,
                    isRinging = false
                )
            }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        ToolAlarmScheduler.cancelTimerExpiry(appContext, timerId)
        if (wasRinging) {
            ToolAlertService.dismissTimerAlert(appContext, timerId)
        }
        onTimersChanged(updatedList)
        return updatedList
    }

    suspend fun updateTimerLabel(timerId: String, newLabel: String): List<TimerItem> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var updatedList: List<TimerItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            updatedList = current.map { item ->
                if (item.id == timerId) item.copy(label = newLabel.trim()) else item
            }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        onTimersChanged(updatedList)
        return updatedList
    }

    suspend fun deleteTimer(timerId: String): List<TimerItem> {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var updatedList: List<TimerItem> = emptyList()
        var wasRinging = false
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            wasRinging = current.any { it.id == timerId && it.isRinging }
            updatedList = current.filterNot { it.id == timerId }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        ToolAlarmScheduler.cancelTimerExpiry(appContext, timerId)
        if (wasRinging) {
            ToolAlertService.dismissTimerAlert(appContext, timerId)
        }
        onTimersChanged(updatedList)
        return updatedList
    }

    /**
     * AlarmManager 到點觸發：將目標計時器標記為響鈴中，並啟動前景響鈴服務。
     */
    suspend fun markTimerRinging(timerId: String): TimerItem? {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var target: TimerItem? = null
        var updatedList: List<TimerItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val current = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), nowElapsed, nowWall)
            updatedList = current.map { item ->
                if (item.id != timerId) return@map item
                // 若計時器已被使用者暫停或加時（尚未到點），忽略過期廣播
                if (!item.isRunning && !item.isRinging) return@map item
                if (item.isRunning && item.currentRemainingMillis(nowElapsed) > 1_500L) return@map item
                val ringing = item.copy(
                    isRunning = false,
                    isRinging = true,
                    remainingMillis = 0L,
                    endElapsedRealtime = 0L,
                    endWallClockMillis = 0L
                )
                target = ringing
                ringing
            }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedList)
        }
        onTimersChanged(updatedList)
        target?.let { ringingItem ->
            ToolAlertService.startTimerAlert(appContext, ringingItem.id, ringingItem.label)
        }
        return target
    }

    suspend fun stopRingingTimer(timerId: String): List<TimerItem> {
        return resetTimer(timerId)
    }

    suspend fun handleDeviceBoot() {
        val now = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        var updatedSw = StopwatchState()
        var updatedTimers: List<TimerItem> = emptyList()
        appContext.clockToolsDataStore.edit { prefs ->
            val rawRunning = prefs[KEY_SW_RUNNING] ?: false
            val startElapsed = prefs[KEY_SW_START_ELAPSED] ?: 0L
            val accumulated = (prefs[KEY_SW_ACCUMULATED] ?: 0L).coerceAtLeast(0L)
            val laps = decodeLaps(prefs[KEY_SW_LAPS_JSON].orEmpty())
            updatedSw = if (rawRunning && startElapsed > now) {
                StopwatchState(
                    isRunning = false,
                    startElapsedRealtime = 0L,
                    accumulatedMillis = accumulated,
                    laps = laps
                ).also { writeStopwatchToPrefs(prefs, it) }
            } else {
                StopwatchState(
                    isRunning = rawRunning && startElapsed > 0L,
                    startElapsedRealtime = if (rawRunning && startElapsed > 0L) startElapsed else 0L,
                    accumulatedMillis = accumulated,
                    laps = laps
                )
            }

            // 重開機後依據 endWallClockMillis 還原進行中倒數計時器的剩餘時間與排程
            val decodedTimers = decodeTimers(prefs[KEY_TIMERS_JSON].orEmpty(), now, nowWall)
            updatedTimers = decodedTimers.map { item ->
                if (item.isRunning && item.endWallClockMillis > 0L) {
                    val rem = item.endWallClockMillis - nowWall
                    if (rem > 1_000L) {
                        item.copy(
                            remainingMillis = rem,
                            endElapsedRealtime = now + rem,
                            isRunning = true,
                            isRinging = false
                        )
                    } else {
                        item.copy(
                            remainingMillis = item.initialDurationMillis,
                            endElapsedRealtime = 0L,
                            endWallClockMillis = 0L,
                            isRunning = false,
                            isRinging = false
                        )
                    }
                } else if (item.isRinging) {
                    item.copy(
                        remainingMillis = item.initialDurationMillis,
                        isRunning = false,
                        isRinging = false
                    )
                } else {
                    item
                }
            }
            prefs[KEY_TIMERS_JSON] = encodeTimers(updatedTimers)

            // 清除重開機前遺留的響鈴中旗標並重排所有啟用中的鬧鐘
            val decodedAlarms = decodeAlarms(prefs[KEY_ALARMS_JSON].orEmpty()).map { alarm ->
                if (alarm.isRinging) alarm.copy(isRinging = false) else alarm
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(decodedAlarms)
        }
        val restoredAlarms = getAlarms()
        ToolNotificationManager.syncStopwatchNotification(appContext, updatedSw)
        ToolAlarmScheduler.syncAllTimerSchedules(appContext, updatedTimers)
        ToolNotificationManager.syncTimerNotifications(appContext, updatedTimers)
        ToolAlarmScheduler.syncAllAlarmSchedules(appContext, restoredAlarms)
        refreshAllWidgets()
    }

    suspend fun updateSettings(transform: (ClockToolsSettings) -> ClockToolsSettings) {
        appContext.clockToolsDataStore.edit { prefs ->
            val current = ClockToolsSettings(
                vibrateEnabled = prefs[KEY_TOOL_VIBRATE] ?: true,
                snoozeMinutes = (prefs[KEY_TOOL_SNOOZE_MINUTES] ?: 10).coerceIn(1, 30),
                gradualVolumeSeconds = (prefs[KEY_TOOL_GRADUAL_VOL_SEC] ?: 15).coerceIn(0, 60),
                defaultAlarmRingtoneUri = prefs[KEY_TOOL_ALARM_RINGTONE].orEmpty(),
                defaultTimerRingtoneUri = prefs[KEY_TOOL_TIMER_RINGTONE].orEmpty()
            )
            val next = transform(current)
            prefs[KEY_TOOL_VIBRATE] = next.vibrateEnabled
            prefs[KEY_TOOL_SNOOZE_MINUTES] = next.snoozeMinutes.coerceIn(1, 30)
            prefs[KEY_TOOL_GRADUAL_VOL_SEC] = next.gradualVolumeSeconds.coerceIn(0, 60)
            prefs[KEY_TOOL_ALARM_RINGTONE] = next.defaultAlarmRingtoneUri
            prefs[KEY_TOOL_TIMER_RINGTONE] = next.defaultTimerRingtoneUri
        }
    }

    private suspend fun onStopwatchStateChanged(state: StopwatchState) {
        ToolNotificationManager.syncStopwatchNotification(appContext, state)
        refreshAllWidgets()
    }

    private suspend fun onTimersChanged(timers: List<TimerItem>) {
        ToolAlarmScheduler.syncAllTimerSchedules(appContext, timers)
        ToolNotificationManager.syncTimerNotifications(appContext, timers)
        refreshAllWidgets()
    }

    private suspend fun onAlarmsChanged(alarms: List<AlarmItem>) {
        ToolAlarmScheduler.syncAllAlarmSchedules(appContext, alarms)
        refreshAllWidgets()
    }

    private suspend fun refreshAllWidgets() {
        try {
            DeskClockGlanceWidget().updateAll(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh widgets after tool state change", e)
        }
    }

    private fun buildSummary(
        alarms: List<AlarmItem>,
        timers: List<TimerItem>,
        sw: StopwatchState
    ): ActiveToolsSummary {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val entries = mutableListOf<ActiveToolEntry>()

        // 1. 鬧鐘：優先挑選響鈴中 -> 最快即將響鈴的已啟用鬧鐘
        val ringingAlarm = alarms.firstOrNull { it.isRinging }
        val nextAlarmPair = alarms
            .mapNotNull { alarm -> alarm.nextTriggerWallClockMillis(nowWall)?.let { triggerMs -> alarm to triggerMs } }
            .minByOrNull { it.second }

        if (ringingAlarm != null) {
            entries.add(
                ActiveToolEntry(
                    kind = ActiveToolKind.ALARM,
                    isRunning = false,
                    staticLabel = ringingAlarm.formattedTime(),
                    secondaryStaticLabel = "-0:00",
                    targetTab = ClockToolTab.ALARM
                )
            )
        } else if (nextAlarmPair != null) {
            val (alarm, triggerMs) = nextAlarmPair
            val ringTimeLabel = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                .format(java.util.Date(triggerMs))
            val remainingLabel = formatAlarmRemainingBadge(triggerMs - nowWall)
            entries.add(
                ActiveToolEntry(
                    kind = ActiveToolKind.ALARM,
                    isRunning = false,
                    staticLabel = ringTimeLabel,
                    secondaryStaticLabel = remainingLabel,
                    targetTab = ClockToolTab.ALARM
                )
            )
        }

        // 2. 計時器：優先挑選響鈴中 -> 最快到點的運作中計時器 -> 暫停中的計時器
        val ringingTimer = timers.firstOrNull { it.isRinging }
        val soonestRunningTimer = timers
            .filter { it.isRunning && it.currentRemainingMillis(nowElapsed) > 0L }
            .minByOrNull { it.endElapsedRealtime }
        val pausedTimer = timers.firstOrNull { !it.isRunning && !it.isRinging && it.isActiveForBadge }

        val primaryTimer = ringingTimer ?: soonestRunningTimer ?: pausedTimer
        if (primaryTimer != null) {
            val rem = primaryTimer.currentRemainingMillis(nowElapsed)
            val endTimeLabel = if (primaryTimer.isRunning && rem > 0L) {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                    .format(java.util.Date(nowWall + rem))
            } else {
                ""
            }
            entries.add(
                ActiveToolEntry(
                    kind = ActiveToolKind.TIMER,
                    isRunning = primaryTimer.isRunning && rem > 0L,
                    chronometerBaseElapsedRealtime = if (primaryTimer.isRunning && rem > 0L) {
                        primaryTimer.endElapsedRealtime
                    } else {
                        null
                    },
                    isCountDown = true,
                    staticLabel = if (primaryTimer.isRinging) "00:00" else formatTimerMillis(rem),
                    secondaryStaticLabel = endTimeLabel,
                    targetTab = ClockToolTab.TIMER,
                    entityId = primaryTimer.id
                )
            )
        }

        // 3. 碼錶
        if (sw.isActive) {
            val elapsed = sw.currentElapsedMillis(nowElapsed)
            entries.add(
                ActiveToolEntry(
                    kind = ActiveToolKind.STOPWATCH,
                    isRunning = sw.isRunning,
                    chronometerBaseElapsedRealtime = if (sw.isRunning) nowElapsed - elapsed else null,
                    isCountDown = false,
                    staticLabel = formatStopwatchMillis(elapsed, includeCentiseconds = false),
                    targetTab = ClockToolTab.STOPWATCH
                )
            )
        }
        return ActiveToolsSummary(entries = entries)
    }

    private fun readStopwatchFromPrefs(
        prefs: androidx.datastore.preferences.core.Preferences,
        nowElapsed: Long
    ): StopwatchState {
        val rawRunning = prefs[KEY_SW_RUNNING] ?: false
        val startElapsed = prefs[KEY_SW_START_ELAPSED] ?: 0L
        val accumulated = (prefs[KEY_SW_ACCUMULATED] ?: 0L).coerceAtLeast(0L)
        val laps = decodeLaps(prefs[KEY_SW_LAPS_JSON].orEmpty())
        val isRunning = rawRunning && startElapsed > 0L && startElapsed <= nowElapsed
        return StopwatchState(
            isRunning = isRunning,
            startElapsedRealtime = if (isRunning) startElapsed else 0L,
            accumulatedMillis = accumulated,
            laps = laps
        )
    }

    private fun writeStopwatchToPrefs(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        state: StopwatchState
    ) {
        prefs[KEY_SW_RUNNING] = state.isRunning
        prefs[KEY_SW_START_ELAPSED] = state.startElapsedRealtime
        prefs[KEY_SW_ACCUMULATED] = state.accumulatedMillis.coerceAtLeast(0L)
        prefs[KEY_SW_LAPS_JSON] = encodeLaps(state.laps)
    }

    private fun encodeLaps(laps: List<StopwatchLap>): String {
        val arr = JSONArray()
        laps.forEach { lap ->
            arr.put(
                JSONObject().apply {
                    put("n", lap.lapNumber)
                    put("d", lap.lapDurationMillis)
                    put("t", lap.totalElapsedMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeLaps(json: String): List<StopwatchLap> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        StopwatchLap(
                            lapNumber = obj.optInt("n", arr.length() - i),
                            lapDurationMillis = obj.optLong("d", 0L).coerceAtLeast(0L),
                            totalElapsedMillis = obj.optLong("t", 0L).coerceAtLeast(0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeTimers(timers: List<TimerItem>): String {
        val arr = JSONArray()
        timers.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("l", t.label)
                    put("init", t.initialDurationMillis)
                    put("rem", t.remainingMillis)
                    put("endE", t.endElapsedRealtime)
                    put("endW", t.endWallClockMillis)
                    put("run", t.isRunning)
                    put("ring", t.isRinging)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeTimers(
        json: String,
        nowElapsed: Long,
        nowWall: Long
    ): List<TimerItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val initMs = obj.optLong("init", 60_000L).coerceAtLeast(1_000L)
                    val remMs = obj.optLong("rem", initMs).coerceAtLeast(0L)
                    val endE = obj.optLong("endE", 0L)
                    val endW = obj.optLong("endW", 0L)
                    val rawRun = obj.optBoolean("run", false)
                    val rawRing = obj.optBoolean("ring", false)

                    // 若剛重開機導致 endElapsedRealtime 與當前系統時間大幅不符，用 endWallClockMillis 安全修正
                    val safeEndE = if (rawRun && endW > 0L) {
                        val wallRem = (endW - nowWall).coerceAtLeast(0L)
                        val elapsedRem = (endE - nowElapsed).coerceAtLeast(0L)
                        if (kotlin.math.abs(wallRem - elapsedRem) > 5_000L && wallRem > 0L) {
                            nowElapsed + wallRem
                        } else {
                            endE
                        }
                    } else {
                        endE
                    }

                    add(
                        TimerItem(
                            id = id,
                            label = obj.optString("l", ""),
                            initialDurationMillis = initMs,
                            remainingMillis = remMs,
                            endElapsedRealtime = if (rawRun) safeEndE else 0L,
                            endWallClockMillis = if (rawRun) endW else 0L,
                            isRunning = rawRun && !rawRing,
                            isRinging = rawRing
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeAlarms(alarms: List<AlarmItem>): String {
        val arr = JSONArray()
        alarms.forEach { a ->
            val daysArr = JSONArray()
            a.repeatDays.sorted().forEach { daysArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("h", a.hour)
                    put("m", a.minute)
                    put("en", a.enabled)
                    put("days", daysArr)
                    put("l", a.label)
                    put("uri", a.ringtoneUri)
                    put("rt", a.ringtoneTitle)
                    put("vib", a.vibrate)
                    put("skip", a.skipUntilMillis)
                    put("snz", a.snoozeUntilMillis)
                    put("ring", a.isRinging)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeAlarms(json: String): List<AlarmItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val daysArr = obj.optJSONArray("days")
                    val days = mutableSetOf<Int>()
                    if (daysArr != null) {
                        for (j in 0 until daysArr.length()) {
                            val d = daysArr.optInt(j, -1)
                            if (d in java.util.Calendar.SUNDAY..java.util.Calendar.SATURDAY) {
                                days.add(d)
                            }
                        }
                    }
                    add(
                        AlarmItem(
                            id = id,
                            hour = obj.optInt("h", 8).coerceIn(0, 23),
                            minute = obj.optInt("m", 0).coerceIn(0, 59),
                            enabled = obj.optBoolean("en", true),
                            repeatDays = days,
                            label = obj.optString("l", ""),
                            ringtoneUri = obj.optString("uri", ""),
                            ringtoneTitle = obj.optString("rt", ""),
                            vibrate = obj.optBoolean("vib", true),
                            skipUntilMillis = obj.optLong("skip", 0L).coerceAtLeast(0L),
                            snoozeUntilMillis = obj.optLong("snz", 0L).coerceAtLeast(0L),
                            isRinging = obj.optBoolean("ring", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

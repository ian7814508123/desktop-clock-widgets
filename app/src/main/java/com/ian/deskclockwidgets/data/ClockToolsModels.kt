package com.ian.deskclockwidgets.data

import android.os.SystemClock
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 代表「靜音」鈴聲的哨兵 URI 值
 */
const val RINGTONE_URI_SILENT: String = "silent"

/**
 * 主 APP 漢堡選單工具中心 4 分頁定義（與 Deep Link 路由鍵同步）
 */
enum class ClockToolTab(val index: Int, val routeKey: String) {
    ALARM(0, "alarm"),
    TIMER(1, "timer"),
    STOPWATCH(2, "stopwatch"),
    SETTINGS(3, "settings");

    companion object {
        fun fromRouteKey(key: String?): ClockToolTab? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.routeKey.equals(key, ignoreCase = true) }
        }

        fun fromIndex(index: Int): ClockToolTab {
            return entries.firstOrNull { it.index == index } ?: SETTINGS
        }
    }
}

/**
 * 桌面 Widget 右下角工具狀態膠囊／Icon 配色模式
 */
enum class ToolBadgeColorMode {
    SEMANTIC,    // 鬧紅 / 計綠 / 碼藍 語意預設辨識色
    FOLLOW_TEXT, // 跟隨角落日期字體色
    CUSTOM       // 自訂調色盤色碼
}

/**
 * 桌面 Widget 單項鬧鐘膠囊時間顯示模式
 */
enum class AlarmBadgeDisplayMode {
    RING_TIME, // 顯示響鈴時間（例如 07:00）
    REMAINING  // 顯示距離響鈴剩餘時間（例如 -1:30）
}

/**
 * 桌面 Widget 單項計時器膠囊時間顯示模式
 */
enum class TimerBadgeDisplayMode {
    REMAINING, // 顯示剩餘倒數時間（例如 04:30，使用原生倒數 Chronometer）
    END_TIME   // 顯示預計結束時刻（例如 14:35）
}

/**
 * 運作中之計時工具類別（對應設計草圖：鬧紅 / 計綠 / 碼藍）
 */
enum class ActiveToolKind(
    val targetTab: ClockToolTab,
    val semanticColorArgb: Int
) {
    ALARM(ClockToolTab.ALARM, 0xFFF26D7D.toInt()),
    TIMER(ClockToolTab.TIMER, 0xFF5DAC81.toInt()),
    STOPWATCH(ClockToolTab.STOPWATCH, 0xFF64B5F6.toInt())
}

/**
 * 單一鬧鐘資料模型（支援星期重複、跳過下一次／區間暫停、系統鈴聲、震動、貪睡與響鈴狀態）
 */
data class AlarmItem(
    val id: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val repeatDays: Set<Int> = emptySet(), // Calendar.SUNDAY (1) .. Calendar.SATURDAY (7)
    val label: String = "",
    val ringtoneUri: String = "",          // 空字串＝系統預設鬧鐘鈴聲；RINGTONE_URI_SILENT＝靜音
    val ringtoneTitle: String = "",
    val vibrate: Boolean = true,
    val skipUntilMillis: Long = 0L,        // > 0 時略過該時間點（含）之前的響鈴
    val snoozeUntilMillis: Long = 0L,      // > now 時為貪睡倒數目標時間
    val isRinging: Boolean = false
) {
    fun formattedTime(): String = String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun isPaused(nowMillis: Long = System.currentTimeMillis()): Boolean =
        enabled && skipUntilMillis > nowMillis

    fun isSnoozed(nowMillis: Long = System.currentTimeMillis()): Boolean =
        enabled && snoozeUntilMillis > nowMillis

    /**
     * 計算下一次實際響鈴的 Epoch 毫秒；停用時回傳 null。
     */
    fun nextTriggerWallClockMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (!enabled) return null
        if (snoozeUntilMillis > nowMillis) return snoozeUntilMillis

        val effectiveNow = maxOf(nowMillis, skipUntilMillis)
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = effectiveNow
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (repeatDays.isEmpty()) {
            if (cal.timeInMillis <= effectiveNow) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }

        // 重複鬧鐘：從 effectiveNow 當天起往後掃描最多 8 天找到最早符合星期且晚於 effectiveNow 的觸發點
        for (dayOffset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply {
                if (dayOffset > 0) add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val dow = candidate.get(Calendar.DAY_OF_WEEK)
            if (dow in repeatDays && candidate.timeInMillis > effectiveNow) {
                return candidate.timeInMillis
            }
        }
        return null
    }
}

/**
 * 單一倒數計時器資料模型（運行中以單調時鐘 endElapsedRealtime 計算，避免手動改時間造成偏差）
 */
data class TimerItem(
    val id: String,
    val label: String = "",
    val initialDurationMillis: Long,
    val remainingMillis: Long = initialDurationMillis,
    val endElapsedRealtime: Long = 0L,
    val endWallClockMillis: Long = 0L,
    val isRunning: Boolean = false,
    val isRinging: Boolean = false
) {
    /**
     * 是否應於桌面 Widget 右下角呈現狀態（運作中、響鈴中或已開始倒數但暫停）
     */
    val isActiveForBadge: Boolean
        get() = isRunning || isRinging || (remainingMillis in 1L until initialDurationMillis)

    fun currentRemainingMillis(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        return when {
            isRinging -> 0L
            isRunning -> (endElapsedRealtime - nowElapsedRealtime).coerceAtLeast(0L)
            else -> remainingMillis.coerceAtLeast(0L)
        }
    }

    fun progressFraction(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Float {
        if (initialDurationMillis <= 0L) return 0f
        return (currentRemainingMillis(nowElapsedRealtime).toFloat() / initialDurationMillis.toFloat())
            .coerceIn(0f, 1f)
    }
}

/**
 * 碼錶單圈紀錄
 */
data class StopwatchLap(
    val lapNumber: Int,
    val lapDurationMillis: Long,
    val totalElapsedMillis: Long
)

/**
 * 碼錶持久化狀態（使用單調時鐘 elapsedRealtime，退到背景零耗電）
 */
data class StopwatchState(
    val isRunning: Boolean = false,
    val startElapsedRealtime: Long = 0L,
    val accumulatedMillis: Long = 0L,
    val laps: List<StopwatchLap> = emptyList()
) {
    val isActive: Boolean
        get() = isRunning || accumulatedMillis > 0L

    fun currentElapsedMillis(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        return if (isRunning) {
            val delta = (nowElapsedRealtime - startElapsedRealtime).coerceAtLeast(0L)
            accumulatedMillis + delta
        } else {
            accumulatedMillis
        }
    }

    fun chronometerBaseElapsedRealtime(nowElapsedRealtime: Long = SystemClock.elapsedRealtime()): Long {
        return nowElapsedRealtime - currentElapsedMillis(nowElapsedRealtime)
    }
}

/**
 * 鬧鐘／計時器／通知偏好設定（Phase 1 先建置設定欄位，供設定頁與後續 Phase 2/3 共用）
 */
data class ClockToolsSettings(
    val vibrateEnabled: Boolean = true,
    val snoozeMinutes: Int = 10,
    val gradualVolumeSeconds: Int = 15,
    val defaultAlarmRingtoneUri: String = "",
    val defaultTimerRingtoneUri: String = ""
)

/**
 * 單一活躍工具摘要（供桌面 Widget 自適應膠囊 / 多項收合圓形 Icon 渲染使用）
 */
data class ActiveToolEntry(
    val kind: ActiveToolKind,
    val isRunning: Boolean,
    val chronometerBaseElapsedRealtime: Long? = null,
    val isCountDown: Boolean = false,
    val staticLabel: String = "",
    val secondaryStaticLabel: String = "",
    val targetTab: ClockToolTab = kind.targetTab,
    val entityId: String = ""
)

/**
 * 桌面 Widget 訂閱的工具狀態總覽
 */
data class ActiveToolsSummary(
    val entries: List<ActiveToolEntry> = emptyList()
) {
    val count: Int get() = entries.size
    val isEmpty: Boolean get() = entries.isEmpty()
    val singleEntry: ActiveToolEntry? get() = entries.singleOrNull()
}

/**
 * 鬧鐘膠囊剩餘時間格式化（例如 -1:30、-0:25、-2d 3h），供 Widget 剩餘時間模式使用
 */
fun formatAlarmRemainingBadge(remainingMillis: Long): String {
    val safeMs = remainingMillis.coerceAtLeast(0L)
    val totalMinutes = if (safeMs == 0L) 0L else (safeMs + 59_999L) / 60_000L
    val totalHours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return if (totalHours >= 24L) {
        val days = totalHours / 24L
        val remHours = totalHours % 24L
        if (remHours > 0L) "-${days}d ${remHours}h" else "-${days}d"
    } else {
        String.format(Locale.US, "-%d:%02d", totalHours, mins)
    }
}

/**
 * 倒數計時器毫秒格式化（無條件進位至整秒，避免剩 0.2 秒時提前顯示 00:00；格式 H:MM:SS 或 MM:SS）
 */
fun formatTimerMillis(remainingMillis: Long): String {
    val safeMs = remainingMillis.coerceAtLeast(0L)
    val totalSeconds = if (safeMs == 0L) 0L else (safeMs + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/**
 * 將數字鍵盤最多 6 位輸入字串（HHMMSS 右對齊，如 "1500" -> 15 分 00 秒）轉為毫秒。
 */
fun parseTimerDigitsToMillis(rawDigits: String): Long {
    val digits = rawDigits.filter { it.isDigit() }.takeLast(6).padStart(6, '0')
    val hours = digits.substring(0, 2).toLongOrNull() ?: 0L
    val minutes = digits.substring(2, 4).toLongOrNull() ?: 0L
    val seconds = digits.substring(4, 6).toLongOrNull() ?: 0L
    return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L
}

/**
 * 碼錶毫秒格式化（MM:SS.cc 或 H:MM:SS.cc）
 */
fun formatStopwatchMillis(elapsedMillis: Long, includeCentiseconds: Boolean = true): String {
    val safeMs = elapsedMillis.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val centis = (safeMs % 1000L) / 10L

    return if (includeCentiseconds) {
        if (hours > 0L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
        }
    } else {
        if (hours > 0L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

package com.ian.deskclockwidgets.data

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockToolsModelsTest {

    @Test
    fun formatStopwatchMillis_formatsMinutesSecondsCentiseconds() {
        assertEquals("00:00.00", formatStopwatchMillis(0L, includeCentiseconds = true))
        assertEquals("00:02.22", formatStopwatchMillis(2_225L, includeCentiseconds = true))
        assertEquals("01:05.09", formatStopwatchMillis(65_099L, includeCentiseconds = true))
        assertEquals("1:02:03.45", formatStopwatchMillis(3_723_456L, includeCentiseconds = true))
    }

    @Test
    fun formatStopwatchMillis_withoutCentiseconds() {
        assertEquals("00:00", formatStopwatchMillis(0L, includeCentiseconds = false))
        assertEquals("00:30", formatStopwatchMillis(30_999L, includeCentiseconds = false))
        assertEquals("1:00:05", formatStopwatchMillis(3_605_000L, includeCentiseconds = false))
    }

    @Test
    fun stopwatchState_computesElapsedAndChronometerBase() {
        val idle = StopwatchState()
        assertFalse(idle.isActive)
        assertEquals(0L, idle.currentElapsedMillis(nowElapsedRealtime = 10_000L))

        val running = StopwatchState(
            isRunning = true,
            startElapsedRealtime = 10_000L,
            accumulatedMillis = 5_000L
        )
        assertTrue(running.isActive)
        assertEquals(8_500L, running.currentElapsedMillis(nowElapsedRealtime = 13_500L))
        assertEquals(5_000L, running.chronometerBaseElapsedRealtime(nowElapsedRealtime = 13_500L))

        // Guard against clock/boot skew where now < startElapsedRealtime
        assertEquals(5_000L, running.currentElapsedMillis(nowElapsedRealtime = 2_000L))
    }

    @Test
    fun clockToolTab_routeParsing() {
        assertEquals(ClockToolTab.ALARM, ClockToolTab.fromRouteKey("alarm"))
        assertEquals(ClockToolTab.TIMER, ClockToolTab.fromRouteKey("TIMER"))
        assertEquals(ClockToolTab.STOPWATCH, ClockToolTab.fromRouteKey("stopwatch"))
        assertEquals(ClockToolTab.SETTINGS, ClockToolTab.fromRouteKey("settings"))
        assertNull(ClockToolTab.fromRouteKey("unknown"))
        assertNull(ClockToolTab.fromRouteKey(null))
    }

    @Test
    fun formatTimerMillis_roundsUpToWholeSecond() {
        assertEquals("00:00", formatTimerMillis(0L))
        assertEquals("00:01", formatTimerMillis(1L))
        assertEquals("00:01", formatTimerMillis(999L))
        assertEquals("00:01", formatTimerMillis(1_000L))
        assertEquals("05:00", formatTimerMillis(300_000L))
        assertEquals("1:00:01", formatTimerMillis(3_600_500L))
    }

    @Test
    fun parseTimerDigitsToMillis_parsesRightAlignedHhMmSs() {
        assertEquals(0L, parseTimerDigitsToMillis(""))
        assertEquals(30_000L, parseTimerDigitsToMillis("30"))
        assertEquals(90_000L, parseTimerDigitsToMillis("130"))
        assertEquals(900_000L, parseTimerDigitsToMillis("1500"))
        assertEquals(5_430_000L, parseTimerDigitsToMillis("13030"))
    }

    @Test
    fun timerItem_computesRemainingProgressAndBadgeActivity() {
        val resetTimer = TimerItem(
            id = "t1",
            initialDurationMillis = 60_000L,
            remainingMillis = 60_000L,
            isRunning = false,
            isRinging = false
        )
        assertFalse(resetTimer.isActiveForBadge)
        assertEquals(1f, resetTimer.progressFraction(nowElapsedRealtime = 10_000L), 0.001f)

        val runningTimer = resetTimer.copy(
            isRunning = true,
            endElapsedRealtime = 40_000L
        )
        assertTrue(runningTimer.isActiveForBadge)
        assertEquals(30_000L, runningTimer.currentRemainingMillis(nowElapsedRealtime = 10_000L))
        assertEquals(0.5f, runningTimer.progressFraction(nowElapsedRealtime = 10_000L), 0.001f)

        val pausedMidway = resetTimer.copy(
            remainingMillis = 20_000L,
            isRunning = false
        )
        assertTrue(pausedMidway.isActiveForBadge)

        val ringingTimer = resetTimer.copy(
            remainingMillis = 0L,
            isRunning = false,
            isRinging = true
        )
        assertTrue(ringingTimer.isActiveForBadge)
        assertEquals(0L, ringingTimer.currentRemainingMillis(nowElapsedRealtime = 99_000L))
    }

    @Test
    fun activeToolsSummary_exposesSingleEntryOnlyWhenExactlyOneActive() {
        val timerEntry = ActiveToolEntry(kind = ActiveToolKind.TIMER, isRunning = true, staticLabel = "04:59")
        val swEntry = ActiveToolEntry(kind = ActiveToolKind.STOPWATCH, isRunning = true, staticLabel = "00:12")

        val single = ActiveToolsSummary(listOf(timerEntry))
        assertEquals(1, single.count)
        assertEquals(timerEntry, single.singleEntry)

        val multi = ActiveToolsSummary(listOf(timerEntry, swEntry))
        assertEquals(2, multi.count)
        assertNull(multi.singleEntry)
    }

    @Test
    fun alarmItem_computesNextTriggerForOnceRepeatSkipAndSnooze() {
        val tz = TimeZone.getTimeZone("UTC")
        // 2026-12-08 (Tuesday) 08:00:00 UTC
        val nowCal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.DECEMBER, 8, 8, 0, 0)
        }
        val now = nowCal.timeInMillis

        // 1. One-time alarm later today (09:30)
        val todayAlarm = AlarmItem(id = "a1", hour = 9, minute = 30, enabled = true)
        val todayNext = todayAlarm.nextTriggerWallClockMillis(now, tz)
        assertNotNull(todayNext)
        val todayNextCal = Calendar.getInstance(tz).apply { timeInMillis = todayNext!! }
        assertEquals(8, todayNextCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, todayNextCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, todayNextCal.get(Calendar.MINUTE))

        // 2. One-time alarm earlier today (07:00) -> rolls over to tomorrow (Dec 9)
        val tomorrowAlarm = AlarmItem(id = "a2", hour = 7, minute = 0, enabled = true)
        val tomorrowNext = tomorrowAlarm.nextTriggerWallClockMillis(now, tz)!!
        val tomorrowCal = Calendar.getInstance(tz).apply { timeInMillis = tomorrowNext }
        assertEquals(9, tomorrowCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, tomorrowCal.get(Calendar.HOUR_OF_DAY))

        // 3. Repeating alarm on Thursdays only -> jumps from Tuesday Dec 8 to Thursday Dec 10
        val thursdayAlarm = AlarmItem(
            id = "a3",
            hour = 8,
            minute = 30,
            enabled = true,
            repeatDays = setOf(Calendar.THURSDAY)
        )
        val thuNext = thursdayAlarm.nextTriggerWallClockMillis(now, tz)!!
        val thuCal = Calendar.getInstance(tz).apply { timeInMillis = thuNext }
        assertEquals(Calendar.THURSDAY, thuCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(10, thuCal.get(Calendar.DAY_OF_MONTH))

        // 4. Skip next occurrence pushes Thursday Dec 10 to Thursday Dec 17
        val skipped = thursdayAlarm.copy(skipUntilMillis = thuNext + 1_000L)
        val nextWeekThu = skipped.nextTriggerWallClockMillis(now, tz)!!
        val nextWeekCal = Calendar.getInstance(tz).apply { timeInMillis = nextWeekThu }
        assertEquals(17, nextWeekCal.get(Calendar.DAY_OF_MONTH))

        // 5. Snooze takes priority over regular schedule
        val snoozedAt = now + 10 * 60_000L
        val snoozed = thursdayAlarm.copy(snoozeUntilMillis = snoozedAt)
        assertEquals(snoozedAt, snoozed.nextTriggerWallClockMillis(now, tz))

        // 6. Disabled alarm returns null
        assertNull(todayAlarm.copy(enabled = false).nextTriggerWallClockMillis(now, tz))
    }

    @Test
    fun formatAlarmRemainingBadge_formatsHoursMinutesAndDays() {
        assertEquals("-0:00", formatAlarmRemainingBadge(0L))
        assertEquals("-0:01", formatAlarmRemainingBadge(30_000L))
        assertEquals("-1:30", formatAlarmRemainingBadge(90 * 60_000L))
        assertEquals("-1d 2h", formatAlarmRemainingBadge(26 * 3_600_000L))
    }
}

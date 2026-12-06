package com.linzin.linzindeskclock.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.linzin.linzindeskclock.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class UpcomingCalendarEvent(
    val title: String,
    val timeLabel: String
)

class CalendarRepository(private val context: Context) {

    fun fetchUpcomingEvents(maxCount: Int = 3): List<UpcomingCalendarEvent> {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return emptyList()

        val eventList = mutableListOf<UpcomingCalendarEvent>()
        val now = System.currentTimeMillis()
        val endWindow = now + (48 * 60 * 60 * 1000L)

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now)
        ContentUris.appendId(builder, endWindow)

        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )
        val sortOrder = "${CalendarContract.Instances.BEGIN} ASC"

        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)

                val timeFormat = SimpleDateFormat("H:mm", Locale.US)
                val dayFormat = SimpleDateFormat("M/d", Locale.US)

                val nowCal = Calendar.getInstance().apply { timeInMillis = now }
                val currentYear = nowCal.get(Calendar.YEAR)
                val currentMonth = nowCal.get(Calendar.MONTH)
                val currentDay = nowCal.get(Calendar.DAY_OF_MONTH)
                val currentDayOfYear = nowCal.get(Calendar.DAY_OF_YEAR)

                val todayStartLocal = Calendar.getInstance().apply {
                    clear()
                    set(currentYear, currentMonth, currentDay, 0, 0, 0)
                }.timeInMillis

                val todayUtcMidnight = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(currentYear, currentMonth, currentDay, 0, 0, 0)
                }.timeInMillis

                while (cursor.moveToNext() && eventList.size < maxCount) {
                    val title = cursor.getString(titleIdx) ?: context.getString(R.string.event_untitled)
                    val beginMillis = cursor.getLong(beginIdx)
                    val endMillis = cursor.getLong(endIdx)
                    val isAllDay = cursor.getInt(allDayIdx) == 1

                    if (isAllDay) {
                        if (endMillis <= todayUtcMidnight) continue
                        val isCoveringToday = (beginMillis <= todayUtcMidnight && endMillis > todayUtcMidnight)
                        val label = if (isCoveringToday) {
                            context.getString(R.string.event_all_day_today)
                        } else {
                            dayFormat.timeZone = TimeZone.getTimeZone("UTC")
                            "${dayFormat.format(Date(beginMillis))} ${context.getString(R.string.event_all_day)}"
                        }
                        eventList.add(UpcomingCalendarEvent(title = title, timeLabel = label))
                    } else {
                        if (endMillis <= now) continue

                        val eventCal = Calendar.getInstance().apply { timeInMillis = beginMillis }
                        val isToday = (eventCal.get(Calendar.DAY_OF_YEAR) == currentDayOfYear &&
                                eventCal.get(Calendar.YEAR) == currentYear)

                        dayFormat.timeZone = TimeZone.getDefault()
                        timeFormat.timeZone = TimeZone.getDefault()

                        val label = when {
                            beginMillis < todayStartLocal && endMillis > now -> {
                                context.getString(R.string.event_all_day_today)
                            }
                            isToday -> {
                                timeFormat.format(Date(beginMillis))
                            }
                            else -> {
                                "${dayFormat.format(Date(beginMillis))} ${timeFormat.format(Date(beginMillis))}"
                            }
                        }
                        eventList.add(UpcomingCalendarEvent(title = title, timeLabel = label))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("CalendarRepository", "Error querying calendar", e)
        }

        return eventList
    }
}

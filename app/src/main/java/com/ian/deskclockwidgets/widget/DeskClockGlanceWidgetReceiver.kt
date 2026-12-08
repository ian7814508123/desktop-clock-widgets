package com.ian.deskclockwidgets.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.ian.deskclockwidgets.data.WidgetPreferencesRepository
import com.ian.deskclockwidgets.worker.WeatherUpdateWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

open class DeskClockGlanceWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = DeskClockGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherUpdateWorker.schedulePeriodic(context)
        WidgetClockScheduler.scheduleNextMinute(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetClockScheduler.scheduleNextMinute(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val repo = WidgetPreferencesRepository(context)
        CoroutineScope(Dispatchers.IO).launch {
            appWidgetIds.forEach { widgetId ->
                repo.deleteConfig(widgetId)
            }
            WidgetClockScheduler.rescheduleIfActive(context)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val remaining = try {
                GlanceAppWidgetManager(appCtx)
                    .getGlanceIds(DeskClockGlanceWidget::class.java)
            } catch (_: Exception) {
                emptyList()
            }
            if (remaining.isEmpty()) {
                WeatherUpdateWorker.cancelPeriodic(appCtx)
                WidgetClockScheduler.cancel(appCtx)
            }
        }
    }
}

class DeskClockWidget4x1Receiver : DeskClockGlanceWidgetReceiver()
class DeskClockWidget2x2Receiver : DeskClockGlanceWidgetReceiver()
class DeskClockWidget2x1Receiver : DeskClockGlanceWidgetReceiver()

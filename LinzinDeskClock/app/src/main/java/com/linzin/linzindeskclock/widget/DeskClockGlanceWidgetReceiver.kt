package com.linzin.linzindeskclock.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.linzin.linzindeskclock.data.WidgetPreferencesRepository
import com.linzin.linzindeskclock.worker.WeatherUpdateWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

open class DeskClockGlanceWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = DeskClockGlanceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherUpdateWorker.schedulePeriodic(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val repo = WidgetPreferencesRepository(context)
        CoroutineScope(Dispatchers.IO).launch {
            appWidgetIds.forEach { widgetId ->
                repo.deleteConfig(widgetId)
            }
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WeatherUpdateWorker.cancelPeriodic(context)
    }
}

class DeskClockWidget4x1Receiver : DeskClockGlanceWidgetReceiver()
class DeskClockWidget2x2Receiver : DeskClockGlanceWidgetReceiver()
class DeskClockWidget2x1Receiver : DeskClockGlanceWidgetReceiver()

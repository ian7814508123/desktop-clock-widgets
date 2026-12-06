package com.linzin.linzindeskclock.widget

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.linzin.linzindeskclock.R
import com.linzin.linzindeskclock.data.CalendarRepository
import com.linzin.linzindeskclock.data.WeatherRepository
import com.linzin.linzindeskclock.data.WidgetConfig
import com.linzin.linzindeskclock.data.WidgetPreferencesRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DeskClockGlanceWidget : GlanceAppWidget() {

    companion object {
        private val SMALL_SQUARE = DpSize(120.dp, 120.dp)
        private val MEDIUM_BANNER = DpSize(240.dp, 80.dp)
        private val LARGE_DESK = DpSize(240.dp, 160.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SMALL_SQUARE, MEDIUM_BANNER, LARGE_DESK)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefsRepo = WidgetPreferencesRepository(context)

        provideContent {
            val widgetConfig by prefsRepo.widgetConfigFlow.collectAsState(initial = WidgetConfig())
            val size = LocalSize.current

            val weatherRepo = WeatherRepository(context)
            val calendarRepo = CalendarRepository(context)

            val calendarEvents = if (widgetConfig.showCalendar) calendarRepo.fetchUpcomingEvents(2) else emptyList()

            val backgroundColor = ColorProvider(
                day = androidx.compose.ui.graphics.Color(0xFF1E1E2C),
                night = androidx.compose.ui.graphics.Color(0xFF12121A)
            )

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(backgroundColor)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    size.width >= LARGE_DESK.width && size.height >= LARGE_DESK.height -> {
                        // 4x2 Dual Column Executive Desk Layout
                        LargeDeskWidgetLayout(widgetConfig, calendarEvents)
                    }
                    size.width >= MEDIUM_BANNER.width -> {
                        // 4x1 Minimal Bar Layout
                        MediumBarWidgetLayout(widgetConfig)
                    }
                    else -> {
                        // 2x2 Compact Clock Layout
                        SmallClockWidgetLayout(widgetConfig)
                    }
                }
            }
        }
    }

    @Composable
    private fun SmallClockWidgetLayout(config: WidgetConfig) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // TextClock via AndroidRemoteViews for 0-power minute precision
            NativeTextClock(is24Hour = config.is24Hour, fontSizeSp = 36)

            Spacer(modifier = GlanceModifier.height(4.dp))

            val dateStr = SimpleDateFormat("M/d (E)", Locale.getDefault()).format(Date())
            Text(
                text = dateStr,
                style = TextStyle(
                    color = ColorProvider(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f)),
                    fontSize = 12.sp
                )
            )
        }
    }

    @Composable
    private fun MediumBarWidgetLayout(config: WidgetConfig) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NativeTextClock(is24Hour = config.is24Hour, fontSizeSp = 32)

            Spacer(modifier = GlanceModifier.width(16.dp))

            Column(verticalAlignment = Alignment.CenterVertically) {
                val dateStr = SimpleDateFormat("yyyy/MM/dd (E)", Locale.getDefault()).format(Date())
                Text(
                    text = dateStr,
                    style = TextStyle(
                        color = ColorProvider(androidx.compose.ui.graphics.Color.White),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                )

                if (config.showWeather) {
                    Text(
                        text = "DeskClock Widget",
                        style = TextStyle(
                            color = ColorProvider(androidx.compose.ui.graphics.Color.LightGray),
                            fontSize = 12.sp
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun LargeDeskWidgetLayout(
        config: WidgetConfig,
        events: List<com.linzin.linzindeskclock.data.UpcomingCalendarEvent>
    ) {
        Row(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Column: Clock & Date
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NativeTextClock(is24Hour = config.is24Hour, fontSizeSp = 38)
                Spacer(modifier = GlanceModifier.height(6.dp))
                val dateStr = SimpleDateFormat("M/d (E)", Locale.getDefault()).format(Date())
                Text(
                    text = dateStr,
                    style = TextStyle(
                        color = ColorProvider(androidx.compose.ui.graphics.Color.LightGray),
                        fontSize = 13.sp
                    )
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            // Right Column: Calendar Events or Status
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "即將到來行程",
                    style = TextStyle(
                        color = ColorProvider(androidx.compose.ui.graphics.Color(0xFF81D4FA)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                if (events.isNotEmpty()) {
                    events.forEach { event ->
                        Text(
                            text = "• ${event.title}",
                            style = TextStyle(
                                color = ColorProvider(androidx.compose.ui.graphics.Color.White),
                                fontSize = 12.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "   ${event.timeLabel}",
                            style = TextStyle(
                                color = ColorProvider(androidx.compose.ui.graphics.Color.Gray),
                                fontSize = 10.sp
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                    }
                } else {
                    Text(
                        text = "目前無行程記錄",
                        style = TextStyle(
                            color = ColorProvider(androidx.compose.ui.graphics.Color.Gray),
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun NativeTextClock(is24Hour: Boolean, fontSizeSp: Int) {
        AndroidRemoteViews(
            remoteViews = RemoteViews(LocalContext.current.packageName, R.layout.widget_text_clock).apply {
                val format = if (is24Hour) "HH:mm" else "hh:mm"
                setCharSequence(R.id.widget_text_clock, "setFormat12Hour", format)
                setCharSequence(R.id.widget_text_clock, "setFormat24Hour", format)
            }
        )
    }
}

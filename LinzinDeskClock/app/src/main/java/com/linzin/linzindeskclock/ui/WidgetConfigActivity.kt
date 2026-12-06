package com.linzin.linzindeskclock.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import androidx.glance.appwidget.updateAll
import com.linzin.linzindeskclock.data.WidgetConfig
import com.linzin.linzindeskclock.data.WidgetPreferencesRepository
import com.linzin.linzindeskclock.widget.DeskClockGlanceWidget
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Set result to CANCELED first so if user backs out, it won't add the widget
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val prefsRepo = WidgetPreferencesRepository(this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    WidgetConfigScreen(
                        repository = prefsRepo,
                        onSave = { config ->
                            val scope = rememberCoroutineScope()
                            scope.launch {
                                prefsRepo.updateConfig(config)
                                DeskClockGlanceWidget().updateAll(this@WidgetConfigActivity)

                                val resultValue = Intent().apply {
                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                }
                                setResult(Activity.RESULT_OK, resultValue)
                                finish()
                            }
                        },
                        onCancel = {
                            finish()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun WidgetConfigScreen(
    repository: WidgetPreferencesRepository,
    onSave: (WidgetConfig) -> Unit,
    onCancel: () -> Unit
) {
    val currentConfig by repository.widgetConfigFlow.collectAsState(initial = WidgetConfig())

    var is24Hour = currentConfig.is24Hour
    var showWeather = currentConfig.showWeather
    var showCalendar = currentConfig.showCalendar

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "DeskClock 小工具設定",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "使用 24 小時制", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = is24Hour,
                    onCheckedChange = { is24Hour = it }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "顯示天氣卡片", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = showWeather,
                    onCheckedChange = { showWeather = it }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "顯示即將到來行程", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = showCalendar,
                    onCheckedChange = { showCalendar = it }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(onClick = onCancel) {
                Text("取消")
            }
            Spacer(modifier = Modifier.padding(horizontal = 8.dp))
            Button(
                onClick = {
                    onSave(
                        WidgetConfig(
                            clockTheme = currentConfig.clockTheme,
                            isFahrenheit = currentConfig.isFahrenheit,
                            is24Hour = is24Hour,
                            showWeather = showWeather,
                            showCalendar = showCalendar,
                            showBattery = currentConfig.showBattery
                        )
                    )
                }
            ) {
                Text("儲存並建立小工具")
            }
        }
    }
}

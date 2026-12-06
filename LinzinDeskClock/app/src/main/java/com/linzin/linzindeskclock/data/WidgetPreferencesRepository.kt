package com.linzin.linzindeskclock.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore by preferencesDataStore(name = "desk_clock_widget_prefs")

data class WidgetConfig(
    val clockTheme: String = "abw",
    val isFahrenheit: Boolean = false,
    val is24Hour: Boolean = false,
    val showWeather: Boolean = true,
    val showCalendar: Boolean = true,
    val showBattery: Boolean = true
)

class WidgetPreferencesRepository(private val context: Context) {

    companion object {
        val KEY_CLOCK_THEME = stringPreferencesKey("clock_theme")
        val KEY_IS_FAHRENHEIT = booleanPreferencesKey("is_fahrenheit")
        val KEY_IS_24_HOUR = booleanPreferencesKey("is_24_hour")
        val KEY_SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val KEY_SHOW_CALENDAR = booleanPreferencesKey("show_calendar")
        val KEY_SHOW_BATTERY = booleanPreferencesKey("show_battery")
    }

    val widgetConfigFlow: Flow<WidgetConfig> = context.dataStore.data.map { prefs ->
        WidgetConfig(
            clockTheme = prefs[KEY_CLOCK_THEME] ?: "abw",
            isFahrenheit = prefs[KEY_IS_FAHRENHEIT] ?: false,
            is24Hour = prefs[KEY_IS_24_HOUR] ?: false,
            showWeather = prefs[KEY_SHOW_WEATHER] ?: true,
            showCalendar = prefs[KEY_SHOW_CALENDAR] ?: true,
            showBattery = prefs[KEY_SHOW_BATTERY] ?: true
        )
    }

    suspend fun updateConfig(config: WidgetConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_CLOCK_THEME] = config.clockTheme
            prefs[KEY_IS_FAHRENHEIT] = config.isFahrenheit
            prefs[KEY_IS_24_HOUR] = config.is24Hour
            prefs[KEY_SHOW_WEATHER] = config.showWeather
            prefs[KEY_SHOW_CALENDAR] = config.showCalendar
            prefs[KEY_SHOW_BATTERY] = config.showBattery
        }
    }
}

package com.linzin.linzindeskclock.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.linzin.linzindeskclock.ClockLayoutMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.dataStore by preferencesDataStore(name = "desk_clock_widget_prefs")

/**
 * 小尺寸（2x1 / 2x2）桌面小工具內容二選一模式
 */
enum class SmallWidgetContent {
    CLOCK,
    SIDE_WIDGET
}

/**
 * 單一桌面小工具實例（依 appWidgetId 獨立儲存）的完整設定。
 * 與主 APP 全螢幕設定完全隔離，互不影響。
 */
data class WidgetInstanceConfig(
    val layoutMode: ClockLayoutMode = ClockLayoutMode.DUAL_LEFT_LARGE,
    val smallWidgetContent: SmallWidgetContent = SmallWidgetContent.CLOCK,
    val clockCategoryPage: Int = 0, // 0: Digital, 1: Analog, 2: Flip
    val digitalStyleIdx: Int = 0,
    val analogStyleIdx: Int = 0,
    val flipStyleIdx: Int = 0,
    val sideWidgetPage: Int = 0,    // 0: Calendar, 1: Weather
    val is24Hour: Boolean = false,
    val isFahrenheit: Boolean = false,
    val showWeather: Boolean = true,
    val showCalendar: Boolean = true,
    val showBattery: Boolean = false, // 手機狀態列已有電量，Widget 預設關閉
    val showCornerDate: Boolean = true,
    val isLocked: Boolean = false,    // 鎖定後桌面直接點擊不開啟編輯器
    val backgroundOpacity: Int = 100, // 背景不透明度 0~100%（前景時鐘與文字維持清晰）
    val useDynamicTheme: Boolean = false // 是否套用 Material 3 手機動態主題色
)

class WidgetPreferencesRepository(private val context: Context) {

    private fun keyLayoutMode(id: Int) = stringPreferencesKey("w_${id}_layout_mode")
    private fun keySmallContent(id: Int) = stringPreferencesKey("w_${id}_small_content")
    private fun keyClockPage(id: Int) = intPreferencesKey("w_${id}_clock_page")
    private fun keyDigitalStyle(id: Int) = intPreferencesKey("w_${id}_digital_style")
    private fun keyAnalogStyle(id: Int) = intPreferencesKey("w_${id}_analog_style")
    private fun keyFlipStyle(id: Int) = intPreferencesKey("w_${id}_flip_style")
    private fun keySidePage(id: Int) = intPreferencesKey("w_${id}_side_page")
    private fun keyIs24Hour(id: Int) = booleanPreferencesKey("w_${id}_is_24_hour")
    private fun keyIsFahrenheit(id: Int) = booleanPreferencesKey("w_${id}_is_fahrenheit")
    private fun keyShowWeather(id: Int) = booleanPreferencesKey("w_${id}_show_weather")
    private fun keyShowCalendar(id: Int) = booleanPreferencesKey("w_${id}_show_calendar")
    private fun keyShowBattery(id: Int) = booleanPreferencesKey("w_${id}_show_battery")
    private fun keyShowCornerDate(id: Int) = booleanPreferencesKey("w_${id}_show_corner_date")
    private fun keyIsLocked(id: Int) = booleanPreferencesKey("w_${id}_is_locked")
    private fun keyBgOpacity(id: Int) = intPreferencesKey("w_${id}_bg_opacity")
    private fun keyDynamicTheme(id: Int) = booleanPreferencesKey("w_${id}_dynamic_theme")

    fun configFlow(appWidgetId: Int): Flow<WidgetInstanceConfig> = context.dataStore.data.map { prefs ->
        val layoutStr = prefs[keyLayoutMode(appWidgetId)]
        val layoutMode = layoutStr?.let {
            try { ClockLayoutMode.valueOf(it) } catch (_: Exception) { null }
        } ?: ClockLayoutMode.DUAL_LEFT_LARGE

        val smallStr = prefs[keySmallContent(appWidgetId)]
        val smallContent = smallStr?.let {
            try { SmallWidgetContent.valueOf(it) } catch (_: Exception) { null }
        } ?: SmallWidgetContent.CLOCK

        WidgetInstanceConfig(
            layoutMode = layoutMode,
            smallWidgetContent = smallContent,
            clockCategoryPage = (prefs[keyClockPage(appWidgetId)] ?: 0).coerceIn(0, 2),
            digitalStyleIdx = prefs[keyDigitalStyle(appWidgetId)] ?: 0,
            analogStyleIdx = prefs[keyAnalogStyle(appWidgetId)] ?: 0,
            flipStyleIdx = prefs[keyFlipStyle(appWidgetId)] ?: 0,
            sideWidgetPage = (prefs[keySidePage(appWidgetId)] ?: 0).coerceIn(0, 1),
            is24Hour = prefs[keyIs24Hour(appWidgetId)] ?: false,
            isFahrenheit = prefs[keyIsFahrenheit(appWidgetId)] ?: false,
            showWeather = prefs[keyShowWeather(appWidgetId)] ?: true,
            showCalendar = prefs[keyShowCalendar(appWidgetId)] ?: true,
            showBattery = prefs[keyShowBattery(appWidgetId)] ?: false,
            showCornerDate = prefs[keyShowCornerDate(appWidgetId)] ?: true,
            isLocked = prefs[keyIsLocked(appWidgetId)] ?: false,
            backgroundOpacity = (prefs[keyBgOpacity(appWidgetId)] ?: 100).coerceIn(0, 100),
            useDynamicTheme = prefs[keyDynamicTheme(appWidgetId)] ?: false
        )
    }

    suspend fun getConfig(appWidgetId: Int): WidgetInstanceConfig {
        return configFlow(appWidgetId).first()
    }

    suspend fun saveConfig(appWidgetId: Int, config: WidgetInstanceConfig) {
        context.dataStore.edit { prefs ->
            prefs[keyLayoutMode(appWidgetId)] = config.layoutMode.name
            prefs[keySmallContent(appWidgetId)] = config.smallWidgetContent.name
            prefs[keyClockPage(appWidgetId)] = config.clockCategoryPage
            prefs[keyDigitalStyle(appWidgetId)] = config.digitalStyleIdx
            prefs[keyAnalogStyle(appWidgetId)] = config.analogStyleIdx
            prefs[keyFlipStyle(appWidgetId)] = config.flipStyleIdx
            prefs[keySidePage(appWidgetId)] = config.sideWidgetPage
            prefs[keyIs24Hour(appWidgetId)] = config.is24Hour
            prefs[keyIsFahrenheit(appWidgetId)] = config.isFahrenheit
            prefs[keyShowWeather(appWidgetId)] = config.showWeather
            prefs[keyShowCalendar(appWidgetId)] = config.showCalendar
            prefs[keyShowBattery(appWidgetId)] = config.showBattery
            prefs[keyShowCornerDate(appWidgetId)] = config.showCornerDate
            prefs[keyIsLocked(appWidgetId)] = config.isLocked
            prefs[keyBgOpacity(appWidgetId)] = config.backgroundOpacity.coerceIn(0, 100)
            prefs[keyDynamicTheme(appWidgetId)] = config.useDynamicTheme
        }
    }

    suspend fun deleteConfig(appWidgetId: Int) {
        context.dataStore.edit { prefs ->
            prefs.remove(keyLayoutMode(appWidgetId))
            prefs.remove(keySmallContent(appWidgetId))
            prefs.remove(keyClockPage(appWidgetId))
            prefs.remove(keyDigitalStyle(appWidgetId))
            prefs.remove(keyAnalogStyle(appWidgetId))
            prefs.remove(keyFlipStyle(appWidgetId))
            prefs.remove(keySidePage(appWidgetId))
            prefs.remove(keyIs24Hour(appWidgetId))
            prefs.remove(keyIsFahrenheit(appWidgetId))
            prefs.remove(keyShowWeather(appWidgetId))
            prefs.remove(keyShowCalendar(appWidgetId))
            prefs.remove(keyShowBattery(appWidgetId))
            prefs.remove(keyShowCornerDate(appWidgetId))
            prefs.remove(keyIsLocked(appWidgetId))
            prefs.remove(keyBgOpacity(appWidgetId))
            prefs.remove(keyDynamicTheme(appWidgetId))
        }
    }
}

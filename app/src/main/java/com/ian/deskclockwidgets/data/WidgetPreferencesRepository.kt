package com.ian.deskclockwidgets.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ian.deskclockwidgets.ClockLayoutMode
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
 * 桌面小工具鎖定（isLocked = true）後，直接點擊時鐘區塊的行為
 */
enum class LockedWidgetTapAction {
    OPEN_TOOLS,      // 推薦預設：開啟鬧鐘／計時器／碼錶工具中心（改外觀請長按小工具 → 系統編輯鈕）
    OPEN_CLOCK_APP,  // 開啟全螢幕桌面時鐘
    DISABLED         // 完全停用點擊（純防誤觸）
}

/**
 * 工具狀態群組框內水平對齊方式
 */
enum class ToolBadgeAlign {
    START,  // 置左
    CENTER, // 置中
    END     // 置右
}

/**
 * 代表「使用樣式預設色」的哨兵值（不透明 ARGB 色碼皆為非 0 值）
 */
const val WIDGET_COLOR_DEFAULT: Int = 0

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
    val useDynamicTheme: Boolean = false, // 是否套用 Material 3 手機動態主題色
    // --- 自訂外觀設定（0 表示使用款式預設值） ---
    val customBgColorArgb: Int = WIDGET_COLOR_DEFAULT,       // 自訂底板背景色
    val textShadowEnabled: Boolean = false,                  // 全域文字／圖形對比陰影（淺色桌布防看不清）
    val clockPrimaryColorArgb: Int = WIDGET_COLOR_DEFAULT,   // 時鐘主色（數位字體／類比數字與時針／翻頁數字）
    val clockSecondaryColorArgb: Int = WIDGET_COLOR_DEFAULT, // 時鐘輔色（數位AM/PM／類比刻度與分針／翻頁卡片底色）
    val clockSlot1ColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 分區配色1（數位/翻頁: 小時 HH ｜ 指針: 12點）
    val clockSlot2ColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 分區配色2（數位/翻頁: 冒號 : ｜ 指針: 3點）
    val clockSlot3ColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 分區配色3（數位/翻頁: 分鐘 MM ｜ 指針: 6點）
    val clockSlot4ColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 分區配色4（數位/翻頁: AM/PM ｜ 指針: 9點）
    val clockScalePercent: Int = 100,                        // 時鐘縮放倍率 70~120%
    val dateTextColorArgb: Int = WIDGET_COLOR_DEFAULT,       // 角落日期與電量文字色
    val dateScalePercent: Int = 100,                         // 角落日期與電量縮放 80~140%
    val sideTextColorArgb: Int = WIDGET_COLOR_DEFAULT,       // 側邊小工具主要文字色
    val sideAccentColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 側邊小工具強調色（日曆標頭與今日圈）
    val sideScalePercent: Int = 100,                         // 側邊小工具字體縮放 80~120%
    val weatherMonochromeIcon: Boolean = false,              // 天氣圖示單色模式（跟隨側邊文字色）
    // --- 桌面 Widget 右下角工具狀態膠囊／Icon 設定 ---
    val showToolStatusBadge: Boolean = true,                 // 是否於桌面 Widget 右下角顯示鬧／計／碼狀態
    val toolBadgeColorMode: ToolBadgeColorMode = ToolBadgeColorMode.SEMANTIC,
    val toolBadgeCustomColorArgb: Int = WIDGET_COLOR_DEFAULT,
    val alarmBadgeColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 鬧鐘個別按鈕色（0＝沿用預設／區分色）
    val timerBadgeColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 計時器個別按鈕色
    val stopwatchBadgeColorArgb: Int = WIDGET_COLOR_DEFAULT, // 碼錶個別按鈕色
    val launcherBadgeColorArgb: Int = WIDGET_COLOR_DEFAULT,  // 空閒微縮入口 (☰) 個別按鈕色
    val alarmBadgeBgColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 鬧鐘個別底板色
    val timerBadgeBgColorArgb: Int = WIDGET_COLOR_DEFAULT,     // 計時器個別底板色
    val stopwatchBadgeBgColorArgb: Int = WIDGET_COLOR_DEFAULT, // 碼錶個別底板色
    val launcherBadgeBgColorArgb: Int = WIDGET_COLOR_DEFAULT,  // 空閒個別底板色
    val alarmBadgeAutoSuggestBg: Boolean = false,              // 鬧鐘智慧底色配色
    val timerBadgeAutoSuggestBg: Boolean = false,              // 計時器智慧底色配色
    val stopwatchBadgeAutoSuggestBg: Boolean = false,          // 碼錶智慧底色配色
    val launcherBadgeAutoSuggestBg: Boolean = false,           // 空閒智慧底色配色
    val alarmBadgeBgOpacity: Int = 35,                         // 鬧鐘底板不透明度（0% ~ 100%）
    val timerBadgeBgOpacity: Int = 35,                         // 計時器底板不透明度
    val stopwatchBadgeBgOpacity: Int = 35,                     // 碼錶底板不透明度
    val launcherBadgeBgOpacity: Int = 35,                      // 空閒底板不透明度
    val alarmBadgeAlign: ToolBadgeAlign = ToolBadgeAlign.END,          // 鬧鐘區域內對齊（置左／置中／置右）
    val timerBadgeAlign: ToolBadgeAlign = ToolBadgeAlign.END,          // 計時器區域內對齊
    val stopwatchBadgeAlign: ToolBadgeAlign = ToolBadgeAlign.END,      // 碼錶區域內對齊
    val launcherBadgeAlign: ToolBadgeAlign = ToolBadgeAlign.END,       // 空閒區域內對齊
    val timerQuickToggleEnabled: Boolean = true,               // 計時器膠囊旁顯示「暫停／繼續」快捷鈕
    val stopwatchQuickToggleEnabled: Boolean = true,           // 碼錶膠囊旁顯示「暫停／繼續」快捷鈕
    val toolBadgeAutoSuggestBg: Boolean = false,               // 舊版全域欄位（向下相容 fallback）
    val toolBadgeBgColorArgb: Int = WIDGET_COLOR_DEFAULT,      // 舊版全域欄位（向下相容 fallback）
    val toolBadgeBgOpacity: Int = 35,                          // 舊版全域欄位（向下相容 fallback）
    val toolBadgeAlignEnd: Boolean = true,                     // 舊版全域欄位（向下相容 fallback）
    val toolBadgeScalePercent: Int = 100,                    // 膠囊與 Icon 縮放倍率（80% ~ 130%）
    val alarmBadgeDisplayMode: AlarmBadgeDisplayMode = AlarmBadgeDisplayMode.RING_TIME,
    val timerBadgeDisplayMode: TimerBadgeDisplayMode = TimerBadgeDisplayMode.REMAINING,
    // --- Phase 4：桌面 Widget 互動與工具快捷控制 ---
    val lockedTapAction: LockedWidgetTapAction = LockedWidgetTapAction.OPEN_TOOLS,
    val alwaysShowToolLauncher: Boolean = false,             // 0 項運作中時於右下角常駐低調微縮工具入口（2x1 自動隱藏）
    val enableWidgetQuickToggle: Boolean = true,             // 單項計時器／碼錶膠囊旁顯示「暫停／繼續」零跳轉按鈕
    // --- Stage 2：模組化自由拖曳與縮放佈局 ---
    val useCustomLayout: Boolean = false,
    val modularLayout: WidgetModularLayout = WidgetModularLayout.clockLeftSideRightPreset()
) {
    /**
     * 判斷是否啟用了任一側邊小工具（天氣或日曆）。
     */
    val hasAnySideWidgetEnabled: Boolean
        get() = showWeather || showCalendar

    fun toolBgColorFor(kind: ActiveToolKind): Int = when (kind) {
        ActiveToolKind.ALARM -> alarmBadgeBgColorArgb
        ActiveToolKind.TIMER -> timerBadgeBgColorArgb
        ActiveToolKind.STOPWATCH -> stopwatchBadgeBgColorArgb
    }.takeIf { it != WIDGET_COLOR_DEFAULT } ?: toolBadgeBgColorArgb

    fun toolAutoSuggestBgFor(kind: ActiveToolKind): Boolean = when (kind) {
        ActiveToolKind.ALARM -> alarmBadgeAutoSuggestBg
        ActiveToolKind.TIMER -> timerBadgeAutoSuggestBg
        ActiveToolKind.STOPWATCH -> stopwatchBadgeAutoSuggestBg
    } || toolBadgeAutoSuggestBg

    fun resolvedLauncherBgColor(): Int =
        launcherBadgeBgColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: toolBadgeBgColorArgb

    fun resolvedLauncherAutoSuggestBg(): Boolean =
        launcherBadgeAutoSuggestBg || toolBadgeAutoSuggestBg

    fun toolBgOpacityFor(kind: ActiveToolKind): Int = when (kind) {
        ActiveToolKind.ALARM -> alarmBadgeBgOpacity
        ActiveToolKind.TIMER -> timerBadgeBgOpacity
        ActiveToolKind.STOPWATCH -> stopwatchBadgeBgOpacity
    }.coerceIn(0, 100)

    fun toolAlignFor(kind: ActiveToolKind): ToolBadgeAlign = when (kind) {
        ActiveToolKind.ALARM -> alarmBadgeAlign
        ActiveToolKind.TIMER -> timerBadgeAlign
        ActiveToolKind.STOPWATCH -> stopwatchBadgeAlign
    }

    fun toolQuickToggleFor(kind: ActiveToolKind): Boolean = when (kind) {
        ActiveToolKind.TIMER -> timerQuickToggleEnabled
        ActiveToolKind.STOPWATCH -> stopwatchQuickToggleEnabled
        ActiveToolKind.ALARM -> false
    }
}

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
    private fun keyCustomBgColor(id: Int) = intPreferencesKey("w_${id}_custom_bg_color")
    private fun keyTextShadow(id: Int) = booleanPreferencesKey("w_${id}_text_shadow")
    private fun keyClockPrimaryColor(id: Int) = intPreferencesKey("w_${id}_clock_primary_color")
    private fun keyClockSecondaryColor(id: Int) = intPreferencesKey("w_${id}_clock_secondary_color")
    private fun keyClockSlot1Color(id: Int) = intPreferencesKey("w_${id}_clock_slot1_color")
    private fun keyClockSlot2Color(id: Int) = intPreferencesKey("w_${id}_clock_slot2_color")
    private fun keyClockSlot3Color(id: Int) = intPreferencesKey("w_${id}_clock_slot3_color")
    private fun keyClockSlot4Color(id: Int) = intPreferencesKey("w_${id}_clock_slot4_color")
    private fun keyClockScale(id: Int) = intPreferencesKey("w_${id}_clock_scale")
    private fun keyDateTextColor(id: Int) = intPreferencesKey("w_${id}_date_text_color")
    private fun keyDateScale(id: Int) = intPreferencesKey("w_${id}_date_scale")
    private fun keySideTextColor(id: Int) = intPreferencesKey("w_${id}_side_text_color")
    private fun keySideAccentColor(id: Int) = intPreferencesKey("w_${id}_side_accent_color")
    private fun keySideScale(id: Int) = intPreferencesKey("w_${id}_side_scale")
    private fun keyWeatherMonoIcon(id: Int) = booleanPreferencesKey("w_${id}_weather_mono_icon")
    private fun keyShowToolBadge(id: Int) = booleanPreferencesKey("w_${id}_show_tool_badge")
    private fun keyToolBadgeColorMode(id: Int) = stringPreferencesKey("w_${id}_tool_badge_color_mode")
    private fun keyToolBadgeCustomColor(id: Int) = intPreferencesKey("w_${id}_tool_badge_custom_color")
    private fun keyAlarmBadgeColor(id: Int) = intPreferencesKey("w_${id}_alarm_badge_color")
    private fun keyTimerBadgeColor(id: Int) = intPreferencesKey("w_${id}_timer_badge_color")
    private fun keyStopwatchBadgeColor(id: Int) = intPreferencesKey("w_${id}_stopwatch_badge_color")
    private fun keyLauncherBadgeColor(id: Int) = intPreferencesKey("w_${id}_launcher_badge_color")
    private fun keyAlarmBadgeBgColor(id: Int) = intPreferencesKey("w_${id}_alarm_badge_bg_color")
    private fun keyTimerBadgeBgColor(id: Int) = intPreferencesKey("w_${id}_timer_badge_bg_color")
    private fun keyStopwatchBadgeBgColor(id: Int) = intPreferencesKey("w_${id}_stopwatch_badge_bg_color")
    private fun keyLauncherBadgeBgColor(id: Int) = intPreferencesKey("w_${id}_launcher_badge_bg_color")
    private fun keyAlarmBadgeAutoSuggestBg(id: Int) = booleanPreferencesKey("w_${id}_alarm_badge_auto_suggest_bg")
    private fun keyTimerBadgeAutoSuggestBg(id: Int) = booleanPreferencesKey("w_${id}_timer_badge_auto_suggest_bg")
    private fun keyStopwatchBadgeAutoSuggestBg(id: Int) = booleanPreferencesKey("w_${id}_stopwatch_badge_auto_suggest_bg")
    private fun keyLauncherBadgeAutoSuggestBg(id: Int) = booleanPreferencesKey("w_${id}_launcher_badge_auto_suggest_bg")
    private fun keyAlarmBadgeBgOpacity(id: Int) = intPreferencesKey("w_${id}_alarm_badge_bg_opacity")
    private fun keyTimerBadgeBgOpacity(id: Int) = intPreferencesKey("w_${id}_timer_badge_bg_opacity")
    private fun keyStopwatchBadgeBgOpacity(id: Int) = intPreferencesKey("w_${id}_stopwatch_badge_bg_opacity")
    private fun keyLauncherBadgeBgOpacity(id: Int) = intPreferencesKey("w_${id}_launcher_badge_bg_opacity")
    private fun keyAlarmBadgeAlign(id: Int) = stringPreferencesKey("w_${id}_alarm_badge_align")
    private fun keyTimerBadgeAlign(id: Int) = stringPreferencesKey("w_${id}_timer_badge_align")
    private fun keyStopwatchBadgeAlign(id: Int) = stringPreferencesKey("w_${id}_stopwatch_badge_align")
    private fun keyLauncherBadgeAlign(id: Int) = stringPreferencesKey("w_${id}_launcher_badge_align")
    private fun keyAlarmBadgeAlignEnd(id: Int) = booleanPreferencesKey("w_${id}_alarm_badge_align_end")
    private fun keyTimerBadgeAlignEnd(id: Int) = booleanPreferencesKey("w_${id}_timer_badge_align_end")
    private fun keyStopwatchBadgeAlignEnd(id: Int) = booleanPreferencesKey("w_${id}_stopwatch_badge_align_end")
    private fun keyLauncherBadgeAlignEnd(id: Int) = booleanPreferencesKey("w_${id}_launcher_badge_align_end")
    private fun keyTimerQuickToggle(id: Int) = booleanPreferencesKey("w_${id}_timer_quick_toggle")
    private fun keyStopwatchQuickToggle(id: Int) = booleanPreferencesKey("w_${id}_stopwatch_quick_toggle")
    private fun keyToolBadgeAutoSuggestBg(id: Int) = booleanPreferencesKey("w_${id}_tool_badge_auto_suggest_bg")
    private fun keyToolBadgeBgColor(id: Int) = intPreferencesKey("w_${id}_tool_badge_bg_color")
    private fun keyToolBadgeBgOpacity(id: Int) = intPreferencesKey("w_${id}_tool_badge_bg_opacity")
    private fun keyToolBadgeAlignEnd(id: Int) = booleanPreferencesKey("w_${id}_tool_badge_align_end")
    private fun keyToolBadgeScale(id: Int) = intPreferencesKey("w_${id}_tool_badge_scale")
    private fun keyAlarmBadgeDisplayMode(id: Int) = stringPreferencesKey("w_${id}_alarm_badge_display_mode")
    private fun keyTimerBadgeDisplayMode(id: Int) = stringPreferencesKey("w_${id}_timer_badge_display_mode")
    private fun keyLockedTapAction(id: Int) = stringPreferencesKey("w_${id}_locked_tap_action")
    private fun keyAlwaysShowToolLauncher(id: Int) = booleanPreferencesKey("w_${id}_always_show_tool_launcher")
    private fun keyEnableWidgetQuickToggle(id: Int) = booleanPreferencesKey("w_${id}_enable_widget_quick_toggle")
    private fun keyUseCustomLayout(id: Int) = booleanPreferencesKey("w_${id}_use_custom_layout")
    private fun keyModularLayoutJson(id: Int) = stringPreferencesKey("w_${id}_modular_layout_json")

    fun configFlow(appWidgetId: Int): Flow<WidgetInstanceConfig> = context.dataStore.data.map { prefs ->
        val layoutStr = prefs[keyLayoutMode(appWidgetId)]
        val layoutMode = layoutStr?.let {
            try { ClockLayoutMode.valueOf(it) } catch (_: Exception) { null }
        } ?: ClockLayoutMode.DUAL_LEFT_LARGE

        val smallStr = prefs[keySmallContent(appWidgetId)]
        val smallContent = smallStr?.let {
            try { SmallWidgetContent.valueOf(it) } catch (_: Exception) { null }
        } ?: SmallWidgetContent.CLOCK

        val badgeColorMode = prefs[keyToolBadgeColorMode(appWidgetId)]?.let {
            try { ToolBadgeColorMode.valueOf(it) } catch (_: Exception) { null }
        } ?: ToolBadgeColorMode.SEMANTIC

        val alarmDisplayMode = prefs[keyAlarmBadgeDisplayMode(appWidgetId)]?.let {
            try { AlarmBadgeDisplayMode.valueOf(it) } catch (_: Exception) { null }
        } ?: AlarmBadgeDisplayMode.RING_TIME

        val timerDisplayMode = prefs[keyTimerBadgeDisplayMode(appWidgetId)]?.let {
            try { TimerBadgeDisplayMode.valueOf(it) } catch (_: Exception) { null }
        } ?: TimerBadgeDisplayMode.REMAINING

        val lockedTapAction = prefs[keyLockedTapAction(appWidgetId)]?.let {
            try { LockedWidgetTapAction.valueOf(it) } catch (_: Exception) { null }
        } ?: LockedWidgetTapAction.OPEN_TOOLS

        fun parseAlign(raw: String?, legacyEnd: Boolean?): ToolBadgeAlign {
            if (!raw.isNullOrBlank()) {
                try { return ToolBadgeAlign.valueOf(raw) } catch (_: Exception) {}
            }
            return if (legacyEnd == false) ToolBadgeAlign.START else ToolBadgeAlign.END
        }
        val legacyGlobalAlignEnd = prefs[keyToolBadgeAlignEnd(appWidgetId)]
        val parsedAlarmAlign = parseAlign(prefs[keyAlarmBadgeAlign(appWidgetId)], prefs[keyAlarmBadgeAlignEnd(appWidgetId)] ?: legacyGlobalAlignEnd)
        val parsedTimerAlign = parseAlign(prefs[keyTimerBadgeAlign(appWidgetId)], prefs[keyTimerBadgeAlignEnd(appWidgetId)] ?: legacyGlobalAlignEnd)
        val parsedStopwatchAlign = parseAlign(prefs[keyStopwatchBadgeAlign(appWidgetId)], prefs[keyStopwatchBadgeAlignEnd(appWidgetId)] ?: legacyGlobalAlignEnd)
        val parsedLauncherAlign = parseAlign(prefs[keyLauncherBadgeAlign(appWidgetId)], prefs[keyLauncherBadgeAlignEnd(appWidgetId)] ?: legacyGlobalAlignEnd)

        val showWeatherVal = prefs[keyShowWeather(appWidgetId)] ?: true
        val showCalendarVal = prefs[keyShowCalendar(appWidgetId)] ?: true
        val defaultModular = WidgetModularLayout.defaultFor(
            hasSideWidget = (showWeatherVal || showCalendarVal) && layoutMode != ClockLayoutMode.SINGLE,
            sideOnLeft = layoutMode == ClockLayoutMode.DUAL_RIGHT_LARGE
        )
        val parsedModular = WidgetModularLayout.fromJsonString(
            raw = prefs[keyModularLayoutJson(appWidgetId)],
            fallback = defaultModular
        )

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
            showWeather = showWeatherVal,
            showCalendar = showCalendarVal,
            showBattery = prefs[keyShowBattery(appWidgetId)] ?: false,
            showCornerDate = prefs[keyShowCornerDate(appWidgetId)] ?: true,
            isLocked = prefs[keyIsLocked(appWidgetId)] ?: false,
            backgroundOpacity = (prefs[keyBgOpacity(appWidgetId)] ?: 100).coerceIn(0, 100),
            useDynamicTheme = prefs[keyDynamicTheme(appWidgetId)] ?: false,
            customBgColorArgb = prefs[keyCustomBgColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            textShadowEnabled = prefs[keyTextShadow(appWidgetId)] ?: false,
            clockPrimaryColorArgb = prefs[keyClockPrimaryColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            clockSecondaryColorArgb = prefs[keyClockSecondaryColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            clockSlot1ColorArgb = prefs[keyClockSlot1Color(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            clockSlot2ColorArgb = prefs[keyClockSlot2Color(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            clockSlot3ColorArgb = prefs[keyClockSlot3Color(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            clockSlot4ColorArgb = prefs[keyClockSlot4Color(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            clockScalePercent = (prefs[keyClockScale(appWidgetId)] ?: 100).coerceIn(70, 120),
            dateTextColorArgb = prefs[keyDateTextColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            dateScalePercent = (prefs[keyDateScale(appWidgetId)] ?: 100).coerceIn(80, 140),
            sideTextColorArgb = prefs[keySideTextColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            sideAccentColorArgb = prefs[keySideAccentColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            sideScalePercent = (prefs[keySideScale(appWidgetId)] ?: 100).coerceIn(80, 120),
            weatherMonochromeIcon = prefs[keyWeatherMonoIcon(appWidgetId)] ?: false,
            showToolStatusBadge = prefs[keyShowToolBadge(appWidgetId)] ?: true,
            toolBadgeColorMode = badgeColorMode,
            toolBadgeCustomColorArgb = prefs[keyToolBadgeCustomColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            alarmBadgeColorArgb = prefs[keyAlarmBadgeColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            timerBadgeColorArgb = prefs[keyTimerBadgeColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            stopwatchBadgeColorArgb = prefs[keyStopwatchBadgeColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            launcherBadgeColorArgb = prefs[keyLauncherBadgeColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            alarmBadgeBgColorArgb = prefs[keyAlarmBadgeBgColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            timerBadgeBgColorArgb = prefs[keyTimerBadgeBgColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            stopwatchBadgeBgColorArgb = prefs[keyStopwatchBadgeBgColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            launcherBadgeBgColorArgb = prefs[keyLauncherBadgeBgColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            alarmBadgeAutoSuggestBg = prefs[keyAlarmBadgeAutoSuggestBg(appWidgetId)] ?: false,
            timerBadgeAutoSuggestBg = prefs[keyTimerBadgeAutoSuggestBg(appWidgetId)] ?: false,
            stopwatchBadgeAutoSuggestBg = prefs[keyStopwatchBadgeAutoSuggestBg(appWidgetId)] ?: false,
            launcherBadgeAutoSuggestBg = prefs[keyLauncherBadgeAutoSuggestBg(appWidgetId)] ?: false,
            alarmBadgeBgOpacity = (prefs[keyAlarmBadgeBgOpacity(appWidgetId)] ?: prefs[keyToolBadgeBgOpacity(appWidgetId)] ?: 35).coerceIn(0, 100),
            timerBadgeBgOpacity = (prefs[keyTimerBadgeBgOpacity(appWidgetId)] ?: prefs[keyToolBadgeBgOpacity(appWidgetId)] ?: 35).coerceIn(0, 100),
            stopwatchBadgeBgOpacity = (prefs[keyStopwatchBadgeBgOpacity(appWidgetId)] ?: prefs[keyToolBadgeBgOpacity(appWidgetId)] ?: 35).coerceIn(0, 100),
            launcherBadgeBgOpacity = (prefs[keyLauncherBadgeBgOpacity(appWidgetId)] ?: prefs[keyToolBadgeBgOpacity(appWidgetId)] ?: 35).coerceIn(0, 100),
            alarmBadgeAlign = parsedAlarmAlign,
            timerBadgeAlign = parsedTimerAlign,
            stopwatchBadgeAlign = parsedStopwatchAlign,
            launcherBadgeAlign = parsedLauncherAlign,
            timerQuickToggleEnabled = prefs[keyTimerQuickToggle(appWidgetId)] ?: (prefs[keyEnableWidgetQuickToggle(appWidgetId)] ?: true),
            stopwatchQuickToggleEnabled = prefs[keyStopwatchQuickToggle(appWidgetId)] ?: (prefs[keyEnableWidgetQuickToggle(appWidgetId)] ?: true),
            toolBadgeAutoSuggestBg = prefs[keyToolBadgeAutoSuggestBg(appWidgetId)] ?: false,
            toolBadgeBgColorArgb = prefs[keyToolBadgeBgColor(appWidgetId)] ?: WIDGET_COLOR_DEFAULT,
            toolBadgeBgOpacity = (prefs[keyToolBadgeBgOpacity(appWidgetId)] ?: 35).coerceIn(0, 100),
            toolBadgeAlignEnd = prefs[keyToolBadgeAlignEnd(appWidgetId)] ?: true,
            toolBadgeScalePercent = (prefs[keyToolBadgeScale(appWidgetId)] ?: 100).coerceIn(80, 130),
            alarmBadgeDisplayMode = alarmDisplayMode,
            timerBadgeDisplayMode = timerDisplayMode,
            lockedTapAction = lockedTapAction,
            alwaysShowToolLauncher = prefs[keyAlwaysShowToolLauncher(appWidgetId)] ?: false,
            enableWidgetQuickToggle = prefs[keyEnableWidgetQuickToggle(appWidgetId)] ?: true,
            useCustomLayout = prefs[keyUseCustomLayout(appWidgetId)] ?: false,
            modularLayout = parsedModular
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
            prefs[keyCustomBgColor(appWidgetId)] = config.customBgColorArgb
            prefs[keyTextShadow(appWidgetId)] = config.textShadowEnabled
            prefs[keyClockPrimaryColor(appWidgetId)] = config.clockPrimaryColorArgb
            prefs[keyClockSecondaryColor(appWidgetId)] = config.clockSecondaryColorArgb
            prefs[keyClockSlot1Color(appWidgetId)] = config.clockSlot1ColorArgb
            prefs[keyClockSlot2Color(appWidgetId)] = config.clockSlot2ColorArgb
            prefs[keyClockSlot3Color(appWidgetId)] = config.clockSlot3ColorArgb
            prefs[keyClockSlot4Color(appWidgetId)] = config.clockSlot4ColorArgb
            prefs[keyClockScale(appWidgetId)] = config.clockScalePercent.coerceIn(70, 120)
            prefs[keyDateTextColor(appWidgetId)] = config.dateTextColorArgb
            prefs[keyDateScale(appWidgetId)] = config.dateScalePercent.coerceIn(80, 140)
            prefs[keySideTextColor(appWidgetId)] = config.sideTextColorArgb
            prefs[keySideAccentColor(appWidgetId)] = config.sideAccentColorArgb
            prefs[keySideScale(appWidgetId)] = config.sideScalePercent.coerceIn(80, 120)
            prefs[keyWeatherMonoIcon(appWidgetId)] = config.weatherMonochromeIcon
            prefs[keyShowToolBadge(appWidgetId)] = config.showToolStatusBadge
            prefs[keyToolBadgeColorMode(appWidgetId)] = config.toolBadgeColorMode.name
            prefs[keyToolBadgeCustomColor(appWidgetId)] = config.toolBadgeCustomColorArgb
            prefs[keyAlarmBadgeColor(appWidgetId)] = config.alarmBadgeColorArgb
            prefs[keyTimerBadgeColor(appWidgetId)] = config.timerBadgeColorArgb
            prefs[keyStopwatchBadgeColor(appWidgetId)] = config.stopwatchBadgeColorArgb
            prefs[keyLauncherBadgeColor(appWidgetId)] = config.launcherBadgeColorArgb
            prefs[keyAlarmBadgeBgColor(appWidgetId)] = config.alarmBadgeBgColorArgb
            prefs[keyTimerBadgeBgColor(appWidgetId)] = config.timerBadgeBgColorArgb
            prefs[keyStopwatchBadgeBgColor(appWidgetId)] = config.stopwatchBadgeBgColorArgb
            prefs[keyLauncherBadgeBgColor(appWidgetId)] = config.launcherBadgeBgColorArgb
            prefs[keyAlarmBadgeAutoSuggestBg(appWidgetId)] = config.alarmBadgeAutoSuggestBg
            prefs[keyTimerBadgeAutoSuggestBg(appWidgetId)] = config.timerBadgeAutoSuggestBg
            prefs[keyStopwatchBadgeAutoSuggestBg(appWidgetId)] = config.stopwatchBadgeAutoSuggestBg
            prefs[keyLauncherBadgeAutoSuggestBg(appWidgetId)] = config.launcherBadgeAutoSuggestBg
            prefs[keyAlarmBadgeBgOpacity(appWidgetId)] = config.alarmBadgeBgOpacity.coerceIn(0, 100)
            prefs[keyTimerBadgeBgOpacity(appWidgetId)] = config.timerBadgeBgOpacity.coerceIn(0, 100)
            prefs[keyStopwatchBadgeBgOpacity(appWidgetId)] = config.stopwatchBadgeBgOpacity.coerceIn(0, 100)
            prefs[keyLauncherBadgeBgOpacity(appWidgetId)] = config.launcherBadgeBgOpacity.coerceIn(0, 100)
            prefs[keyAlarmBadgeAlign(appWidgetId)] = config.alarmBadgeAlign.name
            prefs[keyTimerBadgeAlign(appWidgetId)] = config.timerBadgeAlign.name
            prefs[keyStopwatchBadgeAlign(appWidgetId)] = config.stopwatchBadgeAlign.name
            prefs[keyLauncherBadgeAlign(appWidgetId)] = config.launcherBadgeAlign.name
            prefs[keyTimerQuickToggle(appWidgetId)] = config.timerQuickToggleEnabled
            prefs[keyStopwatchQuickToggle(appWidgetId)] = config.stopwatchQuickToggleEnabled
            prefs[keyToolBadgeAutoSuggestBg(appWidgetId)] = config.toolBadgeAutoSuggestBg
            prefs[keyToolBadgeBgColor(appWidgetId)] = config.toolBadgeBgColorArgb
            prefs[keyToolBadgeBgOpacity(appWidgetId)] = config.toolBadgeBgOpacity.coerceIn(0, 100)
            prefs[keyToolBadgeAlignEnd(appWidgetId)] = config.toolBadgeAlignEnd
            prefs[keyToolBadgeScale(appWidgetId)] = config.toolBadgeScalePercent.coerceIn(80, 130)
            prefs[keyAlarmBadgeDisplayMode(appWidgetId)] = config.alarmBadgeDisplayMode.name
            prefs[keyTimerBadgeDisplayMode(appWidgetId)] = config.timerBadgeDisplayMode.name
            prefs[keyLockedTapAction(appWidgetId)] = config.lockedTapAction.name
            prefs[keyAlwaysShowToolLauncher(appWidgetId)] = config.alwaysShowToolLauncher
            prefs[keyEnableWidgetQuickToggle(appWidgetId)] = config.enableWidgetQuickToggle
            prefs[keyUseCustomLayout(appWidgetId)] = config.useCustomLayout
            prefs[keyModularLayoutJson(appWidgetId)] = config.modularLayout.toJsonString()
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
            prefs.remove(keyCustomBgColor(appWidgetId))
            prefs.remove(keyTextShadow(appWidgetId))
            prefs.remove(keyClockPrimaryColor(appWidgetId))
            prefs.remove(keyClockSecondaryColor(appWidgetId))
            prefs.remove(keyClockSlot1Color(appWidgetId))
            prefs.remove(keyClockSlot2Color(appWidgetId))
            prefs.remove(keyClockSlot3Color(appWidgetId))
            prefs.remove(keyClockSlot4Color(appWidgetId))
            prefs.remove(keyClockScale(appWidgetId))
            prefs.remove(keyDateTextColor(appWidgetId))
            prefs.remove(keyDateScale(appWidgetId))
            prefs.remove(keySideTextColor(appWidgetId))
            prefs.remove(keySideAccentColor(appWidgetId))
            prefs.remove(keySideScale(appWidgetId))
            prefs.remove(keyWeatherMonoIcon(appWidgetId))
            prefs.remove(keyShowToolBadge(appWidgetId))
            prefs.remove(keyToolBadgeColorMode(appWidgetId))
            prefs.remove(keyToolBadgeCustomColor(appWidgetId))
            prefs.remove(keyAlarmBadgeColor(appWidgetId))
            prefs.remove(keyTimerBadgeColor(appWidgetId))
            prefs.remove(keyStopwatchBadgeColor(appWidgetId))
            prefs.remove(keyLauncherBadgeColor(appWidgetId))
            prefs.remove(keyAlarmBadgeBgColor(appWidgetId))
            prefs.remove(keyTimerBadgeBgColor(appWidgetId))
            prefs.remove(keyStopwatchBadgeBgColor(appWidgetId))
            prefs.remove(keyLauncherBadgeBgColor(appWidgetId))
            prefs.remove(keyAlarmBadgeAutoSuggestBg(appWidgetId))
            prefs.remove(keyTimerBadgeAutoSuggestBg(appWidgetId))
            prefs.remove(keyStopwatchBadgeAutoSuggestBg(appWidgetId))
            prefs.remove(keyLauncherBadgeAutoSuggestBg(appWidgetId))
            prefs.remove(keyAlarmBadgeBgOpacity(appWidgetId))
            prefs.remove(keyTimerBadgeBgOpacity(appWidgetId))
            prefs.remove(keyStopwatchBadgeBgOpacity(appWidgetId))
            prefs.remove(keyLauncherBadgeBgOpacity(appWidgetId))
            prefs.remove(keyAlarmBadgeAlign(appWidgetId))
            prefs.remove(keyTimerBadgeAlign(appWidgetId))
            prefs.remove(keyStopwatchBadgeAlign(appWidgetId))
            prefs.remove(keyLauncherBadgeAlign(appWidgetId))
            prefs.remove(keyAlarmBadgeAlignEnd(appWidgetId))
            prefs.remove(keyTimerBadgeAlignEnd(appWidgetId))
            prefs.remove(keyStopwatchBadgeAlignEnd(appWidgetId))
            prefs.remove(keyLauncherBadgeAlignEnd(appWidgetId))
            prefs.remove(keyTimerQuickToggle(appWidgetId))
            prefs.remove(keyStopwatchQuickToggle(appWidgetId))
            prefs.remove(keyToolBadgeAutoSuggestBg(appWidgetId))
            prefs.remove(keyToolBadgeBgColor(appWidgetId))
            prefs.remove(keyToolBadgeBgOpacity(appWidgetId))
            prefs.remove(keyToolBadgeAlignEnd(appWidgetId))
            prefs.remove(keyToolBadgeScale(appWidgetId))
            prefs.remove(keyAlarmBadgeDisplayMode(appWidgetId))
            prefs.remove(keyTimerBadgeDisplayMode(appWidgetId))
            prefs.remove(keyLockedTapAction(appWidgetId))
            prefs.remove(keyAlwaysShowToolLauncher(appWidgetId))
            prefs.remove(keyEnableWidgetQuickToggle(appWidgetId))
            prefs.remove(keyUseCustomLayout(appWidgetId))
            prefs.remove(keyModularLayoutJson(appWidgetId))
        }
    }
}

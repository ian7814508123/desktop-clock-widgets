package com.ian.deskclockwidgets.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ian.deskclockwidgets.BatteryState
import com.ian.deskclockwidgets.ClockLayoutMode
import com.ian.deskclockwidgets.clock.ClockCategory
import com.ian.deskclockwidgets.clock.ClockFaceRegistry
import com.ian.deskclockwidgets.data.ActiveToolKind
import com.ian.deskclockwidgets.data.AlarmBadgeDisplayMode
import com.ian.deskclockwidgets.data.SmallWidgetContent
import com.ian.deskclockwidgets.data.TimerBadgeDisplayMode
import com.ian.deskclockwidgets.data.ToolBadgeAlign
import com.ian.deskclockwidgets.data.ToolBadgeColorMode
import com.ian.deskclockwidgets.data.UpcomingCalendarEvent
import com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT
import com.ian.deskclockwidgets.data.WeatherInfo
import com.ian.deskclockwidgets.data.WidgetInstanceConfig
import com.ian.deskclockwidgets.ui.theme.SurfaceColorAdvisor
import com.ian.deskclockwidgets.ui.theme.WidgetDynamicPalette
import com.ian.deskclockwidgets.widget.ClockFaceBitmapRenderer
import com.ian.deskclockwidgets.widget.SideToolBitmapRenderer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class WidgetEditorMode {
    STYLE_SWITCH,
    LAYOUT_EDIT,
    APPEARANCE_EDIT
}

enum class WidgetEditTarget(val label: String) {
    GLOBAL("底板"),
    CLOCK("時鐘"),
    DATE("日期與電量"),
    TOOL_STATUS("工具狀態"),
    SIDE_WIDGET("小工具")
}

enum class ToolBadgePreviewMode(val label: String) {
    ALARM("鬧鐘"),
    TIMER("計時"),
    STOPWATCH("碼錶"),
    IDLE_LAUNCHER("空閒")
}

private data class ColorSwatchOption(
    val label: String,
    val argb: Int
)

// 精簡預設色票：僅保留 預設 + 黑、白、藍、黃、紅 五色，其餘由調色盤自由挑選
private val BackgroundSwatches = listOf(
    ColorSwatchOption("預設", WIDGET_COLOR_DEFAULT),
    ColorSwatchOption("黑", AndroidColor.parseColor("#000000")),
    ColorSwatchOption("白", AndroidColor.parseColor("#FFFFFF")),
    ColorSwatchOption("藍", AndroidColor.parseColor("#2962FF")),
    ColorSwatchOption("黃", AndroidColor.parseColor("#FFD166")),
    ColorSwatchOption("紅", AndroidColor.parseColor("#E53935"))
)

private val ForegroundSwatches = listOf(
    ColorSwatchOption("預設", WIDGET_COLOR_DEFAULT),
    ColorSwatchOption("黑", AndroidColor.parseColor("#181818")),
    ColorSwatchOption("白", AndroidColor.parseColor("#FFFFFF")),
    ColorSwatchOption("藍", AndroidColor.parseColor("#42A5F5")),
    ColorSwatchOption("黃", AndroidColor.parseColor("#FFD166")),
    ColorSwatchOption("紅", AndroidColor.parseColor("#EF5350"))
)

/**
 * 外觀調整模式專用：以與桌面 Glance Widget 完全一致的離屏 Bitmap 渲染預覽，
 * 讓使用者直接點擊預覽框內元件（時鐘／日期電量／側邊小工具／底板）進行細項外觀自訂。
 */
@Composable
fun WidgetAppearancePreview(
    config: WidgetInstanceConfig,
    isSmallPreview: Boolean,
    previewTier: String,
    batteryState: BatteryState,
    weatherData: WeatherInfo?,
    calendarEvents: List<UpcomingCalendarEvent>,
    dynamicPalette: WidgetDynamicPalette?,
    selectedTarget: WidgetEditTarget,
    onSelectTarget: (WidgetEditTarget) -> Unit,
    toolBadgePreviewMode: ToolBadgePreviewMode = ToolBadgePreviewMode.ALARM,
    modifier: Modifier = Modifier
) {
    val showSideOnly = isSmallPreview && config.smallWidgetContent == SmallWidgetContent.SIDE_WIDGET
    val showClockOnly = isSmallPreview || config.layoutMode == ClockLayoutMode.SINGLE
    val isCompact = previewTier == "2x1" || previewTier == "4x1"
    val showCornerDate = config.showCornerDate && !isCompact
    val showBattery = config.showBattery && previewTier != "2x1"
    val showToolStatus = config.showToolStatusBadge && previewTier != "2x1"

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable { onSelectTarget(WidgetEditTarget.GLOBAL) }
    ) {
        when {
            config.useCustomLayout && previewTier != "2x1" -> {
                ModularAppearancePreview(
                    config = config,
                    batteryState = batteryState,
                    weatherData = weatherData,
                    calendarEvents = calendarEvents,
                    dynamicPalette = dynamicPalette,
                    showCornerDate = config.showCornerDate,
                    showBattery = showBattery,
                    showToolStatus = showToolStatus,
                    toolBadgePreviewMode = toolBadgePreviewMode,
                    selectedTarget = selectedTarget,
                    onSelectTarget = onSelectTarget,
                    modifier = Modifier.fillMaxSize()
                )
            }
            showSideOnly -> {
                AppearanceSidePanePreview(
                    config = config,
                    weatherData = weatherData,
                    calendarEvents = calendarEvents,
                    dynamicPalette = dynamicPalette,
                    compact = previewTier == "2x1",
                    isSelected = selectedTarget == WidgetEditTarget.SIDE_WIDGET,
                    onClick = { onSelectTarget(WidgetEditTarget.SIDE_WIDGET) },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                )
            }
            showClockOnly -> {
                AppearanceClockPanePreview(
                    config = config,
                    batteryState = batteryState,
                    dynamicPalette = dynamicPalette,
                    showCornerDate = showCornerDate,
                    showBattery = showBattery,
                    showToolStatus = showToolStatus,
                    toolBadgePreviewMode = toolBadgePreviewMode,
                    selectedTarget = selectedTarget,
                    onSelectTarget = onSelectTarget,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                )
            }
            config.layoutMode == ClockLayoutMode.DUAL_LEFT_LARGE -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppearanceClockPanePreview(
                        config = config,
                        batteryState = batteryState,
                        dynamicPalette = dynamicPalette,
                        showCornerDate = showCornerDate,
                        showBattery = showBattery,
                        showToolStatus = showToolStatus,
                        toolBadgePreviewMode = toolBadgePreviewMode,
                        selectedTarget = selectedTarget,
                        onSelectTarget = onSelectTarget,
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.70f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    AppearanceSidePanePreview(
                        config = config,
                        weatherData = weatherData,
                        calendarEvents = calendarEvents,
                        dynamicPalette = dynamicPalette,
                        compact = previewTier == "4x1",
                        isSelected = selectedTarget == WidgetEditTarget.SIDE_WIDGET,
                        onClick = { onSelectTarget(WidgetEditTarget.SIDE_WIDGET) },
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.30f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                }
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppearanceSidePanePreview(
                        config = config,
                        weatherData = weatherData,
                        calendarEvents = calendarEvents,
                        dynamicPalette = dynamicPalette,
                        compact = previewTier == "4x1",
                        isSelected = selectedTarget == WidgetEditTarget.SIDE_WIDGET,
                        onClick = { onSelectTarget(WidgetEditTarget.SIDE_WIDGET) },
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.30f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    AppearanceClockPanePreview(
                        config = config,
                        batteryState = batteryState,
                        dynamicPalette = dynamicPalette,
                        showCornerDate = showCornerDate,
                        showBattery = showBattery,
                        showToolStatus = showToolStatus,
                        toolBadgePreviewMode = toolBadgePreviewMode,
                        selectedTarget = selectedTarget,
                        onSelectTarget = onSelectTarget,
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.70f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun ModularAppearancePreview(
    config: WidgetInstanceConfig,
    batteryState: BatteryState,
    weatherData: WeatherInfo?,
    calendarEvents: List<UpcomingCalendarEvent>,
    dynamicPalette: WidgetDynamicPalette?,
    showCornerDate: Boolean,
    showBattery: Boolean,
    showToolStatus: Boolean,
    toolBadgePreviewMode: ToolBadgePreviewMode,
    selectedTarget: WidgetEditTarget,
    onSelectTarget: (WidgetEditTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density.coerceAtLeast(2f)
    val layout = config.modularLayout

    val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
    val isLightAnalog = !config.useDynamicTheme &&
            config.customBgColorArgb == WIDGET_COLOR_DEFAULT &&
            category == ClockCategory.ANALOG &&
            (config.analogStyleIdx % 3 == 0)
    val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
    val isLightBg = isLightAnalog && bgAlpha >= 0.45f
    val baseClockBg = when {
        dynamicPalette != null -> dynamicPalette.clockSurface
        config.customBgColorArgb != WIDGET_COLOR_DEFAULT -> Color(config.customBgColorArgb)
        category == ClockCategory.ANALOG -> ClockFaceRegistry.getFace(ClockCategory.ANALOG, config.analogStyleIdx).backgroundColor
        else -> Color.Black
    }
    val clockPaneBg = baseClockBg.copy(alpha = bgAlpha)
    val baseSideBg = when {
        dynamicPalette != null -> dynamicPalette.sideSurface
        config.customBgColorArgb != WIDGET_COLOR_DEFAULT -> Color(config.customBgColorArgb)
        else -> Color.Black
    }
    val sidePaneBg = baseSideBg.copy(alpha = bgAlpha)
    val dateTextColorArgb = when {
        config.dateTextColorArgb != WIDGET_COLOR_DEFAULT -> config.dateTextColorArgb
        dynamicPalette != null -> dynamicPalette.accentArgb
        isLightBg -> AndroidColor.parseColor("#181818")
        else -> AndroidColor.parseColor("#E0E0EA")
    }
    val dateStr = remember { SimpleDateFormat("EEEE, M月d日", Locale.getDefault()).format(Date()) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val canvasW = maxWidth.value.coerceAtLeast(1f)
        val canvasH = maxHeight.value.coerceAtLeast(1f)
        val canvasWPx = with(LocalDensity.current) { maxWidth.toPx().coerceAtLeast(1f) }
        val canvasHPx = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(1f) }

        // 1. 時鐘模組
        val clockB = layout.clock
        val clockW = (clockB.w * canvasW).coerceAtLeast(24f)
        val clockH = (clockB.h * canvasH).coerceAtLeast(24f)
        val clockBmp = remember(
            clockW, clockH, config.clockCategoryPage, config.digitalStyleIdx,
            config.analogStyleIdx, config.flipStyleIdx, config.is24Hour,
            config.clockPrimaryColorArgb, config.clockSecondaryColorArgb,
            config.clockSlot1ColorArgb, config.clockSlot2ColorArgb,
            config.clockSlot3ColorArgb, config.clockSlot4ColorArgb,
            config.clockScalePercent, config.textShadowEnabled
        ) {
            ClockFaceBitmapRenderer.renderClockBitmap(
                context = context,
                config = config,
                widthPx = (clockW * density).roundToInt().coerceIn(180, 1000),
                heightPx = (clockH * density).roundToInt().coerceIn(80, 600)
            )
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((clockB.x * canvasWPx).roundToInt(), (clockB.y * canvasHPx).roundToInt()) }
                .width(clockW.dp)
                .height(clockH.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(clockPaneBg)
                .border(
                    width = if (selectedTarget == WidgetEditTarget.CLOCK) 2.dp else 0.dp,
                    color = if (selectedTarget == WidgetEditTarget.CLOCK) Color(0xFF81C7D4) else Color.Transparent,
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable { onSelectTarget(WidgetEditTarget.CLOCK) },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = clockBmp.asImageBitmap(),
                contentDescription = "Clock Preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. 側邊小工具（天氣／日曆）
        if (config.hasAnySideWidgetEnabled) {
            val sideB = layout.sideWidget
            val sideW = (sideB.w * canvasW).coerceAtLeast(24f)
            val sideH = (sideB.h * canvasH).coerceAtLeast(24f)
            val showWeather = when {
                config.showWeather && !config.showCalendar -> true
                !config.showWeather && config.showCalendar -> false
                else -> config.sideWidgetPage % 2 == 1
            }
            val compactSide = sideH < 95f
            val sideBmp = remember(
                sideW, sideH, showWeather, compactSide, weatherData, calendarEvents,
                config.isFahrenheit, config.sideTextColorArgb, config.sideAccentColorArgb,
                config.sideScalePercent, config.weatherMonochromeIcon, config.textShadowEnabled,
                dynamicPalette
            ) {
                val bmpW = (sideW * density).roundToInt().coerceIn(120, 700)
                val bmpH = (sideH * density).roundToInt().coerceIn(80, 600)
                if (showWeather) {
                    SideToolBitmapRenderer.renderWeatherBitmap(weatherData, config, bmpW, bmpH, compactSide)
                } else {
                    SideToolBitmapRenderer.renderCalendarBitmap(
                        events = calendarEvents,
                        widthPx = bmpW,
                        heightPx = bmpH,
                        compact = compactSide,
                        accentColorInt = dynamicPalette?.accentArgb ?: AndroidColor.parseColor("#81C7D4"),
                        config = config
                    )
                }
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset((sideB.x * canvasWPx).roundToInt(), (sideB.y * canvasHPx).roundToInt()) }
                    .width(sideW.dp)
                    .height(sideH.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(sidePaneBg)
                    .border(
                        width = if (selectedTarget == WidgetEditTarget.SIDE_WIDGET) 2.dp else 0.dp,
                        color = if (selectedTarget == WidgetEditTarget.SIDE_WIDGET) Color(0xFF81C7D4) else Color.Transparent,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.SIDE_WIDGET) },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = sideBmp.asImageBitmap(),
                    contentDescription = "Side Widget Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 3. 電量模組（與桌面同樣結合模組框尺寸與外觀「字體大小」滑桿）
        if (showBattery) {
            val batB = layout.battery
            val batW = (batB.w * canvasW).coerceAtLeast(20f)
            val batH = (batB.h * canvasH).coerceAtLeast(14f)
            val dateUserFactor = config.dateScalePercent.coerceIn(80, 140) / 140f
            val targetBatW = (batW * dateUserFactor).coerceAtLeast(16f)
            val targetBatH = (batH * dateUserFactor).coerceAtLeast(10f)
            val batScalePct = ((targetBatH / 16f) * 100f).roundToInt().coerceIn(60, 320)
            val batBmp = remember(
                batteryState.level, batteryState.isCharging, isLightBg,
                config.dateTextColorArgb, batScalePct, config.textShadowEnabled
            ) {
                ClockFaceBitmapRenderer.renderBatteryBadgeBitmap(
                    level = batteryState.level,
                    isCharging = batteryState.isCharging,
                    isLightBg = isLightBg,
                    density = density,
                    overrideTextColorArgb = config.dateTextColorArgb,
                    scalePercent = batScalePct,
                    textShadowEnabled = config.textShadowEnabled
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset((batB.x * canvasWPx).roundToInt(), (batB.y * canvasHPx).roundToInt()) }
                    .width(batW.dp)
                    .height(batH.dp)
                    .border(
                        width = if (selectedTarget == WidgetEditTarget.DATE) 1.5.dp else 0.dp,
                        color = if (selectedTarget == WidgetEditTarget.DATE) Color(0xFFFFD166) else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.DATE) },
                contentAlignment = Alignment.CenterStart
            ) {
                Image(
                    bitmap = batBmp.asImageBitmap(),
                    contentDescription = "Battery Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(targetBatW.dp, targetBatH.dp)
                )
            }
        }

        // 4. 日期模組（與桌面同樣結合模組框尺寸與外觀「字體大小」滑桿）
        if (showCornerDate) {
            val dateB = layout.date
            val dateW = (dateB.w * canvasW).coerceAtLeast(28f)
            val dateH = (dateB.h * canvasH).coerceAtLeast(16f)
            val dateUserFactor = config.dateScalePercent.coerceIn(80, 140) / 140f
            val targetDateW = (dateW * dateUserFactor).coerceAtLeast(20f)
            val targetDateH = (dateH * dateUserFactor).coerceAtLeast(12f)
            val dateScalePct = ((targetDateH / 18f) * 100f).roundToInt().coerceIn(60, 320)
            val dateBmp = remember(dateStr, dateTextColorArgb, dateScalePct, config.textShadowEnabled) {
                ClockFaceBitmapRenderer.renderDateBadgeBitmap(
                    dateText = dateStr,
                    textColorArgb = dateTextColorArgb,
                    scalePercent = dateScalePct,
                    textShadowEnabled = config.textShadowEnabled,
                    density = density
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset((dateB.x * canvasWPx).roundToInt(), (dateB.y * canvasHPx).roundToInt()) }
                    .width(dateW.dp)
                    .height(dateH.dp)
                    .border(
                        width = if (selectedTarget == WidgetEditTarget.DATE) 1.5.dp else 0.dp,
                        color = if (selectedTarget == WidgetEditTarget.DATE) Color(0xFFFFD166) else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.DATE) },
                contentAlignment = Alignment.CenterStart
            ) {
                Image(
                    bitmap = dateBmp.asImageBitmap(),
                    contentDescription = dateStr,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(targetDateW.dp, targetDateH.dp)
                )
            }
        }

        // 5. 工具狀態統一群組模組（與桌面同樣依寬高雙向等比約束）
        if (showToolStatus) {
            val toolB = layout.toolGroup
            val toolW = (toolB.w * canvasW).coerceAtLeast(28f)
            val toolH = (toolB.h * canvasH).coerceAtLeast(20f)
            val anyQuickToggle = config.timerQuickToggleEnabled || config.stopwatchQuickToggleEnabled
            val singlePillBaseW = if (anyQuickToggle) {
                ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP +
                    ClockFaceBitmapRenderer.TOOL_QUICK_TOGGLE_GAP_DP +
                    ClockFaceBitmapRenderer.TOOL_QUICK_TOGGLE_BASE_SIZE_DP
            } else {
                ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP
            }
            val requiredBaseW = when (toolBadgePreviewMode) {
                ToolBadgePreviewMode.IDLE_LAUNCHER -> ClockFaceBitmapRenderer.TOOL_PILL_BASE_HEIGHT_DP
                ToolBadgePreviewMode.ALARM,
                ToolBadgePreviewMode.TIMER,
                ToolBadgePreviewMode.STOPWATCH -> singlePillBaseW
            }
            val previewAlign = when (toolBadgePreviewMode) {
                ToolBadgePreviewMode.IDLE_LAUNCHER -> config.launcherBadgeAlign
                ToolBadgePreviewMode.ALARM -> config.alarmBadgeAlign
                ToolBadgePreviewMode.TIMER -> config.timerBadgeAlign
                ToolBadgePreviewMode.STOPWATCH -> config.stopwatchBadgeAlign
            }
            val previewBoxAlign = when (previewAlign) {
                ToolBadgeAlign.START -> Alignment.CenterStart
                ToolBadgeAlign.CENTER -> Alignment.Center
                ToolBadgeAlign.END -> Alignment.CenterEnd
            }
            val previewHorizAlign = when (previewAlign) {
                ToolBadgeAlign.START -> Alignment.Start
                ToolBadgeAlign.CENTER -> Alignment.CenterHorizontally
                ToolBadgeAlign.END -> Alignment.End
            }
            val fitScale = minOf(toolH / 22f, toolW / requiredBaseW).coerceIn(0.60f, 3.20f)
            val effectiveScalePct = (fitScale * 100f).roundToInt().coerceIn(60, 320)
            Box(
                modifier = Modifier
                    .offset { IntOffset((toolB.x * canvasWPx).roundToInt(), (toolB.y * canvasHPx).roundToInt()) }
                    .width(toolW.dp)
                    .height(toolH.dp)
                    .border(
                        width = if (selectedTarget == WidgetEditTarget.TOOL_STATUS) 1.5.dp else 0.dp,
                        color = if (selectedTarget == WidgetEditTarget.TOOL_STATUS) Color(0xFFFFD166) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.TOOL_STATUS) },
                contentAlignment = previewBoxAlign
            ) {
                when (toolBadgePreviewMode) {
                    ToolBadgePreviewMode.IDLE_LAUNCHER -> {
                        val launcherAccent = ClockFaceBitmapRenderer.resolveLauncherAccentColorArgb(config, dateTextColorArgb)
                        val launcherAutoBg = config.resolvedLauncherAutoSuggestBg()
                        val launcherCustomBg = config.resolvedLauncherBgColor()
                        val launcherBgOpacity = config.launcherBadgeBgOpacity
                        val launcherBmp = remember(
                            launcherAccent, launcherBgOpacity, effectiveScalePct,
                            config.textShadowEnabled, launcherAutoBg, launcherCustomBg, isLightBg, density
                        ) {
                            ClockFaceBitmapRenderer.renderToolLauncherMiniButtonBitmap(
                                accentColorArgb = launcherAccent,
                                bgOpacityPercent = launcherBgOpacity,
                                isLightBg = isLightBg,
                                density = density,
                                scalePercent = effectiveScalePct,
                                textShadowEnabled = config.textShadowEnabled,
                                autoSuggestBg = launcherAutoBg,
                                customBgColorArgb = launcherCustomBg
                            )
                        }
                        Image(
                            bitmap = launcherBmp.asImageBitmap(),
                            contentDescription = "Launcher Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size((22f * fitScale).dp)
                        )
                    }
                    ToolBadgePreviewMode.ALARM,
                    ToolBadgePreviewMode.TIMER,
                    ToolBadgePreviewMode.STOPWATCH -> {
                        val sampleKind = when (toolBadgePreviewMode) {
                            ToolBadgePreviewMode.ALARM -> ActiveToolKind.ALARM
                            ToolBadgePreviewMode.TIMER -> ActiveToolKind.TIMER
                            else -> ActiveToolKind.STOPWATCH
                        }
                        val sampleLabel = when (sampleKind) {
                            ActiveToolKind.ALARM -> if (config.alarmBadgeDisplayMode == AlarmBadgeDisplayMode.RING_TIME) "07:00" else "-1:30"
                            ActiveToolKind.TIMER -> if (config.timerBadgeDisplayMode == TimerBadgeDisplayMode.REMAINING) "04:30" else "14:35"
                            ActiveToolKind.STOPWATCH -> "00:30"
                        }
                        val accent = ClockFaceBitmapRenderer.resolveToolAccentColorArgb(sampleKind, config, dateTextColorArgb)
                        val toolAutoBg = config.toolAutoSuggestBgFor(sampleKind)
                        val toolCustomBg = config.toolBgColorFor(sampleKind)
                        val toolOpacity = config.toolBgOpacityFor(sampleKind)
                        val pillBmp = remember(
                            sampleKind, sampleLabel, accent, toolOpacity,
                            effectiveScalePct, config.textShadowEnabled, toolAutoBg, toolCustomBg, isLightBg, density
                        ) {
                            ClockFaceBitmapRenderer.renderToolStatusPillBitmap(
                                context = context,
                                kind = sampleKind,
                                labelText = sampleLabel,
                                accentColorArgb = accent,
                                bgOpacityPercent = toolOpacity,
                                isLightBg = isLightBg,
                                density = density,
                                scalePercent = effectiveScalePct,
                                textShadowEnabled = config.textShadowEnabled,
                                autoSuggestBg = toolAutoBg,
                                customBgColorArgb = toolCustomBg
                            )
                        }
                        val showQuick = config.toolQuickToggleFor(sampleKind)
                        val toggleBmp = remember(
                            showQuick, accent, toolOpacity, effectiveScalePct,
                            config.textShadowEnabled, toolAutoBg, toolCustomBg, isLightBg, density
                        ) {
                            if (showQuick) {
                                ClockFaceBitmapRenderer.renderToolQuickToggleBitmap(
                                    isRunning = true,
                                    accentColorArgb = accent,
                                    bgOpacityPercent = toolOpacity,
                                    isLightBg = isLightBg,
                                    density = density,
                                    scalePercent = effectiveScalePct,
                                    textShadowEnabled = config.textShadowEnabled,
                                    autoSuggestBg = toolAutoBg,
                                    customBgColorArgb = toolCustomBg
                                )
                            } else {
                                null
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(
                                (4f * fitScale).dp,
                                previewHorizAlign
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Image(
                                bitmap = pillBmp.asImageBitmap(),
                                contentDescription = "Tool Pill Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(
                                    (ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP * fitScale).dp,
                                    (ClockFaceBitmapRenderer.TOOL_PILL_BASE_HEIGHT_DP * fitScale).dp
                                )
                            )
                            if (toggleBmp != null) {
                                Image(
                                    bitmap = toggleBmp.asImageBitmap(),
                                    contentDescription = "Quick Toggle Preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size((22f * fitScale).dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceClockPanePreview(
    config: WidgetInstanceConfig,
    batteryState: BatteryState,
    dynamicPalette: WidgetDynamicPalette?,
    showCornerDate: Boolean,
    showBattery: Boolean,
    showToolStatus: Boolean,
    toolBadgePreviewMode: ToolBadgePreviewMode,
    selectedTarget: WidgetEditTarget,
    onSelectTarget: (WidgetEditTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density.coerceAtLeast(2f)
    val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
    val isLightAnalog = !config.useDynamicTheme &&
            config.customBgColorArgb == WIDGET_COLOR_DEFAULT &&
            category == ClockCategory.ANALOG &&
            (config.analogStyleIdx % 3 == 0)
    val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
    val basePaneBg = when {
        dynamicPalette != null -> dynamicPalette.clockSurface
        config.customBgColorArgb != WIDGET_COLOR_DEFAULT -> Color(config.customBgColorArgb)
        category == ClockCategory.ANALOG -> ClockFaceRegistry.getFace(ClockCategory.ANALOG, config.analogStyleIdx).backgroundColor
        else -> Color.Black
    }
    val paneBg = basePaneBg.copy(alpha = bgAlpha)

    val dateTextColorArgb = when {
        config.dateTextColorArgb != WIDGET_COLOR_DEFAULT -> config.dateTextColorArgb
        dynamicPalette != null -> dynamicPalette.accentArgb
        isLightAnalog && bgAlpha >= 0.45f -> AndroidColor.parseColor("#181818")
        else -> AndroidColor.parseColor("#E0E0EA")
    }
    val dateStr = remember { SimpleDateFormat("EEEE, M月d日", Locale.getDefault()).format(Date()) }
    val dateScale = config.dateScalePercent.coerceIn(80, 140) / 100f

    val clockSelected = selectedTarget == WidgetEditTarget.CLOCK
    val dateSelected = selectedTarget == WidgetEditTarget.DATE
    val toolStatusSelected = selectedTarget == WidgetEditTarget.TOOL_STATUS

    BoxWithConstraints(
        modifier = modifier
            .background(paneBg)
            .border(
                width = if (clockSelected) 2.dp else 0.dp,
                color = if (clockSelected) Color(0xFF81C7D4) else Color.Transparent,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { onSelectTarget(WidgetEditTarget.CLOCK) },
        contentAlignment = Alignment.Center
    ) {
        val bmpW = (maxWidth.value * density).roundToInt().coerceIn(220, 1000)
        val bmpH = (maxHeight.value * density).roundToInt().coerceIn(100, 600)
        val clockBmp = remember(
            bmpW,
            bmpH,
            config.clockCategoryPage,
            config.digitalStyleIdx,
            config.analogStyleIdx,
            config.flipStyleIdx,
            config.is24Hour,
            config.clockPrimaryColorArgb,
            config.clockSecondaryColorArgb,
            config.clockSlot1ColorArgb,
            config.clockSlot2ColorArgb,
            config.clockSlot3ColorArgb,
            config.clockSlot4ColorArgb,
            config.clockScalePercent,
            config.textShadowEnabled
        ) {
            ClockFaceBitmapRenderer.renderClockBitmap(
                context = context,
                config = config,
                widthPx = bmpW,
                heightPx = bmpH
            )
        }

        Image(
            bitmap = clockBmp.asImageBitmap(),
            contentDescription = "Clock Preview",
            contentScale = if (isLightAnalog && config.clockScalePercent == 100) ContentScale.FillBounds else ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        if (showBattery) {
            val batBmp = remember(
                batteryState.level,
                batteryState.isCharging,
                isLightAnalog,
                bgAlpha,
                config.dateTextColorArgb,
                config.dateScalePercent,
                config.textShadowEnabled
            ) {
                ClockFaceBitmapRenderer.renderBatteryBadgeBitmap(
                    level = batteryState.level,
                    isCharging = batteryState.isCharging,
                    isLightBg = isLightAnalog && bgAlpha >= 0.45f,
                    density = density,
                    overrideTextColorArgb = config.dateTextColorArgb,
                    scalePercent = config.dateScalePercent,
                    textShadowEnabled = config.textShadowEnabled
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, top = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(
                        width = if (dateSelected) 1.5.dp else 0.dp,
                        color = if (dateSelected) Color(0xFFFFD166) else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.DATE) }
                    .padding(2.dp)
            ) {
                Image(
                    bitmap = batBmp.asImageBitmap(),
                    contentDescription = "Battery Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height((16f * dateScale).dp)
                )
            }
        }

        if (showCornerDate) {
            val dateBmp = remember(
                dateStr,
                dateTextColorArgb,
                config.dateScalePercent,
                config.textShadowEnabled
            ) {
                ClockFaceBitmapRenderer.renderDateBadgeBitmap(
                    dateText = dateStr,
                    textColorArgb = dateTextColorArgb,
                    scalePercent = config.dateScalePercent,
                    textShadowEnabled = config.textShadowEnabled,
                    density = density
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(
                        width = if (dateSelected) 1.5.dp else 0.dp,
                        color = if (dateSelected) Color(0xFFFFD166) else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.DATE) }
                    .padding(2.dp)
            ) {
                Image(
                    bitmap = dateBmp.asImageBitmap(),
                    contentDescription = dateStr,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height((18f * dateScale).dp)
                )
            }
        }

        if (showToolStatus) {
            val badgeScale = config.toolBadgeScalePercent.coerceIn(80, 130) / 100f
            val isLightBg = isLightAnalog && bgAlpha >= 0.45f
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        width = if (toolStatusSelected) 1.5.dp else 0.dp,
                        color = if (toolStatusSelected) Color(0xFFFFD166) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectTarget(WidgetEditTarget.TOOL_STATUS) }
                    .padding(2.dp)
            ) {
                when (toolBadgePreviewMode) {
                    ToolBadgePreviewMode.IDLE_LAUNCHER -> {
                        val launcherAccent = ClockFaceBitmapRenderer.resolveLauncherAccentColorArgb(
                            config = config,
                            dateTextColorArgb = dateTextColorArgb
                        )
                        val launcherAutoBg = config.resolvedLauncherAutoSuggestBg()
                        val launcherCustomBg = config.resolvedLauncherBgColor()
                        val launcherOpacity = config.launcherBadgeBgOpacity
                        val launcherBmp = remember(
                            launcherAccent,
                            launcherOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            launcherAutoBg,
                            launcherCustomBg,
                            isLightBg,
                            density
                        ) {
                            ClockFaceBitmapRenderer.renderToolLauncherMiniButtonBitmap(
                                accentColorArgb = launcherAccent,
                                bgOpacityPercent = launcherOpacity,
                                isLightBg = isLightBg,
                                density = density,
                                scalePercent = config.toolBadgeScalePercent,
                                textShadowEnabled = config.textShadowEnabled,
                                autoSuggestBg = launcherAutoBg,
                                customBgColorArgb = launcherCustomBg
                            )
                        }
                        Image(
                            bitmap = launcherBmp.asImageBitmap(),
                            contentDescription = "Tool Launcher Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size((22f * badgeScale).dp)
                        )
                    }
                    ToolBadgePreviewMode.ALARM,
                    ToolBadgePreviewMode.TIMER,
                    ToolBadgePreviewMode.STOPWATCH -> {
                        val sampleKind = when (toolBadgePreviewMode) {
                            ToolBadgePreviewMode.ALARM -> ActiveToolKind.ALARM
                            ToolBadgePreviewMode.TIMER -> ActiveToolKind.TIMER
                            else -> ActiveToolKind.STOPWATCH
                        }
                        val sampleLabel = when (sampleKind) {
                            ActiveToolKind.ALARM -> if (config.alarmBadgeDisplayMode == AlarmBadgeDisplayMode.RING_TIME) "07:00" else "-1:30"
                            ActiveToolKind.TIMER -> if (config.timerBadgeDisplayMode == TimerBadgeDisplayMode.REMAINING) "04:30" else "14:35"
                            ActiveToolKind.STOPWATCH -> "00:30"
                        }
                        val accent = remember(
                            sampleKind,
                            config.toolBadgeColorMode,
                            config.toolBadgeCustomColorArgb,
                            config.alarmBadgeColorArgb,
                            config.timerBadgeColorArgb,
                            config.stopwatchBadgeColorArgb,
                            dateTextColorArgb
                        ) {
                            ClockFaceBitmapRenderer.resolveToolAccentColorArgb(sampleKind, config, dateTextColorArgb)
                        }
                        val toolAutoBg = config.toolAutoSuggestBgFor(sampleKind)
                        val toolCustomBg = config.toolBgColorFor(sampleKind)
                        val toolOpacity = config.toolBgOpacityFor(sampleKind)
                        val pillBmp = remember(
                            sampleKind,
                            sampleLabel,
                            accent,
                            toolOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            toolAutoBg,
                            toolCustomBg,
                            isLightBg,
                            density
                        ) {
                            ClockFaceBitmapRenderer.renderToolStatusPillBitmap(
                                context = context,
                                kind = sampleKind,
                                labelText = sampleLabel,
                                accentColorArgb = accent,
                                bgOpacityPercent = toolOpacity,
                                isLightBg = isLightBg,
                                density = density,
                                scalePercent = config.toolBadgeScalePercent,
                                textShadowEnabled = config.textShadowEnabled,
                                autoSuggestBg = toolAutoBg,
                                customBgColorArgb = toolCustomBg
                            )
                        }
                        val showQuickTogglePreview = config.toolQuickToggleFor(sampleKind)
                        val toggleBmp = remember(
                            showQuickTogglePreview,
                            accent,
                            toolOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            toolAutoBg,
                            toolCustomBg,
                            isLightBg,
                            density
                        ) {
                            if (showQuickTogglePreview) {
                                ClockFaceBitmapRenderer.renderToolQuickToggleBitmap(
                                    isRunning = true,
                                    accentColorArgb = accent,
                                    bgOpacityPercent = toolOpacity,
                                    isLightBg = isLightBg,
                                    density = density,
                                    scalePercent = config.toolBadgeScalePercent,
                                    textShadowEnabled = config.textShadowEnabled,
                                    autoSuggestBg = toolAutoBg,
                                    customBgColorArgb = toolCustomBg
                                )
                            } else {
                                null
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((4f * badgeScale).dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                bitmap = pillBmp.asImageBitmap(),
                                contentDescription = "Tool Pill Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(
                                    (ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP * badgeScale).dp,
                                    (ClockFaceBitmapRenderer.TOOL_PILL_BASE_HEIGHT_DP * badgeScale).dp
                                )
                            )
                            if (toggleBmp != null) {
                                Image(
                                    bitmap = toggleBmp.asImageBitmap(),
                                    contentDescription = "Quick Toggle Preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size((22f * badgeScale).dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceSidePanePreview(
    config: WidgetInstanceConfig,
    weatherData: WeatherInfo?,
    calendarEvents: List<UpcomingCalendarEvent>,
    dynamicPalette: WidgetDynamicPalette?,
    compact: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density.coerceAtLeast(2f)
    val showWeatherTab = (config.sideWidgetPage % 2 == 1)
    val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
    val baseSideBg = when {
        dynamicPalette != null -> dynamicPalette.sideSurface
        config.customBgColorArgb != WIDGET_COLOR_DEFAULT -> Color(config.customBgColorArgb)
        else -> Color.Black
    }
    val sideBg = baseSideBg.copy(alpha = bgAlpha)

    BoxWithConstraints(
        modifier = modifier
            .background(sideBg)
            .border(
                width = if (isSelected) 2.dp else 0.dp,
                color = if (isSelected) Color(0xFF81C7D4) else Color.Transparent,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val bmpW = (maxWidth.value * density).roundToInt().coerceIn(160, 700)
        val bmpH = (maxHeight.value * density).roundToInt().coerceIn(90, 600)
        val sideBmp = remember(
            bmpW,
            bmpH,
            showWeatherTab,
            weatherData,
            calendarEvents,
            compact,
            dynamicPalette,
            config.isFahrenheit,
            config.showWeather,
            config.sideTextColorArgb,
            config.sideAccentColorArgb,
            config.sideScalePercent,
            config.textShadowEnabled,
            config.weatherMonochromeIcon
        ) {
            if (showWeatherTab) {
                SideToolBitmapRenderer.renderWeatherBitmap(
                    weather = weatherData,
                    config = config,
                    widthPx = bmpW,
                    heightPx = bmpH,
                    compact = compact
                )
            } else {
                SideToolBitmapRenderer.renderCalendarBitmap(
                    events = calendarEvents,
                    widthPx = bmpW,
                    heightPx = bmpH,
                    compact = compact,
                    accentColorInt = dynamicPalette?.accentArgb ?: AndroidColor.parseColor("#81C7D4"),
                    config = config
                )
            }
        }

        Image(
            bitmap = sideBmp.asImageBitmap(),
            contentDescription = if (showWeatherTab) "Weather Preview" else "Calendar Preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * 顯式模式切換鈕（僅用於 Widget 編輯器）：「樣式切換」vs「外觀調整」
 */
@Composable
fun WidgetEditorModeToggle(
    mode: WidgetEditorMode,
    onModeChange: (WidgetEditorMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1A1A22),
        border = BorderStroke(1.dp, Color(0xFF2E2E38)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                WidgetEditorMode.STYLE_SWITCH to "樣式切換",
                WidgetEditorMode.LAYOUT_EDIT to "佈局調整",
                WidgetEditorMode.APPEARANCE_EDIT to "外觀調整"
            ).forEach { (itemMode, label) ->
                val selected = mode == itemMode
                Surface(
                    onClick = { onModeChange(itemMode) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) Color(0xFF81C7D4) else Color.Transparent,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color(0xFF041E49) else Color(0xFFB4B4C2),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * 外觀調整模式下的目標選擇列，方便精準選取較小的元件（如角落日期／電量）。
 */
@Composable
fun WidgetTargetSelectorRow(
    availableTargets: List<WidgetEditTarget>,
    selectedTarget: WidgetEditTarget,
    onSelectTarget: (WidgetEditTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        availableTargets.forEach { target ->
            val selected = target == selectedTarget
            Surface(
                onClick = { onSelectTarget(target) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) Color(0xFF273A42) else Color(0xEE1A1A22),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) Color(0xFF81C7D4) else Color(0xFF2E2E38)
                ),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = target.label,
                        color = if (selected) Color(0xFF81C7D4) else Color(0xFFB0B0BE),
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 依選中目標動態展開對應的可自訂項目面板。
 */
@Composable
fun WidgetAppearanceInspectorPanel(
    config: WidgetInstanceConfig,
    selectedTarget: WidgetEditTarget,
    onConfigChange: (WidgetInstanceConfig) -> Unit,
    toolBadgePreviewMode: ToolBadgePreviewMode = ToolBadgePreviewMode.ALARM,
    onToolBadgePreviewModeChange: (ToolBadgePreviewMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1A1A22),
        border = BorderStroke(1.dp, Color(0xFF2E2E38)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (selectedTarget) {
                WidgetEditTarget.GLOBAL -> GlobalAppearanceSection(config, onConfigChange)
                WidgetEditTarget.CLOCK -> ClockAppearanceSection(config, onConfigChange)
                WidgetEditTarget.DATE -> DateBatteryAppearanceSection(config, onConfigChange)
                WidgetEditTarget.TOOL_STATUS -> ToolStatusAppearanceSection(
                    config = config,
                    onConfigChange = onConfigChange,
                    toolBadgePreviewMode = toolBadgePreviewMode,
                    onToolBadgePreviewModeChange = onToolBadgePreviewModeChange
                )
                WidgetEditTarget.SIDE_WIDGET -> SideWidgetAppearanceSection(config, onConfigChange)
            }
        }
    }
}

@Composable
private fun GlobalAppearanceSection(
    config: WidgetInstanceConfig,
    onConfigChange: (WidgetInstanceConfig) -> Unit
) {
    InspectorHeaderRow(
        title = "底板與背景",
        onReset = {
            onConfigChange(
                config.copy(
                    backgroundOpacity = 100,
                    useDynamicTheme = false,
                    customBgColorArgb = WIDGET_COLOR_DEFAULT,
                    textShadowEnabled = false
                )
            )
        }
    )

    InspectorSliderRow(
        label = "背景透明度",
        valueText = "${config.backgroundOpacity}%",
        value = config.backgroundOpacity.toFloat(),
        valueRange = 0f..100f,
        onValueChange = { onConfigChange(config.copy(backgroundOpacity = it.roundToInt().coerceIn(0, 100))) }
    )

    InspectorSwitchRow(
        title = "Material 3 動態主題色",
        subtitle = "跟隨手機桌布系統主題配色 (Android 12+)",
        checked = config.useDynamicTheme,
        onCheckedChange = { onConfigChange(config.copy(useDynamicTheme = it)) }
    )

    if (!config.useDynamicTheme) {
        ColorSwatchRow(
            label = "背景顏色",
            swatches = BackgroundSwatches,
            selectedArgb = config.customBgColorArgb,
            onSelect = { onConfigChange(config.copy(customBgColorArgb = it)) }
        )

        val fgReferenceArgb = config.clockPrimaryColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
            ?: AndroidColor.WHITE
        val suggestedBgArgb = remember(fgReferenceArgb) {
            SurfaceColorAdvisor.suggestSurfaceColor(fgReferenceArgb)
        }
        Surface(
            onClick = { onConfigChange(config.copy(customBgColorArgb = suggestedBgArgb)) },
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF23232D),
            border = BorderStroke(1.dp, Color(0xFF343442)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Color(suggestedBgArgb))
                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                )
                Text(
                    text = "一鍵智慧配色（自動搭配時鐘色）",
                    color = Color(0xFF81C7D4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    InspectorSwitchRow(
        title = "文字與圖示對比陰影",
        subtitle = "淺色桌布搭配透明背景時可顯著提升清晰度",
        checked = config.textShadowEnabled,
        onCheckedChange = { onConfigChange(config.copy(textShadowEnabled = it)) }
    )
}

@Composable
private fun ClockAppearanceSection(
    config: WidgetInstanceConfig,
    onConfigChange: (WidgetInstanceConfig) -> Unit
) {
    val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
    val styleIdx = when (category) {
        ClockCategory.DIGITAL -> config.digitalStyleIdx
        ClockCategory.ANALOG -> config.analogStyleIdx
        ClockCategory.FLIP -> config.flipStyleIdx
    }
    val face = ClockFaceRegistry.getFace(category, styleIdx)
    val categoryLabel = when (category) {
        ClockCategory.DIGITAL -> "數位時鐘 · ${face.displayName}"
        ClockCategory.ANALOG -> "指針時鐘 · ${face.displayName}"
        ClockCategory.FLIP -> "翻頁時鐘 · ${face.displayName}"
    }
    val hasCustomSlots = config.clockSlot1ColorArgb != WIDGET_COLOR_DEFAULT ||
            config.clockSlot2ColorArgb != WIDGET_COLOR_DEFAULT ||
            config.clockSlot3ColorArgb != WIDGET_COLOR_DEFAULT ||
            config.clockSlot4ColorArgb != WIDGET_COLOR_DEFAULT
    var expandFineSlots by remember(category) { mutableStateOf(hasCustomSlots) }

    InspectorHeaderRow(
        title = categoryLabel,
        onReset = {
            onConfigChange(
                config.copy(
                    clockPrimaryColorArgb = WIDGET_COLOR_DEFAULT,
                    clockSecondaryColorArgb = WIDGET_COLOR_DEFAULT,
                    clockSlot1ColorArgb = WIDGET_COLOR_DEFAULT,
                    clockSlot2ColorArgb = WIDGET_COLOR_DEFAULT,
                    clockSlot3ColorArgb = WIDGET_COLOR_DEFAULT,
                    clockSlot4ColorArgb = WIDGET_COLOR_DEFAULT,
                    clockScalePercent = 100
                )
            )
        }
    )

    when (category) {
        ClockCategory.ANALOG -> {
            ColorSwatchRow(
                label = "整體數字與主指針顏色",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockPrimaryColorArgb,
                onSelect = { onConfigChange(config.copy(clockPrimaryColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "刻度與輔助指針顏色",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSecondaryColorArgb,
                onSelect = { onConfigChange(config.copy(clockSecondaryColorArgb = it)) }
            )
        }
        ClockCategory.DIGITAL -> {
            ColorSwatchRow(
                label = "整體字體顏色",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockPrimaryColorArgb,
                onSelect = { onConfigChange(config.copy(clockPrimaryColorArgb = it)) }
            )
        }
        ClockCategory.FLIP -> {
            ColorSwatchRow(
                label = "翻頁卡片底色",
                swatches = BackgroundSwatches,
                selectedArgb = config.clockSecondaryColorArgb,
                onSelect = { onConfigChange(config.copy(clockSecondaryColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "整體數字顏色",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockPrimaryColorArgb,
                onSelect = { onConfigChange(config.copy(clockPrimaryColorArgb = it)) }
            )
        }
    }

    // 進階分區獨立配色折疊列（HH / : / MM / AM·PM 或 12 / 3 / 6 / 9）
    val slotSectionTitle = if (category == ClockCategory.ANALOG) {
        "四方位數字獨立配色（12 / 3 / 6 / 9）"
    } else {
        "分區獨立配色（小時 / 冒號 / 分鐘 / AM·PM）"
    }
    Surface(
        onClick = { expandFineSlots = !expandFineSlots },
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF22222C),
        border = BorderStroke(
            width = 1.dp,
            color = if (expandFineSlots || hasCustomSlots) Color(0xFF81C7D4).copy(alpha = 0.6f) else Color(0xFF323240)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = slotSectionTitle,
                color = if (expandFineSlots || hasCustomSlots) Color(0xFF81C7D4) else Color(0xFFD0D0DC),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (expandFineSlots) "收合 ▲" else "展開 ▼",
                color = Color(0xFF9A9AA6),
                fontSize = 11.5.sp
            )
        }
    }

    if (expandFineSlots) {
        if (category == ClockCategory.ANALOG) {
            ColorSwatchRow(
                label = "12 點數字",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot1ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot1ColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "3 點數字",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot2ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot2ColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "6 點數字",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot3ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot3ColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "9 點數字",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot4ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot4ColorArgb = it)) }
            )
        } else {
            ColorSwatchRow(
                label = "小時（HH）",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot1ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot1ColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "冒號（:）",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot2ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot2ColorArgb = it)) }
            )
            ColorSwatchRow(
                label = "分鐘（MM）",
                swatches = ForegroundSwatches,
                selectedArgb = config.clockSlot3ColorArgb,
                onSelect = { onConfigChange(config.copy(clockSlot3ColorArgb = it)) }
            )
            if (!config.is24Hour) {
                ColorSwatchRow(
                    label = "AM / PM",
                    swatches = ForegroundSwatches,
                    selectedArgb = config.clockSlot4ColorArgb,
                    onSelect = { onConfigChange(config.copy(clockSlot4ColorArgb = it)) }
                )
            }
        }
    }

    InspectorSliderRow(
        label = if (category == ClockCategory.ANALOG) "錶盤大小" else "字體大小",
        valueText = "${config.clockScalePercent}%",
        value = config.clockScalePercent.toFloat(),
        valueRange = 70f..120f,
        onValueChange = { onConfigChange(config.copy(clockScalePercent = it.roundToInt().coerceIn(70, 120))) }
    )
}

@Composable
private fun DateBatteryAppearanceSection(
    config: WidgetInstanceConfig,
    onConfigChange: (WidgetInstanceConfig) -> Unit
) {
    InspectorHeaderRow(
        title = "角落日期與電量",
        onReset = {
            onConfigChange(
                config.copy(
                    dateTextColorArgb = WIDGET_COLOR_DEFAULT,
                    dateScalePercent = 100
                )
            )
        }
    )

    ColorSwatchRow(
        label = "字體顏色",
        swatches = ForegroundSwatches,
        selectedArgb = config.dateTextColorArgb,
        onSelect = { onConfigChange(config.copy(dateTextColorArgb = it)) }
    )

    InspectorSliderRow(
        label = "字體大小",
        valueText = "${config.dateScalePercent}%",
        value = config.dateScalePercent.toFloat(),
        valueRange = 80f..140f,
        onValueChange = { onConfigChange(config.copy(dateScalePercent = it.roundToInt().coerceIn(80, 140))) }
    )
}

@Composable
private fun SideWidgetAppearanceSection(
    config: WidgetInstanceConfig,
    onConfigChange: (WidgetInstanceConfig) -> Unit
) {
    val isWeather = (config.sideWidgetPage % 2 == 1)
    InspectorHeaderRow(
        title = if (isWeather) "天氣小工具" else "日曆小工具",
        onReset = {
            onConfigChange(
                config.copy(
                    sideTextColorArgb = WIDGET_COLOR_DEFAULT,
                    sideAccentColorArgb = WIDGET_COLOR_DEFAULT,
                    sideScalePercent = 100,
                    weatherMonochromeIcon = false
                )
            )
        }
    )

    ColorSwatchRow(
        label = "主要字體顏色",
        swatches = ForegroundSwatches,
        selectedArgb = config.sideTextColorArgb,
        onSelect = { onConfigChange(config.copy(sideTextColorArgb = it)) }
    )

    if (isWeather) {
        InspectorSwitchRow(
            title = "單色天氣圖示",
            subtitle = "圖示跟隨字體顏色（淺色桌布搭配深色文字推薦）",
            checked = config.weatherMonochromeIcon,
            onCheckedChange = { onConfigChange(config.copy(weatherMonochromeIcon = it)) }
        )
    } else {
        ColorSwatchRow(
            label = "強調色（月份標頭／今日圓圈）",
            swatches = ForegroundSwatches,
            selectedArgb = config.sideAccentColorArgb,
            onSelect = { onConfigChange(config.copy(sideAccentColorArgb = it)) }
        )
    }

    InspectorSliderRow(
        label = "字體大小",
        valueText = "${config.sideScalePercent}%",
        value = config.sideScalePercent.toFloat(),
        valueRange = 80f..120f,
        onValueChange = { onConfigChange(config.copy(sideScalePercent = it.roundToInt().coerceIn(80, 120))) }
    )
}

@Composable
private fun ToolStatusAppearanceSection(
    config: WidgetInstanceConfig,
    onConfigChange: (WidgetInstanceConfig) -> Unit,
    toolBadgePreviewMode: ToolBadgePreviewMode,
    onToolBadgePreviewModeChange: (ToolBadgePreviewMode) -> Unit
) {
    InspectorHeaderRow(
        title = "工具狀態（鬧／計／碼）",
        onReset = {
            onConfigChange(
                config.copy(
                    showToolStatusBadge = true,
                    toolBadgeColorMode = ToolBadgeColorMode.SEMANTIC,
                    toolBadgeCustomColorArgb = WIDGET_COLOR_DEFAULT,
                    alarmBadgeColorArgb = WIDGET_COLOR_DEFAULT,
                    timerBadgeColorArgb = WIDGET_COLOR_DEFAULT,
                    stopwatchBadgeColorArgb = WIDGET_COLOR_DEFAULT,
                    launcherBadgeColorArgb = WIDGET_COLOR_DEFAULT,
                    alarmBadgeBgColorArgb = WIDGET_COLOR_DEFAULT,
                    timerBadgeBgColorArgb = WIDGET_COLOR_DEFAULT,
                    stopwatchBadgeBgColorArgb = WIDGET_COLOR_DEFAULT,
                    launcherBadgeBgColorArgb = WIDGET_COLOR_DEFAULT,
                    alarmBadgeAutoSuggestBg = false,
                    timerBadgeAutoSuggestBg = false,
                    stopwatchBadgeAutoSuggestBg = false,
                    launcherBadgeAutoSuggestBg = false,
                    alarmBadgeBgOpacity = 35,
                    timerBadgeBgOpacity = 35,
                    stopwatchBadgeBgOpacity = 35,
                    launcherBadgeBgOpacity = 35,
                    alarmBadgeAlign = ToolBadgeAlign.END,
                    timerBadgeAlign = ToolBadgeAlign.END,
                    stopwatchBadgeAlign = ToolBadgeAlign.END,
                    launcherBadgeAlign = ToolBadgeAlign.END,
                    timerQuickToggleEnabled = true,
                    stopwatchQuickToggleEnabled = true,
                    toolBadgeAutoSuggestBg = false,
                    toolBadgeBgColorArgb = WIDGET_COLOR_DEFAULT,
                    toolBadgeBgOpacity = 35,
                    toolBadgeAlignEnd = true,
                    toolBadgeScalePercent = 100,
                    alarmBadgeDisplayMode = AlarmBadgeDisplayMode.RING_TIME,
                    timerBadgeDisplayMode = TimerBadgeDisplayMode.REMAINING,
                    alwaysShowToolLauncher = false,
                    enableWidgetQuickToggle = true
                )
            )
        }
    )

    InspectorSwitchRow(
        title = "顯示右下角工具狀態",
        subtitle = "運作單項時展開膠囊，多項自動收合為可點擊 Icon 列",
        checked = config.showToolStatusBadge,
        onCheckedChange = { onConfigChange(config.copy(showToolStatusBadge = it)) }
    )

    if (config.showToolStatusBadge) {
        // 4 分頁完全獨立自訂（按鈕色、底板色、智慧底色配色、底板不透明度、區域內對齊、快捷鈕皆不連動）
        InspectorSegmentedRow(
            label = "選擇工具項目",
            options = ToolBadgePreviewMode.entries.map { it to it.label },
            selected = toolBadgePreviewMode,
            onSelect = onToolBadgePreviewModeChange
        )

        when (toolBadgePreviewMode) {
            ToolBadgePreviewMode.ALARM -> {
                InspectorSegmentedRow(
                    label = "鬧鐘膠囊顯示方式",
                    options = listOf(
                        AlarmBadgeDisplayMode.RING_TIME to "響鈴時間 (07:00)",
                        AlarmBadgeDisplayMode.REMAINING to "剩餘時間 (-1:30)"
                    ),
                    selected = config.alarmBadgeDisplayMode,
                    onSelect = { onConfigChange(config.copy(alarmBadgeDisplayMode = it)) }
                )

                ColorSwatchRow(
                    label = "鬧鐘按鈕顏色",
                    swatches = ForegroundSwatches,
                    selectedArgb = config.alarmBadgeColorArgb,
                    onSelect = { picked ->
                        onConfigChange(config.copy(alarmBadgeColorArgb = picked))
                    }
                )

                ColorSwatchRow(
                    label = "鬧鐘底板顏色",
                    swatches = BackgroundSwatches,
                    selectedArgb = if (config.alarmBadgeAutoSuggestBg) WIDGET_COLOR_DEFAULT else config.alarmBadgeBgColorArgb,
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                alarmBadgeAutoSuggestBg = false,
                                toolBadgeAutoSuggestBg = false,
                                alarmBadgeBgColorArgb = picked
                            )
                        )
                    }
                )

                InspectorSwitchRow(
                    title = "智慧底色配色",
                    subtitle = "自動為鬧鐘搭配高對比柔色底板",
                    checked = config.alarmBadgeAutoSuggestBg,
                    onCheckedChange = {
                        onConfigChange(config.copy(alarmBadgeAutoSuggestBg = it, toolBadgeAutoSuggestBg = false))
                    }
                )

                InspectorSliderRow(
                    label = "鬧鐘底板不透明度",
                    valueText = "${config.alarmBadgeBgOpacity}%",
                    value = config.alarmBadgeBgOpacity.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onConfigChange(config.copy(alarmBadgeBgOpacity = it.roundToInt().coerceIn(0, 100))) }
                )

                InspectorSegmentedRow(
                    label = "鬧鐘區域內對齊",
                    options = listOf(
                        ToolBadgeAlign.START to "置左",
                        ToolBadgeAlign.CENTER to "置中",
                        ToolBadgeAlign.END to "置右"
                    ),
                    selected = config.alarmBadgeAlign,
                    onSelect = { onConfigChange(config.copy(alarmBadgeAlign = it)) }
                )
            }

            ToolBadgePreviewMode.TIMER -> {
                InspectorSegmentedRow(
                    label = "計時器膠囊顯示方式",
                    options = listOf(
                        TimerBadgeDisplayMode.REMAINING to "剩餘倒數 (04:30)",
                        TimerBadgeDisplayMode.END_TIME to "結束時間 (14:35)"
                    ),
                    selected = config.timerBadgeDisplayMode,
                    onSelect = { onConfigChange(config.copy(timerBadgeDisplayMode = it)) }
                )

                InspectorSwitchRow(
                    title = "計時器直接暫停／繼續",
                    subtitle = "於計時器膠囊旁顯示快捷鈕，免開 APP 操作",
                    checked = config.timerQuickToggleEnabled,
                    onCheckedChange = { onConfigChange(config.copy(timerQuickToggleEnabled = it)) }
                )

                ColorSwatchRow(
                    label = "計時按鈕顏色",
                    swatches = ForegroundSwatches,
                    selectedArgb = config.timerBadgeColorArgb,
                    onSelect = { picked ->
                        onConfigChange(config.copy(timerBadgeColorArgb = picked))
                    }
                )

                ColorSwatchRow(
                    label = "計時底板顏色",
                    swatches = BackgroundSwatches,
                    selectedArgb = if (config.timerBadgeAutoSuggestBg) WIDGET_COLOR_DEFAULT else config.timerBadgeBgColorArgb,
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                timerBadgeAutoSuggestBg = false,
                                toolBadgeAutoSuggestBg = false,
                                timerBadgeBgColorArgb = picked
                            )
                        )
                    }
                )

                InspectorSwitchRow(
                    title = "智慧底色配色",
                    subtitle = "自動為計時器搭配高對比柔色底板",
                    checked = config.timerBadgeAutoSuggestBg,
                    onCheckedChange = {
                        onConfigChange(config.copy(timerBadgeAutoSuggestBg = it, toolBadgeAutoSuggestBg = false))
                    }
                )

                InspectorSliderRow(
                    label = "計時底板不透明度",
                    valueText = "${config.timerBadgeBgOpacity}%",
                    value = config.timerBadgeBgOpacity.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onConfigChange(config.copy(timerBadgeBgOpacity = it.roundToInt().coerceIn(0, 100))) }
                )

                InspectorSegmentedRow(
                    label = "計時區域內對齊",
                    options = listOf(
                        ToolBadgeAlign.START to "置左",
                        ToolBadgeAlign.CENTER to "置中",
                        ToolBadgeAlign.END to "置右"
                    ),
                    selected = config.timerBadgeAlign,
                    onSelect = { onConfigChange(config.copy(timerBadgeAlign = it)) }
                )
            }

            ToolBadgePreviewMode.STOPWATCH -> {
                InspectorSwitchRow(
                    title = "碼錶直接暫停／繼續",
                    subtitle = "於碼錶膠囊旁顯示快捷鈕，免開 APP 操作",
                    checked = config.stopwatchQuickToggleEnabled,
                    onCheckedChange = { onConfigChange(config.copy(stopwatchQuickToggleEnabled = it)) }
                )

                ColorSwatchRow(
                    label = "碼錶按鈕顏色",
                    swatches = ForegroundSwatches,
                    selectedArgb = config.stopwatchBadgeColorArgb,
                    onSelect = { picked ->
                        onConfigChange(config.copy(stopwatchBadgeColorArgb = picked))
                    }
                )

                ColorSwatchRow(
                    label = "碼錶底板顏色",
                    swatches = BackgroundSwatches,
                    selectedArgb = if (config.stopwatchBadgeAutoSuggestBg) WIDGET_COLOR_DEFAULT else config.stopwatchBadgeBgColorArgb,
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                stopwatchBadgeAutoSuggestBg = false,
                                toolBadgeAutoSuggestBg = false,
                                stopwatchBadgeBgColorArgb = picked
                            )
                        )
                    }
                )

                InspectorSwitchRow(
                    title = "智慧底色配色",
                    subtitle = "自動為碼錶搭配高對比柔色底板",
                    checked = config.stopwatchBadgeAutoSuggestBg,
                    onCheckedChange = {
                        onConfigChange(config.copy(stopwatchBadgeAutoSuggestBg = it, toolBadgeAutoSuggestBg = false))
                    }
                )

                InspectorSliderRow(
                    label = "碼錶底板不透明度",
                    valueText = "${config.stopwatchBadgeBgOpacity}%",
                    value = config.stopwatchBadgeBgOpacity.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onConfigChange(config.copy(stopwatchBadgeBgOpacity = it.roundToInt().coerceIn(0, 100))) }
                )

                InspectorSegmentedRow(
                    label = "碼錶區域內對齊",
                    options = listOf(
                        ToolBadgeAlign.START to "置左",
                        ToolBadgeAlign.CENTER to "置中",
                        ToolBadgeAlign.END to "置右"
                    ),
                    selected = config.stopwatchBadgeAlign,
                    onSelect = { onConfigChange(config.copy(stopwatchBadgeAlign = it)) }
                )
            }

            ToolBadgePreviewMode.IDLE_LAUNCHER -> {
                InspectorSwitchRow(
                    title = "無運作時常駐微縮入口 (☰)",
                    subtitle = "0 項運作時右下角保留低調快捷鈕直達工具中心（2×1 自動隱藏）",
                    checked = config.alwaysShowToolLauncher,
                    onCheckedChange = { onConfigChange(config.copy(alwaysShowToolLauncher = it)) }
                )

                ColorSwatchRow(
                    label = "空閒按鈕顏色",
                    swatches = ForegroundSwatches,
                    selectedArgb = config.launcherBadgeColorArgb,
                    onSelect = { picked ->
                        onConfigChange(config.copy(launcherBadgeColorArgb = picked))
                    }
                )

                ColorSwatchRow(
                    label = "空閒底板顏色",
                    swatches = BackgroundSwatches,
                    selectedArgb = if (config.launcherBadgeAutoSuggestBg) WIDGET_COLOR_DEFAULT else config.launcherBadgeBgColorArgb,
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                launcherBadgeAutoSuggestBg = false,
                                toolBadgeAutoSuggestBg = false,
                                launcherBadgeBgColorArgb = picked
                            )
                        )
                    }
                )

                InspectorSwitchRow(
                    title = "智慧底色配色",
                    subtitle = "自動為空閒入口搭配高對比柔色底板",
                    checked = config.launcherBadgeAutoSuggestBg,
                    onCheckedChange = {
                        onConfigChange(config.copy(launcherBadgeAutoSuggestBg = it, toolBadgeAutoSuggestBg = false))
                    }
                )

                InspectorSliderRow(
                    label = "空閒底板不透明度",
                    valueText = "${config.launcherBadgeBgOpacity}%",
                    value = config.launcherBadgeBgOpacity.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onConfigChange(config.copy(launcherBadgeBgOpacity = it.roundToInt().coerceIn(0, 100))) }
                )

                InspectorSegmentedRow(
                    label = "空閒區域內對齊",
                    options = listOf(
                        ToolBadgeAlign.START to "置左",
                        ToolBadgeAlign.CENTER to "置中",
                        ToolBadgeAlign.END to "置右"
                    ),
                    selected = config.launcherBadgeAlign,
                    onSelect = { onConfigChange(config.copy(launcherBadgeAlign = it)) }
                )
            }
        }
    }
}

@Composable
private fun <T> InspectorSegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, text) ->
                val isSelected = value == selected
                Surface(
                    onClick = { onSelect(value) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) Color(0xFF273A42) else Color(0xFF23232D),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) Color(0xFF81C7D4) else Color(0xFF343442)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = text,
                            color = if (isSelected) Color(0xFF81C7D4) else Color(0xFFB4B4C2),
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorHeaderRow(
    title: String,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color(0xFF81C7D4),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "重設此項",
            color = Color(0xFF9A9AA6),
            fontSize = 12.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onReset)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun InspectorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = valueText,
                color = Color(0xFF81C7D4),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF81C7D4),
                activeTrackColor = Color(0xFF81C7D4),
                inactiveTrackColor = Color(0xFF3A3A46)
            )
        )
    }
}

@Composable
private fun InspectorSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = Color(0xFF9A9AA6),
                fontSize = 11.sp
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    swatches: List<ColorSwatchOption>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit
) {
    var showColorPicker by remember { mutableStateOf(false) }
    val isCustomPicked = selectedArgb != WIDGET_COLOR_DEFAULT && swatches.none { it.argb == selectedArgb }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 自訂調色盤按鈕（固定放在最左側方便存取）
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCustomPicked) {
                            Brush.linearGradient(listOf(Color(selectedArgb), Color(selectedArgb)))
                        } else {
                            Brush.sweepGradient(
                                listOf(
                                    Color(0xFFFF4B4B),
                                    Color(0xFFFFD166),
                                    Color(0xFF5DAC81),
                                    Color(0xFF42A5F5),
                                    Color(0xFFAB47BC),
                                    Color(0xFFFF4B4B)
                                )
                            )
                        }
                    )
                    .border(
                        width = if (isCustomPicked) 2.5.dp else 1.2.dp,
                        color = if (isCustomPicked) Color(0xFF81C7D4) else Color.White.copy(alpha = 0.55f),
                        shape = CircleShape
                    )
                    .clickable { showColorPicker = true },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            swatches.forEach { option ->
                val isSelected = option.argb == selectedArgb
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (option.argb == WIDGET_COLOR_DEFAULT) Color(0xFF2A2A36) else Color(option.argb)
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFF81C7D4) else Color.White.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(option.argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (option.argb == WIDGET_COLOR_DEFAULT) {
                        Text(
                            text = "預設",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showColorPicker) {
        WidgetColorPickerDialog(
            title = "自訂$label",
            initialArgb = selectedArgb,
            onConfirm = { pickedArgb ->
                onSelect(pickedArgb)
                showColorPicker = false
            },
            onDismiss = { showColorPicker = false }
        )
    }
}

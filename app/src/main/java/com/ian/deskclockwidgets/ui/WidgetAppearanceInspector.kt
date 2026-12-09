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
import com.ian.deskclockwidgets.data.ToolBadgeColorMode
import com.ian.deskclockwidgets.data.UpcomingCalendarEvent
import com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT
import com.ian.deskclockwidgets.data.WeatherInfo
import com.ian.deskclockwidgets.data.WidgetInstanceConfig
import com.ian.deskclockwidgets.ui.theme.WidgetDynamicPalette
import com.ian.deskclockwidgets.widget.ClockFaceBitmapRenderer
import com.ian.deskclockwidgets.widget.SideToolBitmapRenderer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class WidgetEditorMode {
    STYLE_SWITCH,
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
    COMMON("通用"),
    ALARM("鬧鐘"),
    TIMER("計時"),
    STOPWATCH("碼錶"),
    IDLE_LAUNCHER("空閒")
}

private data class ColorSwatchOption(
    val label: String,
    val argb: Int
)

private val BackgroundSwatches = listOf(
    ColorSwatchOption("預設", WIDGET_COLOR_DEFAULT),
    ColorSwatchOption("純黑", AndroidColor.parseColor("#000000")),
    ColorSwatchOption("深灰", AndroidColor.parseColor("#1A1A22")),
    ColorSwatchOption("純白", AndroidColor.parseColor("#FFFFFF")),
    ColorSwatchOption("米白", AndroidColor.parseColor("#F4EFE6")),
    ColorSwatchOption("海軍藍", AndroidColor.parseColor("#16243B")),
    ColorSwatchOption("鼠尾草", AndroidColor.parseColor("#243B35")),
    ColorSwatchOption("暖黃", AndroidColor.parseColor("#EED55E")),
    ColorSwatchOption("暮紫", AndroidColor.parseColor("#32253E")),
    ColorSwatchOption("玫瑰棕", AndroidColor.parseColor("#47292D"))
)

private val ForegroundSwatches = listOf(
    ColorSwatchOption("預設", WIDGET_COLOR_DEFAULT),
    ColorSwatchOption("純白", AndroidColor.parseColor("#FFFFFF")),
    ColorSwatchOption("深黑", AndroidColor.parseColor("#181818")),
    ColorSwatchOption("淺灰", AndroidColor.parseColor("#D4D4DC")),
    ColorSwatchOption("天青", AndroidColor.parseColor("#81C7D4")),
    ColorSwatchOption("暖黃", AndroidColor.parseColor("#FFD166")),
    ColorSwatchOption("薄荷綠", AndroidColor.parseColor("#81C784")),
    ColorSwatchOption("珊瑚粉", AndroidColor.parseColor("#FF708D")),
    ColorSwatchOption("晴空藍", AndroidColor.parseColor("#90CAF9")),
    ColorSwatchOption("復古金", AndroidColor.parseColor("#D4AF37")),
    ColorSwatchOption("暖橘", AndroidColor.parseColor("#E09F67"))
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
    toolBadgePreviewMode: ToolBadgePreviewMode = ToolBadgePreviewMode.COMMON,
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
                        val launcherBmp = remember(
                            launcherAccent,
                            config.toolBadgeBgOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            isLightBg,
                            density
                        ) {
                            ClockFaceBitmapRenderer.renderToolLauncherMiniButtonBitmap(
                                accentColorArgb = launcherAccent,
                                bgOpacityPercent = config.toolBadgeBgOpacity,
                                isLightBg = isLightBg,
                                density = density,
                                scalePercent = config.toolBadgeScalePercent,
                                textShadowEnabled = config.textShadowEnabled
                            )
                        }
                        Image(
                            bitmap = launcherBmp.asImageBitmap(),
                            contentDescription = "Tool Launcher Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size((22f * badgeScale).dp)
                        )
                    }
                    ToolBadgePreviewMode.COMMON -> {
                        val icons = remember(
                            config.toolBadgeColorMode,
                            config.toolBadgeCustomColorArgb,
                            config.alarmBadgeColorArgb,
                            config.timerBadgeColorArgb,
                            config.stopwatchBadgeColorArgb,
                            config.toolBadgeBgOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            dateTextColorArgb,
                            isLightBg,
                            density
                        ) {
                            listOf(ActiveToolKind.ALARM, ActiveToolKind.TIMER, ActiveToolKind.STOPWATCH).map { kind ->
                                val accent = ClockFaceBitmapRenderer.resolveToolAccentColorArgb(kind, config, dateTextColorArgb)
                                ClockFaceBitmapRenderer.renderToolCircleIconBitmap(
                                    context = context,
                                    kind = kind,
                                    accentColorArgb = accent,
                                    bgOpacityPercent = config.toolBadgeBgOpacity,
                                    isLightBg = isLightBg,
                                    density = density,
                                    scalePercent = config.toolBadgeScalePercent,
                                    textShadowEnabled = config.textShadowEnabled
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            icons.forEach { iconBmp ->
                                Image(
                                    bitmap = iconBmp.asImageBitmap(),
                                    contentDescription = "Tool Icon Preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size((24f * badgeScale).dp)
                                )
                            }
                        }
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
                        val pillBmp = remember(
                            sampleKind,
                            sampleLabel,
                            accent,
                            config.toolBadgeBgOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            isLightBg,
                            density
                        ) {
                            ClockFaceBitmapRenderer.renderToolStatusPillBitmap(
                                context = context,
                                kind = sampleKind,
                                labelText = sampleLabel,
                                accentColorArgb = accent,
                                bgOpacityPercent = config.toolBadgeBgOpacity,
                                isLightBg = isLightBg,
                                density = density,
                                scalePercent = config.toolBadgeScalePercent,
                                textShadowEnabled = config.textShadowEnabled
                            )
                        }
                        val showQuickTogglePreview = sampleKind != ActiveToolKind.ALARM && config.enableWidgetQuickToggle
                        val toggleBmp = remember(
                            showQuickTogglePreview,
                            accent,
                            config.toolBadgeBgOpacity,
                            config.toolBadgeScalePercent,
                            config.textShadowEnabled,
                            isLightBg,
                            density
                        ) {
                            if (showQuickTogglePreview) {
                                ClockFaceBitmapRenderer.renderToolQuickToggleBitmap(
                                    isRunning = true,
                                    accentColorArgb = accent,
                                    bgOpacityPercent = config.toolBadgeBgOpacity,
                                    isLightBg = isLightBg,
                                    density = density,
                                    scalePercent = config.toolBadgeScalePercent,
                                    textShadowEnabled = config.textShadowEnabled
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
                                modifier = Modifier.height((22f * badgeScale).dp)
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
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        availableTargets.forEach { target ->
            val selected = target == selectedTarget
            Surface(
                onClick = { onSelectTarget(target) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) Color(0xFF273A42) else Color(0xFF1A1A22),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) Color(0xFF81C7D4) else Color(0xFF2E2E38)
                )
            ) {
                Text(
                    text = target.label,
                    color = if (selected) Color(0xFF81C7D4) else Color(0xFFB0B0BE),
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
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
    toolBadgePreviewMode: ToolBadgePreviewMode = ToolBadgePreviewMode.COMMON,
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
                    toolBadgeBgOpacity = 35,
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
        // 5 分頁情境分組（同時切換上方即時預覽與下方對應設定，避免單一清單過長）
        InspectorSegmentedRow(
            label = "設定分組與預覽",
            options = ToolBadgePreviewMode.entries.map { it to it.label },
            selected = toolBadgePreviewMode,
            onSelect = onToolBadgePreviewModeChange
        )

        when (toolBadgePreviewMode) {
            ToolBadgePreviewMode.COMMON -> {
                InspectorSegmentedRow(
                    label = "配色模式",
                    options = listOf(
                        ToolBadgeColorMode.SEMANTIC to "區分色",
                        ToolBadgeColorMode.FOLLOW_TEXT to "跟隨日期",
                        ToolBadgeColorMode.CUSTOM to "個別自訂"
                    ),
                    selected = config.toolBadgeColorMode,
                    onSelect = { onConfigChange(config.copy(toolBadgeColorMode = it)) }
                )

                InspectorSliderRow(
                    label = "底板不透明度",
                    valueText = "${config.toolBadgeBgOpacity}%",
                    value = config.toolBadgeBgOpacity.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onConfigChange(config.copy(toolBadgeBgOpacity = it.roundToInt().coerceIn(0, 100))) }
                )

                InspectorSliderRow(
                    label = "膠囊與圖示大小",
                    valueText = "${config.toolBadgeScalePercent}%",
                    value = config.toolBadgeScalePercent.toFloat(),
                    valueRange = 80f..130f,
                    onValueChange = { onConfigChange(config.copy(toolBadgeScalePercent = it.roundToInt().coerceIn(80, 130))) }
                )
            }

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
                    selectedArgb = if (config.toolBadgeColorMode == ToolBadgeColorMode.CUSTOM) {
                        config.alarmBadgeColorArgb
                    } else {
                        WIDGET_COLOR_DEFAULT
                    },
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                toolBadgeColorMode = if (picked != WIDGET_COLOR_DEFAULT) ToolBadgeColorMode.CUSTOM else config.toolBadgeColorMode,
                                alarmBadgeColorArgb = picked
                            )
                        )
                    }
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
                    title = "桌面直接暫停／繼續",
                    subtitle = "單一計時器或碼錶運作時，膠囊旁顯示快捷鈕免開 APP 操作",
                    checked = config.enableWidgetQuickToggle,
                    onCheckedChange = { onConfigChange(config.copy(enableWidgetQuickToggle = it)) }
                )

                ColorSwatchRow(
                    label = "計時按鈕顏色",
                    swatches = ForegroundSwatches,
                    selectedArgb = if (config.toolBadgeColorMode == ToolBadgeColorMode.CUSTOM) {
                        config.timerBadgeColorArgb
                    } else {
                        WIDGET_COLOR_DEFAULT
                    },
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                toolBadgeColorMode = if (picked != WIDGET_COLOR_DEFAULT) ToolBadgeColorMode.CUSTOM else config.toolBadgeColorMode,
                                timerBadgeColorArgb = picked
                            )
                        )
                    }
                )
            }

            ToolBadgePreviewMode.STOPWATCH -> {
                InspectorSwitchRow(
                    title = "桌面直接暫停／繼續",
                    subtitle = "單一計時器或碼錶運作時，膠囊旁顯示快捷鈕免開 APP 操作",
                    checked = config.enableWidgetQuickToggle,
                    onCheckedChange = { onConfigChange(config.copy(enableWidgetQuickToggle = it)) }
                )

                ColorSwatchRow(
                    label = "碼錶按鈕顏色",
                    swatches = ForegroundSwatches,
                    selectedArgb = if (config.toolBadgeColorMode == ToolBadgeColorMode.CUSTOM) {
                        config.stopwatchBadgeColorArgb
                    } else {
                        WIDGET_COLOR_DEFAULT
                    },
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                toolBadgeColorMode = if (picked != WIDGET_COLOR_DEFAULT) ToolBadgeColorMode.CUSTOM else config.toolBadgeColorMode,
                                stopwatchBadgeColorArgb = picked
                            )
                        )
                    }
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
                    selectedArgb = if (config.toolBadgeColorMode == ToolBadgeColorMode.CUSTOM) {
                        config.launcherBadgeColorArgb
                    } else {
                        WIDGET_COLOR_DEFAULT
                    },
                    onSelect = { picked ->
                        onConfigChange(
                            config.copy(
                                toolBadgeColorMode = if (picked != WIDGET_COLOR_DEFAULT) ToolBadgeColorMode.CUSTOM else config.toolBadgeColorMode,
                                launcherBadgeColorArgb = picked
                            )
                        )
                    }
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

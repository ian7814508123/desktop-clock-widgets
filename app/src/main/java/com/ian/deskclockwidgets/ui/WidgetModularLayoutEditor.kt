package com.ian.deskclockwidgets.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ian.deskclockwidgets.BatteryState
import com.ian.deskclockwidgets.ClockLayoutMode
import com.ian.deskclockwidgets.clock.ClockCategory
import com.ian.deskclockwidgets.clock.ClockFaceRegistry
import com.ian.deskclockwidgets.data.ActiveToolKind
import com.ian.deskclockwidgets.data.ModuleBounds
import com.ian.deskclockwidgets.data.ToolBadgeAlign
import com.ian.deskclockwidgets.data.UpcomingCalendarEvent
import com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT
import com.ian.deskclockwidgets.data.WeatherInfo
import com.ian.deskclockwidgets.data.WidgetInstanceConfig
import com.ian.deskclockwidgets.data.WidgetModularLayout
import com.ian.deskclockwidgets.data.WidgetModuleType
import com.ian.deskclockwidgets.ui.theme.WidgetDynamicPalette
import com.ian.deskclockwidgets.widget.ClockFaceBitmapRenderer
import com.ian.deskclockwidgets.widget.SideToolBitmapRenderer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 模組化自由拖曳與縮放預覽畫布：
 * - 所有模組（時鐘、日期、電量、工具狀態群組、日曆／天氣）皆可直接拖曳移動與右下圓點縮放。
 * - 鬧鐘／計時／碼錶／空閒共用同一個 TOOL_GROUP 框，確保運作切換時絕不重疊錯位。
 */
@Composable
fun WidgetModularLayoutCanvas(
    config: WidgetInstanceConfig,
    previewTier: String,
    batteryState: BatteryState,
    weatherData: WeatherInfo?,
    calendarEvents: List<UpcomingCalendarEvent>,
    dynamicPalette: WidgetDynamicPalette?,
    selectedModule: WidgetModuleType,
    onSelectModule: (WidgetModuleType) -> Unit,
    onLayoutChange: (WidgetModularLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density.coerceAtLeast(2f)
    val latestLayout by rememberUpdatedState(config.modularLayout)
    val latestOnLayoutChange by rememberUpdatedState(onLayoutChange)

    val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
    val isLightAnalog = !config.useDynamicTheme &&
            config.customBgColorArgb == WIDGET_COLOR_DEFAULT &&
            category == ClockCategory.ANALOG &&
            (config.analogStyleIdx % 3 == 0)
    val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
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
        isLightAnalog && bgAlpha >= 0.45f -> AndroidColor.parseColor("#181818")
        else -> AndroidColor.parseColor("#E0E0EA")
    }
    val dateStr = remember { SimpleDateFormat("EEEE, M月d日", Locale.getDefault()).format(Date()) }
    val showSideWidget = config.hasAnySideWidgetEnabled && previewTier != "2x1"
    val showDate = config.showCornerDate && previewTier != "2x1"
    val showBattery = config.showBattery && previewTier != "2x1"
    val showToolGroup = config.showToolStatusBadge && previewTier != "2x1"

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val canvasWidthPx = with(LocalDensity.current) { maxWidth.toPx().coerceAtLeast(1f) }
        val canvasHeightPx = with(LocalDensity.current) { maxHeight.toPx().coerceAtLeast(1f) }
        val canvasWidthDp = maxWidth.value.coerceAtLeast(1f)
        val canvasHeightDp = maxHeight.value.coerceAtLeast(1f)

        // 1. 時鐘模組（最底層）
        DraggableResizableModuleBox(
            type = WidgetModuleType.CLOCK,
            bounds = config.modularLayout.clock,
            canvasWidthDp = canvasWidthDp,
            canvasHeightDp = canvasHeightDp,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            isSelected = selectedModule == WidgetModuleType.CLOCK,
            onSelect = { onSelectModule(WidgetModuleType.CLOCK) },
            onUpdateBounds = { newBounds ->
                latestOnLayoutChange(latestLayout.withBounds(WidgetModuleType.CLOCK, newBounds))
            }
        ) { boxW, boxH ->
            val bmpW = (boxW * density).roundToInt().coerceIn(180, 1000)
            val bmpH = (boxH * density).roundToInt().coerceIn(80, 600)
            val clockBmp = remember(
                bmpW, bmpH, config.clockCategoryPage, config.digitalStyleIdx,
                config.analogStyleIdx, config.flipStyleIdx, config.is24Hour,
                config.clockPrimaryColorArgb, config.clockSecondaryColorArgb,
                config.clockSlot1ColorArgb, config.clockSlot2ColorArgb,
                config.clockSlot3ColorArgb, config.clockSlot4ColorArgb,
                config.clockScalePercent, config.textShadowEnabled
            ) {
                ClockFaceBitmapRenderer.renderClockBitmap(context, config, bmpW, bmpH)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(clockPaneBg),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = clockBmp.asImageBitmap(),
                    contentDescription = "Clock Module",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // 2. 側邊小工具模組（天氣／日曆）
        if (showSideWidget) {
            DraggableResizableModuleBox(
                type = WidgetModuleType.SIDE_WIDGET,
                bounds = config.modularLayout.sideWidget,
                canvasWidthDp = canvasWidthDp,
                canvasHeightDp = canvasHeightDp,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                isSelected = selectedModule == WidgetModuleType.SIDE_WIDGET,
                onSelect = { onSelectModule(WidgetModuleType.SIDE_WIDGET) },
                onUpdateBounds = { newBounds ->
                    latestOnLayoutChange(latestLayout.withBounds(WidgetModuleType.SIDE_WIDGET, newBounds))
                }
            ) { boxW, boxH ->
                val bmpW = (boxW * density).roundToInt().coerceIn(120, 700)
                val bmpH = (boxH * density).roundToInt().coerceIn(80, 600)
                val showWeather = when {
                    config.showWeather && !config.showCalendar -> true
                    !config.showWeather && config.showCalendar -> false
                    else -> config.sideWidgetPage % 2 == 1
                }
                val compactSide = boxH < 95f
                val sideBmp = remember(
                    bmpW, bmpH, showWeather, compactSide, weatherData, calendarEvents,
                    config.isFahrenheit, config.sideTextColorArgb, config.sideAccentColorArgb,
                    config.sideScalePercent, config.weatherMonochromeIcon, config.textShadowEnabled,
                    dynamicPalette
                ) {
                    if (showWeather) {
                        SideToolBitmapRenderer.renderWeatherBitmap(
                            weather = weatherData,
                            config = config,
                            widthPx = bmpW,
                            heightPx = bmpH,
                            compact = compactSide
                        )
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
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(sidePaneBg),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = sideBmp.asImageBitmap(),
                        contentDescription = "Side Widget Module",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // 3. 電量模組
        if (showBattery) {
            DraggableResizableModuleBox(
                type = WidgetModuleType.BATTERY,
                bounds = config.modularLayout.battery,
                canvasWidthDp = canvasWidthDp,
                canvasHeightDp = canvasHeightDp,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                isSelected = selectedModule == WidgetModuleType.BATTERY,
                onSelect = { onSelectModule(WidgetModuleType.BATTERY) },
                onUpdateBounds = { newBounds ->
                    latestOnLayoutChange(latestLayout.withBounds(WidgetModuleType.BATTERY, newBounds))
                }
            ) { boxW, boxH ->
                val dateUserFactor = config.dateScalePercent.coerceIn(80, 140) / 140f
                val targetBatW = (boxW * dateUserFactor).coerceAtLeast(16f)
                val targetBatH = (boxH * dateUserFactor).coerceAtLeast(10f)
                val batScalePct = ((targetBatH / 16f) * 100f).roundToInt().coerceIn(60, 320)
                val batBmp = remember(
                    batteryState.level, batteryState.isCharging, isLightAnalog, bgAlpha,
                    config.dateTextColorArgb, batScalePct, config.textShadowEnabled
                ) {
                    ClockFaceBitmapRenderer.renderBatteryBadgeBitmap(
                        level = batteryState.level,
                        isCharging = batteryState.isCharging,
                        isLightBg = isLightAnalog && bgAlpha >= 0.45f,
                        density = density,
                        overrideTextColorArgb = config.dateTextColorArgb,
                        scalePercent = batScalePct,
                        textShadowEnabled = config.textShadowEnabled
                    )
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Image(
                        bitmap = batBmp.asImageBitmap(),
                        contentDescription = "Battery Module",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(targetBatW.dp, targetBatH.dp)
                    )
                }
            }
        }

        // 4. 日期模組
        if (showDate) {
            DraggableResizableModuleBox(
                type = WidgetModuleType.DATE,
                bounds = config.modularLayout.date,
                canvasWidthDp = canvasWidthDp,
                canvasHeightDp = canvasHeightDp,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                isSelected = selectedModule == WidgetModuleType.DATE,
                onSelect = { onSelectModule(WidgetModuleType.DATE) },
                onUpdateBounds = { newBounds ->
                    latestOnLayoutChange(latestLayout.withBounds(WidgetModuleType.DATE, newBounds))
                }
            ) { boxW, boxH ->
                val dateUserFactor = config.dateScalePercent.coerceIn(80, 140) / 140f
                val targetDateW = (boxW * dateUserFactor).coerceAtLeast(20f)
                val targetDateH = (boxH * dateUserFactor).coerceAtLeast(12f)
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
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Image(
                        bitmap = dateBmp.asImageBitmap(),
                        contentDescription = "Date Module",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(targetDateW.dp, targetDateH.dp)
                    )
                }
            }
        }

        // 5. 工具狀態統一群組模組（以最寬形態「膠囊＋圓形按鈕」等比預覽，所見即所得杜絕截斷）
        if (showToolGroup) {
            DraggableResizableModuleBox(
                type = WidgetModuleType.TOOL_GROUP,
                bounds = config.modularLayout.toolGroup,
                canvasWidthDp = canvasWidthDp,
                canvasHeightDp = canvasHeightDp,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                isSelected = selectedModule == WidgetModuleType.TOOL_GROUP,
                onSelect = { onSelectModule(WidgetModuleType.TOOL_GROUP) },
                onUpdateBounds = { newBounds ->
                    latestOnLayoutChange(latestLayout.withBounds(WidgetModuleType.TOOL_GROUP, newBounds))
                }
            ) { boxW, boxH ->
                val isLightBg = isLightAnalog && bgAlpha >= 0.45f
                val showQuickToggle = config.timerQuickToggleEnabled || config.stopwatchQuickToggleEnabled
                val requiredBaseW = if (showQuickToggle) {
                    ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP +
                        ClockFaceBitmapRenderer.TOOL_QUICK_TOGGLE_GAP_DP +
                        ClockFaceBitmapRenderer.TOOL_QUICK_TOGGLE_BASE_SIZE_DP
                } else {
                    ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP
                }
                val fitScale = minOf(boxH / 22f, boxW / requiredBaseW).coerceIn(0.60f, 3.20f)
                val renderScalePct = (fitScale * 100f).roundToInt().coerceIn(60, 320)
                val accent = remember(
                    config.toolBadgeColorMode, config.timerBadgeColorArgb, dateTextColorArgb
                ) {
                    ClockFaceBitmapRenderer.resolveToolAccentColorArgb(ActiveToolKind.TIMER, config, dateTextColorArgb)
                }
                val autoSuggest = config.toolAutoSuggestBgFor(ActiveToolKind.TIMER)
                val customBg = config.toolBgColorFor(ActiveToolKind.TIMER)
                val timerBgOpacity = config.timerBadgeBgOpacity
                val pillBmp = remember(
                    accent, timerBgOpacity, renderScalePct,
                    config.textShadowEnabled, autoSuggest, customBg, isLightBg, density
                ) {
                    ClockFaceBitmapRenderer.renderToolStatusPillBitmap(
                        context = context,
                        kind = ActiveToolKind.TIMER,
                        labelText = "28:45",
                        accentColorArgb = accent,
                        bgOpacityPercent = timerBgOpacity,
                        isLightBg = isLightBg,
                        density = density,
                        scalePercent = renderScalePct,
                        textShadowEnabled = config.textShadowEnabled,
                        autoSuggestBg = autoSuggest,
                        customBgColorArgb = customBg
                    )
                }
                val toggleBmp = remember(
                    showQuickToggle, accent, timerBgOpacity, renderScalePct,
                    config.textShadowEnabled, autoSuggest, customBg, isLightBg, density
                ) {
                    if (showQuickToggle) {
                        ClockFaceBitmapRenderer.renderToolQuickToggleBitmap(
                            isRunning = true,
                            accentColorArgb = accent,
                            bgOpacityPercent = timerBgOpacity,
                            isLightBg = isLightBg,
                            density = density,
                            scalePercent = renderScalePct,
                            textShadowEnabled = config.textShadowEnabled,
                            autoSuggestBg = autoSuggest,
                            customBgColorArgb = customBg
                        )
                    } else {
                        null
                    }
                }
                val previewHorizAlign = when (config.timerBadgeAlign) {
                    ToolBadgeAlign.START -> Alignment.Start
                    ToolBadgeAlign.CENTER -> Alignment.CenterHorizontally
                    ToolBadgeAlign.END -> Alignment.End
                }
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(
                        (4f * fitScale).dp,
                        previewHorizAlign
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = pillBmp.asImageBitmap(),
                        contentDescription = "Tool Pill Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height((22f * fitScale).dp)
                    )
                    if (toggleBmp != null) {
                        Image(
                            bitmap = toggleBmp.asImageBitmap(),
                            contentDescription = "Tool Toggle Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size((22f * fitScale).dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableResizableModuleBox(
    type: WidgetModuleType,
    bounds: ModuleBounds,
    canvasWidthDp: Float,
    canvasHeightDp: Float,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onUpdateBounds: (ModuleBounds) -> Unit,
    content: @Composable (boxWidthDp: Float, boxHeightDp: Float) -> Unit
) {
    val latestBounds by rememberUpdatedState(bounds)
    val latestOnUpdate by rememberUpdatedState(onUpdateBounds)
    val latestOnSelect by rememberUpdatedState(onSelect)

    val boxW = (bounds.w * canvasWidthDp).coerceAtLeast(24f)
    val boxH = (bounds.h * canvasHeightDp).coerceAtLeast(18f)
    val offsetX = (bounds.x * canvasWidthPx).roundToInt()
    val offsetY = (bounds.y * canvasHeightPx).roundToInt()
    val baseZ = when (type) {
        WidgetModuleType.CLOCK -> 0f
        WidgetModuleType.SIDE_WIDGET -> 1f
        WidgetModuleType.BATTERY -> 2f
        WidgetModuleType.DATE -> 3f
        WidgetModuleType.TOOL_GROUP -> 4f
    }

    Box(
        modifier = Modifier
            .zIndex(if (isSelected) 10f else baseZ)
            .offset { IntOffset(offsetX, offsetY) }
            .width(boxW.dp)
            .height(boxH.dp)
            .border(
                width = if (isSelected) 1.8.dp else 1.dp,
                color = if (isSelected) Color(0xFF81C7D4) else Color.White.copy(alpha = 0.32f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { latestOnSelect() }
            .pointerInput(type, canvasWidthPx, canvasHeightPx) {
                var rawX = 0f
                var rawY = 0f
                detectDragGestures(
                    onDragStart = {
                        latestOnSelect()
                        rawX = latestBounds.x
                        rawY = latestBounds.y
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val cur = latestBounds
                        rawX = (rawX + dragAmount.x / canvasWidthPx).coerceIn(0f, (1f - cur.w).coerceAtLeast(0f))
                        rawY = (rawY + dragAmount.y / canvasHeightPx).coerceIn(0f, (1f - cur.h).coerceAtLeast(0f))
                        val snappedX = snapCoord(rawX, cur.w)
                        val snappedY = snapCoord(rawY, cur.h)
                        latestOnUpdate(
                            cur.copy(x = snappedX, y = snappedY)
                                .clamped(type.minWidthFraction, type.minHeightFraction)
                        )
                    }
                )
            }
    ) {
        content(boxW, boxH)

        // 選中模組時於左上顯示標籤、右下顯示縮放手把
        if (isSelected) {
            Surface(
                color = Color(0xDD111820),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp)
            ) {
                Text(
                    text = type.label,
                    color = Color(0xFF81C7D4),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF81C7D4))
                    .border(1.5.dp, Color(0xFF041E49), CircleShape)
                    .pointerInput(type, canvasWidthPx, canvasHeightPx) {
                        var rawW = 0f
                        var rawH = 0f
                        detectDragGestures(
                            onDragStart = {
                                rawW = latestBounds.w
                                rawH = latestBounds.h
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val cur = latestBounds
                                val maxW = (1f - cur.x).coerceAtLeast(type.minWidthFraction)
                                val maxH = (1f - cur.y).coerceAtLeast(type.minHeightFraction)
                                rawW = (rawW + dragAmount.x / canvasWidthPx).coerceIn(type.minWidthFraction, maxW)
                                rawH = (rawH + dragAmount.y / canvasHeightPx).coerceIn(type.minHeightFraction, maxH)
                                latestOnUpdate(cur.copy(w = rawW, h = rawH).clamped(type.minWidthFraction, type.minHeightFraction))
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "↘",
                    color = Color(0xFF041E49),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun snapCoord(value: Float, size: Float): Float {
    val threshold = 0.014f
    val candidates = floatArrayOf(0f, (1f - size) / 2f, (1f - size).coerceAtLeast(0f))
    for (c in candidates) {
        if (abs(value - c) <= threshold) return c
    }
    return value
}

/**
 * 佈局調整模式下方控制面板：
 * - 以天氣／日曆／日期／電量／工具狀態開關取代固定 70/30 切換。
 * - 提供快速佈局範本與自由拖曳操作提示。
 */
@Composable
fun WidgetModularLayoutPanel(
    config: WidgetInstanceConfig,
    isSmallPreview: Boolean,
    selectedModule: WidgetModuleType,
    onToggleDate: (Boolean) -> Unit,
    onToggleBattery: (Boolean) -> Unit,
    onToggleToolStatus: (Boolean) -> Unit,
    onToggleCalendar: (Boolean) -> Unit,
    onToggleWeather: (Boolean) -> Unit,
    onApplyPreset: (WidgetModularLayout, Boolean, ClockLayoutMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xEE1A1A22),
        border = BorderStroke(1.dp, Color(0xFF2E2E38)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "已選取：${selectedModule.label}（拖曳框體移動・拖曳右下圓點縮放）",
                color = Color(0xFF81C7D4),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            // 模組開關（直接取代舊版固定 70/30 選擇）
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "加入／顯示小工具模組",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LayoutModuleToggleChip("日期", config.showCornerDate, onToggleDate, Modifier.weight(1f))
                    LayoutModuleToggleChip("電量", config.showBattery, onToggleBattery, Modifier.weight(1f))
                    LayoutModuleToggleChip("工具", config.showToolStatusBadge, onToggleToolStatus, Modifier.weight(1f))
                    if (!isSmallPreview) {
                        LayoutModuleToggleChip("日曆", config.showCalendar, onToggleCalendar, Modifier.weight(1f))
                        LayoutModuleToggleChip("天氣", config.showWeather, onToggleWeather, Modifier.weight(1f))
                    }
                }
            }

            // 快速排列預設
            if (!isSmallPreview) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "快速對齊範本",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LayoutPresetButton(
                            label = "純時鐘",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onApplyPreset(WidgetModularLayout.pureClockPreset(), true, ClockLayoutMode.SINGLE)
                            }
                        )
                        LayoutPresetButton(
                            label = "時鐘左·工具右",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onApplyPreset(WidgetModularLayout.clockLeftSideRightPreset(), true, ClockLayoutMode.DUAL_LEFT_LARGE)
                            }
                        )
                        LayoutPresetButton(
                            label = "工具左·時鐘右",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onApplyPreset(WidgetModularLayout.sideLeftClockRightPreset(), true, ClockLayoutMode.DUAL_RIGHT_LARGE)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoutModuleToggleChip(
    label: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onToggle(!enabled) },
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) Color(0xFF273A42) else Color(0xFF23232D),
        border = BorderStroke(1.dp, if (enabled) Color(0xFF81C7D4) else Color(0xFF343442)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (enabled) "✓ $label" else "+ $label",
                color = if (enabled) Color(0xFF81C7D4) else Color(0xFFB0B0BE),
                fontSize = 11.5.sp,
                fontWeight = if (enabled) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LayoutPresetButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = Color(0xFF23232D),
        border = BorderStroke(1.dp, Color(0xFF343442)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = Color(0xFFD4D4E0),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

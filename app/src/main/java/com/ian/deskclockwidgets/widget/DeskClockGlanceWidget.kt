package com.ian.deskclockwidgets.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ian.deskclockwidgets.ClockLayoutMode
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.clock.ClockCategory
import com.ian.deskclockwidgets.clock.ClockFaceRegistry
import com.ian.deskclockwidgets.data.ActiveToolEntry
import com.ian.deskclockwidgets.data.ActiveToolKind
import com.ian.deskclockwidgets.data.ActiveToolsSummary
import com.ian.deskclockwidgets.data.AlarmBadgeDisplayMode
import com.ian.deskclockwidgets.data.CalendarRepository
import com.ian.deskclockwidgets.data.ClockToolTab
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.SmallWidgetContent
import com.ian.deskclockwidgets.data.TimerBadgeDisplayMode
import com.ian.deskclockwidgets.data.ToolBadgeAlign
import com.ian.deskclockwidgets.data.UpcomingCalendarEvent
import com.ian.deskclockwidgets.data.WeatherInfo
import com.ian.deskclockwidgets.data.WeatherRepository
import com.ian.deskclockwidgets.data.WidgetInstanceConfig
import com.ian.deskclockwidgets.data.WidgetPreferencesRepository
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import com.ian.deskclockwidgets.ui.WidgetConfigActivity
import com.ian.deskclockwidgets.ui.theme.resolveWidgetDynamicPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class DeskClockGlanceWidget : GlanceAppWidget() {

    companion object {
        // 對應 WIDGET_STYLE_GUIDE.md 之響應式斷點（含摺疊機展開大螢幕）
        private val SMALL_BAR_2X1 = DpSize(110.dp, 56.dp)
        private val SMALL_SQUARE_2X2 = DpSize(130.dp, 130.dp)
        private val MEDIUM_BAR_4X1 = DpSize(240.dp, 68.dp)
        private val LARGE_DESK_4X2 = DpSize(240.dp, 148.dp)
        private val XLARGE_FOLD_4X3 = DpSize(340.dp, 200.dp)
    }

    // 使用 SizeMode.Exact 讓 LocalSize.current 取得桌面 Launcher 實際分配的精準 dp 寬高（如 389×281 dp），
    // 徹底解決 Responsive 固定桶上限（340×200 dp）造成桌面底部留白與縮小落差的問題。
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val prefsRepo = WidgetPreferencesRepository(context)
        val toolsRepo = ClockToolsRepository(context)
        val initialConfig = prefsRepo.getConfig(appWidgetId)
        val initialToolsSummary = toolsRepo.getActiveToolsSummary()

        provideContent {
            val config by prefsRepo.configFlow(appWidgetId).collectAsState(initial = initialConfig)
            val toolsSummary by toolsRepo.activeToolsSummaryFlow.collectAsState(initial = initialToolsSummary)
            val size = LocalSize.current
            val ctx = LocalContext.current

            val weatherInfo = if (config.showWeather) WeatherRepository(ctx).getCachedWeather() else null
            val calendarEvents = if (config.showCalendar) CalendarRepository(ctx).fetchUpcomingEvents(3) else emptyList()
            val batteryInfo = if (config.showBattery) readBatteryState(ctx) else null

            val editIntent = Intent(ctx, WidgetConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }

            val rootModifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color.Transparent))
                .cornerRadius(20.dp)
                .padding(4.dp)
                .let { mod ->
                    if (!config.isLocked) {
                        mod.clickable(actionStartActivity(editIntent))
                    } else {
                        mod
                    }
                }

            Box(
                modifier = rootModifier,
                contentAlignment = Alignment.Center
            ) {
                val isTiny2x1 = size.width < MEDIUM_BAR_4X1.width && size.height < 100.dp
                when {
                    // Stage 2：使用者於「佈局調整」自訂拖曳縮放後的模組化自由佈局
                    config.useCustomLayout && !isTiny2x1 -> {
                        ModularCustomWidgetLayout(
                            ctx = ctx,
                            size = size,
                            config = config,
                            weather = weatherInfo,
                            events = calendarEvents,
                            batteryInfo = batteryInfo,
                            toolsSummary = toolsSummary
                        )
                    }
                    // 2x1 / 2x2 小尺寸：二選一（純時鐘 或 純小工具），避免硬塞跑版
                    size.width < MEDIUM_BAR_4X1.width -> {
                        SmallWidgetLayout(
                            ctx = ctx,
                            size = size,
                            config = config,
                            weather = weatherInfo,
                            events = calendarEvents,
                            batteryInfo = batteryInfo,
                            toolsSummary = toolsSummary
                        )
                    }
                    // 4x1 條狀尺寸：單區塊純時鐘 或 精簡雙區塊（70/30）
                    size.height < LARGE_DESK_4X2.height -> {
                        MediumBarWidgetLayout(
                            ctx = ctx,
                            size = size,
                            config = config,
                            weather = weatherInfo,
                            events = calendarEvents,
                            batteryInfo = batteryInfo,
                            toolsSummary = toolsSummary
                        )
                    }
                    // 4x2 及摺疊機展開大尺寸：完整單區塊 或 完整雙區塊（左7右3 / 右7左3）
                    else -> {
                        LargeDeskWidgetLayout(
                            ctx = ctx,
                            size = size,
                            config = config,
                            weather = weatherInfo,
                            events = calendarEvents,
                            batteryInfo = batteryInfo,
                            toolsSummary = toolsSummary
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ModularCustomWidgetLayout(
        ctx: Context,
        size: DpSize,
        config: WidgetInstanceConfig,
        weather: WeatherInfo?,
        events: List<UpcomingCalendarEvent>,
        batteryInfo: Pair<Int, Boolean>?,
        toolsSummary: ActiveToolsSummary
    ) {
        val availW = (size.width.value - 8f).coerceAtLeast(80f)
        val availH = (size.height.value - 8f).coerceAtLeast(48f)
        val density = ctx.resources.displayMetrics.density.coerceAtLeast(2f)
        val layout = config.modularLayout

        val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
        val isLightAnalog = !config.useDynamicTheme &&
                config.customBgColorArgb == com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT &&
                category == ClockCategory.ANALOG &&
                (config.analogStyleIdx % 3 == 0)
        val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
        val dynamicPalette = if (config.useDynamicTheme) resolveWidgetDynamicPalette(ctx) else null
        val isLightBg = isLightAnalog && bgAlpha >= 0.45f
        val dateTextColorArgb = when {
            config.dateTextColorArgb != com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT -> config.dateTextColorArgb
            dynamicPalette != null -> dynamicPalette.accentArgb
            isLightBg -> android.graphics.Color.parseColor("#181818")
            else -> android.graphics.Color.parseColor("#E0E0EA")
        }

        Box(
            modifier = GlanceModifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart
        ) {
            // 1. 時鐘模組
            val clockB = layout.clock
            val clockW = (clockB.w * availW).coerceAtLeast(40f)
            val clockH = (clockB.h * availH).coerceAtLeast(32f)
            Box(
                modifier = GlanceModifier.padding(
                    start = (clockB.x * availW).dp,
                    top = (clockB.y * availH).dp
                )
            ) {
                ClockPane(
                    ctx = ctx,
                    config = config,
                    targetWidthDp = clockW,
                    targetHeightDp = clockH,
                    batteryInfo = null,
                    showDate = false,
                    toolsSummary = ActiveToolsSummary(),
                    allowToolStatus = false,
                    modifier = GlanceModifier.size(clockW.dp, clockH.dp)
                )
            }

            // 2. 側邊小工具模組（開啟天氣或日曆時顯示）
            if (config.hasAnySideWidgetEnabled) {
                val sideB = layout.sideWidget
                val sideW = (sideB.w * availW).coerceAtLeast(40f)
                val sideH = (sideB.h * availH).coerceAtLeast(32f)
                Box(
                    modifier = GlanceModifier.padding(
                        start = (sideB.x * availW).dp,
                        top = (sideB.y * availH).dp
                    )
                ) {
                    SideToolPane(
                        ctx = ctx,
                        config = config,
                        weather = weather,
                        events = events,
                        targetWidthDp = sideW,
                        targetHeightDp = sideH,
                        compact = sideH < 95f,
                        modifier = GlanceModifier.size(sideW.dp, sideH.dp)
                    )
                }
            }

            // 3. 電量模組（結合模組框大小與外觀「字體大小」80%~140% 滑桿等比縮放）
            if (batteryInfo != null) {
                val batB = layout.battery
                val batW = (batB.w * availW).coerceAtLeast(24f)
                val batH = (batB.h * availH).coerceAtLeast(14f)
                val dateUserFactor = config.dateScalePercent.coerceIn(80, 140) / 140f
                val targetBatW = (batW * dateUserFactor).coerceAtLeast(18f)
                val targetBatH = (batH * dateUserFactor).coerceAtLeast(10f)
                val batScalePct = ((targetBatH / 16f) * 100f).roundToInt().coerceIn(60, 320)
                val batBmp = ClockFaceBitmapRenderer.renderBatteryBadgeBitmap(
                    level = batteryInfo.first,
                    isCharging = batteryInfo.second,
                    isLightBg = isLightBg,
                    density = density,
                    overrideTextColorArgb = config.dateTextColorArgb,
                    scalePercent = batScalePct,
                    textShadowEnabled = config.textShadowEnabled
                )
                Box(
                    modifier = GlanceModifier.padding(
                        start = (batB.x * availW).dp,
                        top = (batB.y * availH).dp
                    )
                ) {
                    Box(
                        modifier = GlanceModifier.size(batW.dp, batH.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Image(
                            provider = ImageProvider(batBmp),
                            contentDescription = "Battery",
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier.size(targetBatW.dp, targetBatH.dp)
                        )
                    }
                }
            }

            // 4. 日期模組（結合模組框大小與外觀「字體大小」80%~140% 滑桿等比縮放）
            if (config.showCornerDate) {
                val dateB = layout.date
                val dateW = (dateB.w * availW).coerceAtLeast(36f)
                val dateH = (dateB.h * availH).coerceAtLeast(16f)
                val dateStr = SimpleDateFormat("EEEE, M月d日", Locale.getDefault()).format(Date())
                val dateUserFactor = config.dateScalePercent.coerceIn(80, 140) / 140f
                val targetDateW = (dateW * dateUserFactor).coerceAtLeast(20f)
                val targetDateH = (dateH * dateUserFactor).coerceAtLeast(12f)
                val dateScalePct = ((targetDateH / 18f) * 100f).roundToInt().coerceIn(60, 320)
                val dateBmp = ClockFaceBitmapRenderer.renderDateBadgeBitmap(
                    dateText = dateStr,
                    textColorArgb = dateTextColorArgb,
                    scalePercent = dateScalePct,
                    textShadowEnabled = config.textShadowEnabled,
                    density = density
                )
                Box(
                    modifier = GlanceModifier.padding(
                        start = (dateB.x * availW).dp,
                        top = (dateB.y * availH).dp
                    )
                ) {
                    Box(
                        modifier = GlanceModifier.size(dateW.dp, dateH.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Image(
                            provider = ImageProvider(dateBmp),
                            contentDescription = dateStr,
                            contentScale = ContentScale.Fit,
                            modifier = GlanceModifier.size(targetDateW.dp, targetDateH.dp)
                        )
                    }
                }
            }

            // 5. 工具狀態群組（鬧鐘／計時／碼錶／空閒共用同一槽位，依實際內容寬高雙向等比約束，確保絕不截斷）
            if (config.showToolStatusBadge && (!toolsSummary.isEmpty || config.alwaysShowToolLauncher)) {
                val toolB = layout.toolGroup
                val toolW = (toolB.w * availW).coerceAtLeast(36f)
                val toolH = (toolB.h * availH).coerceAtLeast(20f)
                val single = toolsSummary.singleEntry
                val anyQuickToggleEnabled = config.timerQuickToggleEnabled || config.stopwatchQuickToggleEnabled
                val singlePillBaseW = if (anyQuickToggleEnabled) {
                    ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP +
                        ClockFaceBitmapRenderer.TOOL_QUICK_TOGGLE_GAP_DP +
                        ClockFaceBitmapRenderer.TOOL_QUICK_TOGGLE_BASE_SIZE_DP
                } else {
                    ClockFaceBitmapRenderer.TOOL_PILL_BASE_WIDTH_DP
                }
                val isMultiTools = toolsSummary.entries.size >= 2
                // 統一規則：
                // 1) 單項工具（鬧鐘／計時／碼錶，不論 active/pause）使用相同基準寬高，確保膠囊大小完全一致
                // 2) 多項工具（2 項或 3 項）一律依 3 項基準寬度與 24dp 圓形直徑計算縮放，確保 2 項與 3 項圓形大小完全一致
                val requiredBaseWidthDp = when {
                    toolsSummary.isEmpty -> ClockFaceBitmapRenderer.TOOL_PILL_BASE_HEIGHT_DP
                    isMultiTools -> ClockFaceBitmapRenderer.TOOL_MULTI_BASE_WIDTH_DP
                    else -> singlePillBaseW
                }
                val requiredBaseHeightDp = if (isMultiTools) {
                    ClockFaceBitmapRenderer.TOOL_CIRCLE_BASE_SIZE_DP
                } else {
                    ClockFaceBitmapRenderer.TOOL_PILL_BASE_HEIGHT_DP
                }
                val alignMode = when {
                    toolsSummary.isEmpty -> config.launcherBadgeAlign
                    single != null -> config.toolAlignFor(single.kind)
                    else -> if (config.toolBadgeAlignEnd) ToolBadgeAlign.END else ToolBadgeAlign.START
                }
                val boxAlignment = when (alignMode) {
                    ToolBadgeAlign.START -> Alignment.CenterStart
                    ToolBadgeAlign.CENTER -> Alignment.Center
                    ToolBadgeAlign.END -> Alignment.CenterEnd
                }
                val maxByHeight = (toolH / requiredBaseHeightDp) * 100f
                val maxByWidth = (toolW / requiredBaseWidthDp) * 100f
                val effectiveToolScale = minOf(maxByHeight, maxByWidth).roundToInt().coerceIn(60, 320)
                Box(
                    modifier = GlanceModifier.padding(
                        start = (toolB.x * availW).dp,
                        top = (toolB.y * availH).dp
                    )
                ) {
                    Box(
                        modifier = GlanceModifier.size(toolW.dp, toolH.dp),
                        contentAlignment = boxAlignment
                    ) {
                        ToolStatusCornerContent(
                            ctx = ctx,
                            config = config.copy(toolBadgeScalePercent = effectiveToolScale),
                            toolsSummary = toolsSummary,
                            dateTextColorArgb = dateTextColorArgb,
                            isLightBg = isLightBg,
                            density = density
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun SmallWidgetLayout(
        ctx: Context,
        size: DpSize,
        config: WidgetInstanceConfig,
        weather: WeatherInfo?,
        events: List<UpcomingCalendarEvent>,
        batteryInfo: Pair<Int, Boolean>?,
        toolsSummary: ActiveToolsSummary
    ) {
        val isCompactBar = size.height < 100.dp
        if (config.smallWidgetContent == SmallWidgetContent.CLOCK) {
            ClockPane(
                ctx = ctx,
                config = config,
                targetWidthDp = size.width.value,
                targetHeightDp = size.height.value,
                batteryInfo = if (!isCompactBar) batteryInfo else null,
                showDate = config.showCornerDate && !isCompactBar,
                toolsSummary = if (!isCompactBar) toolsSummary else ActiveToolsSummary(),
                allowToolStatus = !isCompactBar,
                modifier = GlanceModifier.fillMaxSize()
            )
        } else {
            SideToolPane(
                ctx = ctx,
                config = config,
                weather = weather,
                events = events,
                targetWidthDp = size.width.value,
                targetHeightDp = size.height.value,
                compact = isCompactBar,
                modifier = GlanceModifier.fillMaxSize()
            )
        }
    }

    @Composable
    private fun MediumBarWidgetLayout(
        ctx: Context,
        size: DpSize,
        config: WidgetInstanceConfig,
        weather: WeatherInfo?,
        events: List<UpcomingCalendarEvent>,
        batteryInfo: Pair<Int, Boolean>?,
        toolsSummary: ActiveToolsSummary
    ) {
        when (config.layoutMode) {
            ClockLayoutMode.SINGLE -> {
                ClockPane(
                    ctx = ctx,
                    config = config,
                    targetWidthDp = size.width.value,
                    targetHeightDp = size.height.value,
                    batteryInfo = batteryInfo,
                    showDate = false,
                    toolsSummary = toolsSummary,
                    modifier = GlanceModifier.fillMaxSize()
                )
            }
            ClockLayoutMode.DUAL_LEFT_LARGE -> {
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClockPane(
                        ctx = ctx,
                        config = config,
                        targetWidthDp = size.width.value * 0.68f,
                        targetHeightDp = size.height.value,
                        batteryInfo = batteryInfo,
                        showDate = false,
                        toolsSummary = toolsSummary,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    SideToolPane(
                        ctx = ctx,
                        config = config,
                        weather = weather,
                        events = events,
                        targetWidthDp = (size.width.value * 0.30f).coerceAtLeast(72f),
                        targetHeightDp = size.height.value,
                        compact = true,
                        modifier = GlanceModifier.width((size.width.value * 0.30f).coerceAtLeast(72f).dp).fillMaxHeight()
                    )
                }
            }
            ClockLayoutMode.DUAL_RIGHT_LARGE -> {
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SideToolPane(
                        ctx = ctx,
                        config = config,
                        weather = weather,
                        events = events,
                        targetWidthDp = (size.width.value * 0.30f).coerceAtLeast(72f),
                        targetHeightDp = size.height.value,
                        compact = true,
                        modifier = GlanceModifier.width((size.width.value * 0.30f).coerceAtLeast(72f).dp).fillMaxHeight()
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    ClockPane(
                        ctx = ctx,
                        config = config,
                        targetWidthDp = size.width.value * 0.68f,
                        targetHeightDp = size.height.value,
                        batteryInfo = batteryInfo,
                        showDate = false,
                        toolsSummary = toolsSummary,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                }
            }
        }
    }

    @Composable
    private fun LargeDeskWidgetLayout(
        ctx: Context,
        size: DpSize,
        config: WidgetInstanceConfig,
        weather: WeatherInfo?,
        events: List<UpcomingCalendarEvent>,
        batteryInfo: Pair<Int, Boolean>?,
        toolsSummary: ActiveToolsSummary
    ) {
        when (config.layoutMode) {
            ClockLayoutMode.SINGLE -> {
                ClockPane(
                    ctx = ctx,
                    config = config,
                    targetWidthDp = size.width.value,
                    targetHeightDp = size.height.value,
                    batteryInfo = batteryInfo,
                    showDate = config.showCornerDate,
                    toolsSummary = toolsSummary,
                    modifier = GlanceModifier.fillMaxSize()
                )
            }
            ClockLayoutMode.DUAL_LEFT_LARGE -> {
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClockPane(
                        ctx = ctx,
                        config = config,
                        targetWidthDp = size.width.value * 0.68f,
                        targetHeightDp = size.height.value,
                        batteryInfo = batteryInfo,
                        showDate = config.showCornerDate,
                        toolsSummary = toolsSummary,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    SideToolPane(
                        ctx = ctx,
                        config = config,
                        weather = weather,
                        events = events,
                        targetWidthDp = (size.width.value * 0.32f).coerceAtLeast(88f),
                        targetHeightDp = size.height.value,
                        compact = false,
                        modifier = GlanceModifier.width((size.width.value * 0.32f).coerceAtLeast(88f).dp).fillMaxHeight()
                    )
                }
            }
            ClockLayoutMode.DUAL_RIGHT_LARGE -> {
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SideToolPane(
                        ctx = ctx,
                        config = config,
                        weather = weather,
                        events = events,
                        targetWidthDp = (size.width.value * 0.32f).coerceAtLeast(88f),
                        targetHeightDp = size.height.value,
                        compact = false,
                        modifier = GlanceModifier.width((size.width.value * 0.32f).coerceAtLeast(88f).dp).fillMaxHeight()
                    )
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    ClockPane(
                        ctx = ctx,
                        config = config,
                        targetWidthDp = size.width.value * 0.68f,
                        targetHeightDp = size.height.value,
                        batteryInfo = batteryInfo,
                        showDate = config.showCornerDate,
                        toolsSummary = toolsSummary,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                }
            }
        }
    }

    @Composable
    private fun ClockPane(
        ctx: Context,
        config: WidgetInstanceConfig,
        targetWidthDp: Float,
        targetHeightDp: Float,
        batteryInfo: Pair<Int, Boolean>?,
        showDate: Boolean,
        toolsSummary: ActiveToolsSummary = ActiveToolsSummary(),
        allowToolStatus: Boolean = true,
        modifier: ModifierAlias = GlanceModifier
    ) {
        val density = ctx.resources.displayMetrics.density.coerceAtLeast(2f)
        val bmpW = (targetWidthDp * density).roundToInt().coerceIn(220, 1000)
        val bmpH = (targetHeightDp * density).roundToInt().coerceIn(100, 600)
        val bitmap = ClockFaceBitmapRenderer.renderClockBitmap(
            context = ctx,
            config = config,
            widthPx = bmpW,
            heightPx = bmpH
        )

        val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
        val isLightAnalog = !config.useDynamicTheme &&
                config.customBgColorArgb == com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT &&
                category == ClockCategory.ANALOG &&
                (config.analogStyleIdx % 3 == 0)
        val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
        val dynamicPalette = if (config.useDynamicTheme) resolveWidgetDynamicPalette(ctx) else null
        val basePaneBg = when {
            dynamicPalette != null -> dynamicPalette.clockSurface
            config.customBgColorArgb != com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT -> Color(config.customBgColorArgb)
            category == ClockCategory.ANALOG -> ClockFaceRegistry.getFace(ClockCategory.ANALOG, config.analogStyleIdx).backgroundColor
            else -> Color.Black
        }
        val paneBg = basePaneBg.copy(alpha = bgAlpha)
        val dateTextColorArgb = when {
            config.dateTextColorArgb != com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT -> config.dateTextColorArgb
            dynamicPalette != null -> dynamicPalette.accentArgb
            isLightAnalog && bgAlpha >= 0.45f -> android.graphics.Color.parseColor("#181818")
            else -> android.graphics.Color.parseColor("#E0E0EA")
        }

        val dateStr = SimpleDateFormat("EEEE, M月d日", Locale.getDefault()).format(Date())
        val dateScale = config.dateScalePercent.coerceIn(80, 140) / 100f

        Box(
            modifier = modifier
                .background(ColorProvider(paneBg))
                .cornerRadius(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = "Clock",
                contentScale = if (isLightAnalog && config.clockScalePercent == 100) ContentScale.FillBounds else ContentScale.Fit,
                modifier = GlanceModifier.fillMaxSize()
            )

            if (batteryInfo != null) {
                val batBmp = ClockFaceBitmapRenderer.renderBatteryBadgeBitmap(
                    level = batteryInfo.first,
                    isCharging = batteryInfo.second,
                    isLightBg = isLightAnalog && bgAlpha >= 0.45f,
                    density = density,
                    overrideTextColorArgb = config.dateTextColorArgb,
                    scalePercent = config.dateScalePercent,
                    textShadowEnabled = config.textShadowEnabled
                )
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(start = 10.dp, top = 7.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    Image(
                        provider = ImageProvider(batBmp),
                        contentDescription = "Battery",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.height((16f * dateScale).dp)
                    )
                }
            }

            if (showDate) {
                val dateBmp = ClockFaceBitmapRenderer.renderDateBadgeBitmap(
                    dateText = dateStr,
                    textColorArgb = dateTextColorArgb,
                    scalePercent = config.dateScalePercent,
                    textShadowEnabled = config.textShadowEnabled,
                    density = density
                )
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .padding(start = 8.dp, bottom = 5.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Image(
                        provider = ImageProvider(dateBmp),
                        contentDescription = dateStr,
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.height((18f * dateScale).dp)
                    )
                }
            }

            // 右下角自適應工具狀態區（單項展開膠囊含原生 Chronometer ＋可選暫停/繼續鈕 / 多項收合獨立點擊 Icon / 0項可選微縮入口）
            if (allowToolStatus && config.showToolStatusBadge && (!toolsSummary.isEmpty || config.alwaysShowToolLauncher)) {
                ToolStatusCornerOverlay(
                    ctx = ctx,
                    config = config,
                    toolsSummary = toolsSummary,
                    dateTextColorArgb = dateTextColorArgb,
                    isLightBg = isLightAnalog && bgAlpha >= 0.45f,
                    density = density
                )
            }
        }
    }

    @Composable
    private fun ToolStatusCornerOverlay(
        ctx: Context,
        config: WidgetInstanceConfig,
        toolsSummary: ActiveToolsSummary,
        dateTextColorArgb: Int,
        isLightBg: Boolean,
        density: Float
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(end = 8.dp, bottom = 5.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            ToolStatusCornerContent(
                ctx = ctx,
                config = config,
                toolsSummary = toolsSummary,
                dateTextColorArgb = dateTextColorArgb,
                isLightBg = isLightBg,
                density = density
            )
        }
    }

    @Composable
    private fun ToolStatusCornerContent(
        ctx: Context,
        config: WidgetInstanceConfig,
        toolsSummary: ActiveToolsSummary,
        dateTextColorArgb: Int,
        isLightBg: Boolean,
        density: Float
    ) {
        val scale = config.toolBadgeScalePercent.coerceIn(60, 320) / 100f
        val singleEntry = toolsSummary.singleEntry

        run {
            if (toolsSummary.isEmpty) {
                val launcherAccent = ClockFaceBitmapRenderer.resolveLauncherAccentColorArgb(
                    config = config,
                    dateTextColorArgb = dateTextColorArgb
                )
                val launcherBmp = ClockFaceBitmapRenderer.renderToolLauncherMiniButtonBitmap(
                    accentColorArgb = launcherAccent,
                    bgOpacityPercent = config.launcherBadgeBgOpacity,
                    isLightBg = isLightBg,
                    density = density,
                    scalePercent = config.toolBadgeScalePercent,
                    textShadowEnabled = config.textShadowEnabled,
                    autoSuggestBg = config.resolvedLauncherAutoSuggestBg(),
                    customBgColorArgb = config.resolvedLauncherBgColor()
                )
                val openToolsIntent = ToolNotificationManager.buildOpenToolIntent(ctx, ClockToolTab.ALARM)
                Box(
                    modifier = GlanceModifier
                        .size((22f * scale).dp)
                        .clickable(actionStartActivity(openToolsIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(launcherBmp),
                        contentDescription = "Clock Tools",
                        contentScale = ContentScale.Fit,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
            } else if (singleEntry != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SingleToolPill(
                        ctx = ctx,
                        config = config,
                        entry = singleEntry,
                        dateTextColorArgb = dateTextColorArgb,
                        isLightBg = isLightBg,
                        density = density,
                        scale = scale
                    )
                    if (config.toolQuickToggleFor(singleEntry.kind)) {
                        Spacer(modifier = GlanceModifier.width((4f * scale).dp))
                        val accentArgb = ClockFaceBitmapRenderer.resolveToolAccentColorArgb(
                            kind = singleEntry.kind,
                            config = config,
                            dateTextColorArgb = dateTextColorArgb
                        )
                        val toggleBmp = ClockFaceBitmapRenderer.renderToolQuickToggleBitmap(
                            isRunning = singleEntry.isRunning,
                            accentColorArgb = accentArgb,
                            bgOpacityPercent = config.toolBgOpacityFor(singleEntry.kind),
                            isLightBg = isLightBg,
                            density = density,
                            scalePercent = config.toolBadgeScalePercent,
                            textShadowEnabled = config.textShadowEnabled,
                            autoSuggestBg = config.toolAutoSuggestBgFor(singleEntry.kind),
                            customBgColorArgb = config.toolBgColorFor(singleEntry.kind)
                        )
                        val toggleParams = actionParametersOf(
                            ToggleWidgetToolAction.PARAM_TOOL_KIND to singleEntry.kind.name,
                            ToggleWidgetToolAction.PARAM_ENTITY_ID to singleEntry.entityId
                        )
                        Box(
                            modifier = GlanceModifier
                                .size((22f * scale).dp)
                                .clickable(actionRunCallback<ToggleWidgetToolAction>(toggleParams)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(toggleBmp),
                                contentDescription = if (singleEntry.isRunning) "Pause" else "Resume",
                                contentScale = ContentScale.Fit,
                                modifier = GlanceModifier.fillMaxSize()
                            )
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    toolsSummary.entries.forEachIndexed { idx, entry ->
                        if (idx > 0) {
                            Spacer(modifier = GlanceModifier.width((ClockFaceBitmapRenderer.TOOL_CIRCLE_GAP_DP * scale).dp))
                        }
                        val accentArgb = ClockFaceBitmapRenderer.resolveToolAccentColorArgb(
                            kind = entry.kind,
                            config = config,
                            dateTextColorArgb = dateTextColorArgb
                        )
                        val iconBmp = ClockFaceBitmapRenderer.renderToolCircleIconBitmap(
                            context = ctx,
                            kind = entry.kind,
                            accentColorArgb = accentArgb,
                            bgOpacityPercent = config.toolBgOpacityFor(entry.kind),
                            isLightBg = isLightBg,
                            density = density,
                            scalePercent = config.toolBadgeScalePercent,
                            textShadowEnabled = config.textShadowEnabled,
                            autoSuggestBg = config.toolAutoSuggestBgFor(entry.kind),
                            customBgColorArgb = config.toolBgColorFor(entry.kind)
                        )
                        val openIntent = ToolNotificationManager.buildOpenToolIntent(ctx, entry.targetTab)
                        Box(
                            modifier = GlanceModifier
                                .size((ClockFaceBitmapRenderer.TOOL_CIRCLE_BASE_SIZE_DP * scale).dp)
                                .clickable(actionStartActivity(openIntent)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                provider = ImageProvider(iconBmp),
                                contentDescription = entry.kind.name,
                                contentScale = ContentScale.Fit,
                                modifier = GlanceModifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SingleToolPill(
        ctx: Context,
        config: WidgetInstanceConfig,
        entry: ActiveToolEntry,
        dateTextColorArgb: Int,
        isLightBg: Boolean,
        density: Float,
        scale: Float
    ) {
        val accentArgb = ClockFaceBitmapRenderer.resolveToolAccentColorArgb(
            kind = entry.kind,
            config = config,
            dateTextColorArgb = dateTextColorArgb
        )
        val openIntent = ToolNotificationManager.buildOpenToolIntent(ctx, entry.targetTab)
        val chronoBase = entry.chronometerBaseElapsedRealtime
        val preferTimerEndTime = entry.kind == ActiveToolKind.TIMER &&
                config.timerBadgeDisplayMode == TimerBadgeDisplayMode.END_TIME &&
                entry.secondaryStaticLabel.isNotBlank()
        val canUseLiveChrono = !preferTimerEndTime &&
                entry.isRunning &&
                chronoBase != null &&
                (!entry.isCountDown || Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)

        if (canUseLiveChrono && chronoBase != null) {
            val glyphBmp = ClockFaceBitmapRenderer.renderToolGlyphBitmap(
                context = ctx,
                kind = entry.kind,
                tintColorArgb = accentArgb,
                density = density,
                scalePercent = config.toolBadgeScalePercent
            )
            val backdropBmp = ClockFaceBitmapRenderer.renderToolLivePillBackdropBitmap(
                context = ctx,
                accentColorArgb = accentArgb,
                bgOpacityPercent = config.toolBgOpacityFor(entry.kind),
                isLightBg = isLightBg,
                density = density,
                scalePercent = config.toolBadgeScalePercent,
                autoSuggestBg = config.toolAutoSuggestBgFor(entry.kind),
                customBgColorArgb = config.toolBgColorFor(entry.kind)
            )
            val gapPx = (4.5f * density * scale).roundToInt().coerceAtLeast(4)
            val remoteViews = RemoteViews(ctx.packageName, R.layout.widget_tool_chronometer).apply {
                setImageViewBitmap(R.id.widget_tool_pill_backdrop, backdropBmp)
                setImageViewBitmap(R.id.widget_tool_glyph, glyphBmp)
                setViewPadding(R.id.widget_tool_glyph, 0, 0, gapPx, 0)
                setChronometer(R.id.widget_tool_chronometer, chronoBase, null, true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    setChronometerCountDown(R.id.widget_tool_chronometer, entry.isCountDown)
                }
                setTextColor(R.id.widget_tool_chronometer, accentArgb)
                // 使用 COMPLEX_UNIT_DIP 與暫停態離屏繪製（11f * density * scale）完全 1:1 一致
                setTextViewTextSize(
                    R.id.widget_tool_chronometer,
                    TypedValue.COMPLEX_UNIT_DIP,
                    (11f * scale).coerceIn(7f, 36f)
                )
            }

            Box(
                modifier = GlanceModifier
                    .size((68f * scale).dp, (22f * scale).dp)
                    .clickable(actionStartActivity(openIntent)),
                contentAlignment = Alignment.Center
            ) {
                AndroidRemoteViews(remoteViews)
            }
        } else {
            val resolvedLabel = when {
                entry.kind == ActiveToolKind.ALARM &&
                        config.alarmBadgeDisplayMode == AlarmBadgeDisplayMode.REMAINING &&
                        entry.secondaryStaticLabel.isNotBlank() -> entry.secondaryStaticLabel
                entry.kind == ActiveToolKind.TIMER &&
                        config.timerBadgeDisplayMode == TimerBadgeDisplayMode.END_TIME &&
                        entry.secondaryStaticLabel.isNotBlank() -> entry.secondaryStaticLabel
                else -> entry.staticLabel
            }
            val pillBmp = ClockFaceBitmapRenderer.renderToolStatusPillBitmap(
                context = ctx,
                kind = entry.kind,
                labelText = resolvedLabel,
                accentColorArgb = accentArgb,
                bgOpacityPercent = config.toolBgOpacityFor(entry.kind),
                isLightBg = isLightBg,
                density = density,
                scalePercent = config.toolBadgeScalePercent,
                textShadowEnabled = config.textShadowEnabled,
                autoSuggestBg = config.toolAutoSuggestBgFor(entry.kind),
                customBgColorArgb = config.toolBgColorFor(entry.kind)
            )
            Box(
                modifier = GlanceModifier
                    .size((68f * scale).dp, (22f * scale).dp)
                    .clickable(actionStartActivity(openIntent)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(pillBmp),
                    contentDescription = resolvedLabel,
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier.fillMaxSize()
                )
            }
        }
    }

    @Composable
    private fun SideToolPane(
        ctx: Context,
        config: WidgetInstanceConfig,
        weather: WeatherInfo?,
        events: List<UpcomingCalendarEvent>,
        targetWidthDp: Float,
        targetHeightDp: Float,
        compact: Boolean,
        modifier: GlanceModifier = GlanceModifier
    ) {
        val density = ctx.resources.displayMetrics.density.coerceAtLeast(2f)
        val bmpW = (targetWidthDp * density).roundToInt().coerceIn(160, 700)
        val bmpH = (targetHeightDp * density).roundToInt().coerceIn(90, 600)
        val showWeatherTab = when {
            config.showWeather && !config.showCalendar -> true
            !config.showWeather && config.showCalendar -> false
            else -> (config.sideWidgetPage % 2 == 1)
        }

        val dynamicPalette = if (config.useDynamicTheme) resolveWidgetDynamicPalette(ctx) else null
        val bitmap = if (showWeatherTab) {
            SideToolBitmapRenderer.renderWeatherBitmap(
                weather = weather,
                config = config,
                widthPx = bmpW,
                heightPx = bmpH,
                compact = compact
            )
        } else {
            SideToolBitmapRenderer.renderCalendarBitmap(
                events = events,
                widthPx = bmpW,
                heightPx = bmpH,
                compact = compact,
                accentColorInt = dynamicPalette?.accentArgb ?: android.graphics.Color.parseColor("#81C7D4"),
                config = config
            )
        }

        val bgAlpha = config.backgroundOpacity.coerceIn(0, 100) / 100f
        val baseSideBg = when {
            dynamicPalette != null -> dynamicPalette.sideSurface
            config.customBgColorArgb != com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT -> Color(config.customBgColorArgb)
            else -> Color.Black
        }
        val sideBg = baseSideBg.copy(alpha = bgAlpha)
        Box(
            modifier = modifier
                .background(ColorProvider(sideBg))
                .cornerRadius(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = if (showWeatherTab) "Weather" else "Calendar",
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.fillMaxSize()
            )
        }
    }

    private fun readBatteryState(context: Context): Pair<Int, Boolean>? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val pct = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        return pct to isCharging
    }
}

private typealias ModifierAlias = GlanceModifier

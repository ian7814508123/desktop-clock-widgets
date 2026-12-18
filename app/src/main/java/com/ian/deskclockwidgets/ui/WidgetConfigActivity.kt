package com.ian.deskclockwidgets.ui

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.ian.deskclockwidgets.ClockLayoutMode
import com.ian.deskclockwidgets.MainClockSection
import com.ian.deskclockwidgets.MaterialLockIcon
import com.ian.deskclockwidgets.MaterialSettingsIcon
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.SideWidgetPager
import com.ian.deskclockwidgets.UpcomingCalendarEvent
import com.ian.deskclockwidgets.WeatherInfo
import com.ian.deskclockwidgets.data.CalendarRepository
import com.ian.deskclockwidgets.data.ClockToolTab
import com.ian.deskclockwidgets.data.LockedWidgetTapAction
import com.ian.deskclockwidgets.data.SmallWidgetContent
import com.ian.deskclockwidgets.data.WeatherRepository
import com.ian.deskclockwidgets.data.WidgetInstanceConfig
import com.ian.deskclockwidgets.data.WidgetModularLayout
import com.ian.deskclockwidgets.data.WidgetModuleType
import com.ian.deskclockwidgets.data.WidgetPreferencesRepository
import com.ian.deskclockwidgets.rememberBatteryState
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import com.ian.deskclockwidgets.ui.theme.resolveWidgetDynamicPalette
import com.ian.deskclockwidgets.widget.DeskClockGlanceWidget
import com.ian.deskclockwidgets.worker.WeatherUpdateWorker
import kotlinx.coroutines.launch

private val WidgetEditorColorScheme = darkColorScheme(
    primary = Color(0xFF81C7D4),
    onPrimary = Color(0xFF041E49),
    secondary = Color(0xFF5DAC81),
    surface = Color(0xFF1A1A20),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF282830),
    onSurfaceVariant = Color(0xFFA0A0AA)
)

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))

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
            MaterialTheme(colorScheme = WidgetEditorColorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent
                ) {
                    WidgetGestureEditorScreen(
                        appWidgetId = appWidgetId,
                        repository = prefsRepo,
                        onSave = { config ->
                            val scope = kotlinx.coroutines.MainScope()
                            scope.launch {
                                prefsRepo.saveConfig(appWidgetId, config)
                                WeatherUpdateWorker.schedulePeriodic(this@WidgetConfigActivity)
                                com.ian.deskclockwidgets.widget.WidgetClockScheduler.scheduleNextMinute(this@WidgetConfigActivity)
                                if (config.showWeather) {
                                    WeatherUpdateWorker.enqueueOneTime(this@WidgetConfigActivity)
                                }
                                try {
                                    val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity)
                                        .getGlanceIdBy(appWidgetId)
                                    DeskClockGlanceWidget().update(this@WidgetConfigActivity, glanceId)
                                } catch (_: Exception) {
                                    // 若剛建立尚未綁定 GlanceId，改為全部更新
                                    val manager = GlanceAppWidgetManager(this@WidgetConfigActivity)
                                    manager.getGlanceIds(DeskClockGlanceWidget::class.java).forEach { id ->
                                        DeskClockGlanceWidget().update(this@WidgetConfigActivity, id)
                                    }
                                }

                                val resultValue = Intent().apply {
                                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                }
                                setResult(Activity.RESULT_OK, resultValue)
                                finishAndRemoveTask()
                            }
                        },
                        onCancel = { finishAndRemoveTask() }
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetGestureEditorScreen(
    appWidgetId: Int,
    repository: WidgetPreferencesRepository,
    onSave: (WidgetInstanceConfig) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var config by remember { mutableStateOf<WidgetInstanceConfig?>(null) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var editorMode by remember { mutableStateOf(WidgetEditorMode.STYLE_SWITCH) }
    var selectedTarget by remember { mutableStateOf(WidgetEditTarget.GLOBAL) }
    var selectedModule by remember { mutableStateOf(WidgetModuleType.CLOCK) }
    var toolBadgePreviewMode by remember { mutableStateOf(ToolBadgePreviewMode.ALARM) }

    // 依據桌面實際尺寸（優先讀取 Android 12+ OPTION_APPWIDGET_SIZES，否則退回 MIN/MAX dp）精準 1:1 還原大小與比例
    val isDeviceLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val widgetMetrics = remember(appWidgetId, isDeviceLandscape) {
        val manager = AppWidgetManager.getInstance(context)
        val opts = manager.getAppWidgetOptions(appWidgetId)
        val minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
        val minH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)

        val exactSizeFromApi31: SizeF? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val sizes = opts.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            if (!sizes.isNullOrEmpty()) {
                if (isDeviceLandscape) {
                    sizes.maxByOrNull { it.width / it.height.coerceAtLeast(1f) }
                } else {
                    sizes.minByOrNull { it.width / it.height.coerceAtLeast(1f) }
                }
            } else {
                null
            }
        } else {
            null
        }

        val actualW = exactSizeFromApi31?.width?.toInt()?.takeIf { it > 0 }
            ?: if (isDeviceLandscape) maxW.takeIf { it > 0 } ?: minW else minW
        val actualH = exactSizeFromApi31?.height?.toInt()?.takeIf { it > 0 }
            ?: if (isDeviceLandscape) minH.takeIf { it > 0 } ?: maxH else maxH.takeIf { it > 0 } ?: minH

        if (actualW > 0 && actualH > 0) {
            val tier = when {
                actualW < 230 && actualH < 100 -> "2x1"
                actualW < 230 && actualH < 240 -> "2x2"
                actualH < 140 -> "4x1"
                else -> "4x2"
            }
            Triple(tier, actualW, actualH)
        } else {
            val providerName = manager.getAppWidgetInfo(appWidgetId)?.provider?.className.orEmpty()
            when {
                providerName.endsWith("DeskClockWidget2x1Receiver") -> Triple("2x1", 156, 72)
                providerName.endsWith("DeskClockWidget2x2Receiver") -> Triple("2x2", 156, 156)
                providerName.endsWith("DeskClockWidget4x1Receiver") -> Triple("4x1", 320, 84)
                else -> Triple("4x2", 320, 168)
            }
        }
    }
    val previewTier = widgetMetrics.first
    val actualWidgetWidthDp = widgetMetrics.second.coerceIn(110, 1000)
    val actualWidgetHeightDp = widgetMetrics.third.coerceIn(56, 1000)
    val isSmallPreview = previewTier == "2x2" || previewTier == "2x1"

    // 預覽用資料（快取天氣 + 行事曆 + 電量）
    val batteryState = rememberBatteryState()
    var previewWeather by remember { mutableStateOf<WeatherInfo?>(null) }
    var previewEvents by remember { mutableStateOf<List<UpcomingCalendarEvent>>(emptyList()) }
    var previewDataWeather by remember { mutableStateOf<com.ian.deskclockwidgets.data.WeatherInfo?>(null) }
    var previewDataEvents by remember { mutableStateOf<List<com.ian.deskclockwidgets.data.UpcomingCalendarEvent>>(emptyList()) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        config = config?.copy(showWeather = granted)
        if (granted) {
            scope.launch {
                val repo = WeatherRepository(context)
                val info = repo.getWeatherData()
                if (info != null) {
                    previewDataWeather = info
                    previewWeather = WeatherInfo(
                        cityName = info.cityName,
                        currentTempC = info.currentTempC,
                        currentWeatherCode = info.currentWeatherCode,
                        hourlyList = info.hourlyList.map {
                            com.ian.deskclockwidgets.HourlyWeather(it.hourOfDay, it.tempC, it.weatherCode)
                        }
                    )
                }
            }
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        config = config?.copy(showCalendar = granted)
        if (granted) {
            val fetched = CalendarRepository(context).fetchUpcomingEvents(3)
            previewDataEvents = fetched
            previewEvents = fetched.map {
                UpcomingCalendarEvent(it.title, it.timeLabel)
            }
        }
    }

    LaunchedEffect(appWidgetId) {
        val loaded = repository.getConfig(appWidgetId)
        config = loaded

        val cached = WeatherRepository(context).getCachedWeather()
        if (cached != null) {
            previewDataWeather = cached
            previewWeather = WeatherInfo(
                cityName = cached.cityName,
                currentTempC = cached.currentTempC,
                currentWeatherCode = cached.currentWeatherCode,
                hourlyList = cached.hourlyList.map {
                    com.ian.deskclockwidgets.HourlyWeather(it.hourOfDay, it.tempC, it.weatherCode)
                }
            )
        }
        if (loaded.showCalendar) {
            val fetched = CalendarRepository(context).fetchUpcomingEvents(3)
            previewDataEvents = fetched
            previewEvents = fetched.map {
                UpcomingCalendarEvent(it.title, it.timeLabel)
            }
        }
    }

    val current = config ?: return

    val actualMainPageCount = 3
    val actualSidePageCount = 2
    val loopMultiplier = 10_000

    val mainPagerState = rememberPagerState(
        initialPage = (loopMultiplier / 2) * actualMainPageCount + current.clockCategoryPage,
        pageCount = { loopMultiplier * actualMainPageCount }
    )
    val sidePagerState = rememberPagerState(
        initialPage = (loopMultiplier / 2) * actualSidePageCount + current.sideWidgetPage,
        pageCount = { loopMultiplier * actualSidePageCount }
    )

    LaunchedEffect(mainPagerState.settledPage) {
        val page = mainPagerState.settledPage % actualMainPageCount
        if (config?.clockCategoryPage != page) {
            config = config?.copy(clockCategoryPage = page)
        }
    }
    LaunchedEffect(sidePagerState.settledPage) {
        val page = sidePagerState.settledPage % actualSidePageCount
        if (config?.sideWidgetPage != page) {
            config = config?.copy(sideWidgetPage = page)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 頂部標題與控制按鈕（深色半透明浮動條，讓下方預覽區 100% 透出真實桌布）
        Surface(
            color = Color(0xDD0E0E12),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.widget_editor_title),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (current.isLocked) {
                        when (current.lockedTapAction) {
                            LockedWidgetTapAction.OPEN_TOOLS -> stringResource(R.string.widget_editor_lock_on_tools)
                            LockedWidgetTapAction.OPEN_CLOCK_APP -> stringResource(R.string.widget_editor_lock_on_app)
                            LockedWidgetTapAction.DISABLED -> stringResource(R.string.widget_editor_lock_on_disabled)
                        }
                    } else {
                        stringResource(R.string.widget_editor_lock_off)
                    },
                    color = if (current.isLocked) Color(0xFFE57373) else Color(0xFF81C7D4),
                    fontSize = 11.5.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // 方案 C：編輯器頂部一鍵直達鬧鐘／計時／碼錶工具中心
                Surface(
                    onClick = {
                        context.startActivity(
                            ToolNotificationManager.buildOpenToolIntent(context, ClockToolTab.ALARM)
                        )
                    },
                    color = Color(0xFF262630),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_tool_alarm),
                            contentDescription = stringResource(R.string.widget_editor_open_tools_desc),
                            tint = Color(0xFF81C7D4),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Surface(
                    onClick = { config = current.copy(isLocked = !current.isLocked) },
                    color = if (current.isLocked) Color(0xFFC62828) else Color(0xFF262630),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MaterialLockIcon(
                            isLocked = current.isLocked,
                            modifier = Modifier.size(20.dp),
                            color = Color.White
                        )
                    }
                }

                Surface(
                    onClick = { isSettingsOpen = true },
                    color = Color(0xFF262630),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MaterialSettingsIcon(
                            modifier = Modifier.size(22.dp),
                            color = Color.White
                        )
                    }
                }
            }
            }
        }

        // 中央即時互動預覽框（支援顯式切換「樣式切換」vs「外觀調整」）
        val previewAlpha = current.backgroundOpacity.coerceIn(0, 100) / 100f
        val dynamicPalette = remember(context, current.useDynamicTheme) {
            if (current.useDynamicTheme) resolveWidgetDynamicPalette(context) else null
        }
        val customBgColor = remember(current.useDynamicTheme, current.customBgColorArgb) {
            if (!current.useDynamicTheme && current.customBgColorArgb != com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT) {
                Color(current.customBgColorArgb)
            } else null
        }
        val effectiveClockBgOverride = dynamicPalette?.clockSurface ?: customBgColor
        val effectiveSideBgOverride = dynamicPalette?.sideSurface ?: customBgColor

        val availableTargets = remember(isSmallPreview, previewTier, current.smallWidgetContent, current.layoutMode, current.showCornerDate, current.showBattery) {
            buildList {
                add(WidgetEditTarget.GLOBAL)
                val hasClock = !(isSmallPreview && current.smallWidgetContent == SmallWidgetContent.SIDE_WIDGET)
                val hasSide = (isSmallPreview && current.smallWidgetContent == SmallWidgetContent.SIDE_WIDGET) ||
                        (!isSmallPreview && current.layoutMode != ClockLayoutMode.SINGLE)
                val isCompact = previewTier == "2x1" || previewTier == "4x1"
                val hasDateOrBattery = hasClock && ((current.showCornerDate && !isCompact) || (current.showBattery && previewTier != "2x1"))
                if (hasClock) add(WidgetEditTarget.CLOCK)
                if (hasDateOrBattery) add(WidgetEditTarget.DATE)
                if (hasClock && previewTier != "2x1") add(WidgetEditTarget.TOOL_STATUS)
                if (hasSide) add(WidgetEditTarget.SIDE_WIDGET)
            }
        }
        LaunchedEffect(availableTargets) {
            if (selectedTarget !in availableTargets) {
                selectedTarget = WidgetEditTarget.GLOBAL
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 顯式模式切換（僅 Widget 編輯器使用，主 APP 不改）
            WidgetEditorModeToggle(
                mode = editorMode,
                onModeChange = { newMode ->
                    editorMode = newMode
                    if (newMode == WidgetEditorMode.APPEARANCE_EDIT && selectedTarget == WidgetEditTarget.GLOBAL) {
                        selectedTarget = if (WidgetEditTarget.CLOCK in availableTargets) {
                            WidgetEditTarget.CLOCK
                        } else {
                            WidgetEditTarget.GLOBAL
                        }
                    }
                },
                modifier = Modifier.padding(bottom = 10.dp)
            )

            // 僅當偵測為 2x2 或 2x1 小尺寸時，直接在預覽上方顯示「純時鐘 / 純小工具」二選一切換
            if (isSmallPreview) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        SmallWidgetContent.CLOCK to "純時鐘",
                        SmallWidgetContent.SIDE_WIDGET to "純小工具（日曆/天氣）"
                    ).forEach { (mode, label) ->
                        val selected = current.smallWidgetContent == mode
                        Surface(
                            onClick = { config = current.copy(smallWidgetContent = mode) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color(0xFF81C7D4) else Color(0xFF22222B),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color(0xFF041E49) else Color(0xFFC4C4D0),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 1:1 實際尺寸預覽容器（背景完全透明直接透出真實系統桌布，超出可視空間才等比縮放）
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val maxAvailW = maxWidth.value.coerceAtLeast(120f)
                val maxAvailH = if (editorMode == WidgetEditorMode.APPEARANCE_EDIT) 220f else 280f
                val fitScale = minOf(
                    1f,
                    maxAvailW / actualWidgetWidthDp.toFloat(),
                    maxAvailH / actualWidgetHeightDp.toFloat()
                ).coerceIn(0.22f, 1f)
                val renderedW = (actualWidgetWidthDp * fitScale).dp
                val renderedH = (actualWidgetHeightDp * fitScale).dp

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(renderedW)
                            .height(renderedH)
                            .clip(RoundedCornerShape(24.dp))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        ) {
                    when (editorMode) {
                        WidgetEditorMode.LAYOUT_EDIT -> {
                            WidgetModularLayoutCanvas(
                                config = current,
                                previewTier = previewTier,
                                batteryState = batteryState,
                                weatherData = if (current.showWeather) previewDataWeather else null,
                                calendarEvents = if (current.showCalendar) previewDataEvents else emptyList(),
                                dynamicPalette = dynamicPalette,
                                selectedModule = selectedModule,
                                onSelectModule = { selectedModule = it },
                                onLayoutChange = { newLayout ->
                                    config = current.copy(
                                        useCustomLayout = true,
                                        modularLayout = newLayout
                                    )
                                }
                            )
                        }
                        WidgetEditorMode.APPEARANCE_EDIT -> {
                            WidgetAppearancePreview(
                                config = current,
                                isSmallPreview = isSmallPreview,
                                previewTier = previewTier,
                                batteryState = batteryState,
                                weatherData = if (current.showWeather) previewDataWeather else null,
                                calendarEvents = if (current.showCalendar) previewDataEvents else emptyList(),
                                dynamicPalette = dynamicPalette,
                                selectedTarget = selectedTarget,
                                onSelectTarget = { selectedTarget = it },
                                toolBadgePreviewMode = toolBadgePreviewMode
                            )
                        }
                        WidgetEditorMode.STYLE_SWITCH -> {
                        when {
                            // 小尺寸（2x2 / 2x1）且選擇「純小工具」：直接預覽側邊小工具（上下滑切換日曆／天氣）
                            isSmallPreview && current.smallWidgetContent == SmallWidgetContent.SIDE_WIDGET -> {
                                SideWidgetPager(
                                    state = sidePagerState,
                                    weatherEnabled = current.showWeather,
                                    weatherInfo = previewWeather,
                                    isFahrenheit = current.isFahrenheit,
                                    is24Hour = current.is24Hour,
                                    isUiLocked = false,
                                    calendarEvents = if (current.showCalendar) previewEvents else emptyList(),
                                    backgroundAlpha = previewAlpha,
                                    overrideBackgroundColor = effectiveSideBgOverride,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(20.dp))
                                )
                            }
                            // 小尺寸（2x2 / 2x1）且選擇「純時鐘」，或大尺寸「單區塊」
                            isSmallPreview || current.layoutMode == ClockLayoutMode.SINGLE -> {
                                MainClockSection(
                                    state = mainPagerState,
                                    foldState = "",
                                    is24Hour = current.is24Hour,
                                    showCornerDate = current.showCornerDate && previewTier != "2x1" && previewTier != "4x1",
                                    showHingeAngle = false,
                                    showBattery = current.showBattery && previewTier != "2x1",
                                    batteryState = batteryState,
                                    isUiLocked = false,
                                    allowSecondsToggle = false,
                                    digitalStyleOverride = current.digitalStyleIdx,
                                    onDigitalStyleChange = { config = config?.copy(digitalStyleIdx = it) },
                                    analogStyleOverride = current.analogStyleIdx,
                                    onAnalogStyleChange = { config = config?.copy(analogStyleIdx = it) },
                                    flipStyleOverride = current.flipStyleIdx,
                                    onFlipStyleChange = { config = config?.copy(flipStyleIdx = it) },
                                    backgroundAlpha = previewAlpha,
                                    overrideBackgroundColor = effectiveClockBgOverride,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(20.dp))
                                )
                            }
                            current.layoutMode == ClockLayoutMode.DUAL_LEFT_LARGE -> {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(0.70f)
                                            .clip(RoundedCornerShape(18.dp))
                                    ) {
                                        MainClockSection(
                                            state = mainPagerState,
                                            foldState = "",
                                            is24Hour = current.is24Hour,
                                            showCornerDate = current.showCornerDate && previewTier != "4x1",
                                            showHingeAngle = false,
                                            showBattery = current.showBattery,
                                            batteryState = batteryState,
                                            isUiLocked = false,
                                            allowSecondsToggle = false,
                                            digitalStyleOverride = current.digitalStyleIdx,
                                            onDigitalStyleChange = { config = config?.copy(digitalStyleIdx = it) },
                                            analogStyleOverride = current.analogStyleIdx,
                                            onAnalogStyleChange = { config = config?.copy(analogStyleIdx = it) },
                                            flipStyleOverride = current.flipStyleIdx,
                                            onFlipStyleChange = { config = config?.copy(flipStyleIdx = it) },
                                            backgroundAlpha = previewAlpha,
                                            overrideBackgroundColor = effectiveClockBgOverride,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(0.30f)
                                            .clip(RoundedCornerShape(18.dp))
                                    ) {
                                        SideWidgetPager(
                                            state = sidePagerState,
                                            weatherEnabled = current.showWeather,
                                            weatherInfo = previewWeather,
                                            isFahrenheit = current.isFahrenheit,
                                            is24Hour = current.is24Hour,
                                            isUiLocked = false,
                                            calendarEvents = if (current.showCalendar) previewEvents else emptyList(),
                                            backgroundAlpha = previewAlpha,
                                            overrideBackgroundColor = effectiveSideBgOverride,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(0.30f)
                                            .clip(RoundedCornerShape(18.dp))
                                    ) {
                                        SideWidgetPager(
                                            state = sidePagerState,
                                            weatherEnabled = current.showWeather,
                                            weatherInfo = previewWeather,
                                            isFahrenheit = current.isFahrenheit,
                                            is24Hour = current.is24Hour,
                                            isUiLocked = false,
                                            calendarEvents = if (current.showCalendar) previewEvents else emptyList(),
                                            backgroundAlpha = previewAlpha,
                                            overrideBackgroundColor = effectiveSideBgOverride,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(0.70f)
                                            .clip(RoundedCornerShape(18.dp))
                                    ) {
                                        MainClockSection(
                                            state = mainPagerState,
                                            foldState = "",
                                            is24Hour = current.is24Hour,
                                            showCornerDate = current.showCornerDate && previewTier != "4x1",
                                            showHingeAngle = false,
                                            showBattery = current.showBattery,
                                            batteryState = batteryState,
                                            isUiLocked = false,
                                            allowSecondsToggle = false,
                                            digitalStyleOverride = current.digitalStyleIdx,
                                            onDigitalStyleChange = { config = config?.copy(digitalStyleIdx = it) },
                                            analogStyleOverride = current.analogStyleIdx,
                                            onAnalogStyleChange = { config = config?.copy(analogStyleIdx = it) },
                                            flipStyleOverride = current.flipStyleIdx,
                                            onFlipStyleChange = { config = config?.copy(flipStyleIdx = it) },
                                            backgroundAlpha = previewAlpha,
                                            overrideBackgroundColor = effectiveClockBgOverride,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                        }
                    }
                    Surface(
                        color = Color(0xB80E0E12),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${actualWidgetWidthDp} × ${actualWidgetHeightDp} dp",
                            color = Color(0xFFE0E0EA),
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (editorMode) {
                WidgetEditorMode.STYLE_SWITCH -> {
                    Surface(
                        color = Color(0xC80E0E12),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.tutorial_swipe_title)}：${stringResource(R.string.tutorial_swipe_desc)}  •  ${stringResource(R.string.tutorial_two_finger_tap_title)}：${stringResource(R.string.tutorial_two_finger_tap_desc)}",
                            color = Color(0xFFD0D0DC),
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                WidgetEditorMode.LAYOUT_EDIT -> {
                    WidgetModularLayoutPanel(
                        config = current,
                        isSmallPreview = isSmallPreview,
                        selectedModule = selectedModule,
                        onToggleDate = { enabled -> config = current.copy(showCornerDate = enabled) },
                        onToggleBattery = { enabled -> config = current.copy(showBattery = enabled) },
                        onToggleToolStatus = { enabled -> config = current.copy(showToolStatusBadge = enabled) },
                        onToggleCalendar = { enabled ->
                            if (enabled && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                                calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                            }
                            val nextHasSide = enabled || current.showWeather
                            val nextLayoutMode = when {
                                !nextHasSide -> ClockLayoutMode.SINGLE
                                current.layoutMode == ClockLayoutMode.SINGLE -> ClockLayoutMode.DUAL_LEFT_LARGE
                                else -> current.layoutMode
                            }
                            config = current.copy(
                                showCalendar = enabled,
                                sideWidgetPage = if (enabled && !current.showWeather) 0 else current.sideWidgetPage,
                                layoutMode = nextLayoutMode
                            )
                        },
                        onToggleWeather = { enabled ->
                            if (enabled) {
                                val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (!hasLoc) {
                                    locationPermissionLauncher.launch(
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                    )
                                }
                            }
                            val nextHasSide = enabled || current.showCalendar
                            val nextLayoutMode = when {
                                !nextHasSide -> ClockLayoutMode.SINGLE
                                current.layoutMode == ClockLayoutMode.SINGLE -> ClockLayoutMode.DUAL_LEFT_LARGE
                                else -> current.layoutMode
                            }
                            config = current.copy(
                                showWeather = enabled,
                                sideWidgetPage = if (enabled && !current.showCalendar) 1 else current.sideWidgetPage,
                                layoutMode = nextLayoutMode
                            )
                        },
                        onApplyPreset = { preset, customEnabled, mode ->
                            config = current.copy(
                                useCustomLayout = customEnabled,
                                modularLayout = preset,
                                layoutMode = mode,
                                showWeather = if (mode == ClockLayoutMode.SINGLE) false else (current.showWeather || !current.showCalendar),
                                showCalendar = if (mode == ClockLayoutMode.SINGLE) false else current.showCalendar
                            )
                        }
                    )
                }
                WidgetEditorMode.APPEARANCE_EDIT -> {
                    WidgetTargetSelectorRow(
                        availableTargets = availableTargets,
                        selectedTarget = selectedTarget,
                        onSelectTarget = { selectedTarget = it }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 依選中元件動態展開可自訂外觀面板（含底板與背景）
                    WidgetAppearanceInspectorPanel(
                        config = current,
                        selectedTarget = selectedTarget,
                        onConfigChange = { config = it },
                        toolBadgePreviewMode = toolBadgePreviewMode,
                        onToolBadgePreviewModeChange = { toolBadgePreviewMode = it },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }

        // 底部確認與取消按鈕（水平內距與上方卡片 14.dp 垂直對齊，左右平分）
        Surface(
            color = Color(0xDD0E0E12),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                Button(
                    onClick = { onSave(current) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF81C7D4),
                        contentColor = Color(0xFF041E49)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.widget_editor_save),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (isSettingsOpen) {
        WidgetSettingsDialog(
            config = current,
            isSmallWidget = isSmallPreview,
            onConfigChange = { updated ->
                // 若使用者開啟天氣/行事曆且尚未授權，立即請求權限
                if (updated.showWeather && !current.showWeather) {
                    val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (!hasLoc) {
                        locationPermissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }
                }
                if (updated.showCalendar && !current.showCalendar) {
                    val hasCal = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                    if (!hasCal) {
                        calendarPermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                    }
                }
                val syncedHasSide = updated.showWeather || updated.showCalendar
                val syncedLayoutMode = when {
                    !syncedHasSide -> ClockLayoutMode.SINGLE
                    updated.layoutMode == ClockLayoutMode.SINGLE -> ClockLayoutMode.DUAL_LEFT_LARGE
                    else -> updated.layoutMode
                }
                config = updated.copy(layoutMode = syncedLayoutMode)
            },
            onDismiss = { isSettingsOpen = false }
        )
    }
}

@Composable
private fun WidgetSettingsDialog(
    config: WidgetInstanceConfig,
    isSmallWidget: Boolean,
    onConfigChange: (WidgetInstanceConfig) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1C1C22),
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                WidgetToggleRow(
                    title = stringResource(R.string.pref_battery_title),
                    subtitle = stringResource(R.string.pref_battery_desc),
                    checked = config.showBattery,
                    onCheckedChange = { onConfigChange(config.copy(showBattery = it)) }
                )
                WidgetToggleRow(
                    title = stringResource(R.string.pref_24h_title),
                    subtitle = if (config.is24Hour) stringResource(R.string.pref_24h_desc_on) else stringResource(R.string.pref_24h_desc_off),
                    checked = config.is24Hour,
                    onCheckedChange = { onConfigChange(config.copy(is24Hour = it)) }
                )
                WidgetToggleRow(
                    title = stringResource(R.string.pref_corner_date_title),
                    subtitle = stringResource(R.string.pref_corner_date_desc),
                    checked = config.showCornerDate,
                    onCheckedChange = { onConfigChange(config.copy(showCornerDate = it)) }
                )
                WidgetToggleRow(
                    title = stringResource(R.string.pref_weather_title),
                    subtitle = stringResource(R.string.pref_weather_desc),
                    checked = config.showWeather,
                    onCheckedChange = { onConfigChange(config.copy(showWeather = it)) }
                )
                if (config.showWeather) {
                    WidgetToggleRow(
                        title = stringResource(R.string.temp_unit_f),
                        subtitle = stringResource(R.string.temp_unit_switch),
                        checked = config.isFahrenheit,
                        onCheckedChange = { onConfigChange(config.copy(isFahrenheit = it)) }
                    )
                }
                WidgetToggleRow(
                    title = stringResource(R.string.pref_calendar_title),
                    subtitle = stringResource(R.string.pref_calendar_desc),
                    checked = config.showCalendar,
                    onCheckedChange = { onConfigChange(config.copy(showCalendar = it)) }
                )

                // 方案 A：鎖定後點擊行為設定
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.widget_locked_tap_section_title),
                    color = Color(0xFF81C7D4),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.widget_locked_tap_hint),
                    color = Color(0xFF9A9AA6),
                    fontSize = 11.5.sp
                )
                listOf(
                    LockedWidgetTapAction.OPEN_TOOLS to stringResource(R.string.widget_locked_tap_open_tools),
                    LockedWidgetTapAction.OPEN_CLOCK_APP to stringResource(R.string.widget_locked_tap_open_app),
                    LockedWidgetTapAction.DISABLED to stringResource(R.string.widget_locked_tap_disabled)
                ).forEach { (action, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConfigChange(config.copy(lockedTapAction = action)) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = config.lockedTapAction == action,
                            onClick = { onConfigChange(config.copy(lockedTapAction = action)) }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = label, color = Color.White, fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF5DAC81),
                        contentColor = Color(0xFF041E49)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(android.R.string.ok), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun WidgetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Color.Gray, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

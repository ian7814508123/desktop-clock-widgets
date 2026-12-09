package com.ian.deskclockwidgets.ui.tools

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.StopwatchLap
import com.ian.deskclockwidgets.data.StopwatchState
import com.ian.deskclockwidgets.data.formatStopwatchMillis
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StopwatchTabScreen(
    repository: ClockToolsRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val state by repository.stopwatchFlow.collectAsState(initial = StopwatchState())
    var displayedElapsedMs by remember { mutableLongStateOf(state.currentElapsedMillis()) }
    var hasNotifPermission by remember {
        mutableStateOf(ToolNotificationManager.hasNotificationPermission(context))
    }
    var promptedNotifOnce by remember { mutableStateOf(false) }

    // 返回 APP 時自動刷新通知權限狀態
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ToolNotificationManager.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || ToolNotificationManager.hasNotificationPermission(context)
        if (hasNotifPermission && state.isActive) {
            ToolNotificationManager.syncStopwatchNotification(context, state)
        }
    }

    // 僅在碼錶運作且畫面位於前景時高頻刷新毫秒；暫停或關閉面板立即停止以省電
    LaunchedEffect(state.isRunning, state.startElapsedRealtime, state.accumulatedMillis) {
        if (state.isRunning) {
            while (true) {
                displayedElapsedMs = state.currentElapsedMillis()
                delay(33L)
            }
        } else {
            displayedElapsedMs = state.accumulatedMillis
        }
    }

    val onPrimaryToggle: () -> Unit = {
        if (!state.isRunning && !hasNotifPermission && !promptedNotifOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            promptedNotifOnce = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        scope.launch {
            repository.toggleStopwatch()
        }
    }

    val onReset: () -> Unit = {
        scope.launch {
            repository.resetStopwatch()
        }
    }

    val onLap: () -> Unit = {
        scope.launch {
            repository.recordStopwatchLap()
        }
    }

    val hasElapsed = displayedElapsedMs > 0L || state.laps.isNotEmpty()
    val formattedMain = formatStopwatchMillis(displayedElapsedMs, includeCentiseconds = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (!hasNotifPermission) {
            NotificationHintBanner(
                onAllowClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !promptedNotifOnce) {
                        promptedNotifOnce = true
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        ToolNotificationManager.openNotificationSettings(context)
                    }
                },
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWideLandscape = maxWidth >= 520.dp && maxWidth > maxHeight
            val isCompactHeight = maxHeight < 260.dp

            if (isWideLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左側：大字體碼錶與主次膠囊按鈕
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        StopwatchTimeReadout(
                            formatted = formattedMain,
                            isRunning = state.isRunning,
                            compact = isCompactHeight
                        )
                        Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 22.dp))
                        StopwatchControlButtons(
                            isRunning = state.isRunning,
                            hasElapsed = hasElapsed,
                            compact = isCompactHeight,
                            onPrimaryToggle = onPrimaryToggle,
                            onReset = onReset,
                            onLap = onLap
                        )
                    }

                    // 右側：單圈紀錄卡片
                    StopwatchLapsCard(
                        laps = state.laps,
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                    )
                }
            } else {
                // 直向／窄螢幕：仿 Google Clock 佈局（大字體計時 -> 主按鈕 -> 重設/單圈 -> 單圈清單）
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    StopwatchTimeReadout(
                        formatted = formattedMain,
                        isRunning = state.isRunning,
                        compact = false
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    StopwatchControlButtons(
                        isRunning = state.isRunning,
                        hasElapsed = hasElapsed,
                        compact = false,
                        onPrimaryToggle = onPrimaryToggle,
                        onReset = onReset,
                        onLap = onLap
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    StopwatchLapsCard(
                        laps = state.laps,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationHintBanner(
    onAllowClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1F2A32),
        border = BorderStroke(1.dp, Color(0xFF81C7D4).copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.stopwatch_notif_perm_hint),
                color = Color(0xFFD8E6EB),
                fontSize = 12.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            )
            Surface(
                onClick = onAllowClick,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF81C7D4)
            ) {
                Text(
                    text = stringResource(R.string.stopwatch_notif_perm_allow),
                    color = Color(0xFF041E49),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun StopwatchTimeReadout(
    formatted: String,
    isRunning: Boolean,
    compact: Boolean
) {
    val dotIdx = formatted.lastIndexOf('.')
    val mainPart = if (dotIdx > 0) formatted.substring(0, dotIdx) else formatted
    val centisPart = if (dotIdx > 0) formatted.substring(dotIdx) else ""

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = mainPart,
            color = Color.White,
            fontSize = if (compact) 46.sp else 58.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = (-1).sp,
            maxLines = 1
        )
        if (centisPart.isNotEmpty()) {
            Text(
                text = centisPart,
                color = if (isRunning) Color(0xFF81C7D4) else Color(0xFFA0A0B0),
                fontSize = if (compact) 28.sp else 36.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                modifier = Modifier.padding(bottom = if (compact) 4.dp else 6.dp)
            )
        }
    }
}

@Composable
private fun StopwatchControlButtons(
    isRunning: Boolean,
    hasElapsed: Boolean,
    compact: Boolean,
    onPrimaryToggle: () -> Unit,
    onReset: () -> Unit,
    onLap: () -> Unit
) {
    val primaryHeight = if (compact) 52.dp else 64.dp
    val secondaryHeight = if (compact) 44.dp else 52.dp

    Column(
        modifier = Modifier.fillMaxWidth(if (compact) 0.92f else 0.88f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 大型主膠囊按鈕：開始（天青）↔ 停止（珊瑚紅）
        Button(
            onClick = onPrimaryToggle,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRunning) Color(0xFFF26D7D) else Color(0xFF81C7D4),
                contentColor = if (isRunning) Color(0xFF28050A) else Color(0xFF041E49)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(primaryHeight)
        ) {
            Text(
                text = stringResource(if (isRunning) R.string.stopwatch_action_stop else R.string.stopwatch_action_start),
                fontSize = if (compact) 17.sp else 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (hasElapsed || isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasElapsed) {
                    Surface(
                        onClick = onReset,
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF272732),
                        border = BorderStroke(1.dp, Color(0xFF3A3A48)),
                        modifier = Modifier
                            .weight(1f)
                            .height(secondaryHeight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.stopwatch_action_reset),
                                color = Color.White,
                                fontSize = if (compact) 14.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (isRunning) {
                    Surface(
                        onClick = onLap,
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF21343C),
                        border = BorderStroke(1.dp, Color(0xFF5DAC81).copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(secondaryHeight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.stopwatch_action_lap),
                                color = Color(0xFF8BE0B2),
                                fontSize = if (compact) 14.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopwatchLapsCard(
    laps: List<StopwatchLap>,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1A1A22),
        border = BorderStroke(1.dp, Color(0xFF2C2C38)),
        modifier = modifier
    ) {
        if (laps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.stopwatch_laps_empty),
                    color = Color(0xFF848494),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF22222C))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.stopwatch_lap_header_index),
                        color = Color(0xFF9A9AA8),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(44.dp)
                    )
                    Text(
                        text = stringResource(R.string.stopwatch_lap_header_split),
                        color = Color(0xFF9A9AA8),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.stopwatch_lap_header_total),
                        color = Color(0xFF9A9AA8),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(items = laps, key = { it.lapNumber }) { lap ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${lap.lapNumber}",
                                color = Color(0xFF81C7D4),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(44.dp)
                            )
                            Text(
                                text = "+${formatStopwatchMillis(lap.lapDurationMillis)}",
                                color = Color(0xFF5DAC81),
                                fontSize = 13.5.sp,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = formatStopwatchMillis(lap.totalElapsedMillis),
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(
                            color = Color(0xFF282834),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

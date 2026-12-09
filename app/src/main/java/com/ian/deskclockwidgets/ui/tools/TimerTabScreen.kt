package com.ian.deskclockwidgets.ui.tools

import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.TimerItem
import com.ian.deskclockwidgets.data.formatTimerMillis
import com.ian.deskclockwidgets.data.parseTimerDigitsToMillis
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TimerPresetMinutes = listOf(1, 3, 5, 10, 15, 30)

@Composable
fun TimerTabScreen(
    repository: ClockToolsRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val timers by repository.timersFlow.collectAsState(initial = emptyList())
    var isCreatingNew by remember { mutableStateOf(false) }
    var rawDigits by remember { mutableStateOf("") }
    var draftLabel by remember { mutableStateOf("") }
    var renamingTimer by remember { mutableStateOf<TimerItem?>(null) }

    var nowElapsedRealtime by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var hasNotifPermission by remember {
        mutableStateOf(ToolNotificationManager.hasNotificationPermission(context))
    }
    var promptedNotifOnce by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = ToolNotificationManager.hasNotificationPermission(context)
                nowElapsedRealtime = SystemClock.elapsedRealtime()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || ToolNotificationManager.hasNotificationPermission(context)
        if (hasNotifPermission && timers.isNotEmpty()) {
            ToolNotificationManager.syncTimerNotifications(context, timers)
        }
    }

    val hasRunningTimer = timers.any { it.isRunning }

    // 僅在有倒數計時器運作且畫面位於前景時更新進度環與秒數；同時在前景到點時即時備援觸發響鈴
    LaunchedEffect(hasRunningTimer, timers) {
        nowElapsedRealtime = SystemClock.elapsedRealtime()
        while (timers.any { it.isRunning }) {
            val now = SystemClock.elapsedRealtime()
            nowElapsedRealtime = now
            val expiredIds = timers
                .filter { it.isRunning && !it.isRinging && it.currentRemainingMillis(now) <= 0L }
                .map { it.id }
            if (expiredIds.isNotEmpty()) {
                expiredIds.forEach { id ->
                    repository.markTimerRinging(id)
                }
                break
            }
            delay(100L)
        }
    }

    val maybeRequestNotifPermission: () -> Unit = {
        if (!hasNotifPermission && !promptedNotifOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            promptedNotifOnce = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val showCreator = timers.isEmpty() || isCreatingNew

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (!hasNotifPermission) {
            TimerPermissionBanner(
                onAllowClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !promptedNotifOnce) {
                        promptedNotifOnce = true
                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        ToolNotificationManager.openNotificationSettings(context)
                    }
                },
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        if (showCreator) {
            TimerCreatorView(
                rawDigits = rawDigits,
                draftLabel = draftLabel,
                canCancel = timers.isNotEmpty(),
                onDigitsChange = { rawDigits = it },
                onLabelChange = { draftLabel = it },
                onStartTimer = { durationMs, label ->
                    maybeRequestNotifPermission()
                    scope.launch {
                        repository.createTimer(durationMillis = durationMs, label = label, autoStart = true)
                    }
                    rawDigits = ""
                    draftLabel = ""
                    isCreatingNew = false
                },
                onCancel = {
                    rawDigits = ""
                    draftLabel = ""
                    isCreatingNew = false
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            TimerListView(
                timers = timers,
                nowElapsedRealtime = nowElapsedRealtime,
                onAddNew = {
                    rawDigits = ""
                    draftLabel = ""
                    isCreatingNew = true
                },
                onToggle = { id ->
                    maybeRequestNotifPermission()
                    scope.launch { repository.toggleTimer(id) }
                },
                onStopRinging = { id ->
                    scope.launch { repository.stopRingingTimer(id) }
                },
                onAddOneMinute = { id ->
                    maybeRequestNotifPermission()
                    scope.launch { repository.addOneMinuteToTimer(id) }
                },
                onReset = { id ->
                    scope.launch { repository.resetTimer(id) }
                },
                onDelete = { id ->
                    scope.launch { repository.deleteTimer(id) }
                },
                onEditLabel = { item -> renamingTimer = item },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    renamingTimer?.let { editing ->
        TimerRenameDialog(
            initialLabel = editing.label,
            onConfirm = { newLabel ->
                scope.launch { repository.updateTimerLabel(editing.id, newLabel) }
                renamingTimer = null
            },
            onDismiss = { renamingTimer = null }
        )
    }
}

@Composable
private fun TimerPermissionBanner(
    onAllowClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1F2A32),
        border = BorderStroke(1.dp, Color(0xFF5DAC81).copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.timer_notif_perm_hint),
                color = Color(0xFFD8E6EB),
                fontSize = 12.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            )
            Surface(
                onClick = onAllowClick,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF5DAC81)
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
private fun TimerCreatorView(
    rawDigits: String,
    draftLabel: String,
    canCancel: Boolean,
    onDigitsChange: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onStartTimer: (Long, String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val durationMs = parseTimerDigitsToMillis(rawDigits)
    val canStart = durationMs > 0L

    fun appendDigits(addition: String) {
        val cleaned = (rawDigits + addition).trimStart('0').take(6)
        onDigitsChange(cleaned)
    }

    fun backspace() {
        if (rawDigits.isNotEmpty()) {
            onDigitsChange(rawDigits.dropLast(1))
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val isWideLandscape = maxWidth >= 520.dp && maxWidth > maxHeight
        val isCompactHeight = maxHeight < 290.dp

        if (isWideLandscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TimerDigitsReadout(rawDigits = rawDigits, compact = isCompactHeight)
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))
                    TimerPresetChipsRow(
                        onPresetMinutes = { mins ->
                            onStartTimer(mins * 60_000L, draftLabel)
                        }
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 12.dp))
                    TimerLabelField(
                        value = draftLabel,
                        onValueChange = onLabelChange,
                        modifier = Modifier.fillMaxWidth(0.94f)
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(0.94f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (canCancel) {
                            Surface(
                                onClick = onCancel,
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFF272732),
                                border = BorderStroke(1.dp, Color(0xFF3A3A48)),
                                modifier = Modifier
                                    .weight(0.75f)
                                    .height(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(android.R.string.cancel),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { onStartTimer(durationMs, draftLabel) },
                            enabled = canStart,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF5DAC81),
                                contentColor = Color(0xFF041E49),
                                disabledContainerColor = Color(0xFF282C32),
                                disabledContentColor = Color(0xFF707480)
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(46.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.timer_action_start),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                TimerKeypadGrid(
                    compact = isCompactHeight,
                    onDigit = ::appendDigits,
                    onBackspace = ::backspace,
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                TimerDigitsReadout(rawDigits = rawDigits, compact = false)
                TimerPresetChipsRow(
                    onPresetMinutes = { mins ->
                        onStartTimer(mins * 60_000L, draftLabel)
                    }
                )
                TimerLabelField(
                    value = draftLabel,
                    onValueChange = onLabelChange,
                    modifier = Modifier.fillMaxWidth(0.94f)
                )
                TimerKeypadGrid(
                    compact = false,
                    onDigit = ::appendDigits,
                    onBackspace = ::backspace,
                    modifier = Modifier.fillMaxWidth(0.94f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canCancel) {
                        Surface(
                            onClick = onCancel,
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF272732),
                            border = BorderStroke(1.dp, Color(0xFF3A3A48)),
                            modifier = Modifier
                                .weight(0.75f)
                                .height(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(android.R.string.cancel),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { onStartTimer(durationMs, draftLabel) },
                        enabled = canStart,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF5DAC81),
                            contentColor = Color(0xFF041E49),
                            disabledContainerColor = Color(0xFF282C32),
                            disabledContentColor = Color(0xFF707480)
                        ),
                        modifier = Modifier
                            .weight(1.25f)
                            .height(52.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.timer_action_start),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerDigitsReadout(
    rawDigits: String,
    compact: Boolean
) {
    val padded = rawDigits.filter { it.isDigit() }.takeLast(6).padStart(6, '0')
    val activeCount = rawDigits.filter { it.isDigit() }.length.coerceAtMost(6)
    val hStr = padded.substring(0, 2)
    val mStr = padded.substring(2, 4)
    val sStr = padded.substring(4, 6)

    val digitSize = if (compact) 34.sp else 44.sp
    val unitSize = if (compact) 15.sp else 18.sp

    val activeColor = Color(0xFF81C7D4)
    val inactiveColor = Color(0xFF585866)
    val unitColor = Color(0xFF9A9AA8)

    val annotated = buildAnnotatedString {
        fun appendPair(str: String, startIndex: Int, unit: String) {
            str.forEachIndexed { offset, ch ->
                val globalPos = startIndex + offset // 0..5
                val isActive = globalPos >= (6 - activeCount)
                withStyle(
                    SpanStyle(
                        color = if (isActive) activeColor else inactiveColor,
                        fontSize = digitSize,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                ) {
                    append(ch)
                }
            }
            withStyle(
                SpanStyle(
                    color = unitColor,
                    fontSize = unitSize,
                    fontWeight = FontWeight.Medium
                )
            ) {
                append("$unit ")
            }
        }
        appendPair(hStr, 0, "h")
        appendPair(mStr, 2, "m")
        appendPair(sStr, 4, "s")
    }

    Text(
        text = annotated,
        maxLines = 1
    )
}

@Composable
private fun TimerPresetChipsRow(
    onPresetMinutes: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TimerPresetMinutes.forEach { mins ->
            Surface(
                onClick = { onPresetMinutes(mins) },
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF202A2E),
                border = BorderStroke(1.dp, Color(0xFF5DAC81).copy(alpha = 0.45f))
            ) {
                Text(
                    text = stringResource(R.string.timer_preset_min, mins),
                    color = Color(0xFF9BE4BE),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun TimerLabelField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 24) onValueChange(it) },
        singleLine = true,
        placeholder = {
            Text(
                text = stringResource(R.string.timer_label_placeholder),
                color = Color(0xFF7B7B8A),
                fontSize = 13.sp
            )
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color(0xFF81C7D4),
            unfocusedBorderColor = Color(0xFF343442),
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Color(0xFF81C7D4),
            focusedContainerColor = Color(0xFF1C1C24),
            unfocusedContainerColor = Color(0xFF1C1C24)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    )
}

@Composable
private fun TimerKeypadGrid(
    compact: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("00", "0", "⌫")
    )
    val keyHeight = if (compact) 42.dp else 54.dp

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
            ) {
                rowKeys.forEach { key ->
                    val isBack = key == "⌫"
                    Surface(
                        onClick = {
                            if (isBack) onBackspace() else onDigit(key)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isBack) Color(0xFF2B242B) else Color(0xFF21212B),
                        border = BorderStroke(
                            1.dp,
                            if (isBack) Color(0xFFF26D7D).copy(alpha = 0.45f) else Color(0xFF323240)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = key,
                                color = if (isBack) Color(0xFFF26D7D) else Color.White,
                                fontSize = if (compact) 17.sp else 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerListView(
    timers: List<TimerItem>,
    nowElapsedRealtime: Long,
    onAddNew: () -> Unit,
    onToggle: (String) -> Unit,
    onStopRinging: (String) -> Unit,
    onAddOneMinute: (String) -> Unit,
    onReset: (String) -> Unit,
    onDelete: (String) -> Unit,
    onEditLabel: (TimerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.timer_active_count, timers.size),
                color = Color(0xFFA0A0B0),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Surface(
                onClick = onAddNew,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF5DAC81)
            ) {
                Text(
                    text = "+ ${stringResource(R.string.timer_action_add_new)}",
                    color = Color(0xFF041E49),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(items = timers, key = { it.id }) { timer ->
                TimerCard(
                    timer = timer,
                    nowElapsedRealtime = nowElapsedRealtime,
                    onToggle = { onToggle(timer.id) },
                    onStopRinging = { onStopRinging(timer.id) },
                    onAddOneMinute = { onAddOneMinute(timer.id) },
                    onReset = { onReset(timer.id) },
                    onDelete = { onDelete(timer.id) },
                    onEditLabel = { onEditLabel(timer) }
                )
            }
        }
    }
}

@Composable
private fun TimerCard(
    timer: TimerItem,
    nowElapsedRealtime: Long,
    onToggle: () -> Unit,
    onStopRinging: () -> Unit,
    onAddOneMinute: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onEditLabel: () -> Unit
) {
    val remMs = timer.currentRemainingMillis(nowElapsedRealtime)
    val progress = timer.progressFraction(nowElapsedRealtime)
    val formattedTime = if (timer.isRinging) "00:00" else formatTimerMillis(remMs)
    val accentColor = when {
        timer.isRinging -> Color(0xFFF26D7D)
        timer.isRunning -> Color(0xFF5DAC81)
        else -> Color(0xFF81C7D4)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (timer.isRinging) Color(0xFF2C191F) else Color(0xFF1D1D26),
        border = BorderStroke(
            width = if (timer.isRinging) 1.5.dp else 1.dp,
            color = if (timer.isRinging) Color(0xFFF26D7D) else Color(0xFF2E2E3C)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 左側：圓形進度環＋倒數時間
            TimerProgressRing(
                progress = progress,
                accentColor = accentColor,
                timeText = formattedTime,
                isRinging = timer.isRinging,
                ringSize = 104.dp
            )

            // 右側：名稱＋狀態＋操作按鈕列
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEditLabel)
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                    ) {
                        Text(
                            text = timer.label.ifBlank { stringResource(R.string.timer_default_label) },
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val statusText = when {
                            timer.isRinging -> stringResource(R.string.timer_ringing_title)
                            timer.isRunning -> stringResource(R.string.timer_notif_running)
                            remMs < timer.initialDurationMillis -> stringResource(R.string.timer_notif_paused)
                            else -> formatTimerMillis(timer.initialDurationMillis)
                        }
                        Text(
                            text = statusText,
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Surface(
                        onClick = onDelete,
                        shape = CircleShape,
                        color = Color(0xFF282834),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "✕",
                                color = Color(0xFFA0A0B2),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 操作按鈕列：開始／暫停（或停止響鈴）、+1:00、重設
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (timer.isRinging) {
                        Button(
                            onClick = onStopRinging,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF26D7D),
                                contentColor = Color(0xFF28050A)
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(40.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.timer_action_stop),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = onToggle,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (timer.isRunning) Color(0xFFF26D7D) else Color(0xFF81C7D4),
                                contentColor = if (timer.isRunning) Color(0xFF28050A) else Color(0xFF041E49)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(40.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (timer.isRunning) R.string.timer_action_pause else R.string.timer_action_start
                                ),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        onClick = onAddOneMinute,
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF20342D),
                        border = BorderStroke(1.dp, Color(0xFF5DAC81).copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(0.95f)
                            .height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "+1:00",
                                color = Color(0xFF8BE0B2),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    if (!timer.isRinging && (timer.isRunning || remMs != timer.initialDurationMillis)) {
                        Surface(
                            onClick = onReset,
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF272732),
                            border = BorderStroke(1.dp, Color(0xFF3A3A48)),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.timer_action_reset),
                                    color = Color(0xFFD4D4E0),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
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
private fun TimerProgressRing(
    progress: Float,
    accentColor: Color,
    timeText: String,
    isRinging: Boolean,
    ringSize: Dp
) {
    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // 底環
            drawArc(
                color = Color(0xFF2D2D3A),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // 剩餘進度環
            val sweep = if (isRinging) 360f else (progress.coerceIn(0f, 1f) * 360f)
            if (sweep > 0.5f) {
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Text(
            text = timeText,
            color = if (isRinging) Color(0xFFF26D7D) else Color.White,
            fontSize = if (timeText.length > 5) 16.sp else 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun TimerRenameDialog(
    initialLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialLabel) { mutableStateOf(initialLabel) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1F1F28),
        title = {
            Text(
                text = stringResource(R.string.timer_rename_title),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            TimerLabelField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text(
                    text = stringResource(android.R.string.ok),
                    color = Color(0xFF81C7D4),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(android.R.string.cancel),
                    color = Color(0xFFA0A0B0)
                )
            }
        }
    )
}

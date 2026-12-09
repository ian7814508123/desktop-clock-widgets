package com.ian.deskclockwidgets.ui.tools

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.AlarmItem
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.ClockToolsSettings
import com.ian.deskclockwidgets.data.RINGTONE_URI_SILENT
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

private val OrderedWeekdays = listOf(
    Calendar.SUNDAY,
    Calendar.MONDAY,
    Calendar.TUESDAY,
    Calendar.WEDNESDAY,
    Calendar.THURSDAY,
    Calendar.FRIDAY,
    Calendar.SATURDAY
)

@Composable
fun AlarmTabScreen(
    repository: ClockToolsRepository,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val alarms by repository.alarmsFlow.collectAsState(initial = emptyList())
    val settings by repository.settingsFlow.collectAsState(initial = ClockToolsSettings())

    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
    var isNewAlarmDraft by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(ToolNotificationManager.hasNotificationPermission(context))
    }
    var promptedNotifOnce by remember { mutableStateOf(false) }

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
    }

    val maybeRequestNotifPermission: () -> Unit = {
        if (!hasNotifPermission && !promptedNotifOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            promptedNotifOnce = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!hasNotifPermission) {
                AlarmPermissionBanner(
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

            if (alarms.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF26D7D).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_tool_alarm),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(Color(0xFFF26D7D)),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.alarm_empty_title),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.alarm_empty_desc),
                            color = Color(0xFF9898A8),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 72.dp)
                ) {
                    items(items = alarms, key = { it.id }) { alarm ->
                        AlarmListCard(
                            alarm = alarm,
                            onClick = {
                                isNewAlarmDraft = false
                                editingAlarm = alarm
                            },
                            onToggle = { enabled ->
                                if (enabled) maybeRequestNotifPermission()
                                scope.launch { repository.toggleAlarmEnabled(alarm.id, enabled) }
                            },
                            onDismissRinging = {
                                scope.launch { repository.dismissRingingAlarm(alarm.id) }
                            },
                            onSnoozeRinging = {
                                scope.launch { repository.snoozeRingingAlarm(alarm.id) }
                            }
                        )
                    }
                }
            }
        }

        // 右下角浮動 + 新增按鈕（對齊設計草圖 Google Clock 風格）
        Surface(
            onClick = {
                val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
                isNewAlarmDraft = true
                editingAlarm = AlarmItem(
                    id = UUID.randomUUID().toString(),
                    hour = cal.get(Calendar.HOUR_OF_DAY),
                    minute = cal.get(Calendar.MINUTE),
                    enabled = true,
                    repeatDays = emptySet(),
                    label = "",
                    ringtoneUri = settings.defaultAlarmRingtoneUri,
                    ringtoneTitle = "",
                    vibrate = settings.vibrateEnabled
                )
            },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF81C7D4),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 6.dp)
                .size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "+",
                    color = Color(0xFF041E49),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    editingAlarm?.let { draft ->
        AlarmEditorDialog(
            initialAlarm = draft,
            isNew = isNewAlarmDraft,
            onSave = { saved ->
                if (saved.enabled) maybeRequestNotifPermission()
                scope.launch { repository.upsertAlarm(saved) }
                editingAlarm = null
            },
            onDelete = { id ->
                scope.launch { repository.deleteAlarm(id) }
                editingAlarm = null
            },
            onSkipNext = { id ->
                scope.launch { repository.skipNextAlarmOccurrence(id) }
                editingAlarm = null
            },
            onDismiss = { editingAlarm = null }
        )
    }
}

@Composable
private fun AlarmPermissionBanner(
    onAllowClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF281E24),
        border = BorderStroke(1.dp, Color(0xFFF26D7D).copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.alarm_notif_perm_hint),
                color = Color(0xFFEED8DC),
                fontSize = 12.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            )
            Surface(
                onClick = onAllowClick,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFF26D7D)
            ) {
                Text(
                    text = stringResource(R.string.stopwatch_notif_perm_allow),
                    color = Color(0xFF28050A),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun AlarmListCard(
    alarm: AlarmItem,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDismissRinging: () -> Unit,
    onSnoozeRinging: () -> Unit
) {
    val now = System.currentTimeMillis()
    val repeatSummary = buildAlarmRepeatSummary(alarm.repeatDays)
    val isPaused = alarm.isPaused(now)
    val isSnoozed = alarm.isSnoozed(now)

    val cardColor = when {
        alarm.isRinging -> Color(0xFF2C191F)
        alarm.enabled -> Color(0xFF1E1E28)
        else -> Color(0xFF181820)
    }
    val borderColor = when {
        alarm.isRinging -> Color(0xFFF26D7D)
        alarm.enabled -> Color(0xFF343446)
        else -> Color(0xFF262632)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = cardColor,
        border = BorderStroke(if (alarm.isRinging) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = repeatSummary,
                        color = if (alarm.enabled) Color(0xFF81C7D4) else Color(0xFF7A7A8A),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (alarm.label.isNotBlank()) {
                        Text(
                            text = "· ${alarm.label}",
                            color = if (alarm.enabled) Color(0xFFD0D0DC) else Color(0xFF70707E),
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isSnoozed) {
                    val snzTime = SimpleDateFormat("HH:mm", Locale.US).format(Date(alarm.snoozeUntilMillis))
                    StatusPillBadge(
                        text = stringResource(R.string.alarm_badge_snoozed, snzTime),
                        color = Color(0xFFFFD166)
                    )
                } else if (isPaused) {
                    val dateStr = SimpleDateFormat("M/d", Locale.getDefault()).format(Date(alarm.skipUntilMillis))
                    StatusPillBadge(
                        text = stringResource(R.string.alarm_badge_paused_until, dateStr),
                        color = Color(0xFF9EA8B0)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = alarm.formattedTime(),
                    color = if (alarm.enabled) Color.White else Color(0xFF7A7A88),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-1).sp
                )

                if (alarm.isRinging) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = onSnoozeRinging,
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF20303A),
                            border = BorderStroke(1.dp, Color(0xFF81C7D4))
                        ) {
                            Text(
                                text = stringResource(R.string.alarm_action_snooze),
                                color = Color(0xFF81C7D4),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                        Surface(
                            onClick = onDismissRinging,
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFF26D7D)
                        ) {
                            Text(
                                text = stringResource(R.string.alarm_action_dismiss),
                                color = Color(0xFF28050A),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                } else {
                    Switch(
                        checked = alarm.enabled,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF041E49),
                            checkedTrackColor = Color(0xFF81C7D4),
                            uncheckedThumbColor = Color(0xFF8A8A9A),
                            uncheckedTrackColor = Color(0xFF2A2A34)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPillBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AlarmEditorDialog(
    initialAlarm: AlarmItem,
    isNew: Boolean,
    onSave: (AlarmItem) -> Unit,
    onDelete: (String) -> Unit,
    onSkipNext: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var hour by remember(initialAlarm.id) { mutableIntStateOf(initialAlarm.hour) }
    var minute by remember(initialAlarm.id) { mutableIntStateOf(initialAlarm.minute) }
    var enabled by remember(initialAlarm.id) { mutableStateOf(initialAlarm.enabled) }
    var repeatDays by remember(initialAlarm.id) { mutableStateOf(initialAlarm.repeatDays) }
    var label by remember(initialAlarm.id) { mutableStateOf(initialAlarm.label) }
    var ringtoneUri by remember(initialAlarm.id) { mutableStateOf(initialAlarm.ringtoneUri) }
    var ringtoneTitle by remember(initialAlarm.id) {
        mutableStateOf(
            initialAlarm.ringtoneTitle.ifBlank {
                resolveRingtoneDisplayTitle(context, initialAlarm.ringtoneUri)
            }
        )
    }
    var vibrate by remember(initialAlarm.id) { mutableStateOf(initialAlarm.vibrate) }
    var skipUntilMillis by remember(initialAlarm.id) { mutableLongStateOf(initialAlarm.skipUntilMillis) }
    var showTimePicker by remember { mutableStateOf(isNew) }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri == null) {
                ringtoneUri = RINGTONE_URI_SILENT
                ringtoneTitle = context.getString(R.string.alarm_ringtone_silent)
            } else {
                ringtoneUri = pickedUri.toString()
                ringtoneTitle = resolveRingtoneDisplayTitle(context, ringtoneUri)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .padding(vertical = 18.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1A1A22),
            border = BorderStroke(1.dp, Color(0xFF323240))
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 頂部時間點擊區（開啟 M3 TimePicker）＋ 啟用開關
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { showTimePicker = true },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF23232E),
                        border = BorderStroke(1.dp, Color(0xFF81C7D4).copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:%02d", hour, minute),
                                color = Color.White,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = stringResource(R.string.alarm_tap_change_time),
                                color = Color(0xFF81C7D4),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF041E49),
                            checkedTrackColor = Color(0xFF81C7D4)
                        )
                    )
                }

                // 重複星期多選圓形按鈕（日 一 二 三 四 五 六）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = buildAlarmRepeatSummary(repeatDays),
                        color = Color(0xFFA0A0B0),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OrderedWeekdays.forEach { dow ->
                            val selected = dow in repeatDays
                            Surface(
                                onClick = {
                                    repeatDays = if (selected) repeatDays - dow else repeatDays + dow
                                },
                                shape = CircleShape,
                                color = if (selected) Color(0xFF81C7D4) else Color(0xFF262632),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) Color(0xFF81C7D4) else Color(0xFF3A3A4A)
                                ),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = weekdayShortLabel(dow),
                                        color = if (selected) Color(0xFF041E49) else Color(0xFFD0D0DC),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 暫停鬧鐘／跳過下一次（僅對已存在且啟用中鬧鐘提供快捷暫停選項）
                if (!isNew && enabled) {
                    val now = System.currentTimeMillis()
                    val currentlyPaused = skipUntilMillis > now
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.alarm_pause_section_title),
                            color = Color(0xFFA0A0B0),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (currentlyPaused) {
                                Surface(
                                    onClick = { skipUntilMillis = 0L },
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF20342D),
                                    border = BorderStroke(1.dp, Color(0xFF5DAC81))
                                ) {
                                    Text(
                                        text = stringResource(R.string.alarm_pause_resume),
                                        color = Color(0xFF8BE0B2),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    onClick = { onSkipNext(initialAlarm.id) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF252532),
                                    border = BorderStroke(1.dp, Color(0xFF3E3E50))
                                ) {
                                    Text(
                                        text = stringResource(R.string.alarm_pause_skip_next),
                                        color = Color(0xFFD6D6E4),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            listOf(1, 3, 7).forEach { days ->
                                Surface(
                                    onClick = {
                                        val cal = Calendar.getInstance().apply {
                                            add(Calendar.DAY_OF_YEAR, days)
                                            set(Calendar.HOUR_OF_DAY, 23)
                                            set(Calendar.MINUTE, 59)
                                            set(Calendar.SECOND, 59)
                                        }
                                        skipUntilMillis = cal.timeInMillis
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF252532),
                                    border = BorderStroke(1.dp, Color(0xFF3E3E50))
                                ) {
                                    Text(
                                        text = stringResource(R.string.alarm_pause_days, days),
                                        color = Color(0xFFD6D6E4),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 鬧鐘名稱
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 28) label = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.alarm_label_field)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF81C7D4),
                        unfocusedBorderColor = Color(0xFF343442),
                        focusedLabelColor = Color(0xFF81C7D4),
                        unfocusedLabelColor = Color(0xFF9090A0),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color(0xFF81C7D4),
                        focusedContainerColor = Color(0xFF21212B),
                        unfocusedContainerColor = Color(0xFF21212B)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // 鈴聲選擇（系統 RingtoneManager，含靜音選項）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF22222C))
                        .clickable {
                            val existingUri = when {
                                ringtoneUri == RINGTONE_URI_SILENT -> null
                                ringtoneUri.isNotBlank() -> runCatching { Uri.parse(ringtoneUri) }.getOrNull()
                                else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            }
                            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.alarm_ringtone_title))
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                            }
                            runCatching { ringtonePickerLauncher.launch(pickerIntent) }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.alarm_ringtone_title),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = ringtoneTitle.ifBlank { stringResource(R.string.alarm_ringtone_default) },
                        color = Color(0xFF81C7D4),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }

                // 震動開關
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF22222C))
                        .clickable { vibrate = !vibrate }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.alarm_vibrate_title),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = vibrate,
                        onCheckedChange = { vibrate = it }
                    )
                }

                // 底部操作列：刪除（左）＋ 取消／儲存（右）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isNew) {
                        TextButton(onClick = { onDelete(initialAlarm.id) }) {
                            Text(
                                text = stringResource(R.string.alarm_action_delete),
                                color = Color(0xFFF26D7D),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = stringResource(android.R.string.cancel),
                                color = Color(0xFFA4A4B4),
                                fontSize = 14.sp
                            )
                        }
                        Button(
                            onClick = {
                                onSave(
                                    initialAlarm.copy(
                                        hour = hour,
                                        minute = minute,
                                        enabled = enabled,
                                        repeatDays = repeatDays,
                                        label = label.trim(),
                                        ringtoneUri = ringtoneUri,
                                        ringtoneTitle = ringtoneTitle,
                                        vibrate = vibrate,
                                        skipUntilMillis = skipUntilMillis,
                                        snoozeUntilMillis = 0L,
                                        isRinging = false
                                    )
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF81C7D4),
                                contentColor = Color(0xFF041E49)
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.alarm_action_save),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        Material3AlarmTimePickerDialog(
            initialHour = hour,
            initialMinute = minute,
            onConfirm = { h, m ->
                hour = h
                minute = m
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Material3AlarmTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )
    var useKeyboardInput by remember { mutableStateOf(false) }

    val pickerColors = TimePickerDefaults.colors(
        clockDialColor = Color(0xFF252532),
        selectorColor = Color(0xFF81C7D4),
        containerColor = Color(0xFF1A1A22),
        timeSelectorSelectedContainerColor = Color(0xFF253C46),
        timeSelectorUnselectedContainerColor = Color(0xFF252532),
        timeSelectorSelectedContentColor = Color(0xFF81C7D4),
        timeSelectorUnselectedContentColor = Color.White,
        clockDialSelectedContentColor = Color(0xFF041E49),
        clockDialUnselectedContentColor = Color(0xFFD8D8E4)
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1A1A22),
            border = BorderStroke(1.dp, Color(0xFF343444)),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.alarm_time_picker_title),
                    color = Color(0xFFB4B4C4),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth()
                )

                if (useKeyboardInput) {
                    TimeInput(state = state, colors = pickerColors)
                } else {
                    TimePicker(state = state, colors = pickerColors)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { useKeyboardInput = !useKeyboardInput },
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF262632),
                        border = BorderStroke(1.dp, Color(0xFF3A3A4A))
                    ) {
                        Text(
                            text = stringResource(
                                if (useKeyboardInput) R.string.alarm_picker_mode_dial else R.string.alarm_picker_mode_keyboard
                            ),
                            color = Color(0xFF81C7D4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = stringResource(android.R.string.cancel),
                                color = Color(0xFFA0A0B0)
                            )
                        }
                        Button(
                            onClick = { onConfirm(state.hour, state.minute) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF81C7D4),
                                contentColor = Color(0xFF041E49)
                            )
                        ) {
                            Text(
                                text = stringResource(android.R.string.ok),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun weekdayShortLabelRes(calendarDayOfWeek: Int): Int? {
    return when (calendarDayOfWeek) {
        Calendar.SUNDAY -> R.string.weekday_short_sun
        Calendar.MONDAY -> R.string.weekday_short_mon
        Calendar.TUESDAY -> R.string.weekday_short_tue
        Calendar.WEDNESDAY -> R.string.weekday_short_wed
        Calendar.THURSDAY -> R.string.weekday_short_thu
        Calendar.FRIDAY -> R.string.weekday_short_fri
        Calendar.SATURDAY -> R.string.weekday_short_sat
        else -> null
    }
}

@Composable
private fun weekdayShortLabel(calendarDayOfWeek: Int): String {
    val resId = weekdayShortLabelRes(calendarDayOfWeek) ?: return ""
    return stringResource(resId)
}

@Composable
private fun buildAlarmRepeatSummary(repeatDays: Set<Int>): String {
    val context = LocalContext.current
    val weekdays = setOf(
        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY
    )
    val weekend = setOf(Calendar.SATURDAY, Calendar.SUNDAY)
    return when {
        repeatDays.isEmpty() -> stringResource(R.string.alarm_repeat_once)
        repeatDays.size == 7 -> stringResource(R.string.alarm_repeat_daily)
        repeatDays == weekdays -> stringResource(R.string.alarm_repeat_weekdays)
        repeatDays == weekend -> stringResource(R.string.alarm_repeat_weekend)
        else -> OrderedWeekdays
            .filter { it in repeatDays }
            .mapNotNull { dow -> weekdayShortLabelRes(dow)?.let { context.getString(it) } }
            .joinToString(" ")
    }
}

fun resolveRingtoneDisplayTitle(context: android.content.Context, uriStr: String): String {
    if (uriStr == RINGTONE_URI_SILENT) {
        return context.getString(R.string.alarm_ringtone_silent)
    }
    if (uriStr.isBlank()) {
        return context.getString(R.string.alarm_ringtone_default)
    }
    return try {
        val uri = Uri.parse(uriStr)
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.alarm_ringtone_default)
    } catch (_: Exception) {
        context.getString(R.string.alarm_ringtone_default)
    }
}

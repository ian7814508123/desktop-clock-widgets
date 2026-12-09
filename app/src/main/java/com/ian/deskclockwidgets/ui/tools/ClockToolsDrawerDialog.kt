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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.ActiveToolKind
import com.ian.deskclockwidgets.data.ActiveToolsSummary
import com.ian.deskclockwidgets.data.ClockToolTab
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.ClockToolsSettings
import com.ian.deskclockwidgets.data.RINGTONE_URI_SILENT
import com.ian.deskclockwidgets.tools.ToolNotificationManager
import kotlinx.coroutines.launch

/**
 * 漢堡選單 4 分頁主容器（鬧鐘｜計時器｜碼錶｜設定），沿用本專案深色極簡品牌視覺。
 */
@Composable
fun ClockToolsDrawerDialog(
    selectedTab: ClockToolTab,
    onSelectTab: (ClockToolTab) -> Unit,
    onDismiss: () -> Unit,
    settingsTabContent: @Composable (ClockToolsRepository) -> Unit
) {
    val context = LocalContext.current
    val repository = remember(context) { ClockToolsRepository(context) }
    val activeSummary by repository.activeToolsSummaryFlow.collectAsState(initial = ActiveToolsSummary())
    val activeKinds = remember(activeSummary) { activeSummary.entries.map { it.kind }.toSet() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF15151B),
            border = BorderStroke(1.dp, Color(0xFF2B2B36))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 頂部膠囊分段導覽列（對齊設計草圖：[ 鬧鐘 | 計時器 | 碼錶 | 設定 ] + 關閉鈕）
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF1E1E28),
                        border = BorderStroke(1.dp, Color(0xFF323242)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ClockToolTab.entries.forEach { tab ->
                                val isSelected = tab == selectedTab
                                val hasActiveDot = when (tab) {
                                    ClockToolTab.ALARM -> ActiveToolKind.ALARM in activeKinds
                                    ClockToolTab.TIMER -> ActiveToolKind.TIMER in activeKinds
                                    ClockToolTab.STOPWATCH -> ActiveToolKind.STOPWATCH in activeKinds
                                    ClockToolTab.SETTINGS -> false
                                }
                                val dotColor = when (tab) {
                                    ClockToolTab.ALARM -> Color(ActiveToolKind.ALARM.semanticColorArgb)
                                    ClockToolTab.TIMER -> Color(ActiveToolKind.TIMER.semanticColorArgb)
                                    ClockToolTab.STOPWATCH -> Color(ActiveToolKind.STOPWATCH.semanticColorArgb)
                                    ClockToolTab.SETTINGS -> Color.Transparent
                                }
                                val tabLabel = when (tab) {
                                    ClockToolTab.ALARM -> stringResource(R.string.tool_tab_alarm)
                                    ClockToolTab.TIMER -> stringResource(R.string.tool_tab_timer)
                                    ClockToolTab.STOPWATCH -> stringResource(R.string.tool_tab_stopwatch)
                                    ClockToolTab.SETTINGS -> stringResource(R.string.tool_tab_settings)
                                }

                                Surface(
                                    onClick = { onSelectTab(tab) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isSelected) Color(0xFF81C7D4) else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tabLabel,
                                            color = if (isSelected) Color(0xFF041E49) else Color(0xFFC4C4D2),
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hasActiveDot) {
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color(0xFF041E49) else dotColor)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = Color(0xFF252530),
                        border = BorderStroke(1.dp, Color(0xFF383846)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "✕",
                                color = Color(0xFFD0D0DC),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFF262632))
                )

                // 分頁主體區
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedTab) {
                        ClockToolTab.ALARM -> {
                            AlarmTabScreen(repository = repository)
                        }
                        ClockToolTab.TIMER -> {
                            TimerTabScreen(repository = repository)
                        }
                        ClockToolTab.STOPWATCH -> {
                            StopwatchTabScreen(repository = repository)
                        }
                        ClockToolTab.SETTINGS -> {
                            settingsTabContent(repository)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 設定分頁中的「鬧鐘、通知與聲音」區塊（權限狀態檢查＋一鍵前往設定＋鈴聲／貪睡／漸強音量／震動預設）。
 */
@Composable
fun ToolsPermissionsAndSoundSection(
    repository: ClockToolsRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by repository.settingsFlow.collectAsState(initial = ClockToolsSettings())

    var hasNotifPerm by remember { mutableStateOf(ToolNotificationManager.hasNotificationPermission(context)) }
    var hasExactAlarm by remember { mutableStateOf(ToolNotificationManager.canScheduleExactAlarms(context)) }
    var hasFullScreen by remember { mutableStateOf(ToolNotificationManager.canUseFullScreenIntent(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = ToolNotificationManager.hasNotificationPermission(context)
                hasExactAlarm = ToolNotificationManager.canScheduleExactAlarms(context)
                hasFullScreen = ToolNotificationManager.canUseFullScreenIntent(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || ToolNotificationManager.hasNotificationPermission(context)
    }

    var pickingAlarmDefaultRingtone by remember { mutableStateOf(true) }
    val defaultRingtoneLauncher = rememberLauncherForActivityResult(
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
            val nextUri = pickedUri?.toString() ?: RINGTONE_URI_SILENT
            scope.launch {
                repository.updateSettings { current ->
                    if (pickingAlarmDefaultRingtone) {
                        current.copy(defaultAlarmRingtoneUri = nextUri)
                    } else {
                        current.copy(defaultTimerRingtoneUri = nextUri)
                    }
                }
            }
        }
    }

    fun launchRingtonePicker(isAlarm: Boolean, currentUriStr: String) {
        pickingAlarmDefaultRingtone = isAlarm
        val existingUri = when {
            currentUriStr == RINGTONE_URI_SILENT -> null
            currentUriStr.isNotBlank() -> runCatching { Uri.parse(currentUriStr) }.getOrNull()
            else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        }
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        runCatching { defaultRingtoneLauncher.launch(intent) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.pref_tools_section_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF81C7D4)
        )

        PermissionStatusRow(
            title = stringResource(R.string.pref_notif_perm_title),
            subtitle = stringResource(
                if (hasNotifPerm) R.string.pref_notif_perm_granted else R.string.pref_notif_perm_denied
            ),
            granted = hasNotifPerm,
            actionLabel = stringResource(
                if (hasNotifPerm) R.string.pref_perm_action_settings else R.string.pref_perm_action_grant
            ),
            onActionClick = {
                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    ToolNotificationManager.openNotificationSettings(context)
                }
            }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionStatusRow(
                title = stringResource(R.string.pref_exact_alarm_title),
                subtitle = stringResource(
                    if (hasExactAlarm) R.string.pref_exact_alarm_granted else R.string.pref_exact_alarm_denied
                ),
                granted = hasExactAlarm,
                actionLabel = stringResource(R.string.pref_perm_action_settings),
                onActionClick = { ToolNotificationManager.openExactAlarmSettings(context) }
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            PermissionStatusRow(
                title = stringResource(R.string.pref_fullscreen_intent_title),
                subtitle = stringResource(
                    if (hasFullScreen) R.string.pref_fullscreen_intent_granted else R.string.pref_fullscreen_intent_denied
                ),
                granted = hasFullScreen,
                actionLabel = stringResource(R.string.pref_perm_action_settings),
                onActionClick = { ToolNotificationManager.openFullScreenIntentSettings(context) }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    scope.launch {
                        repository.updateSettings { it.copy(vibrateEnabled = !it.vibrateEnabled) }
                    }
                }
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(R.string.pref_tool_vibrate_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.pref_tool_vibrate_desc),
                    fontSize = 13.sp,
                    color = Color.Gray
                )
            }
            Switch(
                checked = settings.vibrateEnabled,
                onCheckedChange = null
            )
        }

        // 預設鬧鐘鈴聲
        SettingsRingtoneRow(
            title = stringResource(R.string.pref_default_alarm_ringtone),
            subtitle = resolveRingtoneDisplayTitle(context, settings.defaultAlarmRingtoneUri),
            onClick = { launchRingtonePicker(isAlarm = true, currentUriStr = settings.defaultAlarmRingtoneUri) }
        )

        // 預設計時器鈴聲
        SettingsRingtoneRow(
            title = stringResource(R.string.pref_default_timer_ringtone),
            subtitle = resolveRingtoneDisplayTitle(context, settings.defaultTimerRingtoneUri),
            onClick = { launchRingtonePicker(isAlarm = false, currentUriStr = settings.defaultTimerRingtoneUri) }
        )

        // 貪睡時長
        SettingsChipSelectorRow(
            title = stringResource(R.string.pref_snooze_duration_title),
            options = listOf(5, 10, 15, 20).map { mins -> mins to stringResource(R.string.timer_preset_min, mins) },
            selected = settings.snoozeMinutes,
            onSelect = { mins ->
                scope.launch { repository.updateSettings { it.copy(snoozeMinutes = mins) } }
            }
        )

        // 漸強音量秒數
        SettingsChipSelectorRow(
            title = stringResource(R.string.pref_gradual_volume_title),
            options = listOf(
                0 to stringResource(R.string.pref_gradual_volume_off),
                15 to stringResource(R.string.pref_gradual_volume_sec, 15),
                30 to stringResource(R.string.pref_gradual_volume_sec, 30),
                60 to stringResource(R.string.pref_gradual_volume_sec, 60)
            ),
            selected = settings.gradualVolumeSeconds,
            onSelect = { sec ->
                scope.launch { repository.updateSettings { it.copy(gradualVolumeSeconds = sec) } }
            }
        )
    }
}

@Composable
private fun SettingsRingtoneRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF23232E))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = subtitle,
            color = Color(0xFF81C7D4),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun <T> SettingsChipSelectorRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Surface(
                    onClick = { onSelect(value) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) Color(0xFF273A42) else Color(0xFF23232E),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) Color(0xFF81C7D4) else Color(0xFF343442)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) Color(0xFF81C7D4) else Color(0xFFB4B4C4),
                            fontSize = 12.sp,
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
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF23232E))
            .clickable(onClick = onActionClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (granted) Color(0xFF5DAC81) else Color(0xFFF26D7D))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (granted) Color(0xFF9EA8B0) else Color(0xFFE8A4AD),
                fontSize = 12.sp
            )
        }
        Surface(
            onClick = onActionClick,
            shape = RoundedCornerShape(999.dp),
            color = if (granted) Color(0xFF2E2E3A) else Color(0xFF81C7D4)
        ) {
            Text(
                text = actionLabel,
                color = if (granted) Color(0xFFD0D0DC) else Color(0xFF041E49),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

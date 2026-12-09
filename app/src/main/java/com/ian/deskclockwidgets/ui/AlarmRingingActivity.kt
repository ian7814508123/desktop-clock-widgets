package com.ian.deskclockwidgets.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.data.ClockToolsRepository
import com.ian.deskclockwidgets.data.ClockToolsSettings
import kotlinx.coroutines.launch

private val RingingColorScheme = darkColorScheme(
    primary = Color(0xFF81C7D4),
    onPrimary = Color(0xFF041E49),
    secondary = Color(0xFF5DAC81),
    surface = Color(0xFF0E0E12),
    onSurface = Color.White
)

/**
 * 鎖屏全螢幕鬧鐘響鈴畫面（透過 Full-Screen Intent 喚起，不需解鎖即可直接「貪睡」或「關閉」）。
 */
class AlarmRingingActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ALARM_ID = "extra_ringing_alarm_id"
        const val EXTRA_ALARM_LABEL = "extra_ringing_alarm_label"
        const val EXTRA_ALARM_TIME = "extra_ringing_alarm_time"
    }

    private var alarmIdState by mutableStateOf("")
    private var alarmLabelState by mutableStateOf("")
    private var alarmTimeState by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()
        readIntent(intent)

        val repository = ClockToolsRepository(this)

        setContent {
            MaterialTheme(colorScheme = RingingColorScheme) {
                AlarmRingingScreen(
                    alarmId = alarmIdState,
                    fallbackLabel = alarmLabelState,
                    fallbackTime = alarmTimeState,
                    repository = repository,
                    onFinished = { finishAndRemoveTask() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        alarmIdState = intent?.getStringExtra(EXTRA_ALARM_ID).orEmpty()
        alarmLabelState = intent?.getStringExtra(EXTRA_ALARM_LABEL).orEmpty()
        alarmTimeState = intent?.getStringExtra(EXTRA_ALARM_TIME).orEmpty()
    }

    private fun configureLockScreenWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }
}

@Composable
private fun AlarmRingingScreen(
    alarmId: String,
    fallbackLabel: String,
    fallbackTime: String,
    repository: ClockToolsRepository,
    onFinished: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val alarms by repository.alarmsFlow.collectAsState(initial = null)
    val settings by repository.settingsFlow.collectAsState(initial = ClockToolsSettings())

    val currentAlarm = remember(alarms, alarmId) {
        alarms?.firstOrNull { it.id == alarmId } ?: alarms?.firstOrNull { it.isRinging }
    }

    // 若使用者從通知欄按下貪睡或關閉，自動關閉全螢幕響鈴視窗
    LaunchedEffect(alarms, currentAlarm) {
        if (alarms != null && (currentAlarm == null || !currentAlarm.isRinging)) {
            onFinished()
        }
    }

    val displayTime = currentAlarm?.formattedTime() ?: fallbackTime.ifBlank { "00:00" }
    val displayLabel = currentAlarm?.label?.takeIf { it.isNotBlank() }
        ?: fallbackLabel.ifBlank { stringResource(R.string.tool_tab_alarm) }
    val effectiveAlarmId = currentAlarm?.id ?: alarmId

    val infiniteTransition = rememberInfiniteTransition(label = "alarm_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0B0B10),
                        Color(0xFF1A1218),
                        Color(0xFF0E141A)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 28.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(Color(0xFFF26D7D).copy(alpha = 0.16f))
                    )
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF26D7D).copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_tool_alarm),
                            contentDescription = displayLabel,
                            colorFilter = ColorFilter.tint(Color(0xFFF26D7D)),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = displayTime,
                    color = Color.White,
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = (-2).sp
                )

                Text(
                    text = displayLabel,
                    color = Color(0xFFD6DCE2),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    onClick = {
                        scope.launch {
                            if (effectiveAlarmId.isNotBlank()) {
                                repository.snoozeRingingAlarm(effectiveAlarmId)
                            }
                            onFinished()
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF1F2B34),
                    border = BorderStroke(1.5.dp, Color(0xFF81C7D4)),
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.alarm_action_snooze_minutes, settings.snoozeMinutes),
                            color = Color(0xFF81C7D4),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            if (effectiveAlarmId.isNotBlank()) {
                                repository.dismissRingingAlarm(effectiveAlarmId)
                            }
                            onFinished()
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF26D7D),
                        contentColor = Color(0xFF28050A)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                ) {
                    Text(
                        text = stringResource(R.string.alarm_action_dismiss),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

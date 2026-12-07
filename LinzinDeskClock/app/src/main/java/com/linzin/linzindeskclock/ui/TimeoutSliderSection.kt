package com.linzin.linzindeskclock.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linzin.linzindeskclock.R
import kotlin.math.roundToInt

private const val MAX_TIMEOUT_MINUTES = 180
// 滑軌比例：0.0 = 1分鐘，0.38 = 30分鐘，0.76 = 3小時；0.76~1.0 = 橘色虛線離群區，1.0 = ∞
private const val POS_30M = 0.38f
private const val POS_3H = 0.76f
private const val INFINITY_SNAP_THRESHOLD = 0.88f

private val SliderBlue = Color(0xFF38A9E0)
private val SliderOrange = Color(0xFFFF7A21)
private val TrackInactive = Color(0xFF3A3A46)

private fun fractionToMinutes(pos: Float): Int {
    val clamped = pos.coerceIn(0f, POS_3H)
    return if (clamped <= POS_30M) {
        val ratio = clamped / POS_30M
        (1 + (ratio * 29f)).roundToInt().coerceIn(1, 30)
    } else {
        val ratio = (clamped - POS_30M) / (POS_3H - POS_30M)
        val raw = 30 + (ratio * 150f).roundToInt()
        ((raw + 2) / 5 * 5).coerceIn(30, MAX_TIMEOUT_MINUTES)
    }
}

private fun minutesToFraction(minutes: Int): Float {
    val m = minutes.coerceIn(1, MAX_TIMEOUT_MINUTES)
    return if (m <= 30) {
        ((m - 1) / 29f) * POS_30M
    } else {
        POS_30M + ((m - 30) / 150f) * (POS_3H - POS_30M)
    }
}

/**
 * 閒置自動關閉螢幕（僅限 APP 本體，與桌面 Widgets 獨立）：
 * - 1 分鐘 ~ 3 小時：藍色連續實線滑軌，精準對齊 1分鐘 / 30分鐘 / 3小時 刻度豎線。
 * - 3 小時右側：橘色虛線離群區連至最右端「∞」檔位；拖曳過去或點擊「∞」時整體高亮切換為橘色。
 */
@Composable
fun TimeoutSliderSection(
    timeoutMillis: Long,
    onTimeoutChange: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val isInfinite = timeoutMillis < 0L
    val currentMinutes = if (isInfinite) {
        MAX_TIMEOUT_MINUTES
    } else {
        (timeoutMillis / 60_000L).toInt().coerceIn(1, MAX_TIMEOUT_MINUTES)
    }
    val thumbFraction = if (isInfinite) 1f else minutesToFraction(currentMinutes)
    val activeAccent = if (isInfinite) SliderOrange else SliderBlue

    val valueLabel = when {
        isInfinite -> "∞ ${stringResource(R.string.timeout_never)}"
        currentMinutes < 60 -> stringResource(R.string.timeout_format_minutes, currentMinutes)
        currentMinutes % 60 == 0 -> stringResource(R.string.timeout_format_hours, currentMinutes / 60)
        else -> stringResource(R.string.timeout_format_hours_minutes, currentMinutes / 60, currentMinutes % 60)
    }

    var trackWidthPx by remember { mutableFloatStateOf(1f) }

    fun updateFromPx(xPx: Float) {
        val horizontalPadPx = 14f
        val usableW = (trackWidthPx - horizontalPadPx * 2f).coerceAtLeast(1f)
        val frac = ((xPx - horizontalPadPx) / usableW).coerceIn(0f, 1f)
        if (frac >= INFINITY_SNAP_THRESHOLD) {
            onTimeoutChange(-1L)
        } else {
            val mins = fractionToMinutes(frac)
            onTimeoutChange(mins * 60_000L)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.pref_timeout_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = activeAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.2.dp, activeAccent)
            ) {
                Text(
                    text = valueLabel,
                    color = activeAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.pref_timeout_desc),
            fontSize = 12.sp,
            color = Color(0xFF9E9EA8),
            lineHeight = 16.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // 自訂雙色滑軌（精準對齊 1m / 30m / 3h 藍色刻度 + 右側橘色虛線點點與 ∞ 檔位）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(Unit) {
                    detectTapGestures { offset -> updateFromPx(offset.x) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        updateFromPx(change.position.x)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 14.dp.toPx()
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val cy = size.height / 2f

                val x0 = padX
                val x30m = padX + usableW * POS_30M
                val x3h = padX + usableW * POS_3H
                val xInf = padX + usableW
                val xThumb = padX + usableW * thumbFraction

                val strokeTrack = 4.dp.toPx()
                val majorTickHalf = 11.dp.toPx()
                val minorTickHalf = 7.dp.toPx()

                // 1. 藍色區段背景軌道（1m ~ 3h）
                drawLine(
                    color = TrackInactive,
                    start = Offset(x0, cy),
                    end = Offset(x3h, cy),
                    strokeWidth = strokeTrack,
                    cap = StrokeCap.Round
                )

                // 2. 已填滿軌道（在 1m~3h 為藍色；切到 ∞ 時整條轉為橘色提示）
                val activeEnd = minOf(xThumb, x3h)
                drawLine(
                    color = activeAccent,
                    start = Offset(x0, cy),
                    end = Offset(activeEnd, cy),
                    strokeWidth = strokeTrack,
                    cap = StrokeCap.Round
                )

                // 3. 三條刻度豎線（1分鐘、30分鐘、3小時）
                val tickStroke = 2.5.dp.toPx()
                val tickColor = if (isInfinite) SliderOrange.copy(alpha = 0.75f) else SliderBlue
                drawLine(tickColor, Offset(x0, cy - majorTickHalf), Offset(x0, cy + majorTickHalf), tickStroke, StrokeCap.Round)
                drawLine(tickColor, Offset(x30m, cy - minorTickHalf), Offset(x30m, cy + minorTickHalf), tickStroke, StrokeCap.Round)
                drawLine(tickColor, Offset(x3h, cy - majorTickHalf), Offset(x3h, cy + majorTickHalf), tickStroke, StrokeCap.Round)

                // 4. 3小時 → ∞ 之間的橘色虛線點點
                val dotCount = 6
                val gapStart = x3h + 10.dp.toPx()
                val gapEnd = xInf - 10.dp.toPx()
                val dotColor = if (isInfinite) SliderOrange else SliderOrange.copy(alpha = 0.55f)
                if (gapEnd > gapStart) {
                    for (i in 0 until dotCount) {
                        val t = i.toFloat() / (dotCount - 1).coerceAtLeast(1)
                        val dx = gapStart + (gapEnd - gapStart) * t
                        drawCircle(
                            color = dotColor,
                            radius = 2.6.dp.toPx(),
                            center = Offset(dx, cy)
                        )
                    }
                }

                // 5. 最右端橘色離群「∞」豎線
                drawLine(
                    color = if (isInfinite) SliderOrange else SliderOrange.copy(alpha = 0.75f),
                    start = Offset(xInf, cy - majorTickHalf),
                    end = Offset(xInf, cy + majorTickHalf),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // 6. 滑塊 Thumb（藍 / 橘動態切換）
                drawCircle(
                    color = Color(0xFF141418),
                    radius = 11.dp.toPx(),
                    center = Offset(xThumb, cy)
                )
                drawCircle(
                    color = activeAccent,
                    radius = 9.dp.toPx(),
                    center = Offset(xThumb, cy)
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5.dp.toPx(),
                    center = Offset(xThumb, cy)
                )
            }
        }

        // 精準對應 0 / 0.38 / 0.76 / 1.0 位置的標籤列
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.timeout_1m),
                fontSize = 11.sp,
                color = if (isInfinite) Color(0xFF8E8E98) else SliderBlue,
                modifier = Modifier.weight(0.38f)
            )
            Text(
                text = stringResource(R.string.timeout_30m),
                fontSize = 11.sp,
                color = if (isInfinite) Color(0xFF8E8E98) else SliderBlue,
                modifier = Modifier.weight(0.38f)
            )
            Text(
                text = stringResource(R.string.timeout_3h),
                fontSize = 11.sp,
                color = if (isInfinite) Color(0xFF8E8E98) else SliderBlue,
                modifier = Modifier.weight(0.14f)
            )
            Text(
                text = "∞",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = SliderOrange,
                modifier = Modifier
                    .clickable { onTimeoutChange(-1L) }
                    .padding(horizontal = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

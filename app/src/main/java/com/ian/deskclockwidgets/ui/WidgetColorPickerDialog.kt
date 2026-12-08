package com.ian.deskclockwidgets.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT

/**
 * 輕量級 Jetpack Compose HSV 調色盤對話框（無外部依賴）：
 * 支援 2D 飽和度／明度畫布、色相彩虹條與 #RRGGBB Hex 色碼輸入。
 */
@Composable
fun WidgetColorPickerDialog(
    title: String,
    initialArgb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val startArgb = if (initialArgb != WIDGET_COLOR_DEFAULT) initialArgb else AndroidColor.parseColor("#81C7D4")
    val initialHsv = remember(startArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(startArgb, it) }
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexText by remember { mutableStateOf(String.format("%06X", 0xFFFFFF and startArgb)) }

    val currentArgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
    val currentColor = Color(currentArgb)
    val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))

    fun syncHexFromHsv(h: Float, s: Float, v: Float) {
        val c = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        hexText = String.format("%06X", 0xFFFFFF and c)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1C1C24),
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .padding(vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(currentColor)
                            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    )
                }

                // 2D 飽和度 (X) × 明度 (Y) 選色面板
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val s = (offset.x / size.width).coerceIn(0f, 1f)
                                val v = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                saturation = s
                                value = v
                                syncHexFromHsv(hue, s, v)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val s = (change.position.x / size.width).coerceIn(0f, 1f)
                                val v = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                saturation = s
                                value = v
                                syncHexFromHsv(hue, s, v)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, pureHueColor)
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black)
                            )
                        )
                        val thumbX = saturation * size.width
                        val thumbY = (1f - value) * size.height
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.55f),
                            radius = 11.dp.toPx(),
                            center = Offset(thumbX, thumbY),
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 9.5.dp.toPx(),
                            center = Offset(thumbX, thumbY),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                // 色相 (Hue) 彩虹滑動條
                val hueColors = remember {
                    listOf(
                        Color(0xFFFF0000),
                        Color(0xFFFFFF00),
                        Color(0xFF00FF00),
                        Color(0xFF00FFFF),
                        Color(0xFF0000FF),
                        Color(0xFFFF00FF),
                        Color(0xFFFF0000)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val h = ((offset.x / size.width).coerceIn(0f, 1f)) * 360f
                                hue = h
                                syncHexFromHsv(h, saturation, value)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val h = ((change.position.x / size.width).coerceIn(0f, 1f)) * 360f
                                hue = h
                                syncHexFromHsv(h, saturation, value)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRect(brush = Brush.horizontalGradient(colors = hueColors))
                        val thumbX = (hue / 360f) * size.width
                        drawCircle(
                            color = Color.White,
                            radius = 11.dp.toPx(),
                            center = Offset(thumbX, size.height / 2f),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                }

                // Hex 色碼輸入
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { input ->
                        val cleaned = input.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        hexText = cleaned
                        if (cleaned.length == 6) {
                            try {
                                val parsed = AndroidColor.parseColor("#$cleaned")
                                val hsv = FloatArray(3)
                                AndroidColor.colorToHSV(parsed, hsv)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                            } catch (_: Exception) {
                            }
                        }
                    },
                    prefix = { Text("#", color = Color(0xFF81C7D4), fontWeight = FontWeight.Bold) },
                    label = { Text("HEX 色碼", color = Color(0xFF9A9AA6), fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF81C7D4),
                        unfocusedBorderColor = Color(0xFF3A3A46)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("取消", color = Color.White)
                    }
                    Button(
                        onClick = { onConfirm(currentArgb) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF81C7D4),
                            contentColor = Color(0xFF041E49)
                        ),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text("套用顏色", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

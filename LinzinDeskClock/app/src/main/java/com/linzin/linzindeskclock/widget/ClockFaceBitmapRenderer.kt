package com.linzin.linzindeskclock.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import androidx.core.content.ContextCompat
import com.linzin.linzindeskclock.clock.ClockCategory
import com.linzin.linzindeskclock.clock.ClockFaceRegistry
import com.linzin.linzindeskclock.data.WidgetInstanceConfig
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 離屏 Canvas → Bitmap 錶盤渲染引擎（供桌面 Glance Widget 使用）。
 * 視覺完全對齊主 APP（MainActivity.kt）的 8 款錶盤設計，捨棄秒數以達省電穩定。
 */
object ClockFaceBitmapRenderer {

    fun renderClockBitmap(
        context: Context,
        config: WidgetInstanceConfig,
        widthPx: Int,
        heightPx: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Bitmap {
        val safeW = widthPx.coerceIn(180, 1200)
        val safeH = heightPx.coerceIn(90, 900)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val category = ClockCategory.fromPageIndex(config.clockCategoryPage)
        when (category) {
            ClockCategory.DIGITAL -> drawDigitalFace(context, canvas, config, nowMillis)
            ClockCategory.ANALOG -> drawAnalogFace(context, canvas, config, nowMillis)
            ClockCategory.FLIP -> drawFlipFace(context, canvas, config, nowMillis)
        }
        return bitmap
    }

    private fun drawDigitalFace(
        context: Context,
        canvas: Canvas,
        config: WidgetInstanceConfig,
        nowMillis: Long
    ) {
        canvas.drawColor(Color.TRANSPARENT)
        val face = ClockFaceRegistry.getFace(ClockCategory.DIGITAL, config.digitalStyleIdx)
        val stylePrefix = face.stylePrefix

        val pattern = if (config.is24Hour) "HH:mm" else "hh:mm"
        val timeText = SimpleDateFormat(pattern, Locale.US).format(Date(nowMillis))
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isAM = cal.get(Calendar.AM_PM) == Calendar.AM

        val padX = canvas.width * 0.07f
        val padY = canvas.height * 0.12f
        val availW = (canvas.width - padX * 2f).coerceAtLeast(1f)
        val availH = (canvas.height - padY * 2f).coerceAtLeast(1f)

        data class GlyphItem(val resId: Int, val aspect: Float, val isAmPm: Boolean = false)
        val items = mutableListOf<GlyphItem>()
        timeText.forEach { ch ->
            val resId = ClockFaceRegistry.getDigitalDigitDrawable(ch, stylePrefix) ?: return@forEach
            val d = ContextCompat.getDrawable(context, resId)
            val aspect = if (d != null && d.intrinsicHeight > 0) {
                d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()
            } else {
                if (ch == ':') 0.35f else 0.65f
            }
            items.add(GlyphItem(resId, aspect))
        }
        if (!config.is24Hour) {
            val amPmRes = ClockFaceRegistry.getDigitalAmPmDrawable(isAM, stylePrefix)
            val d = ContextCompat.getDrawable(context, amPmRes)
            val aspect = if (d != null && d.intrinsicHeight > 0) {
                (d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()) * 0.42f
            } else 0.4f
            items.add(GlyphItem(amPmRes, aspect, isAmPm = true))
        }

        if (items.isEmpty()) return

        val gapRatio = 0.05f
        val totalUnitWidth = items.sumOf { it.aspect.toDouble() }.toFloat() + gapRatio * (items.size - 1)
        val glyphH = minOf(availH, availW / totalUnitWidth.coerceAtLeast(0.1f))
        val totalDrawW = totalUnitWidth * glyphH
        var cursorX = (canvas.width - totalDrawW) / 2f
        val centerY = canvas.height / 2f

        items.forEach { item ->
            val drawH = if (item.isAmPm) glyphH * 0.42f else glyphH
            val drawW = item.aspect * glyphH
            val top = if (item.isAmPm) {
                centerY + glyphH * 0.5f - drawH
            } else {
                centerY - drawH / 2f
            }
            ContextCompat.getDrawable(context, item.resId)?.apply {
                setBounds(
                    cursorX.roundToInt(),
                    top.roundToInt(),
                    (cursorX + drawW).roundToInt(),
                    (top + drawH).roundToInt()
                )
                draw(canvas)
            }
            cursorX += drawW + gapRatio * glyphH
        }
    }

    private fun drawAnalogFace(
        context: Context,
        canvas: Canvas,
        config: WidgetInstanceConfig,
        nowMillis: Long
    ) {
        val styleIdx = config.analogStyleIdx % ClockFaceRegistry.analogFaces.size
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val baseRadius = minOf(width, height) / 2f

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hours = cal.get(Calendar.HOUR)
        val minutes = cal.get(Calendar.MINUTE)
        val hourAngleDeg = (hours + minutes / 60f) * 30f - 90f
        val minAngleDeg = minutes * 6f - 90f

        val cardinals = ClockFaceRegistry.getAnalogCardinalDrawables(styleIdx)
        val d12 = ContextCompat.getDrawable(context, cardinals[0])
        val d6 = ContextCompat.getDrawable(context, cardinals[1])
        val d3 = ContextCompat.getDrawable(context, cardinals[2])
        val d9 = ContextCompat.getDrawable(context, cardinals[3])

        when (styleIdx) {
            // 款式 0：ABW 黃底滿版矩形邊緣刻度 + 白色指針（背景由外層容器控制透明度，前景維持清晰）
            0 -> {
                canvas.drawColor(Color.TRANSPARENT)
                val hourTickLen = baseRadius * 0.22f
                val minTickLen = baseRadius * 0.125f
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeCap = Paint.Cap.SQUARE
                }

                for (i in 0 until 60) {
                    val angleRad = ((i * 6f - 90f) * (PI / 180.0)).toFloat()
                    val ux = cos(angleRad)
                    val uy = sin(angleRad)
                    val tx = if (ux > 0.00001f) (width / 2f) / ux else if (ux < -0.00001f) (-width / 2f) / ux else Float.MAX_VALUE
                    val ty = if (uy > 0.00001f) (height / 2f) / uy else if (uy < -0.00001f) (-height / 2f) / uy else Float.MAX_VALUE
                    val t = minOf(tx, ty)

                    val isHour = (i % 5 == 0)
                    val len = if (isHour) hourTickLen else minTickLen
                    tickPaint.strokeWidth = baseRadius * (if (isHour) 0.028f else 0.014f)
                    tickPaint.color = if (isHour) Color.parseColor("#181818") else Color.parseColor("#8C181818")

                    val startX = cx + t * ux
                    val startY = cy + t * uy
                    canvas.drawLine(startX, startY, startX - len * ux, startY - len * uy, tickPaint)
                }

                val digitH = baseRadius * 0.30f
                val inset = hourTickLen + baseRadius * 0.07f
                drawCenteredDrawable(canvas, d12, cx, inset + digitH / 2f, digitH, null)
                drawCenteredDrawable(canvas, d6, cx, height - inset - digitH / 2f, digitH, null)
                drawCenteredDrawable(canvas, d9, inset + digitH * 0.35f, cy, digitH, null)
                drawCenteredDrawable(canvas, d3, width - inset - digitH * 0.35f, cy, digitH, null)

                val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeCap = Paint.Cap.ROUND
                }
                val hRad = (hourAngleDeg * PI / 180.0).toFloat()
                handPaint.strokeWidth = baseRadius * 0.07f
                canvas.drawLine(cx, cy, cx + baseRadius * 0.52f * cos(hRad), cy + baseRadius * 0.52f * sin(hRad), handPaint)

                val mRad = (minAngleDeg * PI / 180.0).toFloat()
                handPaint.strokeWidth = baseRadius * 0.048f
                canvas.drawLine(cx, cy, cx + baseRadius * 0.78f * cos(mRad), cy + baseRadius * 0.78f * sin(mRad), handPaint)

                canvas.drawCircle(cx, cy, baseRadius * 0.07f, handPaint)
            }

            // 款式 1：OET 深黑底 + 復古金雙環 + 菱形刻度 + 寶劍指針（背景由外層容器控制透明度）
            1 -> {
                canvas.drawColor(Color.TRANSPARENT)
                val vintageGold = Color.parseColor("#D4AF37")
                val goldDim = Color.parseColor("#738C7326")
                val steelWhite = Color.parseColor("#E8E8EE")

                val outerR = baseRadius * 0.90f
                val innerR = baseRadius * 0.83f
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = goldDim
                    strokeWidth = baseRadius * 0.012f
                }
                canvas.drawCircle(cx, cy, outerR, ringPaint)
                canvas.drawCircle(cx, cy, innerR, ringPaint)

                val fillGold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = vintageGold
                }
                for (i in 0 until 60) {
                    val rad = ((i * 6f - 90f) * PI / 180.0).toFloat()
                    val cosA = cos(rad)
                    val sinA = sin(rad)
                    if (i % 5 == 0) {
                        val rMid = (outerR + innerR) / 2f
                        val dx = cx + rMid * cosA
                        val dy = cy + rMid * sinA
                        val ds = baseRadius * 0.028f
                        val p = Path().apply {
                            moveTo(dx, dy - ds)
                            lineTo(dx + ds * 0.7f, dy)
                            lineTo(dx, dy + ds)
                            lineTo(dx - ds * 0.7f, dy)
                            close()
                        }
                        canvas.drawPath(p, fillGold)
                    } else {
                        canvas.drawLine(cx + innerR * cosA, cy + innerR * sinA, cx + outerR * cosA, cy + outerR * sinA, ringPaint)
                    }
                }

                val digitH = baseRadius * 0.28f
                val numR = innerR * 0.75f
                drawCenteredDrawable(canvas, d12, cx, cy - numR, digitH, vintageGold)
                drawCenteredDrawable(canvas, d6, cx, cy + numR, digitH, vintageGold)
                drawCenteredDrawable(canvas, d9, cx - numR, cy, digitH, vintageGold)
                drawCenteredDrawable(canvas, d3, cx + numR, cy, digitH, vintageGold)

                fun drawSword(angleDeg: Float, len: Float, baseW: Float) {
                    val rad = (angleDeg * PI / 180.0).toFloat()
                    val perp = rad + (PI / 2.0).toFloat()
                    val path = Path().apply {
                        moveTo(cx + len * cos(rad), cy + len * sin(rad))
                        lineTo(cx + len * 0.72f * cos(rad) + baseW * 0.85f * cos(perp), cy + len * 0.72f * sin(rad) + baseW * 0.85f * sin(perp))
                        lineTo(cx + baseW * cos(perp), cy + baseW * sin(perp))
                        lineTo(cx - len * 0.18f * cos(rad), cy - len * 0.18f * sin(rad))
                        lineTo(cx - baseW * cos(perp), cy - baseW * sin(perp))
                        lineTo(cx + len * 0.72f * cos(rad) - baseW * 0.85f * cos(perp), cy + len * 0.72f * sin(rad) - baseW * 0.85f * sin(perp))
                        close()
                    }
                    val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = steelWhite; style = Paint.Style.FILL }
                    val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = vintageGold; style = Paint.Style.STROKE; strokeWidth = baseRadius * 0.012f }
                    canvas.drawPath(path, fillP)
                    canvas.drawPath(path, strokeP)
                }

                drawSword(hourAngleDeg, baseRadius * 0.50f, baseRadius * 0.042f)
                drawSword(minAngleDeg, baseRadius * 0.74f, baseRadius * 0.032f)
                canvas.drawCircle(cx, cy, baseRadius * 0.045f, fillGold)
            }

            // 款式 2：ZMG 超橢圓（Squircle）刻度（背景由外層容器控制透明度）
            else -> {
                canvas.drawColor(Color.TRANSPARENT)
                val radius = baseRadius * 0.88f
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                val exp = 3.6
                for (i in 0 until 60) {
                    val isMajor = i % 5 == 0
                    val rad = (i * 6.0 - 90.0) * PI / 180.0
                    val cosA = cos(rad)
                    val sinA = sin(rad)
                    val denom = (abs(cosA).pow(exp) + abs(sinA).pow(exp)).pow(1.0 / exp)
                    val factor = if (denom > 0.001) (1.0 / denom).toFloat() else 1f
                    val outerR = radius * factor
                    val innerR = outerR - radius * (if (isMajor) 0.12f else 0.055f)
                    tickPaint.color = if (isMajor) Color.parseColor("#E6D5B8") else Color.parseColor("#55E6D5B8")
                    tickPaint.strokeWidth = radius * (if (isMajor) 0.03f else 0.014f)
                    canvas.drawLine(
                        cx + (cosA * innerR).toFloat(),
                        cy + (sinA * innerR).toFloat(),
                        cx + (cosA * outerR).toFloat(),
                        cy + (sinA * outerR).toFloat(),
                        tickPaint
                    )
                }

                val digitH = baseRadius * 0.28f
                val numOffset = radius * 0.68f
                drawCenteredDrawable(canvas, d12, cx, cy - numOffset, digitH, null)
                drawCenteredDrawable(canvas, d6, cx, cy + numOffset, digitH, null)
                drawCenteredDrawable(canvas, d9, cx - numOffset, cy, digitH, null)
                drawCenteredDrawable(canvas, d3, cx + numOffset, cy, digitH, null)

                val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                val hRad = (hourAngleDeg * PI / 180.0).toFloat()
                handPaint.color = Color.parseColor("#E6D5B8")
                handPaint.strokeWidth = baseRadius * 0.068f
                canvas.drawLine(cx, cy, cx + baseRadius * 0.50f * cos(hRad), cy + baseRadius * 0.50f * sin(hRad), handPaint)

                val mRad = (minAngleDeg * PI / 180.0).toFloat()
                handPaint.color = Color.WHITE
                handPaint.strokeWidth = baseRadius * 0.044f
                canvas.drawLine(cx, cy, cx + baseRadius * 0.74f * cos(mRad), cy + baseRadius * 0.74f * sin(mRad), handPaint)
                canvas.drawCircle(cx, cy, baseRadius * 0.055f, handPaint)
            }
        }
    }

    private fun drawCenteredDrawable(
        canvas: Canvas,
        drawable: android.graphics.drawable.Drawable?,
        cx: Float,
        cy: Float,
        heightPx: Float,
        tintColor: Int?
    ) {
        if (drawable == null) return
        val mutated = drawable.mutate()
        if (tintColor != null) {
            mutated.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
        } else {
            mutated.clearColorFilter()
        }
        val aspect = if (mutated.intrinsicHeight > 0) {
            mutated.intrinsicWidth.toFloat() / mutated.intrinsicHeight.toFloat()
        } else 0.75f
        val halfH = heightPx / 2f
        val halfW = halfH * aspect
        mutated.setBounds(
            (cx - halfW).roundToInt(),
            (cy - halfH).roundToInt(),
            (cx + halfW).roundToInt(),
            (cy + halfH).roundToInt()
        )
        mutated.draw(canvas)
    }

    private fun drawFlipFace(
        context: Context,
        canvas: Canvas,
        config: WidgetInstanceConfig,
        nowMillis: Long
    ) {
        canvas.drawColor(Color.TRANSPARENT)
        val face = ClockFaceRegistry.getFace(ClockCategory.FLIP, config.flipStyleIdx)
        val stylePrefix = face.stylePrefix

        val hourPattern = if (config.is24Hour) "HH" else "hh"
        val date = Date(nowMillis)
        val hourStr = SimpleDateFormat(hourPattern, Locale.US).format(date)
        val minStr = SimpleDateFormat("mm", Locale.US).format(date)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isAM = cal.get(Calendar.AM_PM) == Calendar.AM

        val padX = canvas.width * 0.07f
        val padY = canvas.height * 0.12f
        val availW = (canvas.width - padX * 2f).coerceAtLeast(1f)
        val availH = (canvas.height - padY * 2f).coerceAtLeast(1f)

        val digitAspect = 0.68f
        val colonAspect = 0.24f
        val amPmAspect = if (!config.is24Hour) 0.40f else 0f
        val gaps = 0.05f * 4 + (if (!config.is24Hour) 0.06f else 0f)
        val totalUnitW = digitAspect * 4 + colonAspect + amPmAspect + gaps

        val cardH = minOf(availH, availW / totalUnitW)
        val cardW = cardH * digitAspect
        val colonW = cardH * colonAspect
        val gap = cardH * 0.05f
        val totalDrawW = totalUnitW * cardH

        var cursorX = (canvas.width - totalDrawW) / 2f
        val topY = (canvas.height - cardH) / 2f

        val splitLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = (cardH * 0.025f).coerceAtLeast(2f)
        }

        fun drawFlipDigit(ch: Char, x: Float) {
            val halfH = cardH / 2f
            val topRes = ClockFaceRegistry.getFlipDigitDrawable(ch, isTop = true, stylePrefix = stylePrefix)
            val botRes = ClockFaceRegistry.getFlipDigitDrawable(ch, isTop = false, stylePrefix = stylePrefix)
            if (topRes != null) {
                ContextCompat.getDrawable(context, topRes)?.apply {
                    setBounds(x.roundToInt(), topY.roundToInt(), (x + cardW).roundToInt(), (topY + halfH).roundToInt())
                    draw(canvas)
                }
            }
            if (botRes != null) {
                ContextCompat.getDrawable(context, botRes)?.apply {
                    setBounds(x.roundToInt(), (topY + halfH).roundToInt(), (x + cardW).roundToInt(), (topY + cardH).roundToInt())
                    draw(canvas)
                }
            }
            canvas.drawLine(x, topY + halfH, x + cardW, topY + halfH, splitLinePaint)
        }

        hourStr.forEach { ch ->
            drawFlipDigit(ch, cursorX)
            cursorX += cardW + gap
        }

        val colonRes = ClockFaceRegistry.getFlipColonDrawable(stylePrefix)
        ContextCompat.getDrawable(context, colonRes)?.apply {
            val cTop = topY + cardH * 0.25f
            setBounds(cursorX.roundToInt(), cTop.roundToInt(), (cursorX + colonW).roundToInt(), (cTop + cardH * 0.5f).roundToInt())
            draw(canvas)
        }
        cursorX += colonW + gap

        minStr.forEach { ch ->
            drawFlipDigit(ch, cursorX)
            cursorX += cardW + gap
        }

        // AM/PM
        if (!config.is24Hour) {
            val amPmRes = ClockFaceRegistry.getFlipAmPmDrawable(isAM, stylePrefix)
            ContextCompat.getDrawable(context, amPmRes)?.apply {
                val h = cardH * 0.36f
                val w = cardH * amPmAspect
                val y = topY + cardH - h
                setBounds(cursorX.roundToInt(), y.roundToInt(), (cursorX + w).roundToInt(), (y + h).roundToInt())
                draw(canvas)
            }
        }
    }

    /**
     * 繪製與主 APP（BatteryIndicator）視覺一致的「百分比 + 電池圖案 + 充電閃電」標記。
     */
    fun renderBatteryBadgeBitmap(
        level: Int,
        isCharging: Boolean,
        isLightBg: Boolean,
        density: Float
    ): Bitmap {
        val safeLevel = level.coerceIn(0, 100)
        val d = density.coerceIn(1.5f, 4f)
        val heightPx = (18f * d).roundToInt().coerceAtLeast(24)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightBg) Color.parseColor("#181818") else Color.WHITE
            textSize = 12f * d
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        val label = "$safeLevel%"
        val textW = textPaint.measureText(label)

        val gapPx = 5f * d
        val batW = 24f * d
        val batH = 12.5f * d
        val nubW = 2.4f * d
        val nubH = 5.5f * d
        val totalW = (textW + gapPx + batW + nubW + 4f * d).roundToInt().coerceAtLeast(48)

        val bmp = Bitmap.createBitmap(totalW, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val cy = heightPx / 2f
        val fm = textPaint.fontMetrics
        val baselineY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, 0f, baselineY, textPaint)

        // 電池外框
        val bx = textW + gapPx
        val by = cy - batH / 2f
        val strokeW = 1.4f * d
        val outlineColor = if (isLightBg) Color.parseColor("#222222") else Color.parseColor("#D8D8E0")
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outlineColor
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        val bodyRect = RectF(bx, by, bx + batW, by + batH)
        canvas.drawRoundRect(bodyRect, 3f * d, 3f * d, outlinePaint)

        // 右側正極凸點
        val nubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outlineColor
            style = Paint.Style.FILL
        }
        val nubRect = RectF(bx + batW + 0.8f * d, cy - nubH / 2f, bx + batW + 0.8f * d + nubW, cy + nubH / 2f)
        canvas.drawRoundRect(nubRect, 1.2f * d, 1.2f * d, nubPaint)

        // 電量填滿條
        val inset = 2.2f * d
        val maxFillW = (batW - inset * 2f).coerceAtLeast(1f)
        val fillW = maxFillW * (safeLevel / 100f)
        val fillColor = when {
            isCharging -> Color.parseColor("#4CAF50")
            safeLevel <= 20 -> Color.parseColor("#EF5350")
            safeLevel <= 40 -> Color.parseColor("#FFB74D")
            else -> Color.parseColor("#4CAF50")
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        if (fillW > 0.5f) {
            val fillRect = RectF(bx + inset, by + inset, bx + inset + fillW, by + batH - inset)
            canvas.drawRoundRect(fillRect, 1.5f * d, 1.5f * d, fillPaint)
        }

        // 充電閃電圖示
        if (isCharging) {
            val boltCx = bx + batW / 2f
            val boltCy = cy
            val bh = batH * 0.68f
            val bw = bh * 0.62f
            val boltPath = Path().apply {
                moveTo(boltCx + bw * 0.12f, boltCy - bh * 0.50f)
                lineTo(boltCx - bw * 0.48f, boltCy + bh * 0.06f)
                lineTo(boltCx - bw * 0.04f, boltCy + bh * 0.06f)
                lineTo(boltCx - bw * 0.16f, boltCy + bh * 0.50f)
                lineTo(boltCx + bw * 0.48f, boltCy - bh * 0.06f)
                lineTo(boltCx + bw * 0.04f, boltCy - bh * 0.06f)
                close()
            }
            val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFEB3B")
                style = Paint.Style.FILL
            }
            canvas.drawPath(boltPath, boltPaint)
        }

        return bmp
    }
}

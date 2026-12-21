package com.ian.deskclockwidgets.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import androidx.core.content.ContextCompat
import com.ian.deskclockwidgets.R
import com.ian.deskclockwidgets.clock.ClockCategory
import com.ian.deskclockwidgets.clock.ClockFaceRegistry
import com.ian.deskclockwidgets.data.ActiveToolKind
import com.ian.deskclockwidgets.data.ToolBadgeColorMode
import com.ian.deskclockwidgets.data.WIDGET_COLOR_DEFAULT
import com.ian.deskclockwidgets.data.WidgetInstanceConfig
import com.ian.deskclockwidgets.ui.theme.SurfaceColorAdvisor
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
 * 離屏 Canvas → Bitmap 錶盤渲染引擎（供桌面 Glance Widget 與外觀編輯器預覽共用）。
 * 視覺對齊主 APP（MainActivity.kt）的 8 款錶盤設計，捨棄秒數以達省電穩定，
 * 並支援 Widget 專屬的自訂顏色、縮放倍率與文字陰影。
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

    private const val RAFM_OUTLINE_COLOR: Int = 0xFFFEFEFE.toInt()

    /**
     * 各 RAFM 向量字元的原始填色（與 res/drawable/rafm_*.xml 內層 path fillColor 一致）。
     * 因為 RAFM 每個數字預設底色不同（如 2 為亮黃 #FBE251、5 為深紅 #E61D4C），
     * 必須依各字元實際底色做雙色投影，才能讓每個數字都精準還原目標自訂色，
     * 避免亮色字元（如 2、6、8、冒號）被過度混白呈現灰白／淡色。
     */
    private fun getRafmBaseFillColor(resId: Int): Int = when (resId) {
        R.drawable.rafm_0 -> 0xFF4284F4.toInt()
        R.drawable.rafm_1 -> 0xFFE87A90.toInt()
        R.drawable.rafm_2 -> 0xFFFBE251.toInt()
        R.drawable.rafm_3 -> 0xFF4AC7B4.toInt()
        R.drawable.rafm_4 -> 0xFF9490CE.toInt()
        R.drawable.rafm_5 -> 0xFFE61D4C.toInt()
        R.drawable.rafm_6 -> 0xFFFBBC04.toInt()
        R.drawable.rafm_7 -> 0xFF86C166.toInt()
        R.drawable.rafm_8 -> 0xFFE8C18B.toInt()
        R.drawable.rafm_9 -> 0xFF8648C4.toInt()
        R.drawable.rafm_cl -> 0xFFB5B5B5.toInt()
        R.drawable.rafm_am -> 0xFF81C7D4.toInt()
        R.drawable.rafm_pm -> 0xFF5DAC81.toInt()
        else -> 0xFF4284F4.toInt()
    }

    /**
     * RGB 空間雙色向量圖專用 ColorMatrix 濾鏡：
     * 將像素 RGB 向量投影到 (srcColor1 - srcColor0) 方向，
     * 使 srcColor0 精準映射到 targetColor0、srcColor1 精準映射到 targetColor1，
     * 並保留反鋸齒邊緣與 Alpha 通道。即使 srcColor1 亮度接近白色（如亮黃 #FBE251），
     * 在 RGB 空間仍有足夠色距，不會產生色偏或被混白。
     */
    private fun createRgbDuotoneColorFilter(
        srcColor0: Int,
        srcColor1: Int,
        targetColor0: Int,
        targetColor1: Int
    ): ColorFilter {
        val sr0 = Color.red(srcColor0).toFloat()
        val sg0 = Color.green(srcColor0).toFloat()
        val sb0 = Color.blue(srcColor0).toFloat()
        val dx = Color.red(srcColor1).toFloat() - sr0
        val dy = Color.green(srcColor1).toFloat() - sg0
        val dz = Color.blue(srcColor1).toFloat() - sb0
        val lenSq = (dx * dx + dy * dy + dz * dz).let { if (it < 1f) 1f else it }

        val wx = dx / lenSq
        val wy = dy / lenSq
        val wz = dz / lenSq
        val bias = -(wx * sr0 + wy * sg0 + wz * sb0)

        val tr0 = Color.red(targetColor0).toFloat()
        val tg0 = Color.green(targetColor0).toFloat()
        val tb0 = Color.blue(targetColor0).toFloat()
        val dtr = Color.red(targetColor1).toFloat() - tr0
        val dtg = Color.green(targetColor1).toFloat() - tg0
        val dtb = Color.blue(targetColor1).toFloat() - tb0

        val matrix = ColorMatrix(
            floatArrayOf(
                dtr * wx, dtr * wy, dtr * wz, 0f, tr0 + dtr * bias,
                dtg * wx, dtg * wy, dtg * wz, 0f, tg0 + dtg * bias,
                dtb * wx, dtb * wy, dtb * wz, 0f, tb0 + dtb * bias,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return ColorMatrixColorFilter(matrix)
    }

    /**
     * 雙色向量圖專用 ColorMatrix 濾鏡：
     * 依原始像素亮度在 [lum0 -> targetColor0] 與 [lum1 -> targetColor1] 間做線性映射，
     * 完整保留 Alpha 通道與反鋸齒邊緣（用於翻頁卡片底＋數字）。
     */
    private fun createDuotoneColorFilter(
        lum0: Float,
        lum1: Float,
        targetColor0: Int,
        targetColor1: Int
    ): ColorFilter {
        val denom = (lum1 - lum0).let { if (abs(it) < 1f) 1f else it }
        val r0 = Color.red(targetColor0).toFloat()
        val g0 = Color.green(targetColor0).toFloat()
        val b0 = Color.blue(targetColor0).toFloat()
        val dr = (Color.red(targetColor1) - r0) / denom
        val dg = (Color.green(targetColor1) - g0) / denom
        val db = (Color.blue(targetColor1) - b0) / denom

        val matrix = ColorMatrix(
            floatArrayOf(
                dr * 0.299f, dr * 0.587f, dr * 0.114f, 0f, r0 - lum0 * dr,
                dg * 0.299f, dg * 0.587f, dg * 0.114f, 0f, g0 - lum0 * dg,
                db * 0.299f, db * 0.587f, db * 0.114f, 0f, b0 - lum0 * db,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return ColorMatrixColorFilter(matrix)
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
        val scale = (config.clockScalePercent.coerceIn(70, 120) / 100f)

        val pattern = if (config.is24Hour) "HH:mm" else "hh:mm"
        val timeText = SimpleDateFormat(pattern, Locale.US).format(Date(nowMillis))
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isAM = cal.get(Calendar.AM_PM) == Calendar.AM

        val padX = canvas.width * 0.08f
        val padY = canvas.height * 0.14f
        val availW = ((canvas.width - padX * 2f).coerceAtLeast(1f) * scale).coerceAtMost(canvas.width * 0.96f)
        val availH = ((canvas.height - padY * 2f).coerceAtLeast(1f) * scale).coerceAtMost(canvas.height * 0.94f)

        data class GlyphItem(val resId: Int, val aspect: Float, val slot: Int)
        val items = mutableListOf<GlyphItem>()
        var seenColon = false
        timeText.forEach { ch ->
            val resId = ClockFaceRegistry.getDigitalDigitDrawable(ch, stylePrefix) ?: return@forEach
            val d = ContextCompat.getDrawable(context, resId)
            val aspect = if (d != null && d.intrinsicHeight > 0) {
                d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()
            } else {
                if (ch == ':') 0.35f else 0.65f
            }
            val slot = when {
                ch == ':' -> {
                    seenColon = true
                    2 // 冒號
                }
                !seenColon -> 1 // 小時 HH
                else -> 3 // 分鐘 MM
            }
            items.add(GlyphItem(resId, aspect, slot))
        }
        if (!config.is24Hour) {
            val amPmRes = ClockFaceRegistry.getDigitalAmPmDrawable(isAM, stylePrefix)
            val d = ContextCompat.getDrawable(context, amPmRes)
            val aspect = if (d != null && d.intrinsicHeight > 0) {
                (d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()) * 0.42f
            } else 0.4f
            items.add(GlyphItem(amPmRes, aspect, slot = 4))
        }

        if (items.isEmpty()) return

        val gapRatio = 0.05f
        val totalUnitWidth = items.sumOf { it.aspect.toDouble() }.toFloat() + gapRatio * (items.size - 1)
        val glyphH = minOf(availH, availW / totalUnitWidth.coerceAtLeast(0.1f))
        val totalDrawW = totalUnitWidth * glyphH
        var cursorX = (canvas.width - totalDrawW) / 2f
        val centerY = canvas.height / 2f

        val primaryColor = config.clockPrimaryColorArgb
        val secondaryColor = config.clockSecondaryColorArgb

        fun makeDigitalFilter(targetColor: Int, resId: Int): ColorFilter? = when {
            targetColor == WIDGET_COLOR_DEFAULT -> null
            stylePrefix == "rafm" -> createRgbDuotoneColorFilter(
                srcColor0 = RAFM_OUTLINE_COLOR,
                srcColor1 = getRafmBaseFillColor(resId),
                targetColor0 = Color.WHITE,
                targetColor1 = targetColor
            )
            else -> PorterDuffColorFilter(targetColor, PorterDuff.Mode.SRC_IN)
        }

        val hourColor = config.clockSlot1ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryColor
        val colonColor = config.clockSlot2ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryColor
        val minColor = config.clockSlot3ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryColor
        val amPmColor = when {
            config.clockSlot4ColorArgb != WIDGET_COLOR_DEFAULT -> config.clockSlot4ColorArgb
            secondaryColor != WIDGET_COLOR_DEFAULT -> secondaryColor
            primaryColor != WIDGET_COLOR_DEFAULT -> primaryColor
            else -> WIDGET_COLOR_DEFAULT
        }

        val shadowFilter = if (config.textShadowEnabled) {
            PorterDuffColorFilter(Color.argb(120, 0, 0, 0), PorterDuff.Mode.SRC_IN)
        } else null
        val shadowOffset = (glyphH * 0.025f).coerceAtLeast(2f)

        items.forEach { item ->
            val isAmPm = item.slot == 4
            val drawH = if (isAmPm) glyphH * 0.42f else glyphH
            val drawW = item.aspect * glyphH
            val top = if (isAmPm) {
                centerY + glyphH * 0.5f - drawH
            } else {
                centerY - drawH / 2f
            }
            val slotColor = when (item.slot) {
                1 -> hourColor
                2 -> colonColor
                3 -> minColor
                else -> amPmColor
            }
            val filter = makeDigitalFilter(slotColor, item.resId)
            if (shadowFilter != null) {
                ContextCompat.getDrawable(context, item.resId)?.mutate()?.apply {
                    colorFilter = shadowFilter
                    setBounds(
                        (cursorX + shadowOffset).roundToInt(),
                        (top + shadowOffset).roundToInt(),
                        (cursorX + drawW + shadowOffset).roundToInt(),
                        (top + drawH + shadowOffset).roundToInt()
                    )
                    draw(canvas)
                }
            }
            ContextCompat.getDrawable(context, item.resId)?.mutate()?.apply {
                colorFilter = filter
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
        val faceCount = ClockFaceRegistry.analogFaces.size
        val styleIdx = ((config.analogStyleIdx % faceCount) + faceCount) % faceCount
        val scale = (config.clockScalePercent.coerceIn(70, 120) / 100f)
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        val cx = width / 2f
        val cy = height / 2f
        // 100% 時保留適度留白，120% 時剛好撐滿畫布安全邊界（不超出 Bitmap 造成裁切）
        val safeScale = (scale * 0.88f).coerceIn(0.60f, 1.04f)
        val baseRadius = (minOf(width, height) / 2f) * safeScale
        val primaryOverride = config.clockPrimaryColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val secondaryOverride = config.clockSecondaryColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val slot1Override = config.clockSlot1ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val slot2Override = config.clockSlot2ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val slot3Override = config.clockSlot3ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val slot4Override = config.clockSlot4ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val shadowOn = config.textShadowEnabled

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

        fun applyShadow(paint: Paint, radius: Float = baseRadius * 0.025f) {
            if (shadowOn) {
                paint.setShadowLayer(radius.coerceAtLeast(2f), 0f, (radius * 0.5f).coerceAtLeast(1f), Color.argb(140, 0, 0, 0))
            }
        }

        fun withAlpha(color: Int, alphaFraction: Float): Int {
            val a = (255 * alphaFraction).roundToInt().coerceIn(0, 255)
            return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
        }

        when (styleIdx) {
            // 款式 0：ABW 黃底滿版矩形邊緣刻度 + 白色指針（背景由外層容器控制透明度，前景維持清晰）
            0 -> {
                canvas.drawColor(Color.TRANSPARENT)
                val scaledW = width * scale.coerceAtMost(1f)
                val scaledH = height * scale.coerceAtMost(1f)
                val hourTickLen = baseRadius * 0.22f
                val minTickLen = baseRadius * 0.125f
                val tickMajorColor = secondaryOverride ?: Color.parseColor("#181818")
                val tickMinorColor = withAlpha(tickMajorColor, 0.55f)
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeCap = Paint.Cap.SQUARE
                }

                for (i in 0 until 60) {
                    val angleRad = ((i * 6f - 90f) * (PI / 180.0)).toFloat()
                    val ux = cos(angleRad)
                    val uy = sin(angleRad)
                    val tx = if (ux > 0.00001f) (scaledW / 2f) / ux else if (ux < -0.00001f) (-scaledW / 2f) / ux else Float.MAX_VALUE
                    val ty = if (uy > 0.00001f) (scaledH / 2f) / uy else if (uy < -0.00001f) (-scaledH / 2f) / uy else Float.MAX_VALUE
                    val t = minOf(tx, ty)

                    val isHour = (i % 5 == 0)
                    val len = if (isHour) hourTickLen else minTickLen
                    tickPaint.strokeWidth = baseRadius * (if (isHour) 0.028f else 0.014f)
                    tickPaint.color = if (isHour) tickMajorColor else tickMinorColor

                    val startX = cx + t * ux
                    val startY = cy + t * uy
                    canvas.drawLine(startX, startY, startX - len * ux, startY - len * uy, tickPaint)
                }

                val digitH = baseRadius * 0.30f
                val inset = hourTickLen + baseRadius * 0.07f
                val topEdge = cy - scaledH / 2f
                val bottomEdge = cy + scaledH / 2f
                val leftEdge = cx - scaledW / 2f
                val rightEdge = cx + scaledW / 2f
                drawCenteredDrawable(canvas, d12, cx, topEdge + inset + digitH / 2f, digitH, slot1Override ?: primaryOverride, shadowOn)
                drawCenteredDrawable(canvas, d6, cx, bottomEdge - inset - digitH / 2f, digitH, slot3Override ?: primaryOverride, shadowOn)
                drawCenteredDrawable(canvas, d9, leftEdge + inset + digitH * 0.35f, cy, digitH, slot4Override ?: primaryOverride, shadowOn)
                drawCenteredDrawable(canvas, d3, rightEdge - inset - digitH * 0.35f, cy, digitH, slot2Override ?: primaryOverride, shadowOn)

                val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = primaryOverride ?: Color.WHITE
                    strokeCap = Paint.Cap.ROUND
                }
                applyShadow(handPaint)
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
                val vintageGold = primaryOverride ?: Color.parseColor("#D4AF37")
                val goldDim = secondaryOverride?.let { withAlpha(it, 0.50f) } ?: withAlpha(vintageGold, 0.45f)
                val steelWhite = secondaryOverride ?: Color.parseColor("#E8E8EE")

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
                drawCenteredDrawable(canvas, d12, cx, cy - numR, digitH, slot1Override ?: vintageGold, shadowOn)
                drawCenteredDrawable(canvas, d6, cx, cy + numR, digitH, slot3Override ?: vintageGold, shadowOn)
                drawCenteredDrawable(canvas, d9, cx - numR, cy, digitH, slot4Override ?: vintageGold, shadowOn)
                drawCenteredDrawable(canvas, d3, cx + numR, cy, digitH, slot2Override ?: vintageGold, shadowOn)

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
                    applyShadow(fillP)
                    val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = vintageGold; style = Paint.Style.STROKE; strokeWidth = baseRadius * 0.012f }
                    canvas.drawPath(path, fillP)
                    canvas.drawPath(path, strokeP)
                }

                drawSword(hourAngleDeg, baseRadius * 0.50f, baseRadius * 0.042f)
                drawSword(minAngleDeg, baseRadius * 0.74f, baseRadius * 0.032f)
                canvas.drawCircle(cx, cy, baseRadius * 0.048f, fillGold)
                val innerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.parseColor("#0D0D11")
                }
                canvas.drawCircle(cx, cy, baseRadius * 0.020f, innerDotPaint)
            }

            // 款式 2：ZMG 超橢圓（Squircle）圓點刻度 + 四色數字 + 米白/橘棕指針（與 MainActivity.kt 完全對齊）
            else -> {
                canvas.drawColor(Color.TRANSPARENT)
                val color12 = slot1Override ?: primaryOverride ?: Color.parseColor("#FFD166")
                val color3 = slot2Override ?: primaryOverride ?: Color.parseColor("#81C784")
                val color6 = slot3Override ?: primaryOverride ?: Color.parseColor("#FF708D")
                val color9 = slot4Override ?: primaryOverride ?: Color.parseColor("#90CAF9")

                val handHourColor = primaryOverride ?: Color.parseColor("#F3EEE6")
                val handMinColor = secondaryOverride ?: Color.parseColor("#E09F67")

                val dotMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = secondaryOverride ?: Color.parseColor("#E6DCCD")
                }
                val dotMinorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = secondaryOverride?.let { withAlpha(it, 0.35f) } ?: Color.parseColor("#4A403A")
                }

                val baseTrackR = baseRadius * 0.86f
                val majorDotR = baseRadius * 0.032f
                val minorDotR = baseRadius * 0.015f
                val exp = 3.6
                for (i in 0 until 60) {
                    val rad = (i * 6.0 - 90.0) * PI / 180.0
                    val cosA = cos(rad)
                    val sinA = sin(rad)
                    val denom = (abs(cosA).pow(exp) + abs(sinA).pow(exp)).pow(1.0 / exp)
                    val factor = if (denom > 0.001) (1.0 / denom).toFloat() else 1f
                    val px = cx + baseTrackR * (cosA * factor).toFloat()
                    val py = cy + baseTrackR * (sinA * factor).toFloat()

                    if (i % 5 == 0) {
                        canvas.drawCircle(px, py, majorDotR, dotMajorPaint)
                    } else {
                        canvas.drawCircle(px, py, minorDotR, dotMinorPaint)
                    }
                }

                val digitH = baseRadius * 0.28f
                val numOffset = baseTrackR * 0.74f
                drawCenteredDrawable(canvas, d12, cx, cy - numOffset, digitH, color12, shadowOn)
                drawCenteredDrawable(canvas, d6, cx, cy + numOffset, digitH, color6, shadowOn)
                drawCenteredDrawable(canvas, d9, cx - numOffset, cy, digitH, color9, shadowOn)
                drawCenteredDrawable(canvas, d3, cx + numOffset, cy, digitH, color3, shadowOn)

                val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                applyShadow(handPaint)

                val hRad = (hourAngleDeg * PI / 180.0).toFloat()
                val hourLength = baseRadius * 0.48f
                val hourTail = baseRadius * 0.10f
                handPaint.color = handHourColor
                handPaint.strokeWidth = baseRadius * 0.075f
                canvas.drawLine(
                    cx - hourTail * cos(hRad),
                    cy - hourTail * sin(hRad),
                    cx + hourLength * cos(hRad),
                    cy + hourLength * sin(hRad),
                    handPaint
                )

                val mRad = (minAngleDeg * PI / 180.0).toFloat()
                val minLength = baseRadius * 0.72f
                val minTail = baseRadius * 0.10f
                handPaint.color = handMinColor
                handPaint.strokeWidth = baseRadius * 0.055f
                canvas.drawLine(
                    cx - minTail * cos(mRad),
                    cy - minTail * sin(mRad),
                    cx + minLength * cos(mRad),
                    cy + minLength * sin(mRad),
                    handPaint
                )

                val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = handHourColor
                }
                canvas.drawCircle(cx, cy, baseRadius * 0.058f, centerPaint)
            }
        }
    }

    private fun drawCenteredDrawable(
        canvas: Canvas,
        drawable: android.graphics.drawable.Drawable?,
        cx: Float,
        cy: Float,
        heightPx: Float,
        tintColor: Int?,
        withShadow: Boolean = false
    ) {
        if (drawable == null) return
        val aspect = if (drawable.intrinsicHeight > 0) {
            drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
        } else 0.75f
        val halfH = heightPx / 2f
        val halfW = halfH * aspect

        if (withShadow) {
            val shadowOffset = (heightPx * 0.04f).coerceAtLeast(2f)
            val shadowDrawable = drawable.constantState?.newDrawable()?.mutate() ?: drawable.mutate()
            shadowDrawable.colorFilter = PorterDuffColorFilter(Color.argb(120, 0, 0, 0), PorterDuff.Mode.SRC_IN)
            shadowDrawable.setBounds(
                (cx - halfW + shadowOffset).roundToInt(),
                (cy - halfH + shadowOffset).roundToInt(),
                (cx + halfW + shadowOffset).roundToInt(),
                (cy + halfH + shadowOffset).roundToInt()
            )
            shadowDrawable.draw(canvas)
        }

        val mutated = drawable.mutate()
        if (tintColor != null) {
            mutated.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
        } else {
            mutated.clearColorFilter()
        }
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
        val scale = (config.clockScalePercent.coerceIn(70, 120) / 100f)

        val hourPattern = if (config.is24Hour) "HH" else "hh"
        val date = Date(nowMillis)
        val hourStr = SimpleDateFormat(hourPattern, Locale.US).format(date)
        val minStr = SimpleDateFormat("mm", Locale.US).format(date)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isAM = cal.get(Calendar.AM_PM) == Calendar.AM

        val padX = canvas.width * 0.08f
        val padY = canvas.height * 0.14f
        val availW = ((canvas.width - padX * 2f).coerceAtLeast(1f) * scale).coerceAtMost(canvas.width * 0.96f)
        val availH = ((canvas.height - padY * 2f).coerceAtLeast(1f) * scale).coerceAtMost(canvas.height * 0.94f)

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

        val primaryOverride = config.clockPrimaryColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val cardBgOverride = config.clockSecondaryColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
        val hourDigitOverride = config.clockSlot1ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryOverride
        val colonOverride = config.clockSlot2ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryOverride
        val minDigitOverride = config.clockSlot3ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryOverride
        val amPmOverride = config.clockSlot4ColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT } ?: primaryOverride

        fun makeFlipCardFilter(digitColor: Int?): ColorFilter? {
            if (digitColor == null && cardBgOverride == null) return null
            return if (stylePrefix == "fft") {
                createDuotoneColorFilter(
                    lum0 = 247.2f,
                    lum1 = 0f,
                    targetColor0 = cardBgOverride ?: Color.parseColor("#FFF6E9"),
                    targetColor1 = digitColor ?: Color.BLACK
                )
            } else {
                createDuotoneColorFilter(
                    lum0 = 63.15f,
                    lum1 = 179.55f,
                    targetColor0 = cardBgOverride ?: Color.parseColor("#3C4043"),
                    targetColor1 = digitColor ?: Color.parseColor("#81C7D4")
                )
            }
        }

        val hourCardFilter = makeFlipCardFilter(hourDigitOverride)
        val minCardFilter = makeFlipCardFilter(minDigitOverride)
        val colonFilter: ColorFilter? = colonOverride?.let { PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) }
        val amPmFilter: ColorFilter? = if (amPmOverride != null || cardBgOverride != null) {
            if (stylePrefix == "fft") {
                createDuotoneColorFilter(
                    lum0 = 247.2f,
                    lum1 = 0f,
                    targetColor0 = cardBgOverride ?: Color.parseColor("#FFF6E9"),
                    targetColor1 = amPmOverride ?: Color.BLACK
                )
            } else {
                createDuotoneColorFilter(
                    lum0 = 63.15f,
                    lum1 = 143.48f, // pp_am / pp_pm 文字色 #5DAC81 的亮度值
                    targetColor0 = cardBgOverride ?: Color.parseColor("#3C4043"),
                    targetColor1 = amPmOverride ?: Color.parseColor("#5DAC81")
                )
            }
        } else null

        val splitLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = (cardH * 0.025f).coerceAtLeast(2f)
        }

        fun drawFlipDigit(ch: Char, x: Float, cardFilter: ColorFilter?) {
            val halfH = cardH / 2f
            val topRes = ClockFaceRegistry.getFlipDigitDrawable(ch, isTop = true, stylePrefix = stylePrefix)
            val botRes = ClockFaceRegistry.getFlipDigitDrawable(ch, isTop = false, stylePrefix = stylePrefix)
            if (topRes != null) {
                ContextCompat.getDrawable(context, topRes)?.mutate()?.apply {
                    colorFilter = cardFilter
                    setBounds(x.roundToInt(), topY.roundToInt(), (x + cardW).roundToInt(), (topY + halfH).roundToInt())
                    draw(canvas)
                }
            }
            if (botRes != null) {
                ContextCompat.getDrawable(context, botRes)?.mutate()?.apply {
                    colorFilter = cardFilter
                    setBounds(x.roundToInt(), (topY + halfH).roundToInt(), (x + cardW).roundToInt(), (topY + cardH).roundToInt())
                    draw(canvas)
                }
            }
            canvas.drawLine(x, topY + halfH, x + cardW, topY + halfH, splitLinePaint)
        }

        hourStr.forEach { ch ->
            drawFlipDigit(ch, cursorX, hourCardFilter)
            cursorX += cardW + gap
        }

        val colonRes = ClockFaceRegistry.getFlipColonDrawable(stylePrefix)
        ContextCompat.getDrawable(context, colonRes)?.mutate()?.apply {
            colorFilter = colonFilter
            val cTop = topY + cardH * 0.25f
            setBounds(cursorX.roundToInt(), cTop.roundToInt(), (cursorX + colonW).roundToInt(), (cTop + cardH * 0.5f).roundToInt())
            draw(canvas)
        }
        cursorX += colonW + gap

        minStr.forEach { ch ->
            drawFlipDigit(ch, cursorX, minCardFilter)
            cursorX += cardW + gap
        }

        // AM/PM
        if (!config.is24Hour) {
            val amPmRes = ClockFaceRegistry.getFlipAmPmDrawable(isAM, stylePrefix)
            ContextCompat.getDrawable(context, amPmRes)?.mutate()?.apply {
                colorFilter = amPmFilter
                val h = cardH * 0.36f
                val w = cardH * amPmAspect
                val y = topY + cardH - h
                setBounds(cursorX.roundToInt(), y.roundToInt(), (cursorX + w).roundToInt(), (y + h).roundToInt())
                draw(canvas)
            }
        }
    }

    /**
     * 繪製角落日期文字 Bitmap（支援自訂顏色、字體縮放與對比度陰影，解決 Glance Text 無法設定陰影的問題）。
     */
    fun renderDateBadgeBitmap(
        dateText: String,
        textColorArgb: Int,
        scalePercent: Int,
        textShadowEnabled: Boolean,
        density: Float
    ): Bitmap {
        val d = density.coerceIn(1.5f, 4f)
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColorArgb
            textSize = 11.5f * d * scale
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            if (textShadowEnabled) {
                setShadowLayer(3f * d, 0f, 1.2f * d, Color.argb(180, 0, 0, 0))
            }
        }
        val padX = (4f * d).roundToInt()
        val padY = (3f * d).roundToInt()
        val fm = textPaint.fontMetrics
        val textW = textPaint.measureText(dateText).roundToInt().coerceAtLeast(24)
        val textH = (fm.descent - fm.ascent).roundToInt().coerceAtLeast(16)
        val bmp = Bitmap.createBitmap(textW + padX * 2, textH + padY * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)
        canvas.drawText(dateText, padX.toFloat(), padY - fm.ascent, textPaint)
        return bmp
    }

    /**
     * 繪製與主 APP（BatteryIndicator）視覺一致的「百分比 + 電池圖案 + 充電閃電」標記。
     */
    fun renderBatteryBadgeBitmap(
        level: Int,
        isCharging: Boolean,
        isLightBg: Boolean,
        density: Float,
        overrideTextColorArgb: Int = WIDGET_COLOR_DEFAULT,
        scalePercent: Int = 100,
        textShadowEnabled: Boolean = false
    ): Bitmap {
        val safeLevel = level.coerceIn(0, 100)
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f) * scale
        val heightPx = (20f * d).roundToInt().coerceAtLeast(24)

        val fgColor = if (overrideTextColorArgb != WIDGET_COLOR_DEFAULT) {
            overrideTextColorArgb
        } else if (isLightBg) {
            Color.parseColor("#181818")
        } else {
            Color.WHITE
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            textSize = 12f * d
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            if (textShadowEnabled) {
                setShadowLayer(2.5f * d, 0f, 1f * d, Color.argb(170, 0, 0, 0))
            }
        }
        val label = "$safeLevel%"
        val textW = textPaint.measureText(label)

        val gapPx = 5f * d
        val batW = 24f * d
        val batH = 12.5f * d
        val nubW = 2.4f * d
        val nubH = 5.5f * d
        val totalW = (textW + gapPx + batW + nubW + 6f * d).roundToInt().coerceAtLeast(48)

        val bmp = Bitmap.createBitmap(totalW, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val cy = heightPx / 2f
        val fm = textPaint.fontMetrics
        val baselineY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, 1f * d, baselineY, textPaint)

        // 電池外框
        val bx = textW + gapPx + 1f * d
        val by = cy - batH / 2f
        val strokeW = 1.4f * d
        val outlineColor = if (overrideTextColorArgb != WIDGET_COLOR_DEFAULT) {
            overrideTextColorArgb
        } else if (isLightBg) {
            Color.parseColor("#222222")
        } else {
            Color.parseColor("#D8D8E0")
        }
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

    /**
     * 解析工具狀態膠囊／Icon 的前景與框線色：
     * 優先採用各工具獨立自訂色；未自訂時依語意區分色或跟隨日期色。
     */
    fun resolveToolAccentColorArgb(
        kind: ActiveToolKind,
        config: WidgetInstanceConfig,
        dateTextColorArgb: Int
    ): Int {
        val perToolColor = when (kind) {
            ActiveToolKind.ALARM -> config.alarmBadgeColorArgb
            ActiveToolKind.TIMER -> config.timerBadgeColorArgb
            ActiveToolKind.STOPWATCH -> config.stopwatchBadgeColorArgb
        }
        if (perToolColor != WIDGET_COLOR_DEFAULT) return perToolColor

        return when (config.toolBadgeColorMode) {
            ToolBadgeColorMode.SEMANTIC -> kind.semanticColorArgb
            ToolBadgeColorMode.FOLLOW_TEXT -> dateTextColorArgb
            ToolBadgeColorMode.CUSTOM -> {
                config.toolBadgeCustomColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
                    ?: kind.semanticColorArgb
            }
        }
    }

    /**
     * 解析 0 項工具運作時右下角「空閒微縮入口 (☰)」的前景與框線色。
     */
    fun resolveLauncherAccentColorArgb(
        config: WidgetInstanceConfig,
        dateTextColorArgb: Int
    ): Int {
        if (config.launcherBadgeColorArgb != WIDGET_COLOR_DEFAULT) {
            return config.launcherBadgeColorArgb
        }
        return when (config.toolBadgeColorMode) {
            ToolBadgeColorMode.CUSTOM -> {
                config.toolBadgeCustomColorArgb.takeIf { it != WIDGET_COLOR_DEFAULT }
                    ?: dateTextColorArgb
            }
            ToolBadgeColorMode.SEMANTIC,
            ToolBadgeColorMode.FOLLOW_TEXT -> dateTextColorArgb
        }
    }

    private fun toolDrawableRes(kind: ActiveToolKind): Int = when (kind) {
        ActiveToolKind.ALARM -> R.drawable.ic_tool_alarm
        ActiveToolKind.TIMER -> R.drawable.ic_tool_timer
        ActiveToolKind.STOPWATCH -> R.drawable.ic_tool_stopwatch
    }

    private fun resolveToolFillColorArgb(
        accentColorArgb: Int,
        bgOpacityPercent: Int,
        isLightBg: Boolean,
        autoSuggestBg: Boolean = false,
        customBgColorArgb: Int = WIDGET_COLOR_DEFAULT
    ): Int {
        val alpha = ((bgOpacityPercent.coerceIn(0, 100) / 100f) * 255f).roundToInt().coerceIn(0, 255)
        if (alpha == 0) return Color.TRANSPARENT
        val baseRgb = when {
            autoSuggestBg -> SurfaceColorAdvisor.suggestSurfaceColor(accentColorArgb)
            customBgColorArgb != WIDGET_COLOR_DEFAULT -> customBgColorArgb
            isLightBg -> Color.rgb(255, 252, 240)
            else -> Color.rgb(14, 14, 20)
        }
        return Color.argb(alpha, Color.red(baseRgb), Color.green(baseRgb), Color.blue(baseRgb))
    }

    const val TOOL_PILL_BASE_WIDTH_DP = 68f
    const val TOOL_PILL_BASE_HEIGHT_DP = 22f
    const val TOOL_QUICK_TOGGLE_BASE_SIZE_DP = 22f
    const val TOOL_QUICK_TOGGLE_GAP_DP = 4f
    const val TOOL_CIRCLE_BASE_SIZE_DP = 24f
    const val TOOL_CIRCLE_GAP_DP = 4f
    const val TOOL_MULTI_MAX_SLOTS = 3
    const val TOOL_MULTI_BASE_WIDTH_DP =
        TOOL_MULTI_MAX_SLOTS * TOOL_CIRCLE_BASE_SIZE_DP + (TOOL_MULTI_MAX_SLOTS - 1) * TOOL_CIRCLE_GAP_DP

    /**
     * 繪製即時 Chronometer 膠囊專用「純外框＋獨立底板填色」底圖，避免外層主色滲透導致文字難辨。
     */
    fun renderToolLivePillBackdropBitmap(
        context: Context,
        accentColorArgb: Int,
        bgOpacityPercent: Int,
        isLightBg: Boolean,
        density: Float,
        scalePercent: Int = 100,
        autoSuggestBg: Boolean = false,
        customBgColorArgb: Int = WIDGET_COLOR_DEFAULT
    ): Bitmap {
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f)
        val heightPx = (TOOL_PILL_BASE_HEIGHT_DP * d * scale).roundToInt().coerceIn(24, 320)
        val widthPx = (TOOL_PILL_BASE_WIDTH_DP * d * scale).roundToInt().coerceAtLeast(heightPx * 2)
        val strokeW = (1.3f * d * scale).coerceAtLeast(2f)
        val margin = strokeW / 2f + 0.5f * d

        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).apply {
            this.density = context.resources.displayMetrics.densityDpi
        }
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val pillRect = RectF(margin, margin, widthPx - margin, heightPx - margin)
        val cornerRadius = pillRect.height() / 2f

        val fillColor = resolveToolFillColorArgb(
            accentColorArgb = accentColorArgb,
            bgOpacityPercent = bgOpacityPercent,
            isLightBg = isLightBg,
            autoSuggestBg = autoSuggestBg,
            customBgColorArgb = customBgColorArgb
        )
        if (Color.alpha(fillColor) > 0) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillColor
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, fillPaint)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorArgb
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, strokePaint)

        return bmp
    }

    /**
     * 繪製純單色工具圖示 Bitmap（供 Glance 進行中 Chronometer 膠囊左側圖示使用）。
     */
    fun renderToolGlyphBitmap(
        context: Context,
        kind: ActiveToolKind,
        tintColorArgb: Int,
        density: Float,
        scalePercent: Int = 100
    ): Bitmap {
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f)
        val sizePx = (13f * d * scale).roundToInt().coerceIn(14, 220)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            this.density = context.resources.displayMetrics.densityDpi
        }
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        ContextCompat.getDrawable(context, toolDrawableRes(kind))?.mutate()?.apply {
            colorFilter = PorterDuffColorFilter(tintColorArgb, PorterDuff.Mode.SRC_IN)
            setBounds(0, 0, sizePx, sizePx)
            draw(canvas)
        }
        return bmp
    }

    /**
     * 繪製多項工具同時運作時收合的「圓形 Icon」Bitmap（含半透明底板、辨識色外環與圖示）。
     */
    fun renderToolCircleIconBitmap(
        context: Context,
        kind: ActiveToolKind,
        accentColorArgb: Int,
        bgOpacityPercent: Int,
        isLightBg: Boolean,
        density: Float,
        scalePercent: Int = 100,
        textShadowEnabled: Boolean = false,
        autoSuggestBg: Boolean = false,
        customBgColorArgb: Int = WIDGET_COLOR_DEFAULT
    ): Bitmap {
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f)
        val sizePx = (TOOL_CIRCLE_BASE_SIZE_DP * d * scale).roundToInt().coerceIn(32, 320)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val strokeW = (1.35f * d * scale).coerceAtLeast(2f)
        val pad = strokeW / 2f + if (textShadowEnabled) 1.5f * d else 0.5f * d
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = (sizePx / 2f - pad).coerceAtLeast(4f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = resolveToolFillColorArgb(
                accentColorArgb = accentColorArgb,
                bgOpacityPercent = bgOpacityPercent,
                isLightBg = isLightBg,
                autoSuggestBg = autoSuggestBg,
                customBgColorArgb = customBgColorArgb
            )
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorArgb
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            if (textShadowEnabled) {
                setShadowLayer(2f * d, 0f, 1f * d, Color.argb(140, 0, 0, 0))
            }
        }
        canvas.drawCircle(cx, cy, radius, strokePaint)

        val iconInset = (sizePx * 0.24f).roundToInt()
        ContextCompat.getDrawable(context, toolDrawableRes(kind))?.mutate()?.apply {
            colorFilter = PorterDuffColorFilter(accentColorArgb, PorterDuff.Mode.SRC_IN)
            setBounds(iconInset, iconInset, sizePx - iconInset, sizePx - iconInset)
            draw(canvas)
        }
        return bmp
    }

    /**
     * 繪製單項工具展開的完整膠囊 Bitmap（`[Icon] 時間`，供暫停態／靜態鬧鐘與外觀編輯器即時預覽使用）。
     */
    fun renderToolStatusPillBitmap(
        context: Context,
        kind: ActiveToolKind,
        labelText: String,
        accentColorArgb: Int,
        bgOpacityPercent: Int,
        isLightBg: Boolean,
        density: Float,
        scalePercent: Int = 100,
        textShadowEnabled: Boolean = false,
        autoSuggestBg: Boolean = false,
        customBgColorArgb: Int = WIDGET_COLOR_DEFAULT
    ): Bitmap {
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f)
        val heightPx = (TOOL_PILL_BASE_HEIGHT_DP * d * scale).roundToInt().coerceIn(24, 320)
        val widthPx = (TOOL_PILL_BASE_WIDTH_DP * d * scale).roundToInt().coerceAtLeast(heightPx * 2)
        val strokeW = (1.3f * d * scale).coerceAtLeast(2f)
        // 與 renderToolLivePillBackdropBitmap 採用完全一致的 margin，確保進行中／暫停／鬧鐘膠囊外框像素級等大
        val margin = strokeW / 2f + 0.5f * d

        val baseTextSize = 11f * d * scale
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorArgb
            textSize = baseTextSize
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.MONOSPACE,
                android.graphics.Typeface.BOLD
            )
            if (textShadowEnabled) {
                setShadowLayer(2f * d, 0f, 1f * d, Color.argb(160, 0, 0, 0))
            }
        }
        val iconSize = (13f * d * scale).roundToInt().coerceAtLeast(14)
        val padH = 5.5f * d * scale
        val gap = 4.5f * d * scale
        val maxContentW = (widthPx - (margin + padH) * 2f).coerceAtLeast(iconSize.toFloat() + gap + 8f)
        val maxTextW = (maxContentW - iconSize - gap).coerceAtLeast(8f)
        var textW = textPaint.measureText(labelText)
        if (textW > maxTextW && textW > 0f) {
            textPaint.textSize = (baseTextSize * (maxTextW / textW)).coerceAtLeast(6.5f * d)
            textW = textPaint.measureText(labelText)
        }
        val contentW = iconSize + gap + textW

        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888).apply {
            this.density = context.resources.displayMetrics.densityDpi
        }
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val pillRect = RectF(margin, margin, widthPx - margin, heightPx - margin)
        val cornerRadius = pillRect.height() / 2f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = resolveToolFillColorArgb(
                accentColorArgb = accentColorArgb,
                bgOpacityPercent = bgOpacityPercent,
                isLightBg = isLightBg,
                autoSuggestBg = autoSuggestBg,
                customBgColorArgb = customBgColorArgb
            )
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorArgb
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, strokePaint)

        val iconLeft = ((widthPx - contentW) / 2f).roundToInt()
        val iconTop = ((heightPx - iconSize) / 2f).roundToInt()
        ContextCompat.getDrawable(context, toolDrawableRes(kind))?.mutate()?.apply {
            colorFilter = PorterDuffColorFilter(accentColorArgb, PorterDuff.Mode.SRC_IN)
            setBounds(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
            draw(canvas)
        }

        val fm = textPaint.fontMetrics
        val baselineY = heightPx / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(labelText, iconLeft + iconSize + gap, baselineY, textPaint)

        return bmp
    }

    /**
     * 繪製 0 項工具運作時右下角可選常駐的「低調微縮工具入口（☰）」圓形 Bitmap。
     */
    fun renderToolLauncherMiniButtonBitmap(
        accentColorArgb: Int,
        bgOpacityPercent: Int,
        isLightBg: Boolean,
        density: Float,
        scalePercent: Int = 100,
        textShadowEnabled: Boolean = false,
        autoSuggestBg: Boolean = false,
        customBgColorArgb: Int = WIDGET_COLOR_DEFAULT
    ): Bitmap {
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f)
        val sizePx = (22f * d * scale).roundToInt().coerceIn(30, 240)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val strokeW = (1.15f * d * scale).coerceAtLeast(1.8f)
        val pad = strokeW / 2f + if (textShadowEnabled) 1.5f * d else 0.5f * d
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = (sizePx / 2f - pad).coerceAtLeast(4f)

        val subtleOpacity = (bgOpacityPercent.coerceIn(0, 100) * 0.78f).roundToInt().coerceIn(0, 100)
        val fillColor = resolveToolFillColorArgb(
            accentColorArgb = accentColorArgb,
            bgOpacityPercent = subtleOpacity,
            isLightBg = isLightBg,
            autoSuggestBg = autoSuggestBg,
            customBgColorArgb = customBgColorArgb
        )
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val subtleBorderColor = Color.argb(
            135,
            Color.red(accentColorArgb),
            Color.green(accentColorArgb),
            Color.blue(accentColorArgb)
        )
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = subtleBorderColor
            style = Paint.Style.STROKE
            strokeWidth = strokeW
        }
        canvas.drawCircle(cx, cy, radius, strokePaint)

        val lineColor = Color.argb(
            205,
            Color.red(accentColorArgb),
            Color.green(accentColorArgb),
            Color.blue(accentColorArgb)
        )
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.STROKE
            strokeWidth = (1.55f * d * scale).coerceAtLeast(2.2f)
            strokeCap = Paint.Cap.ROUND
            if (textShadowEnabled) {
                setShadowLayer(1.6f * d, 0f, 0.8f * d, Color.argb(140, 0, 0, 0))
            }
        }
        val halfW = radius * 0.44f
        val gapY = radius * 0.34f
        canvas.drawLine(cx - halfW, cy - gapY, cx + halfW, cy - gapY, linePaint)
        canvas.drawLine(cx - halfW, cy, cx + halfW, cy, linePaint)
        canvas.drawLine(cx - halfW, cy + gapY, cx + halfW, cy + gapY, linePaint)

        return bmp
    }

    /**
     * 繪製單項計時器／碼錶膠囊旁的「暫停（⏸）／繼續（▶）」迷你圓形控制按鈕 Bitmap。
     */
    fun renderToolQuickToggleBitmap(
        isRunning: Boolean,
        accentColorArgb: Int,
        bgOpacityPercent: Int,
        isLightBg: Boolean,
        density: Float,
        scalePercent: Int = 100,
        textShadowEnabled: Boolean = false,
        autoSuggestBg: Boolean = false,
        customBgColorArgb: Int = WIDGET_COLOR_DEFAULT
    ): Bitmap {
        val scale = scalePercent.coerceIn(60, 320) / 100f
        val d = density.coerceIn(1.5f, 4f)
        val sizePx = (22f * d * scale).roundToInt().coerceIn(30, 240)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val strokeW = (1.3f * d * scale).coerceAtLeast(2f)
        val pad = strokeW / 2f + if (textShadowEnabled) 1.5f * d else 0.5f * d
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = (sizePx / 2f - pad).coerceAtLeast(4f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = resolveToolFillColorArgb(
                accentColorArgb = accentColorArgb,
                bgOpacityPercent = bgOpacityPercent,
                isLightBg = isLightBg,
                autoSuggestBg = autoSuggestBg,
                customBgColorArgb = customBgColorArgb
            )
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorArgb
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            if (textShadowEnabled) {
                setShadowLayer(2f * d, 0f, 1f * d, Color.argb(140, 0, 0, 0))
            }
        }
        canvas.drawCircle(cx, cy, radius, strokePaint)

        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorArgb
            style = Paint.Style.FILL
        }

        if (isRunning) {
            // 雙豎線暫停圖示
            val barW = (radius * 0.24f).coerceAtLeast(2.2f)
            val barH = radius * 0.84f
            val offsetX = radius * 0.24f
            val corner = barW * 0.45f
            canvas.drawRoundRect(
                RectF(cx - offsetX - barW / 2f, cy - barH / 2f, cx - offsetX + barW / 2f, cy + barH / 2f),
                corner,
                corner,
                glyphPaint
            )
            canvas.drawRoundRect(
                RectF(cx + offsetX - barW / 2f, cy - barH / 2f, cx + offsetX + barW / 2f, cy + barH / 2f),
                corner,
                corner,
                glyphPaint
            )
        } else {
            // 視覺置中三角形播放圖示
            val triH = radius * 0.86f
            val triW = triH * 0.82f
            val shiftX = radius * 0.08f
            val playPath = Path().apply {
                moveTo(cx - triW / 2f + shiftX, cy - triH / 2f)
                lineTo(cx + triW / 2f + shiftX, cy)
                lineTo(cx - triW / 2f + shiftX, cy + triH / 2f)
                close()
            }
            canvas.drawPath(playPath, glyphPaint)
        }

        return bmp
    }
}

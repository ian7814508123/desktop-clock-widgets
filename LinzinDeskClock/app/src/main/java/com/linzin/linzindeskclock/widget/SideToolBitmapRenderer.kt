package com.linzin.linzindeskclock.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.linzin.linzindeskclock.data.UpcomingCalendarEvent
import com.linzin.linzindeskclock.data.WeatherInfo
import com.linzin.linzindeskclock.data.WidgetInstanceConfig
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 側邊小工具（天氣 / 日曆）離屏 Canvas → Bitmap 渲染器，
 * 讓實際桌面 Widget 與預覽畫面（SideWeatherWidget / SideDateWidget）呈現一致的圖示與排版。
 */
object SideToolBitmapRenderer {

    fun renderWeatherBitmap(
        weather: WeatherInfo?,
        config: WidgetInstanceConfig,
        widthPx: Int,
        heightPx: Int,
        compact: Boolean
    ): Bitmap {
        val w = widthPx.coerceIn(140, 800)
        val h = heightPx.coerceIn(80, 700)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val padX = w * 0.09f
        val padY = h * 0.08f

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        if (weather == null) {
            textPaint.textSize = minOf(w, h) * 0.24f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("--°", w / 2f, h * 0.48f, textPaint)
            textPaint.textSize = minOf(w, h) * 0.11f
            textPaint.color = Color.parseColor("#8E8E98")
            textPaint.typeface = Typeface.DEFAULT
            canvas.drawText(if (config.showWeather) "更新中..." else "未啟用", w / 2f, h * 0.68f, textPaint)
            return bmp
        }

        // 1. 頂部定位圖示 + 城市名
        val citySize = (h * (if (compact) 0.20f else 0.095f)).coerceIn(16f, 34f)
        val pinRadius = citySize * 0.32f
        val pinCx = padX + pinRadius
        val pinCy = padY + citySize * 0.62f
        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D0D0DA")
            style = Paint.Style.STROKE
            strokeWidth = (citySize * 0.11f).coerceAtLeast(2f)
        }
        canvas.drawCircle(pinCx, pinCy - pinRadius * 0.15f, pinRadius, pinPaint)

        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = citySize
        textPaint.color = Color.WHITE
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(weather.cityName.take(8), pinCx + pinRadius * 1.9f, padY + citySize * 0.92f, textPaint)

        // 2. 中央大溫度 + 向量天氣圖示
        val tempVal = if (config.isFahrenheit) (weather.currentTempC * 9f / 5f + 32f).roundToInt() else weather.currentTempC.roundToInt()
        val tempStr = "$tempVal°"
        val curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = curHour !in 6..17

        if (compact) {
            val bigTempSize = (h * 0.44f).coerceIn(26f, 64f)
            textPaint.textSize = bigTempSize
            canvas.drawText(tempStr, padX, h * 0.84f, textPaint)
            val iconSize = h * 0.42f
            drawWeatherGlyph(canvas, weather.currentWeatherCode, isNight, w - padX - iconSize * 0.55f, h * 0.62f, iconSize)
            return bmp
        }

        val bigTempSize = minOf(w * 0.34f, h * 0.26f).coerceIn(32f, 88f)
        textPaint.textSize = bigTempSize
        val midY = h * 0.52f
        canvas.drawText(tempStr, padX, midY + bigTempSize * 0.34f, textPaint)

        val iconSize = minOf(w * 0.34f, h * 0.26f)
        drawWeatherGlyph(canvas, weather.currentWeatherCode, isNight, w - padX - iconSize * 0.55f, midY, iconSize)

        // 3. 底部橫排 3~4 小時預報
        val hours = weather.hourlyList.take(3)
        if (hours.isNotEmpty()) {
            val colW = (w - padX * 2f) / hours.size
            val rowTopY = h * 0.72f
            val smallTempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (h * 0.085f).coerceIn(14f, 28f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2A2A34")
                strokeWidth = 2f
            }

            hours.forEachIndexed { idx, item ->
                val cx = padX + colW * idx + colW / 2f
                val hTemp = if (config.isFahrenheit) (item.tempC * 9f / 5f + 32f).roundToInt() else item.tempC.roundToInt()
                canvas.drawText("$hTemp°", cx, rowTopY, smallTempPaint)
                drawWeatherGlyph(
                    canvas = canvas,
                    code = item.weatherCode,
                    isNight = item.hourOfDay !in 6..17,
                    cx = cx,
                    cy = h * 0.85f,
                    size = minOf(colW * 0.58f, h * 0.13f)
                )
                if (idx > 0) {
                    val divX = padX + colW * idx
                    canvas.drawLine(divX, rowTopY - smallTempPaint.textSize * 0.7f, divX, h * 0.92f, dividerPaint)
                }
            }
        }

        return bmp
    }

    fun renderCalendarBitmap(
        events: List<UpcomingCalendarEvent>,
        widthPx: Int,
        heightPx: Int,
        compact: Boolean,
        accentColorInt: Int = Color.parseColor("#81C7D4")
    ): Bitmap {
        val w = widthPx.coerceIn(140, 800)
        val h = heightPx.coerceIn(80, 700)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val padX = w * 0.09f
        val padY = h * 0.08f
        val cal = Calendar.getInstance()
        val dayNum = cal.get(Calendar.DAY_OF_MONTH).toString()
        val dowMonth = SimpleDateFormat("EEE MMM", Locale.getDefault()).format(Date())

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            textSize = (h * (if (compact) 0.22f else 0.095f)).coerceIn(15f, 34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (h * (if (compact) 0.48f else 0.22f)).coerceIn(28f, 72f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText(dowMonth, padX, padY + headerPaint.textSize, headerPaint)
        canvas.drawText(dayNum, padX, padY + headerPaint.textSize + dayPaint.textSize * 1.02f, dayPaint)

        if (compact) return bmp

        // 迷你月曆網格（若無行程則顯示完整當月；有行程則下方列出最多 2 筆行程）
        if (events.isNotEmpty()) {
            var y = padY + headerPaint.textSize + dayPaint.textSize * 1.45f
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (h * 0.082f).coerceIn(14f, 26f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#9A9AA8")
                textSize = (h * 0.070f).coerceIn(12f, 22f)
            }
            events.take(2).forEach { ev ->
                canvas.drawText("• ${ev.title.take(12)}", padX, y, titlePaint)
                y += titlePaint.textSize * 1.15f
                canvas.drawText("  ${ev.timeLabel}", padX, y, timePaint)
                y += timePaint.textSize * 1.55f
            }
        } else {
            val gridTop = padY + headerPaint.textSize + dayPaint.textSize * 1.30f
            val cellW = (w - padX * 2f) / 7f
            val cellH = ((h - gridTop - padY) / 7f).coerceAtLeast(14f)
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = minOf(cellW * 0.56f, cellH * 0.65f).coerceIn(10f, 22f)
            }
            val headers = listOf("S", "M", "T", "W", "T", "F", "S")
            gridPaint.color = Color.parseColor("#8A8A96")
            headers.forEachIndexed { idx, s ->
                canvas.drawText(s, padX + cellW * idx + cellW / 2f, gridTop, gridPaint)
            }

            val today = cal.get(Calendar.DAY_OF_MONTH)
            val firstDayCal = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
            val startCol = firstDayCal.get(Calendar.DAY_OF_WEEK) - 1
            val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

            val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColorInt
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }

            for (d in 1..daysInMonth) {
                val slot = startCol + (d - 1)
                val row = slot / 7
                val col = slot % 7
                val cx = padX + cellW * col + cellW / 2f
                val cy = gridTop + cellH * (row + 1)
                if (d == today) {
                    canvas.drawCircle(cx, cy - gridPaint.textSize * 0.34f, minOf(cellW, cellH) * 0.42f, circlePaint)
                    gridPaint.color = accentColorInt
                } else {
                    gridPaint.color = Color.WHITE
                }
                canvas.drawText(d.toString(), cx, cy, gridPaint)
            }
        }

        return bmp
    }

    private fun drawWeatherGlyph(
        canvas: Canvas,
        code: Int,
        isNight: Boolean,
        cx: Float,
        cy: Float,
        size: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = size * 0.36f
        when (code) {
            0 -> {
                if (isNight) {
                    // 簡潔月亮圓
                    paint.color = Color.WHITE
                    canvas.drawCircle(cx, cy, r, paint)
                } else {
                    // 太陽
                    paint.color = Color.parseColor("#FFD54F")
                    canvas.drawCircle(cx, cy, r * 0.72f, paint)
                    paint.strokeWidth = (size * 0.06f).coerceAtLeast(2f)
                    paint.strokeCap = Paint.Cap.ROUND
                    for (i in 0 until 8) {
                        val a = i * PI / 4.0
                        canvas.drawLine(
                            cx + (cos(a) * r * 0.95f).toFloat(),
                            cy + (sin(a) * r * 0.95f).toFloat(),
                            cx + (cos(a) * r * 1.25f).toFloat(),
                            cy + (sin(a) * r * 1.25f).toFloat(),
                            paint
                        )
                    }
                }
            }
            in 1..3 -> {
                if (!isNight && code == 1) {
                    paint.color = Color.parseColor("#FFD54F")
                    canvas.drawCircle(cx + r * 0.35f, cy - r * 0.30f, r * 0.55f, paint)
                }
                drawCloud(canvas, cx, cy + r * 0.15f, size * 0.86f, Color.WHITE)
            }
            in 51..67, in 80..82 -> {
                drawCloud(canvas, cx, cy - r * 0.10f, size * 0.80f, Color.parseColor("#E0E6F0"))
                paint.color = Color.parseColor("#64B5F6")
                paint.strokeWidth = (size * 0.07f).coerceAtLeast(2f)
                paint.strokeCap = Paint.Cap.ROUND
                for (dx in listOf(-r * 0.45f, 0f, r * 0.45f)) {
                    canvas.drawLine(cx + dx, cy + r * 0.45f, cx + dx - r * 0.15f, cy + r * 0.88f, paint)
                }
            }
            else -> {
                drawCloud(canvas, cx, cy + r * 0.05f, size * 0.86f, Color.WHITE)
            }
        }
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, width: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val baseH = width * 0.36f
        val rect = RectF(cx - width * 0.44f, cy - baseH * 0.25f, cx + width * 0.44f, cy + baseH * 0.65f)
        canvas.drawRoundRect(rect, baseH * 0.45f, baseH * 0.45f, paint)
        canvas.drawCircle(cx - width * 0.16f, cy - baseH * 0.18f, width * 0.22f, paint)
        canvas.drawCircle(cx + width * 0.14f, cy - baseH * 0.05f, width * 0.17f, paint)
    }
}

package com.ian.deskclockwidgets.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * WCAG AA（4.5:1）自適應底板建議色系統：
 * 1. 依主色計算 WCAG 相對亮度 L（以 L = 0.18 為亮／暗分水嶺）。
 * 2. 轉為 HSL 並反轉明度＋適度降飽和＋色相微調（暗底冷偏 4°、亮底暖偏 4°）。
 * 3. 以 WCAG 對比度公式迴圈微調底板明度，保證對比度 >= 4.5:1。
 */
object SurfaceColorAdvisor {

    private const val LUMINANCE_THRESHOLD = 0.18
    private const val TARGET_CONTRAST_RATIO = 4.5
    private const val HUE_SHIFT_DEGREES = 4f
    private const val COOL_TARGET_HUE = 245f // 冷色（藍／紫）
    private const val WARM_TARGET_HUE = 50f  // 暖色（黃）

    /**
     * 依據前景／按鈕主色（ARGB），回傳 100% 不透明且符合 WCAG AA 4.5:1 對比度的建議底板色（ARGB）。
     */
    fun suggestSurfaceColor(foregroundArgb: Int, targetContrast: Double = TARGET_CONTRAST_RATIO): Int {
        val r = (foregroundArgb shr 16) and 0xFF
        val g = (foregroundArgb shr 8) and 0xFF
        val b = foregroundArgb and 0xFF

        val fgLuminance = relativeLuminance(r, g, b)
        val hsl = rgbToHsl(r, g, b)
        val isBrightForeground = fgLuminance > LUMINANCE_THRESHOLD

        // 步驟 2：自適應反轉 + 降飽和 + 色相微調（僅在主色具一定彩度時做色相微調，避免純灰產生色偏）
        val hasChroma = hsl[1] >= 0.06f
        val bgHue = if (hasChroma) {
            shiftHueToward(
                hue = hsl[0],
                targetHue = if (isBrightForeground) COOL_TARGET_HUE else WARM_TARGET_HUE,
                maxStepDegrees = HUE_SHIFT_DEGREES
            )
        } else {
            hsl[0]
        }
        val bgSat = if (isBrightForeground) {
            min(hsl[1] * 0.65f, 0.45f)
        } else {
            min(hsl[1] * 0.40f, 0.30f)
        }
        var bgLightness = if (isBrightForeground) 0.14f else 0.92f

        // 步驟 3：WCAG 對比度動態校準迴圈（每次 ±2% 明度，最多跑 7~10 次）
        var candidateArgb = hslToArgb(bgHue, bgSat, bgLightness)
        var ratio = contrastRatio(foregroundArgb, candidateArgb)
        var guard = 0
        while (ratio < targetContrast && guard < 25) {
            guard++
            bgLightness = if (isBrightForeground) {
                (bgLightness - 0.02f).coerceAtLeast(0f)
            } else {
                (bgLightness + 0.02f).coerceAtMost(1f)
            }
            candidateArgb = hslToArgb(bgHue, bgSat, bgLightness)
            ratio = contrastRatio(foregroundArgb, candidateArgb)
            if (bgLightness <= 0f || bgLightness >= 1f) break
        }

        // 極端中灰防護：若單側已到純黑／純白仍未達標，比較純黑與純白取對比度較高者
        if (ratio < targetContrast) {
            val blackRatio = contrastRatio(foregroundArgb, 0xFF000000.toInt())
            val whiteRatio = contrastRatio(foregroundArgb, 0xFFFFFFFF.toInt())
            candidateArgb = if (blackRatio >= whiteRatio) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }

        return candidateArgb
    }

    /**
     * 計算兩個不透明 ARGB 色彩的 WCAG 2.1 對比度（1.0 ~ 21.0）。
     */
    fun contrastRatio(argb1: Int, argb2: Int): Double {
        val l1 = relativeLuminance((argb1 shr 16) and 0xFF, (argb1 shr 8) and 0xFF, argb1 and 0xFF)
        val l2 = relativeLuminance((argb2 shr 16) and 0xFF, (argb2 shr 8) and 0xFF, argb2 and 0xFF)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * 計算 WCAG 相對亮度（0.0 純黑 ~ 1.0 純白）。
     */
    fun relativeLuminance(r: Int, g: Int, b: Int): Double {
        val rLin = linearizeChannel(r / 255.0)
        val gLin = linearizeChannel(g / 255.0)
        val bLin = linearizeChannel(b / 255.0)
        return 0.2126 * rLin + 0.7152 * gLin + 0.0722 * bLin
    }

    private fun linearizeChannel(cSrgb: Double): Double {
        return if (cSrgb <= 0.03928) {
            cSrgb / 12.92
        } else {
            ((cSrgb + 0.055) / 1.055).pow(2.4)
        }
    }

    private fun shiftHueToward(hue: Float, targetHue: Float, maxStepDegrees: Float): Float {
        var delta = (targetHue - hue + 540f) % 360f - 180f
        if (abs(delta) > maxStepDegrees) {
            delta = if (delta > 0f) maxStepDegrees else -maxStepDegrees
        }
        return ((hue + delta) % 360f + 360f) % 360f
    }

    private fun rgbToHsl(rInt: Int, gInt: Int, bInt: Int): FloatArray {
        val r = rInt / 255f
        val g = gInt / 255f
        val b = bInt / 255f
        val maxVal = max(r, max(g, b))
        val minVal = min(r, min(g, b))
        val delta = maxVal - minVal
        val l = (maxVal + minVal) / 2f

        if (delta == 0f) {
            return floatArrayOf(0f, 0f, l)
        }

        val s = delta / (1f - abs(2f * l - 1f))
        var h = when (maxVal) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        } * 60f
        if (h < 0f) h += 360f
        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun hslToArgb(h: Float, s: Float, l: Float): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val lig = l.coerceIn(0f, 1f)

        val c = (1f - abs(2f * lig - 1f)) * sat
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = lig - c / 2f

        val (r1, g1, b1) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

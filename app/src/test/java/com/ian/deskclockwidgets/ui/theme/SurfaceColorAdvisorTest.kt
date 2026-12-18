package com.ian.deskclockwidgets.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceColorAdvisorTest {

    @Test
    fun suggestedSurface_meetsWcagAA_acrossRepresentativeColors() {
        val testColors = listOf(
            0xFFF5D042.toInt(), // 亮黃
            0xFF81C7D4.toInt(), // 淺青
            0xFF1A365D.toInt(), // 深藍
            0xFF32253E.toInt(), // 深紫
            0xFFFFFFFF.toInt(), // 純白
            0xFF000000.toInt(), // 純黑
            0xFFEF5350.toInt(), // 紅
            0xFF5DAC81.toInt(), // 綠
            0xFF64B5F6.toInt(), // 藍
            0xFF808080.toInt(), // 中性灰
            0xFF39FF14.toInt()  // 螢光綠
        )

        testColors.forEach { fg ->
            val bg = SurfaceColorAdvisor.suggestSurfaceColor(fg)
            val ratio = SurfaceColorAdvisor.contrastRatio(fg, bg)
            assertTrue(
                "Expected WCAG AA >= 4.5 for #${Integer.toHexString(fg)}, got $ratio with bg #${Integer.toHexString(bg)}",
                ratio >= 4.5
            )
        }
    }

    @Test
    fun brightForegroundProducesDarkSurface_andDarkForegroundProducesLightSurface() {
        val brightYellow = 0xFFF5D042.toInt()
        val darkBlue = 0xFF1A365D.toInt()

        val darkSurface = SurfaceColorAdvisor.suggestSurfaceColor(brightYellow)
        val lightSurface = SurfaceColorAdvisor.suggestSurfaceColor(darkBlue)

        val darkLum = SurfaceColorAdvisor.relativeLuminance(
            (darkSurface shr 16) and 0xFF,
            (darkSurface shr 8) and 0xFF,
            darkSurface and 0xFF
        )
        val lightLum = SurfaceColorAdvisor.relativeLuminance(
            (lightSurface shr 16) and 0xFF,
            (lightSurface shr 8) and 0xFF,
            lightSurface and 0xFF
        )

        assertTrue("Bright yellow should produce a dark surface (L=$darkLum)", darkLum < 0.15)
        assertTrue("Dark blue should produce a light surface (L=$lightLum)", lightLum > 0.65)
    }
}

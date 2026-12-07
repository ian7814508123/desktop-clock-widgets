package com.linzin.linzindeskclock.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

data class WidgetDynamicPalette(
    val clockSurface: Color,
    val sideSurface: Color,
    val accent: Color,
    val accentArgb: Int
)

/**
 * 解析 Material 3 動態主題色（Android 12+ 讀取手機桌布系統取色；Android 11 以下退回優雅深藍灰 M3 配色）。
 */
fun resolveWidgetDynamicPalette(context: Context): WidgetDynamicPalette {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val scheme = dynamicDarkColorScheme(context)
        WidgetDynamicPalette(
            clockSurface = scheme.surfaceContainerHigh,
            sideSurface = scheme.surfaceContainer,
            accent = scheme.primary,
            accentArgb = scheme.primary.toArgb()
        )
    } else {
        val accent = Color(0xFF81C7D4)
        WidgetDynamicPalette(
            clockSurface = Color(0xFF1E242E),
            sideSurface = Color(0xFF171C24),
            accent = accent,
            accentArgb = accent.toArgb()
        )
    }
}

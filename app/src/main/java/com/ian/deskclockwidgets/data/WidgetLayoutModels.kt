package com.ian.deskclockwidgets.data

import org.json.JSONObject

/**
 * 桌面 Widget 模組化自由佈局元件定義。
 * 鬧鐘／計時器／碼錶／空閒微縮入口共用單一 TOOL_GROUP 槽位，避免切換狀態時重疊或錯位。
 */
enum class WidgetModuleType(
    val label: String,
    val minWidthFraction: Float,
    val minHeightFraction: Float
) {
    CLOCK("時鐘", 0.28f, 0.28f),
    DATE("日期", 0.18f, 0.10f),
    BATTERY("電量", 0.12f, 0.09f),
    TOOL_GROUP("工具狀態", 0.22f, 0.12f),
    SIDE_WIDGET("日曆／天氣", 0.22f, 0.30f)
}

/**
 * 相對於整個 Widget 可用區域的歸一化矩形座標（0f..1f）。
 */
data class ModuleBounds(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
) {
    fun clamped(minW: Float, minH: Float): ModuleBounds {
        val safeW = w.coerceIn(minW.coerceIn(0.08f, 1f), 1f)
        val safeH = h.coerceIn(minH.coerceIn(0.08f, 1f), 1f)
        val safeX = x.coerceIn(0f, (1f - safeW).coerceAtLeast(0f))
        val safeY = y.coerceIn(0f, (1f - safeH).coerceAtLeast(0f))
        return ModuleBounds(safeX, safeY, safeW, safeH)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("x", x.toDouble())
        put("y", y.toDouble())
        put("w", w.toDouble())
        put("h", h.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject?, fallback: ModuleBounds): ModuleBounds {
            if (obj == null) return fallback
            return ModuleBounds(
                x = obj.optDouble("x", fallback.x.toDouble()).toFloat(),
                y = obj.optDouble("y", fallback.y.toDouble()).toFloat(),
                w = obj.optDouble("w", fallback.w.toDouble()).toFloat(),
                h = obj.optDouble("h", fallback.h.toDouble()).toFloat()
            )
        }
    }
}

/**
 * 單一 Widget 的模組化自由佈局設定。
 */
data class WidgetModularLayout(
    val clock: ModuleBounds = ModuleBounds(0.0f, 0.0f, 0.68f, 1.0f),
    val date: ModuleBounds = ModuleBounds(0.03f, 0.80f, 0.34f, 0.16f),
    val battery: ModuleBounds = ModuleBounds(0.03f, 0.05f, 0.18f, 0.14f),
    val toolGroup: ModuleBounds = ModuleBounds(0.36f, 0.78f, 0.30f, 0.18f),
    val sideWidget: ModuleBounds = ModuleBounds(0.70f, 0.0f, 0.30f, 1.0f)
) {
    fun boundsFor(type: WidgetModuleType): ModuleBounds = when (type) {
        WidgetModuleType.CLOCK -> clock
        WidgetModuleType.DATE -> date
        WidgetModuleType.BATTERY -> battery
        WidgetModuleType.TOOL_GROUP -> toolGroup
        WidgetModuleType.SIDE_WIDGET -> sideWidget
    }

    fun withBounds(type: WidgetModuleType, bounds: ModuleBounds): WidgetModularLayout {
        val clamped = bounds.clamped(type.minWidthFraction, type.minHeightFraction)
        return when (type) {
            WidgetModuleType.CLOCK -> copy(clock = clamped)
            WidgetModuleType.DATE -> copy(date = clamped)
            WidgetModuleType.BATTERY -> copy(battery = clamped)
            WidgetModuleType.TOOL_GROUP -> copy(toolGroup = clamped)
            WidgetModuleType.SIDE_WIDGET -> copy(sideWidget = clamped)
        }
    }

    fun toJsonString(): String = JSONObject().apply {
        put("clock", clock.toJson())
        put("date", date.toJson())
        put("battery", battery.toJson())
        put("toolGroup", toolGroup.toJson())
        put("sideWidget", sideWidget.toJson())
    }.toString()

    companion object {
        fun pureClockPreset(): WidgetModularLayout = WidgetModularLayout(
            clock = ModuleBounds(0.0f, 0.0f, 1.0f, 1.0f),
            date = ModuleBounds(0.03f, 0.80f, 0.42f, 0.16f),
            battery = ModuleBounds(0.03f, 0.05f, 0.22f, 0.14f),
            toolGroup = ModuleBounds(0.54f, 0.78f, 0.43f, 0.18f),
            sideWidget = ModuleBounds(0.70f, 0.0f, 0.30f, 1.0f)
        )

        fun clockLeftSideRightPreset(): WidgetModularLayout = WidgetModularLayout(
            clock = ModuleBounds(0.0f, 0.0f, 0.68f, 1.0f),
            date = ModuleBounds(0.03f, 0.80f, 0.34f, 0.16f),
            battery = ModuleBounds(0.03f, 0.05f, 0.18f, 0.14f),
            toolGroup = ModuleBounds(0.36f, 0.78f, 0.30f, 0.18f),
            sideWidget = ModuleBounds(0.70f, 0.0f, 0.30f, 1.0f)
        )

        fun sideLeftClockRightPreset(): WidgetModularLayout = WidgetModularLayout(
            clock = ModuleBounds(0.32f, 0.0f, 0.68f, 1.0f),
            date = ModuleBounds(0.35f, 0.80f, 0.33f, 0.16f),
            battery = ModuleBounds(0.35f, 0.05f, 0.18f, 0.14f),
            toolGroup = ModuleBounds(0.67f, 0.78f, 0.30f, 0.18f),
            sideWidget = ModuleBounds(0.0f, 0.0f, 0.30f, 1.0f)
        )

        fun defaultFor(hasSideWidget: Boolean, sideOnLeft: Boolean = false): WidgetModularLayout = when {
            !hasSideWidget -> pureClockPreset()
            sideOnLeft -> sideLeftClockRightPreset()
            else -> clockLeftSideRightPreset()
        }

        fun fromJsonString(raw: String?, fallback: WidgetModularLayout = clockLeftSideRightPreset()): WidgetModularLayout {
            if (raw.isNullOrBlank()) return fallback
            return try {
                val obj = JSONObject(raw)
                WidgetModularLayout(
                    clock = ModuleBounds.fromJson(obj.optJSONObject("clock"), fallback.clock)
                        .clamped(WidgetModuleType.CLOCK.minWidthFraction, WidgetModuleType.CLOCK.minHeightFraction),
                    date = ModuleBounds.fromJson(obj.optJSONObject("date"), fallback.date)
                        .clamped(WidgetModuleType.DATE.minWidthFraction, WidgetModuleType.DATE.minHeightFraction),
                    battery = ModuleBounds.fromJson(obj.optJSONObject("battery"), fallback.battery)
                        .clamped(WidgetModuleType.BATTERY.minWidthFraction, WidgetModuleType.BATTERY.minHeightFraction),
                    toolGroup = ModuleBounds.fromJson(obj.optJSONObject("toolGroup"), fallback.toolGroup)
                        .clamped(WidgetModuleType.TOOL_GROUP.minWidthFraction, WidgetModuleType.TOOL_GROUP.minHeightFraction),
                    sideWidget = ModuleBounds.fromJson(obj.optJSONObject("sideWidget"), fallback.sideWidget)
                        .clamped(WidgetModuleType.SIDE_WIDGET.minWidthFraction, WidgetModuleType.SIDE_WIDGET.minHeightFraction)
                )
            } catch (_: Exception) {
                fallback
            }
        }
    }
}

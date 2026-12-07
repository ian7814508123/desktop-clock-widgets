package com.linzin.linzindeskclock.clock

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.linzin.linzindeskclock.R

/**
 * 時鐘大類（對應上下滑動分頁）
 */
enum class ClockCategory(val pageIndex: Int) {
    DIGITAL(0),
    ANALOG(1),
    FLIP(2);

    companion object {
        fun fromPageIndex(index: Int): ClockCategory {
            val normalized = ((index % entries.size) + entries.size) % entries.size
            return entries.first { it.pageIndex == normalized }
        }
    }
}

/**
 * 單一款錶盤規格定義。
 * 採用資料驅動結構，未來無論透過新版 APK 或 GitHub Tags 動態資源包新增錶盤，
 * 皆可透過同一介面供主 APP、Widget 編輯器與桌面 Widget 離屏渲染器共用。
 */
data class ClockFaceSpec(
    val id: String,
    val category: ClockCategory,
    val stylePrefix: String,
    val displayName: String,
    val backgroundColor: Color = Color.Black,
    val isBuiltIn: Boolean = true
)

/**
 * 統一錶盤註冊表與資源解析器。
 */
object ClockFaceRegistry {

    val digitalFaces: List<ClockFaceSpec> = listOf(
        ClockFaceSpec(
            id = "digital_tk",
            category = ClockCategory.DIGITAL,
            stylePrefix = "tk",
            displayName = "TK",
            backgroundColor = Color.Black
        ),
        ClockFaceSpec(
            id = "digital_ttn",
            category = ClockCategory.DIGITAL,
            stylePrefix = "ttn",
            displayName = "TTN",
            backgroundColor = Color.Black
        ),
        ClockFaceSpec(
            id = "digital_rafm",
            category = ClockCategory.DIGITAL,
            stylePrefix = "rafm",
            displayName = "RAFM",
            backgroundColor = Color.Black
        )
    )

    val analogFaces: List<ClockFaceSpec> = listOf(
        ClockFaceSpec(
            id = "analog_abw",
            category = ClockCategory.ANALOG,
            stylePrefix = "abw",
            displayName = "ABW",
            backgroundColor = Color(0xFFEED55E)
        ),
        ClockFaceSpec(
            id = "analog_oet",
            category = ClockCategory.ANALOG,
            stylePrefix = "oet",
            displayName = "OET",
            backgroundColor = Color(0xFF0D0D11)
        ),
        ClockFaceSpec(
            id = "analog_zmg",
            category = ClockCategory.ANALOG,
            stylePrefix = "zmg",
            displayName = "ZMG",
            backgroundColor = Color(0xFF161413)
        )
    )

    val flipFaces: List<ClockFaceSpec> = listOf(
        ClockFaceSpec(
            id = "flip_pp",
            category = ClockCategory.FLIP,
            stylePrefix = "pp",
            displayName = "PP",
            backgroundColor = Color.Black
        ),
        ClockFaceSpec(
            id = "flip_fft",
            category = ClockCategory.FLIP,
            stylePrefix = "fft",
            displayName = "FFT",
            backgroundColor = Color.Black
        )
    )

    fun facesFor(category: ClockCategory): List<ClockFaceSpec> = when (category) {
        ClockCategory.DIGITAL -> digitalFaces
        ClockCategory.ANALOG -> analogFaces
        ClockCategory.FLIP -> flipFaces
    }

    fun getFace(category: ClockCategory, styleIndex: Int): ClockFaceSpec {
        val list = facesFor(category)
        val safeIdx = ((styleIndex % list.size) + list.size) % list.size
        return list[safeIdx]
    }

    @DrawableRes
    fun getDigitalDigitDrawable(char: Char, stylePrefix: String): Int? = when (stylePrefix) {
        "tk" -> when (char) {
            '0' -> R.drawable.tk_0
            '1' -> R.drawable.tk_1
            '2' -> R.drawable.tk_2
            '3' -> R.drawable.tk_3
            '4' -> R.drawable.tk_4
            '5' -> R.drawable.tk_5
            '6' -> R.drawable.tk_6
            '7' -> R.drawable.tk_7
            '8' -> R.drawable.tk_8
            '9' -> R.drawable.tk_9
            ':' -> R.drawable.tk_cl
            else -> null
        }
        "ttn" -> when (char) {
            '0' -> R.drawable.ttn_0
            '1' -> R.drawable.ttn_1
            '2' -> R.drawable.ttn_2
            '3' -> R.drawable.ttn_3
            '4' -> R.drawable.ttn_4
            '5' -> R.drawable.ttn_5
            '6' -> R.drawable.ttn_6
            '7' -> R.drawable.ttn_7
            '8' -> R.drawable.ttn_8
            '9' -> R.drawable.ttn_9
            ':' -> R.drawable.ttn_cl
            else -> null
        }
        "rafm" -> when (char) {
            '0' -> R.drawable.rafm_0
            '1' -> R.drawable.rafm_1
            '2' -> R.drawable.rafm_2
            '3' -> R.drawable.rafm_3
            '4' -> R.drawable.rafm_4
            '5' -> R.drawable.rafm_5
            '6' -> R.drawable.rafm_6
            '7' -> R.drawable.rafm_7
            '8' -> R.drawable.rafm_8
            '9' -> R.drawable.rafm_9
            ':' -> R.drawable.rafm_cl
            else -> null
        }
        else -> null
    }

    @DrawableRes
    fun getDigitalAmPmDrawable(isAM: Boolean, stylePrefix: String): Int = when (stylePrefix) {
        "tk" -> if (isAM) R.drawable.tk_am else R.drawable.tk_pm
        "ttn" -> if (isAM) R.drawable.ttn_am else R.drawable.ttn_pm
        "rafm" -> if (isAM) R.drawable.rafm_am else R.drawable.rafm_pm
        else -> if (isAM) R.drawable.tk_am else R.drawable.tk_pm
    }

    /** 回傳類比錶盤 12, 6, 3, 9 四個方位的向量圖資源 */
    fun getAnalogCardinalDrawables(styleIndex: Int): List<Int> = when (styleIndex % analogFaces.size) {
        0 -> listOf(R.drawable.abw_12, R.drawable.abw_6, R.drawable.abw_3, R.drawable.abw_9)
        1 -> listOf(R.drawable.oet_12, R.drawable.oet_6, R.drawable.oet_3, R.drawable.oet_9)
        else -> listOf(R.drawable.zmg_12, R.drawable.zmg_6, R.drawable.zmg_3, R.drawable.zmg_9)
    }

    @DrawableRes
    fun getFlipDigitDrawable(char: Char, isTop: Boolean, stylePrefix: String = "pp"): Int? = when (stylePrefix) {
        "fft" -> when (char) {
            '0' -> if (isTop) R.drawable.fft_0_u else R.drawable.fft_0_d
            '1' -> if (isTop) R.drawable.fft_1_u else R.drawable.fft_1_d
            '2' -> if (isTop) R.drawable.fft_2_u else R.drawable.fft_2_d
            '3' -> if (isTop) R.drawable.fft_3_u else R.drawable.fft_3_d
            '4' -> if (isTop) R.drawable.fft_4_u else R.drawable.fft_4_d
            '5' -> if (isTop) R.drawable.fft_5_u else R.drawable.fft_5_d
            '6' -> if (isTop) R.drawable.fft_6_u else R.drawable.fft_6_d
            '7' -> if (isTop) R.drawable.fft_7_u else R.drawable.fft_7_d
            '8' -> if (isTop) R.drawable.fft_8_u else R.drawable.fft_8_d
            '9' -> if (isTop) R.drawable.fft_9_u else R.drawable.fft_9_d
            else -> null
        }
        else -> when (char) {
            '0' -> if (isTop) R.drawable.pp_0_u else R.drawable.pp_0_d
            '1' -> if (isTop) R.drawable.pp_1_u else R.drawable.pp_1_d
            '2' -> if (isTop) R.drawable.pp_2_u else R.drawable.pp_2_d
            '3' -> if (isTop) R.drawable.pp_3_u else R.drawable.pp_3_d
            '4' -> if (isTop) R.drawable.pp_4_u else R.drawable.pp_4_d
            '5' -> if (isTop) R.drawable.pp_5_u else R.drawable.pp_5_d
            '6' -> if (isTop) R.drawable.pp_6_u else R.drawable.pp_6_d
            '7' -> if (isTop) R.drawable.pp_7_u else R.drawable.pp_7_d
            '8' -> if (isTop) R.drawable.pp_8_u else R.drawable.pp_8_d
            '9' -> if (isTop) R.drawable.pp_9_u else R.drawable.pp_9_d
            else -> null
        }
    }

    @DrawableRes
    fun getFlipColonDrawable(stylePrefix: String): Int = when (stylePrefix) {
        "fft" -> R.drawable.ftt_cl
        else -> R.drawable.pp_cl
    }

    @DrawableRes
    fun getFlipAmPmDrawable(isAM: Boolean, stylePrefix: String): Int = when (stylePrefix) {
        "fft" -> if (isAM) R.drawable.fft_am else R.drawable.fft_pm
        else -> if (isAM) R.drawable.pp_am else R.drawable.pp_pm
    }
}

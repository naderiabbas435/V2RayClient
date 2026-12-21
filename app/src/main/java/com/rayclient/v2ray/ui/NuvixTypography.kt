package com.rayclient.v2ray.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as SysFont
import android.graphics.fonts.FontFamily as SysFontFamily
import android.graphics.fonts.FontStyle
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rayclient.v2ray.R

enum class PersianFont(val label: String) {
    VAZIRMATN("Vazirmatn"),
    ESTEDAD("Estedad")
}

enum class EnglishFont(val label: String) {
    MANROPE("Manrope"),
    PLUS_JAKARTA_SANS("Plus Jakarta Sans"),
    ROBOTO("Roboto"),
    IBM_PLEX_SANS("IBM Plex Sans")
}

enum class DarkPalette(val label: String) {
    NAVY("Midnight Navy"),
    EMERALD("Emerald Slate")
}

/**
 * Unified Dual-Script Typography System for Nuvix VPN.
 * Supports independent selection of English (Latin/Digits) and Persian (Arabic) fonts
 * with weights 400, 500, 600, 700.
 */
object NuvixTypography {
    val FONT_SCALE_OPTIONS: List<Int> = listOf(85, 90, 100, 110, 120, 130)

    private fun englishRes(font: EnglishFont, weight: Int): Int = when (font) {
        EnglishFont.MANROPE -> when (weight) {
            FontStyle.FONT_WEIGHT_MEDIUM -> R.font.manrope_medium
            FontStyle.FONT_WEIGHT_SEMI_BOLD -> R.font.manrope_semibold
            FontStyle.FONT_WEIGHT_BOLD -> R.font.manrope_bold
            else -> R.font.manrope_regular
        }
        EnglishFont.PLUS_JAKARTA_SANS -> when (weight) {
            FontStyle.FONT_WEIGHT_MEDIUM -> R.font.plus_jakarta_sans_medium
            FontStyle.FONT_WEIGHT_SEMI_BOLD -> R.font.plus_jakarta_sans_semibold
            FontStyle.FONT_WEIGHT_BOLD -> R.font.plus_jakarta_sans_bold
            else -> R.font.plus_jakarta_sans_regular
        }
        EnglishFont.ROBOTO -> when (weight) {
            FontStyle.FONT_WEIGHT_MEDIUM -> R.font.roboto_medium
            FontStyle.FONT_WEIGHT_SEMI_BOLD -> R.font.roboto_semibold
            FontStyle.FONT_WEIGHT_BOLD -> R.font.roboto_bold
            else -> R.font.roboto_regular
        }
        EnglishFont.IBM_PLEX_SANS -> when (weight) {
            FontStyle.FONT_WEIGHT_MEDIUM -> R.font.ibm_plex_sans_medium
            FontStyle.FONT_WEIGHT_SEMI_BOLD -> R.font.ibm_plex_sans_semibold
            FontStyle.FONT_WEIGHT_BOLD -> R.font.ibm_plex_sans_bold
            else -> R.font.ibm_plex_sans_regular
        }
    }

    private fun persianRes(font: PersianFont, weight: Int): Int = when (font) {
        PersianFont.VAZIRMATN -> when (weight) {
            FontStyle.FONT_WEIGHT_MEDIUM -> R.font.vazirmatn_medium
            FontStyle.FONT_WEIGHT_SEMI_BOLD -> R.font.vazirmatn_semibold
            FontStyle.FONT_WEIGHT_BOLD -> R.font.vazirmatn_bold
            else -> R.font.vazirmatn_regular
        }
        PersianFont.ESTEDAD -> when (weight) {
            FontStyle.FONT_WEIGHT_MEDIUM -> R.font.estedad_medium
            FontStyle.FONT_WEIGHT_SEMI_BOLD -> R.font.estedad_semibold
            FontStyle.FONT_WEIGHT_BOLD -> R.font.estedad_bold
            else -> R.font.estedad_regular
        }
    }

    private fun composePersianFamily(font: PersianFont): FontFamily = FontFamily(
        Font(persianRes(font, FontStyle.FONT_WEIGHT_NORMAL), FontWeight.Normal),
        Font(persianRes(font, FontStyle.FONT_WEIGHT_MEDIUM), FontWeight.Medium),
        Font(persianRes(font, FontStyle.FONT_WEIGHT_SEMI_BOLD), FontWeight.SemiBold),
        Font(persianRes(font, FontStyle.FONT_WEIGHT_BOLD), FontWeight.Bold)
    )

    private fun buildMergedFamily(
        context: Context,
        weight: Int,
        englishFont: EnglishFont,
        persianFont: PersianFont
    ): Typeface? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val style = FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)
            val latinFont = SysFont.Builder(context.resources, englishRes(englishFont, weight))
                .setWeight(weight)
                .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            val faFont = SysFont.Builder(context.resources, persianRes(persianFont, weight))
                .setWeight(weight)
                .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            val latinFamily = SysFontFamily.Builder(latinFont).build()
            val faFamily = SysFontFamily.Builder(faFont).build()
            Typeface.CustomFallbackBuilder(latinFamily)
                .addCustomFallback(faFamily)
                .setStyle(style)
                .build()
        }.getOrNull()
    }

    fun buildTypography(
        context: Context,
        englishFont: EnglishFont = EnglishFont.PLUS_JAKARTA_SANS,
        persianFont: PersianFont = PersianFont.VAZIRMATN
    ): Typography {
        val fallbackFamily = composePersianFamily(persianFont)
        val fRegular = buildMergedFamily(context, FontStyle.FONT_WEIGHT_NORMAL, englishFont, persianFont)?.let { FontFamily(it) } ?: fallbackFamily
        val fMedium = buildMergedFamily(context, FontStyle.FONT_WEIGHT_MEDIUM, englishFont, persianFont)?.let { FontFamily(it) } ?: fallbackFamily
        val fSemiBold = buildMergedFamily(context, FontStyle.FONT_WEIGHT_SEMI_BOLD, englishFont, persianFont)?.let { FontFamily(it) } ?: fallbackFamily
        val fBold = buildMergedFamily(context, FontStyle.FONT_WEIGHT_BOLD, englishFont, persianFont)?.let { FontFamily(it) } ?: fallbackFamily

        return Typography(
            displayLarge = TextStyle(fontFamily = fBold, fontWeight = FontWeight.Bold, fontSize = 57.sp, lineHeight = 68.sp, letterSpacing = 0.sp),
            displayMedium = TextStyle(fontFamily = fBold, fontWeight = FontWeight.Bold, fontSize = 45.sp, lineHeight = 56.sp, letterSpacing = 0.sp),
            displaySmall = TextStyle(fontFamily = fBold, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 46.sp, letterSpacing = 0.sp),
            headlineLarge = TextStyle(fontFamily = fBold, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 42.sp, letterSpacing = 0.sp),
            headlineMedium = TextStyle(fontFamily = fSemiBold, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 38.sp, letterSpacing = 0.sp),
            headlineSmall = TextStyle(fontFamily = fSemiBold, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 34.sp, letterSpacing = 0.sp),
            titleLarge = TextStyle(fontFamily = fBold, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp, letterSpacing = 0.sp),
            titleMedium = TextStyle(fontFamily = fSemiBold, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
            titleSmall = TextStyle(fontFamily = fMedium, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
            bodyLarge = TextStyle(fontFamily = fRegular, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp, letterSpacing = 0.sp),
            bodyMedium = TextStyle(fontFamily = fRegular, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
            bodySmall = TextStyle(fontFamily = fRegular, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 19.sp, letterSpacing = 0.sp),
            labelLarge = TextStyle(fontFamily = fMedium, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
            labelMedium = TextStyle(fontFamily = fMedium, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
            labelSmall = TextStyle(fontFamily = fMedium, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.sp)
        )
    }
}

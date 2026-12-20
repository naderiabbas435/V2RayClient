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

/**
 * Dual-script typography for Nuvix VPN:
 * - English / Latin / Digits: Manrope
 * - Persian / Arabic: Vazirmatn
 *
 * On Android 10+ (API 29+), uses CustomFallbackBuilder so mixed Persian+English
 * strings render each glyph with its exact native typeface inside a single Text node.
 */
object NuvixTypography {
    val ManropeFamily: FontFamily = FontFamily(
        Font(R.font.manrope_regular, FontWeight.Normal),
        Font(R.font.manrope_medium, FontWeight.Medium),
        Font(R.font.manrope_semibold, FontWeight.SemiBold),
        Font(R.font.manrope_bold, FontWeight.Bold)
    )

    val VazirmatnFamily: FontFamily = FontFamily(
        Font(R.font.vazirmatn_regular, FontWeight.Normal),
        Font(R.font.vazirmatn_medium, FontWeight.Medium),
        Font(R.font.vazirmatn_semibold, FontWeight.SemiBold),
        Font(R.font.vazirmatn_bold, FontWeight.Bold)
    )

    private fun buildMergedFamily(context: Context, weight: Int, resLatin: Int, resVazir: Int): Typeface? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val style = FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)
            val latinFont = SysFont.Builder(context.resources, resLatin)
                .setWeight(weight)
                .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            val vazirFont = SysFont.Builder(context.resources, resVazir)
                .setWeight(weight)
                .setSlant(FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            val latinFamily = SysFontFamily.Builder(latinFont).build()
            val vazirFamily = SysFontFamily.Builder(vazirFont).build()
            Typeface.CustomFallbackBuilder(latinFamily)
                .addCustomFallback(vazirFamily)
                .setStyle(style)
                .build()
        }.getOrNull()
    }

    fun buildTypography(context: Context): Typography {
        val regular = buildMergedFamily(context, FontStyle.FONT_WEIGHT_NORMAL, R.font.manrope_regular, R.font.vazirmatn_regular)
        val medium = buildMergedFamily(context, FontStyle.FONT_WEIGHT_MEDIUM, R.font.manrope_medium, R.font.vazirmatn_medium)
        val semiBold = buildMergedFamily(context, FontStyle.FONT_WEIGHT_SEMI_BOLD, R.font.manrope_semibold, R.font.vazirmatn_semibold)
        val bold = buildMergedFamily(context, FontStyle.FONT_WEIGHT_BOLD, R.font.manrope_bold, R.font.vazirmatn_bold)

        val fRegular = regular?.let { FontFamily(it) } ?: VazirmatnFamily
        val fMedium = medium?.let { FontFamily(it) } ?: VazirmatnFamily
        val fSemiBold = semiBold?.let { FontFamily(it) } ?: VazirmatnFamily
        val fBold = bold?.let { FontFamily(it) } ?: VazirmatnFamily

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

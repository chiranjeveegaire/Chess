package com.example.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable

enum class AppTheme(val label: String, val isLightBars: Boolean) {
    LIGHT("Light", true),
    DARK("Dark", false),
    EYE_PROTECTION("Eye Care", true)
}

/**
 * Palette bundle supporting Light, Dark, and warm Eye Protection modes.
 */
data class ThemePalette(
    val theme: AppTheme,
    val bgTop: Int,
    val bgMid: Int,
    val bgBottom: Int,
    val sqLight: Int,
    val sqDark: Int,
    val sqSelected: Int,
    val sqLastMove: Int,
    val legalDot: Int,
    val legalDotRing: Int,
    val checkGlow: Int,
    val checkFade: Int,
    val checkBorder: Int,
    val boardFrameOuter: Int,
    val boardFrameInner: Int,
    val glassFill: Int,
    val glassFillStrong: Int,
    val dialogFill: Int,
    val glassBorder: Int,
    val glassBorderStrong: Int,
    val ripple: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accentPrimary: Int,
    val accentOnPrimary: Int,
    val whitePieceTop: Int,
    val whitePieceBot: Int,
    val whitePieceStroke: Int,
    val whitePieceDetail: Int,
    val blackPieceTop: Int,
    val blackPieceBot: Int,
    val blackPieceStroke: Int,
    val blackPieceDetail: Int,
    val backdropGrid: Int,
    val backdropGlowInner: Int,
    val backdropGlowMid: Int
)

/**
 * Centralized theme manager & lightweight hairline drawable builders.
 */
object GlassTheme {
    private val DARK_PALETTE = ThemePalette(
        theme = AppTheme.DARK,
        bgTop = 0xFF141414.toInt(),
        bgMid = 0xFF0E0E0E.toInt(),
        bgBottom = 0xFF090909.toInt(),
        sqLight = 0xFFECECEC.toInt(),
        sqDark = 0xFF6B6B6B.toInt(),
        sqSelected = 0x80202020.toInt(),
        sqLastMove = 0x55A8A8A8.toInt(),
        legalDot = 0xC4181818.toInt(),
        legalDotRing = 0xD8FFFFFF.toInt(),
        checkGlow = 0xE60A0A0A.toInt(),
        checkFade = 0x00262626,
        checkBorder = 0xFFFFFFFF.toInt(),
        boardFrameOuter = 0xFF1F1F1F.toInt(),
        boardFrameInner = 0xFF424242.toInt(),
        glassFill = 0x12FFFFFF.toInt(),
        glassFillStrong = 0x1EFFFFFF.toInt(),
        dialogFill = 0xF2151515.toInt(),
        glassBorder = 0x26FFFFFF.toInt(),
        glassBorderStrong = 0x66FFFFFF.toInt(),
        ripple = 0x2BFFFFFF.toInt(),
        textPrimary = 0xFFF5F5F5.toInt(),
        textSecondary = 0xFFB0B0B0.toInt(),
        textMuted = 0xFF7A7A7A.toInt(),
        accentPrimary = 0xFFF2F2F2.toInt(),
        accentOnPrimary = 0xFF0D0D0D.toInt(),
        whitePieceTop = 0xFFFFFFFF.toInt(),
        whitePieceBot = 0xFFD9D9D9.toInt(),
        whitePieceStroke = 0xFF141414.toInt(),
        whitePieceDetail = 0xFF2B2B2B.toInt(),
        blackPieceTop = 0xFF333333.toInt(),
        blackPieceBot = 0xFF0D0D0D.toInt(),
        blackPieceStroke = 0xFF050505.toInt(),
        blackPieceDetail = 0xFFDEDEDE.toInt(),
        backdropGrid = 0x0CFFFFFF,
        backdropGlowInner = 0x16FFFFFF,
        backdropGlowMid = 0x08FFFFFF
    )

    private val LIGHT_PALETTE = ThemePalette(
        theme = AppTheme.LIGHT,
        bgTop = 0xFFFAFAFA.toInt(),
        bgMid = 0xFFF3F3F3.toInt(),
        bgBottom = 0xFFECECEC.toInt(),
        sqLight = 0xFFF8F8F8.toInt(),
        sqDark = 0xFF9C9C9C.toInt(),
        sqSelected = 0x55202020.toInt(),
        sqLastMove = 0x487A7A7A.toInt(),
        legalDot = 0xBF1A1A1A.toInt(),
        legalDotRing = 0xE6FFFFFF.toInt(),
        checkGlow = 0xCC121212.toInt(),
        checkFade = 0x00121212,
        checkBorder = 0xFF000000.toInt(),
        boardFrameOuter = 0xFFDADADA.toInt(),
        boardFrameInner = 0xFFB0B0B0.toInt(),
        glassFill = 0xD8FFFFFF.toInt(),
        glassFillStrong = 0xF2FFFFFF.toInt(),
        dialogFill = 0xFAFFFFFF.toInt(),
        glassBorder = 0x1F000000.toInt(),
        glassBorderStrong = 0x52000000.toInt(),
        ripple = 0x1F000000.toInt(),
        textPrimary = 0xFF121212.toInt(),
        textSecondary = 0xFF4F4F4F.toInt(),
        textMuted = 0xFF7B7B7B.toInt(),
        accentPrimary = 0xFF141414.toInt(),
        accentOnPrimary = 0xFFFFFFFF.toInt(),
        whitePieceTop = 0xFFFFFFFF.toInt(),
        whitePieceBot = 0xFFE0E0E0.toInt(),
        whitePieceStroke = 0xFF161616.toInt(),
        whitePieceDetail = 0xFF343434.toInt(),
        blackPieceTop = 0xFF343434.toInt(),
        blackPieceBot = 0xFF101010.toInt(),
        blackPieceStroke = 0xFF080808.toInt(),
        blackPieceDetail = 0xFFDADADA.toInt(),
        backdropGrid = 0x0B000000,
        backdropGlowInner = 0x10000000,
        backdropGlowMid = 0x05000000
    )

    private val EYE_CARE_PALETTE = ThemePalette(
        theme = AppTheme.EYE_PROTECTION,
        bgTop = 0xFFF3EAD7.toInt(),
        bgMid = 0xFFECE0C8.toInt(),
        bgBottom = 0xFFE4D5B8.toInt(),
        sqLight = 0xFFEEE3CB.toInt(),
        sqDark = 0xFFB39E7F.toInt(),
        sqSelected = 0x664D3E2B.toInt(),
        sqLastMove = 0x4C8C7352.toInt(),
        legalDot = 0xC43B3022.toInt(),
        legalDotRing = 0xCCF7F0E0.toInt(),
        checkGlow = 0xCC3A281A.toInt(),
        checkFade = 0x003A281A,
        checkBorder = 0xFF2B1E12.toInt(),
        boardFrameOuter = 0xFFD4C3A3.toInt(),
        boardFrameInner = 0xFFA99473.toInt(),
        glassFill = 0xB8FAF3E5.toInt(),
        glassFillStrong = 0xE6FCF7EC.toInt(),
        dialogFill = 0xFAF6EFE0.toInt(),
        glassBorder = 0x265C4B33.toInt(),
        glassBorderStrong = 0x5C5C4B33.toInt(),
        ripple = 0x225C4B33.toInt(),
        textPrimary = 0xFF2E2419.toInt(),
        textSecondary = 0xFF5D4D3B.toInt(),
        textMuted = 0xFF83715B.toInt(),
        accentPrimary = 0xFF3A2E20.toInt(),
        accentOnPrimary = 0xFFFAF2E2.toInt(),
        whitePieceTop = 0xFFFAF3E4.toInt(),
        whitePieceBot = 0xFFD9C9AB.toInt(),
        whitePieceStroke = 0xFF2C2217.toInt(),
        whitePieceDetail = 0xFF4A3B2B.toInt(),
        blackPieceTop = 0xFF463B2F.toInt(),
        blackPieceBot = 0xFF1F1913.toInt(),
        blackPieceStroke = 0xFF140F0B.toInt(),
        blackPieceDetail = 0xFFD8C9B0.toInt(),
        backdropGrid = 0x0E4A3B28,
        backdropGlowInner = 0x168A6E45,
        backdropGlowMid = 0x068A6E45
    )

    var current: ThemePalette = DARK_PALETTE
        private set

    fun paletteFor(theme: AppTheme): ThemePalette = when (theme) {
        AppTheme.LIGHT -> LIGHT_PALETTE
        AppTheme.DARK -> DARK_PALETTE
        AppTheme.EYE_PROTECTION -> EYE_CARE_PALETTE
    }

    fun applyTheme(theme: AppTheme) {
        current = paletteFor(theme)
    }

    fun appBackground(): Drawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(current.bgTop, current.bgMid, current.bgBottom)
    )

    fun glassCard(
        radiusPx: Float,
        fillColor: Int = current.glassFill,
        strokeColor: Int = current.glassBorder,
        strokeWidthPx: Int = 1
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }

    fun glassButton(
        radiusPx: Float,
        fillColor: Int = current.glassFillStrong,
        strokeColor: Int = current.glassBorder,
        strokeWidthPx: Int = 1
    ): Drawable {
        val base = glassCard(radiusPx, fillColor, strokeColor, strokeWidthPx)
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(current.ripple), base, mask)
    }

    fun primaryButton(radiusPx: Float): Drawable {
        val accent = current.accentPrimary
        val lightBars = current.theme.isLightBars
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(accent)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.BLACK)
        }
        val rippleTint = if (lightBars) 0x2BFFFFFF else 0x28000000
        return RippleDrawable(ColorStateList.valueOf(rippleTint), base, mask)
    }

    fun badgeCircle(fillColor: Int, strokeColor: Int = current.glassBorder, strokeWidthPx: Int = 2): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            setStroke(strokeWidthPx, strokeColor)
        }
}

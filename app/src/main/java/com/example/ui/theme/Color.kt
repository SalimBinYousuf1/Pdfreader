package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val key: String) {
    LIGHT("light"),
    DARK("dark"),
    SOFT_NEUMORPHIC("soft_neumorphic");

    fun next(): AppThemeMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    fun previous(): AppThemeMode {
        val all = entries
        return all[(ordinal - 1 + all.size) % all.size]
    }

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

@Immutable
data class SaWLimPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val shadowAmbient: Color,
    val shadowCoral: Color,
    val neuShadowDark: Color,
    val neuShadowLight: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val pdfRed: Color,
    val pdfRedDark: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val searchFill: Color,
    val permissionFill: Color,
    val star: Color,
    val starOutline: Color,
    val stickyYellow: Color,
    val selectionBlue: Color,
    val pageMuted: Color,
    val auroraPink: Color,
    val auroraCoral: Color,
    val scrim: Color,
    val homeIconTile: Color,
    val promoBannerStart: Color,
    val promoBannerEnd: Color,
    val crownCircle: Color
)

private val LightPalette = SaWLimPalette(
    background = Color(0xFFF6F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    shadowAmbient = Color(0x1A000000),
    shadowCoral = Color(0x40FF4A3D),
    neuShadowDark = Color(0x24000000),
    neuShadowLight = Color(0xFFFFFFFF),
    gradientStart = Color(0xFFFF8A4C),
    gradientEnd = Color(0xFFE8193C),
    pdfRed = Color(0xFFE5322D),
    pdfRedDark = Color(0xFFC41E22),
    textPrimary = Color(0xFF111118),
    textSecondary = Color(0xFF6B6B7A),
    textTertiary = Color(0xFF9A9AA8),
    divider = Color(0xFFE6E6EE),
    searchFill = Color(0xFFEEEEF3),
    permissionFill = Color(0xFFEFEFF4),
    star = Color(0xFFFFB800),
    starOutline = Color(0xFFB8B8C4),
    stickyYellow = Color(0xFFFEF3C7),
    selectionBlue = Color(0xFF2563EB),
    pageMuted = Color(0xCC3B3B48),
    auroraPink = Color(0xFFFFD9D0),
    auroraCoral = Color(0xFFFFB59C),
    scrim = Color(0x66000000),
    homeIconTile = Color(0xFFFFE4DA),
    promoBannerStart = Color(0xFFFFF1EB),
    promoBannerEnd = Color(0xFFFFD9D0),
    crownCircle = Color(0xFFFFF4D6)
)

private val DarkPalette = SaWLimPalette(
    background = Color(0xFF0E1117),
    surface = Color(0xFF171C26),
    surfaceElevated = Color(0xFF1E2432),
    shadowAmbient = Color(0x99000000),
    shadowCoral = Color(0x4DFF3B5C),
    neuShadowDark = Color(0xAA000000),
    neuShadowLight = Color(0x1AFFFFFF),
    gradientStart = Color(0xFFFF7A45),
    gradientEnd = Color(0xFFFF3355),
    pdfRed = Color(0xFFEF4444),
    pdfRedDark = Color(0xFFB91C1C),
    textPrimary = Color(0xFFF1F4F9),
    textSecondary = Color(0xFF9CA5B8),
    textTertiary = Color(0xFF687285),
    divider = Color(0xFF272E3E),
    searchFill = Color(0xFF11151E),
    permissionFill = Color(0xFF1B212E),
    star = Color(0xFFFBBF24),
    starOutline = Color(0xFF566074),
    stickyYellow = Color(0xFF42361B),
    selectionBlue = Color(0xFF60A5FA),
    pageMuted = Color(0xDD1E2432),
    auroraPink = Color(0x44E8193C),
    auroraCoral = Color(0x33FF8A4C),
    scrim = Color(0x99000000),
    homeIconTile = Color(0xFF232938),
    promoBannerStart = Color(0xFF212636),
    promoBannerEnd = Color(0xFF2B2030),
    crownCircle = Color(0xFF2B2618)
)

private val SoftNeumorphicPalette = SaWLimPalette(
    background = Color(0xFFE0E5EC),
    surface = Color(0xFFE0E5EC),
    surfaceElevated = Color(0xFFE6EBF2),
    shadowAmbient = Color(0x99A3B1C6),
    shadowCoral = Color(0x554D7CFE),
    neuShadowDark = Color(0x99A3B1C6),   // rgba(163, 177, 198, 0.6)
    neuShadowLight = Color(0xCCFFFFFF),  // rgba(255, 255, 255, 0.8)
    gradientStart = Color(0xFF6B93FF),
    gradientEnd = Color(0xFF4D7CFE),     // --accent: #4d7cfe
    pdfRed = Color(0xFFE5322D),
    pdfRedDark = Color(0xFFC41E22),
    textPrimary = Color(0xFF31344B),     // --text: #31344b
    textSecondary = Color(0xFF6D7587),   // --muted: #6d7587
    textTertiary = Color(0xFF8C94A8),
    divider = Color(0xFFC8D0DC),
    searchFill = Color(0xFFE0E5EC),
    permissionFill = Color(0xFFE0E5EC),
    star = Color(0xFFF59E0B),
    starOutline = Color(0xFF949EB2),
    stickyYellow = Color(0xFFFEF3C7),
    selectionBlue = Color(0xFF4D7CFE),
    pageMuted = Color(0xCC31344B),
    auroraPink = Color(0x55BFC9DA),
    auroraCoral = Color(0x444D7CFE),
    scrim = Color(0x6631344B),
    homeIconTile = Color(0xFFE0E5EC),
    promoBannerStart = Color(0xFFE0E5EC),
    promoBannerEnd = Color(0xFFD5DCE6),
    crownCircle = Color(0xFFEAE3D2)
)

object SaWLimColors {
    private var currentPalette by mutableStateOf(LightPalette)
    var currentMode by mutableStateOf(AppThemeMode.LIGHT)
        private set

    fun applyTheme(mode: AppThemeMode) {
        if (currentMode == mode) return
        currentMode = mode
        currentPalette = when (mode) {
            AppThemeMode.LIGHT -> LightPalette
            AppThemeMode.DARK -> DarkPalette
            AppThemeMode.SOFT_NEUMORPHIC -> SoftNeumorphicPalette
        }
    }

    val Background get() = currentPalette.background
    val Surface get() = currentPalette.surface
    val SurfaceElevated get() = currentPalette.surfaceElevated
    val ShadowAmbient get() = currentPalette.shadowAmbient
    val ShadowCoral get() = currentPalette.shadowCoral
    val NeuShadowDark get() = currentPalette.neuShadowDark
    val NeuShadowLight get() = currentPalette.neuShadowLight
    val GradientStart get() = currentPalette.gradientStart
    val GradientEnd get() = currentPalette.gradientEnd
    val PdfRed get() = currentPalette.pdfRed
    val PdfRedDark get() = currentPalette.pdfRedDark
    val TextPrimary get() = currentPalette.textPrimary
    val TextSecondary get() = currentPalette.textSecondary
    val TextTertiary get() = currentPalette.textTertiary
    val Divider get() = currentPalette.divider
    val SearchFill get() = currentPalette.searchFill
    val PermissionFill get() = currentPalette.permissionFill
    val Star get() = currentPalette.star
    val StarOutline get() = currentPalette.starOutline

    val Ink = Color(0xFFFF3B30)
    val InkOrange = Color(0xFFFF7A2F)
    val InkYellow = Color(0xFFFFC93C)
    val InkBlue = Color(0xFF3A8DFF)
    val InkBlack = Color(0xFF111118)
    val StickyYellow get() = currentPalette.stickyYellow
    val SelectionBlue get() = currentPalette.selectionBlue

    val MergeBlue = Color(0xFF3D7BFF)
    val CompressViolet = Color(0xFF7C5CFF)
    val RotateGreen = Color(0xFF2EC27E)
    val ProtectOrange = Color(0xFFFF7A2F)
    val ImageBlue = Color(0xFF3D8BFF)
    val SplitSlate = Color(0xFF8E8EA0)
    val DocxBlue = Color(0xFF2B6CF0)
    val XlsxGreen = Color(0xFF1FA463)
    val PptxOrange = Color(0xFFFF6A2B)
    val SuccessCoral get() = currentPalette.gradientEnd
    val PageMuted get() = currentPalette.pageMuted
    val AuroraPink get() = currentPalette.auroraPink
    val AuroraCoral get() = currentPalette.auroraCoral
    val Scrim get() = currentPalette.scrim

    val HomeIconTile get() = currentPalette.homeIconTile
    val PromoBannerStart get() = currentPalette.promoBannerStart
    val PromoBannerEnd get() = currentPalette.promoBannerEnd
    val CrownGold = Color(0xFFFFB800)
    val CrownCircle get() = currentPalette.crownCircle

    val PrimaryGradient get() = Brush.horizontalGradient(listOf(GradientStart, GradientEnd))
    val PromoBannerGradient get() = Brush.horizontalGradient(listOf(PromoBannerStart, PromoBannerEnd))
}

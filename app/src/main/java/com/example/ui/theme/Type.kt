package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.example.R

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

object SaWLimTextStyles {
    val HeroTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            color = SaWLimColors.TextPrimary
        )
    val LargeTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            color = SaWLimColors.TextPrimary
        )
    val SectionTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            color = SaWLimColors.TextPrimary
        )
    val TopBarTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            color = SaWLimColors.TextPrimary
        )
    val PromoTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            color = SaWLimColors.TextPrimary
        )
    val CardTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp,
            lineHeight = 21.sp,
            color = SaWLimColors.TextPrimary
        )
    val ToolTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = SaWLimColors.TextPrimary
        )
    val Body
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = SaWLimColors.TextSecondary
        )
    val Subtitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            color = SaWLimColors.TextSecondary
        )
    val ButtonLabel
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = Color.White
        )
    val ChipLabel
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 18.sp
        )
    val PermissionTitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = SaWLimColors.TextPrimary
        )
    val Caption
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = SaWLimColors.TextSecondary
        )
    val Link
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = SaWLimColors.TextPrimary,
            textDecoration = TextDecoration.Underline
        )
    val ActionLink
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            color = SaWLimColors.GradientEnd
        )
    val NavLabel
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp
        )
    val ToolbarLabel
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = SaWLimColors.TextPrimary
        )
    val PillCounter
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = Color.White
        )
    val MonoBody
        get() = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = SaWLimColors.TextPrimary
        )
    val MonoCaption
        get() = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFeatureSettings = "tnum",
            color = SaWLimColors.TextSecondary
        )
    val SplashSubtitle
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = SaWLimColors.TextSecondary
        )
    val StickyNoteText
        get() = TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = Color(0xFF1F2937)
        )
}

fun buildSaWLimTypography(): Typography = Typography(
    displayLarge = SaWLimTextStyles.HeroTitle,
    headlineLarge = SaWLimTextStyles.LargeTitle,
    headlineSmall = SaWLimTextStyles.SectionTitle,
    titleLarge = SaWLimTextStyles.TopBarTitle,
    titleMedium = SaWLimTextStyles.CardTitle,
    bodyLarge = SaWLimTextStyles.Body,
    bodyMedium = SaWLimTextStyles.Subtitle,
    labelLarge = SaWLimTextStyles.ButtonLabel,
    labelMedium = SaWLimTextStyles.ChipLabel,
    bodySmall = SaWLimTextStyles.Caption,
    labelSmall = SaWLimTextStyles.NavLabel
)

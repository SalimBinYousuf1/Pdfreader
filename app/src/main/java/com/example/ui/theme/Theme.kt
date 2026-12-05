package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = SaWLimColors.GradientEnd,
    onPrimary = Color.White,
    primaryContainer = SaWLimColors.AuroraPink,
    onPrimaryContainer = SaWLimColors.TextPrimary,
    secondary = SaWLimColors.GradientStart,
    onSecondary = Color.White,
    secondaryContainer = SaWLimColors.SearchFill,
    onSecondaryContainer = SaWLimColors.TextPrimary,
    tertiary = SaWLimColors.MergeBlue,
    onTertiary = Color.White,
    background = SaWLimColors.Background,
    onBackground = SaWLimColors.TextPrimary,
    surface = SaWLimColors.Surface,
    onSurface = SaWLimColors.TextPrimary,
    surfaceVariant = SaWLimColors.SearchFill,
    onSurfaceVariant = SaWLimColors.TextSecondary,
    outline = SaWLimColors.Divider,
    error = SaWLimColors.PdfRed,
    onError = Color.White
)

@Composable
fun SaWLimTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = SaWLimTypography,
        shapes = SaWLimShapes,
        content = content
    )
}

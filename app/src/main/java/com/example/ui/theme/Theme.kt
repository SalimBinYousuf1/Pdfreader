package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalAppThemeMode = staticCompositionLocalOf { AppThemeMode.LIGHT }

@Composable
fun SaWLimTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    SaWLimColors.applyTheme(themeMode)

    val isDark = themeMode == AppThemeMode.DARK
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = SaWLimColors.GradientEnd,
            onPrimary = Color.White,
            primaryContainer = SaWLimColors.PromoBannerStart,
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
    } else {
        lightColorScheme(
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
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                runCatching {
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalAppThemeMode provides themeMode) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildSaWLimTypography(),
            shapes = SaWLimShapes,
            content = content
        )
    }
}

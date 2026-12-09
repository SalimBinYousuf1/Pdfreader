package com.example.ui.theme

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tactile surface modifier that renders:
 * - In SOFT_NEUMORPHIC: authentic CSS dual-directional 3D extrusion
 *   Raised:  9px 9px 16px rgba(163, 177, 198, 0.6), -9px -9px 16px rgba(255, 255, 255, 0.8)
 *   Pressed: depressed inset shadow + 0.98f scale
 * - In DARK: Obsidian surface (#171C26) with sharp bottom drop shadow & subtle top rim highlight
 * - In LIGHT: Elevated white (#FFFFFF) with subtle hairline edge & ambient shadow
 */
fun Modifier.tactileRaised(
    cornerRadius: Dp = 18.dp,
    pressed: Boolean = false,
    elevation: Dp = 8.dp,
    backgroundColor: Color? = null,
    borderColor: Color? = null
): Modifier = composed {
    if (pressed) {
        return@composed this
            .scale(0.98f)
            .tactileInset(
                cornerRadius = cornerRadius,
                backgroundColor = backgroundColor
            )
    }

    val mode = LocalAppThemeMode.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val fill = backgroundColor ?: SaWLimColors.Surface
    val strokeColor = borderColor ?: when (mode) {
        AppThemeMode.DARK -> Color(0x1CFFFFFF)
        AppThemeMode.SOFT_NEUMORPHIC -> Color(0x4DFFFFFF)
        AppThemeMode.LIGHT -> Color(0x0D000000)
    }

    when (mode) {
        AppThemeMode.SOFT_NEUMORPHIC -> {
            val lightArgb = SaWLimColors.NeuShadowLight.toArgb()
            val darkArgb = SaWLimColors.NeuShadowDark.toArgb()
            val fillArgb = fill.toArgb()
            val strokeArgb = strokeColor.toArgb()
            this
                .drawBehind {
                    val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                    val offsetPx = elevation.toPx()
                    val blurPx = (offsetPx * 1.75f).coerceAtLeast(2f)

                    drawIntoCanvas { canvas ->
                        val nativeCanvas = canvas.nativeCanvas
                        val lightPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = lightArgb
                            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                        }
                        val darkPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = darkArgb
                            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                        }
                        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = fillArgb
                        }
                        val rimPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = 0.85.dp.toPx()
                            color = strokeArgb
                        }

                        // Top-left bright highlight
                        nativeCanvas.drawRoundRect(
                            -offsetPx,
                            -offsetPx,
                            size.width - offsetPx,
                            size.height - offsetPx,
                            radiusPx,
                            radiusPx,
                            lightPaint
                        )
                        // Bottom-right slate shadow
                        nativeCanvas.drawRoundRect(
                            offsetPx,
                            offsetPx,
                            size.width + offsetPx,
                            size.height + offsetPx,
                            radiusPx,
                            radiusPx,
                            darkPaint
                        )
                        // Extruded face
                        nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radiusPx, radiusPx, fillPaint)
                        nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radiusPx, radiusPx, rimPaint)
                    }
                }
                .clip(shape)
        }

        AppThemeMode.DARK, AppThemeMode.LIGHT -> {
            this
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = SaWLimColors.ShadowAmbient,
                    spotColor = SaWLimColors.ShadowAmbient
                )
                .clip(shape)
                .drawBehind {
                    val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                    drawRoundRect(
                        color = fill,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                    drawRoundRect(
                        color = strokeColor,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = 0.85.dp.toPx())
                    )
                }
        }
    }
}

/**
 * Tactile depressed/inset container matching CSS:
 * inset 6px 6px 12px rgba(163, 177, 198, 0.6), inset -6px -6px 12px rgba(255, 255, 255, 0.8)
 */
fun Modifier.tactileInset(
    cornerRadius: Dp = 18.dp,
    depth: Dp = 6.dp,
    backgroundColor: Color? = null
): Modifier = composed {
    val mode = LocalAppThemeMode.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val fill = backgroundColor ?: SaWLimColors.SearchFill

    val darkRimArgb = when (mode) {
        AppThemeMode.SOFT_NEUMORPHIC -> SaWLimColors.NeuShadowDark.toArgb()
        AppThemeMode.DARK -> Color(0xB3000000).toArgb()
        AppThemeMode.LIGHT -> Color(0x28000000).toArgb()
    }
    val lightRimArgb = when (mode) {
        AppThemeMode.SOFT_NEUMORPHIC -> SaWLimColors.NeuShadowLight.toArgb()
        AppThemeMode.DARK -> Color(0x1CFFFFFF).toArgb()
        AppThemeMode.LIGHT -> Color(0xD9FFFFFF).toArgb()
    }
    val edgeFallbackDark = when (mode) {
        AppThemeMode.SOFT_NEUMORPHIC -> Color(0x55A3B1C6)
        AppThemeMode.DARK -> Color(0x66000000)
        AppThemeMode.LIGHT -> Color(0x18000000)
    }

    this
        .clip(shape)
        .drawWithContent {
            val radiusPx = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
            val depthPx = depth.toPx()
            val blurPx = (depthPx * 1.85f).coerceAtLeast(2f)
            val strokeW = depthPx * 2.2f

            drawRoundRect(
                color = fill,
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )

            drawContent()

            val clipBound = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(0f, 0f, size.width, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                )
            }
            clipPath(clipBound) {
                drawIntoCanvas { canvas ->
                    val nativeCanvas = canvas.nativeCanvas
                    val expand = strokeW * 0.5f

                    val darkPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = strokeW
                        color = darkRimArgb
                        maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                    }
                    // Dark inner shadow cast down-right from top/left rim
                    nativeCanvas.drawRoundRect(
                        -expand + depthPx * 0.85f,
                        -expand + depthPx * 0.85f,
                        size.width + expand + depthPx * 0.85f,
                        size.height + expand + depthPx * 0.85f,
                        radiusPx + expand,
                        radiusPx + expand,
                        darkPaint
                    )

                    val lightPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = strokeW
                        color = lightRimArgb
                        maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                    }
                    // Bright inner highlight cast up-left onto bottom/right well wall
                    nativeCanvas.drawRoundRect(
                        -expand - depthPx * 0.85f,
                        -expand - depthPx * 0.85f,
                        size.width + expand - depthPx * 0.85f,
                        size.height + expand - depthPx * 0.85f,
                        radiusPx + expand,
                        radiusPx + expand,
                        lightPaint
                    )
                }

                // Crisp micro-bevel fallback so indentation reads clearly across all GPU drivers
                drawRoundRect(
                    color = edgeFallbackDark,
                    topLeft = Offset(0f, 0f),
                    size = size,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
}

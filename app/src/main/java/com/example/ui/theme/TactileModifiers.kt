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
            val lightPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
            val darkPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
            val fillPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
            val rimPaint = remember {
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                }
            }
            val filterCache = remember { CachedBlurFilter() }

            this
                .drawBehind {
                    if (size.width <= 1f || size.height <= 1f) return@drawBehind
                    val halfMin = minOf(size.width, size.height) * 0.5f
                    val rawRadius = cornerRadius.toPx()
                    val radiusPx = if (rawRadius.isFinite()) rawRadius.coerceIn(0f, halfMin.coerceAtLeast(0f)) else 0f
                    val rawOffset = elevation.toPx()
                    val offsetPx = if (rawOffset.isFinite()) rawOffset.coerceIn(1f, 28f) else 4f
                    val rawBlur = offsetPx * 1.75f
                    val blurPx = if (rawBlur.isFinite()) rawBlur.coerceIn(1f, 48f) else 8f
                    val mask = filterCache.get(blurPx)

                    drawIntoCanvas { canvas ->
                        val nativeCanvas = canvas.nativeCanvas
                        lightPaint.color = lightArgb
                        lightPaint.maskFilter = mask
                        darkPaint.color = darkArgb
                        darkPaint.maskFilter = mask
                        fillPaint.color = fillArgb
                        rimPaint.strokeWidth = 0.85.dp.toPx()
                        rimPaint.color = strokeArgb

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
                    if (size.width <= 1f || size.height <= 1f) return@drawBehind
                    val radiusPx = cornerRadius.toPx().coerceIn(0f, minOf(size.width, size.height) * 0.5f)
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

    val darkPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
        }
    }
    val lightPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
        }
    }
    val filterCache = remember { CachedBlurFilter() }

    this
        .clip(shape)
        .drawWithContent {
            if (size.width <= 1f || size.height <= 1f) {
                drawContent()
                return@drawWithContent
            }
            val halfMin = minOf(size.width, size.height) * 0.5f
            val rawRadius = cornerRadius.toPx()
            val radiusPx = if (rawRadius.isFinite()) rawRadius.coerceIn(0f, halfMin.coerceAtLeast(0f)) else 0f
            val rawDepth = depth.toPx()
            val depthPx = if (rawDepth.isFinite()) rawDepth.coerceIn(1f, 28f) else 4f
            val rawBlur = depthPx * 1.85f
            val blurPx = if (rawBlur.isFinite()) rawBlur.coerceIn(1f, 48f) else 8f
            val strokeW = (depthPx * 2.2f).coerceIn(1f, 64f)
            val mask = filterCache.get(blurPx)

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

                    darkPaint.strokeWidth = strokeW
                    darkPaint.color = darkRimArgb
                    darkPaint.maskFilter = mask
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

                    lightPaint.strokeWidth = strokeW
                    lightPaint.color = lightRimArgb
                    lightPaint.maskFilter = mask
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

private class CachedBlurFilter {
    private var lastBlurPx: Float = -1f
    private var cachedFilter: BlurMaskFilter? = null

    fun get(blurPx: Float): BlurMaskFilter {
        val safeBlur = if (blurPx.isFinite()) blurPx.coerceIn(1f, 48f) else 8f
        val current = cachedFilter
        if (current != null && lastBlurPx == safeBlur) {
            return current
        }
        val created = BlurMaskFilter(safeBlur, BlurMaskFilter.Blur.NORMAL)
        lastBlurPx = safeBlur
        cachedFilter = created
        return created
    }
}

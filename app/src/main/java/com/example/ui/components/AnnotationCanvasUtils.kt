package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.EditorPageSlot
import com.example.domain.model.NormPoint
import com.example.domain.model.PdfSearchMatch
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.util.BitmapDecodeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun rememberUriBitmap(uriString: String): androidx.compose.runtime.State<Bitmap?> {
    val context = LocalContext.current
    return produceState<Bitmap?>(initialValue = null, uriString, context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                BitmapDecodeUtils.decodeSampledBitmap(context, Uri.parse(uriString), maxDimPx = 1280)
            }.getOrNull()
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    hint: String,
    initialValue: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(title, style = SaWLimTextStyles.SectionTitle) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(hint) },
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank()
            ) {
                Text(stringResource(R.string.action_ok), style = SaWLimTextStyles.ActionLink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}

fun swapPageSlotsAndAnnotations(
    pages: List<EditorPageSlot>,
    annotations: List<StagedAnnotation>,
    fromIndex: Int,
    toIndex: Int
): Pair<List<EditorPageSlot>, List<StagedAnnotation>> {
    if (fromIndex !in pages.indices || toIndex !in pages.indices || fromIndex == toIndex) {
        return pages to annotations
    }
    val mutablePages = pages.toMutableList()
    val tmp = mutablePages[fromIndex]
    mutablePages[fromIndex] = mutablePages[toIndex]
    mutablePages[toIndex] = tmp

    val remappedAnnotations = annotations.map { ann ->
        val newPageIndex = when (ann.pageIndex) {
            fromIndex -> toIndex
            toIndex -> fromIndex
            else -> ann.pageIndex
        }
        if (newPageIndex == ann.pageIndex) ann else ann.withPageIndex(newPageIndex)
    }
    return mutablePages to remappedAnnotations
}

fun StagedAnnotation.withPageIndex(newPageIndex: Int): StagedAnnotation = when (this) {
    is StagedAnnotation.InkStroke -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.Highlight -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.Underline -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.Strikeout -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.Shape -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.FreeText -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.StickyNote -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.EmbeddedImage -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.Redaction -> copy(pageIndex = newPageIndex)
    is StagedAnnotation.Stamp -> copy(pageIndex = newPageIndex)
}

fun DrawScope.drawStagedAnnotations(
    annotations: List<StagedAnnotation>,
    activeInk: List<NormPoint>,
    activeInkColor: Color,
    activeStrokeWidthNorm: Float = 0.0055f,
    activeInkOpacity: Float = 1f,
    selectedId: String? = null,
    showResizeHandles: Boolean = false
) {
    val w = size.width
    val h = size.height
    for (ann in annotations) {
        val color = Color(ann.colorArgb.toInt())
        val isSelected = ann.id == selectedId
        when (ann) {
            is StagedAnnotation.Redaction -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                drawRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(rw, rh)
                )
                drawRect(
                    color = SaWLimColors.Divider,
                    topLeft = Offset(left, top),
                    size = Size(rw, rh),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                )
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh, showResizeHandles)
                }
            }
            is StagedAnnotation.InkStroke -> {
                if (ann.points.size >= 2) {
                    val path = Path().apply {
                        moveTo(ann.points.first().x * w, ann.points.first().y * h)
                        for (i in 1 until ann.points.size) {
                            lineTo(ann.points[i].x * w, ann.points[i].y * h)
                        }
                    }
                    drawPath(
                        path = path,
                        color = color.copy(alpha = ann.opacity.coerceIn(0.15f, 1f)),
                        style = Stroke(
                            width = (ann.strokeWidthNorm * w).coerceIn(2f, 26f),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    if (isSelected) {
                        val minX = ann.points.minOf { it.x } * w
                        val maxX = ann.points.maxOf { it.x } * w
                        val minY = ann.points.minOf { it.y } * h
                        val maxY = ann.points.maxOf { it.y } * h
                        drawSelectionFrame(
                            left = minX - 4f,
                            top = minY - 4f,
                            rw = (maxX - minX + 8f).coerceAtLeast(16f),
                            rh = (maxY - minY + 8f).coerceAtLeast(16f),
                            showResizeHandles = false
                        )
                    }
                }
            }
            is StagedAnnotation.Highlight -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                drawRect(
                    color = color.copy(alpha = ann.opacity.coerceIn(0.08f, 0.85f)),
                    topLeft = Offset(left, top),
                    size = Size(rw, rh)
                )
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh, showResizeHandles)
                }
            }
            is StagedAnnotation.Underline -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                drawLine(
                    color = color,
                    start = Offset(left, r.bottom * h),
                    end = Offset(r.right * w, r.bottom * h),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh.coerceAtLeast(16f), showResizeHandles)
                }
            }
            is StagedAnnotation.Strikeout -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                val midY = (r.top + r.bottom) * 0.5f * h
                drawLine(
                    color = color,
                    start = Offset(left, midY),
                    end = Offset(r.right * w, midY),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh.coerceAtLeast(16f), showResizeHandles)
                }
            }
            is StagedAnnotation.Shape -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                val strokePx = (ann.strokeWidthNorm * w).coerceIn(2.dp.toPx(), 10.dp.toPx())
                val masterAlpha = ann.opacity.coerceIn(0.08f, 1f)
                val strokeColor = color.copy(alpha = masterAlpha)
                if (ann.fillColorArgb != 0L && ann.fillOpacity > 0f &&
                    (ann.kind == ShapeKind.RECTANGLE || ann.kind == ShapeKind.ELLIPSE)
                ) {
                    val fillColor = Color(ann.fillColorArgb.toInt()).copy(alpha = (ann.fillOpacity * masterAlpha).coerceIn(0f, 1f))
                    when (ann.kind) {
                        ShapeKind.RECTANGLE -> drawRect(fillColor, Offset(left, top), Size(rw, rh))
                        ShapeKind.ELLIPSE -> drawOval(fillColor, Offset(left, top), Size(rw, rh))
                        ShapeKind.LINE, ShapeKind.ARROW, ShapeKind.CHECKMARK, ShapeKind.CROSS -> Unit
                    }
                }
                when (ann.kind) {
                    ShapeKind.RECTANGLE -> drawRect(
                        color = strokeColor,
                        topLeft = Offset(left, top),
                        size = Size(rw, rh),
                        style = Stroke(strokePx)
                    )
                    ShapeKind.ELLIPSE -> drawOval(
                        color = strokeColor,
                        topLeft = Offset(left, top),
                        size = Size(rw, rh),
                        style = Stroke(strokePx)
                    )
                    ShapeKind.LINE -> drawLine(
                        color = strokeColor,
                        start = Offset(left, top),
                        end = Offset(left + rw, top + rh),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                    ShapeKind.ARROW -> {
                        val start = Offset(left, top + rh)
                        val end = Offset(left + rw, top)
                        drawLine(strokeColor, start, end, strokeWidth = strokePx, cap = StrokeCap.Round)
                        val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
                        val headLen = (minOf(rw, rh) * 0.35f).coerceIn(10.dp.toPx(), 22.dp.toPx())
                        val spread = Math.toRadians(28.0)
                        val p1 = Offset(
                            (end.x - headLen * cos(angle - spread)).toFloat(),
                            (end.y - headLen * sin(angle - spread)).toFloat()
                        )
                        val p2 = Offset(
                            (end.x - headLen * cos(angle + spread)).toFloat(),
                            (end.y - headLen * sin(angle + spread)).toFloat()
                        )
                        drawLine(strokeColor, end, p1, strokeWidth = strokePx, cap = StrokeCap.Round)
                        drawLine(strokeColor, end, p2, strokeWidth = strokePx, cap = StrokeCap.Round)
                    }
                    ShapeKind.CHECKMARK -> {
                        val path = Path().apply {
                            moveTo(left + rw * 0.16f, top + rh * 0.54f)
                            lineTo(left + rw * 0.42f, top + rh * 0.80f)
                            lineTo(left + rw * 0.86f, top + rh * 0.22f)
                        }
                        drawPath(
                            path = path,
                            color = strokeColor,
                            style = Stroke(width = strokePx * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    ShapeKind.CROSS -> {
                        drawLine(
                            strokeColor,
                            Offset(left + rw * 0.2f, top + rh * 0.2f),
                            Offset(left + rw * 0.8f, top + rh * 0.8f),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            strokeColor,
                            Offset(left + rw * 0.8f, top + rh * 0.2f),
                            Offset(left + rw * 0.2f, top + rh * 0.8f),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round
                        )
                    }
                }
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh, showResizeHandles)
                }
            }
            is StagedAnnotation.FreeText -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                if (ann.bgColorArgb != 0L) {
                    drawRect(
                        color = Color(ann.bgColorArgb.toInt()).copy(alpha = (ann.bgOpacity * ann.opacity).coerceIn(0f, 1f)),
                        topLeft = Offset(left, top),
                        size = Size(rw, rh)
                    )
                } else if (isSelected) {
                    drawRect(
                        color = color.copy(alpha = 0.06f),
                        topLeft = Offset(left, top),
                        size = Size(rw, rh)
                    )
                }
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh, showResizeHandles)
                }
            }
            is StagedAnnotation.Stamp -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                val alpha = ann.opacity.coerceIn(0.08f, 1f)
                drawRoundRect(
                    color = color.copy(alpha = (0.12f * alpha).coerceIn(0.02f, 0.24f)),
                    topLeft = Offset(left, top),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRoundRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(left, top),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
                if (isSelected) {
                    drawSelectionFrame(left, top, rw, rh, showResizeHandles)
                }
            }
            is StagedAnnotation.EmbeddedImage -> {
                if (isSelected) {
                    val r = ann.rect.normalized()
                    drawSelectionFrame(
                        r.left * w,
                        r.top * h,
                        (r.right - r.left) * w,
                        (r.bottom - r.top) * h,
                        showResizeHandles
                    )
                }
            }
            is StagedAnnotation.StickyNote -> Unit
        }
    }

    if (activeInk.size >= 2) {
        val path = Path().apply {
            moveTo(activeInk.first().x * w, activeInk.first().y * h)
            for (i in 1 until activeInk.size) {
                lineTo(activeInk[i].x * w, activeInk[i].y * h)
            }
        }
        drawPath(
            path = path,
            color = activeInkColor.copy(alpha = activeInkOpacity.coerceIn(0.15f, 1f)),
            style = Stroke(
                width = (activeStrokeWidthNorm * w).coerceIn(2.5f, 26f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

fun DrawScope.drawAlignmentGuides(
    showCenterX: Boolean,
    showCenterY: Boolean
) {
    val guideColor = Color(0xFF4D7CFE).copy(alpha = 0.78f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
    if (showCenterX) {
        drawLine(
            color = guideColor,
            start = Offset(size.width * 0.5f, 0f),
            end = Offset(size.width * 0.5f, size.height),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash
        )
    }
    if (showCenterY) {
        drawLine(
            color = guideColor,
            start = Offset(0f, size.height * 0.5f),
            end = Offset(size.width, size.height * 0.5f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash
        )
    }
}

fun DrawScope.drawSearchMatches(
    matches: List<PdfSearchMatch>,
    activeMatch: PdfSearchMatch?
) {
    val w = size.width
    val h = size.height
    for (match in matches) {
        val r = match.rect.normalized()
        val isActive = match == activeMatch
        val fillColor = if (isActive) Color(0xFFFF7A2F).copy(alpha = 0.42f) else Color(0xFFFFC93C).copy(alpha = 0.30f)
        val borderColor = if (isActive) Color(0xFFE8193C) else Color(0xFFD97706)
        drawRect(
            color = fillColor,
            topLeft = Offset(r.left * w, r.top * h),
            size = Size((r.width * w).coerceAtLeast(6f), (r.height * h).coerceAtLeast(6f))
        )
        if (isActive) {
            drawRect(
                color = borderColor,
                topLeft = Offset(r.left * w, r.top * h),
                size = Size((r.width * w).coerceAtLeast(6f), (r.height * h).coerceAtLeast(6f)),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawSelectionFrame(
    left: Float,
    top: Float,
    rw: Float,
    rh: Float,
    showResizeHandles: Boolean
) {
    val pad = 3.dp.toPx()
    drawRect(
        color = SaWLimColors.SelectionBlue,
        topLeft = Offset(left - pad, top - pad),
        size = Size(rw + pad * 2f, rh + pad * 2f),
        style = Stroke(width = 1.4.dp.toPx())
    )
    if (showResizeHandles) {
        val cornerSize = 6.dp.toPx()
        val half = cornerSize * 0.5f
        listOf(
            Offset(left - pad, top - pad),
            Offset(left + rw + pad, top - pad),
            Offset(left - pad, top + rh + pad)
        ).forEach { c ->
            drawRect(
                color = Color.White,
                topLeft = Offset(c.x - half, c.y - half),
                size = Size(cornerSize, cornerSize)
            )
            drawRect(
                color = SaWLimColors.SelectionBlue,
                topLeft = Offset(c.x - half, c.y - half),
                size = Size(cornerSize, cornerSize),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
        drawResizeHandle(left + rw + pad, top + rh + pad, 6.5.dp.toPx())
    }
}

private fun DrawScope.drawResizeHandle(cx: Float, cy: Float, radius: Float) {
    drawRect(
        color = SaWLimColors.SelectionBlue,
        topLeft = Offset(cx - radius, cy - radius),
        size = Size(radius * 2f, radius * 2f)
    )
    drawRect(
        color = Color.White,
        topLeft = Offset(cx - radius + 1.5.dp.toPx(), cy - radius + 1.5.dp.toPx()),
        size = Size((radius - 1.5.dp.toPx()) * 2f, (radius - 1.5.dp.toPx()) * 2f)
    )
    drawRect(
        color = SaWLimColors.SelectionBlue,
        topLeft = Offset(cx - 2.dp.toPx(), cy - 2.dp.toPx()),
        size = Size(4.dp.toPx(), 4.dp.toPx())
    )
}

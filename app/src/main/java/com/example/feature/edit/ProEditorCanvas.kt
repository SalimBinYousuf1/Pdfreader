package com.example.feature.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.PdfPageSource
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.TextAlignMode
import com.example.pdf.PdfTextSpan
import com.example.ui.components.MarkdownRichText
import com.example.ui.components.StickyNoteBubble
import com.example.ui.components.drawAlignmentGuides
import com.example.ui.components.drawSearchMatches
import com.example.ui.components.drawStagedAnnotations
import com.example.ui.components.rememberUriBitmap
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.tactileRaised
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ProEditorCanvas(
    state: ProEditorUiState,
    onSelectAnnotation: (String?) -> Unit,
    onZoomChange: (Float) -> Unit,
    onAddInkStroke: (List<NormPoint>) -> Unit,
    onAddBoxAnnotation: (NormRect) -> Unit,
    onPlacePendingAt: (Float, Float) -> Unit,
    onOpenTextDialog: (EditorDialogState.AddOrEditText) -> Unit,
    onOpenNoteDialog: (EditorDialogState.AddOrEditNote) -> Unit,
    onBeginDragMutation: () -> Unit,
    onEndDragMutation: () -> Unit,
    onMoveSelectedBy: (Float, Float) -> Unit,
    onResizeSelectedBy: (Float, Float) -> Unit,
    onDuplicateSelected: () -> Unit,
    onBringToFront: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pageAnnotations = remember(state.annotations, state.currentPageIndex) {
        state.annotations.filter { it.pageIndex == state.currentPageIndex }
    }
    val pageMatches = remember(state.searchMatches, state.currentPageIndex) {
        state.searchMatches.filter { it.pageIndex == state.currentPageIndex }
    }
    val activeMatch = state.searchMatches.getOrNull(state.activeSearchIndex)
    var activeInk by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var dragBoxStart by remember { mutableStateOf<NormPoint?>(null) }
    var dragBoxEnd by remember { mutableStateOf<NormPoint?>(null) }
    var draggingTargetIsResize by remember { mutableStateOf(false) }
    var draggingSelectedId by remember { mutableStateOf<String?>(null) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(state.currentPageIndex) {
        panOffset = Offset.Zero
        onZoomChange(1f)
    }

    LaunchedEffect(state.zoomScale) {
        if (state.zoomScale <= 1.01f) {
            panOffset = Offset.Zero
        }
    }

    val currentSlot = state.pageSlots.getOrNull(state.currentPageIndex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val availW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val availH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val aspect = state.pageAspectRatio.coerceIn(0.4f, 2.5f)
        val pageW: Float
        val pageH: Float
        if (availW / availH > aspect) {
            pageH = availH
            pageW = pageH * aspect
        } else {
            pageW = availW
            pageH = pageW / aspect
        }

        val pageWDp = with(density) { pageW.toDp() }
        val pageHDp = with(density) { pageH.toDp() }

        // Multi-touch pinch zoom without hijacking 1-finger ink/move gestures
        Box(
            modifier = Modifier
                .size(pageWDp, pageHDp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (abs(zoomChange - 1f) > 0.004f || panChange != Offset.Zero) {
                                    val nextZoom = (state.zoomScale * zoomChange).coerceIn(1f, 4f)
                                    onZoomChange(nextZoom)
                                    if (nextZoom > 1.02f) {
                                        val maxPanX = pageW * (nextZoom - 1f) * 0.5f
                                        val maxPanY = pageH * (nextZoom - 1f) * 0.5f
                                        panOffset = Offset(
                                            (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                        )
                                    } else {
                                        panOffset = Offset.Zero
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                            if (pressedCount == 0) break
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = state.zoomScale
                    scaleY = state.zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
                .shadow(14.dp, RoundedCornerShape(10.dp), ambientColor = SaWLimColors.ShadowAmbient)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
        ) {
            // 1. Rendered PDF page or procedural Blank/Lined/Grid paper
            if (state.pageBitmap != null) {
                Image(
                    bitmap = state.pageBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.page_announcement, state.currentPageIndex + 1, state.pageSlots.size.coerceAtLeast(1)),
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val blankSource = currentSlot?.source as? PdfPageSource.Blank
                val tmpl = blankSource?.template ?: PageBackgroundTemplate.BLANK
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(Color.White)
                    when (tmpl) {
                        PageBackgroundTemplate.BLANK -> Unit
                        PageBackgroundTemplate.LINED -> {
                            val step = size.height / 28f
                            var y = step * 2.5f
                            while (y < size.height - step) {
                                drawLine(
                                    Color(0xFFDCE2EE),
                                    Offset(size.width * 0.06f, y),
                                    Offset(size.width * 0.94f, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                                y += step
                            }
                            drawLine(
                                Color(0xFFF4B4B4),
                                Offset(size.width * 0.11f, size.height * 0.04f),
                                Offset(size.width * 0.11f, size.height * 0.96f),
                                strokeWidth = 1.2.dp.toPx()
                            )
                        }
                        PageBackgroundTemplate.GRID -> {
                            val step = size.width / 24f
                            var x = step
                            while (x < size.width - step * 0.5f) {
                                drawLine(Color(0xFFE2E6EE), Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.8.dp.toPx())
                                x += step
                            }
                            var y = step
                            while (y < size.height - step * 0.5f) {
                                drawLine(Color(0xFFE2E6EE), Offset(0f, y), Offset(size.width, y), strokeWidth = 0.8.dp.toPx())
                                y += step
                            }
                        }
                    }
                }
            }

            // 2. Embedded image layers
            pageAnnotations.filterIsInstance<StagedAnnotation.EmbeddedImage>().forEach { img ->
                val r = img.rect.normalized()
                val bmp by rememberUriBitmap(img.imageUri)
                bmp?.let { b ->
                    Image(
                        bitmap = b.asImageBitmap(),
                        contentDescription = stringResource(R.string.tool_image),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .offset { IntOffset((r.left * pageW).roundToInt(), (r.top * pageH).roundToInt()) }
                            .size(
                                with(density) { ((r.right - r.left) * pageW).toDp() },
                                with(density) { ((r.bottom - r.top) * pageH).toDp() }
                            )
                            .graphicsLayer { alpha = img.opacity.coerceIn(0.08f, 1f) }
                    )
                }
            }

            // 3. Vector Annotations + Detected PDF Text Span Boxes + Preview Box
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(
                        state.activeTool,
                        state.pendingPlacement,
                        state.detectedTextSpans,
                        pageAnnotations,
                        state.selectedAnnotationId,
                        state.zoomScale,
                        pageW,
                        pageH
                    ) {
                        detectTapGestures(
                            onDoubleTap = { pos ->
                                val nx = (pos.x / pageW).coerceIn(0f, 1f)
                                val ny = (pos.y / pageH).coerceIn(0f, 1f)
                                val hit = findAnnotationAt(pageAnnotations, nx, ny)
                                when (hit) {
                                    is StagedAnnotation.FreeText -> onOpenTextDialog(
                                        EditorDialogState.AddOrEditText(
                                            existingId = hit.id,
                                            initialText = hit.text,
                                            normX = hit.rect.left,
                                            normY = hit.rect.top,
                                            fontSizePt = hit.fontSizePt
                                        )
                                    )
                                    is StagedAnnotation.StickyNote -> onOpenNoteDialog(
                                        EditorDialogState.AddOrEditNote(
                                            existingId = hit.id,
                                            initialText = hit.text,
                                            normX = hit.rect.left,
                                            normY = hit.rect.top
                                        )
                                    )
                                    else -> {
                                        val nextZoom = if (state.zoomScale > 1.2f) 1f else 2f
                                        onZoomChange(nextZoom)
                                        if (nextZoom == 1f) panOffset = Offset.Zero
                                    }
                                }
                            },
                            onTap = { pos ->
                                val nx = (pos.x / pageW).coerceIn(0f, 1f)
                                val ny = (pos.y / pageH).coerceIn(0f, 1f)
                                if (state.pendingPlacement != null) {
                                    onPlacePendingAt(nx, ny)
                                    return@detectTapGestures
                                }
                                val hit = findAnnotationAt(pageAnnotations, nx, ny)
                                if (hit != null && (state.activeTool == ProEditorTool.SELECT || state.activeTool == ProEditorTool.EDIT_PDF_TEXT || !state.activeTool.isFreehandTool)) {
                                    onSelectAnnotation(hit.id)
                                    if (hit is StagedAnnotation.FreeText && state.selectedAnnotationId == hit.id) {
                                        onOpenTextDialog(
                                            EditorDialogState.AddOrEditText(
                                                existingId = hit.id,
                                                initialText = hit.text,
                                                normX = hit.rect.left,
                                                normY = hit.rect.top,
                                                fontSizePt = hit.fontSizePt
                                            )
                                        )
                                    } else if (hit is StagedAnnotation.StickyNote && state.selectedAnnotationId == hit.id) {
                                        onOpenNoteDialog(
                                            EditorDialogState.AddOrEditNote(
                                                existingId = hit.id,
                                                initialText = hit.text,
                                                normX = hit.rect.left,
                                                normY = hit.rect.top
                                            )
                                        )
                                    }
                                    return@detectTapGestures
                                }

                                when (state.activeTool) {
                                    ProEditorTool.SELECT -> onSelectAnnotation(null)
                                    ProEditorTool.EDIT_PDF_TEXT -> {
                                        val span = findSpanAt(state.detectedTextSpans, nx, ny)
                                        if (span != null) {
                                            onOpenTextDialog(
                                                EditorDialogState.AddOrEditText(
                                                    existingId = null,
                                                    initialText = span.text,
                                                    normX = span.rect.left,
                                                    normY = span.rect.top,
                                                    fontSizePt = span.fontSizePt,
                                                    replacingPdfSpanRect = span.rect
                                                )
                                            )
                                        } else {
                                            onOpenTextDialog(
                                                EditorDialogState.AddOrEditText(
                                                    normX = nx,
                                                    normY = ny,
                                                    fontSizePt = state.textStyle.fontSizePt
                                                )
                                            )
                                        }
                                    }
                                    ProEditorTool.ADD_TEXT -> {
                                        onOpenTextDialog(
                                            EditorDialogState.AddOrEditText(
                                                normX = nx,
                                                normY = ny,
                                                fontSizePt = state.textStyle.fontSizePt
                                            )
                                        )
                                    }
                                    ProEditorTool.STICKY_NOTE -> {
                                        onOpenNoteDialog(
                                            EditorDialogState.AddOrEditNote(normX = nx, normY = ny)
                                        )
                                    }
                                    else -> onSelectAnnotation(null)
                                }
                            }
                        )
                    }
                    .pointerInput(
                        state.activeTool,
                        state.selectedAnnotationId,
                        pageAnnotations,
                        state.zoomScale,
                        pageW,
                        pageH
                    ) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val nx = (start.x / pageW).coerceIn(0f, 1f)
                                val ny = (start.y / pageH).coerceIn(0f, 1f)
                                if (state.activeTool.isFreehandTool) {
                                    activeInk = listOf(NormPoint(nx, ny))
                                    draggingSelectedId = null
                                } else {
                                    val selectedAnn = pageAnnotations.firstOrNull { it.id == state.selectedAnnotationId }
                                    val isHandleHit = selectedAnn != null && isOnResizeHandle(selectedAnn, nx, ny)
                                    val hitAnn = findAnnotationAt(pageAnnotations, nx, ny)
                                    if (isHandleHit && selectedAnn != null) {
                                        draggingSelectedId = selectedAnn.id
                                        draggingTargetIsResize = true
                                        onBeginDragMutation()
                                    } else if (hitAnn != null && (state.activeTool == ProEditorTool.SELECT || !state.activeTool.isDragBoxTool)) {
                                        draggingSelectedId = hitAnn.id
                                        draggingTargetIsResize = false
                                        onSelectAnnotation(hitAnn.id)
                                        onBeginDragMutation()
                                    } else if (state.activeTool.isDragBoxTool) {
                                        dragBoxStart = NormPoint(nx, ny)
                                        dragBoxEnd = NormPoint(nx, ny)
                                        draggingSelectedId = null
                                    } else if (state.zoomScale > 1.02f) {
                                        // Pan zoomed canvas in Select / Edit mode when dragging background
                                        draggingSelectedId = "__PAN__"
                                    }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val nx = (change.position.x / pageW).coerceIn(0f, 1f)
                                val ny = (change.position.y / pageH).coerceIn(0f, 1f)
                                val dxNorm = dragAmount.x / pageW
                                val dyNorm = dragAmount.y / pageH
                                when {
                                    state.activeTool.isFreehandTool -> {
                                        activeInk = activeInk + NormPoint(nx, ny)
                                    }
                                    draggingSelectedId == "__PAN__" -> {
                                        val maxPanX = pageW * (state.zoomScale - 1f) * 0.5f
                                        val maxPanY = pageH * (state.zoomScale - 1f) * 0.5f
                                        panOffset = Offset(
                                            (panOffset.x + dragAmount.x).coerceIn(-maxPanX, maxPanX),
                                            (panOffset.y + dragAmount.y).coerceIn(-maxPanY, maxPanY)
                                        )
                                    }
                                    draggingSelectedId != null -> {
                                        if (draggingTargetIsResize) onResizeSelectedBy(dxNorm, dyNorm)
                                        else onMoveSelectedBy(dxNorm, dyNorm)
                                    }
                                    dragBoxStart != null -> {
                                        dragBoxEnd = NormPoint(nx, ny)
                                    }
                                }
                            },
                            onDragEnd = {
                                val startPt = dragBoxStart
                                val endPt = dragBoxEnd
                                if (state.activeTool.isFreehandTool && activeInk.size >= 2) {
                                    onAddInkStroke(activeInk)
                                } else if (startPt != null && endPt != null) {
                                    onAddBoxAnnotation(
                                        NormRect(
                                            startPt.x,
                                            startPt.y,
                                            endPt.x,
                                            endPt.y
                                        )
                                    )
                                }
                                activeInk = emptyList()
                                dragBoxStart = null
                                dragBoxEnd = null
                                draggingSelectedId = null
                                draggingTargetIsResize = false
                                onEndDragMutation()
                            },
                            onDragCancel = {
                                activeInk = emptyList()
                                dragBoxStart = null
                                dragBoxEnd = null
                                draggingSelectedId = null
                                draggingTargetIsResize = false
                                onEndDragMutation()
                            }
                        )
                    }
            ) {
                // Draw subtle editable-text highlight frames in Edit Text mode
                if (state.activeTool == ProEditorTool.EDIT_PDF_TEXT) {
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))
                    state.detectedTextSpans.forEach { span ->
                        val r = span.rect
                        drawRect(
                            color = SaWLimColors.SelectionBlue.copy(alpha = 0.24f),
                            topLeft = Offset(r.left * size.width, r.top * size.height),
                            size = Size(
                                ((r.right - r.left) * size.width).coerceAtLeast(8f),
                                ((r.bottom - r.top) * size.height).coerceAtLeast(6f)
                            ),
                            style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect)
                        )
                    }
                }

                if (pageMatches.isNotEmpty()) {
                    drawSearchMatches(matches = pageMatches, activeMatch = activeMatch)
                }

                val isInkMarker = state.activeTool == ProEditorTool.MARKER
                drawStagedAnnotations(
                    annotations = pageAnnotations,
                    activeInk = activeInk,
                    activeInkColor = Color(state.selectedColorArgb.toInt()),
                    activeStrokeWidthNorm = state.strokeWidthNorm,
                    activeInkOpacity = if (isInkMarker) 0.36f else 1f,
                    selectedId = state.selectedAnnotationId,
                    showResizeHandles = true
                )

                if (state.isSnappedCenterX || state.isSnappedCenterY) {
                    drawAlignmentGuides(
                        showCenterX = state.isSnappedCenterX,
                        showCenterY = state.isSnappedCenterY
                    )
                }

                // Live box drag preview
                val boxA = dragBoxStart
                val boxB = dragBoxEnd
                if (boxA != null && boxB != null) {
                    val nr = NormRect(boxA.x, boxA.y, boxB.x, boxB.y).normalized()
                    val previewColor = when (state.activeTool) {
                        ProEditorTool.WHITEOUT -> Color.White.copy(alpha = 0.85f)
                        ProEditorTool.REDACT -> Color(0xFF111118).copy(alpha = 0.85f)
                        else -> Color(state.selectedColorArgb.toInt()).copy(alpha = 0.25f)
                    }
                    drawRect(
                        color = previewColor,
                        topLeft = Offset(nr.left * size.width, nr.top * size.height),
                        size = Size((nr.right - nr.left) * size.width, (nr.bottom - nr.top) * size.height)
                    )
                    drawRect(
                        color = SaWLimColors.SelectionBlue,
                        topLeft = Offset(nr.left * size.width, nr.top * size.height),
                        size = Size((nr.right - nr.left) * size.width, (nr.bottom - nr.top) * size.height),
                        style = Stroke(1.5.dp.toPx())
                    )
                }
            }

            // 4. Styled FreeText labels (supports Markdown + combined Underline & Strikethrough)
            pageAnnotations.filterIsInstance<StagedAnnotation.FreeText>().forEach { ft ->
                val r = ft.rect.normalized()
                val textColor = Color(ft.colorArgb.toInt()).copy(alpha = ft.opacity.coerceIn(0.08f, 1f))
                val scaledSp = (ft.fontSizePt * (pageW / 595f) * 0.78f).coerceIn(8f, 38f).sp
                val boxW = with(density) { ((r.right - r.left) * pageW).coerceAtLeast(32f).toDp() }
                Box(
                    modifier = Modifier
                        .offset { IntOffset((r.left * pageW).roundToInt(), (r.top * pageH).roundToInt()) }
                        .size(
                            width = boxW,
                            height = with(density) { ((r.bottom - r.top) * pageH).coerceAtLeast(22f).toDp() }
                        )
                        .padding(horizontal = 2.dp, vertical = 1.dp)
                ) {
                    MarkdownRichText(
                        source = ft.text,
                        color = textColor,
                        fontSize = scaledSp,
                        lineHeight = scaledSp * 1.25f,
                        baseBold = ft.isBold,
                        baseItalic = ft.isItalic,
                        baseUnderline = ft.isUnderline,
                        baseStrikethrough = ft.isStrikethrough,
                        textAlign = when (ft.align) {
                            TextAlignMode.START -> TextAlign.Start
                            TextAlignMode.CENTER -> TextAlign.Center
                            TextAlignMode.END -> TextAlign.End
                        },
                        accentColor = textColor,
                        dividerColor = textColor.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // 5. Crisp Stamp labels
            pageAnnotations.filterIsInstance<StagedAnnotation.Stamp>().forEach { st ->
                val r = st.rect.normalized()
                val stampColor = Color(st.colorArgb.toInt()).copy(alpha = st.opacity.coerceIn(0.08f, 1f))
                val boxW = with(density) { ((r.right - r.left) * pageW).toDp() }
                val boxH = with(density) { ((r.bottom - r.top) * pageH).toDp() }
                val textSp = (((r.bottom - r.top) * pageH) * 0.36f / density.density).coerceIn(8f, 22f).sp
                Box(
                    modifier = Modifier
                        .offset { IntOffset((r.left * pageW).roundToInt(), (r.top * pageH).roundToInt()) }
                        .size(boxW, boxH),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = st.label.uppercase(),
                        color = stampColor,
                        fontSize = textSp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 6. Sticky Notes
            pageAnnotations.filterIsInstance<StagedAnnotation.StickyNote>().forEach { note ->
                val r = note.rect.normalized()
                val bw = with(density) { ((r.right - r.left) * pageW).coerceIn(96f, 240f).toDp() }
                Box(
                    modifier = Modifier
                        .offset { IntOffset((r.left * pageW).roundToInt(), (r.top * pageH).roundToInt()) }
                        .size(width = bw, height = with(density) { ((r.bottom - r.top) * pageH).coerceIn(52f, 150f).toDp() })
                        .clickable {
                            onSelectAnnotation(note.id)
                            onOpenNoteDialog(
                                EditorDialogState.AddOrEditNote(
                                    existingId = note.id,
                                    initialText = note.text,
                                    normX = note.rect.left,
                                    normY = note.rect.top
                                )
                            )
                        }
                ) {
                    StickyNoteBubble(text = note.text)
                }
            }

            // 6.5 Live WYSIWYG Document Watermark, Header/Bates Prefix & Page Numbering Preview
            val overlay = state.documentOverlay
            if (overlay.watermarkText.isNotBlank()) {
                val wmSizeSp = (pageW / 12f / density.density).coerceIn(16f, 44f).sp
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = overlay.watermarkText.trim(),
                        color = Color(0xFF5A6072).copy(alpha = overlay.watermarkOpacity.coerceIn(0.05f, 0.55f)),
                        fontSize = wmSizeSp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer { rotationZ = -36f }
                    )
                }
            }
            if (overlay.headerPrefix.isNotBlank()) {
                val hdrSp = (8.5f * (pageW / 595f)).coerceIn(7f, 11f).sp
                Text(
                    text = "${overlay.headerPrefix.trim()}  ${String.format("%04d", state.currentPageIndex + 1)}",
                    color = Color(0xFF525866),
                    fontSize = hdrSp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            if (overlay.showPageNumbers) {
                val numSp = (8.5f * (pageW / 595f)).coerceIn(7f, 11f).sp
                Text(
                    text = "Page ${state.currentPageIndex + 1} of ${state.pageSlots.size.coerceAtLeast(1)}",
                    color = Color(0xFF525866),
                    fontSize = numSp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            // 7. Executive Floating Selection Action Bar anchored near selected object
            val selectedAnn = pageAnnotations.firstOrNull { it.id == state.selectedAnnotationId }
            if (selectedAnn != null && state.pendingPlacement == null) {
                val anchorRect = annotationBoundingRect(selectedAnn)
                val barY = if (anchorRect.top > 0.14f) {
                    ((anchorRect.top * pageH) - with(density) { 42.dp.toPx() }).roundToInt()
                } else {
                    ((anchorRect.bottom * pageH) + with(density) { 8.dp.toPx() }).roundToInt()
                }.coerceIn(8, (pageH - with(density) { 44.dp.toPx() }).roundToInt().coerceAtLeast(8))
                val barX = (anchorRect.left * pageW).roundToInt().coerceIn(8, (pageW - with(density) { 180.dp.toPx() }).roundToInt().coerceAtLeast(8))

                Row(
                    modifier = Modifier
                        .offset { IntOffset(barX, barY) }
                        .tactileRaised(cornerRadius = 10.dp, elevation = 6.dp)
                        .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(10.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                        .testTag("selection_action_bar"),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedAnn is StagedAnnotation.FreeText || selectedAnn is StagedAnnotation.StickyNote) {
                        QuickPillAction(
                            icon = Icons.Outlined.Edit,
                            description = stringResource(R.string.edit_edit_text),
                            tint = SaWLimColors.TextPrimary,
                            onClick = {
                                when (selectedAnn) {
                                    is StagedAnnotation.FreeText -> onOpenTextDialog(
                                        EditorDialogState.AddOrEditText(
                                            existingId = selectedAnn.id,
                                            initialText = selectedAnn.text,
                                            normX = selectedAnn.rect.left,
                                            normY = selectedAnn.rect.top,
                                            fontSizePt = selectedAnn.fontSizePt
                                        )
                                    )
                                    is StagedAnnotation.StickyNote -> onOpenNoteDialog(
                                        EditorDialogState.AddOrEditNote(
                                            existingId = selectedAnn.id,
                                            initialText = selectedAnn.text,
                                            normX = selectedAnn.rect.left,
                                            normY = selectedAnn.rect.top
                                        )
                                    )
                                }
                            }
                        )
                    }
                    QuickPillAction(
                        icon = Icons.Outlined.ContentCopy,
                        description = stringResource(R.string.pro_duplicate_object),
                        tint = SaWLimColors.TextPrimary,
                        onClick = onDuplicateSelected
                    )
                    QuickPillAction(
                        icon = Icons.Outlined.FlipToFront,
                        description = stringResource(R.string.pro_bring_to_front),
                        tint = SaWLimColors.TextPrimary,
                        onClick = onBringToFront
                    )
                    QuickPillAction(
                        icon = Icons.Outlined.DeleteOutline,
                        description = stringResource(R.string.edit_delete_selected),
                        tint = SaWLimColors.PdfRed,
                        onClick = onDeleteSelected
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPillAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color = SaWLimColors.TextPrimary,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(17.dp))
    }
}

private fun findSpanAt(spans: List<PdfTextSpan>, nx: Float, ny: Float): PdfTextSpan? {
    val tol = 0.015f
    return spans.firstOrNull { span ->
        val r = span.rect
        nx in (r.left - tol)..(r.right + tol) && ny in (r.top - tol)..(r.bottom + tol)
    }
}

private fun findAnnotationAt(annotations: List<StagedAnnotation>, nx: Float, ny: Float): StagedAnnotation? {
    val tol = 0.025f
    return annotations.asReversed().firstOrNull { ann ->
        val r = annotationBoundingRect(ann)
        nx in (r.left - tol)..(r.right + tol) && ny in (r.top - tol)..(r.bottom + tol)
    }
}

private fun isOnResizeHandle(ann: StagedAnnotation, nx: Float, ny: Float): Boolean {
    if (ann is StagedAnnotation.InkStroke) return false
    val r = annotationBoundingRect(ann)
    return abs(nx - r.right) <= 0.045f && abs(ny - r.bottom) <= 0.035f
}

private fun annotationBoundingRect(ann: StagedAnnotation): NormRect = when (ann) {
    is StagedAnnotation.Highlight -> ann.rect.normalized()
    is StagedAnnotation.Underline -> ann.rect.normalized()
    is StagedAnnotation.Strikeout -> ann.rect.normalized()
    is StagedAnnotation.Shape -> ann.rect.normalized()
    is StagedAnnotation.FreeText -> ann.rect.normalized()
    is StagedAnnotation.StickyNote -> ann.rect.normalized()
    is StagedAnnotation.EmbeddedImage -> ann.rect.normalized()
    is StagedAnnotation.Redaction -> ann.rect.normalized()
    is StagedAnnotation.Stamp -> ann.rect.normalized()
    is StagedAnnotation.InkStroke -> {
        if (ann.points.isEmpty()) NormRect(0f, 0f, 0.1f, 0.1f)
        else NormRect(
            ann.points.minOf { it.x },
            ann.points.minOf { it.y },
            ann.points.maxOf { it.x },
            ann.points.maxOf { it.y }
        )
    }
}

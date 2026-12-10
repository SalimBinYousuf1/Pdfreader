package com.example.feature.edit

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.prefs.AppPreferences
import com.example.data.repository.AnnotationRepository
import com.example.data.repository.FileRepository
import com.example.data.saf.UriResolver
import com.example.domain.model.DocumentOverlayConfig
import com.example.domain.model.EditorPageSlot
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.PdfPageSource
import com.example.domain.model.PdfSearchMatch
import com.example.domain.model.SavedSignature
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.StampPreset
import com.example.domain.model.TextAlignMode
import com.example.pdf.PageBitmapCache
import com.example.pdf.PdfOpenResult
import com.example.pdf.PdfPageSize
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfTextSpan
import com.example.pdf.PdfWriter
import com.example.ui.components.swapPageSlotsAndAnnotations
import com.example.ui.components.withPageIndex
import com.example.util.safeDecodeUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class EditPdfViewModel(
    encodedUri: String,
    initialSegment: Int,
    private val fileRepository: FileRepository,
    private val annotationRepository: AnnotationRepository,
    private val preferences: AppPreferences,
    private val uriResolver: UriResolver,
    private val bitmapCache: PageBitmapCache,
    private val renderEngine: PdfRenderEngine,
    private val pdfWriter: PdfWriter
) : ViewModel() {

    val uriString: String = safeDecodeUri(encodedUri)
    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()
    private var originalPageSizes: List<PdfPageSize> = emptyList()
    private val cachedTextSpans = mutableMapOf<Int, List<PdfTextSpan>>()
    private var saveJob: Job? = null
    private var searchJob: Job? = null
    private var baselineSnapshot: EditorSnapshot? = null
    private var baselineOverlay: DocumentOverlayConfig = DocumentOverlayConfig()

    private val initialMode = when (initialSegment) {
        1 -> EditorWorkspaceMode.MARKUP
        2 -> EditorWorkspaceMode.SIGN_FILL
        3 -> EditorWorkspaceMode.PAGES
        else -> EditorWorkspaceMode.EDIT
    }

    private val initialTool = when (initialMode) {
        EditorWorkspaceMode.MARKUP -> ProEditorTool.PEN
        EditorWorkspaceMode.SIGN_FILL -> ProEditorTool.SIGNATURE
        else -> ProEditorTool.EDIT_PDF_TEXT
    }

    private val _uiState = MutableStateFlow(
        ProEditorUiState(
            workspaceMode = initialMode,
            activeTool = initialTool,
            isOrganizerOpen = initialMode == EditorWorkspaceMode.PAGES
        )
    )
    val uiState: StateFlow<ProEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.savedSignatures.collect { sigs ->
                _uiState.update { it.copy(savedSignatures = sigs) }
            }
        }
        viewModelScope.launch {
            preferences.userName.collect { name ->
                _uiState.update { it.copy(userName = name) }
            }
        }
        loadDocument()
    }

    private fun loadDocument() {
        viewModelScope.launch {
            val file = fileRepository.getByUri(uriString)
            val staged = annotationRepository.getAnnotations(uriString)
            val canOverwrite = uriResolver.hasWritePermission(uriString)
            when (val open = renderEngine.open(uriString)) {
                is PdfOpenResult.Opened -> {
                    originalPageSizes = open.pageSizes
                    val slots = (0 until open.pageCount).map { idx ->
                        EditorPageSlot(
                            id = "orig_${idx}_${UUID.randomUUID().toString().take(4)}",
                            source = PdfPageSource.Original(idx)
                        )
                    }
                    baselineSnapshot = EditorSnapshot(slots, emptyList(), null)
                    _uiState.update {
                        it.copy(
                            fileName = file?.name ?: "Document.pdf",
                            pageSlots = slots,
                            annotations = staged,
                            canOverwriteOriginal = canOverwrite,
                            hasUnsavedChanges = staged.isNotEmpty()
                        )
                    }
                    renderCurrentPage()
                    scanSpansForCurrentPage()
                }
                is PdfOpenResult.Failed -> {
                    val fallbackSlots = listOf(
                        EditorPageSlot(id = "blank_0", source = PdfPageSource.Blank(595f, 842f))
                    )
                    baselineSnapshot = EditorSnapshot(fallbackSlots, emptyList(), null)
                    _uiState.update {
                        it.copy(
                            fileName = file?.name ?: "Document.pdf",
                            pageSlots = fallbackSlots,
                            annotations = staged,
                            canOverwriteOriginal = canOverwrite
                        )
                    }
                }
            }
        }
    }

    private fun pushSnapshot() {
        val state = _uiState.value
        undoStack.addLast(EditorSnapshot(state.pageSlots, state.annotations, state.selectedAnnotationId))
        if (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        val cur = _uiState.value
        val base = baselineSnapshot
        val changed = base == null ||
            cur.pageSlots != base.pages ||
            cur.annotations != base.annotations ||
            cur.documentOverlay != baselineOverlay
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasUnsavedChanges = changed
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val cur = _uiState.value
        redoStack.addLast(EditorSnapshot(cur.pageSlots, cur.annotations, cur.selectedAnnotationId))
        val prev = undoStack.removeLast()
        val safePage = cur.currentPageIndex.coerceIn(0, (prev.pages.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                pageSlots = prev.pages,
                annotations = prev.annotations,
                selectedAnnotationId = prev.selectedId,
                currentPageIndex = safePage
            )
        }
        syncHistoryFlags()
        renderCurrentPage()
        scanSpansForCurrentPage()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val cur = _uiState.value
        undoStack.addLast(EditorSnapshot(cur.pageSlots, cur.annotations, cur.selectedAnnotationId))
        val next = redoStack.removeLast()
        val safePage = cur.currentPageIndex.coerceIn(0, (next.pages.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                pageSlots = next.pages,
                annotations = next.annotations,
                selectedAnnotationId = next.selectedId,
                currentPageIndex = safePage
            )
        }
        syncHistoryFlags()
        renderCurrentPage()
        scanSpansForCurrentPage()
    }

    fun setWorkspaceMode(mode: EditorWorkspaceMode) {
        if (mode == EditorWorkspaceMode.PAGES) {
            _uiState.update { it.copy(workspaceMode = mode, isOrganizerOpen = true, pendingPlacement = null) }
            ensureThumbnailsRendered()
            return
        }
        val nextTool = when (mode) {
            EditorWorkspaceMode.EDIT ->
                if (_uiState.value.activeTool.defaultMode == EditorWorkspaceMode.EDIT) _uiState.value.activeTool
                else ProEditorTool.EDIT_PDF_TEXT
            EditorWorkspaceMode.MARKUP ->
                if (_uiState.value.activeTool.defaultMode == EditorWorkspaceMode.MARKUP) _uiState.value.activeTool
                else ProEditorTool.PEN
            EditorWorkspaceMode.SIGN_FILL ->
                if (_uiState.value.activeTool.defaultMode == EditorWorkspaceMode.SIGN_FILL) _uiState.value.activeTool
                else ProEditorTool.SIGNATURE
            EditorWorkspaceMode.PAGES -> _uiState.value.activeTool
        }
        _uiState.update {
            it.copy(
                workspaceMode = mode,
                activeTool = nextTool,
                isOrganizerOpen = false,
                pendingPlacement = null
            )
        }
        if (nextTool == ProEditorTool.EDIT_PDF_TEXT) scanSpansForCurrentPage()
    }

    fun selectTool(tool: ProEditorTool, onOpenImagePicker: () -> Unit = {}, onRequestSignature: () -> Unit = {}) {
        when (tool) {
            ProEditorTool.ADD_IMAGE -> {
                _uiState.update { it.copy(activeTool = tool, selectedAnnotationId = null) }
                onOpenImagePicker()
            }
            ProEditorTool.SIGNATURE -> {
                _uiState.update { it.copy(activeTool = tool, selectedAnnotationId = null) }
                onRequestSignature()
            }
            ProEditorTool.AUTOFILL_NAME -> {
                val fillName = _uiState.value.userName.ifBlank { AppPreferences.DEFAULT_USER_NAME }
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        pendingPlacement = PendingPlacement.AutoFillName(fillName),
                        selectedAnnotationId = null
                    )
                }
            }
            ProEditorTool.STAMP -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        selectedAnnotationId = null,
                        dialogState = EditorDialogState.StampPicker
                    )
                }
            }
            ProEditorTool.CHECKMARK -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        activeShapeKind = ShapeKind.CHECKMARK,
                        pendingPlacement = PendingPlacement.QuickShape(ShapeKind.CHECKMARK),
                        selectedAnnotationId = null
                    )
                }
            }
            ProEditorTool.CROSS -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        activeShapeKind = ShapeKind.CROSS,
                        pendingPlacement = PendingPlacement.QuickShape(ShapeKind.CROSS),
                        selectedAnnotationId = null
                    )
                }
            }
            ProEditorTool.DATE_STAMP -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        pendingPlacement = PendingPlacement.DateStamp,
                        selectedAnnotationId = null
                    )
                }
            }
            ProEditorTool.MARKER -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        strokeWidthNorm = 0.018f,
                        pendingPlacement = null,
                        selectedAnnotationId = null
                    )
                }
            }
            ProEditorTool.PEN -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        strokeWidthNorm = 0.0055f,
                        pendingPlacement = null,
                        selectedAnnotationId = null
                    )
                }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        activeTool = tool,
                        pendingPlacement = null,
                        selectedAnnotationId = if (tool == ProEditorTool.SELECT) it.selectedAnnotationId else null
                    )
                }
                if (tool == ProEditorTool.EDIT_PDF_TEXT) scanSpansForCurrentPage()
            }
        }
    }

    fun selectShapeKind(kind: ShapeKind) {
        _uiState.update { state ->
            val selId = state.selectedAnnotationId
            if (selId != null && state.annotations.any { it.id == selId && it is StagedAnnotation.Shape }) {
                pushSnapshot()
                state.copy(
                    activeShapeKind = kind,
                    annotations = state.annotations.map { ann ->
                        if (ann.id == selId && ann is StagedAnnotation.Shape) ann.copy(kind = kind) else ann
                    }
                )
            } else {
                state.copy(activeShapeKind = kind, activeTool = ProEditorTool.SHAPE, workspaceMode = EditorWorkspaceMode.MARKUP)
            }
        }
    }

    fun toggleShapeFilled() {
        _uiState.update { state ->
            val nextFilled = !state.activeShapeFilled
            val selId = state.selectedAnnotationId
            if (selId != null && state.annotations.any { it.id == selId && it is StagedAnnotation.Shape }) {
                pushSnapshot()
                state.copy(
                    activeShapeFilled = nextFilled,
                    annotations = state.annotations.map { ann ->
                        if (ann.id == selId && ann is StagedAnnotation.Shape) {
                            ann.copy(
                                fillColorArgb = if (nextFilled) ann.colorArgb else 0L,
                                fillOpacity = if (nextFilled) 0.18f else 0f
                            )
                        } else ann
                    }
                )
            } else {
                state.copy(activeShapeFilled = nextFilled)
            }
        }
    }

    fun selectColor(colorArgb: Long) {
        _uiState.update { state ->
            val selId = state.selectedAnnotationId
            val updatedAnns = if (selId != null) {
                val target = state.annotations.firstOrNull { it.id == selId }
                if (target != null && target.colorArgb != colorArgb) {
                    pushSnapshot()
                    state.annotations.map { ann ->
                        if (ann.id == selId) recolorAnnotation(ann, colorArgb) else ann
                    }
                } else state.annotations
            } else state.annotations

            state.copy(selectedColorArgb = colorArgb, annotations = updatedAnns)
        }
    }

    fun setStrokeWidth(widthNorm: Float) {
        val clamped = widthNorm.coerceIn(0.002f, 0.032f)
        _uiState.update { state ->
            val selId = state.selectedAnnotationId
            val updated = if (selId != null) {
                val target = state.annotations.firstOrNull { it.id == selId }
                if (target is StagedAnnotation.InkStroke || target is StagedAnnotation.Shape) {
                    pushSnapshot()
                    state.annotations.map { ann ->
                        when {
                            ann.id == selId && ann is StagedAnnotation.InkStroke -> ann.copy(strokeWidthNorm = clamped)
                            ann.id == selId && ann is StagedAnnotation.Shape -> ann.copy(strokeWidthNorm = clamped.coerceAtMost(0.015f))
                            else -> ann
                        }
                    }
                } else state.annotations
            } else state.annotations
            state.copy(strokeWidthNorm = clamped, annotations = updated)
        }
    }

    fun updateTextStyle(transform: (ProTextStyleState) -> ProTextStyleState) {
        _uiState.update { state ->
            val nextStyle = transform(state.textStyle).let {
                it.copy(fontSizePt = it.fontSizePt.coerceIn(8f, 44f))
            }
            val selId = state.selectedAnnotationId
            val updated = if (selId != null && state.annotations.any { it.id == selId && it is StagedAnnotation.FreeText }) {
                pushSnapshot()
                state.annotations.map { ann ->
                    if (ann.id == selId && ann is StagedAnnotation.FreeText) {
                        ann.copy(
                            fontSizePt = nextStyle.fontSizePt,
                            isBold = nextStyle.isBold,
                            isItalic = nextStyle.isItalic,
                            isUnderline = nextStyle.isUnderline,
                            isStrikethrough = nextStyle.isStrikethrough,
                            align = nextStyle.align,
                            bgColorArgb = if (nextStyle.hasWhiteBackground) 0xFFFFFFFFL else 0L
                        )
                    } else ann
                }
            } else state.annotations
            state.copy(textStyle = nextStyle, annotations = updated)
        }
    }

    fun openDialog(dialog: EditorDialogState) {
        _uiState.update { it.copy(dialogState = dialog) }
    }

    fun closeDialog() {
        _uiState.update { it.copy(dialogState = EditorDialogState.None) }
    }

    fun selectAnnotation(id: String?) {
        val ann = _uiState.value.annotations.firstOrNull { it.id == id }
        _uiState.update { state ->
            val syncedTextStyle = if (ann is StagedAnnotation.FreeText) {
                ProTextStyleState(
                    fontSizePt = ann.fontSizePt,
                    isBold = ann.isBold,
                    isItalic = ann.isItalic,
                    isUnderline = ann.isUnderline,
                    isStrikethrough = ann.isStrikethrough,
                    align = ann.align,
                    hasWhiteBackground = ann.bgColorArgb != 0L
                )
            } else state.textStyle
            state.copy(
                selectedAnnotationId = id,
                selectedColorArgb = ann?.colorArgb ?: state.selectedColorArgb,
                textStyle = syncedTextStyle
            )
        }
    }

    fun setZoomScale(scale: Float) {
        _uiState.update { it.copy(zoomScale = scale.coerceIn(1f, 4f)) }
    }

    fun goToPage(index: Int) {
        val total = _uiState.value.pageSlots.size
        if (index !in 0 until total) return
        _uiState.update {
            it.copy(
                currentPageIndex = index,
                selectedAnnotationId = null,
                detectedTextSpans = emptyList(),
                isOrganizerOpen = false
            )
        }
        renderCurrentPage()
        scanSpansForCurrentPage()
    }

    private fun renderCurrentPage() {
        val state = _uiState.value
        val slot = state.pageSlots.getOrNull(state.currentPageIndex) ?: return
        when (val src = slot.source) {
            is PdfPageSource.Original -> {
                val baseSize = originalPageSizes.getOrNull(src.originalIndex) ?: PdfPageSize(595, 842)
                val swapped = slot.rotationDelta % 180 != 0
                val w = if (swapped) baseSize.heightPx else baseSize.widthPx
                val h = if (swapped) baseSize.widthPx else baseSize.heightPx
                val aspect = (w.toFloat() / h.coerceAtLeast(1).toFloat()).coerceIn(0.4f, 2.5f)
                viewModelScope.launch {
                    val bmp = renderEngine.renderPage(uriString, src.originalIndex, 1080, isThumbnail = false).getOrNull()
                    val rotated = if (bmp != null && slot.rotationDelta != 0) rotateBitmap(bmp, slot.rotationDelta) else bmp
                    _uiState.update { it.copy(pageBitmap = rotated, pageAspectRatio = aspect) }
                }
            }
            is PdfPageSource.Blank -> {
                val swapped = slot.rotationDelta % 180 != 0
                val w = if (swapped) src.heightPt else src.widthPt
                val h = if (swapped) src.widthPt else src.heightPt
                _uiState.update {
                    it.copy(
                        pageBitmap = null,
                        pageAspectRatio = (w / h.coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
                    )
                }
            }
        }
    }

    private fun scanSpansForCurrentPage() {
        val state = _uiState.value
        val slot = state.pageSlots.getOrNull(state.currentPageIndex) ?: return
        val origIdx = (slot.source as? PdfPageSource.Original)?.originalIndex
        if (origIdx == null || slot.rotationDelta != 0) {
            _uiState.update { it.copy(detectedTextSpans = emptyList(), isScanningText = false) }
            return
        }
        cachedTextSpans[origIdx]?.let { cached ->
            _uiState.update { it.copy(detectedTextSpans = cached, isScanningText = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningText = true) }
            val spans = pdfWriter.extractPageTextSpans(uriString, origIdx)
            cachedTextSpans[origIdx] = spans
            if (_uiState.value.currentPageIndex == state.currentPageIndex) {
                _uiState.update { it.copy(detectedTextSpans = spans, isScanningText = false) }
            }
        }
    }

    fun ensureThumbnailsRendered() {
        val slots = _uiState.value.pageSlots
        viewModelScope.launch {
            val capped = slots.take(80)
            for (slot in capped) {
                if (_uiState.value.thumbnails.containsKey(slot.id)) continue
                if (slot.source is PdfPageSource.Original) {
                    val raw = renderEngine.renderPage(uriString, slot.source.originalIndex, 200, isThumbnail = true).getOrNull()
                    val thumb = if (raw != null && slot.rotationDelta != 0) rotateBitmap(raw, slot.rotationDelta) else raw
                    _uiState.update { it.copy(thumbnails = it.thumbnails + (slot.id to thumb)) }
                } else {
                    _uiState.update { it.copy(thumbnails = it.thumbnails + (slot.id to null)) }
                }
                yield()
            }
        }
    }

    fun setOrganizerOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isOrganizerOpen = open,
                workspaceMode = if (open) EditorWorkspaceMode.PAGES else EditorWorkspaceMode.EDIT
            )
        }
        if (open) ensureThumbnailsRendered()
    }

    fun addInkStroke(points: List<NormPoint>) {
        if (points.size < 2) return
        val s = _uiState.value
        val isMarker = s.activeTool == ProEditorTool.MARKER
        pushSnapshot()
        val stroke = StagedAnnotation.InkStroke(
            id = UUID.randomUUID().toString(),
            pageIndex = s.currentPageIndex,
            colorArgb = s.selectedColorArgb,
            strokeWidthNorm = if (isMarker) s.strokeWidthNorm.coerceAtLeast(0.015f) else s.strokeWidthNorm.coerceAtMost(0.014f),
            points = points,
            opacity = if (isMarker) 0.36f else 1f
        )
        _uiState.update { it.copy(annotations = it.annotations + stroke, selectedAnnotationId = stroke.id) }
        syncHistoryFlags()
    }

    fun addBoxAnnotation(rect: NormRect) {
        val norm = rect.normalized()
        val finalRect = if ((norm.right - norm.left) < 0.03f && (norm.bottom - norm.top) < 0.02f) {
            NormRect(norm.left, norm.top, (norm.left + 0.24f).coerceAtMost(0.98f), (norm.top + 0.06f).coerceAtMost(0.98f))
        } else norm

        val s = _uiState.value
        val newAnn: StagedAnnotation = when (s.activeTool) {
            ProEditorTool.HIGHLIGHT -> StagedAnnotation.Highlight(UUID.randomUUID().toString(), s.currentPageIndex, s.selectedColorArgb, finalRect)
            ProEditorTool.UNDERLINE -> StagedAnnotation.Underline(UUID.randomUUID().toString(), s.currentPageIndex, s.selectedColorArgb, finalRect)
            ProEditorTool.STRIKEOUT -> StagedAnnotation.Strikeout(UUID.randomUUID().toString(), s.currentPageIndex, s.selectedColorArgb, finalRect)
            ProEditorTool.WHITEOUT -> StagedAnnotation.Redaction(UUID.randomUUID().toString(), s.currentPageIndex, 0xFFFFFFFFL, finalRect)
            ProEditorTool.REDACT -> StagedAnnotation.Redaction(UUID.randomUUID().toString(), s.currentPageIndex, 0xFF111118L, finalRect)
            ProEditorTool.SHAPE -> StagedAnnotation.Shape(
                id = UUID.randomUUID().toString(),
                pageIndex = s.currentPageIndex,
                colorArgb = s.selectedColorArgb,
                kind = s.activeShapeKind,
                rect = finalRect,
                strokeWidthNorm = s.strokeWidthNorm.coerceIn(0.0025f, 0.012f),
                fillColorArgb = if (s.activeShapeFilled) s.selectedColorArgb else 0L,
                fillOpacity = if (s.activeShapeFilled) 0.18f else 0f
            )
            else -> return
        }
        pushSnapshot()
        _uiState.update { it.copy(annotations = it.annotations + newAnn, selectedAnnotationId = newAnn.id) }
        syncHistoryFlags()
    }

    fun commitTextDialog(dialog: EditorDialogState.AddOrEditText, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) {
            closeDialog()
            return
        }
        val s = _uiState.value
        pushSnapshot()
        val updated = if (dialog.existingId != null) {
            s.annotations.map { ann ->
                if (ann.id == dialog.existingId && ann is StagedAnnotation.FreeText) {
                    val estLines = cleaned.lines().size.coerceAtLeast(1)
                    val neededH = (estLines * 0.042f + 0.025f).coerceIn(ann.rect.height, 0.55f)
                    val neededW = if (estLines > 1 || cleaned.length > 36) maxOf(ann.rect.width, 0.56f) else ann.rect.width
                    val nLeft = ann.rect.left.coerceIn(0.02f, (0.98f - neededW).coerceAtLeast(0.02f))
                    val nTop = ann.rect.top.coerceIn(0.02f, (0.98f - neededH).coerceAtLeast(0.02f))
                    ann.copy(
                        text = cleaned,
                        rect = NormRect(nLeft, nTop, (nLeft + neededW).coerceAtMost(0.98f), (nTop + neededH).coerceAtMost(0.98f))
                    )
                } else ann
            }
        } else {
            val estLines = cleaned.lines().size.coerceAtLeast(1)
            val rect = dialog.replacingPdfSpanRect?.let { spanR ->
                val padX = 0.006f
                val padY = 0.005f
                NormRect(
                    left = (spanR.left - padX).coerceIn(0f, 0.9f),
                    top = (spanR.top - padY).coerceIn(0f, 0.9f),
                    right = maxOf(spanR.right + padX * 3f, spanR.left + 0.16f).coerceIn(0.1f, 0.98f),
                    bottom = maxOf(spanR.bottom + padY * 2f, spanR.top + 0.036f).coerceIn(0.04f, 0.98f)
                )
            } ?: run {
                val boxW = if (estLines > 1 || cleaned.length > 36) 0.60f else 0.34f
                val boxH = (estLines * 0.042f + 0.032f).coerceIn(0.075f, 0.52f)
                val left = dialog.normX.coerceIn(0.04f, (0.96f - boxW).coerceAtLeast(0.04f))
                val top = dialog.normY.coerceIn(0.04f, (0.96f - boxH).coerceAtLeast(0.04f))
                NormRect(left, top, (left + boxW).coerceAtMost(0.96f), (top + boxH).coerceAtMost(0.96f))
            }
            val isReplacement = dialog.replacingPdfSpanRect != null
            val textItem = StagedAnnotation.FreeText(
                id = UUID.randomUUID().toString(),
                pageIndex = s.currentPageIndex,
                colorArgb = if (isReplacement) 0xFF111118L else s.selectedColorArgb,
                text = cleaned,
                rect = rect,
                fontSizePt = dialog.fontSizePt.coerceIn(8f, 36f),
                isBold = s.textStyle.isBold,
                isItalic = s.textStyle.isItalic,
                isUnderline = s.textStyle.isUnderline,
                isStrikethrough = s.textStyle.isStrikethrough,
                align = s.textStyle.align,
                bgColorArgb = if (isReplacement || s.textStyle.hasWhiteBackground) 0xFFFFFFFFL else 0L
            )
            _uiState.update { it.copy(selectedAnnotationId = textItem.id) }
            s.annotations + textItem
        }
        _uiState.update { it.copy(annotations = updated, dialogState = EditorDialogState.None) }
        syncHistoryFlags()
    }

    fun commitStickyNote(dialog: EditorDialogState.AddOrEditNote, text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            closeDialog()
            return
        }
        val s = _uiState.value
        pushSnapshot()
        val updated = if (dialog.existingId != null) {
            s.annotations.map { ann ->
                if (ann.id == dialog.existingId && ann is StagedAnnotation.StickyNote) ann.copy(text = cleaned) else ann
            }
        } else {
            val l = dialog.normX.coerceIn(0.04f, 0.66f)
            val t = dialog.normY.coerceIn(0.04f, 0.82f)
            val note = StagedAnnotation.StickyNote(
                id = UUID.randomUUID().toString(),
                pageIndex = s.currentPageIndex,
                colorArgb = 0xFFFFE27AL,
                text = cleaned,
                rect = NormRect(l, t, (l + 0.30f).coerceAtMost(0.96f), (t + 0.13f).coerceAtMost(0.96f))
            )
            s.annotations + note
        }
        _uiState.update { it.copy(annotations = updated, dialogState = EditorDialogState.None) }
        syncHistoryFlags()
    }

    fun armPendingPlacement(placement: PendingPlacement) {
        _uiState.update {
            it.copy(
                pendingPlacement = placement,
                dialogState = EditorDialogState.None,
                selectedAnnotationId = null
            )
        }
    }

    fun placePendingAt(normX: Float, normY: Float) {
        val s = _uiState.value
        val pending = s.pendingPlacement ?: return
        pushSnapshot()
        val newAnns: List<StagedAnnotation> = when (pending) {
            is PendingPlacement.SignatureStrokes -> {
                val boxW = 0.34f
                val boxH = 0.12f
                val bx = (normX - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val by = (normY - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                pending.strokes.filter { it.size >= 2 }.map { pts ->
                    StagedAnnotation.InkStroke(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        colorArgb = pending.colorArgb,
                        strokeWidthNorm = 0.0055f,
                        points = pts.map { NormPoint(bx + it.x * boxW, by + it.y * boxH) }
                    )
                }
            }
            is PendingPlacement.TypedSignature -> {
                val boxW = 0.34f
                val boxH = 0.08f
                val bx = (normX - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val by = (normY - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                listOf(
                    StagedAnnotation.FreeText(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        colorArgb = pending.colorArgb,
                        text = pending.text,
                        rect = NormRect(bx, by, bx + boxW, by + boxH),
                        fontSizePt = 20f,
                        isItalic = true,
                        isUnderline = true,
                        align = TextAlignMode.CENTER
                    )
                )
            }
            is PendingPlacement.AutoFillName -> {
                val boxW = 0.28f
                val boxH = 0.048f
                val bx = (normX - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val by = (normY - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                listOf(
                    StagedAnnotation.FreeText(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        colorArgb = s.selectedColorArgb,
                        text = pending.fullName,
                        rect = NormRect(bx, by, bx + boxW, by + boxH),
                        fontSizePt = 13.5f,
                        isBold = true
                    )
                )
            }
            is PendingPlacement.StampItem -> {
                val boxW = 0.30f
                val boxH = 0.07f
                val bx = (normX - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val by = (normY - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                listOf(
                    StagedAnnotation.Stamp(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        colorArgb = pending.colorArgb,
                        preset = pending.preset,
                        label = pending.customLabel.ifBlank { pending.preset.defaultLabel },
                        rect = NormRect(bx, by, bx + boxW, by + boxH)
                    )
                )
            }
            is PendingPlacement.QuickShape -> {
                val boxSize = 0.075f
                val bx = (normX - boxSize * 0.5f).coerceIn(0.02f, 1f - boxSize - 0.02f)
                val by = (normY - boxSize * 0.5f).coerceIn(0.02f, 1f - boxSize - 0.02f)
                listOf(
                    StagedAnnotation.Shape(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        colorArgb = s.selectedColorArgb,
                        kind = pending.kind,
                        rect = NormRect(bx, by, bx + boxSize, by + boxSize),
                        strokeWidthNorm = 0.006f
                    )
                )
            }
            PendingPlacement.DateStamp -> {
                val formatted = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date())
                val boxW = 0.24f
                val boxH = 0.045f
                val bx = (normX - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val by = (normY - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                listOf(
                    StagedAnnotation.FreeText(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        colorArgb = s.selectedColorArgb,
                        text = formatted,
                        rect = NormRect(bx, by, bx + boxW, by + boxH),
                        fontSizePt = 13f,
                        isBold = true
                    )
                )
            }
            is PendingPlacement.ImageUri -> {
                val boxW = 0.34f
                val boxH = 0.22f
                val bx = (normX - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val by = (normY - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                listOf(
                    StagedAnnotation.EmbeddedImage(
                        id = UUID.randomUUID().toString(),
                        pageIndex = s.currentPageIndex,
                        imageUri = pending.uriString,
                        rect = NormRect(bx, by, bx + boxW, by + boxH)
                    )
                )
            }
        }
        val keepRepeat = pending is PendingPlacement.QuickShape
        _uiState.update {
            it.copy(
                annotations = it.annotations + newAnns,
                selectedAnnotationId = newAnns.lastOrNull()?.id,
                pendingPlacement = if (keepRepeat) pending else null
            )
        }
        syncHistoryFlags()
    }

    fun saveSignatureToLibrary(label: String, colorArgb: Long, strokes: List<List<NormPoint>>) {
        viewModelScope.launch {
            preferences.saveSignature(
                SavedSignature(
                    id = UUID.randomUUID().toString(),
                    label = label.ifBlank { "Signature" },
                    colorArgb = colorArgb,
                    strokes = strokes,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteSavedSignature(id: String) {
        viewModelScope.launch { preferences.deleteSignature(id) }
    }

    fun setSelectedOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.1f, 1f)
        val selId = _uiState.value.selectedAnnotationId ?: return
        _uiState.update { state ->
            state.copy(
                annotations = state.annotations.map { ann ->
                    if (ann.id == selId) withOpacity(ann, clamped) else ann
                }
            )
        }
        syncHistoryFlags()
    }

    fun toggleSnapGuides() {
        _uiState.update {
            it.copy(
                snapGuidesEnabled = !it.snapGuidesEnabled,
                isSnappedCenterX = false,
                isSnappedCenterY = false
            )
        }
    }

    fun nudgeSelected(dxNorm: Float, dyNorm: Float) {
        val selId = _uiState.value.selectedAnnotationId ?: return
        pushSnapshot()
        _uiState.update { state ->
            state.copy(
                annotations = state.annotations.map { ann ->
                    if (ann.id == selId) translateAnnotation(ann, dxNorm, dyNorm) else ann
                }
            )
        }
        syncHistoryFlags()
    }

    fun moveSelectedBy(dxNorm: Float, dyNorm: Float, recordUndo: Boolean = false) {
        val selId = _uiState.value.selectedAnnotationId ?: return
        if (recordUndo) pushSnapshot()
        _uiState.update { state ->
            var snappedX = false
            var snappedY = false
            val updated = state.annotations.map { ann ->
                if (ann.id != selId) ann
                else {
                    val moved = translateAnnotation(ann, dxNorm, dyNorm)
                    if (state.snapGuidesEnabled) {
                        val rect = annotationBounds(moved)
                        var adjDx = 0f
                        var adjDy = 0f
                        if (kotlin.math.abs(rect.centerX - 0.5f) < 0.012f) {
                            adjDx = 0.5f - rect.centerX
                            snappedX = true
                        }
                        if (kotlin.math.abs(rect.centerY - 0.5f) < 0.012f) {
                            adjDy = 0.5f - rect.centerY
                            snappedY = true
                        }
                        if (adjDx != 0f || adjDy != 0f) translateAnnotation(moved, adjDx, adjDy) else moved
                    } else moved
                }
            }
            state.copy(
                annotations = updated,
                isSnappedCenterX = snappedX,
                isSnappedCenterY = snappedY
            )
        }
        if (recordUndo) syncHistoryFlags()
    }

    fun beginDragMutation() {
        pushSnapshot()
    }

    fun endDragMutation() {
        if (_uiState.value.isSnappedCenterX || _uiState.value.isSnappedCenterY) {
            _uiState.update { it.copy(isSnappedCenterX = false, isSnappedCenterY = false) }
        }
    }

    fun resizeSelectedBy(dxNorm: Float, dyNorm: Float) {
        val selId = _uiState.value.selectedAnnotationId ?: return
        _uiState.update { state ->
            state.copy(
                annotations = state.annotations.map { ann ->
                    if (ann.id == selId) resizeAnnotation(ann, dxNorm, dyNorm) else ann
                }
            )
        }
    }

    fun duplicateSelected() {
        val s = _uiState.value
        val target = s.annotations.firstOrNull { it.id == s.selectedAnnotationId } ?: return
        pushSnapshot()
        val copy = translateAnnotation(target, 0.03f, 0.03f).let { moved ->
            val newId = UUID.randomUUID().toString()
            when (moved) {
                is StagedAnnotation.InkStroke -> moved.copy(id = newId)
                is StagedAnnotation.Highlight -> moved.copy(id = newId)
                is StagedAnnotation.Underline -> moved.copy(id = newId)
                is StagedAnnotation.Strikeout -> moved.copy(id = newId)
                is StagedAnnotation.Shape -> moved.copy(id = newId)
                is StagedAnnotation.FreeText -> moved.copy(id = newId)
                is StagedAnnotation.StickyNote -> moved.copy(id = newId)
                is StagedAnnotation.EmbeddedImage -> moved.copy(id = newId)
                is StagedAnnotation.Redaction -> moved.copy(id = newId)
                is StagedAnnotation.Stamp -> moved.copy(id = newId)
            }
        }
        _uiState.update { it.copy(annotations = it.annotations + copy, selectedAnnotationId = copy.id) }
        syncHistoryFlags()
    }

    fun bringSelectedToFront() {
        val s = _uiState.value
        val target = s.annotations.firstOrNull { it.id == s.selectedAnnotationId } ?: return
        pushSnapshot()
        _uiState.update { it.copy(annotations = (it.annotations - target) + target) }
        syncHistoryFlags()
    }

    fun deleteSelected() {
        val selId = _uiState.value.selectedAnnotationId ?: return
        pushSnapshot()
        _uiState.update { state ->
            state.copy(
                annotations = state.annotations.filterNot { it.id == selId },
                selectedAnnotationId = null
            )
        }
        syncHistoryFlags()
    }

    fun clearAllAnnotations() {
        if (_uiState.value.annotations.isEmpty()) {
            closeDialog()
            return
        }
        pushSnapshot()
        _uiState.update {
            it.copy(
                annotations = emptyList(),
                selectedAnnotationId = null,
                dialogState = EditorDialogState.None
            )
        }
        syncHistoryFlags()
    }

    // --- Page Organizer Operations ---
    fun insertBlankPage(template: PageBackgroundTemplate) {
        val s = _uiState.value
        pushSnapshot()
        val insertAt = (s.currentPageIndex + 1).coerceIn(0, s.pageSlots.size)
        val newSlot = EditorPageSlot(
            id = "blank_${UUID.randomUUID().toString().take(6)}",
            source = PdfPageSource.Blank(595f, 842f, template)
        )
        val newPages = s.pageSlots.toMutableList().apply { add(insertAt, newSlot) }
        val shiftedAnns = s.annotations.map { ann ->
            if (ann.pageIndex >= insertAt) ann.withPageIndex(ann.pageIndex + 1) else ann
        }
        _uiState.update {
            it.copy(
                pageSlots = newPages,
                annotations = shiftedAnns,
                currentPageIndex = insertAt,
                dialogState = EditorDialogState.None,
                lastInsertedTemplate = template
            )
        }
        syncHistoryFlags()
        renderCurrentPage()
    }

    fun duplicatePage(index: Int) {
        val s = _uiState.value
        val target = s.pageSlots.getOrNull(index) ?: return
        pushSnapshot()
        val newSlot = target.copy(id = "dup_${UUID.randomUUID().toString().take(6)}")
        val insertAt = index + 1
        val newPages = s.pageSlots.toMutableList().apply { add(insertAt, newSlot) }
        val updatedAnns = mutableListOf<StagedAnnotation>()
        for (ann in s.annotations) {
            val shifted = if (ann.pageIndex >= insertAt) ann.withPageIndex(ann.pageIndex + 1) else ann
            updatedAnns.add(shifted)
            if (ann.pageIndex == index) {
                val cloned = when (ann) {
                    is StagedAnnotation.InkStroke -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.Highlight -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.Underline -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.Strikeout -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.Shape -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.FreeText -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.StickyNote -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.EmbeddedImage -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.Redaction -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                    is StagedAnnotation.Stamp -> ann.copy(id = UUID.randomUUID().toString(), pageIndex = insertAt)
                }
                updatedAnns.add(cloned)
            }
        }
        _uiState.update { it.copy(pageSlots = newPages, annotations = updatedAnns, currentPageIndex = insertAt) }
        syncHistoryFlags()
        renderCurrentPage()
        ensureThumbnailsRendered()
    }

    fun rotatePage(index: Int, delta: Int = 90) {
        val s = _uiState.value
        if (index !in s.pageSlots.indices) return
        pushSnapshot()
        val slotId = s.pageSlots[index].id
        val newPages = s.pageSlots.mapIndexed { i, slot ->
            if (i == index) slot.copy(rotationDelta = (slot.rotationDelta + delta).mod(360)) else slot
        }
        _uiState.update {
            it.copy(
                pageSlots = newPages,
                thumbnails = it.thumbnails - slotId
            )
        }
        syncHistoryFlags()
        if (index == s.currentPageIndex) {
            renderCurrentPage()
            scanSpansForCurrentPage()
        }
        ensureThumbnailsRendered()
    }

    fun swapPages(fromIndex: Int, toIndex: Int) {
        val s = _uiState.value
        if (fromIndex !in s.pageSlots.indices || toIndex !in s.pageSlots.indices || fromIndex == toIndex) return
        pushSnapshot()
        val (newPages, newAnns) = swapPageSlotsAndAnnotations(s.pageSlots, s.annotations, fromIndex, toIndex)
        val nextCurrent = when (s.currentPageIndex) {
            fromIndex -> toIndex
            toIndex -> fromIndex
            else -> s.currentPageIndex
        }
        _uiState.update { it.copy(pageSlots = newPages, annotations = newAnns, currentPageIndex = nextCurrent) }
        syncHistoryFlags()
        renderCurrentPage()
    }

    fun deletePage(index: Int): Boolean {
        val s = _uiState.value
        if (s.pageSlots.size <= 1 || index !in s.pageSlots.indices) return false
        pushSnapshot()
        val removedId = s.pageSlots[index].id
        val newPages = s.pageSlots.toMutableList().apply { removeAt(index) }
        val newAnns = s.annotations.mapNotNull { ann ->
            when {
                ann.pageIndex == index -> null
                ann.pageIndex > index -> ann.withPageIndex(ann.pageIndex - 1)
                else -> ann
            }
        }
        val nextCurrent = s.currentPageIndex.coerceIn(0, (newPages.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                pageSlots = newPages,
                annotations = newAnns,
                currentPageIndex = nextCurrent,
                selectedAnnotationId = null,
                thumbnails = it.thumbnails - removedId
            )
        }
        syncHistoryFlags()
        renderCurrentPage()
        scanSpansForCurrentPage()
        return true
    }

    // --- Find & Batch Redact / Highlight ---
    fun toggleSearch() {
        val currentlyOpen = _uiState.value.isSearchOpen
        if (currentlyOpen) {
            searchJob?.cancel()
            _uiState.update {
                it.copy(
                    isSearchOpen = false,
                    searchQuery = "",
                    searchMatches = emptyList(),
                    activeSearchIndex = -1
                )
            }
        } else {
            _uiState.update { it.copy(isSearchOpen = true) }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        val cleaned = query.trim()
        if (cleaned.length < 2) {
            _uiState.update { it.copy(searchMatches = emptyList(), activeSearchIndex = -1) }
            return
        }
        searchJob = viewModelScope.launch {
            val rawMatches = pdfWriter.searchDocumentText(uriString, cleaned)
            val slots = _uiState.value.pageSlots
            val mapped = mutableListOf<PdfSearchMatch>()
            for ((slotIdx, slot) in slots.withIndex()) {
                val orig = (slot.source as? PdfPageSource.Original)?.originalIndex ?: continue
                if (slot.rotationDelta != 0) continue
                for (m in rawMatches) {
                    if (m.pageIndex == orig) {
                        mapped.add(m.copy(pageIndex = slotIdx))
                    }
                }
            }
            val currentIdx = _uiState.value.currentPageIndex
            val firstOnPage = mapped.indexOfFirst { it.pageIndex == currentIdx }
            val startIdx = if (mapped.isEmpty()) -1 else if (firstOnPage >= 0) firstOnPage else 0
            _uiState.update {
                it.copy(searchMatches = mapped, activeSearchIndex = startIdx)
            }
            if (startIdx >= 0) {
                val targetPage = mapped[startIdx].pageIndex
                if (targetPage != _uiState.value.currentPageIndex) {
                    goToPage(targetPage)
                }
            }
        }
    }

    fun nextSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val next = (_uiState.value.activeSearchIndex + 1).mod(matches.size)
        _uiState.update { it.copy(activeSearchIndex = next) }
        val page = matches[next].pageIndex
        if (page != _uiState.value.currentPageIndex) goToPage(page)
    }

    fun prevSearchMatch() {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return
        val prev = (_uiState.value.activeSearchIndex - 1).mod(matches.size)
        _uiState.update { it.copy(activeSearchIndex = prev) }
        val page = matches[prev].pageIndex
        if (page != _uiState.value.currentPageIndex) goToPage(page)
    }

    fun highlightAllMatches(): Int {
        val s = _uiState.value
        if (s.searchMatches.isEmpty()) return 0
        pushSnapshot()
        val added = s.searchMatches.map { m ->
            StagedAnnotation.Highlight(
                id = UUID.randomUUID().toString(),
                pageIndex = m.pageIndex,
                colorArgb = 0xFFFFC93CL,
                rect = m.rect,
                opacity = 0.42f
            )
        }
        _uiState.update { it.copy(annotations = it.annotations + added, selectedAnnotationId = added.lastOrNull()?.id) }
        syncHistoryFlags()
        return added.size
    }

    fun redactAllMatches(): Int {
        val s = _uiState.value
        if (s.searchMatches.isEmpty()) return 0
        pushSnapshot()
        val added = s.searchMatches.map { m ->
            StagedAnnotation.Redaction(
                id = UUID.randomUUID().toString(),
                pageIndex = m.pageIndex,
                colorArgb = 0xFF111118L,
                rect = m.rect
            )
        }
        _uiState.update { it.copy(annotations = it.annotations + added, selectedAnnotationId = added.lastOrNull()?.id) }
        syncHistoryFlags()
        return added.size
    }

    // --- Watermark, Bates Prefix & Page Numbering ---
    fun updateDocumentOverlay(config: DocumentOverlayConfig) {
        _uiState.update {
            it.copy(
                documentOverlay = config,
                dialogState = EditorDialogState.None
            )
        }
        syncHistoryFlags()
    }

    // --- Multi-Select Batch Page Organizer ---
    fun toggleOrganizerSelectionMode() {
        _uiState.update {
            val next = !it.organizerSelectionMode
            it.copy(
                organizerSelectionMode = next,
                selectedOrganizerIndices = emptySet()
            )
        }
    }

    fun toggleOrganizerPageSelection(index: Int) {
        _uiState.update { state ->
            val current = state.selectedOrganizerIndices
            val updated = if (index in current) current - index else current + index
            state.copy(selectedOrganizerIndices = updated)
        }
    }

    fun rotateSelectedOrganizerPages(delta: Int = 90) {
        val s = _uiState.value
        val selected = s.selectedOrganizerIndices.filter { it in s.pageSlots.indices }.toSet()
        if (selected.isEmpty()) return
        pushSnapshot()
        var thumbs = s.thumbnails
        val newPages = s.pageSlots.mapIndexed { idx, slot ->
            if (idx in selected) {
                thumbs = thumbs - slot.id
                slot.copy(rotationDelta = (slot.rotationDelta + delta).mod(360))
            } else slot
        }
        _uiState.update { it.copy(pageSlots = newPages, thumbnails = thumbs) }
        syncHistoryFlags()
        if (s.currentPageIndex in selected) {
            renderCurrentPage()
            scanSpansForCurrentPage()
        }
        ensureThumbnailsRendered()
    }

    fun deleteSelectedOrganizerPages(): Boolean {
        val s = _uiState.value
        val selected = s.selectedOrganizerIndices.filter { it in s.pageSlots.indices }.toSet()
        if (selected.isEmpty() || selected.size >= s.pageSlots.size) return false
        pushSnapshot()
        val keptIndices = s.pageSlots.indices.filterNot { it in selected }
        val indexMap = keptIndices.withIndex().associate { (newIdx, oldIdx) -> oldIdx to newIdx }
        val removedIds = selected.map { s.pageSlots[it].id }.toSet()
        val newPages = keptIndices.map { s.pageSlots[it] }
        val newAnns = s.annotations.mapNotNull { ann ->
            val mapped = indexMap[ann.pageIndex] ?: return@mapNotNull null
            ann.withPageIndex(mapped)
        }
        val nextCurrent = s.currentPageIndex.coerceIn(0, (newPages.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                pageSlots = newPages,
                annotations = newAnns,
                currentPageIndex = nextCurrent,
                selectedAnnotationId = null,
                selectedOrganizerIndices = emptySet(),
                organizerSelectionMode = false,
                thumbnails = it.thumbnails - removedIds
            )
        }
        syncHistoryFlags()
        renderCurrentPage()
        scanSpansForCurrentPage()
        return true
    }

    fun extractSelectedOrganizerPages(onComplete: (Result<String>) -> Unit) {
        val s = _uiState.value
        val selected = s.selectedOrganizerIndices.filter { it in s.pageSlots.indices }.toSet()
        if (selected.isEmpty() || s.isSaving) return
        val base = s.fileName.removeSuffix(".pdf").ifBlank { "Document" }
        val outName = "${base}_extracted_${selected.size}p.pdf"
        saveJob = viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val res = pdfWriter.extractPagesToPdf(
                    sourceUriString = uriString,
                    pages = s.pageSlots,
                    annotations = s.annotations,
                    overlayConfig = s.documentOverlay,
                    selectedIndices = selected,
                    outputFileName = outName
                )
                val savedUri = res.getOrNull()
                if (res.isSuccess && savedUri != null) {
                    fileRepository.importUri(savedUri, markOpened = false)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            organizerSelectionMode = false,
                            selectedOrganizerIndices = emptySet()
                        )
                    }
                    onComplete(Result.success(outName))
                } else {
                    _uiState.update { it.copy(isSaving = false) }
                    onComplete(Result.failure(res.exceptionOrNull() ?: IllegalStateException("Extract failed")))
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isSaving = false) }
                throw ce
            } catch (t: Throwable) {
                _uiState.update { it.copy(isSaving = false) }
                onComplete(Result.failure(t))
            }
        }
    }

    // --- Saving ---
    fun saveDocument(
        destinationUri: Uri?,
        overwriteOriginal: Boolean,
        onComplete: (Result<String>) -> Unit
    ) {
        if (_uiState.value.isSaving) return
        val s = _uiState.value
        val baseName = s.fileName.removeSuffix(".pdf").ifBlank { "Document" }
        val outputName = if (overwriteOriginal) s.fileName else "${baseName}_edited.pdf"

        saveJob = viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, dialogState = EditorDialogState.None) }
            try {
                val res = pdfWriter.saveEditorDocument(
                    sourceUriString = uriString,
                    pages = s.pageSlots,
                    annotations = s.annotations,
                    destinationUri = destinationUri,
                    outputFileName = outputName,
                    overwriteOriginal = overwriteOriginal,
                    overlayConfig = s.documentOverlay
                )
                val savedUri = res.getOrNull()
                if (res.isSuccess && savedUri != null) {
                    annotationRepository.saveAnnotations(uriString, emptyList())
                    fileRepository.importUri(savedUri, markOpened = true)
                    bitmapCache.evictAll()
                    baselineSnapshot = EditorSnapshot(s.pageSlots, s.annotations, null)
                    baselineOverlay = s.documentOverlay
                    _uiState.update { it.copy(isSaving = false, hasUnsavedChanges = false) }
                    onComplete(Result.success(outputName))
                } else {
                    _uiState.update { it.copy(isSaving = false) }
                    onComplete(Result.failure(res.exceptionOrNull() ?: IllegalStateException("Save failed")))
                }
            } catch (ce: CancellationException) {
                _uiState.update { it.copy(isSaving = false) }
                throw ce
            } catch (t: Throwable) {
                _uiState.update { it.copy(isSaving = false) }
                onComplete(Result.failure(t))
            }
        }
    }

    fun cancelSave() {
        saveJob?.cancel()
        _uiState.update { it.copy(isSaving = false) }
    }

    override fun onCleared() {
        cachedTextSpans.clear()
        _uiState.update { it.copy(pageBitmap = null, thumbnails = emptyMap()) }
        renderEngine.close()
        super.onCleared()
    }

    private fun rotateBitmap(bmp: Bitmap, angle: Int): Bitmap {
        return try {
            val m = android.graphics.Matrix().apply { postRotate(angle.toFloat()) }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        } catch (_: OutOfMemoryError) {
            bmp
        }
    }

    private fun recolorAnnotation(ann: StagedAnnotation, colorArgb: Long): StagedAnnotation = when (ann) {
        is StagedAnnotation.InkStroke -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.Highlight -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.Underline -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.Strikeout -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.Shape -> ann.copy(
            colorArgb = colorArgb,
            fillColorArgb = if (ann.fillColorArgb != 0L) colorArgb else 0L
        )
        is StagedAnnotation.FreeText -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.StickyNote -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.EmbeddedImage -> ann
        is StagedAnnotation.Redaction -> ann.copy(colorArgb = colorArgb)
        is StagedAnnotation.Stamp -> ann.copy(colorArgb = colorArgb)
    }

    private fun translateAnnotation(ann: StagedAnnotation, dx: Float, dy: Float): StagedAnnotation = when (ann) {
        is StagedAnnotation.InkStroke -> {
            val minX = ann.points.minOfOrNull { it.x } ?: 0f
            val maxX = ann.points.maxOfOrNull { it.x } ?: 0f
            val minY = ann.points.minOfOrNull { it.y } ?: 0f
            val maxY = ann.points.maxOfOrNull { it.y } ?: 0f
            val cdx = dx.coerceIn(-minX, (1f - maxX).coerceAtLeast(0f))
            val cdy = dy.coerceIn(-minY, (1f - maxY).coerceAtLeast(0f))
            ann.copy(points = ann.points.map { NormPoint((it.x + cdx).coerceIn(0f, 1f), (it.y + cdy).coerceIn(0f, 1f)) })
        }
        is StagedAnnotation.Highlight -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.Underline -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.Strikeout -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.Shape -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.FreeText -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.StickyNote -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.EmbeddedImage -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.Redaction -> ann.copy(rect = ann.rect.translate(dx, dy))
        is StagedAnnotation.Stamp -> ann.copy(rect = ann.rect.translate(dx, dy))
    }

    private fun withOpacity(ann: StagedAnnotation, opacity: Float): StagedAnnotation = when (ann) {
        is StagedAnnotation.InkStroke -> ann.copy(opacity = opacity)
        is StagedAnnotation.Highlight -> ann.copy(opacity = opacity.coerceIn(0.1f, 0.85f))
        is StagedAnnotation.Shape -> ann.copy(opacity = opacity)
        is StagedAnnotation.FreeText -> ann.copy(opacity = opacity)
        is StagedAnnotation.EmbeddedImage -> ann.copy(opacity = opacity)
        is StagedAnnotation.Stamp -> ann.copy(opacity = opacity)
        is StagedAnnotation.Underline,
        is StagedAnnotation.Strikeout,
        is StagedAnnotation.StickyNote,
        is StagedAnnotation.Redaction -> ann
    }

    private fun annotationBounds(ann: StagedAnnotation): NormRect = when (ann) {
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
            if (ann.points.isEmpty()) NormRect(0.4f, 0.4f, 0.6f, 0.6f)
            else NormRect(
                ann.points.minOf { it.x },
                ann.points.minOf { it.y },
                ann.points.maxOf { it.x },
                ann.points.maxOf { it.y }
            )
        }
    }

    private fun resizeAnnotation(ann: StagedAnnotation, dx: Float, dy: Float): StagedAnnotation = when (ann) {
        is StagedAnnotation.Highlight -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.04f, 0.018f))
        is StagedAnnotation.Underline -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.04f, 0.015f))
        is StagedAnnotation.Strikeout -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.04f, 0.015f))
        is StagedAnnotation.Shape -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.04f, 0.03f))
        is StagedAnnotation.FreeText -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.10f, 0.035f))
        is StagedAnnotation.StickyNote -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.14f, 0.07f))
        is StagedAnnotation.EmbeddedImage -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.08f, 0.06f))
        is StagedAnnotation.Redaction -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.03f, 0.018f))
        is StagedAnnotation.Stamp -> ann.copy(rect = ann.rect.resizeBottomRight(dx, dy, 0.12f, 0.045f))
        is StagedAnnotation.InkStroke -> ann
    }

    class Factory(
        private val container: AppContainer,
        private val encodedUri: String,
        private val initialSegment: Int
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditPdfViewModel(
                encodedUri = encodedUri,
                initialSegment = initialSegment,
                fileRepository = container.fileRepository,
                annotationRepository = container.annotationRepository,
                preferences = container.preferences,
                uriResolver = container.uriResolver,
                bitmapCache = container.bitmapCache,
                renderEngine = container.createRenderEngine(),
                pdfWriter = container.pdfWriter
            ) as T
        }
    }
}

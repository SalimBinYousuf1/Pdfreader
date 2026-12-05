package com.example.feature.edit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.repository.AnnotationRepository
import com.example.data.repository.FileRepository
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.pdf.PdfOpenResult
import com.example.pdf.PdfPageSize
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfTextSpan
import com.example.pdf.PdfWriter
import com.example.ui.components.AuroraBackground
import com.example.ui.components.CircleIconButton
import com.example.ui.components.PageCounterPill
import com.example.ui.components.ProgressOverlay
import com.example.ui.components.SegmentedControl
import com.example.ui.components.StickyNoteBubble
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

enum class EditTool {
    TEXT,
    HIGHLIGHT,
    UNDERLINE,
    STRIKE,
    DRAW,
    SHAPES,
    IMAGE,
    NOTE
}

data class EditPdfUiState(
    val fileName: String = "Document.pdf",
    val pageBitmap: Bitmap? = null,
    val pageSize: PdfPageSize = PdfPageSize(595, 842),
    val currentPage: Int = 0,
    val totalPages: Int = 1,
    val selectedSegment: Int = 0,
    val activeTool: EditTool = EditTool.TEXT,
    val staged: List<StagedAnnotation> = emptyList(),
    val selectedId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isSaving: Boolean = false,
    val hasChanges: Boolean = false
)

class EditPdfViewModel(
    encodedUri: String,
    initialSegment: Int,
    private val fileRepository: FileRepository,
    private val annotationRepository: AnnotationRepository,
    private val renderEngine: PdfRenderEngine,
    private val pdfWriter: PdfWriter
) : ViewModel() {

    val uriString: String = Uri.decode(encodedUri)
    private val undoStack = ArrayDeque<List<StagedAnnotation>>()
    private val redoStack = ArrayDeque<List<StagedAnnotation>>()
    private var cachedTextSpansPage: Int = -1
    private var cachedTextSpans: List<PdfTextSpan>? = null
    private var allPageSizes: List<PdfPageSize> = emptyList()
    private var saveJob: Job? = null

    private val _uiState = MutableStateFlow(EditPdfUiState(selectedSegment = initialSegment))
    val uiState: StateFlow<EditPdfUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val file = fileRepository.getByUri(uriString)
            val existing = annotationRepository.getAnnotations(uriString)
            _uiState.update {
                it.copy(
                    fileName = file?.name ?: "Document.pdf",
                    staged = existing
                )
            }
            when (val openRes = renderEngine.open(uriString)) {
                is PdfOpenResult.Opened -> {
                    allPageSizes = openRes.pageSizes
                    _uiState.update {
                        it.copy(
                            totalPages = openRes.pageCount,
                            pageSize = openRes.pageSizes.firstOrNull() ?: PdfPageSize(595, 842)
                        )
                    }
                    renderPage(0, 900)
                }
                is PdfOpenResult.Failed -> Unit
            }
        }
    }

    fun selectPage(pageIndex: Int) {
        val total = _uiState.value.totalPages.coerceAtLeast(1)
        val clamped = pageIndex.coerceIn(0, total - 1)
        if (clamped == _uiState.value.currentPage) return
        _uiState.update {
            it.copy(
                currentPage = clamped,
                pageSize = allPageSizes.getOrNull(clamped) ?: it.pageSize,
                pageBitmap = null,
                selectedId = null
            )
        }
        renderPage(clamped, 900)
    }

    fun renderPage(pageIndex: Int, widthPx: Int) {
        viewModelScope.launch {
            renderEngine.renderPage(uriString, pageIndex, widthPx).onSuccess { bmp ->
                if (_uiState.value.currentPage == pageIndex) {
                    _uiState.update { it.copy(pageBitmap = bmp) }
                }
            }
        }
    }

    fun selectSegment(index: Int) {
        _uiState.update { it.copy(selectedSegment = index) }
    }

    fun selectTool(tool: EditTool) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun selectAnnotation(id: String?) {
        _uiState.update { it.copy(selectedId = id) }
    }

    fun findAnnotationAt(normPoint: NormPoint): StagedAnnotation? {
        val page = _uiState.value.currentPage
        return _uiState.value.staged
            .asReversed()
            .firstOrNull { ann ->
                if (ann.pageIndex != page) return@firstOrNull false
                when (ann) {
                    is StagedAnnotation.FreeText -> pointInRect(normPoint, ann.rect, pad = 0.02f)
                    is StagedAnnotation.StickyNote -> pointInRect(normPoint, ann.rect, pad = 0.02f)
                    is StagedAnnotation.Shape -> pointInRect(normPoint, ann.rect, pad = 0.02f)
                    is StagedAnnotation.EmbeddedImage -> pointInRect(normPoint, ann.rect, pad = 0.01f)
                    is StagedAnnotation.Highlight -> pointInRect(normPoint, ann.rect, pad = 0.02f)
                    is StagedAnnotation.Underline -> pointInRect(normPoint, ann.rect, pad = 0.025f)
                    is StagedAnnotation.Strikeout -> pointInRect(normPoint, ann.rect, pad = 0.025f)
                    is StagedAnnotation.InkStroke -> {
                        val xs = ann.points.map { it.x }
                        val ys = ann.points.map { it.y }
                        val minX = (xs.minOrNull() ?: 0f) - 0.025f
                        val maxX = (xs.maxOrNull() ?: 0f) + 0.025f
                        val minY = (ys.minOrNull() ?: 0f) - 0.025f
                        val maxY = (ys.maxOrNull() ?: 0f) + 0.025f
                        normPoint.x in minX..maxX && normPoint.y in minY..maxY
                    }
                }
            }
    }

    private fun pointInRect(pt: NormPoint, rect: NormRect, pad: Float): Boolean {
        val r = rect.normalized()
        return pt.x in (r.left - pad)..(r.right + pad) && pt.y in (r.top - pad)..(r.bottom + pad)
    }

    fun addAnnotation(ann: StagedAnnotation) {
        pushUndo()
        _uiState.update {
            it.copy(
                staged = it.staged + ann,
                selectedId = ann.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasChanges = true
            )
        }
    }

    fun addAnnotationsBatch(anns: List<StagedAnnotation>) {
        if (anns.isEmpty()) return
        pushUndo()
        _uiState.update {
            it.copy(
                staged = it.staged + anns,
                selectedId = anns.last().id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasChanges = true
            )
        }
    }

    fun deleteSelected() {
        val selId = _uiState.value.selectedId ?: return
        if (_uiState.value.staged.none { it.id == selId }) return
        pushUndo()
        _uiState.update {
            it.copy(
                staged = it.staged.filterNot { ann -> ann.id == selId },
                selectedId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasChanges = true
            )
        }
    }

    fun beginMoveSelected() {
        val selId = _uiState.value.selectedId ?: return
        if (_uiState.value.staged.none { it.id == selId }) return
        pushUndo()
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun moveSelectedBy(dxNorm: Float, dyNorm: Float) {
        val selId = _uiState.value.selectedId ?: return
        val updated = _uiState.value.staged.map { ann ->
            if (ann.id != selId) ann
            else when (ann) {
                is StagedAnnotation.FreeText -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.StickyNote -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.Shape -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.EmbeddedImage -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.Highlight -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.Underline -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.Strikeout -> ann.copy(rect = ann.rect.translate(dxNorm, dyNorm))
                is StagedAnnotation.InkStroke -> ann.copy(
                    points = ann.points.map {
                        NormPoint((it.x + dxNorm).coerceIn(0f, 1f), (it.y + dyNorm).coerceIn(0f, 1f))
                    }
                )
            }
        }
        _uiState.update { it.copy(staged = updated, hasChanges = true) }
    }

    suspend fun findTextSpanNear(normPoint: NormPoint): NormRect? {
        val page = _uiState.value.currentPage
        val spans = if (cachedTextSpansPage == page && cachedTextSpans != null) {
            cachedTextSpans!!
        } else {
            pdfWriter.extractPageTextSpans(uriString, page).also {
                cachedTextSpansPage = page
                cachedTextSpans = it
            }
        }
        if (spans.isEmpty()) return null
        val exact = spans.firstOrNull { span ->
            normPoint.x in span.rect.left..span.rect.right &&
                normPoint.y in span.rect.top..span.rect.bottom
        }
        if (exact != null) return exact.rect
        val nearest = spans.minByOrNull { span ->
            val cx = (span.rect.left + span.rect.right) / 2f
            val cy = (span.rect.top + span.rect.bottom) / 2f
            (cx - normPoint.x) * (cx - normPoint.x) + (cy - normPoint.y) * (cy - normPoint.y)
        } ?: return null
        val cx = (nearest.rect.left + nearest.rect.right) / 2f
        val cy = (nearest.rect.top + nearest.rect.bottom) / 2f
        val distSq = (cx - normPoint.x) * (cx - normPoint.x) + (cy - normPoint.y) * (cy - normPoint.y)
        return if (distSq <= 0.04f) nearest.rect else null
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_uiState.value.staged)
        val prev = undoStack.removeLast()
        _uiState.update {
            it.copy(
                staged = prev,
                selectedId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasChanges = true
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_uiState.value.staged)
        val next = redoStack.removeLast()
        _uiState.update {
            it.copy(
                staged = next,
                selectedId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasChanges = true
            )
        }
    }

    private fun pushUndo() {
        undoStack.addLast(_uiState.value.staged)
        redoStack.clear()
    }

    fun saveAs(destinationUri: Uri?, onSuccess: (Uri) -> Unit, onFailure: () -> Unit) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = pdfWriter.saveAnnotationsToPdf(
                sourceUriString = uriString,
                destinationUri = destinationUri,
                annotations = _uiState.value.staged,
                outputFileName = "Edited_${_uiState.value.fileName}"
            )
            result.onSuccess { outUri ->
                val targetStr = outUri.toString()
                fileRepository.importUri(outUri, markOpened = true)
                if (targetStr == uriString) {
                    annotationRepository.saveAnnotations(targetStr, emptyList())
                }
                _uiState.update { it.copy(isSaving = false, hasChanges = false) }
                onSuccess(outUri)
            }.onFailure {
                _uiState.update { it.copy(isSaving = false) }
                onFailure()
            }
        }
    }

    fun cancelSave() {
        saveJob?.cancel()
        _uiState.update { it.copy(isSaving = false) }
    }

    override fun onCleared() {
        super.onCleared()
        renderEngine.close()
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
                renderEngine = container.createRenderEngine(),
                pdfWriter = container.pdfWriter
            ) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPdfRoute(
    viewModel: EditPdfViewModel,
    onBack: () -> Unit,
    onSavedAndReturn: () -> Unit,
    onOpenAnnotate: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingTextPoint by remember { mutableStateOf<NormPoint?>(null) }
    var pendingNotePoint by remember { mutableStateOf<NormPoint?>(null) }
    var showShapeSheet by remember { mutableStateOf(false) }
    var activeShapeKind by remember { mutableStateOf(ShapeKind.RECTANGLE) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var pendingSignatureStrokes by remember { mutableStateOf<List<List<NormPoint>>?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            viewModel.addAnnotation(
                StagedAnnotation.EmbeddedImage(
                    id = UUID.randomUUID().toString(),
                    pageIndex = state.currentPage,
                    imageUri = uri.toString(),
                    rect = NormRect(0.25f, 0.25f, 0.75f, 0.55f)
                )
            )
        }
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.saveAs(
                destinationUri = uri,
                onSuccess = {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.edit_saved_copy_msg, state.fileName)
                        )
                    }
                    onSavedAndReturn()
                },
                onFailure = {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.error_unknown))
                    }
                }
            )
        }
    }

    EditPdfScreen(
        state = state,
        hasPendingSignature = pendingSignatureStrokes != null,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onDoneClick = {
            if (!state.hasChanges) {
                onBack()
            } else {
                showSaveDialog = true
            }
        },
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onDeleteSelected = viewModel::deleteSelected,
        onPrevPage = { viewModel.selectPage(state.currentPage - 1) },
        onNextPage = { viewModel.selectPage(state.currentPage + 1) },
        onSelectSegment = { idx ->
            viewModel.selectSegment(idx)
            when (idx) {
                1 -> onOpenAnnotate()
                2 -> showSignaturePad = true
            }
        },
        onSelectTool = { tool ->
            pendingSignatureStrokes = null
            viewModel.selectSegment(0)
            viewModel.selectTool(tool)
            when (tool) {
                EditTool.SHAPES -> showShapeSheet = true
                EditTool.IMAGE -> imagePicker.launch("image/*")
                else -> Unit
            }
        },
        onCanvasTap = { normPt ->
            val pendingSig = pendingSignatureStrokes
            if (pendingSig != null) {
                val boxW = 0.28f
                val boxH = 0.12f
                val left = (normPt.x - boxW * 0.5f).coerceIn(0.02f, 1f - boxW - 0.02f)
                val top = (normPt.y - boxH * 0.5f).coerceIn(0.02f, 1f - boxH - 0.02f)
                val mappedStrokes = pendingSig.mapNotNull { stroke ->
                    if (stroke.size < 2) null
                    else StagedAnnotation.InkStroke(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = 0xFF111118,
                        strokeWidthNorm = 0.0045f,
                        points = stroke.map { p ->
                            NormPoint(
                                x = (left + p.x * boxW).coerceIn(0f, 1f),
                                y = (top + p.y * boxH).coerceIn(0f, 1f)
                            )
                        }
                    )
                }
                viewModel.addAnnotationsBatch(mappedStrokes)
                pendingSignatureStrokes = null
                viewModel.selectSegment(0)
                return@EditPdfScreen
            }

            val hit = viewModel.findAnnotationAt(normPt)
            if (hit != null) {
                viewModel.selectAnnotation(hit.id)
                return@EditPdfScreen
            }
            viewModel.selectAnnotation(null)

            when (state.activeTool) {
                EditTool.TEXT -> pendingTextPoint = normPt
                EditTool.NOTE -> pendingNotePoint = normPt
                EditTool.SHAPES -> viewModel.addAnnotation(
                    StagedAnnotation.Shape(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = 0xFFFF3B30,
                        kind = activeShapeKind,
                        rect = NormRect(
                            (normPt.x - 0.14f).coerceIn(0f, 0.72f),
                            (normPt.y - 0.08f).coerceIn(0f, 0.84f),
                            (normPt.x + 0.14f).coerceIn(0.28f, 1f),
                            (normPt.y + 0.08f).coerceIn(0.16f, 1f)
                        )
                    )
                )
                EditTool.HIGHLIGHT, EditTool.UNDERLINE, EditTool.STRIKE -> {
                    scope.launch {
                        val rect = viewModel.findTextSpanNear(normPt) ?: NormRect(
                            left = (normPt.x - 0.16f).coerceIn(0.02f, 0.68f),
                            top = (normPt.y - 0.018f).coerceIn(0.02f, 0.96f),
                            right = (normPt.x + 0.16f).coerceIn(0.32f, 0.98f),
                            bottom = (normPt.y + 0.018f).coerceIn(0.05f, 0.98f)
                        )
                        val id = UUID.randomUUID().toString()
                        val ann = when (state.activeTool) {
                            EditTool.HIGHLIGHT -> StagedAnnotation.Highlight(id, state.currentPage, 0xFFFFC93C, rect)
                            EditTool.UNDERLINE -> StagedAnnotation.Underline(id, state.currentPage, 0xFFFF3B30, rect)
                            else -> StagedAnnotation.Strikeout(id, state.currentPage, 0xFFFF3B30, rect)
                        }
                        viewModel.addAnnotation(ann)
                    }
                }
                else -> Unit
            }
        },
        onAddStroke = { pts ->
            if (pts.size >= 2) {
                viewModel.addAnnotation(
                    StagedAnnotation.InkStroke(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = 0xFFFF3B30,
                        points = pts
                    )
                )
            }
        },
        onBeginMove = viewModel::beginMoveSelected,
        onMoveSelected = viewModel::moveSelectedBy,
        onCancelSave = viewModel::cancelSave
    )

    if (showSignaturePad) {
        SignaturePadDialog(
            onConfirm = { strokes ->
                showSignaturePad = false
                pendingSignatureStrokes = strokes
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.edit_sign_tap_place))
                }
            },
            onDismiss = {
                showSignaturePad = false
                viewModel.selectSegment(0)
            }
        )
    }

    if (showShapeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showShapeSheet = false },
            containerColor = SaWLimColors.Surface,
            shape = RoundedCornerShape(topStart = SaWLimDimens.BottomSheetRadius, topEnd = SaWLimDimens.BottomSheetRadius)
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                listOf(
                    ShapeKind.RECTANGLE to R.string.shape_rectangle,
                    ShapeKind.ELLIPSE to R.string.shape_ellipse,
                    ShapeKind.LINE to R.string.shape_line
                ).forEach { (kind, labelRes) ->
                    ListItem(
                        headlineContent = { Text(stringResource(labelRes), style = SaWLimTextStyles.CardTitle) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            activeShapeKind = kind
                            showShapeSheet = false
                            viewModel.addAnnotation(
                                StagedAnnotation.Shape(
                                    id = UUID.randomUUID().toString(),
                                    pageIndex = state.currentPage,
                                    colorArgb = 0xFFFF3B30,
                                    kind = kind,
                                    rect = NormRect(0.25f, 0.35f, 0.75f, 0.55f)
                                )
                            )
                        }
                    )
                }
            }
        }
    }

    pendingTextPoint?.let { pt ->
        TextInputDialog(
            title = stringResource(R.string.tool_text),
            hint = stringResource(R.string.enter_text_hint),
            onConfirm = { txt ->
                pendingTextPoint = null
                viewModel.addAnnotation(
                    StagedAnnotation.FreeText(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = 0xFF111118,
                        text = txt,
                        rect = NormRect(
                            pt.x.coerceIn(0.05f, 0.65f),
                            pt.y.coerceIn(0.05f, 0.85f),
                            (pt.x + 0.35f).coerceIn(0.3f, 0.95f),
                            (pt.y + 0.08f).coerceIn(0.12f, 0.95f)
                        )
                    )
                )
            },
            onDismiss = { pendingTextPoint = null }
        )
    }

    pendingNotePoint?.let { pt ->
        TextInputDialog(
            title = stringResource(R.string.tool_note),
            hint = stringResource(R.string.enter_note_hint),
            onConfirm = { txt ->
                pendingNotePoint = null
                viewModel.addAnnotation(
                    StagedAnnotation.StickyNote(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = 0xFFFFE27A,
                        text = txt,
                        rect = NormRect(
                            pt.x.coerceIn(0.05f, 0.70f),
                            pt.y.coerceIn(0.05f, 0.80f),
                            (pt.x + 0.25f).coerceIn(0.3f, 0.95f),
                            (pt.y + 0.10f).coerceIn(0.15f, 0.95f)
                        )
                    )
                )
            },
            onDismiss = { pendingNotePoint = null }
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.action_save), style = SaWLimTextStyles.SectionTitle) },
            text = { Text(stringResource(R.string.save_as_copy), style = SaWLimTextStyles.Body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveDialog = false
                        createDocLauncher.launch("Edited_${state.fileName}")
                    }
                ) {
                    Text(stringResource(R.string.save_as_copy), style = SaWLimTextStyles.ActionLink)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveDialog = false
                        viewModel.saveAs(
                            destinationUri = null,
                            onSuccess = {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.edit_saved_copy_msg, "Edited_${state.fileName}")
                                    )
                                }
                                onSavedAndReturn()
                            },
                            onFailure = {
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.error_unknown))
                                }
                            }
                        )
                    }
                ) {
                    Text(stringResource(R.string.action_save), style = SaWLimTextStyles.Body)
                }
            }
        )
    }
}

@Composable
fun EditPdfScreen(
    state: EditPdfUiState,
    hasPendingSignature: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onDoneClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDeleteSelected: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onSelectSegment: (Int) -> Unit,
    onSelectTool: (EditTool) -> Unit,
    onCanvasTap: (NormPoint) -> Unit,
    onAddStroke: (List<NormPoint>) -> Unit,
    onBeginMove: () -> Unit,
    onMoveSelected: (Float, Float) -> Unit,
    onCancelSave: () -> Unit
) {
    var activeInkPoints by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var dragMoveStarted by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AuroraBackground(heightFraction = 0.25f)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SaWLimDimens.TopBarHeight)
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onBack
                    )
                    Text(
                        text = stringResource(R.string.edit_pdf_title),
                        style = SaWLimTextStyles.TopBarTitle
                    )
                    Box(
                        modifier = Modifier
                            .height(SaWLimDimens.EditDoneButtonHeight)
                            .clip(RoundedCornerShape(50))
                            .background(SaWLimColors.PrimaryGradient)
                            .clickable(onClick = onDoneClick)
                            .padding(horizontal = 20.dp)
                            .testTag("edit_done_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            style = SaWLimTextStyles.ButtonLabel.copy(fontSize = 14.sp),
                            maxLines = 1
                        )
                    }
                }

                // Quick Undo / Redo / Delete / Signature banner row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .shadow(3.dp, RoundedCornerShape(50))
                            .clip(RoundedCornerShape(50))
                            .background(SaWLimColors.Surface)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onUndo,
                            enabled = state.canUndo,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = stringResource(R.string.action_undo),
                                tint = if (state.canUndo) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onRedo,
                            enabled = state.canRedo,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Redo,
                                contentDescription = stringResource(R.string.action_redo),
                                tint = if (state.canRedo) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (state.selectedId != null) {
                            IconButton(
                                onClick = onDeleteSelected,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("edit_delete_selected")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.edit_delete_selected),
                                    tint = SaWLimColors.PdfRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (hasPendingSignature) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SaWLimColors.PromoBannerStart)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.edit_sign_tap_place),
                                style = SaWLimTextStyles.Caption.copy(
                                    color = SaWLimColors.GradientEnd,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (state.totalPages > 1) {
                        Row(
                            modifier = Modifier
                                .shadow(3.dp, RoundedCornerShape(50))
                                .clip(RoundedCornerShape(50))
                                .background(SaWLimColors.Surface)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onPrevPage,
                                enabled = state.currentPage > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_prev_page),
                                    tint = if (state.currentPage > 0) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            PageCounterPill(current = state.currentPage + 1, total = state.totalPages)
                            IconButton(
                                onClick = onNextPage,
                                enabled = state.currentPage < state.totalPages - 1,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_next_page),
                                    tint = if (state.currentPage < state.totalPages - 1) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Page preview card
                val previewShape = RoundedCornerShape(SaWLimDimens.CardRadius)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                        .shadow(6.dp, previewShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                        .clip(previewShape)
                        .background(SaWLimColors.Surface)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val aspect = (state.pageSize.widthPx.toFloat() / state.pageSize.heightPx.coerceAtLeast(1).toFloat())
                        .coerceIn(0.45f, 1.8f)

                    BoxWithConstraints(
                        modifier = Modifier
                            .aspectRatio(aspect)
                            .fillMaxSize()
                            .background(Color.White)
                    ) {
                        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        val pageAnnotations = state.staged.filter { it.pageIndex == state.currentPage }

                        if (state.pageBitmap != null && !state.pageBitmap.isRecycled) {
                            Image(
                                bitmap = state.pageBitmap.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = SaWLimColors.GradientEnd, modifier = Modifier.size(28.dp))
                            }
                        }

                        // Embedded images
                        pageAnnotations
                            .filterIsInstance<StagedAnnotation.EmbeddedImage>()
                            .forEach { img ->
                                val r = img.rect.normalized()
                                val bmp by rememberUriBitmap(img.imageUri)
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset((r.left * boxW).roundToInt(), (r.top * boxH).roundToInt())
                                        }
                                        .size(
                                            width = with(androidx.compose.ui.platform.LocalDensity.current) { ((r.right - r.left) * boxW).toDp() },
                                            height = with(androidx.compose.ui.platform.LocalDensity.current) { ((r.bottom - r.top) * boxH).toDp() }
                                        )
                                        .then(
                                            if (img.id == state.selectedId) {
                                                Modifier.border(2.dp, SaWLimColors.SelectionBlue, RoundedCornerShape(4.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    bmp?.let { b ->
                                        Image(
                                            bitmap = b.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }

                        // Staged annotations vector canvas + selection frame
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(state.activeTool, hasPendingSignature, boxW, boxH) {
                                    detectTapGestures { offset ->
                                        onCanvasTap(NormPoint(offset.x / boxW, offset.y / boxH))
                                    }
                                }
                                .pointerInput(state.activeTool, state.selectedId, hasPendingSignature, boxW, boxH) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            dragMoveStarted = false
                                            if (!hasPendingSignature && state.activeTool == EditTool.DRAW) {
                                                activeInkPoints = listOf(NormPoint(start.x / boxW, start.y / boxH))
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            if (!hasPendingSignature && state.activeTool == EditTool.DRAW) {
                                                activeInkPoints = activeInkPoints + NormPoint(
                                                    (change.position.x / boxW).coerceIn(0f, 1f),
                                                    (change.position.y / boxH).coerceIn(0f, 1f)
                                                )
                                            } else if (state.selectedId != null) {
                                                if (!dragMoveStarted) {
                                                    dragMoveStarted = true
                                                    onBeginMove()
                                                }
                                                onMoveSelected(dragAmount.x / boxW, dragAmount.y / boxH)
                                            }
                                        },
                                        onDragEnd = {
                                            if (!hasPendingSignature && state.activeTool == EditTool.DRAW && activeInkPoints.size >= 2) {
                                                onAddStroke(activeInkPoints)
                                            }
                                            activeInkPoints = emptyList()
                                            dragMoveStarted = false
                                        },
                                        onDragCancel = {
                                            activeInkPoints = emptyList()
                                            dragMoveStarted = false
                                        }
                                    )
                                }
                        ) {
                            drawStagedAnnotations(
                                annotations = pageAnnotations,
                                activeInk = activeInkPoints,
                                activeInkColor = SaWLimColors.Ink,
                                selectedId = state.selectedId
                            )

                            // Outer editor page frame with 8 handles
                            val margin = 6.dp.toPx()
                            val selLeft = margin
                            val selTop = margin
                            val selW = size.width - margin * 2f
                            val selH = size.height - margin * 2f
                            drawRect(
                                color = SaWLimColors.SelectionBlue,
                                topLeft = Offset(selLeft, selTop),
                                size = Size(selW, selH),
                                style = Stroke(width = 2.dp.toPx())
                            )
                            val handleR = 5.dp.toPx()
                            val handlePoints = listOf(
                                Offset(selLeft, selTop),
                                Offset(selLeft + selW / 2f, selTop),
                                Offset(selLeft + selW, selTop),
                                Offset(selLeft, selTop + selH / 2f),
                                Offset(selLeft + selW, selTop + selH / 2f),
                                Offset(selLeft, selTop + selH),
                                Offset(selLeft + selW / 2f, selTop + selH),
                                Offset(selLeft + selW, selTop + selH)
                            )
                            handlePoints.forEach { pt ->
                                drawCircle(color = Color.White, radius = handleR, center = pt)
                                drawCircle(
                                    color = SaWLimColors.SelectionBlue,
                                    radius = handleR,
                                    center = pt,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }

                        // Positioned FreeText labels
                        val overlayDensity = androidx.compose.ui.platform.LocalDensity.current
                        pageAnnotations
                            .filterIsInstance<StagedAnnotation.FreeText>()
                            .forEach { textAnn ->
                                val r = textAnn.rect.normalized()
                                val maxTextWidthDp = with(overlayDensity) {
                                    (boxW * (1f - r.left - 0.02f)).coerceAtLeast(boxW * 0.35f).toDp()
                                }
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset((r.left * boxW).roundToInt(), (r.top * boxH).roundToInt())
                                        }
                                        .widthIn(max = maxTextWidthDp)
                                        .then(
                                            if (textAnn.id == state.selectedId) {
                                                Modifier.border(1.5.dp, SaWLimColors.SelectionBlue, RoundedCornerShape(4.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = textAnn.text,
                                        color = Color(textAnn.colorArgb.toInt()),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                        // Positioned Sticky notes overlay
                        pageAnnotations
                            .filterIsInstance<StagedAnnotation.StickyNote>()
                            .forEach { note ->
                                val r = note.rect.normalized()
                                Box(
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                (r.left * boxW).roundToInt().coerceIn(0, (boxW * 0.72f).roundToInt()),
                                                (r.top * boxH).roundToInt().coerceIn(0, (boxH * 0.80f).roundToInt())
                                            )
                                        }
                                        .then(
                                            if (note.id == state.selectedId) {
                                                Modifier.border(1.5.dp, SaWLimColors.SelectionBlue, RoundedCornerShape(10.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    StickyNoteBubble(text = note.text)
                                }
                            }
                    }
                }

                // Segmented Control
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.segment_edit),
                        stringResource(R.string.segment_annotate),
                        stringResource(R.string.segment_sign)
                    ),
                    selectedIndex = state.selectedSegment,
                    onSelect = onSelectSegment,
                    modifier = Modifier.padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
                )

                Spacer(Modifier.height(14.dp))

                // 4x2 Tool Grid
                val row1 = listOf(
                    Triple(EditTool.TEXT, R.string.tool_text, Icons.Outlined.Title),
                    Triple(EditTool.HIGHLIGHT, R.string.tool_highlight, Icons.Outlined.BorderColor),
                    Triple(EditTool.UNDERLINE, R.string.tool_underline, Icons.Outlined.FormatUnderlined),
                    Triple(EditTool.STRIKE, R.string.tool_strike, Icons.Outlined.StrikethroughS)
                )
                val row2 = listOf(
                    Triple(EditTool.DRAW, R.string.tool_draw, Icons.Outlined.Gesture),
                    Triple(EditTool.SHAPES, R.string.tool_shapes, Icons.Outlined.CropSquare),
                    Triple(EditTool.IMAGE, R.string.tool_image, Icons.Outlined.Image),
                    Triple(EditTool.NOTE, R.string.tool_note, Icons.Outlined.ChatBubbleOutline)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    listOf(row1, row2).forEach { rowTools ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowTools.forEach { (tool, labelRes, icon) ->
                                val selected = state.activeTool == tool
                                EditGridTile(
                                    label = stringResource(labelRes),
                                    icon = icon,
                                    selected = selected,
                                    onClick = { onSelectTool(tool) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (state.isSaving) {
                ProgressOverlay(
                    progress = null,
                    label = stringResource(R.string.tool_processing),
                    onCancel = onCancelSave
                )
            }
        }
    }
}

@Composable
fun rememberUriBitmap(uriString: String): androidx.compose.runtime.State<Bitmap?> {
    val context = LocalContext.current
    return produceState<Bitmap?>(initialValue = null, uriString, context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
        }
    }
}

@Composable
fun SignaturePadDialog(
    onConfirm: (List<List<NormPoint>>) -> Unit,
    onDismiss: () -> Unit
) {
    var strokes by remember { mutableStateOf<List<List<NormPoint>>>(emptyList()) }
    var activeStroke by remember { mutableStateOf<List<NormPoint>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(stringResource(R.string.edit_sign_title), style = SaWLimTextStyles.SectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.edit_sign_hint), style = SaWLimTextStyles.Caption)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SaWLimColors.Background)
                        .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(14.dp))
                ) {
                    val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(boxW, boxH) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activeStroke = listOf(
                                            NormPoint((start.x / boxW).coerceIn(0f, 1f), (start.y / boxH).coerceIn(0f, 1f))
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStroke = activeStroke + NormPoint(
                                            (change.position.x / boxW).coerceIn(0f, 1f),
                                            (change.position.y / boxH).coerceIn(0f, 1f)
                                        )
                                    },
                                    onDragEnd = {
                                        if (activeStroke.size >= 2) {
                                            strokes = strokes + listOf(activeStroke)
                                        }
                                        activeStroke = emptyList()
                                    },
                                    onDragCancel = { activeStroke = emptyList() }
                                )
                            }
                    ) {
                        val baselineY = size.height * 0.78f
                        drawLine(
                            color = SaWLimColors.Divider,
                            start = Offset(16.dp.toPx(), baselineY),
                            end = Offset(size.width - 16.dp.toPx(), baselineY),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        val allStrokes = if (activeStroke.size >= 2) strokes + listOf(activeStroke) else strokes
                        allStrokes.forEach { pts ->
                            if (pts.size >= 2) {
                                val p = Path().apply {
                                    moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                    }
                                }
                                drawPath(
                                    path = p,
                                    color = SaWLimColors.InkBlack,
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(strokes) },
                enabled = strokes.isNotEmpty()
            ) {
                Text(stringResource(R.string.edit_sign_apply), style = SaWLimTextStyles.ActionLink)
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        strokes = emptyList()
                        activeStroke = emptyList()
                    },
                    enabled = strokes.isNotEmpty()
                ) {
                    Text(stringResource(R.string.edit_sign_clear), style = SaWLimTextStyles.Body)
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
                }
            }
        }
    )
}

@Composable
private fun EditGridTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(SaWLimDimens.SmallTileRadius)
    Column(
        modifier = modifier
            .height(84.dp)
            .shadow(4.dp, shape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
            .clip(shape)
            .background(if (selected) SaWLimColors.PromoBannerStart else SaWLimColors.Surface)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = SaWLimTextStyles.ToolbarLabel.copy(
                color = if (selected) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            maxLines = 1
        )
    }
}

@Composable
fun TextInputDialog(
    title: String,
    hint: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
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

fun DrawScope.drawStagedAnnotations(
    annotations: List<StagedAnnotation>,
    activeInk: List<NormPoint>,
    activeInkColor: Color,
    selectedId: String? = null
) {
    val w = size.width
    val h = size.height
    for (ann in annotations) {
        val color = Color(ann.colorArgb.toInt())
        val isSelected = ann.id == selectedId
        when (ann) {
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
                        color = color,
                        style = Stroke(width = (ann.strokeWidthNorm * w).coerceIn(2f, 12f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    if (isSelected) {
                        val minX = ann.points.minOf { it.x } * w
                        val maxX = ann.points.maxOf { it.x } * w
                        val minY = ann.points.minOf { it.y } * h
                        val maxY = ann.points.maxOf { it.y } * h
                        drawRect(
                            color = SaWLimColors.SelectionBlue,
                            topLeft = Offset(minX - 6f, minY - 6f),
                            size = Size((maxX - minX + 12f).coerceAtLeast(12f), (maxY - minY + 12f).coerceAtLeast(12f)),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                            )
                        )
                    }
                }
            }
            is StagedAnnotation.Highlight -> {
                val r = ann.rect.normalized()
                drawRect(
                    color = color.copy(alpha = 0.40f),
                    topLeft = Offset(r.left * w, r.top * h),
                    size = Size((r.right - r.left) * w, (r.bottom - r.top) * h)
                )
                if (isSelected) {
                    drawRect(
                        color = SaWLimColors.SelectionBlue,
                        topLeft = Offset(r.left * w, r.top * h),
                        size = Size((r.right - r.left) * w, (r.bottom - r.top) * h),
                        style = Stroke(1.5.dp.toPx())
                    )
                }
            }
            is StagedAnnotation.Underline -> {
                val r = ann.rect.normalized()
                drawLine(
                    color = color,
                    start = Offset(r.left * w, r.bottom * h),
                    end = Offset(r.right * w, r.bottom * h),
                    strokeWidth = 3.dp.toPx()
                )
                if (isSelected) {
                    drawRect(
                        color = SaWLimColors.SelectionBlue,
                        topLeft = Offset(r.left * w - 4f, r.top * h - 4f),
                        size = Size((r.right - r.left) * w + 8f, ((r.bottom - r.top) * h + 8f).coerceAtLeast(16f)),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                    )
                }
            }
            is StagedAnnotation.Strikeout -> {
                val r = ann.rect.normalized()
                val midY = (r.top + r.bottom) * 0.5f * h
                drawLine(
                    color = color,
                    start = Offset(r.left * w, midY),
                    end = Offset(r.right * w, midY),
                    strokeWidth = 3.dp.toPx()
                )
                if (isSelected) {
                    drawRect(
                        color = SaWLimColors.SelectionBlue,
                        topLeft = Offset(r.left * w - 4f, r.top * h - 4f),
                        size = Size((r.right - r.left) * w + 8f, ((r.bottom - r.top) * h + 8f).coerceAtLeast(16f)),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                    )
                }
            }
            is StagedAnnotation.Shape -> {
                val r = ann.rect.normalized()
                val left = r.left * w
                val top = r.top * h
                val rw = (r.right - r.left) * w
                val rh = (r.bottom - r.top) * h
                when (ann.kind) {
                    ShapeKind.RECTANGLE -> drawRect(color, Offset(left, top), Size(rw, rh), style = Stroke(3.dp.toPx()))
                    ShapeKind.ELLIPSE -> drawOval(color, Offset(left, top), Size(rw, rh), style = Stroke(3.dp.toPx()))
                    ShapeKind.LINE -> drawLine(color, Offset(left, top), Offset(left + rw, top + rh), strokeWidth = 3.dp.toPx())
                }
                if (isSelected) {
                    drawRect(
                        color = SaWLimColors.SelectionBlue,
                        topLeft = Offset(left - 4f, top - 4f),
                        size = Size(rw + 8f, rh + 8f),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                    )
                }
            }
            is StagedAnnotation.FreeText -> {
                val r = ann.rect.normalized()
                drawRect(
                    color = color.copy(alpha = 0.08f),
                    topLeft = Offset(r.left * w, r.top * h),
                    size = Size((r.right - r.left) * w, (r.bottom - r.top) * h)
                )
            }
            else -> Unit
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
            color = activeInkColor,
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

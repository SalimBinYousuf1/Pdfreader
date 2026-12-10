package com.example.feature.annotate

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.saf.UriResolver
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.ui.components.TextInputDialog
import com.example.ui.components.drawStagedAnnotations
import com.example.ui.components.rememberUriBitmap
import com.example.pdf.PageBitmapCache
import com.example.pdf.PdfOpenResult
import com.example.pdf.PdfPageSize
import com.example.pdf.PdfRenderEngine
import com.example.pdf.PdfWriter
import com.example.ui.components.AuroraBackground
import com.example.ui.components.CircleIconButton
import com.example.ui.components.ColorDotPicker
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.KebabMenuItem
import com.example.ui.components.PageCounterPill
import com.example.ui.components.ProgressOverlay
import com.example.ui.components.SaWLimKebabMenu
import com.example.ui.components.StickyNoteBubble
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.util.safeDecodeUri
import com.example.util.safeLaunch
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.TextButton

enum class AnnotateTool {
    PEN,
    HIGHLIGHTER,
    UNDERLINE,
    STRIKEOUT,
    RECTANGLE,
    TEXT_BOX,
    STICKY_NOTE
}

data class AnnotateUiState(
    val fileName: String = "Document.pdf",
    val pageBitmap: Bitmap? = null,
    val pageSize: PdfPageSize = PdfPageSize(595, 842),
    val currentPage: Int = 0,
    val totalPages: Int = 1,
    val selectedColor: Color = SaWLimColors.InkOrange,
    val activeTool: AnnotateTool = AnnotateTool.PEN,
    val annotations: List<StagedAnnotation> = emptyList(),
    val savedAnnotationsCount: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val canOverwriteOriginal: Boolean = false,
    val isSaving: Boolean = false
)

class AnnotateViewModel(
    encodedUri: String,
    private val fileRepository: FileRepository,
    private val annotationRepository: AnnotationRepository,
    private val uriResolver: UriResolver,
    private val bitmapCache: PageBitmapCache,
    private val renderEngine: PdfRenderEngine,
    private val pdfWriter: PdfWriter
) : ViewModel() {

    val uriString: String = safeDecodeUri(encodedUri)
    private val undoStack = ArrayDeque<List<StagedAnnotation>>()
    private val redoStack = ArrayDeque<List<StagedAnnotation>>()
    private var allPageSizes: List<PdfPageSize> = emptyList()
    private var saveJob: Job? = null

    private val _uiState = MutableStateFlow(AnnotateUiState())
    val uiState: StateFlow<AnnotateUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val file = fileRepository.getByUri(uriString)
            val saved = annotationRepository.getAnnotations(uriString)
            val writable = uriResolver.hasWritePermission(uriString)
            _uiState.update {
                it.copy(
                    fileName = file?.name ?: "Document.pdf",
                    annotations = saved,
                    savedAnnotationsCount = saved.size,
                    canOverwriteOriginal = writable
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
                    renderPage(0)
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
                pageBitmap = null
            )
        }
        renderPage(clamped)
    }

    private fun renderPage(pageIndex: Int) {
        viewModelScope.launch {
            renderEngine.renderPage(uriString, pageIndex, 960).onSuccess { bmp ->
                if (_uiState.value.currentPage == pageIndex) {
                    _uiState.update { it.copy(pageBitmap = bmp) }
                }
            }
        }
    }

    fun selectColor(color: Color) {
        _uiState.update { it.copy(selectedColor = color) }
    }

    fun selectTool(tool: AnnotateTool) {
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun addAnnotation(ann: StagedAnnotation) {
        undoStack.addLast(_uiState.value.annotations)
        redoStack.clear()
        _uiState.update {
            it.copy(
                annotations = it.annotations + ann,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_uiState.value.annotations)
        val prev = undoStack.removeLast()
        _uiState.update {
            it.copy(
                annotations = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_uiState.value.annotations)
        val next = redoStack.removeLast()
        _uiState.update {
            it.copy(
                annotations = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun clearUnsaved() {
        undoStack.addLast(_uiState.value.annotations)
        redoStack.clear()
        val keptSaved = _uiState.value.annotations.take(_uiState.value.savedAnnotationsCount)
        _uiState.update {
            it.copy(
                annotations = keptSaved,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
    }

    fun saveAnnotations(
        destinationUri: Uri?,
        overwriteOriginal: Boolean = false,
        onSuccess: (Uri) -> Unit,
        onFailure: () -> Unit
    ) {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = pdfWriter.saveAnnotationsToPdf(
                sourceUriString = uriString,
                destinationUri = destinationUri,
                annotations = _uiState.value.annotations,
                outputFileName = "Annotated_${_uiState.value.fileName}",
                overwriteOriginal = overwriteOriginal
            )
            result.onSuccess { outUri ->
                val targetUri = outUri.toString()
                bitmapCache.evictForUri(targetUri)
                fileRepository.importUri(outUri, markOpened = true)
                if (targetUri == uriString) {
                    annotationRepository.saveAnnotations(targetUri, emptyList())
                }
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        savedAnnotationsCount = it.annotations.size
                    )
                }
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
        private val encodedUri: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AnnotateViewModel(
                encodedUri = encodedUri,
                fileRepository = container.fileRepository,
                annotationRepository = container.annotationRepository,
                uriResolver = container.uriResolver,
                bitmapCache = container.bitmapCache,
                renderEngine = container.createRenderEngine(),
                pdfWriter = container.pdfWriter
            ) as T
        }
    }
}

@Composable
fun AnnotateRoute(
    viewModel: AnnotateViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showClearConfirm by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showOverwriteConfirm by remember { mutableStateOf(false) }
    var pendingTextPoint by remember { mutableStateOf<NormPoint?>(null) }
    var pendingNotePoint by remember { mutableStateOf<NormPoint?>(null) }

    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.saveAnnotations(
                destinationUri = uri,
                overwriteOriginal = false,
                onSuccess = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.saved_snackbar)) }
                },
                onFailure = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_unknown)) }
                }
            )
        }
    }

    AnnotateScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onPrevPage = { viewModel.selectPage(state.currentPage - 1) },
        onNextPage = { viewModel.selectPage(state.currentPage + 1) },
        onSelectColor = viewModel::selectColor,
        onSelectTool = viewModel::selectTool,
        onAddStroke = { pts ->
            val argb = state.selectedColor.toArgb().toLong() and 0xFFFFFFFFL
            viewModel.addAnnotation(
                StagedAnnotation.InkStroke(
                    id = UUID.randomUUID().toString(),
                    pageIndex = state.currentPage,
                    colorArgb = argb,
                    points = pts
                )
            )
        },
        onAddDraggedRect = { norm ->
            val argb = state.selectedColor.toArgb().toLong() and 0xFFFFFFFFL
            val id = UUID.randomUUID().toString()
            val ann: StagedAnnotation = when (state.activeTool) {
                AnnotateTool.HIGHLIGHTER -> StagedAnnotation.Highlight(id, state.currentPage, argb, norm)
                AnnotateTool.UNDERLINE -> StagedAnnotation.Underline(id, state.currentPage, argb, norm)
                AnnotateTool.STRIKEOUT -> StagedAnnotation.Strikeout(id, state.currentPage, argb, norm)
                AnnotateTool.RECTANGLE -> StagedAnnotation.Shape(id, state.currentPage, argb, ShapeKind.RECTANGLE, norm)
                else -> return@AnnotateScreen
            }
            viewModel.addAnnotation(ann)
        },
        onTapCanvas = { pt ->
            val argb = state.selectedColor.toArgb().toLong() and 0xFFFFFFFFL
            when (state.activeTool) {
                AnnotateTool.HIGHLIGHTER -> viewModel.addAnnotation(
                    StagedAnnotation.Highlight(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = argb,
                        rect = NormRect(
                            (pt.x - 0.16f).coerceIn(0f, 0.7f),
                            (pt.y - 0.025f).coerceIn(0f, 0.95f),
                            (pt.x + 0.16f).coerceIn(0.3f, 1f),
                            (pt.y + 0.025f).coerceIn(0.05f, 1f)
                        )
                    )
                )
                AnnotateTool.UNDERLINE -> viewModel.addAnnotation(
                    StagedAnnotation.Underline(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = argb,
                        rect = NormRect(
                            (pt.x - 0.16f).coerceIn(0f, 0.7f),
                            (pt.y - 0.015f).coerceIn(0f, 0.95f),
                            (pt.x + 0.16f).coerceIn(0.3f, 1f),
                            (pt.y + 0.015f).coerceIn(0.05f, 1f)
                        )
                    )
                )
                AnnotateTool.STRIKEOUT -> viewModel.addAnnotation(
                    StagedAnnotation.Strikeout(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = argb,
                        rect = NormRect(
                            (pt.x - 0.16f).coerceIn(0f, 0.7f),
                            (pt.y - 0.015f).coerceIn(0f, 0.95f),
                            (pt.x + 0.16f).coerceIn(0.3f, 1f),
                            (pt.y + 0.015f).coerceIn(0.05f, 1f)
                        )
                    )
                )
                AnnotateTool.RECTANGLE -> viewModel.addAnnotation(
                    StagedAnnotation.Shape(
                        id = UUID.randomUUID().toString(),
                        pageIndex = state.currentPage,
                        colorArgb = argb,
                        kind = ShapeKind.RECTANGLE,
                        rect = NormRect(
                            (pt.x - 0.14f).coerceIn(0f, 0.72f),
                            (pt.y - 0.07f).coerceIn(0f, 0.86f),
                            (pt.x + 0.14f).coerceIn(0.28f, 1f),
                            (pt.y + 0.07f).coerceIn(0.14f, 1f)
                        )
                    )
                )
                AnnotateTool.TEXT_BOX -> pendingTextPoint = pt
                AnnotateTool.STICKY_NOTE -> pendingNotePoint = pt
                AnnotateTool.PEN -> Unit
            }
        },
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onClearClick = { showClearConfirm = true },
        onSaveClick = { showSaveDialog = true },
        onCancelSave = viewModel::cancelSave
    )

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.action_save), style = SaWLimTextStyles.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.canOverwriteOriginal) {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.overwrite_original), style = SaWLimTextStyles.CardTitle) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showSaveDialog = false
                                    showOverwriteConfirm = true
                                }
                        )
                    }
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.edit_quick_save_copy), style = SaWLimTextStyles.CardTitle) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showSaveDialog = false
                                viewModel.saveAnnotations(
                                    destinationUri = null,
                                    overwriteOriginal = false,
                                    onSuccess = {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.edit_saved_copy_msg, "Annotated_${state.fileName}")
                                            )
                                        }
                                    },
                                    onFailure = {
                                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_unknown)) }
                                    }
                                )
                            }
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.save_as_copy), style = SaWLimTextStyles.CardTitle) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showSaveDialog = false
                                createDocLauncher.safeLaunch("Annotated_${state.fileName}") {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker))
                                    }
                                }
                            }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
                }
            }
        )
    }

    if (showOverwriteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.confirm_overwrite_title),
            body = stringResource(R.string.confirm_overwrite_body),
            confirmText = stringResource(R.string.overwrite_original),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                showOverwriteConfirm = false
                viewModel.saveAnnotations(
                    destinationUri = null,
                    overwriteOriginal = true,
                    onSuccess = {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.saved_snackbar)) }
                    },
                    onFailure = {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_unknown)) }
                    }
                )
            },
            onDismiss = { showOverwriteConfirm = false }
        )
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.clear_annotations_title),
            body = stringResource(R.string.clear_annotations_body),
            confirmText = stringResource(R.string.action_clear),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                showClearConfirm = false
                viewModel.clearUnsaved()
            },
            onDismiss = { showClearConfirm = false }
        )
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
                        colorArgb = state.selectedColor.toArgb().toLong() and 0xFFFFFFFFL,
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnnotateScreen(
    state: AnnotateUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onSelectColor: (Color) -> Unit,
    onSelectTool: (AnnotateTool) -> Unit,
    onAddStroke: (List<NormPoint>) -> Unit,
    onAddDraggedRect: (NormRect) -> Unit,
    onTapCanvas: (NormPoint) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearClick: () -> Unit,
    onSaveClick: () -> Unit,
    onCancelSave: () -> Unit
) {
    var kebabExpanded by remember { mutableStateOf(false) }
    var activeInkPoints by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var activeDragStart by remember { mutableStateOf<NormPoint?>(null) }
    var activeDragEnd by remember { mutableStateOf<NormPoint?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val colorSwatches = listOf(
        SaWLimColors.Ink to stringResource(R.string.color_red),
        SaWLimColors.InkOrange to stringResource(R.string.color_orange),
        SaWLimColors.InkYellow to stringResource(R.string.color_yellow),
        SaWLimColors.InkBlue to stringResource(R.string.color_blue),
        SaWLimColors.InkBlack to stringResource(R.string.color_black)
    )

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SaWLimSnackbarHost(snackbarHostState) }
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
                // Top bar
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
                        text = stringResource(R.string.annotations_title),
                        style = SaWLimTextStyles.TopBarTitle
                    )
                    Box {
                        CircleIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more),
                            onClick = { kebabExpanded = true }
                        )
                        SaWLimKebabMenu(
                            expanded = kebabExpanded,
                            items = listOf(
                                KebabMenuItem(stringResource(R.string.tool_draw), Icons.Outlined.Edit) {
                                    onSelectTool(AnnotateTool.PEN)
                                },
                                KebabMenuItem(stringResource(R.string.tool_highlight), Icons.Outlined.BorderColor) {
                                    onSelectTool(AnnotateTool.HIGHLIGHTER)
                                },
                                KebabMenuItem(stringResource(R.string.tool_underline), Icons.Outlined.FormatUnderlined) {
                                    onSelectTool(AnnotateTool.UNDERLINE)
                                },
                                KebabMenuItem(stringResource(R.string.tool_strike), Icons.Outlined.StrikethroughS) {
                                    onSelectTool(AnnotateTool.STRIKEOUT)
                                },
                                KebabMenuItem(stringResource(R.string.shape_rectangle), Icons.Outlined.CropSquare) {
                                    onSelectTool(AnnotateTool.RECTANGLE)
                                },
                                KebabMenuItem(stringResource(R.string.tool_text), Icons.Outlined.Title) {
                                    onSelectTool(AnnotateTool.TEXT_BOX)
                                },
                                KebabMenuItem(stringResource(R.string.tool_note), Icons.Outlined.ChatBubbleOutline) {
                                    onSelectTool(AnnotateTool.STICKY_NOTE)
                                }
                            ),
                            onDismiss = { kebabExpanded = false }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Floating ColorDotPicker
                ColorDotPicker(
                    colors = colorSwatches,
                    selectedColor = state.selectedColor,
                    onSelect = onSelectColor,
                    onPenClick = { onSelectTool(AnnotateTool.PEN) },
                    penActive = state.activeTool == AnnotateTool.PEN,
                    modifier = Modifier.padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
                )

                // Active tool indicator pill (tap to switch tool)
                val activeToolRes = when (state.activeTool) {
                    AnnotateTool.PEN -> R.string.tool_draw
                    AnnotateTool.HIGHLIGHTER -> R.string.tool_highlight
                    AnnotateTool.UNDERLINE -> R.string.tool_underline
                    AnnotateTool.STRIKEOUT -> R.string.tool_strike
                    AnnotateTool.RECTANGLE -> R.string.shape_rectangle
                    AnnotateTool.TEXT_BOX -> R.string.tool_text
                    AnnotateTool.STICKY_NOTE -> R.string.tool_note
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(SaWLimColors.Surface.copy(alpha = 0.88f))
                        .clickable { kebabExpanded = true }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(activeToolRes),
                        style = SaWLimTextStyles.Caption.copy(
                            color = SaWLimColors.GradientEnd,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                // Canvas area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val aspect = (state.pageSize.widthPx.toFloat() / state.pageSize.heightPx.coerceAtLeast(1).toFloat())
                        .coerceIn(0.45f, 1.8f)
                    val pageShape = RoundedCornerShape(SaWLimDimens.PageCanvasRadius)
                    val density = LocalDensity.current

                    BoxWithConstraints(
                        modifier = Modifier
                            .aspectRatio(aspect)
                            .fillMaxSize()
                    ) {
                        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        val maxPanX = boxW * (zoomScale - 1f) * 0.5f
                        val maxPanY = boxH * (zoomScale - 1f) * 0.5f

                        val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                            val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3.5f)
                            zoomScale = nextScale
                            panOffset = if (nextScale > 1.01f) {
                                val limitX = boxW * (nextScale - 1f) * 0.5f
                                val limitY = boxH * (nextScale - 1f) * 0.5f
                                Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-limitX, limitX),
                                    y = (panOffset.y + panChange.y).coerceIn(-limitY, limitY)
                                )
                            } else {
                                Offset.Zero
                            }
                        }

                        val pageAnnotations = state.annotations.filter { it.pageIndex == state.currentPage }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x.coerceIn(-maxPanX, maxPanX)
                                    translationY = panOffset.y.coerceIn(-maxPanY, maxPanY)
                                }
                                .transformable(
                                    state = transformState,
                                    canPan = { zoomScale > 1.01f }
                                )
                                .shadow(4.dp, pageShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                                .clip(pageShape)
                                .background(Color.White)
                        ) {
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
                                                width = with(density) { ((r.right - r.left) * boxW).toDp() },
                                                height = with(density) { ((r.bottom - r.top) * boxH).toDp() }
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

                            val supportsDragRect = state.activeTool == AnnotateTool.HIGHLIGHTER ||
                                state.activeTool == AnnotateTool.UNDERLINE ||
                                state.activeTool == AnnotateTool.STRIKEOUT ||
                                state.activeTool == AnnotateTool.RECTANGLE

                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(state.activeTool, boxW, boxH) {
                                        detectTapGestures { offset ->
                                            onTapCanvas(NormPoint(offset.x / boxW, offset.y / boxH))
                                        }
                                    }
                                    .pointerInput(state.activeTool, boxW, boxH) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val pt = NormPoint(
                                                    (start.x / boxW).coerceIn(0f, 1f),
                                                    (start.y / boxH).coerceIn(0f, 1f)
                                                )
                                                if (state.activeTool == AnnotateTool.PEN) {
                                                    activeInkPoints = listOf(pt)
                                                } else if (supportsDragRect) {
                                                    activeDragStart = pt
                                                    activeDragEnd = pt
                                                }
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val pt = NormPoint(
                                                    (change.position.x / boxW).coerceIn(0f, 1f),
                                                    (change.position.y / boxH).coerceIn(0f, 1f)
                                                )
                                                if (state.activeTool == AnnotateTool.PEN) {
                                                    activeInkPoints = activeInkPoints + pt
                                                } else if (supportsDragRect && activeDragStart != null) {
                                                    activeDragEnd = pt
                                                }
                                            },
                                            onDragEnd = {
                                                if (state.activeTool == AnnotateTool.PEN && activeInkPoints.size >= 2) {
                                                    onAddStroke(activeInkPoints)
                                                } else if (supportsDragRect) {
                                                    val s = activeDragStart
                                                    val e = activeDragEnd
                                                    if (s != null && e != null) {
                                                        val rect = NormRect(s.x, s.y, e.x, e.y).normalized()
                                                        if ((rect.right - rect.left) >= 0.03f || (rect.bottom - rect.top) >= 0.02f) {
                                                            val finalized = if (state.activeTool != AnnotateTool.RECTANGLE &&
                                                                (rect.bottom - rect.top) < 0.025f
                                                            ) {
                                                                rect.copy(bottom = (rect.top + 0.03f).coerceAtMost(1f))
                                                            } else {
                                                                rect
                                                            }
                                                            onAddDraggedRect(finalized)
                                                        }
                                                    }
                                                }
                                                activeInkPoints = emptyList()
                                                activeDragStart = null
                                                activeDragEnd = null
                                            },
                                            onDragCancel = {
                                                activeInkPoints = emptyList()
                                                activeDragStart = null
                                                activeDragEnd = null
                                            }
                                        )
                                    }
                            ) {
                                drawStagedAnnotations(
                                    annotations = pageAnnotations,
                                    activeInk = activeInkPoints,
                                    activeInkColor = state.selectedColor
                                )

                                val dStart = activeDragStart
                                val dEnd = activeDragEnd
                                if (dStart != null && dEnd != null) {
                                    val r = NormRect(dStart.x, dStart.y, dEnd.x, dEnd.y).normalized()
                                    val topLeft = Offset(r.left * size.width, r.top * size.height)
                                    val rSize = Size(
                                        ((r.right - r.left) * size.width).coerceAtLeast(4f),
                                        ((r.bottom - r.top) * size.height).coerceAtLeast(4f)
                                    )
                                    when (state.activeTool) {
                                        AnnotateTool.HIGHLIGHTER -> drawRect(
                                            state.selectedColor.copy(alpha = 0.38f),
                                            topLeft,
                                            rSize
                                        )
                                        AnnotateTool.RECTANGLE -> drawRect(
                                            state.selectedColor,
                                            topLeft,
                                            rSize,
                                            style = Stroke(3.dp.toPx())
                                        )
                                        else -> drawRect(
                                            state.selectedColor.copy(alpha = 0.7f),
                                            topLeft,
                                            rSize,
                                            style = Stroke(
                                                width = 1.5.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                                            )
                                        )
                                    }
                                }
                            }

                            pageAnnotations
                                .filterIsInstance<StagedAnnotation.FreeText>()
                                .forEach { textAnn ->
                                    val r = textAnn.rect.normalized()
                                    val maxTextWidthDp = with(density) {
                                        (boxW * (1f - r.left - 0.02f)).coerceAtLeast(boxW * 0.35f).toDp()
                                    }
                                    Box(
                                        modifier = Modifier
                                            .offset {
                                                IntOffset((r.left * boxW).roundToInt(), (r.top * boxH).roundToInt())
                                            }
                                            .widthIn(max = maxTextWidthDp)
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

                            pageAnnotations
                                .filterIsInstance<StagedAnnotation.StickyNote>()
                                .forEach { note ->
                                    val r = note.rect.normalized()
                                    Box(
                                        modifier = Modifier.offset {
                                            IntOffset(
                                                (r.left * boxW).roundToInt().coerceIn(0, (boxW * 0.72f).roundToInt()),
                                                (r.top * boxH).roundToInt().coerceIn(0, (boxH * 0.80f).roundToInt())
                                            )
                                        }
                                    ) {
                                        StickyNoteBubble(text = note.text)
                                    }
                                }
                        }
                    }

                    if (state.totalPages > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                                .shadow(4.dp, RoundedCornerShape(50))
                                .clip(RoundedCornerShape(50))
                                .background(SaWLimColors.Surface)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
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

                // Bottom 72dp white bar with top hairline
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SaWLimColors.Surface)
                ) {
                    HorizontalDivider(thickness = 1.dp, color = SaWLimColors.Divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnnotateBottomItem(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            label = stringResource(R.string.action_undo),
                            enabled = state.canUndo,
                            onClick = onUndo
                        )
                        AnnotateBottomItem(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            label = stringResource(R.string.action_redo),
                            enabled = state.canRedo,
                            onClick = onRedo
                        )
                        AnnotateBottomItem(
                            icon = Icons.Outlined.DeleteOutline,
                            label = stringResource(R.string.action_clear),
                            enabled = true,
                            onClick = onClearClick
                        )
                        AnnotateBottomItem(
                            icon = Icons.Outlined.Save,
                            label = stringResource(R.string.action_save),
                            enabled = true,
                            onClick = onSaveClick,
                            modifier = Modifier.testTag("annotate_save_button")
                        )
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
private fun AnnotateBottomItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = SaWLimColors.TextPrimary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = SaWLimTextStyles.ToolbarLabel,
            maxLines = 1
        )
    }
}

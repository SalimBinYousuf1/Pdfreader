package com.example.feature.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.repository.FileRepository
import com.example.data.saf.DocumentMetadataReader
import com.example.domain.error.AppError
import com.example.domain.model.CompressionLevel
import com.example.domain.model.DocType
import com.example.domain.model.ImageExportFormat
import com.example.domain.model.ToolResult
import com.example.domain.model.ToolType
import com.example.pdf.OfficeAndTextProcessor
import com.example.pdf.PdfWriter
import com.example.pdf.ShareHelper
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.CircleIconButton
import com.example.ui.components.GradientButton
import com.example.ui.components.ProgressOverlay
import com.example.ui.components.SaWLimFilterChip
import com.example.ui.components.ToolTile
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileRaised
import com.example.util.Formatters
import com.example.util.PasswordValidationResult
import com.example.util.SafInitialUriHelper
import com.example.util.safeDecodeUri
import com.example.util.safeLaunch
import com.example.util.safeLaunchMultiPhotoPicker
import com.example.util.safeStartActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class ToolGridSpec(
    val type: ToolType,
    val titleRes: Int,
    val subRes: Int,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun ToolsScreen(
    onClose: () -> Unit,
    onOpenPdfMaker: () -> Unit,
    onSelectTool: (ToolType) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val tools = listOf(
        ToolGridSpec(ToolType.MERGE, R.string.tool_merge, R.string.tool_merge_sub, Icons.AutoMirrored.Outlined.MergeType, SaWLimColors.MergeBlue),
        ToolGridSpec(ToolType.COMPRESS, R.string.tool_compress, R.string.tool_compress_sub, Icons.Outlined.ArrowDownward, SaWLimColors.CompressViolet),
        ToolGridSpec(ToolType.ROTATE, R.string.tool_rotate, R.string.tool_rotate_sub, Icons.AutoMirrored.Rounded.RotateRight, SaWLimColors.RotateGreen),
        ToolGridSpec(ToolType.PROTECT, R.string.tool_protect, R.string.tool_protect_sub, Icons.Outlined.Lock, SaWLimColors.ProtectOrange),
        ToolGridSpec(ToolType.UNLOCK, R.string.tool_unlock, R.string.tool_unlock_sub, Icons.Outlined.LockOpen, SaWLimColors.CompressViolet),
        ToolGridSpec(ToolType.PDF_TO_IMAGE, R.string.tool_pdf_to_image, R.string.tool_pdf_to_image_sub, Icons.Outlined.Image, SaWLimColors.ImageBlue),
        ToolGridSpec(ToolType.IMAGE_TO_PDF, R.string.tool_image_to_pdf, R.string.tool_image_to_pdf_sub, Icons.Outlined.AddPhotoAlternate, SaWLimColors.RotateGreen),
        ToolGridSpec(ToolType.SPLIT, R.string.tool_split, R.string.tool_split_sub, Icons.AutoMirrored.Outlined.CallSplit, SaWLimColors.SplitSlate)
    )

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AppBottomNav(
                selectedTab = BottomNavTab.TOOLS,
                onSelect = onSelectBottomTab
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AuroraBackground(heightFraction = 0.34f)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars),
                contentPadding = PaddingValues(
                    start = SaWLimDimens.ScreenHorizontalPadding,
                    end = SaWLimDimens.ScreenHorizontalPadding,
                    top = 16.dp,
                    bottom = 24.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(SaWLimDimens.ListGap),
                verticalArrangement = Arrangement.spacedBy(SaWLimDimens.ListGap)
            ) {
                item(span = { GridItemSpan(2) }) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.tools_title),
                                style = SaWLimTextStyles.LargeTitle
                            )
                            CircleIconButton(
                                icon = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                onClick = onClose
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.tools_subtitle),
                            style = SaWLimTextStyles.Subtitle
                        )
                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 76.dp)
                                .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 7.dp)
                                .clickable(onClick = onOpenPdfMaker)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("tools_pdf_maker_card"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SaWLimColors.PrimaryGradient),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.NoteAdd,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.pdf_maker_tool_title),
                                    style = SaWLimTextStyles.SectionTitle.copy(fontSize = 16.sp)
                                )
                                Text(
                                    text = stringResource(R.string.pdf_maker_tool_sub),
                                    style = SaWLimTextStyles.Caption,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = SaWLimColors.TextTertiary
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }

                items(tools, key = { it.type.name }) { spec ->
                    ToolTile(
                        title = stringResource(spec.titleRes),
                        subtitle = stringResource(spec.subRes),
                        icon = spec.icon,
                        accent = spec.accent,
                        onClick = { onSelectTool(spec.type) },
                        modifier = Modifier.testTag("tool_tile_${spec.type.name.lowercase()}")
                    )
                }

                item(span = { GridItemSpan(2) }) {
                    Spacer(Modifier.height(8.dp))
                    val bannerShape = RoundedCornerShape(SaWLimDimens.CardRadius)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 72.dp)
                            .clip(bannerShape)
                            .background(SaWLimColors.PromoBannerGradient)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = SaWLimColors.Star,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.tools_quick_title),
                                style = SaWLimTextStyles.SectionTitle.copy(fontSize = 15.sp)
                            )
                            Text(
                                text = stringResource(R.string.tools_quick_subtitle),
                                style = SaWLimTextStyles.Caption
                            )
                        }
                    }
                }
            }
        }
    }
}

data class PickedToolInput(
    val uri: String,
    val name: String,
    val pageCount: Int? = null
)

data class ToolFlowUiState(
    val tool: ToolType,
    val inputs: List<PickedToolInput> = emptyList(),
    val isRunning: Boolean = false,
    val progress: Float? = null,
    val result: ToolResult? = null
)

class ToolFlowViewModel(
    val tool: ToolType,
    preselectedEncodedUri: String?,
    private val fileRepository: FileRepository,
    private val metadataReader: DocumentMetadataReader,
    private val pdfWriter: PdfWriter,
    private val officeProcessor: OfficeAndTextProcessor,
    private val shareHelper: ShareHelper
) : ViewModel() {

    private var runJob: Job? = null
    private val _uiState = MutableStateFlow(ToolFlowUiState(tool = tool))
    val uiState: StateFlow<ToolFlowUiState> = _uiState.asStateFlow()

    private var pendingSplitParams: Pair<String, Boolean>? = null
    private var pendingPdfToImageParams: Pair<ImageExportFormat, Int>? = null

    init {
        if (!preselectedEncodedUri.isNullOrBlank()) {
            addPickedUris(listOf(Uri.parse(safeDecodeUri(preselectedEncodedUri))))
        }
    }

    fun stageSplitForTree(rangesText: String, onePerPage: Boolean) {
        pendingSplitParams = rangesText to onePerPage
        pendingPdfToImageParams = null
    }

    fun stagePdfToImageForTree(format: ImageExportFormat, dpi: Int) {
        pendingPdfToImageParams = format to dpi
        pendingSplitParams = null
    }

    fun onTreePicked(treeUri: Uri?) {
        val split = pendingSplitParams
        val pdfToImg = pendingPdfToImageParams
        pendingSplitParams = null
        pendingPdfToImageParams = null
        if (split != null) {
            runSplit(split.first, split.second, treeUri)
        } else if (pdfToImg != null) {
            runPdfToImage(pdfToImg.first, pdfToImg.second, treeUri)
        }
    }

    fun addPickedUris(uris: List<Uri>) {
        viewModelScope.launch {
            val loaded = uris.map { uri ->
                val meta = metadataReader.readMetadata(uri)
                PickedToolInput(
                    uri = uri.toString(),
                    name = meta?.displayName ?: uri.lastPathSegment ?: "File",
                    pageCount = meta?.pageCount
                )
            }
            _uiState.update { state ->
                val updated = if (tool == ToolType.MERGE || tool == ToolType.IMAGE_TO_PDF) {
                    state.inputs + loaded
                } else {
                    loaded.take(1)
                }
                state.copy(inputs = updated, result = null)
            }
        }
    }

    fun moveInput(index: Int, delta: Int) {
        val current = _uiState.value.inputs.toMutableList()
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val item = current.removeAt(index)
        current.add(target, item)
        _uiState.update { it.copy(inputs = current) }
    }

    fun removeInput(index: Int) {
        val current = _uiState.value.inputs.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _uiState.update { it.copy(inputs = current) }
        }
    }

    fun runMerge(outputName: String) = launchTool {
        pdfWriter.mergePdfs(
            sourceUris = _uiState.value.inputs.map { it.uri },
            outputName = outputName,
            onProgress = ::updateProgress
        )
    }

    fun runSplit(rangesText: String, onePerPage: Boolean, treeUri: Uri?) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.splitPdf(src, rangesText, onePerPage, treeUri, ::updateProgress)
    }

    fun runCompress(level: CompressionLevel, outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.compressPdf(src, level, outputName, ::updateProgress)
    }

    fun runProtect(password: String, outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.protectPdf(src, password, outputName)
    }

    fun runUnlock(password: String, outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.unlockPdf(src, password, outputName)
    }

    fun runRotate(angleDelta: Int, rangesText: String?, outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.rotatePdf(src, angleDelta, rangesText, outputName, ::updateProgress)
    }

    fun runPdfToImage(format: ImageExportFormat, dpi: Int, treeUri: Uri?) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.pdfToImages(src, format, dpi, treeUri, ::updateProgress)
    }

    fun runImageToPdf(fitA4: Boolean, outputName: String) = launchTool {
        pdfWriter.imagesToPdf(
            imageUris = _uiState.value.inputs.map { it.uri },
            fitA4 = fitA4,
            outputName = outputName,
            onProgress = ::updateProgress
        )
    }

    fun runPdfToWord(outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        pdfWriter.pdfToWord(src, outputName, ::updateProgress)
    }

    fun runWordToPdf(outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        officeProcessor.convertWordToPdf(src, outputName)
    }

    fun runExcelToPdf(outputName: String) = launchTool {
        val src = _uiState.value.inputs.firstOrNull()?.uri ?: return@launchTool ToolResult.Failure(AppError.NotFound)
        officeProcessor.convertExcelToPdf(src, outputName)
    }

    private fun launchTool(block: suspend () -> ToolResult) {
        runJob?.cancel()
        runJob = viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true, progress = 0f, result = null) }
            val result = block()
            if (result is ToolResult.Success) {
                result.outputUris.forEach { uriStr ->
                    if (uriStr.endsWith(".pdf", ignoreCase = true) || tool != ToolType.PDF_TO_IMAGE) {
                        fileRepository.importUri(Uri.parse(uriStr), markOpened = false)
                    }
                }
            }
            _uiState.update { it.copy(isRunning = false, result = result) }
        }
    }

    private fun updateProgress(p: Float) {
        _uiState.update { it.copy(progress = p) }
    }

    fun cancelRun() {
        runJob?.cancel()
        _uiState.update { it.copy(isRunning = false, progress = null) }
    }

    fun clearResult() {
        _uiState.update { it.copy(result = null) }
    }

    suspend fun copyOutputTo(sourceUri: String, destUri: Uri): Boolean {
        return pdfWriter.copyUriToDestination(sourceUri, destUri).isSuccess
    }

    suspend fun buildShareIntent(outputUri: String): android.content.Intent? {
        val mime = when {
            tool == ToolType.PDF_TO_IMAGE -> "image/*"
            tool == ToolType.PDF_TO_WORD -> DocType.Docx.mimeType
            else -> DocType.Pdf.mimeType
        }
        val name = Uri.parse(outputUri).lastPathSegment ?: "Output"
        return shareHelper.buildShareIntent(outputUri, name, mime)
    }

    class Factory(
        private val container: AppContainer,
        private val tool: ToolType,
        private val preselectedEncodedUri: String?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ToolFlowViewModel(
                tool = tool,
                preselectedEncodedUri = preselectedEncodedUri,
                fileRepository = container.fileRepository,
                metadataReader = container.metadataReader,
                pdfWriter = container.pdfWriter,
                officeProcessor = container.officeAndTextProcessor,
                shareHelper = container.shareHelper
            ) as T
        }
    }
}

@Composable
fun ToolFlowRoute(
    viewModel: ToolFlowViewModel,
    onBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    onOpenDocx: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val singlePdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addPickedUris(listOf(uri))
    }
    val multiPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.addPickedUris(uris)
    }
    val multiImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addPickedUris(uris)
    }
    val fallbackMultiImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addPickedUris(uris)
    }
    val officePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addPickedUris(listOf(uri))
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        viewModel.onTreePicked(treeUri)
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            if (viewModel.tool == ToolType.PDF_TO_WORD) DocType.Docx.mimeType else DocType.Pdf.mimeType
        )
    ) { destUri ->
        val res = state.result as? ToolResult.Success ?: return@rememberLauncherForActivityResult
        val src = res.outputUris.firstOrNull() ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            scope.launch {
                val ok = viewModel.copyOutputTo(src, destUri)
                snackbarHostState.showSnackbar(
                    context.getString(if (ok) R.string.saved_snackbar else R.string.error_unknown)
                )
            }
        }
    }

    val onPickerUnavailable: () -> Unit = {
        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
    }

    val launchTreeWithFallback: () -> Unit = {
        val ok = treePicker.safeLaunch(SafInitialUriHelper.defaultDocumentsInitialUri()) {
            val fallbackOk = treePicker.safeLaunch(null)
            if (!fallbackOk) {
                viewModel.onTreePicked(null)
            }
        }
        if (!ok) {
            // Handled in failure callback
        }
    }

    ToolFlowScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onPickFiles = {
            when (viewModel.tool) {
                ToolType.MERGE -> multiPdfPicker.safeLaunch(arrayOf("application/pdf", "application/x-pdf"), onPickerUnavailable)
                ToolType.IMAGE_TO_PDF -> safeLaunchMultiPhotoPicker(multiImagePicker, fallbackMultiImagePicker, onPickerUnavailable)
                ToolType.WORD_TO_PDF -> officePicker.safeLaunch(arrayOf(DocType.Docx.mimeType), onPickerUnavailable)
                ToolType.EXCEL_TO_PDF -> officePicker.safeLaunch(arrayOf(DocType.Xlsx.mimeType), onPickerUnavailable)
                else -> singlePdfPicker.safeLaunch(arrayOf("application/pdf", "application/x-pdf"), onPickerUnavailable)
            }
        },
        onMoveInput = viewModel::moveInput,
        onRemoveInput = viewModel::removeInput,
        onRunSplit = { ranges, onePerPage ->
            if (onePerPage) {
                viewModel.stageSplitForTree(ranges, true)
                launchTreeWithFallback()
            } else {
                viewModel.runSplit(ranges, false, null)
            }
        },
        onRunPdfToImage = { format, dpi ->
            viewModel.stagePdfToImageForTree(format, dpi)
            launchTreeWithFallback()
        },
        onRunMerge = viewModel::runMerge,
        onRunCompress = viewModel::runCompress,
        onRunProtect = viewModel::runProtect,
        onRunUnlock = viewModel::runUnlock,
        onRunRotate = viewModel::runRotate,
        onRunImageToPdf = viewModel::runImageToPdf,
        onRunPdfToWord = viewModel::runPdfToWord,
        onRunWordToPdf = viewModel::runWordToPdf,
        onRunExcelToPdf = viewModel::runExcelToPdf,
        onCancel = viewModel::cancelRun,
        onTryAgain = viewModel::clearResult,
        onSaveResult = {
            val defaultName = when (viewModel.tool) {
                ToolType.MERGE -> "Merged.pdf"
                ToolType.PDF_TO_WORD -> "Converted.docx"
                else -> "SaWLim_Output.pdf"
            }
            saveAsLauncher.safeLaunch(defaultName, onPickerUnavailable)
        },
        onShareResult = { uri ->
            scope.launch {
                val intent = viewModel.buildShareIntent(uri)
                if (intent != null) {
                    safeStartActivity(context, intent) {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app)) }
                    }
                } else {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                }
            }
        },
        onOpenResult = { uri ->
            if (viewModel.tool == ToolType.PDF_TO_WORD) {
                onOpenDocx(uri)
            } else if (viewModel.tool != ToolType.PDF_TO_IMAGE) {
                onOpenPdf(uri)
            }
        },
        onShowError = { msg ->
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
    )
}

@Composable
fun ToolFlowScreen(
    state: ToolFlowUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onPickFiles: () -> Unit,
    onMoveInput: (Int, Int) -> Unit,
    onRemoveInput: (Int) -> Unit,
    onRunSplit: (String, Boolean) -> Unit,
    onRunPdfToImage: (ImageExportFormat, Int) -> Unit,
    onRunMerge: (String) -> Unit,
    onRunCompress: (CompressionLevel, String) -> Unit,
    onRunProtect: (String, String) -> Unit,
    onRunUnlock: (String, String) -> Unit,
    onRunRotate: (Int, String?, String) -> Unit,
    onRunImageToPdf: (Boolean, String) -> Unit,
    onRunPdfToWord: (String) -> Unit,
    onRunWordToPdf: (String) -> Unit,
    onRunExcelToPdf: (String) -> Unit,
    onCancel: () -> Unit,
    onTryAgain: () -> Unit,
    onSaveResult: () -> Unit,
    onShareResult: (String) -> Unit,
    onOpenResult: (String) -> Unit,
    onShowError: (String) -> Unit
) {
    val context = LocalContext.current
    val titleRes = when (state.tool) {
        ToolType.MERGE -> R.string.tool_merge
        ToolType.COMPRESS -> R.string.tool_compress
        ToolType.ROTATE -> R.string.tool_rotate
        ToolType.PROTECT -> R.string.tool_protect
        ToolType.UNLOCK -> R.string.tool_unlock
        ToolType.PDF_TO_IMAGE -> R.string.tool_pdf_to_image
        ToolType.IMAGE_TO_PDF -> R.string.tool_image_to_pdf
        ToolType.SPLIT -> R.string.tool_split
        ToolType.PDF_TO_WORD -> R.string.converter_pdf_to_word
        ToolType.WORD_TO_PDF -> R.string.converter_word_to_pdf
        ToolType.EXCEL_TO_PDF -> R.string.converter_excel_to_pdf
    }

    var outputName by remember(state.tool) {
        mutableStateOf(
            when (state.tool) {
                ToolType.MERGE -> "Merged.pdf"
                ToolType.PDF_TO_WORD -> "Converted.docx"
                else -> "${state.tool.name.lowercase()}_output.pdf"
            }
        )
    }
    var splitRanges by remember { mutableStateOf("1-2") }
    var splitOnePerPage by remember { mutableStateOf(false) }
    var compressLevel by remember { mutableStateOf(CompressionLevel.MEDIUM) }
    var pass1 by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var unlockPass by remember { mutableStateOf("") }
    var rotateAngle by remember { mutableIntStateOf(90) }
    var rotateRanges by remember { mutableStateOf("") }
    var imageFormat by remember { mutableStateOf(ImageExportFormat.PNG) }
    var imageDpi by remember { mutableIntStateOf(150) }
    var fitA4 by remember { mutableStateOf(true) }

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
                    .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SaWLimDimens.TopBarHeight),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onBack
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(titleRes).replace("\n", " "),
                        style = SaWLimTextStyles.TopBarTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .align(Alignment.CenterHorizontally)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Spacer(Modifier.height(4.dp))

                    when (val res = state.result) {
                        is ToolResult.Success -> {
                            ToolSuccessCard(
                                result = res,
                                canOpen = state.tool != ToolType.PDF_TO_IMAGE,
                                canSaveSingle = res.outputUris.size == 1,
                                onSave = onSaveResult,
                                onShare = {
                                    res.outputUris.firstOrNull()?.let(onShareResult)
                                },
                                onOpen = {
                                    res.outputUris.firstOrNull()?.let(onOpenResult)
                                },
                                onRunAnother = onTryAgain
                            )
                        }

                        is ToolResult.Failure -> {
                            ToolFailureCard(
                                error = res.error,
                                onTryAgain = onTryAgain
                            )
                        }

                        null -> {
                            if (state.tool == ToolType.PDF_TO_WORD || state.tool == ToolType.WORD_TO_PDF || state.tool == ToolType.EXCEL_TO_PDF) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(SaWLimColors.SearchFill)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = if (state.tool == ToolType.PDF_TO_WORD) {
                                            stringResource(R.string.pdf_to_word_notice)
                                        } else {
                                            stringResource(R.string.tool_basic_conversion_badge)
                                        },
                                        style = SaWLimTextStyles.Caption
                                    )
                                }
                            }

                            // Pick Input Card
                            val cardShape = RoundedCornerShape(SaWLimDimens.CardRadius)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(6.dp, cardShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                                    .clip(cardShape)
                                    .background(SaWLimColors.Surface)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GradientButton(
                                    text = stringResource(
                                        when (state.tool) {
                                            ToolType.MERGE -> R.string.tool_pick_files
                                            ToolType.IMAGE_TO_PDF -> R.string.tool_pick_images
                                            ToolType.WORD_TO_PDF, ToolType.EXCEL_TO_PDF -> R.string.tool_pick_doc
                                            else -> R.string.tool_pick_file
                                        }
                                    ),
                                    onClick = onPickFiles,
                                    leadingIcon = Icons.Outlined.FolderOpen,
                                    modifier = Modifier.fillMaxWidth(),
                                    testTag = "tool_pick_button"
                                )

                                state.inputs.forEachIndexed { idx, input ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SaWLimColors.Background)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Outlined.Description,
                                            contentDescription = null,
                                            tint = SaWLimColors.GradientEnd,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = input.name,
                                                style = SaWLimTextStyles.CardTitle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (input.pageCount != null) {
                                                Text(
                                                    text = Formatters.formatPageCount(context, input.pageCount),
                                                    style = SaWLimTextStyles.Caption
                                                )
                                            }
                                        }
                                        if (state.tool == ToolType.MERGE || state.tool == ToolType.IMAGE_TO_PDF) {
                                            IconButton(onClick = { onMoveInput(idx, -1) }, enabled = idx > 0) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.cd_move_up))
                                            }
                                            IconButton(onClick = { onMoveInput(idx, 1) }, enabled = idx < state.inputs.lastIndex) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.cd_move_down))
                                            }
                                        }
                                        IconButton(onClick = { onRemoveInput(idx) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_remove))
                                        }
                                    }
                                }
                            }

                            // Tool Options Card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(6.dp, cardShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                                    .clip(cardShape)
                                    .background(SaWLimColors.Surface)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                when (state.tool) {
                                    ToolType.MERGE, ToolType.PDF_TO_WORD, ToolType.WORD_TO_PDF, ToolType.EXCEL_TO_PDF -> {
                                        OutlinedTextField(
                                            value = outputName,
                                            onValueChange = { outputName = it },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.dialog_rename_hint)) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    ToolType.SPLIT -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable { splitOnePerPage = !splitOnePerPage }
                                        ) {
                                            Checkbox(
                                                checked = splitOnePerPage,
                                                onCheckedChange = { splitOnePerPage = it },
                                                colors = CheckboxDefaults.colors(checkedColor = SaWLimColors.GradientEnd)
                                            )
                                            Text(stringResource(R.string.tool_split_one_per_page), style = SaWLimTextStyles.Body)
                                        }
                                        if (!splitOnePerPage) {
                                            OutlinedTextField(
                                                value = splitRanges,
                                                onValueChange = { splitRanges = it },
                                                singleLine = true,
                                                label = { Text(stringResource(R.string.tool_split_ranges_hint)) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    ToolType.COMPRESS -> {
                                        listOf(
                                            CompressionLevel.HIGH to R.string.tool_compress_high,
                                            CompressionLevel.MEDIUM to R.string.tool_compress_medium,
                                            CompressionLevel.LOW to R.string.tool_compress_low
                                        ).forEach { (level, label) ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { compressLevel = level }
                                            ) {
                                                RadioButton(
                                                    selected = compressLevel == level,
                                                    onClick = { compressLevel = level },
                                                    colors = RadioButtonDefaults.colors(selectedColor = SaWLimColors.GradientEnd)
                                                )
                                                Text(stringResource(label), style = SaWLimTextStyles.Body)
                                            }
                                        }
                                    }

                                    ToolType.PROTECT -> {
                                        OutlinedTextField(
                                            value = pass1,
                                            onValueChange = { pass1 = it },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.tool_protect_pass_1)) },
                                            visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            trailingIcon = {
                                                IconButton(onClick = { passVisible = !passVisible }) {
                                                    Icon(
                                                        if (passVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = stringResource(R.string.cd_toggle_password)
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = pass2,
                                            onValueChange = { pass2 = it },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.tool_protect_pass_2)) },
                                            visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    ToolType.UNLOCK -> {
                                        OutlinedTextField(
                                            value = unlockPass,
                                            onValueChange = { unlockPass = it },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.password_hint)) },
                                            visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            trailingIcon = {
                                                IconButton(onClick = { passVisible = !passVisible }) {
                                                    Icon(
                                                        if (passVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = stringResource(R.string.cd_toggle_password)
                                                    )
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    ToolType.ROTATE -> {
                                        Text(stringResource(R.string.tool_rotate_angle), style = SaWLimTextStyles.CardTitle)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(90, 180, 270).forEach { deg ->
                                                SaWLimFilterChip(
                                                    label = "${deg}°",
                                                    selected = rotateAngle == deg,
                                                    onClick = { rotateAngle = deg }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = rotateRanges,
                                            onValueChange = { rotateRanges = it },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.tool_rotate_ranges)) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    ToolType.PDF_TO_IMAGE -> {
                                        Text(stringResource(R.string.tool_image_format), style = SaWLimTextStyles.CardTitle)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ImageExportFormat.entries.forEach { fmt ->
                                                SaWLimFilterChip(
                                                    label = fmt.extension.uppercase(),
                                                    selected = imageFormat == fmt,
                                                    onClick = { imageFormat = fmt }
                                                )
                                            }
                                        }
                                        Text(stringResource(R.string.tool_image_dpi), style = SaWLimTextStyles.CardTitle)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(72, 150, 300).forEach { dpi ->
                                                SaWLimFilterChip(
                                                    label = "$dpi DPI",
                                                    selected = imageDpi == dpi,
                                                    onClick = { imageDpi = dpi }
                                                )
                                            }
                                        }
                                    }

                                    ToolType.IMAGE_TO_PDF -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            SaWLimFilterChip(
                                                label = stringResource(R.string.tool_image_fit_a4),
                                                selected = fitA4,
                                                onClick = { fitA4 = true }
                                            )
                                            SaWLimFilterChip(
                                                label = stringResource(R.string.tool_image_original_size),
                                                selected = !fitA4,
                                                onClick = { fitA4 = false }
                                            )
                                        }
                                        OutlinedTextField(
                                            value = outputName,
                                            onValueChange = { outputName = it },
                                            singleLine = true,
                                            label = { Text(stringResource(R.string.dialog_rename_hint)) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.result == null) {
                    Spacer(Modifier.height(12.dp))
                    GradientButton(
                        text = stringResource(R.string.tool_run),
                        enabled = state.inputs.isNotEmpty(),
                        onClick = {
                            when (state.tool) {
                                ToolType.MERGE -> {
                                    if (state.inputs.size < 2) {
                                        onShowError(context.getString(R.string.tool_merge_need_two))
                                    } else {
                                        onRunMerge(outputName)
                                    }
                                }
                                ToolType.SPLIT -> {
                                    if (!splitOnePerPage) {
                                        val pages = state.inputs.firstOrNull()?.pageCount ?: Int.MAX_VALUE
                                        if (Formatters.parsePageRanges(splitRanges, pages) == null) {
                                            onShowError(context.getString(R.string.tool_invalid_ranges))
                                            return@GradientButton
                                        }
                                    }
                                    onRunSplit(splitRanges, splitOnePerPage)
                                }
                                ToolType.COMPRESS -> onRunCompress(compressLevel, outputName)
                                ToolType.PROTECT -> {
                                    when (Formatters.validateNewPassword(pass1, pass2)) {
                                        PasswordValidationResult.TooShort ->
                                            onShowError(context.getString(R.string.tool_protect_too_short))
                                        PasswordValidationResult.Mismatch ->
                                            onShowError(context.getString(R.string.tool_protect_mismatch))
                                        PasswordValidationResult.Valid ->
                                            onRunProtect(pass1, outputName)
                                    }
                                }
                                ToolType.UNLOCK -> onRunUnlock(unlockPass, outputName)
                                ToolType.ROTATE -> {
                                    if (rotateRanges.isNotBlank()) {
                                        val pages = state.inputs.firstOrNull()?.pageCount ?: Int.MAX_VALUE
                                        if (Formatters.parsePageRanges(rotateRanges, pages) == null) {
                                            onShowError(context.getString(R.string.tool_invalid_ranges))
                                            return@GradientButton
                                        }
                                    }
                                    onRunRotate(rotateAngle, rotateRanges.takeIf { it.isNotBlank() }, outputName)
                                }
                                ToolType.PDF_TO_IMAGE -> onRunPdfToImage(imageFormat, imageDpi)
                                ToolType.IMAGE_TO_PDF -> onRunImageToPdf(fitA4, outputName)
                                ToolType.PDF_TO_WORD -> onRunPdfToWord(outputName)
                                ToolType.WORD_TO_PDF -> onRunWordToPdf(outputName)
                                ToolType.EXCEL_TO_PDF -> onRunExcelToPdf(outputName)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "tool_run_button"
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }

            if (state.isRunning) {
                ProgressOverlay(
                    progress = state.progress,
                    label = stringResource(R.string.tool_processing),
                    onCancel = onCancel
                )
            }
        }
    }
}

@Composable
private fun ToolSuccessCard(
    result: ToolResult.Success,
    canOpen: Boolean,
    canSaveSingle: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onRunAnother: () -> Unit
) {
    val cardShape = RoundedCornerShape(SaWLimDimens.CardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, cardShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
            .clip(cardShape)
            .background(SaWLimColors.Surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = SaWLimColors.RotateGreen,
            modifier = Modifier.size(64.dp)
        )
        Text(
            text = stringResource(R.string.tool_success_title),
            style = SaWLimTextStyles.SectionTitle
        )
        if (result.isBasicConversion) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(SaWLimColors.SearchFill)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.tool_basic_conversion_badge),
                    style = SaWLimTextStyles.Caption
                )
            }
        }
        if (result.alreadyOptimized) {
            Text(
                text = stringResource(R.string.tool_already_optimized),
                style = SaWLimTextStyles.Body,
                textAlign = TextAlign.Center
            )
        }
        Text(
            text = result.summary,
            style = SaWLimTextStyles.Body,
            textAlign = TextAlign.Center
        )
        if (result.outputUris.size > 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SaWLimColors.Background)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                result.outputUris.forEach { uriStr ->
                    val name = Uri.parse(uriStr).lastPathSegment?.substringAfterLast('/') ?: uriStr
                    Text(
                        text = "• $name",
                        style = SaWLimTextStyles.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        if (canOpen) {
            GradientButton(
                text = stringResource(R.string.action_open),
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (canSaveSingle) {
                OutlinedButton(
                    onClick = onSave,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.tool_save_as))
                }
            }
            OutlinedButton(
                onClick = onShare,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(50)
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.viewer_share))
            }
        }
        TextButton(onClick = onRunAnother) {
            Text(stringResource(R.string.action_try_again), style = SaWLimTextStyles.ActionLink)
        }
    }
}

@Composable
private fun ToolFailureCard(
    error: AppError,
    onTryAgain: () -> Unit
) {
    val msg = when (error) {
        AppError.WrongPassword(-1) -> stringResource(R.string.password_incorrect)
        is AppError.WrongPassword -> stringResource(R.string.password_incorrect)
        AppError.PasswordRequired -> stringResource(R.string.password_required_title)
        AppError.DiskFull -> stringResource(R.string.error_disk_full)
        AppError.PermissionRevoked -> stringResource(R.string.error_permission_revoked)
        AppError.NotFound -> stringResource(R.string.error_not_found)
        else -> stringResource(R.string.error_corrupted_title)
    }
    val cardShape = RoundedCornerShape(SaWLimDimens.CardRadius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, cardShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
            .clip(cardShape)
            .background(SaWLimColors.Surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = msg, style = SaWLimTextStyles.SectionTitle, textAlign = TextAlign.Center)
        GradientButton(
            text = stringResource(R.string.action_try_again),
            onClick = onTryAgain,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

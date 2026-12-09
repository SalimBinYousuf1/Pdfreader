package com.example.feature.maker

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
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
import com.example.domain.model.FileItem
import com.example.domain.model.PdfMakerConfig
import com.example.domain.model.PdfOrientation
import com.example.domain.model.PdfPageSizePreset
import com.example.domain.model.PdfTemplate
import com.example.pdf.PdfWriter
import com.example.ui.components.AuroraBackground
import com.example.ui.components.CircleIconButton
import com.example.ui.components.GradientButton
import com.example.ui.components.MarkdownRichText
import com.example.ui.components.ProgressOverlay
import com.example.ui.components.SaWLimFilterChip
import com.example.ui.components.SaWLimSnackbarHost
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileInset
import com.example.ui.theme.tactileRaised
import com.example.util.DocumentDraftPreset
import com.example.util.LegalTemplates
import com.example.util.safeLaunchMultiPhotoPicker
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AttachedMakerImage(
    val uri: String,
    val label: String
)

data class PdfMakerUiState(
    val fileName: String = "Document_${System.currentTimeMillis() % 10000}.pdf",
    val selectedPresetId: String = "blank_custom",
    val title: String = "",
    val subtitle: String = "",
    val bodyText: String = "",
    val template: PdfTemplate = PdfTemplate.DOCUMENT,
    val pageSize: PdfPageSizePreset = PdfPageSizePreset.A4,
    val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
    val pageCount: Int = 1,
    val attachedImages: List<AttachedMakerImage> = emptyList(),
    val isCreating: Boolean = false
)

class PdfMakerViewModel(
    private val fileRepository: FileRepository,
    private val metadataReader: DocumentMetadataReader,
    private val pdfWriter: PdfWriter
) : ViewModel() {

    private var createJob: Job? = null
    private val _uiState = MutableStateFlow(PdfMakerUiState())
    val uiState: StateFlow<PdfMakerUiState> = _uiState.asStateFlow()

    fun updateFileName(value: String) = _uiState.update { it.copy(fileName = value) }
    fun updateTitle(value: String) = _uiState.update { it.copy(title = value) }
    fun updateSubtitle(value: String) = _uiState.update { it.copy(subtitle = value) }
    fun updateBodyText(value: String) = _uiState.update { it.copy(bodyText = value) }
    fun selectTemplate(template: PdfTemplate) = _uiState.update { it.copy(template = template) }
    fun selectPageSize(size: PdfPageSizePreset) = _uiState.update { it.copy(pageSize = size) }
    fun selectOrientation(orientation: PdfOrientation) = _uiState.update { it.copy(orientation = orientation) }

    fun applyPreset(preset: DocumentDraftPreset) {
        val suffix = (System.currentTimeMillis() % 10000).toString()
        val stampedFileName = preset.fileName.replace(".pdf", "_$suffix.pdf")
        _uiState.update {
            it.copy(
                selectedPresetId = preset.id,
                fileName = stampedFileName,
                title = preset.title,
                subtitle = preset.subtitle,
                template = preset.template,
                pageSize = preset.pageSize,
                orientation = preset.orientation,
                bodyText = preset.bodyMarkdown
            )
        }
    }

    fun adjustPageCount(delta: Int) {
        _uiState.update {
            it.copy(pageCount = (it.pageCount + delta).coerceIn(1, 20))
        }
    }

    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = uris.map { uri ->
                val meta = metadataReader.readMetadata(uri)
                AttachedMakerImage(
                    uri = uri.toString(),
                    label = meta?.displayName ?: uri.lastPathSegment ?: "Image"
                )
            }
            _uiState.update { state ->
                val existingUris = state.attachedImages.map { it.uri }.toSet()
                val distinct = added.filter { it.uri !in existingUris }
                state.copy(attachedImages = (state.attachedImages + distinct).take(12))
            }
        }
    }

    fun removeImage(uri: String) {
        _uiState.update { state ->
            state.copy(attachedImages = state.attachedImages.filterNot { it.uri == uri })
        }
    }

    fun createPdf(
        onCreated: (FileItem) -> Unit,
        onError: () -> Unit
    ) {
        createJob?.cancel()
        createJob = viewModelScope.launch {
            val s = _uiState.value
            _uiState.update { it.copy(isCreating = true) }
            val result = pdfWriter.createFormattedPdf(
                PdfMakerConfig(
                    fileName = s.fileName,
                    title = s.title,
                    subtitle = s.subtitle,
                    bodyText = s.bodyText,
                    pageSize = s.pageSize,
                    orientation = s.orientation,
                    template = s.template,
                    minPageCount = s.pageCount,
                    imageUris = s.attachedImages.map { it.uri }
                )
            )
            result.onSuccess { uri ->
                val item = fileRepository.importUri(uri, markOpened = true)
                _uiState.update { it.copy(isCreating = false) }
                if (item != null) {
                    onCreated(item)
                } else {
                    onError()
                }
            }.onFailure {
                _uiState.update { it.copy(isCreating = false) }
                onError()
            }
        }
    }

    fun cancelCreate() {
        createJob?.cancel()
        _uiState.update { it.copy(isCreating = false) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PdfMakerViewModel(
                fileRepository = container.fileRepository,
                metadataReader = container.metadataReader,
                pdfWriter = container.pdfWriter
            ) as T
        }
    }
}

@Composable
fun PdfMakerRoute(
    viewModel: PdfMakerViewModel,
    onBack: () -> Unit,
    onCreatedAndOpenViewer: (FileItem) -> Unit,
    onCreatedAndOpenEditor: (FileItem) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addImages(uris)
        }
    }

    val fallbackImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addImages(uris)
        }
    }

    PdfMakerScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onApplyPreset = viewModel::applyPreset,
        onFileNameChange = viewModel::updateFileName,
        onTitleChange = viewModel::updateTitle,
        onSubtitleChange = viewModel::updateSubtitle,
        onBodyChange = viewModel::updateBodyText,
        onSelectTemplate = viewModel::selectTemplate,
        onSelectPageSize = viewModel::selectPageSize,
        onSelectOrientation = viewModel::selectOrientation,
        onAdjustPageCount = viewModel::adjustPageCount,
        onPickImages = {
            safeLaunchMultiPhotoPicker(photoPicker, fallbackImagePicker) {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker))
                }
            }
        },
        onRemoveImage = viewModel::removeImage,
        onCreateAndOpen = {
            viewModel.createPdf(
                onCreated = onCreatedAndOpenViewer,
                onError = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_unknown)) }
                }
            )
        },
        onCreateAndEdit = {
            viewModel.createPdf(
                onCreated = onCreatedAndOpenEditor,
                onError = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_unknown)) }
                }
            )
        },
        onCancelCreate = viewModel::cancelCreate
    )
}

@Composable
fun PdfMakerScreen(
    state: PdfMakerUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onApplyPreset: (DocumentDraftPreset) -> Unit,
    onFileNameChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onSubtitleChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onSelectTemplate: (PdfTemplate) -> Unit,
    onSelectPageSize: (PdfPageSizePreset) -> Unit,
    onSelectOrientation: (PdfOrientation) -> Unit,
    onAdjustPageCount: (Int) -> Unit,
    onPickImages: () -> Unit,
    onRemoveImage: (String) -> Unit,
    onCreateAndOpen: () -> Unit,
    onCreateAndEdit: () -> Unit,
    onCancelCreate: () -> Unit
) {
    val cardShape = RoundedCornerShape(SaWLimDimens.CardRadius)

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
            AuroraBackground(heightFraction = 0.28f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            ) {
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pdf_maker_title),
                            style = SaWLimTextStyles.TopBarTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.pdf_maker_subtitle),
                            style = SaWLimTextStyles.Caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .align(Alignment.CenterHorizontally)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Spacer(Modifier.height(2.dp))

                    // Live Page Preview Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 8.dp)
                            .border(1.dp, SaWLimColors.Divider, cardShape)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.pdf_maker_preview), style = SaWLimTextStyles.CardTitle)
                            val sizeLabel = when (state.pageSize) {
                                PdfPageSizePreset.A4 -> stringResource(R.string.page_size_a4)
                                PdfPageSizePreset.LETTER -> stringResource(R.string.page_size_letter)
                                PdfPageSizePreset.LEGAL -> stringResource(R.string.page_size_legal)
                            }
                            Text(
                                text = "$sizeLabel • ${state.pageCount + state.attachedImages.size}p",
                                style = SaWLimTextStyles.Caption.copy(
                                    color = SaWLimColors.GradientEnd,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }

                        val rawW = state.pageSize.widthPt
                        val rawH = state.pageSize.heightPt
                        val aspect = if (state.orientation == PdfOrientation.LANDSCAPE) {
                            maxOf(rawW, rawH) / minOf(rawW, rawH)
                        } else {
                            minOf(rawW, rawH) / maxOf(rawW, rawH)
                        }

                        Box(
                            modifier = Modifier
                                .height(166.dp)
                                .aspectRatio(aspect)
                                .shadow(4.dp, RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                when (state.template) {
                                    PdfTemplate.BLANK, PdfTemplate.DOCUMENT -> Unit
                                    PdfTemplate.LINED -> {
                                        var y = size.height * 0.14f
                                        while (y <= size.height * 0.92f) {
                                            drawLine(
                                                color = Color(0xFFDCE2EE),
                                                start = Offset(0f, y),
                                                end = Offset(size.width, y),
                                                strokeWidth = 1f
                                            )
                                            y += size.height * 0.08f
                                        }
                                        drawLine(
                                            color = Color(0xFFF4B4B4),
                                            start = Offset(size.width * 0.14f, 0f),
                                            end = Offset(size.width * 0.14f, size.height),
                                            strokeWidth = 1.5f
                                        )
                                    }
                                    PdfTemplate.GRID -> {
                                        val step = (size.width / 12f).coerceAtLeast(6f)
                                        var x = step
                                        while (x < size.width) {
                                            drawLine(Color(0xFFE2E6EE), Offset(x, 0f), Offset(x, size.height), 1f)
                                            x += step
                                        }
                                        var y = step
                                        while (y < size.height) {
                                            drawLine(Color(0xFFE2E6EE), Offset(0f, y), Offset(size.width, y), 1f)
                                            y += step
                                        }
                                    }
                                    PdfTemplate.CORNELL -> {
                                        val hy = size.height * 0.16f
                                        val sy = size.height * 0.80f
                                        val cx = size.width * 0.28f
                                        drawLine(Color(0xFFC8CEDC), Offset(0f, hy), Offset(size.width, hy), 1.5f)
                                        drawLine(Color(0xFFC8CEDC), Offset(0f, sy), Offset(size.width, sy), 1.5f)
                                        drawLine(Color(0xFFC8CEDC), Offset(cx, hy), Offset(cx, sy), 1.5f)
                                        var y = hy + size.height * 0.08f
                                        while (y < sy - 4f) {
                                            drawLine(Color(0xFFE4E8F0), Offset(cx + 3f, y), Offset(size.width, y), 1f)
                                            y += size.height * 0.08f
                                        }
                                    }
                                    PdfTemplate.LEGAL_PLEADING -> {
                                        val lx1 = size.width * 0.10f
                                        val lx2 = size.width * 0.118f
                                        val rx = size.width * 0.93f
                                        val by = size.height * 0.94f
                                        drawLine(Color(0xFF667286), Offset(lx1, 2f), Offset(lx1, by), 1.1f)
                                        drawLine(Color(0xFF667286), Offset(lx2, 2f), Offset(lx2, by), 1.1f)
                                        drawLine(Color(0xFFBAC2D0), Offset(rx, 2f), Offset(rx, by), 0.9f)
                                        drawLine(Color(0xFFBAC2D0), Offset(lx1, by), Offset(rx, by), 0.9f)
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        start = when (state.template) {
                                            PdfTemplate.CORNELL -> 32.dp
                                            PdfTemplate.LINED, PdfTemplate.LEGAL_PLEADING -> 18.dp
                                            else -> 4.dp
                                        },
                                        end = if (state.template == PdfTemplate.LEGAL_PLEADING) 10.dp else 4.dp,
                                        top = 2.dp
                                    ),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (state.title.isNotBlank()) {
                                    Text(
                                        text = state.title,
                                        style = SaWLimTextStyles.CardTitle.copy(fontSize = 8.5.sp, color = Color(0xFF111118)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (state.subtitle.isNotBlank()) {
                                    Text(
                                        text = state.subtitle,
                                        style = SaWLimTextStyles.Caption.copy(fontSize = 6.sp, color = Color(0xFF5A6072)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if ((state.template == PdfTemplate.DOCUMENT || state.template == PdfTemplate.LEGAL_PLEADING) &&
                                    (state.title.isNotBlank() || state.subtitle.isNotBlank())
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(
                                                if (state.template == PdfTemplate.LEGAL_PLEADING) Color(0xFF4B5569)
                                                else SaWLimColors.GradientEnd
                                            )
                                    )
                                }
                                if (state.bodyText.isNotBlank()) {
                                    Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(2.dp))) {
                                        MarkdownRichText(
                                            source = state.bodyText,
                                            color = Color(0xFF181822),
                                            fontSize = 6.2.sp,
                                            lineHeight = 8.sp,
                                            accentColor = Color(0xFF4B5569),
                                            dividerColor = Color(0xFFCBD2E1),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Page Setup & Legal Document Presets Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 8.dp)
                            .border(1.dp, SaWLimColors.Divider, cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(stringResource(R.string.pdf_maker_presets), style = SaWLimTextStyles.CardTitle)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LegalTemplates.draftPresets.forEach { preset ->
                                SaWLimFilterChip(
                                    label = stringResource(preset.labelRes),
                                    selected = state.selectedPresetId == preset.id,
                                    onClick = { onApplyPreset(preset) },
                                    modifier = Modifier.testTag("maker_preset_${preset.id}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.fileName,
                            onValueChange = onFileNameChange,
                            singleLine = true,
                            label = { Text(stringResource(R.string.pdf_maker_file_name)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("maker_filename_input")
                        )

                        Text(stringResource(R.string.pdf_maker_template), style = SaWLimTextStyles.CardTitle)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                PdfTemplate.DOCUMENT to R.string.template_document,
                                PdfTemplate.LEGAL_PLEADING to R.string.template_legal_pleading,
                                PdfTemplate.BLANK to R.string.template_blank,
                                PdfTemplate.LINED to R.string.template_lined,
                                PdfTemplate.GRID to R.string.template_grid,
                                PdfTemplate.CORNELL to R.string.template_cornell
                            ).forEach { (tmpl, labelRes) ->
                                SaWLimFilterChip(
                                    label = stringResource(labelRes),
                                    selected = state.template == tmpl,
                                    onClick = { onSelectTemplate(tmpl) },
                                    modifier = Modifier.testTag("maker_template_${tmpl.name.lowercase()}")
                                )
                            }
                        }

                        Text(stringResource(R.string.pdf_maker_page_size), style = SaWLimTextStyles.CardTitle)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                PdfPageSizePreset.A4 to R.string.page_size_a4,
                                PdfPageSizePreset.LETTER to R.string.page_size_letter,
                                PdfPageSizePreset.LEGAL to R.string.page_size_legal
                            ).forEach { (size, labelRes) ->
                                SaWLimFilterChip(
                                    label = stringResource(labelRes),
                                    selected = state.pageSize == size,
                                    onClick = { onSelectPageSize(size) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.pdf_maker_orientation), style = SaWLimTextStyles.CardTitle)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SaWLimFilterChip(
                                        label = stringResource(R.string.orientation_portrait),
                                        selected = state.orientation == PdfOrientation.PORTRAIT,
                                        onClick = { onSelectOrientation(PdfOrientation.PORTRAIT) }
                                    )
                                    SaWLimFilterChip(
                                        label = stringResource(R.string.orientation_landscape),
                                        selected = state.orientation == PdfOrientation.LANDSCAPE,
                                        onClick = { onSelectOrientation(PdfOrientation.LANDSCAPE) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.pdf_maker_pages), style = SaWLimTextStyles.CardTitle)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { onAdjustPageCount(-1) },
                                    enabled = state.pageCount > 1,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(SaWLimColors.SearchFill)
                                        .testTag("maker_pages_decrease")
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.cd_decrease_pages))
                                }
                                Text(
                                    text = state.pageCount.toString(),
                                    style = SaWLimTextStyles.SectionTitle,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(
                                    onClick = { onAdjustPageCount(1) },
                                    enabled = state.pageCount < 20,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(SaWLimColors.SearchFill)
                                        .testTag("maker_pages_increase")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_increase_pages))
                                }
                            }
                        }
                    }

                    // Document Content, Markdown Toolbar & Images Card
                    var bodyTfv by remember {
                        mutableStateOf(TextFieldValue(state.bodyText, TextRange(state.bodyText.length)))
                    }
                    LaunchedEffect(state.bodyText) {
                        if (bodyTfv.text != state.bodyText) {
                            bodyTfv = TextFieldValue(state.bodyText, TextRange(state.bodyText.length))
                        }
                    }
                    var showMakerClauses by remember { mutableStateOf(false) }

                    fun wrapBodySelection(prefix: String, suffix: String) {
                        val t = bodyTfv.text
                        val start = bodyTfv.selection.min.coerceIn(0, t.length)
                        val end = bodyTfv.selection.max.coerceIn(start, t.length)
                        val sel = t.substring(start, end)
                        val inserted = if (sel.isNotEmpty()) "$prefix$sel$suffix" else "$prefix$suffix"
                        val updated = t.substring(0, start) + inserted + t.substring(end)
                        val cursor = if (sel.isNotEmpty()) start + inserted.length else start + prefix.length
                        bodyTfv = TextFieldValue(updated, TextRange(cursor.coerceIn(0, updated.length)))
                        onBodyChange(updated)
                    }

                    fun insertBodyPrefix(prefix: String) {
                        val t = bodyTfv.text
                        val pos = bodyTfv.selection.start.coerceIn(0, t.length)
                        val needsNewline = pos > 0 && t[pos - 1] != '\n'
                        val ins = if (needsNewline) "\n$prefix" else prefix
                        val updated = t.substring(0, pos) + ins + t.substring(pos)
                        val nextPos = (pos + ins.length).coerceIn(0, updated.length)
                        bodyTfv = TextFieldValue(updated, TextRange(nextPos))
                        onBodyChange(updated)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 8.dp)
                            .border(1.dp, SaWLimColors.Divider, cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(stringResource(R.string.pdf_maker_content_section), style = SaWLimTextStyles.CardTitle)
                        OutlinedTextField(
                            value = state.title,
                            onValueChange = onTitleChange,
                            singleLine = true,
                            label = { Text(stringResource(R.string.pdf_maker_doc_title)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("maker_title_input")
                        )
                        OutlinedTextField(
                            value = state.subtitle,
                            onValueChange = onSubtitleChange,
                            singleLine = true,
                            label = { Text(stringResource(R.string.pdf_maker_doc_subtitle)) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Markdown & Legal Clause Formatting Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "B" to { wrapBodySelection("**", "**") },
                                "I" to { wrapBodySelection("*", "*") },
                                "U" to { wrapBodySelection("__", "__") },
                                "S" to { wrapBodySelection("~~", "~~") },
                                "`Code`" to { wrapBodySelection("`", "`") },
                                "H1" to { insertBodyPrefix("# ") },
                                "H2" to { insertBodyPrefix("## ") },
                                "• List" to { insertBodyPrefix("- ") },
                                "1. List" to { insertBodyPrefix("1. ") },
                                "> Quote" to { insertBodyPrefix("> ") },
                                "Rule" to { insertBodyPrefix("---\n") }
                            ).forEach { (label, action) ->
                                Box(
                                    modifier = Modifier
                                        .tactileRaised(cornerRadius = 8.dp, elevation = 2.dp)
                                        .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(8.dp))
                                        .clickable(onClick = action)
                                        .padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold),
                                        color = SaWLimColors.TextPrimary
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .tactileRaised(
                                        cornerRadius = 8.dp,
                                        pressed = showMakerClauses,
                                        elevation = 2.dp,
                                        backgroundColor = if (showMakerClauses) SaWLimColors.PromoBannerStart else SaWLimColors.Surface
                                    )
                                    .border(
                                        1.dp,
                                        if (showMakerClauses) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { showMakerClauses = !showMakerClauses }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "§ Clauses",
                                    style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold),
                                    color = SaWLimColors.GradientEnd
                                )
                            }
                        }

                        if (showMakerClauses) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LegalTemplates.clauseSnippets.forEach { snippet ->
                                    Box(
                                        modifier = Modifier
                                            .tactileInset(cornerRadius = 9.dp, depth = 3.dp)
                                            .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(9.dp))
                                            .clickable {
                                                insertBodyPrefix(snippet.markdown + "\n")
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(snippet.labelRes),
                                            style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                                            color = SaWLimColors.TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = bodyTfv,
                            onValueChange = {
                                bodyTfv = it
                                onBodyChange(it.text)
                            },
                            label = { Text(stringResource(R.string.pdf_maker_body_hint)) },
                            minLines = 5,
                            maxLines = 12,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 136.dp)
                                .testTag("maker_body_input")
                        )

                        Text(
                            text = stringResource(R.string.markdown_hint_caption),
                            style = SaWLimTextStyles.Caption.copy(fontSize = 11.sp),
                            color = SaWLimColors.TextTertiary
                        )

                        OutlinedButton(
                            onClick = onPickImages,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("maker_add_images_button"),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (state.attachedImages.isEmpty()) {
                                    stringResource(R.string.pdf_maker_add_images)
                                } else {
                                    stringResource(R.string.pdf_maker_images_count, state.attachedImages.size)
                                }
                            )
                        }

                        if (state.attachedImages.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.attachedImages.forEach { img ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SaWLimColors.Background)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = img.label,
                                            style = SaWLimTextStyles.Caption,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { onRemoveImage(img.uri) },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.action_remove),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                // Bottom action row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GradientButton(
                        text = stringResource(R.string.pdf_maker_create_open),
                        onClick = onCreateAndOpen,
                        enabled = state.fileName.isNotBlank() && !state.isCreating,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "maker_create_open_button"
                    )
                    OutlinedButton(
                        onClick = onCreateAndEdit,
                        enabled = state.fileName.isNotBlank() && !state.isCreating,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("maker_create_edit_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.pdf_maker_create_edit))
                    }
                }
            }

            if (state.isCreating) {
                ProgressOverlay(
                    progress = null,
                    label = stringResource(R.string.tool_processing),
                    onCancel = onCancelCreate
                )
            }
        }
    }
}

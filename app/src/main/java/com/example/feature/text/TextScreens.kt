package com.example.feature.text

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.repository.FileRepository
import com.example.data.saf.UriResolver
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.pdf.OfficeAndTextProcessor
import com.example.pdf.ShareHelper
import com.example.ui.components.AuroraBackground
import com.example.ui.components.CircleIconButton
import com.example.ui.components.FileInfoDialog
import com.example.ui.components.GradientButton
import com.example.ui.components.KebabMenuItem
import com.example.ui.components.PageCounterPill
import com.example.ui.components.PdfIconTile
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SaWLimKebabMenu
import com.example.ui.components.TextDocsIllustration
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import com.example.ui.components.MarkdownRichText
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileRaised
import com.example.util.Formatters
import com.example.util.MarkdownEngine
import com.example.util.safeDecodeUri
import com.example.util.safeLaunch
import com.example.util.safeStartActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Composable
fun TextFilesRoute(
    onBack: () -> Unit,
    onPickedFile: (Uri) -> Unit,
    onNavigateToMoreTools: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickedFile(uri)
        }
    }

    val launchSafe: (Array<String>) -> Unit = { mimes ->
        picker.safeLaunch(mimes) {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
        }
    }

    TextFilesScreen(
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onMoreTools = onNavigateToMoreTools,
        onSelectDocx = { launchSafe(arrayOf(DocType.Docx.mimeType)) },
        onSelectTxt = { launchSafe(arrayOf("text/plain")) },
        onSelectXlsx = { launchSafe(arrayOf(DocType.Xlsx.mimeType)) },
        onSelectPptx = { launchSafe(arrayOf(DocType.Pptx.mimeType)) },
        onSelectOther = {
            launchSafe(
                arrayOf(
                    "application/pdf",
                    "application/x-pdf",
                    "application/epub+zip",
                    "text/plain",
                    "*/*"
                )
            )
        },
        onOpenFile = {
            launchSafe(
                arrayOf(
                    DocType.Pdf.mimeType,
                    "application/x-pdf",
                    DocType.Txt.mimeType,
                    DocType.Docx.mimeType,
                    DocType.Xlsx.mimeType,
                    DocType.Pptx.mimeType
                )
            )
        }
    )
}

@Composable
fun TextFilesScreen(
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onMoreTools: () -> Unit,
    onSelectDocx: () -> Unit,
    onSelectTxt: () -> Unit,
    onSelectXlsx: () -> Unit,
    onSelectPptx: () -> Unit,
    onSelectOther: () -> Unit,
    onOpenFile: () -> Unit
) {
    var kebabExpanded by remember { mutableStateOf(false) }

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
            AuroraBackground(heightFraction = 0.36f)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SaWLimDimens.TopBarHeight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onBack
                    )
                    Text(
                        text = stringResource(R.string.text_docs_title),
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
                                KebabMenuItem(stringResource(R.string.more_tools_title), Icons.Outlined.FolderOpen, onMoreTools)
                            ),
                            onDismiss = { kebabExpanded = false }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextDocsIllustration()
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.text_docs_hero_title),
                    style = SaWLimTextStyles.HeroTitle
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.text_docs_hero_body),
                    style = SaWLimTextStyles.Body
                )

                Spacer(Modifier.height(22.dp))

                val cardShape = RoundedCornerShape(SaWLimDimens.TypeListCardRadius)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(6.dp, cardShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                        .clip(cardShape)
                        .background(SaWLimColors.Surface)
                ) {
                    val items = listOf(
                        Triple(DocType.Docx, R.string.type_docx to R.string.type_docx_ext, onSelectDocx),
                        Triple(DocType.Txt, R.string.type_txt to R.string.type_txt_ext, onSelectTxt),
                        Triple(DocType.Xlsx, R.string.type_xlsx to R.string.type_xlsx_ext, onSelectXlsx),
                        Triple(DocType.Pptx, R.string.type_pptx to R.string.type_pptx_ext, onSelectPptx),
                        Triple(DocType.Other, R.string.type_other to R.string.type_other_ext, onSelectOther)
                    )
                    items.forEachIndexed { idx, (type, stringsPair, click) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 64.dp)
                                .clickable(onClick = click)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PdfIconTile(size = SaWLimDimens.TypeListIconSize, variant = type)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(stringsPair.first),
                                    style = SaWLimTextStyles.CardTitle
                                )
                                Text(
                                    text = stringResource(stringsPair.second),
                                    style = SaWLimTextStyles.Caption
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = SaWLimColors.TextTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (idx < items.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                thickness = 1.dp,
                                color = SaWLimColors.Divider
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                GradientButton(
                    text = stringResource(R.string.action_open_file),
                    onClick = onOpenFile,
                    leadingIcon = Icons.Outlined.FolderOpen,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

data class TextViewerUiState(
    val file: FileItem? = null,
    val pages: List<List<String>> = emptyList(),
    val fullText: String = "",
    val editableText: String = "",
    val currentPage: Int = 0,
    val isLoading: Boolean = true,
    val isEditing: Boolean = false,
    val canWriteInPlace: Boolean = false,
    val usedFallbackEncoding: Boolean = false,
    val isBasicDocxView: Boolean = false,
    val isPptxView: Boolean = false,
    val isSortedLines: Boolean = false,
    val error: Boolean = false
)

class TextViewerViewModel(
    encodedUri: String,
    private val isDocx: Boolean,
    private val isPptx: Boolean,
    private val fileRepository: FileRepository,
    private val uriResolver: UriResolver,
    private val processor: OfficeAndTextProcessor,
    private val shareHelper: ShareHelper
) : ViewModel() {

    var uriString: String = safeDecodeUri(encodedUri)
        private set
    private var originalLines: List<String> = emptyList()

    private val _uiState = MutableStateFlow(TextViewerUiState())
    val uiState: StateFlow<TextViewerUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = false) }
            val file = fileRepository.getByUri(uriString)
            fileRepository.markOpened(uriString)
            val resolvedPptx = isPptx || file?.type == DocType.Pptx
            val resolvedDocx = isDocx || file?.type == DocType.Docx
            val result = when {
                resolvedPptx -> processor.readPptxAsText(uriString)
                resolvedDocx -> processor.readDocxAsText(uriString)
                else -> processor.readTextFile(uriString)
            }
            val writable = !resolvedPptx && !resolvedDocx && uriResolver.hasWritePermission(uriString)
            result.onSuccess { read ->
                originalLines = read.fullText.split("\n")
                _uiState.update {
                    it.copy(
                        file = file,
                        pages = read.pages,
                        fullText = read.fullText,
                        editableText = read.fullText,
                        currentPage = 0,
                        isLoading = false,
                        canWriteInPlace = writable,
                        usedFallbackEncoding = read.usedFallbackEncoding,
                        isBasicDocxView = resolvedDocx,
                        isPptxView = resolvedPptx
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(file = file, isLoading = false, error = true) }
            }
        }
    }

    fun toggleLineSort() {
        val nextSort = !_uiState.value.isSortedLines
        val lines = if (nextSort) originalLines.sorted() else originalLines
        val pages = if (lines.isEmpty()) listOf(listOf("")) else lines.chunked(2000)
        _uiState.update {
            it.copy(
                pages = pages,
                currentPage = 0,
                isSortedLines = nextSort
            )
        }
    }

    fun prevPage() {
        _uiState.update { it.copy(currentPage = (it.currentPage - 1).coerceAtLeast(0)) }
    }

    fun nextPage() {
        _uiState.update {
            val maxIdx = (it.pages.size - 1).coerceAtLeast(0)
            it.copy(currentPage = (it.currentPage + 1).coerceAtMost(maxIdx))
        }
    }

    fun enterEditMode() {
        _uiState.update { it.copy(isEditing = true, editableText = it.fullText) }
    }

    fun onEditTextChange(value: String) {
        _uiState.update { it.copy(editableText = value) }
    }

    fun discardEdit() {
        _uiState.update { it.copy(isEditing = false, editableText = it.fullText) }
    }

    fun saveInPlace(onDone: (Boolean) -> Unit) {
        saveToUri(Uri.parse(uriString), importSavedCopy = false, onDone = onDone)
    }

    fun saveToUri(targetUri: Uri, importSavedCopy: Boolean = true, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val content = _uiState.value.editableText
            processor.saveTextToUri(targetUri.toString(), content)
                .onSuccess { size ->
                    if (targetUri.toString() == uriString) {
                        fileRepository.updateFileStats(uriString, size)
                    } else if (importSavedCopy) {
                        fileRepository.importUri(targetUri, markOpened = false)
                    }
                    originalLines = content.split("\n")
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            fullText = content,
                            pages = originalLines.chunked(2000)
                        )
                    }
                    onDone(true)
                }
                .onFailure { onDone(false) }
        }
    }

    fun renameFile(newName: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = fileRepository.renameFile(uriString, newName)
            uriString = res.finalUri
            _uiState.update { it.copy(file = fileRepository.getByUri(res.finalUri)) }
            onResult(res.renamedOnDevice)
        }
    }

    suspend fun buildShareIntent() = shareHelper.buildShareIntent(
        uriString = uriString,
        fileName = _uiState.value.file?.name ?: "Notes.txt",
        mimeType = _uiState.value.file?.mimeType ?: DocType.Txt.mimeType
    )

    class Factory(
        private val container: AppContainer,
        private val encodedUri: String,
        private val isDocx: Boolean,
        private val isPptx: Boolean = false
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TextViewerViewModel(
                encodedUri = encodedUri,
                isDocx = isDocx,
                isPptx = isPptx,
                fileRepository = container.fileRepository,
                uriResolver = container.uriResolver,
                processor = container.officeAndTextProcessor,
                shareHelper = container.shareHelper
            ) as T
        }
    }
}

@Composable
fun TextViewerRoute(
    viewModel: TextViewerViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showSaveChoiceDialog by remember { mutableStateOf(false) }

    val saveAsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { destUri ->
        if (destUri != null) {
            viewModel.saveToUri(destUri) { ok ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(if (ok) R.string.saved_snackbar else R.string.error_unknown)
                    )
                }
            }
        }
    }

    TextViewerScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onSortClick = viewModel::toggleLineSort,
        onPrevPage = viewModel::prevPage,
        onNextPage = viewModel::nextPage,
        onEditClick = viewModel::enterEditMode,
        onEditChange = viewModel::onEditTextChange,
        onDiscardEdit = viewModel::discardEdit,
        onSaveEdit = {
            if (state.canWriteInPlace) {
                showSaveChoiceDialog = true
            } else {
                saveAsLauncher.safeLaunch(state.file?.name ?: "Notes.txt") {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
                }
            }
        },
        onSelectAllCopy = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("text", state.fullText))
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.text_copied)) }
        },
        onShareClick = {
            scope.launch {
                val intent = viewModel.buildShareIntent()
                if (intent != null) {
                    safeStartActivity(context, intent) {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app)) }
                    }
                } else {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                }
            }
        },
        onMoreClick = { showMoreMenu = true },
        moreExpanded = showMoreMenu,
        onDismissMore = { showMoreMenu = false },
        onSaveAsCopyClick = {
            saveAsLauncher.safeLaunch(state.file?.name ?: "Notes.txt") {
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
            }
        },
        onRenameClick = { showRenameDialog = true },
        onInfoClick = { showInfoDialog = true }
    )

    if (showSaveChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showSaveChoiceDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.action_save), style = SaWLimTextStyles.SectionTitle) },
            text = { Text(state.file?.name ?: "Notes.txt", style = SaWLimTextStyles.Body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSaveChoiceDialog = false
                        viewModel.saveInPlace { ok ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(if (ok) R.string.saved_snackbar else R.string.error_unknown)
                                )
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.text_save_inplace), style = SaWLimTextStyles.ActionLink)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveChoiceDialog = false
                        saveAsLauncher.safeLaunch(state.file?.name ?: "Notes.txt") {
                            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
                        }
                    }
                ) {
                    Text(stringResource(R.string.text_save_as_copy), style = SaWLimTextStyles.Body)
                }
            }
        )
    }

    if (showRenameDialog) {
        state.file?.let { file ->
            RenameFileDialog(
                initialName = file.name,
                onConfirm = { newName ->
                    showRenameDialog = false
                    viewModel.renameFile(newName) { renamedOnDevice ->
                        if (!renamedOnDevice) {
                            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.rename_not_supported)) }
                        }
                    }
                },
                onDismiss = { showRenameDialog = false }
            )
        }
    }

    if (showInfoDialog) {
        state.file?.let { file ->
            FileInfoDialog(file = file, onDismiss = { showInfoDialog = false })
        }
    }
}

@Composable
fun TextViewerScreen(
    state: TextViewerUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSortClick: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onEditClick: () -> Unit,
    onEditChange: (String) -> Unit,
    onDiscardEdit: () -> Unit,
    onSaveEdit: () -> Unit,
    onSelectAllCopy: () -> Unit,
    onShareClick: () -> Unit,
    onMoreClick: () -> Unit,
    moreExpanded: Boolean,
    onDismissMore: () -> Unit,
    onSaveAsCopyClick: () -> Unit,
    onRenameClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    val context = LocalContext.current
    val sizeText = Formatters.formatFileSize(context, state.file?.sizeBytes ?: 0L)
    val totalPages = state.pages.size.coerceAtLeast(1)
    val pageText = state.pages.getOrNull(state.currentPage)?.joinToString("\n").orEmpty()
    val readOnlyOffice = state.isBasicDocxView || state.isPptxView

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
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SaWLimDimens.TopBarHeight)
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.isEditing) {
                        TextButton(onClick = onDiscardEdit) {
                            Text(stringResource(R.string.text_action_discard), style = SaWLimTextStyles.Body)
                        }
                    } else {
                        CircleIconButton(
                            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.cd_back),
                            onClick = onBack
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.file?.name ?: "Notes.txt",
                            style = SaWLimTextStyles.CardTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(text = sizeText, style = SaWLimTextStyles.Caption)
                    }

                    if (state.isEditing) {
                        TextButton(onClick = onSaveEdit) {
                            Text(stringResource(R.string.action_save), style = SaWLimTextStyles.ActionLink)
                        }
                    } else {
                        CircleIconButton(
                            icon = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = stringResource(R.string.cd_sort),
                            onClick = onSortClick
                        )
                        Spacer(Modifier.width(4.dp))
                        Box {
                            CircleIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more),
                                onClick = onMoreClick
                            )
                            val menuItems = buildList {
                                if (!readOnlyOffice && !state.error) {
                                    add(KebabMenuItem(stringResource(R.string.text_save_as_copy), Icons.Outlined.Save, onSaveAsCopyClick))
                                }
                                add(KebabMenuItem(stringResource(R.string.menu_rename), Icons.Outlined.Edit, onRenameClick))
                                add(KebabMenuItem(stringResource(R.string.menu_file_info), Icons.Outlined.Info, onInfoClick))
                            }
                            SaWLimKebabMenu(
                                expanded = moreExpanded,
                                items = menuItems,
                                onDismiss = onDismissMore
                            )
                        }
                    }
                }

                // Banners
                if (state.isPptxView) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SaWLimColors.SearchFill)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.pptx_basic_banner),
                            style = SaWLimTextStyles.Caption
                        )
                    }
                } else if (state.isBasicDocxView) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SaWLimColors.SearchFill)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.docx_basic_banner),
                            style = SaWLimTextStyles.Caption
                        )
                    }
                } else if (state.usedFallbackEncoding) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SaWLimColors.SearchFill)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.encoding_fallback_banner),
                            style = SaWLimTextStyles.Caption
                        )
                    }
                }

                // Content Card
                var renderMarkdown by remember(state.file?.uri, pageText) {
                    mutableStateOf(
                        state.file?.name?.endsWith(".md", ignoreCase = true) == true ||
                            MarkdownEngine.hasMarkdownSyntax(pageText)
                    )
                }
                val cardShape = RoundedCornerShape(SaWLimDimens.CardRadius)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding, vertical = 10.dp)
                        .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 8.dp)
                        .border(1.dp, SaWLimColors.Divider, cardShape)
                        .padding(20.dp)
                ) {
                    if (!state.isEditing && !state.isLoading && !state.error) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Box(
                                modifier = Modifier
                                    .tactileRaised(
                                        cornerRadius = 10.dp,
                                        pressed = renderMarkdown,
                                        elevation = 3.dp,
                                        backgroundColor = if (renderMarkdown) SaWLimColors.PromoBannerStart else SaWLimColors.Background
                                    )
                                    .border(
                                        1.dp,
                                        if (renderMarkdown) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { renderMarkdown = !renderMarkdown }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = stringResource(if (renderMarkdown) R.string.markdown_raw_toggle else R.string.markdown_preview_toggle),
                                    style = SaWLimTextStyles.Caption.copy(
                                        color = if (renderMarkdown) SaWLimColors.GradientEnd else SaWLimColors.TextSecondary,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when {
                            state.isLoading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = SaWLimColors.GradientEnd, modifier = Modifier.size(32.dp))
                                }
                            }
                            state.error -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.error_corrupted_title), style = SaWLimTextStyles.Body)
                                }
                            }
                            state.isEditing -> {
                                BasicTextField(
                                    value = state.editableText,
                                    onValueChange = onEditChange,
                                    textStyle = SaWLimTextStyles.MonoBody,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                            else -> {
                                SelectionContainer {
                                    if (renderMarkdown) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState())
                                        ) {
                                            MarkdownRichText(
                                                source = pageText,
                                                color = SaWLimColors.TextPrimary,
                                                fontSize = 14.5.sp,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = pageText,
                                            style = SaWLimTextStyles.MonoBody,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(rememberScrollState())
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Status / Pager pill
                if (state.isEditing) {
                    val lineCount = remember(state.editableText) {
                        if (state.editableText.isEmpty()) 0 else state.editableText.count { it == '\n' } + 1
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 12.dp)
                            .shadow(4.dp, RoundedCornerShape(50))
                            .clip(RoundedCornerShape(50))
                            .background(SaWLimColors.Surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.text_edit_lines_chars, lineCount, state.editableText.length),
                            style = SaWLimTextStyles.Caption
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 12.dp)
                            .shadow(4.dp, RoundedCornerShape(50))
                            .clip(RoundedCornerShape(50))
                            .background(SaWLimColors.Surface)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = onPrevPage,
                            enabled = state.currentPage > 0,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_prev_page),
                                tint = if (state.currentPage > 0) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary
                            )
                        }
                        PageCounterPill(current = state.currentPage + 1, total = totalPages)
                        IconButton(
                            onClick = onNextPage,
                            enabled = state.currentPage < totalPages - 1,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_page),
                                tint = if (state.currentPage < totalPages - 1) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary
                            )
                        }
                    }
                }

                // Bottom Toolbar
                val toolbarShape = RoundedCornerShape(SaWLimDimens.CardRadius)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
                        .padding(bottom = 16.dp)
                        .height(72.dp)
                        .shadow(8.dp, toolbarShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                        .clip(toolbarShape)
                        .background(SaWLimColors.Surface)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextToolbarItem(
                        icon = Icons.Outlined.Edit,
                        label = stringResource(R.string.text_action_edit),
                        enabled = !readOnlyOffice && !state.error,
                        onClick = onEditClick
                    )
                    TextToolbarItem(
                        icon = Icons.Outlined.SelectAll,
                        label = stringResource(R.string.text_action_select),
                        enabled = !state.error,
                        onClick = onSelectAllCopy
                    )
                    TextToolbarItem(
                        icon = Icons.Outlined.Share,
                        label = stringResource(R.string.viewer_share),
                        enabled = !state.error,
                        onClick = onShareClick
                    )
                    TextToolbarItem(
                        icon = Icons.Rounded.MoreHoriz,
                        label = stringResource(R.string.viewer_more),
                        enabled = true,
                        onClick = onMoreClick
                    )
                }
            }
        }
    }
}

@Composable
private fun TextToolbarItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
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
        Text(text = label, style = SaWLimTextStyles.ToolbarLabel, maxLines = 1)
    }
}

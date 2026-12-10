package com.example.feature.viewer

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.AppContainer
import com.example.R
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.FileRepository
import com.example.domain.error.AppError
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.pdf.PdfOpenResult
import com.example.pdf.PdfPageSize
import com.example.pdf.PdfRenderEngine
import com.example.pdf.ShareHelper
import com.example.ui.components.AuroraBackground
import com.example.ui.components.CircleIconButton
import com.example.ui.components.CorruptedFileIllustration
import com.example.ui.components.FileInfoDialog
import com.example.ui.components.GradientButton
import com.example.ui.components.PageCounterPill
import com.example.ui.components.PasswordPromptDialog
import com.example.ui.components.RenameFileDialog
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.util.Formatters
import com.example.util.safeDecodeUri
import com.example.util.safeStartActivity
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ViewerContentState {
    data object Loading : ViewerContentState
    data class Ready(val pageSizes: List<PdfPageSize>) : ViewerContentState
    data object NeedsPassword : ViewerContentState
    data class Error(val error: AppError) : ViewerContentState
}

data class ViewerUiState(
    val file: FileItem? = null,
    val contentState: ViewerContentState = ViewerContentState.Loading,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val bookmarkedPages: Set<Int> = emptySet(),
    val rotationDegrees: Int = 0,
    val zoomScale: Float = 1f,
    val showZoomControls: Boolean = false,
    val passwordAttemptsLeft: Int? = null,
    val passwordLockedSeconds: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class ViewerViewModel(
    encodedUri: String,
    initialPage: Int,
    private val savedStateHandle: SavedStateHandle,
    private val fileRepository: FileRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val renderEngine: PdfRenderEngine,
    private val shareHelper: ShareHelper
) : ViewModel() {

    private val _uriString = MutableStateFlow(safeDecodeUri(encodedUri))
    val uriString: String get() = _uriString.value

    private val _uiState = MutableStateFlow(
        ViewerUiState(
            currentPage = savedStateHandle.get<Int>(KEY_PAGE) ?: initialPage,
            zoomScale = savedStateHandle.get<Float>(KEY_ZOOM) ?: 1f
        )
    )
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    val renderedPages = mutableStateMapOf<Int, Bitmap>()
    private val renderedWidths = mutableMapOf<Int, Int>()
    private val inFlightWidths = mutableMapOf<Int, Int>()
    private var failedPasswordAttempts = 0

    init {
        viewModelScope.launch {
            fileRepository.markOpened(uriString)
            _uriString.flatMapLatest { uri -> fileRepository.observeByUri(uri) }.collect { file ->
                _uiState.update { it.copy(file = file) }
            }
        }
        viewModelScope.launch {
            _uriString.flatMapLatest { uri -> bookmarkRepository.observeBookmarkedPages(uri) }.collect { pages ->
                _uiState.update { it.copy(bookmarkedPages = pages) }
            }
        }
        openPdf(null)
    }

    fun openPdf(password: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(contentState = ViewerContentState.Loading) }
            renderedPages.clear()
            renderedWidths.clear()
            inFlightWidths.clear()
            when (val res = renderEngine.open(uriString, password)) {
                is PdfOpenResult.Opened -> {
                    failedPasswordAttempts = 0
                    fileRepository.updatePageCount(uriString, res.pageCount)
                    val clampedPage = _uiState.value.currentPage.coerceIn(0, (res.pageCount - 1).coerceAtLeast(0))
                    savedStateHandle[KEY_PAGE] = clampedPage
                    _uiState.update {
                        it.copy(
                            contentState = ViewerContentState.Ready(res.pageSizes),
                            totalPages = res.pageCount,
                            currentPage = clampedPage,
                            passwordAttemptsLeft = null
                        )
                    }
                }
                is PdfOpenResult.Failed -> {
                    when (val err = res.error) {
                        is AppError.PasswordRequired -> {
                            _uiState.update {
                                it.copy(
                                    contentState = ViewerContentState.NeedsPassword,
                                    passwordAttemptsLeft = null
                                )
                            }
                        }
                        is AppError.WrongPassword -> {
                            failedPasswordAttempts++
                            val left = (5 - failedPasswordAttempts).coerceAtLeast(0)
                            if (left == 0) {
                                startPasswordLockout()
                            } else {
                                _uiState.update {
                                    it.copy(
                                        contentState = ViewerContentState.NeedsPassword,
                                        passwordAttemptsLeft = left
                                    )
                                }
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(contentState = ViewerContentState.Error(err))
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshAfterExternalEdit() {
        openPdf(null)
    }

    private fun startPasswordLockout() {
        viewModelScope.launch {
            for (sec in 30 downTo 1) {
                _uiState.update {
                    it.copy(
                        contentState = ViewerContentState.NeedsPassword,
                        passwordLockedSeconds = sec,
                        passwordAttemptsLeft = null
                    )
                }
                delay(1000L)
            }
            failedPasswordAttempts = 0
            _uiState.update { it.copy(passwordLockedSeconds = 0) }
        }
    }

    fun requestPageRender(pageIndex: Int, widthPx: Int) {
        val currentWidth = renderedWidths[pageIndex] ?: 0
        if (renderedPages.containsKey(pageIndex) && widthPx <= currentWidth + 120) return
        val inFlight = inFlightWidths[pageIndex] ?: 0
        if (widthPx <= inFlight + 60) return
        inFlightWidths[pageIndex] = widthPx
        val uri = uriString
        viewModelScope.launch {
            try {
                renderEngine.renderPage(uri, pageIndex, widthPx).onSuccess { bmp ->
                    if (uri == uriString && widthPx >= (renderedWidths[pageIndex] ?: 0)) {
                        renderedWidths[pageIndex] = widthPx
                        renderedPages[pageIndex] = bmp
                        val centerPage = _uiState.value.currentPage
                        val staleKeys = renderedPages.keys.filter { abs(it - centerPage) > 6 && abs(it - pageIndex) > 6 }
                        staleKeys.forEach { key ->
                            renderedPages.remove(key)
                            renderedWidths.remove(key)
                        }
                    }
                }
            } finally {
                if (inFlightWidths[pageIndex] == widthPx) {
                    inFlightWidths.remove(pageIndex)
                }
            }
        }
    }

    fun onPageChanged(pageIndex: Int) {
        savedStateHandle[KEY_PAGE] = pageIndex
        _uiState.update { it.copy(currentPage = pageIndex) }
    }

    fun rotateView() {
        _uiState.update {
            it.copy(rotationDegrees = Formatters.normalizeRotation(it.rotationDegrees, 90))
        }
    }

    fun toggleZoomControls() {
        _uiState.update { it.copy(showZoomControls = !it.showZoomControls) }
    }

    fun hideZoomControls() {
        _uiState.update { it.copy(showZoomControls = false) }
    }

    fun setZoom(scale: Float) {
        val clamped = scale.coerceIn(1f, 4f)
        savedStateHandle[KEY_ZOOM] = clamped
        _uiState.update { it.copy(zoomScale = clamped) }
    }

    fun resetZoom() {
        setZoom(1f)
        _uiState.update { it.copy(showZoomControls = false) }
    }

    fun toggleBookmark(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val added = bookmarkRepository.toggleBookmark(uriString, _uiState.value.currentPage)
            onResult(added)
        }
    }

    fun toggleFavorite() {
        viewModelScope.launch { fileRepository.toggleFavorite(uriString) }
    }

    fun renameFile(newName: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = fileRepository.renameFile(uriString, newName)
            _uriString.value = res.finalUri
            onResult(res.renamedOnDevice)
        }
    }

    fun removeFromList(onRemoved: () -> Unit) {
        viewModelScope.launch {
            fileRepository.removeFromList(uriString)
            onRemoved()
        }
    }

    suspend fun buildShareIntent() = shareHelper.buildShareIntent(
        uriString = uriString,
        fileName = _uiState.value.file?.name ?: "Document.pdf",
        mimeType = _uiState.value.file?.mimeType ?: DocType.Pdf.mimeType
    )

    override fun onCleared() {
        super.onCleared()
        renderedPages.clear()
        renderedWidths.clear()
        inFlightWidths.clear()
        renderEngine.close()
    }

    class Factory(
        private val container: AppContainer,
        private val encodedUri: String,
        private val initialPage: Int
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            return ViewerViewModel(
                encodedUri = encodedUri,
                initialPage = initialPage,
                savedStateHandle = extras.createSavedStateHandle(),
                fileRepository = container.fileRepository,
                bookmarkRepository = container.bookmarkRepository,
                renderEngine = container.createRenderEngine(),
                shareHelper = container.shareHelper
            ) as T
        }
    }

    companion object {
        private const val KEY_PAGE = "viewer_page"
        private const val KEY_ZOOM = "viewer_zoom"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerRoute(
    viewModel: ViewerViewModel,
    onBack: () -> Unit,
    onOpenEdit: (String) -> Unit,
    onOpenAnnotate: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var pendingRefreshFromSubEditor by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingRefreshFromSubEditor) {
                pendingRefreshFromSubEditor = false
                viewModel.refreshAfterExternalEdit()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.showZoomControls, state.zoomScale) {
        if (state.showZoomControls) {
            delay(2000L)
            viewModel.hideZoomControls()
        }
    }

    ViewerScreen(
        state = state,
        renderedPages = viewModel.renderedPages,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onBookmarkClick = {
            viewModel.toggleBookmark { added ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(if (added) R.string.bookmark_added else R.string.bookmark_removed)
                    )
                }
            }
        },
        onMoreTopClick = { showMoreSheet = true },
        onPageVisible = viewModel::onPageChanged,
        onRequestRender = viewModel::requestPageRender,
        onZoomChange = viewModel::setZoom,
        onRotateClick = viewModel::rotateView,
        onZoomToggleClick = viewModel::toggleZoomControls,
        onFitClick = viewModel::resetZoom,
        onShareClick = {
            scope.launch {
                val intent = viewModel.buildShareIntent()
                if (intent != null) {
                    safeStartActivity(context, intent) {
                        scope.launch {
                            snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                        }
                    }
                } else {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                }
            }
        },
        onMoreBottomClick = { showMoreSheet = true },
        onRetryOpen = { viewModel.openPdf(null) },
        onRemoveFromList = { viewModel.removeFromList(onBack) },
        onSubmitPassword = { pass -> viewModel.openPdf(pass) }
    )

    if (showMoreSheet) {
        val file = state.file
        val isReady = state.contentState is ViewerContentState.Ready
        val isBookmarked = state.bookmarkedPages.contains(state.currentPage)
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            containerColor = SaWLimColors.Surface,
            shape = RoundedCornerShape(topStart = SaWLimDimens.BottomSheetRadius, topEnd = SaWLimDimens.BottomSheetRadius)
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                if (file != null) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_rename), style = SaWLimTextStyles.CardTitle) },
                        leadingContent = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showMoreSheet = false
                            showRenameDialog = true
                        }
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                stringResource(
                                    if (file.isFavorite) R.string.menu_remove_favorite else R.string.menu_add_favorite
                                ),
                                style = SaWLimTextStyles.CardTitle
                            )
                        },
                        leadingContent = {
                            Icon(
                                if (file.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = null,
                                tint = if (file.isFavorite) SaWLimColors.Star else SaWLimColors.TextSecondary
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showMoreSheet = false
                            viewModel.toggleFavorite()
                        }
                    )
                }
                if (isReady) {
                    ListItem(
                        headlineContent = {
                            Text(
                                stringResource(
                                    if (isBookmarked) R.string.menu_remove_bookmark else R.string.menu_add_bookmark
                                ),
                                style = SaWLimTextStyles.CardTitle
                            )
                        },
                        leadingContent = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showMoreSheet = false
                            viewModel.toggleBookmark { added ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(if (added) R.string.bookmark_added else R.string.bookmark_removed)
                                    )
                                }
                            }
                        }
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_edit_pdf), style = SaWLimTextStyles.CardTitle) },
                        leadingContent = { Icon(Icons.Outlined.Edit, contentDescription = null, tint = SaWLimColors.MergeBlue) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showMoreSheet = false
                            pendingRefreshFromSubEditor = true
                            onOpenEdit(viewModel.uriString)
                        }
                    )
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_annotate), style = SaWLimTextStyles.CardTitle) },
                        leadingContent = { Icon(Icons.Outlined.Draw, contentDescription = null, tint = SaWLimColors.GradientEnd) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showMoreSheet = false
                            pendingRefreshFromSubEditor = true
                            onOpenAnnotate(viewModel.uriString)
                        }
                    )
                }
                if (file != null) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.menu_file_info), style = SaWLimTextStyles.CardTitle) },
                        leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showMoreSheet = false
                            showInfoDialog = true
                        }
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        state.file?.let { file ->
            RenameFileDialog(
                initialName = file.name,
                onConfirm = { newName ->
                    showRenameDialog = false
                    viewModel.renameFile(newName) { renamedOnDevice ->
                        if (!renamedOnDevice) {
                            scope.launch {
                                snackbarHostState.showSnackbar(context.getString(R.string.rename_not_supported))
                            }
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
fun ViewerScreen(
    state: ViewerUiState,
    renderedPages: Map<Int, Bitmap>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onBookmarkClick: () -> Unit,
    onMoreTopClick: () -> Unit,
    onPageVisible: (Int) -> Unit,
    onRequestRender: (Int, Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    onRotateClick: () -> Unit,
    onZoomToggleClick: () -> Unit,
    onFitClick: () -> Unit,
    onShareClick: () -> Unit,
    onMoreBottomClick: () -> Unit,
    onRetryOpen: () -> Unit,
    onRemoveFromList: () -> Unit,
    onSubmitPassword: (String) -> Unit
) {
    val context = LocalContext.current
    val isCurrentBookmarked = state.bookmarkedPages.contains(state.currentPage)
    val sizeText = Formatters.formatFileSize(context, state.file?.sizeBytes ?: 0L)
    val subtitleText = if (state.totalPages > 0) {
        context.getString(
            R.string.metadata_two_parts,
            sizeText,
            Formatters.formatPageCount(context, state.totalPages)
        )
    } else {
        sizeText
    }
    var showJumpDialog by remember { mutableStateOf(false) }
    var pendingJumpPage by remember { mutableStateOf<Int?>(null) }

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
                    CircleIconButton(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_back),
                        onClick = onBack,
                        modifier = Modifier.testTag("viewer_back_button")
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = state.file?.name ?: "Document.pdf",
                            style = SaWLimTextStyles.CardTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitleText,
                            style = SaWLimTextStyles.Caption,
                            maxLines = 1
                        )
                    }
                    val isReady = state.contentState is ViewerContentState.Ready
                    CircleIconButton(
                        icon = if (isCurrentBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = stringResource(
                            if (isCurrentBookmarked) R.string.cd_bookmark_remove else R.string.cd_bookmark_add
                        ),
                        tint = if (isCurrentBookmarked) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                        enabled = isReady,
                        onClick = onBookmarkClick,
                        modifier = Modifier.testTag("viewer_bookmark_button")
                    )
                    Spacer(Modifier.width(4.dp))
                    CircleIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more),
                        onClick = onMoreTopClick,
                        modifier = Modifier.testTag("viewer_more_button")
                    )
                }

                // Content Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (val content = state.contentState) {
                        is ViewerContentState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = SaWLimColors.GradientEnd,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        is ViewerContentState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CorruptedFileIllustration()
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.error_corrupted_title),
                                    style = SaWLimTextStyles.SectionTitle,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = when (content.error) {
                                        AppError.PermissionRevoked -> stringResource(R.string.error_permission_revoked)
                                        AppError.NotFound -> stringResource(R.string.error_not_found)
                                        else -> stringResource(R.string.error_corrupted_body)
                                    },
                                    style = SaWLimTextStyles.Body,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(24.dp))
                                GradientButton(
                                    text = stringResource(R.string.action_try_again),
                                    onClick = onRetryOpen,
                                    modifier = Modifier.fillMaxWidth(0.75f)
                                )
                                Spacer(Modifier.height(8.dp))
                                TextButton(onClick = onRemoveFromList) {
                                    Text(
                                        text = stringResource(R.string.action_remove_from_list),
                                        style = SaWLimTextStyles.ActionLink
                                    )
                                }
                            }
                        }

                        is ViewerContentState.NeedsPassword -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.password_required_title),
                                    style = SaWLimTextStyles.Body
                                )
                            }
                            val localizedError = state.passwordAttemptsLeft?.let { left ->
                                if (left in 1..4) stringResource(R.string.password_attempts_left, left)
                                else stringResource(R.string.password_incorrect)
                            }
                            PasswordPromptDialog(
                                errorText = localizedError,
                                lockedSecondsLeft = state.passwordLockedSeconds,
                                onSubmit = onSubmitPassword,
                                onDismiss = onBack
                            )
                        }

                        is ViewerContentState.Ready -> {
                            PdfPagesCanvas(
                                pageSizes = content.pageSizes,
                                initialPage = state.currentPage,
                                jumpToPage = pendingJumpPage,
                                onJumpConsumed = { pendingJumpPage = null },
                                zoomScale = state.zoomScale,
                                rotationDegrees = state.rotationDegrees,
                                renderedPages = renderedPages,
                                onPageVisible = onPageVisible,
                                onRequestRender = onRequestRender,
                                onZoomChange = onZoomChange
                            )

                            // Floating PageCounterPill overlapping bottom of page canvas (tap to jump to page)
                            if (state.totalPages > 0) {
                                val announceText = stringResource(
                                    R.string.page_announcement,
                                    state.currentPage + 1,
                                    state.totalPages
                                )
                                PageCounterPill(
                                    current = state.currentPage + 1,
                                    total = state.totalPages,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 12.dp)
                                        .clickable(enabled = state.totalPages > 1) {
                                            showJumpDialog = true
                                        }
                                        .semantics {
                                            contentDescription = announceText
                                            liveRegion = LiveRegionMode.Polite
                                        }
                                        .testTag("viewer_page_counter")
                                )
                            }

                            if (state.showZoomControls) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 20.dp, bottom = 56.dp)
                                        .shadow(8.dp, RoundedCornerShape(50))
                                        .clip(RoundedCornerShape(50))
                                        .background(SaWLimColors.Surface)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircleIconButton(
                                        icon = Icons.Rounded.Remove,
                                        contentDescription = stringResource(R.string.cd_zoom_out),
                                        onClick = { onZoomChange(state.zoomScale - 0.5f) },
                                        size = 38.dp
                                    )
                                    Text(
                                        text = "${(state.zoomScale * 100).toInt()}%",
                                        style = SaWLimTextStyles.Caption,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    CircleIconButton(
                                        icon = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.cd_zoom_in),
                                        onClick = { onZoomChange(state.zoomScale + 0.5f) },
                                        size = 38.dp
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Floating Toolbar
                ViewerBottomToolbar(
                    isReady = state.contentState is ViewerContentState.Ready,
                    onRotate = onRotateClick,
                    onZoom = onZoomToggleClick,
                    onFit = onFitClick,
                    onShare = onShareClick,
                    onMore = onMoreBottomClick
                )
            }
        }
    }

    if (showJumpDialog && state.totalPages > 1) {
        var pageInput by remember(state.currentPage) {
            mutableStateOf((state.currentPage + 1).toString())
        }
        var invalidInput by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.viewer_jump_to_page_title), style = SaWLimTextStyles.SectionTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { value ->
                            if (value.all { it.isDigit() }) {
                                pageInput = value
                                invalidInput = false
                            }
                        },
                        singleLine = true,
                        isError = invalidInput,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(stringResource(R.string.viewer_page_number_hint, state.totalPages)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (invalidInput) {
                        Text(
                            text = stringResource(R.string.viewer_invalid_page, state.totalPages),
                            style = SaWLimTextStyles.Caption.copy(color = SaWLimColors.PdfRed)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = pageInput.toIntOrNull()
                        if (parsed != null && parsed in 1..state.totalPages) {
                            pendingJumpPage = parsed - 1
                            showJumpDialog = false
                        } else {
                            invalidInput = true
                        }
                    }
                ) {
                    Text(stringResource(R.string.viewer_jump), style = SaWLimTextStyles.ActionLink)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PdfPagesCanvas(
    pageSizes: List<PdfPageSize>,
    initialPage: Int,
    jumpToPage: Int?,
    onJumpConsumed: () -> Unit,
    zoomScale: Float,
    rotationDegrees: Int,
    renderedPages: Map<Int, Bitmap>,
    onPageVisible: (Int) -> Unit,
    onRequestRender: (Int, Int) -> Unit,
    onZoomChange: (Float) -> Unit
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialPage.coerceIn(0, (pageSizes.size - 1).coerceAtLeast(0)))
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val firstVisible by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }
    LaunchedEffect(firstVisible) {
        onPageVisible(firstVisible)
    }
    LaunchedEffect(jumpToPage) {
        if (jumpToPage != null && jumpToPage in pageSizes.indices) {
            listState.animateScrollToItem(jumpToPage)
            onJumpConsumed()
        }
    }

    LaunchedEffect(zoomScale) {
        if (zoomScale <= 1.01f) panOffset = Offset.Zero
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding, vertical = 12.dp)
    ) {
        val density = LocalDensity.current
        val maxPanX = with(density) { (maxWidth.toPx() * (zoomScale - 1f) * 0.5f).coerceAtLeast(0f) }
        val maxPanY = with(density) { (maxHeight.toPx() * (zoomScale - 1f) * 0.5f).coerceAtLeast(0f) }

        val transformState = rememberTransformableState { zoomChange, panChange, _ ->
            val nextScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
            onZoomChange(nextScale)
            panOffset = if (nextScale > 1.01f) {
                val limitX = with(density) { (maxWidth.toPx() * (nextScale - 1f) * 0.5f).coerceAtLeast(0f) }
                val limitY = with(density) { (maxHeight.toPx() * (nextScale - 1f) * 0.5f).coerceAtLeast(0f) }
                Offset(
                    x = (panOffset.x + panChange.x).coerceIn(-limitX, limitX),
                    y = (panOffset.y + panChange.y).coerceIn(-limitY, limitY)
                )
            } else {
                Offset.Zero
            }
        }
        val targetWidthPx = with(density) { (maxWidth * zoomScale.coerceAtMost(2f)).toPx().toInt().coerceAtLeast(480) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zoomScale) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (zoomScale > 1.2f) {
                                onZoomChange(1f)
                            } else {
                                onZoomChange(2f)
                            }
                        }
                    )
                }
                .transformable(
                    state = transformState,
                    canPan = { zoomScale > 1.01f }
                )
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x.coerceIn(-maxPanX, maxPanX)
                        translationY = panOffset.y.coerceIn(-maxPanY, maxPanY)
                    },
            contentPadding = PaddingValues(bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(pageSizes.size, key = { it }) { pageIndex ->
                LaunchedEffect(pageIndex, targetWidthPx) {
                    onRequestRender(pageIndex, targetWidthPx)
                    if (pageIndex + 1 < pageSizes.size) onRequestRender(pageIndex + 1, targetWidthPx)
                    if (pageIndex - 1 >= 0) onRequestRender(pageIndex - 1, targetWidthPx)
                }

                val pageSize = pageSizes[pageIndex]
                val aspect = if (rotationDegrees % 180 == 0) {
                    pageSize.widthPx.toFloat() / pageSize.heightPx.toFloat()
                } else {
                    pageSize.heightPx.toFloat() / pageSize.widthPx.toFloat()
                }.coerceIn(0.35f, 2.5f)

                val pageShape = RoundedCornerShape(SaWLimDimens.PageCanvasRadius)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .shadow(4.dp, pageShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                        .clip(pageShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = renderedPages[pageIndex]
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.page_announcement, pageIndex + 1, pageSizes.size),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = rotationDegrees.toFloat()
                                }
                        )
                    } else {
                        CircularProgressIndicator(
                            color = SaWLimColors.GradientEnd,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ViewerBottomToolbar(
    isReady: Boolean,
    onRotate: () -> Unit,
    onZoom: () -> Unit,
    onFit: () -> Unit,
    onShare: () -> Unit,
    onMore: () -> Unit
) {
    val shape = RoundedCornerShape(SaWLimDimens.CardRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            .padding(bottom = 16.dp)
            .height(72.dp)
            .shadow(8.dp, shape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
            .clip(shape)
            .background(SaWLimColors.Surface)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarItem(Icons.AutoMirrored.Rounded.RotateRight, stringResource(R.string.viewer_rotate), enabled = isReady, onClick = onRotate)
        ToolbarItem(Icons.Rounded.Search, stringResource(R.string.viewer_zoom), enabled = isReady, onClick = onZoom)
        ToolbarItem(Icons.Rounded.FitScreen, stringResource(R.string.viewer_fit), enabled = isReady, onClick = onFit)
        ToolbarItem(Icons.Outlined.Share, stringResource(R.string.viewer_share), enabled = isReady, onClick = onShare)
        ToolbarItem(Icons.Rounded.MoreHoriz, stringResource(R.string.viewer_more), enabled = true, onClick = onMore)
    }
}

@Composable
private fun ToolbarItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = SaWLimTextStyles.ToolbarLabel.copy(
                color = if (enabled) SaWLimColors.TextPrimary else SaWLimColors.TextTertiary
            ),
            maxLines = 1
        )
    }
}

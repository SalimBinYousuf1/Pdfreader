package com.example.feature.files

import android.Manifest
import android.app.Activity
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.prefs.AppPreferences
import com.example.data.repository.FileRepository
import com.example.data.saf.UriResolver
import com.example.domain.model.FileItem
import com.example.domain.model.FilesFilter
import com.example.domain.model.SortOrder
import com.example.domain.model.ToolResult
import com.example.pdf.PdfWriter
import com.example.pdf.ShareHelper
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.CircleIconButton
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EmptyFilesIllustration
import com.example.ui.components.EmptySearchIllustration
import com.example.ui.components.EmptyState
import com.example.ui.components.FileInfoDialog
import com.example.ui.components.FileKebabMenu
import com.example.ui.components.FileRow
import com.example.ui.components.PdfIconTile
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SaWLimFilterChip
import com.example.ui.components.SaWLimSearchBar
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileRaised
import com.example.util.DeviceStoragePermissionHelper
import com.example.util.Formatters
import com.example.util.safeLaunch
import com.example.util.safeStartActivity
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class FilesUiState(
    val files: List<FileItem> = emptyList(),
    val hasAnyFiles: Boolean = false,
    val hasConnectedFolder: Boolean = false,
    val searchQuery: String = "",
    val debouncedQuery: String = "",
    val selectedFilter: FilesFilter = FilesFilter.ALL,
    val isGridMode: Boolean = false
)

@OptIn(FlowPreview::class)
class FilesViewModel(
    private val fileRepository: FileRepository,
    private val preferences: AppPreferences,
    private val uriResolver: UriResolver,
    private val pdfWriter: PdfWriter,
    private val shareHelper: ShareHelper
) : ViewModel() {

    private val rawQuery = MutableStateFlow("")
    private val debouncedQuery = rawQuery.debounce(200L)
    private val selectedFilter = MutableStateFlow(FilesFilter.ALL)
    private val permissionTick = MutableStateFlow(0)

    val uiState: StateFlow<FilesUiState> = combine(
        combine(
            fileRepository.observeAll(),
            rawQuery,
            debouncedQuery,
            selectedFilter
        ) { allFiles, query, debounced, filter ->
            arrayOf(allFiles, query, debounced, filter)
        },
        preferences.gridMode,
        preferences.defaultSort,
        preferences.browseRootUri,
        permissionTick
    ) { base, grid, sort, browseRoot, _ ->
        @Suppress("UNCHECKED_CAST")
        val allFiles = base[0] as List<FileItem>
        val query = base[1] as String
        val debounced = base[2] as String
        val filter = base[3] as FilesFilter

        val now = System.currentTimeMillis()
        val sevenDaysAgo = now - 7L * 24L * 60L * 60L * 1000L

        val filteredByChip = when (filter) {
            FilesFilter.ALL -> allFiles
            FilesFilter.RECENT -> allFiles.filter { (it.lastOpened ?: 0L) >= sevenDaysAgo }
            FilesFilter.FAVORITES -> allFiles.filter { it.isFavorite }
            FilesFilter.LARGE_FILES -> allFiles.filter { it.sizeBytes > 5L * 1024L * 1024L }
        }

        val trimmed = debounced.trim()
        val filteredByQuery = if (trimmed.isEmpty()) {
            filteredByChip
        } else {
            filteredByChip.filter { it.name.contains(trimmed, ignoreCase = true) }
        }

        val sorted = when (sort) {
            SortOrder.RECENT -> filteredByQuery.sortedByDescending { it.lastOpened ?: it.lastModified }
            SortOrder.NAME -> filteredByQuery.sortedBy { it.name.lowercase() }
            SortOrder.SIZE -> filteredByQuery.sortedByDescending { it.sizeBytes }
        }

        val hasAccess = uriResolver.hasAllFilesAccess() ||
            fileRepository.getConnectedFolders(browseRoot).any { it.canRead }

        FilesUiState(
            files = sorted,
            hasAnyFiles = allFiles.isNotEmpty(),
            hasConnectedFolder = hasAccess,
            searchQuery = query,
            debouncedQuery = debounced,
            selectedFilter = filter,
            isGridMode = grid
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = FilesUiState()
    )

    fun refreshPermissionsAndSync() {
        permissionTick.value += 1
        if (uriResolver.hasAllFilesAccess()) {
            viewModelScope.launch {
                preferences.setPermissionPromptDismissed(true)
                fileRepository.syncAllAccessibleDocuments(null)
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        rawQuery.value = query
    }

    fun onSelectFilter(filter: FilesFilter) {
        selectedFilter.value = filter
    }

    fun toggleGridMode() {
        viewModelScope.launch {
            preferences.setGridMode(!uiState.value.isGridMode)
        }
    }

    fun toggleFavorite(uri: String) {
        viewModelScope.launch { fileRepository.toggleFavorite(uri) }
    }

    fun renameFile(uri: String, newName: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(fileRepository.renameFile(uri, newName).renamedOnDevice)
        }
    }

    fun removeFromList(uri: String) {
        viewModelScope.launch { fileRepository.removeFromList(uri) }
    }

    fun importUri(uri: Uri, markOpened: Boolean = false, onImported: (FileItem?) -> Unit = {}) {
        viewModelScope.launch {
            val item = fileRepository.importUri(uri, markOpened)
            onImported(item)
        }
    }

    fun createNewBlankPdf(onCreated: (FileItem) -> Unit) {
        viewModelScope.launch {
            val fileName = "Document_${System.currentTimeMillis() % 100000}.pdf"
            val result = pdfWriter.createBlankPdf(fileName)
            result.getOrNull()?.let { uri ->
                val item = fileRepository.importUri(uri, markOpened = true)
                if (item != null) onCreated(item)
            }
        }
    }

    fun importImagesAsPdf(
        imageUris: List<Uri>,
        onCreated: (FileItem) -> Unit,
        onError: () -> Unit
    ) {
        if (imageUris.isEmpty()) {
            onError()
            return
        }
        viewModelScope.launch {
            val fileName = "Scan_${System.currentTimeMillis() % 100000}.pdf"
            when (
                val res = pdfWriter.imagesToPdf(
                    imageUris = imageUris.map { it.toString() },
                    fitA4 = true,
                    outputName = fileName,
                    onProgress = {}
                )
            ) {
                is ToolResult.Success -> {
                    val outUri = res.outputUris.firstOrNull()
                    val item = outUri?.let { fileRepository.importUri(Uri.parse(it), markOpened = true) }
                    if (item != null) onCreated(item) else onError()
                }
                is ToolResult.Failure -> onError()
            }
        }
    }

    fun scanConnectedFolder(onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            val root = preferences.browseRootUri.firstOrNull()
            val count = fileRepository.syncAllAccessibleDocuments(root)
            onComplete(count)
        }
    }

    suspend fun buildShareIntent(file: FileItem) =
        shareHelper.buildShareIntent(file.uri, file.name, file.mimeType)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FilesViewModel(
                fileRepository = container.fileRepository,
                preferences = container.preferences,
                uriResolver = container.uriResolver,
                pdfWriter = container.pdfWriter,
                shareHelper = container.shareHelper
            ) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesRoute(
    viewModel: FilesViewModel,
    focusSearch: Boolean = false,
    onOpenFile: (FileItem) -> Unit,
    onOpenPdfMaker: () -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddSheet by remember { mutableStateOf(false) }
    var pendingCameraPhotoUri by remember { mutableStateOf<Uri?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importUri(uri, markOpened = true) { item ->
                if (item != null) onOpenFile(item)
            }
        }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.scanConnectedFolder { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.folder_scan_complete, count))
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraPhotoUri
        pendingCameraPhotoUri = null
        if (success && captured != null) {
            viewModel.importImagesAsPdf(
                imageUris = listOf(captured),
                onCreated = { onOpenFile(it) },
                onError = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_unknown)) }
                }
            )
        }
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            val pdfUri = scanResult?.pdf?.uri
            if (pdfUri != null) {
                viewModel.importUri(pdfUri, markOpened = true) { item ->
                    if (item != null) onOpenFile(item)
                }
            }
        }
    }

    fun launchDocumentPicker() {
        openDocLauncher.safeLaunch(
            arrayOf(
                "application/pdf",
                "application/x-pdf",
                "text/plain",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            )
        ) {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
        }
    }

    fun launchConnectFolder() {
        if (DeviceStoragePermissionHelper.hasAllFilesAccess(context)) {
            viewModel.scanConnectedFolder { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.folder_scan_complete, count))
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!DeviceStoragePermissionHelper.openAllFilesAccessSettings(context)) {
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
            }
        } else {
            legacyStoragePermissionLauncher.safeLaunch(Manifest.permission.READ_EXTERNAL_STORAGE) {
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
            }
        }
    }

    fun launchCameraCapture() {
        val camUri = runCatching {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val photoFile = File(dir, "scan_${System.currentTimeMillis()}.jpg")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        }.getOrNull()
        if (camUri == null) {
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_camera_unavailable)) }
            return
        }
        pendingCameraPhotoUri = camUri
        cameraLauncher.safeLaunch(camUri) {
            pendingCameraPhotoUri = null
            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_camera_unavailable)) }
        }
    }

    FilesScreen(
        state = state,
        focusSearch = focusSearch,
        snackbarHostState = snackbarHostState,
        onQueryChange = viewModel::onSearchQueryChange,
        onSelectFilter = viewModel::onSelectFilter,
        onToggleGrid = viewModel::toggleGridMode,
        onScanFolder = {
            viewModel.scanConnectedFolder { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.folder_scan_complete, count))
                }
            }
        },
        onConnectFolder = ::launchConnectFolder,
        onQuickImport = ::launchDocumentPicker,
        onOpenFile = { file ->
            if (!file.available) {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.file_unavailable_prompt))
                }
            } else {
                onOpenFile(file)
            }
        },
        onToggleFavorite = { viewModel.toggleFavorite(it.uri) },
        onRenameFile = { file, newName ->
            viewModel.renameFile(file.uri, newName) { renamedOnDevice ->
                if (!renamedOnDevice) {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.rename_not_supported))
                    }
                }
            }
        },
        onShareFile = { file ->
            scope.launch {
                val intent = viewModel.buildShareIntent(file)
                if (intent != null) {
                    safeStartActivity(context, intent) {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app)) }
                    }
                } else {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                }
            }
        },
        onRemoveFile = { viewModel.removeFromList(it.uri) },
        onFabClick = { showAddSheet = true },
        onSelectBottomTab = onSelectBottomTab
    )

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = SaWLimColors.Surface,
            shape = RoundedCornerShape(topStart = SaWLimDimens.BottomSheetRadius, topEnd = SaWLimDimens.BottomSheetRadius)
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.fab_import_device), style = SaWLimTextStyles.CardTitle) },
                    leadingContent = {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = SaWLimColors.GradientEnd)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        launchDocumentPicker()
                    }
                )
                if (!state.hasConnectedFolder) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.permissions_allow_downloads), style = SaWLimTextStyles.CardTitle) },
                        leadingContent = {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = SaWLimColors.ProtectOrange)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            showAddSheet = false
                            launchConnectFolder()
                        }
                    )
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.fab_scan_document), style = SaWLimTextStyles.CardTitle) },
                    leadingContent = {
                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = SaWLimColors.MergeBlue)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        if (activity == null) {
                            launchCameraCapture()
                            return@clickable
                        }
                        try {
                            val options = GmsDocumentScannerOptions.Builder()
                                .setGalleryImportAllowed(true)
                                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                                .build()
                            GmsDocumentScanning.getClient(options)
                                .getStartScanIntent(activity)
                                .addOnSuccessListener { intentSender ->
                                    scannerLauncher.safeLaunch(IntentSenderRequest.Builder(intentSender).build()) {
                                        launchCameraCapture()
                                    }
                                }
                                .addOnFailureListener {
                                    launchCameraCapture()
                                }
                        } catch (_: Throwable) {
                            launchCameraCapture()
                        }
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.fab_camera_to_pdf), style = SaWLimTextStyles.CardTitle) },
                    leadingContent = {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = SaWLimColors.SplitSlate)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        launchCameraCapture()
                    }
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.fab_create_new_pdf), style = SaWLimTextStyles.CardTitle) },
                    supportingContent = { Text(stringResource(R.string.pdf_maker_tool_sub), style = SaWLimTextStyles.Caption) },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null, tint = SaWLimColors.RotateGreen)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .testTag("files_create_pdf_maker")
                        .clickable {
                            showAddSheet = false
                            onOpenPdfMaker()
                        }
                )
            }
        }
    }
}

@Composable
fun FilesScreen(
    state: FilesUiState,
    focusSearch: Boolean = false,
    snackbarHostState: SnackbarHostState,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (FilesFilter) -> Unit,
    onToggleGrid: () -> Unit,
    onScanFolder: () -> Unit,
    onConnectFolder: () -> Unit = {},
    onQuickImport: () -> Unit = {},
    onOpenFile: (FileItem) -> Unit,
    onToggleFavorite: (FileItem) -> Unit,
    onRenameFile: (FileItem, String) -> Unit,
    onShareFile: (FileItem) -> Unit,
    onRemoveFile: (FileItem) -> Unit,
    onFabClick: () -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    var activeMenuUri by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var removeTarget by remember { mutableStateOf<FileItem?>(null) }
    var infoTarget by remember { mutableStateOf<FileItem?>(null) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SaWLimSnackbarHost(snackbarHostState) },
        bottomBar = {
            AppBottomNav(
                selectedTab = BottomNavTab.FILES,
                onSelect = onSelectBottomTab
            )
        },
        floatingActionButton = {
            Box(
                modifier = Modifier
                    .size(SaWLimDimens.FabSize)
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = SaWLimColors.ShadowCoral,
                        spotColor = SaWLimColors.ShadowCoral
                    )
                    .clip(CircleShape)
                    .background(SaWLimColors.PrimaryGradient)
                    .clickable(onClick = onFabClick)
                    .testTag("files_fab_add"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_add_file),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AuroraBackground(heightFraction = 0.34f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            ) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.files_title),
                            style = SaWLimTextStyles.LargeTitle
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.files_subtitle),
                            style = SaWLimTextStyles.Subtitle
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.hasConnectedFolder) {
                            CircleIconButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_scan_folder),
                                onClick = onScanFolder,
                                modifier = Modifier.testTag("files_scan_folder")
                            )
                            Spacer(Modifier.width(4.dp))
                        } else {
                            CircleIconButton(
                                icon = Icons.Outlined.FolderOpen,
                                contentDescription = stringResource(R.string.action_connect_folder),
                                onClick = onConnectFolder,
                                modifier = Modifier.testTag("files_connect_folder")
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        CircleIconButton(
                            icon = if (state.isGridMode) Icons.AutoMirrored.Rounded.FormatListBulleted else Icons.Rounded.GridView,
                            contentDescription = stringResource(
                                if (state.isGridMode) R.string.cd_list_view else R.string.cd_grid_view
                            ),
                            onClick = onToggleGrid,
                            modifier = Modifier.testTag("files_grid_toggle")
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))
                SaWLimSearchBar(
                    query = state.searchQuery,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(R.string.files_search_placeholder),
                    focusRequester = searchFocusRequester
                )

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SaWLimFilterChip(
                        label = stringResource(R.string.filter_all),
                        selected = state.selectedFilter == FilesFilter.ALL,
                        onClick = { onSelectFilter(FilesFilter.ALL) },
                        modifier = Modifier.testTag("chip_all")
                    )
                    SaWLimFilterChip(
                        label = stringResource(R.string.filter_recent),
                        selected = state.selectedFilter == FilesFilter.RECENT,
                        onClick = { onSelectFilter(FilesFilter.RECENT) },
                        modifier = Modifier.testTag("chip_recent")
                    )
                    SaWLimFilterChip(
                        label = stringResource(R.string.filter_favorites),
                        selected = state.selectedFilter == FilesFilter.FAVORITES,
                        onClick = { onSelectFilter(FilesFilter.FAVORITES) },
                        modifier = Modifier.testTag("chip_favorites")
                    )
                    SaWLimFilterChip(
                        label = stringResource(R.string.filter_large_files),
                        selected = state.selectedFilter == FilesFilter.LARGE_FILES,
                        onClick = { onSelectFilter(FilesFilter.LARGE_FILES) },
                        modifier = Modifier.testTag("chip_large")
                    )
                }

                Spacer(Modifier.height(16.dp))

                if (state.files.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            !state.hasAnyFiles -> EmptyState(
                                illustration = { EmptyFilesIllustration() },
                                title = stringResource(R.string.empty_files_title),
                                body = if (!state.hasConnectedFolder) {
                                    stringResource(R.string.home_auto_read_banner_body)
                                } else {
                                    stringResource(R.string.empty_files_body)
                                },
                                actionLabel = if (!state.hasConnectedFolder) {
                                    stringResource(R.string.action_grant_access)
                                } else {
                                    stringResource(R.string.action_open_file)
                                },
                                onAction = if (!state.hasConnectedFolder) onConnectFolder else onQuickImport
                            )
                            state.debouncedQuery.isNotBlank() -> EmptyState(
                                illustration = { EmptySearchIllustration() },
                                title = stringResource(R.string.empty_search_title),
                                body = stringResource(R.string.empty_search_body, state.debouncedQuery)
                            )
                            state.selectedFilter == FilesFilter.FAVORITES -> EmptyState(
                                illustration = { EmptyFilesIllustration() },
                                title = stringResource(R.string.empty_favorites_title),
                                body = stringResource(R.string.empty_favorites_body)
                            )
                            state.selectedFilter == FilesFilter.LARGE_FILES -> EmptyState(
                                illustration = { EmptyFilesIllustration() },
                                title = stringResource(R.string.empty_large_title),
                                body = stringResource(R.string.empty_large_body)
                            )
                            else -> EmptyState(
                                illustration = { EmptyFilesIllustration() },
                                title = stringResource(R.string.empty_recent_title),
                                body = stringResource(R.string.empty_recent_body)
                            )
                        }
                    }
                } else if (!state.isGridMode) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(SaWLimDimens.ListGap)
                    ) {
                        items(state.files, key = { it.uri }) { file ->
                            Box {
                                FileRow(
                                    file = file,
                                    onOpen = { onOpenFile(file) },
                                    onToggleFavorite = { onToggleFavorite(file) },
                                    onMenu = { activeMenuUri = file.uri }
                                )
                                FileKebabMenu(
                                    expanded = activeMenuUri == file.uri,
                                    file = file,
                                    onDismiss = { activeMenuUri = null },
                                    onRename = { renameTarget = file },
                                    onShare = { onShareFile(file) },
                                    onToggleFavorite = { onToggleFavorite(file) },
                                    onRemoveFromList = { removeTarget = file },
                                    onFileInfo = { infoTarget = file }
                                )
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(SaWLimDimens.ListGap),
                        verticalArrangement = Arrangement.spacedBy(SaWLimDimens.ListGap)
                    ) {
                        items(state.files, key = { it.uri }) { file ->
                            Box {
                                FileGridCard(
                                    file = file,
                                    onOpen = { onOpenFile(file) },
                                    onToggleFavorite = { onToggleFavorite(file) },
                                    onMenu = { activeMenuUri = file.uri }
                                )
                                FileKebabMenu(
                                    expanded = activeMenuUri == file.uri,
                                    file = file,
                                    onDismiss = { activeMenuUri = null },
                                    onRename = { renameTarget = file },
                                    onShare = { onShareFile(file) },
                                    onToggleFavorite = { onToggleFavorite(file) },
                                    onRemoveFromList = { removeTarget = file },
                                    onFileInfo = { infoTarget = file }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        RenameFileDialog(
            initialName = target.name,
            onConfirm = { newName ->
                renameTarget = null
                onRenameFile(target, newName)
            },
            onDismiss = { renameTarget = null }
        )
    }

    removeTarget?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.dialog_remove_title),
            body = stringResource(R.string.dialog_remove_body),
            confirmText = stringResource(R.string.action_remove),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                removeTarget = null
                onRemoveFile(target)
            },
            onDismiss = { removeTarget = null }
        )
    }

    infoTarget?.let { target ->
        FileInfoDialog(file = target, onDismiss = { infoTarget = null })
    }
}

@Composable
private fun FileGridCard(
    file: FileItem,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMenu: () -> Unit
) {
    val context = LocalContext.current
    val metadata = Formatters.formatFileMetadata(context, file.sizeBytes, file.lastOpened ?: file.lastModified)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 6.dp)
            .clickable(onClick = onOpen)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = stringResource(
                        if (file.isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                    ),
                    tint = if (file.isFavorite) SaWLimColors.Star else SaWLimColors.StarOutline,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onMenu, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.cd_more),
                    tint = SaWLimColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        PdfIconTile(size = SaWLimDimens.FileIconHomeSize, variant = file.type)
        Spacer(Modifier.height(10.dp))
        Text(
            text = file.name,
            style = SaWLimTextStyles.CardTitle,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = metadata,
            style = SaWLimTextStyles.Caption,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

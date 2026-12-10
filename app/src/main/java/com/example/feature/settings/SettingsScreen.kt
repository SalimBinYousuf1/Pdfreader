package com.example.feature.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.BuildConfig
import com.example.R
import com.example.data.prefs.AppPreferences
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.FileRepository
import com.example.data.saf.UriResolver
import com.example.domain.model.DocType
import com.example.domain.model.SortOrder
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.GradientButton
import com.example.ui.components.SegmentedControl
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileInset
import com.example.ui.theme.tactileRaised
import com.example.util.DeviceStoragePermissionHelper
import com.example.util.PdfNotificationHelper
import com.example.util.SafInitialUriHelper
import com.example.util.safeLaunch
import com.example.util.safeStartActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val userName: String = AppPreferences.DEFAULT_USER_NAME,
    val defaultSort: SortOrder = SortOrder.RECENT,
    val gridMode: Boolean = false,
    val browseRootUri: String? = null,
    val connectedFolders: List<FileRepository.ConnectedFolderInfo> = emptyList(),
    val hasAllFilesAccess: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isScanningFolder: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT
)

class SettingsViewModel(
    private val preferences: AppPreferences,
    private val fileRepository: FileRepository,
    private val bookmarkRepository: BookmarkRepository,
    private val uriResolver: UriResolver
) : ViewModel() {

    private val isScanning = MutableStateFlow(false)
    private val connectedFoldersFlow = MutableStateFlow<List<FileRepository.ConnectedFolderInfo>>(emptyList())
    private val allFilesPermissionFlow = MutableStateFlow(uriResolver.hasAllFilesAccess())
    private val notificationPermissionFlow = MutableStateFlow(uriResolver.hasNotificationPermission())

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            preferences.userName,
            preferences.defaultSort,
            preferences.gridMode,
            preferences.browseRootUri,
            isScanning
        ) { name, sort, grid, rootUri, scanning ->
            SettingsUiState(
                userName = name,
                defaultSort = sort,
                gridMode = grid,
                browseRootUri = rootUri,
                isScanningFolder = scanning
            )
        },
        preferences.themeMode,
        connectedFoldersFlow,
        combine(allFilesPermissionFlow, notificationPermissionFlow) { allFiles, notifs ->
            allFiles to notifs
        }
    ) { partial, theme, folders, permPair ->
        partial.copy(
            themeMode = theme,
            connectedFolders = folders,
            hasAllFilesAccess = permPair.first,
            hasNotificationPermission = permPair.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        val grantedAllFiles = uriResolver.hasAllFilesAccess()
        allFilesPermissionFlow.value = grantedAllFiles
        notificationPermissionFlow.value = uriResolver.hasNotificationPermission()
        viewModelScope.launch {
            if (grantedAllFiles) {
                preferences.setPermissionPromptDismissed(true)
                fileRepository.syncAllAccessibleDocuments(null)
            }
            val folders = withContext(Dispatchers.IO) {
                fileRepository.getConnectedFolders(uiState.value.browseRootUri)
            }
            connectedFoldersFlow.value = folders
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setUserName(name: String) {
        viewModelScope.launch { preferences.setUserName(name) }
    }

    fun setDefaultSort(sortOrder: SortOrder) {
        viewModelScope.launch { preferences.setDefaultSort(sortOrder) }
    }

    fun setGridMode(grid: Boolean) {
        viewModelScope.launch { preferences.setGridMode(grid) }
    }

    fun rescanFolder(onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            isScanning.value = true
            val count = fileRepository.syncAllAccessibleDocuments(uiState.value.browseRootUri)
            allFilesPermissionFlow.value = uriResolver.hasAllFilesAccess()
            connectedFoldersFlow.value = withContext(Dispatchers.IO) {
                fileRepository.getConnectedFolders(uiState.value.browseRootUri)
            }
            isScanning.value = false
            onComplete(count)
        }
    }

    fun importMultipleFiles(uris: List<Uri>, onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            isScanning.value = true
            var count = 0
            uris.forEach { uri ->
                if (fileRepository.importUri(uri, markOpened = false) != null) {
                    count++
                }
            }
            preferences.setPermissionPromptDismissed(true)
            isScanning.value = false
            onComplete(count)
        }
    }

    fun clearRecent() {
        viewModelScope.launch { fileRepository.clearRecent() }
    }

    fun clearBookmarks() {
        viewModelScope.launch { bookmarkRepository.clearAll() }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                preferences = container.preferences,
                fileRepository = container.fileRepository,
                bookmarkRepository = container.bookmarkRepository,
                uriResolver = container.uriResolver
            ) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showNameDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showClearRecentConfirm by remember { mutableStateOf(false) }
    var showClearBookmarksConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPermissionsSheet by remember { mutableStateOf(false) }

    var launchStorageAfterNotif by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            viewModel.rescanFolder { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.folder_scan_complete, count)
                    )
                }
            }
        }
    }

    val multiFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMultipleFiles(uris) { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.folder_scan_complete, count)
                    )
                }
            }
        }
    }

    fun launchAllFilesAccessRequest() {
        if (DeviceStoragePermissionHelper.hasAllFilesAccess(context)) {
            viewModel.rescanFolder { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.folder_scan_complete, count)
                    )
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!DeviceStoragePermissionHelper.openAllFilesAccessSettings(context)) {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                }
            }
        } else {
            legacyStoragePermissionLauncher.safeLaunch(Manifest.permission.READ_EXTERNAL_STORAGE) {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker))
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
        if (launchStorageAfterNotif) {
            launchStorageAfterNotif = false
            launchAllFilesAccessRequest()
        }
    }

    fun requestNotificationPermission(chainStorage: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PdfNotificationHelper.hasNotificationPermission(context)
        ) {
            launchStorageAfterNotif = chainStorage
            val ok = notificationPermissionLauncher.safeLaunch(Manifest.permission.POST_NOTIFICATIONS)
            if (!ok) {
                launchStorageAfterNotif = false
                if (chainStorage) launchAllFilesAccessRequest()
            }
        } else if (chainStorage) {
            launchAllFilesAccessRequest()
        }
    }

    fun launchDownloadsFilePicker() {
        multiFilesLauncher.safeLaunch(
            arrayOf(
                DocType.Pdf.mimeType,
                "application/x-pdf",
                DocType.Txt.mimeType,
                DocType.Docx.mimeType,
                DocType.Xlsx.mimeType,
                DocType.Pptx.mimeType
            )
        ) {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker))
            }
        }
    }

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SaWLimSnackbarHost(snackbarHostState) },
        bottomBar = {
            AppBottomNav(
                selectedTab = BottomNavTab.SETTINGS,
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = SaWLimTextStyles.LargeTitle
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = SaWLimTextStyles.Subtitle
                )

                // Appearance
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.settings_section_appearance))
                SettingsCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.settings_theme_mode),
                            style = SaWLimTextStyles.CardTitle
                        )
                        SegmentedControl(
                            options = listOf(
                                stringResource(R.string.theme_light),
                                stringResource(R.string.theme_dark),
                                stringResource(R.string.theme_neumorphic)
                            ),
                            selectedIndex = AppThemeMode.entries.indexOf(state.themeMode),
                            onSelect = { idx ->
                                viewModel.setThemeMode(AppThemeMode.entries[idx])
                            }
                        )
                        Text(
                            text = stringResource(R.string.home_theme_swipe_hint),
                            style = SaWLimTextStyles.Caption
                        )
                    }
                }

                // Profile
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.settings_section_profile))
                SettingsCard {
                    SettingsRow(
                        title = stringResource(R.string.settings_name),
                        value = state.userName,
                        onClick = { showNameDialog = true }
                    )
                }

                // Permissions & All-Files Access
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.settings_section_permissions))
                SettingsCard {
                    SettingsRow(
                        title = stringResource(R.string.settings_permissions_row),
                        value = if (state.hasAllFilesAccess && state.hasNotificationPermission) {
                            stringResource(R.string.settings_permissions_active)
                        } else {
                            stringResource(R.string.settings_permissions_needed)
                        },
                        onClick = { showPermissionsSheet = true },
                        modifier = Modifier.testTag("settings_permissions_row")
                    )
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_all_files_row),
                        value = if (state.hasAllFilesAccess) {
                            stringResource(R.string.settings_all_files_allowed)
                        } else {
                            stringResource(R.string.settings_all_files_enable)
                        },
                        onClick = ::launchAllFilesAccessRequest,
                        modifier = Modifier.testTag("settings_allow_downloads_row")
                    )
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.permissions_scan_now),
                        value = if (state.isScanningFolder) stringResource(R.string.tool_processing) else null,
                        onClick = if (!state.isScanningFolder) {
                            {
                                viewModel.rescanFolder { count ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.folder_scan_complete, count)
                                        )
                                    }
                                }
                            }
                        } else null,
                        modifier = Modifier.testTag("settings_scan_now_row")
                    )
                }

                // Browsing
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.settings_section_browsing))
                SettingsCard {
                    val sortLabel = when (state.defaultSort) {
                        SortOrder.RECENT -> stringResource(R.string.sort_recent)
                        SortOrder.NAME -> stringResource(R.string.sort_name)
                        SortOrder.SIZE -> stringResource(R.string.sort_size)
                    }
                    SettingsRow(
                        title = stringResource(R.string.settings_default_sort),
                        value = sortLabel,
                        onClick = { showSortDialog = true }
                    )
                    InsetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { viewModel.setGridMode(!state.gridMode) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_show_grid),
                            style = SaWLimTextStyles.CardTitle
                        )
                        Switch(
                            checked = state.gridMode,
                            onCheckedChange = viewModel::setGridMode,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SaWLimColors.GradientEnd
                            )
                        )
                    }
                }

                // Data
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.settings_section_data))
                SettingsCard {
                    SettingsRow(
                        title = stringResource(R.string.settings_clear_recent),
                        value = null,
                        onClick = { showClearRecentConfirm = true }
                    )
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_clear_bookmarks),
                        value = null,
                        onClick = { showClearBookmarksConfirm = true }
                    )
                }

                // About
                Spacer(Modifier.height(20.dp))
                SectionLabel(stringResource(R.string.settings_section_about))
                SettingsCard {
                    SettingsRow(
                        title = stringResource(R.string.settings_version),
                        value = BuildConfig.VERSION_NAME,
                        onClick = null
                    )
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_privacy_policy),
                        value = null,
                        onClick = { showPrivacyDialog = true }
                    )
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_rate_app),
                        value = null,
                        onClick = {
                            val pkg = context.packageName
                            val marketOpened = safeStartActivity(
                                context,
                                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
                            )
                            if (!marketOpened) {
                                safeStartActivity(
                                    context,
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
                                ) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                                    }
                                }
                            }
                        }
                    )
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_licenses),
                        value = null,
                        onClick = { showLicensesDialog = true }
                    )
                }

                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (showNameDialog) {
        var nameInput by remember(state.userName) { mutableStateOf(state.userName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.settings_name_dialog_title), style = SaWLimTextStyles.SectionTitle) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setUserName(nameInput)
                        showNameDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save), style = SaWLimTextStyles.ActionLink)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
                }
            }
        )
    }

    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.settings_default_sort), style = SaWLimTextStyles.SectionTitle) },
            text = {
                Column {
                    listOf(
                        SortOrder.RECENT to R.string.sort_recent,
                        SortOrder.NAME to R.string.sort_name,
                        SortOrder.SIZE to R.string.sort_size
                    ).forEach { (order, labelRes) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setDefaultSort(order)
                                    showSortDialog = false
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.defaultSort == order,
                                onClick = {
                                    viewModel.setDefaultSort(order)
                                    showSortDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = SaWLimColors.GradientEnd)
                            )
                            Text(stringResource(labelRes), style = SaWLimTextStyles.Body)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSortDialog = false }) {
                    Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
                }
            }
        )
    }

    if (showClearRecentConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.settings_clear_recent),
            body = stringResource(R.string.settings_clear_recent_confirm),
            confirmText = stringResource(R.string.action_clear),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                showClearRecentConfirm = false
                viewModel.clearRecent()
            },
            onDismiss = { showClearRecentConfirm = false }
        )
    }

    if (showClearBookmarksConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.settings_clear_bookmarks),
            body = stringResource(R.string.settings_clear_bookmarks_confirm),
            confirmText = stringResource(R.string.action_clear),
            dismissText = stringResource(R.string.action_cancel),
            onConfirm = {
                showClearBookmarksConfirm = false
                viewModel.clearBookmarks()
            },
            onDismiss = { showClearBookmarksConfirm = false }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.settings_privacy_policy), style = SaWLimTextStyles.SectionTitle) },
            text = { Text(stringResource(R.string.settings_privacy_body), style = SaWLimTextStyles.Body) },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.action_ok), style = SaWLimTextStyles.ActionLink)
                }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            shape = RoundedCornerShape(SaWLimDimens.CardRadius),
            containerColor = SaWLimColors.Surface,
            title = { Text(stringResource(R.string.settings_licenses), style = SaWLimTextStyles.SectionTitle) },
            text = { Text(stringResource(R.string.licenses_body), style = SaWLimTextStyles.Body) },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text(stringResource(R.string.action_ok), style = SaWLimTextStyles.ActionLink)
                }
            }
        )
    }
    if (showPermissionsSheet) {
        val permissionsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPermissionsSheet = false },
            sheetState = permissionsSheetState,
            containerColor = SaWLimColors.Surface,
            shape = RoundedCornerShape(
                topStart = SaWLimDimens.BottomSheetRadius,
                topEnd = SaWLimDimens.BottomSheetRadius
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .testTag("permissions_sheet_content"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = SaWLimColors.GradientEnd
                        )
                        Text(
                            text = stringResource(R.string.permissions_sheet_title),
                            style = SaWLimTextStyles.SectionTitle
                        )
                    }
                    IconButton(
                        onClick = { showPermissionsSheet = false },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("permissions_sheet_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = SaWLimColors.TextSecondary
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.permissions_sheet_subtitle),
                    style = SaWLimTextStyles.Body
                )

                if (!state.hasNotificationPermission || !state.hasAllFilesAccess) {
                    GradientButton(
                        text = stringResource(R.string.permissions_prompt_allow_all),
                        onClick = { requestNotificationPermission(chainStorage = true) },
                        leadingIcon = Icons.Outlined.VerifiedUser,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "permissions_allow_all_btn"
                    )
                }

                // Notification Runtime Permission Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactileInset(cornerRadius = 16.dp, depth = 4.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsNone,
                                contentDescription = null,
                                tint = if (state.hasNotificationPermission) SaWLimColors.RotateGreen else SaWLimColors.GradientEnd
                            )
                            Text(
                                text = stringResource(R.string.permissions_notif_title),
                                style = SaWLimTextStyles.CardTitle
                            )
                        }
                        Text(
                            text = stringResource(
                                if (state.hasNotificationPermission) R.string.permissions_status_granted
                                else R.string.permissions_status_needed
                            ),
                            style = SaWLimTextStyles.Caption.copy(
                                color = if (state.hasNotificationPermission) SaWLimColors.RotateGreen else SaWLimColors.GradientEnd,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Text(
                        text = stringResource(R.string.permissions_notif_desc),
                        style = SaWLimTextStyles.Caption
                    )
                    if (!state.hasNotificationPermission) {
                        OutlinedButton(
                            onClick = { requestNotificationPermission(chainStorage = false) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("permissions_allow_notifications_btn")
                        ) {
                            Icon(Icons.Outlined.NotificationsNone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.permissions_allow_notifications))
                        }
                    }
                }

                // All Files Access Permission Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactileInset(cornerRadius = 16.dp, depth = 4.dp)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = if (state.hasAllFilesAccess) SaWLimColors.RotateGreen else SaWLimColors.GradientEnd
                            )
                            Text(
                                text = stringResource(R.string.permissions_folder_access_title),
                                style = SaWLimTextStyles.CardTitle
                            )
                        }
                        Text(
                            text = stringResource(
                                if (state.hasAllFilesAccess) R.string.permissions_status_granted
                                else R.string.permissions_status_needed
                            ),
                            style = SaWLimTextStyles.Caption.copy(
                                color = if (state.hasAllFilesAccess) SaWLimColors.RotateGreen else SaWLimColors.GradientEnd,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Text(
                        text = stringResource(R.string.permissions_folder_access_desc),
                        style = SaWLimTextStyles.Caption
                    )
                    GradientButton(
                        text = stringResource(
                            if (DeviceStoragePermissionHelper.usesSystemSettingsToggle()) {
                                R.string.permissions_open_phone_settings
                            } else {
                                R.string.permissions_allow_downloads
                            }
                        ),
                        onClick = ::launchAllFilesAccessRequest,
                        leadingIcon = Icons.Outlined.LockOpen,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "permissions_allow_downloads_btn"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = ::launchDownloadsFilePicker,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("permissions_pick_downloads_btn")
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.permissions_add_any_folder), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.rescanFolder { count ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.folder_scan_complete, count)
                                        )
                                    }
                                }
                            },
                            enabled = !state.isScanningFolder,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("permissions_scan_now_btn")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.isScanningFolder) {
                                    stringResource(R.string.tool_processing)
                                } else {
                                    stringResource(R.string.permissions_scan_now)
                                },
                                maxLines = 1
                            )
                        }
                    }
                }

                // Auto Sync Status Summary
                Text(
                    text = stringResource(R.string.permissions_connected_folders),
                    style = SaWLimTextStyles.CardTitle
                )
                Text(
                    text = stringResource(
                        if (state.hasAllFilesAccess) R.string.permissions_all_files_active_desc
                        else R.string.permissions_no_folders
                    ),
                    style = SaWLimTextStyles.Caption,
                    modifier = Modifier.testTag("permissions_no_folders_label")
                )

                // System / Zero-permission capabilities status
                PermissionCapabilityRow(
                    title = stringResource(R.string.permissions_picker_title),
                    subtitle = stringResource(R.string.permissions_picker_desc)
                )
                PermissionCapabilityRow(
                    title = stringResource(R.string.permissions_scanner_title),
                    subtitle = stringResource(R.string.permissions_scanner_desc)
                )

                OutlinedButton(
                    onClick = {
                        val opened = SafInitialUriHelper.openAppPermissionSettings(context)
                        if (!opened) {
                            scope.launch {
                                snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("permissions_system_settings_btn")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.permissions_system_settings), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PermissionCapabilityRow(
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactileInset(cornerRadius = 14.dp, depth = 3.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = SaWLimColors.RotateGreen
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = SaWLimTextStyles.CardTitle)
            Text(text = subtitle, style = SaWLimTextStyles.Caption)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = SaWLimTextStyles.Caption.copy(color = SaWLimColors.TextSecondary),
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 7.dp)
    ) {
        content()
    }
}

@Composable
private fun InsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 1.dp,
        color = SaWLimColors.Divider
    )
}

@Composable
private fun SettingsRow(
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = SaWLimTextStyles.CardTitle
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value != null) {
                Text(
                    text = value,
                    style = SaWLimTextStyles.Body,
                    modifier = Modifier.padding(end = if (onClick != null) 6.dp else 0.dp)
                )
            }
            if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SaWLimColors.TextTertiary
                )
            }
        }
    }
}

package com.example.feature.settings

import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.BuildConfig
import com.example.R
import com.example.data.prefs.AppPreferences
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.FileRepository
import com.example.data.saf.UriResolver
import com.example.domain.model.SortOrder
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.SegmentedControl
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileRaised
import com.example.util.SafInitialUriHelper
import com.example.util.safeLaunch
import com.example.util.safeStartActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val userName: String = AppPreferences.DEFAULT_USER_NAME,
    val defaultSort: SortOrder = SortOrder.RECENT,
    val gridMode: Boolean = false,
    val browseRootUri: String? = null,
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
        preferences.themeMode
    ) { partial, theme ->
        partial.copy(themeMode = theme)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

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

    fun connectAndScanFolder(treeUri: Uri, onComplete: (Int) -> Unit) {
        viewModelScope.launch {
            isScanning.value = true
            uriResolver.takePersistableTreePermission(treeUri)
            preferences.setBrowseRootUri(treeUri.toString())
            val count = fileRepository.syncBrowseFolder(treeUri)
            isScanning.value = false
            onComplete(count)
        }
    }

    fun rescanFolder(onComplete: (Int) -> Unit) {
        val current = uiState.value.browseRootUri ?: return
        viewModelScope.launch {
            isScanning.value = true
            val count = fileRepository.syncBrowseFolder(Uri.parse(current))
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

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showNameDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showClearRecentConfirm by remember { mutableStateOf(false) }
    var showClearBookmarksConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.connectAndScanFolder(treeUri) { count ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.folder_scan_complete, count)
                    )
                }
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
                    InsetDivider()
                    SettingsRow(
                        title = stringResource(R.string.settings_manage_folder),
                        value = stringResource(
                            if (state.browseRootUri != null) R.string.settings_folder_connected
                            else R.string.settings_folder_not_set
                        ),
                        onClick = {
                            val ok = folderPickerLauncher.safeLaunch(SafInitialUriHelper.defaultDocumentsInitialUri()) {
                                val fallbackOk = folderPickerLauncher.safeLaunch(null)
                                if (!fallbackOk) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker))
                                    }
                                }
                            }
                            if (!ok) {
                                // Fallback attempted inside onFailure callback
                            }
                        }
                    )
                    if (state.browseRootUri != null) {
                        InsetDivider()
                        SettingsRow(
                            title = stringResource(R.string.action_scan_folder),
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
                            } else null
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
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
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

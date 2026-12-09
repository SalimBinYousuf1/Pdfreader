package com.example.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.ui.components.SaWLimSnackbarHost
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.data.prefs.AppPreferences
import com.example.data.repository.FileRepository
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.pdf.ShareHelper
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.CircleIconButton
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EmptyFilesIllustration
import com.example.ui.components.EmptyState
import com.example.ui.components.FileInfoDialog
import com.example.ui.components.FileKebabMenu
import com.example.ui.components.FileRow
import com.example.ui.components.KebabMenuItem
import com.example.ui.components.PdfIconTile
import com.example.ui.components.RenameFileDialog
import com.example.ui.components.SaWLimKebabMenu
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAppThemeMode
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.SaWLimTheme
import com.example.ui.theme.tactileInset
import com.example.ui.theme.tactileRaised
import com.example.util.safeStartActivity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

data class HomeUiState(
    val userName: String = AppPreferences.DEFAULT_USER_NAME,
    val recentFiles: List<FileItem> = emptyList(),
    val hasAnyFiles: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT
)

class HomeViewModel(
    private val fileRepository: FileRepository,
    private val preferences: AppPreferences,
    private val shareHelper: ShareHelper
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        preferences.userName,
        fileRepository.observeRecent(),
        fileRepository.observeAll(),
        preferences.themeMode
    ) { name, recent, all, theme ->
        val topThree = if (recent.isNotEmpty()) {
            recent.take(3)
        } else {
            all.sortedByDescending { it.lastModified }.take(3)
        }
        HomeUiState(
            userName = name,
            recentFiles = topThree,
            hasAnyFiles = all.isNotEmpty(),
            themeMode = theme
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun cycleTheme(forward: Boolean) {
        val current = uiState.value.themeMode
        val next = if (forward) current.next() else current.previous()
        viewModelScope.launch { preferences.setThemeMode(next) }
    }

    fun toggleFavorite(uri: String) {
        viewModelScope.launch { fileRepository.toggleFavorite(uri) }
    }

    fun renameFile(uri: String, newName: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = fileRepository.renameFile(uri, newName)
            onResult(res.renamedOnDevice)
        }
    }

    fun removeFromList(uri: String) {
        viewModelScope.launch { fileRepository.removeFromList(uri) }
    }

    fun importAndOpen(uri: Uri, onImported: (FileItem) -> Unit) {
        viewModelScope.launch {
            val item = fileRepository.importUri(uri, markOpened = true)
            if (item != null) onImported(item)
        }
    }

    suspend fun buildShareIntent(file: FileItem) =
        shareHelper.buildShareIntent(file.uri, file.name, file.mimeType)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                fileRepository = container.fileRepository,
                preferences = container.preferences,
                shareHelper = container.shareHelper
            ) as T
        }
    }
}

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onOpenFile: (FileItem) -> Unit,
    onNavigateToFiles: (Boolean) -> Unit,
    onNavigateToTools: () -> Unit,
    onNavigateToTextDocs: () -> Unit,
    onNavigateToMoreTools: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    HomeScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onSwipeTheme = viewModel::cycleTheme,
        onSearchClick = { onNavigateToFiles(true) },
        onOpenDevicePicker = onOpenDevicePicker,
        onNavigateToTextDocs = onNavigateToTextDocs,
        onNavigateToMoreTools = onNavigateToMoreTools,
        onPromoClick = onNavigateToTools,
        onSeeAllClick = { onNavigateToFiles(false) },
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
        onSelectBottomTab = onSelectBottomTab
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onSwipeTheme: (forward: Boolean) -> Unit,
    onSearchClick: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onNavigateToTextDocs: () -> Unit,
    onNavigateToMoreTools: () -> Unit,
    onPromoClick: () -> Unit,
    onSeeAllClick: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onToggleFavorite: (FileItem) -> Unit,
    onRenameFile: (FileItem, String) -> Unit,
    onShareFile: (FileItem) -> Unit,
    onRemoveFile: (FileItem) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    var topKebabExpanded by remember { mutableStateOf(false) }
    var activeMenuUri by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var removeTarget by remember { mutableStateOf<FileItem?>(null) }
    var infoTarget by remember { mutableStateOf<FileItem?>(null) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val swipeThresholdPx = with(density) { 56.dp.toPx() }

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SaWLimSnackbarHost(snackbarHostState) },
        bottomBar = {
            AppBottomNav(
                selectedTab = BottomNavTab.HOME,
                onSelect = onSelectBottomTab
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalDx = 0f
                        var totalDy = 0f
                        var triggered = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y
                            if (!triggered &&
                                abs(totalDx) > swipeThresholdPx &&
                                abs(totalDx) > touchSlop &&
                                abs(totalDx) > abs(totalDy) * 1.45f
                            ) {
                                triggered = true
                                change.consume()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwipeTheme(totalDx < 0f)
                            }
                        }
                    }
                }
        ) {
            AuroraBackground(heightFraction = 0.36f)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars),
                contentPadding = PaddingValues(
                    start = SaWLimDimens.ScreenHorizontalPadding,
                    end = SaWLimDimens.ScreenHorizontalPadding,
                    top = 8.dp,
                    bottom = 24.dp
                )
            ) {
                // Top row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SaWLimDimens.TopBarHeight),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .tactileRaised(cornerRadius = 12.dp, elevation = 5.dp, backgroundColor = SaWLimColors.HomeIconTile),
                            contentAlignment = Alignment.Center
                        ) {
                            PdfIconTile(size = 28.dp, variant = DocType.Pdf)
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ThemeModeBadge(
                                themeMode = state.themeMode,
                                onClick = { onSwipeTheme(true) }
                            )
                            CircleIconButton(
                                icon = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                onClick = onSearchClick,
                                modifier = Modifier.testTag("home_search_button")
                            )
                            Box {
                                CircleIconButton(
                                    icon = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more),
                                    onClick = { topKebabExpanded = true },
                                    modifier = Modifier.testTag("home_more_button")
                                )
                                SaWLimKebabMenu(
                                    expanded = topKebabExpanded,
                                    items = listOf(
                                        KebabMenuItem(
                                            stringResource(R.string.fab_import_device),
                                            Icons.Outlined.FolderOpen,
                                            onOpenDevicePicker
                                        ),
                                        KebabMenuItem(
                                            stringResource(R.string.text_docs_title),
                                            Icons.Outlined.Description,
                                            onNavigateToTextDocs
                                        ),
                                        KebabMenuItem(
                                            stringResource(R.string.more_tools_title),
                                            Icons.Outlined.GridView,
                                            onNavigateToMoreTools
                                        )
                                    ),
                                    onDismiss = { topKebabExpanded = false }
                                )
                            }
                        }
                    }
                }

                // Greeting block
                item {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.home_greeting, state.userName),
                        style = SaWLimTextStyles.LargeTitle,
                        modifier = Modifier.testTag("home_greeting_title")
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_subtitle),
                        style = SaWLimTextStyles.Subtitle
                    )
                }

                // Promo banner
                item {
                    Spacer(Modifier.height(24.dp))
                    HomePromoBanner(onClick = onPromoClick)
                }

                // Section header
                item {
                    Spacer(Modifier.height(28.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.home_recent_files),
                            style = SaWLimTextStyles.SectionTitle
                        )
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onSeeAllClick)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.action_see_all),
                                style = SaWLimTextStyles.ActionLink
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = SaWLimColors.GradientEnd,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (state.recentFiles.isEmpty()) {
                    item {
                        EmptyState(
                            illustration = { EmptyFilesIllustration() },
                            title = stringResource(R.string.empty_home_title),
                            body = stringResource(R.string.empty_home_body),
                            actionLabel = stringResource(R.string.action_open_file),
                            onAction = onOpenDevicePicker
                        )
                    }
                } else {
                    items(state.recentFiles, key = { it.uri }) { file ->
                        Box(modifier = Modifier.padding(bottom = SaWLimDimens.ListGap)) {
                            FileRow(
                                file = file,
                                onOpen = { onOpenFile(file) },
                                onToggleFavorite = { onToggleFavorite(file) },
                                onMenu = { activeMenuUri = file.uri },
                                iconSize = SaWLimDimens.FileIconHomeSize,
                                minHeight = 80.dp,
                                showFavoriteStar = false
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
private fun ThemeModeBadge(
    themeMode: AppThemeMode,
    onClick: () -> Unit
) {
    val labelRes = when (themeMode) {
        AppThemeMode.LIGHT -> R.string.theme_light
        AppThemeMode.DARK -> R.string.theme_dark
        AppThemeMode.SOFT_NEUMORPHIC -> R.string.theme_neumorphic
    }
    val icon = when (themeMode) {
        AppThemeMode.LIGHT -> Icons.Outlined.LightMode
        AppThemeMode.DARK -> Icons.Outlined.DarkMode
        AppThemeMode.SOFT_NEUMORPHIC -> Icons.Outlined.Contrast
    }
    Box(
        modifier = Modifier
            .height(34.dp)
            .tactileInset(cornerRadius = 17.dp, depth = 4.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag("home_theme_badge"),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(targetState = themeMode, label = "home_theme_badge") { _ ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(R.string.home_theme_swipe_hint),
                    tint = SaWLimColors.GradientEnd,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(labelRes),
                    style = SaWLimTextStyles.Caption.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SaWLimColors.GradientEnd
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun HomePromoBanner(onClick: () -> Unit) {
    val isNeu = LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(SaWLimDimens.CardRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 110.dp)
            .then(
                if (isNeu) {
                    Modifier.tactileRaised(
                        cornerRadius = SaWLimDimens.CardRadius,
                        pressed = isPressed,
                        elevation = 9.dp
                    )
                } else {
                    Modifier
                        .shadow(
                            elevation = 6.dp,
                            shape = shape,
                            ambientColor = SaWLimColors.ShadowAmbient,
                            spotColor = SaWLimColors.ShadowAmbient
                        )
                        .clip(shape)
                        .background(SaWLimColors.PromoBannerGradient)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .testTag("home_promo_banner")
    ) {
        if (!isNeu) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val waveBrush = Brush.linearGradient(
                    colors = listOf(
                        SaWLimColors.GradientStart.copy(alpha = 0.85f),
                        SaWLimColors.GradientEnd.copy(alpha = 0.85f)
                    ),
                    start = Offset(w * 0.45f, 0f),
                    end = Offset(w, h)
                )
                val path = Path().apply {
                    moveTo(w * 0.48f, h)
                    cubicTo(w * 0.54f, h * 0.45f, w * 0.68f, h * 0.12f, w * 0.82f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h)
                    close()
                }
                drawPath(path, brush = waveBrush)

                val softPath = Path().apply {
                    moveTo(w * 0.36f, h)
                    cubicTo(w * 0.45f, h * 0.55f, w * 0.62f, h * 0.25f, w * 0.76f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    softPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            SaWLimColors.GradientStart.copy(alpha = 0.22f),
                            SaWLimColors.GradientEnd.copy(alpha = 0.22f)
                        ),
                        start = Offset(w * 0.36f, 0f),
                        end = Offset(w, h)
                    )
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_promo_title),
                    style = SaWLimTextStyles.PromoTitle
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.home_promo_subtitle),
                    style = SaWLimTextStyles.Subtitle.copy(fontSize = 14.sp, lineHeight = 19.sp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .then(
                        if (isNeu) {
                            Modifier.tactileRaised(cornerRadius = 24.dp, elevation = 6.dp)
                        } else {
                            Modifier
                                .shadow(6.dp, CircleShape)
                                .clip(CircleShape)
                                .background(SaWLimColors.Surface)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = if (isNeu) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    SaWLimTheme(themeMode = AppThemeMode.SOFT_NEUMORPHIC) {
        HomeScreen(
            state = HomeUiState(
                userName = "Salim",
                recentFiles = listOf(
                    FileItem("1", "Physics Notes.pdf", 2_516_582, System.currentTimeMillis(), System.currentTimeMillis(), true, 24, DocType.Pdf, "application/pdf"),
                    FileItem("2", "Anatomy Book.pdf", 6_396_313, System.currentTimeMillis() - 86_400_000L, System.currentTimeMillis() - 86_400_000L, false, 120, DocType.Pdf, "application/pdf")
                ),
                hasAnyFiles = true,
                themeMode = AppThemeMode.SOFT_NEUMORPHIC
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSwipeTheme = {},
            onSearchClick = {},
            onOpenDevicePicker = {},
            onNavigateToTextDocs = {},
            onNavigateToMoreTools = {},
            onPromoClick = {},
            onSeeAllClick = {},
            onOpenFile = {},
            onToggleFavorite = {},
            onRenameFile = { _, _ -> },
            onShareFile = {},
            onRemoveFile = {},
            onSelectBottomTab = {}
        )
    }
}

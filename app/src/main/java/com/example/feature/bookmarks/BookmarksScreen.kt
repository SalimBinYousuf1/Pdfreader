package com.example.feature.bookmarks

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.FileRepository
import com.example.domain.model.BookmarkItem
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.pdf.ShareHelper
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.EmptyBookmarksIllustration
import com.example.ui.components.EmptyState
import com.example.ui.components.FileInfoDialog
import com.example.ui.components.KebabMenuItem
import com.example.ui.components.PdfIconTile
import com.example.ui.components.SaWLimKebabMenu
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileRaised
import com.example.util.Formatters
import com.example.util.safeStartActivity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BookmarksViewModel(
    private val bookmarkRepository: BookmarkRepository,
    private val fileRepository: FileRepository,
    private val shareHelper: ShareHelper
) : ViewModel() {

    val bookmarks: StateFlow<List<BookmarkItem>> = bookmarkRepository.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun removeBookmark(id: Long) {
        viewModelScope.launch { bookmarkRepository.removeBookmark(id) }
    }

    suspend fun getFile(uri: String): FileItem? = fileRepository.getByUri(uri)

    suspend fun buildShareIntent(item: BookmarkItem) =
        shareHelper.buildShareIntent(item.uri, item.fileName, DocType.Pdf.mimeType)

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BookmarksViewModel(
                bookmarkRepository = container.bookmarkRepository,
                fileRepository = container.fileRepository,
                shareHelper = container.shareHelper
            ) as T
        }
    }
}

@Composable
fun BookmarksRoute(
    viewModel: BookmarksViewModel,
    onOpenBookmark: (String, Int) -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeMenuId by remember { mutableStateOf<Long?>(null) }
    var infoFile by remember { mutableStateOf<FileItem?>(null) }

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SaWLimSnackbarHost(snackbarHostState) },
        bottomBar = {
            AppBottomNav(
                selectedTab = BottomNavTab.BOOKMARKS,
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
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = SaWLimDimens.ScreenHorizontalPadding)
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.bookmarks_title),
                    style = SaWLimTextStyles.LargeTitle
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.bookmarks_subtitle),
                    style = SaWLimTextStyles.Subtitle
                )
                Spacer(Modifier.height(20.dp))

                if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            illustration = { EmptyBookmarksIllustration() },
                            title = stringResource(R.string.empty_bookmarks_title),
                            body = stringResource(R.string.empty_bookmarks_body)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(SaWLimDimens.ListGap)
                    ) {
                        items(bookmarks, key = { it.id }) { item ->
                            val dateStr = Formatters.formatRelativeDate(context, item.createdAt)
                            val meta = stringResource(R.string.bookmarks_row_meta, item.pageIndex + 1, dateStr)
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 72.dp)
                                        .tactileRaised(cornerRadius = SaWLimDimens.CardRadius, elevation = 7.dp)
                                        .clickable {
                                            if (!item.available) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(context.getString(R.string.file_unavailable_prompt))
                                                }
                                            } else {
                                                onOpenBookmark(item.uri, item.pageIndex)
                                            }
                                        }
                                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PdfIconTile(size = SaWLimDimens.FileIconRowSize, variant = DocType.Pdf)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.fileName,
                                            style = SaWLimTextStyles.CardTitle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = meta,
                                            style = SaWLimTextStyles.Caption,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { activeMenuId = item.id },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.MoreVert,
                                            contentDescription = stringResource(R.string.cd_more),
                                            tint = SaWLimColors.TextSecondary
                                        )
                                    }
                                }
                                SaWLimKebabMenu(
                                    expanded = activeMenuId == item.id,
                                    items = listOf(
                                        KebabMenuItem(
                                            stringResource(R.string.menu_remove_bookmark),
                                            Icons.Outlined.BookmarkRemove
                                        ) { viewModel.removeBookmark(item.id) },
                                        KebabMenuItem(
                                            stringResource(R.string.menu_share),
                                            Icons.Outlined.Share
                                        ) {
                                            scope.launch {
                                                val intent = viewModel.buildShareIntent(item)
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
                                        KebabMenuItem(
                                            stringResource(R.string.menu_file_info),
                                            Icons.Outlined.Info
                                        ) {
                                            scope.launch {
                                                infoFile = viewModel.getFile(item.uri)
                                            }
                                        }
                                    ),
                                    onDismiss = { activeMenuId = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    infoFile?.let { file ->
        FileInfoDialog(file = file, onDismiss = { infoFile = null })
    }
}

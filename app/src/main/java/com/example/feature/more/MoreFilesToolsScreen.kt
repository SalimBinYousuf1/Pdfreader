package com.example.feature.more

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DocType
import com.example.domain.model.ToolType
import com.example.ui.components.AppBottomNav
import com.example.ui.components.AuroraBackground
import com.example.ui.components.BottomNavTab
import com.example.ui.components.CircleIconButton
import com.example.ui.components.PdfIconTile
import com.example.ui.components.SaWLimSearchBar
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.util.safeLaunch
import kotlinx.coroutines.launch

@Composable
fun MoreFilesToolsScreen(
    onBack: () -> Unit,
    onSeeAllTools: () -> Unit,
    onSelectTool: (ToolType) -> Unit,
    onPickedCloudFile: (Uri) -> Unit,
    onSharePickedFile: suspend (Uri) -> Boolean,
    onOpenPremium: () -> Unit,
    onSelectBottomTab: (BottomNavTab) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val cloudOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickedCloudFile(uri)
    }

    val shareOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = onSharePickedFile(uri)
                if (!ok) {
                    snackbarHostState.showSnackbar(context.getString(R.string.error_no_share_app))
                }
            }
        }
    }

    val query = searchQuery.trim().lowercase()
    fun matches(label: String): Boolean = query.isEmpty() || label.lowercase().contains(query)

    Scaffold(
        containerColor = SaWLimColors.Background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SaWLimSnackbarHost(snackbarHostState) },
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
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
                        text = stringResource(R.string.more_tools_title),
                        style = SaWLimTextStyles.TopBarTitle
                    )
                    CircleIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        onClick = { showSearch = !showSearch }
                    )
                }

                if (showSearch) {
                    Spacer(Modifier.height(10.dp))
                    SaWLimSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = stringResource(R.string.files_search_placeholder)
                    )
                }

                // Section: File Converters
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.more_section_converters),
                        style = SaWLimTextStyles.SectionTitle
                    )
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onSeeAllTools)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.action_see_all), style = SaWLimTextStyles.ActionLink)
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = SaWLimColors.GradientEnd,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (matches("pdf to word")) {
                        SmallToolTile(
                            label = stringResource(R.string.converter_pdf_to_word),
                            basicBadge = null,
                            iconContent = { PdfIconTile(size = 28.dp, variant = DocType.Pdf) },
                            onClick = { onSelectTool(ToolType.PDF_TO_WORD) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("word to pdf")) {
                        SmallToolTile(
                            label = stringResource(R.string.converter_word_to_pdf),
                            basicBadge = stringResource(R.string.label_basic),
                            iconContent = { PdfIconTile(size = 28.dp, variant = DocType.Docx) },
                            onClick = { onSelectTool(ToolType.WORD_TO_PDF) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("excel to pdf")) {
                        SmallToolTile(
                            label = stringResource(R.string.converter_excel_to_pdf),
                            basicBadge = stringResource(R.string.label_basic),
                            iconContent = { PdfIconTile(size = 28.dp, variant = DocType.Xlsx) },
                            onClick = { onSelectTool(ToolType.EXCEL_TO_PDF) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("image to pdf")) {
                        SmallToolTile(
                            label = stringResource(R.string.converter_image_to_pdf),
                            basicBadge = null,
                            iconContent = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SaWLimColors.ProtectOrange),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Image,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            onClick = { onSelectTool(ToolType.IMAGE_TO_PDF) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Section: Utilities
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.more_section_utilities),
                    style = SaWLimTextStyles.SectionTitle
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (matches("compress")) {
                        SmallIconToolTile(
                            label = stringResource(R.string.utility_compress),
                            icon = Icons.Outlined.ArrowDownward,
                            tint = SaWLimColors.CompressViolet,
                            onClick = { onSelectTool(ToolType.COMPRESS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("extract")) {
                        SmallIconToolTile(
                            label = stringResource(R.string.utility_extract),
                            icon = Icons.Outlined.Inventory2,
                            tint = SaWLimColors.ImageBlue,
                            onClick = { onSelectTool(ToolType.SPLIT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("protect")) {
                        SmallIconToolTile(
                            label = stringResource(R.string.utility_protect),
                            icon = Icons.Outlined.Lock,
                            tint = SaWLimColors.XlsxGreen,
                            onClick = { onSelectTool(ToolType.PROTECT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("unlock")) {
                        SmallIconToolTile(
                            label = stringResource(R.string.utility_unlock),
                            icon = Icons.Outlined.LockOpen,
                            tint = SaWLimColors.CompressViolet,
                            onClick = { onSelectTool(ToolType.UNLOCK) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Section: Cloud & Share
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.more_section_cloud),
                    style = SaWLimTextStyles.SectionTitle
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val mimeFilter = arrayOf("application/pdf", "application/x-pdf", "text/plain", DocType.Docx.mimeType, DocType.Xlsx.mimeType)
                    val launchPickerError: () -> Unit = {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.error_no_file_picker)) }
                    }
                    if (matches("drive")) {
                        SmallToolTile(
                            label = stringResource(R.string.cloud_drive),
                            basicBadge = null,
                            iconContent = {
                                Image(
                                    painter = painterResource(R.drawable.ic_brand_drive),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp)
                                )
                            },
                            onClick = { cloudOpenLauncher.safeLaunch(mimeFilter, launchPickerError) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("dropbox")) {
                        SmallToolTile(
                            label = stringResource(R.string.cloud_dropbox),
                            basicBadge = null,
                            iconContent = {
                                Image(
                                    painter = painterResource(R.drawable.ic_brand_dropbox),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp)
                                )
                            },
                            onClick = { cloudOpenLauncher.safeLaunch(mimeFilter, launchPickerError) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("onedrive")) {
                        SmallToolTile(
                            label = stringResource(R.string.cloud_onedrive),
                            basicBadge = null,
                            iconContent = {
                                Image(
                                    painter = painterResource(R.drawable.ic_brand_onedrive),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp)
                                )
                            },
                            onClick = { cloudOpenLauncher.safeLaunch(mimeFilter, launchPickerError) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (matches("share")) {
                        SmallIconToolTile(
                            label = stringResource(R.string.cloud_share),
                            icon = Icons.Outlined.Share,
                            tint = SaWLimColors.TextSecondary,
                            onClick = { shareOpenLauncher.safeLaunch(arrayOf("*/*"), launchPickerError) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Bottom Premium Features Card
                Spacer(Modifier.height(24.dp))
                val cardShape = RoundedCornerShape(SaWLimDimens.CardRadius)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                        .shadow(6.dp, cardShape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
                        .clip(cardShape)
                        .background(SaWLimColors.Surface)
                        .clickable(onClick = onOpenPremium)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SaWLimColors.CrownCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = SaWLimColors.CrownGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.premium_card_title),
                            style = SaWLimTextStyles.SectionTitle.copy(fontSize = 15.sp)
                        )
                        Text(
                            text = stringResource(R.string.premium_card_subtitle),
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

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SmallIconToolTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SmallToolTile(
        label = label,
        basicBadge = null,
        iconContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(28.dp)
            )
        },
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
private fun SmallToolTile(
    label: String,
    basicBadge: String?,
    iconContent: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(SaWLimDimens.SmallTileRadius)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 110.dp)
            .shadow(5.dp, shape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
            .clip(shape)
            .background(SaWLimColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        iconContent()
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            style = SaWLimTextStyles.ToolbarLabel.copy(lineHeight = 15.sp),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (basicBadge != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = basicBadge,
                style = SaWLimTextStyles.Caption.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = SaWLimColors.TextTertiary
                ),
                maxLines = 1
            )
        }
    }
}

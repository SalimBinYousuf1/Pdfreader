package com.example.feature.edit

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.EditorPageSlot
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.PdfPageSource
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileRaised
import java.util.Locale

@Composable
fun ProPageOrganizerGrid(
    pageSlots: List<EditorPageSlot>,
    thumbnails: Map<String, Bitmap?>,
    currentPageIndex: Int,
    selectionMode: Boolean,
    selectedIndices: Set<Int>,
    onToggleSelectionMode: () -> Unit,
    onToggleSelectPage: (Int) -> Unit,
    onRotateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onExtractSelected: () -> Unit,
    onOpenWatermark: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onSwapPages: (Int, Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onInsertPage: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Organizer Header Toolbar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .tactileRaised(cornerRadius = 16.dp, elevation = 6.dp)
                .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pro_organizer_title),
                        style = SaWLimTextStyles.SectionTitle,
                        color = SaWLimColors.TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.pro_organizer_subtitle, pageSlots.size),
                        style = SaWLimTextStyles.Caption,
                        color = SaWLimColors.TextSecondary
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SaWLimColors.PrimaryGradient)
                        .clickable(onClick = onClose)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("organizer_done_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.action_done),
                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OrganizerActionChip(
                    label = stringResource(R.string.pro_select_pages),
                    icon = Icons.Outlined.CheckBox,
                    active = selectionMode,
                    onClick = onToggleSelectionMode,
                    testTag = "organizer_select_mode"
                )
                OrganizerActionChip(
                    label = stringResource(R.string.pro_watermark_title),
                    icon = Icons.Outlined.Layers,
                    active = false,
                    onClick = onOpenWatermark,
                    testTag = "organizer_watermark"
                )
                OrganizerActionChip(
                    label = stringResource(R.string.pro_insert_page),
                    icon = Icons.Outlined.AddBox,
                    active = false,
                    onClick = onInsertPage,
                    testTag = "organizer_insert_page"
                )
            }
        }

        // Page Thumbnail Cards Grid
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(pageSlots, key = { _, slot -> slot.id }) { index, slot ->
                val isCurrent = index == currentPageIndex
                val isSelected = index in selectedIndices
                val bmp = thumbnails[slot.id]

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactileRaised(
                            cornerRadius = 14.dp,
                            elevation = if (isSelected || isCurrent) 7.dp else 4.dp
                        )
                        .border(
                            width = when {
                                isSelected -> 2.dp
                                isCurrent -> 1.5.dp
                                else -> 1.dp
                            },
                            color = when {
                                isSelected -> SaWLimColors.SelectionBlue
                                isCurrent -> SaWLimColors.GradientEnd
                                else -> SaWLimColors.Divider
                            },
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(8.dp)
                        .testTag("organizer_card_$index"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .clickable {
                                if (selectionMode) onToggleSelectPage(index) else onSelectPage(index)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.page_announcement, index + 1, pageSlots.size),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val blank = slot.source as? PdfPageSource.Blank
                            val tmpl = blank?.template ?: PageBackgroundTemplate.BLANK
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(Color.White)
                                if (tmpl == PageBackgroundTemplate.LINED) {
                                    var y = size.height * 0.14f
                                    while (y < size.height * 0.9f) {
                                        drawLine(Color(0xFFDCE2EE), Offset(12f, y), Offset(size.width - 12f, y), 1f)
                                        y += size.height * 0.08f
                                    }
                                } else if (tmpl == PageBackgroundTemplate.GRID) {
                                    val s = size.width / 10f
                                    var x = s
                                    while (x < size.width) {
                                        drawLine(Color(0xFFE2E6EE), Offset(x, 0f), Offset(x, size.height), 1f)
                                        x += s
                                    }
                                    var y = s
                                    while (y < size.height) {
                                        drawLine(Color(0xFFE2E6EE), Offset(0f, y), Offset(size.width, y), 1f)
                                        y += s
                                    }
                                }
                            }
                        }

                        // Zero-padded tabular page index badge
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        isSelected -> SaWLimColors.SelectionBlue
                                        isCurrent -> SaWLimColors.GradientEnd
                                        else -> SaWLimColors.PageMuted
                                    }
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d", index + 1),
                                color = Color.White,
                                style = SaWLimTextStyles.MonoCaption.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            )
                        }

                        if (selectionMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) SaWLimColors.SelectionBlue else Color.White.copy(alpha = 0.88f))
                                    .border(1.5.dp, if (isSelected) SaWLimColors.SelectionBlue else SaWLimColors.TextSecondary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        } else if (slot.rotationDelta != 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.7f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${slot.rotationDelta}°",
                                    color = Color.White,
                                    style = SaWLimTextStyles.MonoCaption.copy(fontSize = 10.sp)
                                )
                            }
                        }
                    }

                    // Single Page Action Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (index > 0) onSwapPages(index, index - 1) },
                            enabled = index > 0,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.edit_move_page_left),
                                tint = if (index > 0) SaWLimColors.TextPrimary else SaWLimColors.Divider,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRotatePage(index) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.RotateRight,
                                contentDescription = stringResource(R.string.edit_rotate_page),
                                tint = SaWLimColors.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDuplicatePage(index) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.edit_duplicate_page),
                                tint = SaWLimColors.TextPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeletePage(index) },
                            enabled = pageSlots.size > 1,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.edit_delete_page),
                                tint = if (pageSlots.size > 1) SaWLimColors.PdfRed else SaWLimColors.Divider,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { if (index < pageSlots.lastIndex) onSwapPages(index, index + 1) },
                            enabled = index < pageSlots.lastIndex,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.edit_move_page_right),
                                tint = if (index < pageSlots.lastIndex) SaWLimColors.TextPrimary else SaWLimColors.Divider,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Batch Selection Bottom Action Bar
        AnimatedVisibility(visible = selectionMode && selectedIndices.isNotEmpty()) {
            val canDelete = selectedIndices.size < pageSlots.size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .tactileRaised(cornerRadius = 16.dp, elevation = 8.dp)
                    .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OrganizerActionChip(
                    label = stringResource(R.string.tool_rotate),
                    icon = Icons.AutoMirrored.Rounded.RotateRight,
                    active = false,
                    onClick = onRotateSelected,
                    modifier = Modifier.weight(1f),
                    testTag = "organizer_batch_rotate"
                )
                OrganizerActionChip(
                    label = stringResource(R.string.pro_extract_selected, selectedIndices.size),
                    icon = Icons.Outlined.FileUpload,
                    active = true,
                    onClick = onExtractSelected,
                    modifier = Modifier.weight(1.25f),
                    testTag = "organizer_batch_extract"
                )
                OrganizerActionChip(
                    label = stringResource(R.string.action_remove),
                    icon = Icons.Outlined.DeleteOutline,
                    active = false,
                    tintOverride = if (canDelete) SaWLimColors.PdfRed else SaWLimColors.TextTertiary,
                    onClick = onDeleteSelected,
                    enabled = canDelete,
                    modifier = Modifier.weight(1f),
                    testTag = "organizer_batch_delete"
                )
            }
        }
    }
}

@Composable
private fun OrganizerActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    testTag: String? = null
) {
    val contentTint = tintOverride ?: if (active) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary
    Row(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .tactileRaised(
                cornerRadius = 11.dp,
                pressed = active,
                elevation = 4.dp,
                backgroundColor = if (active) SaWLimColors.PromoBannerStart else SaWLimColors.Surface
            )
            .border(
                width = 1.dp,
                color = if (active) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                shape = RoundedCornerShape(11.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        Icon(icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
            color = contentTint,
            maxLines = 1
        )
    }
}

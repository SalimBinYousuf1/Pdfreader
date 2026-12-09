package com.example.feature.edit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.StrikethroughS
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.TextAlignMode
import com.example.ui.components.KebabMenuItem
import com.example.ui.components.SaWLimKebabMenu
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileInset
import com.example.ui.theme.tactileRaised
import java.util.Locale
import kotlin.math.abs

@Composable
fun ProEditorTopBar(
    fileName: String,
    hasUnsaved: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    zoomScale: Float,
    isSearchOpen: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onResetZoom: () -> Unit,
    onSave: () -> Unit,
    menuExpanded: Boolean,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onOpenWatermark: () -> Unit,
    onClearAll: () -> Unit,
    onOpenAnnotate: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .tactileRaised(cornerRadius = 21.dp, elevation = 5.dp)
                .clickable(onClick = onBack)
                .testTag("editor_back_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = SaWLimColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fileName,
                style = SaWLimTextStyles.Body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                color = SaWLimColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasUnsaved) {
                Text(
                    text = stringResource(R.string.pro_unsaved_badge),
                    style = SaWLimTextStyles.MonoCaption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    color = SaWLimColors.GradientEnd
                )
            }
        }

        if (zoomScale > 1.05f) {
            Row(
                modifier = Modifier
                    .tactileRaised(cornerRadius = 12.dp, elevation = 4.dp)
                    .clickable(onClick = onResetZoom)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("editor_zoom_reset"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    Icons.Rounded.ZoomOutMap,
                    contentDescription = stringResource(R.string.edit_zoom_fit),
                    tint = SaWLimColors.TextPrimary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    "${(zoomScale * 100).toInt()}%",
                    style = SaWLimTextStyles.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
                    color = SaWLimColors.TextPrimary
                )
            }
        }

        Box(
            modifier = Modifier
                .size(38.dp)
                .tactileRaised(cornerRadius = 12.dp, pressed = isSearchOpen, elevation = 4.dp)
                .clickable(onClick = onToggleSearch)
                .testTag("editor_find_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = stringResource(R.string.pro_find_action),
                tint = if (isSearchOpen) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                modifier = Modifier.size(19.dp)
            )
        }

        IconButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier
                .size(36.dp)
                .alpha(if (canUndo) 1f else 0.35f)
                .testTag("editor_undo_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.action_undo), tint = SaWLimColors.TextPrimary)
        }

        IconButton(
            onClick = onRedo,
            enabled = canRedo,
            modifier = Modifier
                .size(36.dp)
                .alpha(if (canRedo) 1f else 0.35f)
                .testTag("editor_redo_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = stringResource(R.string.action_redo), tint = SaWLimColors.TextPrimary)
        }

        Box(
            modifier = Modifier
                .height(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SaWLimColors.PrimaryGradient)
                .clickable(onClick = onSave)
                .padding(horizontal = 13.dp)
                .testTag("editor_save_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.action_save),
                color = Color.White,
                style = SaWLimTextStyles.ButtonLabel.copy(fontSize = 12.5.sp)
            )
        }

        Box {
            IconButton(
                onClick = onToggleMenu,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("editor_more_button")
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.cd_more), tint = SaWLimColors.TextPrimary)
            }
            SaWLimKebabMenu(
                expanded = menuExpanded,
                onDismiss = onDismissMenu,
                items = listOf(
                    KebabMenuItem(stringResource(R.string.pro_watermark_title), Icons.Outlined.Layers, onOpenWatermark),
                    KebabMenuItem(stringResource(R.string.annotations_title), Icons.Outlined.Draw, onOpenAnnotate),
                    KebabMenuItem(stringResource(R.string.action_clear), Icons.Outlined.DeleteOutline, onClearAll)
                )
            )
        }
    }
}

@Composable
fun FindAndRedactBar(
    visible: Boolean,
    query: String,
    matchCount: Int,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onHighlightAll: () -> Unit,
    onRedactAll: () -> Unit,
    onClose: () -> Unit
) {
    AnimatedVisibility(visible = visible) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .tactileRaised(cornerRadius = 14.dp, elevation = 6.dp)
                .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .tactileInset(cornerRadius = 10.dp, depth = 4.dp)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.pro_find_placeholder),
                            style = SaWLimTextStyles.Caption,
                            color = SaWLimColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = SaWLimTextStyles.Body.copy(fontSize = 13.5.sp, color = SaWLimColors.TextPrimary),
                        cursorBrush = SolidColor(SaWLimColors.GradientEnd),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_find_input")
                    )
                }

                val counterText = when {
                    query.trim().length < 2 -> ""
                    matchCount == 0 -> stringResource(R.string.pro_find_no_matches)
                    else -> stringResource(R.string.pro_find_match_count, (activeIndex + 1).coerceAtLeast(1), matchCount)
                }
                if (counterText.isNotEmpty()) {
                    Text(
                        text = counterText,
                        style = SaWLimTextStyles.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (matchCount > 0) SaWLimColors.TextPrimary else SaWLimColors.TextSecondary
                    )
                }

                IconButton(
                    onClick = onPrev,
                    enabled = matchCount > 0,
                    modifier = Modifier
                        .size(32.dp)
                        .alpha(if (matchCount > 0) 1f else 0.35f)
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.cd_prev_page), tint = SaWLimColors.TextPrimary)
                }
                IconButton(
                    onClick = onNext,
                    enabled = matchCount > 0,
                    modifier = Modifier
                        .size(32.dp)
                        .alpha(if (matchCount > 0) 1f else 0.35f)
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.cd_next_page), tint = SaWLimColors.TextPrimary)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_cancel), tint = SaWLimColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            if (query.trim().length >= 2 && matchCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .tactileRaised(cornerRadius = 10.dp, elevation = 3.dp)
                            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onHighlightAll)
                            .testTag("editor_find_highlight_all"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.pro_find_highlight_all),
                            style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                            color = SaWLimColors.TextPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .tactileRaised(cornerRadius = 10.dp, elevation = 3.dp)
                            .border(1.dp, SaWLimColors.PdfRed.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onRedactAll)
                            .testTag("editor_find_redact_all"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.pro_find_redact_all),
                            style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                            color = SaWLimColors.PdfRed
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContextualStatusBanner(
    state: ProEditorUiState,
    onCancelPending: () -> Unit
) {
    val bannerText = when {
        state.pendingPlacement != null -> stringResource(R.string.pro_tap_to_place)
        state.activeTool == ProEditorTool.EDIT_PDF_TEXT -> {
            if (state.detectedTextSpans.isNotEmpty()) stringResource(R.string.pro_edit_text_hint)
            else stringResource(R.string.pro_edit_text_empty_hint)
        }
        state.activeTool == ProEditorTool.WHITEOUT || state.activeTool == ProEditorTool.REDACT -> {
            stringResource(R.string.pro_drag_cover_hint)
        }
        else -> null
    }
    AnimatedVisibility(visible = bannerText != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .tactileRaised(
                    cornerRadius = 12.dp,
                    elevation = 4.dp,
                    backgroundColor = if (state.pendingPlacement != null) SaWLimColors.PromoBannerStart else SaWLimColors.Surface
                )
                .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = bannerText.orEmpty(),
                style = SaWLimTextStyles.Caption.copy(fontSize = 11.5.sp),
                color = if (state.pendingPlacement != null) SaWLimColors.GradientEnd else SaWLimColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.pendingPlacement != null) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold),
                    color = SaWLimColors.GradientEnd,
                    modifier = Modifier
                        .clickable(onClick = onCancelPending)
                        .padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
fun PageNavStrip(
    currentPage: Int,
    totalPages: Int,
    zoomScale: Float,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenOrganizer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrev,
            enabled = currentPage > 0,
            modifier = Modifier
                .size(34.dp)
                .alpha(if (currentPage > 0) 1f else 0.35f)
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.cd_prev_page), tint = SaWLimColors.TextPrimary)
        }
        Row(
            modifier = Modifier
                .tactileRaised(cornerRadius = 14.dp, elevation = 5.dp)
                .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenOrganizer)
                .padding(horizontal = 12.dp, vertical = 5.dp)
                .testTag("editor_page_pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.GridView, contentDescription = null, tint = SaWLimColors.GradientEnd, modifier = Modifier.size(14.dp))
            Text(
                text = "${currentPage + 1} / $totalPages",
                style = SaWLimTextStyles.MonoCaption.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
                color = SaWLimColors.TextPrimary
            )
            if (zoomScale > 1.05f) {
                Text(
                    text = "• ${(zoomScale * 100).toInt()}%",
                    style = SaWLimTextStyles.MonoCaption,
                    color = SaWLimColors.TextSecondary
                )
            }
        }
        IconButton(
            onClick = onNext,
            enabled = currentPage < totalPages - 1,
            modifier = Modifier
                .size(34.dp)
                .alpha(if (currentPage < totalPages - 1) 1f else 0.35f)
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = stringResource(R.string.cd_next_page), tint = SaWLimColors.TextPrimary)
        }
    }
}

@Composable
fun ProPropertyInspector(
    state: ProEditorUiState,
    onSelectColor: (Long) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onUpdateTextStyle: ((ProTextStyleState) -> ProTextStyleState) -> Unit,
    onNudge: (Float, Float) -> Unit,
    onToggleSnap: () -> Unit
) {
    val selected = state.annotations.firstOrNull { it.id == state.selectedAnnotationId }
    val showTextControls = selected is StagedAnnotation.FreeText ||
        state.activeTool == ProEditorTool.EDIT_PDF_TEXT ||
        state.activeTool == ProEditorTool.ADD_TEXT
    val showShapeControls = selected is StagedAnnotation.Shape || state.activeTool == ProEditorTool.SHAPE
    val showStrokeThickness = selected is StagedAnnotation.InkStroke ||
        selected is StagedAnnotation.Shape ||
        state.activeTool == ProEditorTool.PEN ||
        state.activeTool == ProEditorTool.MARKER ||
        state.activeTool == ProEditorTool.SHAPE

    val selectedOpacity: Float? = when (selected) {
        is StagedAnnotation.InkStroke -> selected.opacity
        is StagedAnnotation.Highlight -> selected.opacity
        is StagedAnnotation.Shape -> selected.opacity
        is StagedAnnotation.FreeText -> selected.opacity
        is StagedAnnotation.EmbeddedImage -> selected.opacity
        is StagedAnnotation.Stamp -> selected.opacity
        else -> null
    }
    val selectedBounds: NormRect? = when (selected) {
        is StagedAnnotation.Highlight -> selected.rect.normalized()
        is StagedAnnotation.Underline -> selected.rect.normalized()
        is StagedAnnotation.Strikeout -> selected.rect.normalized()
        is StagedAnnotation.Shape -> selected.rect.normalized()
        is StagedAnnotation.FreeText -> selected.rect.normalized()
        is StagedAnnotation.StickyNote -> selected.rect.normalized()
        is StagedAnnotation.EmbeddedImage -> selected.rect.normalized()
        is StagedAnnotation.Redaction -> selected.rect.normalized()
        is StagedAnnotation.Stamp -> selected.rect.normalized()
        is StagedAnnotation.InkStroke -> if (selected.points.isEmpty()) null else NormRect(
            selected.points.minOf { it.x },
            selected.points.minOf { it.y },
            selected.points.maxOf { it.x },
            selected.points.maxOf { it.y }
        )
        null -> null
    }

    val palette = listOf(0xFFE8193CL, 0xFFFF7A2FL, 0xFFFFC93CL, 0xFF16A34AL, 0xFF3A8DFFL, 0xFF7C5CFFL, 0xFF111118L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .tactileRaised(cornerRadius = 14.dp, elevation = 5.dp)
            .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            palette.forEach { argb ->
                val isSel = state.selectedColorArgb == argb
                Box(
                    modifier = Modifier
                        .size(25.dp)
                        .clip(CircleShape)
                        .border(if (isSel) 2.dp else 1.dp, if (isSel) SaWLimColors.TextPrimary else SaWLimColors.Divider, CircleShape)
                        .clickable { onSelectColor(argb) }
                        .padding(3.dp)
                ) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(argb.toInt())))
                }
            }

            if (showStrokeThickness) {
                Spacer(Modifier.width(2.dp))
                listOf(0.0035f to 5.dp, 0.0065f to 8.dp, 0.012f to 11.dp, 0.020f to 14.dp).forEach { (normW, dotDp) ->
                    val active = abs(state.strokeWidthNorm - normW) < 0.002f
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (active) SaWLimColors.PromoBannerStart else Color.Transparent)
                            .clickable { onStrokeWidthChange(normW) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.size(dotDp).clip(CircleShape).background(if (active) SaWLimColors.GradientEnd else SaWLimColors.TextSecondary))
                    }
                }
            }

            Spacer(Modifier.width(2.dp))
            StyleToggleChip(state.snapGuidesEnabled, onToggleSnap) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Outlined.Straighten, contentDescription = null, modifier = Modifier.size(13.dp))
                    Text(
                        text = stringResource(R.string.pro_snap_guides),
                        style = SaWLimTextStyles.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        if (selectedBounds != null) {
            HorizontalDivider(color = SaWLimColors.Divider.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(
                        Locale.US,
                        "X:%.2f Y:%.2f  W:%.2f H:%.2f",
                        selectedBounds.left,
                        selectedBounds.top,
                        selectedBounds.width,
                        selectedBounds.height
                    ),
                    style = SaWLimTextStyles.MonoCaption.copy(fontSize = 10.5.sp),
                    color = SaWLimColors.TextSecondary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pro_nudge_label),
                        style = SaWLimTextStyles.Caption.copy(fontSize = 10.5.sp),
                        color = SaWLimColors.TextTertiary
                    )
                    NudgeButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Nudge left") { onNudge(-0.005f, 0f) }
                    NudgeButton(Icons.Rounded.KeyboardArrowUp, "Nudge up") { onNudge(0f, -0.005f) }
                    NudgeButton(Icons.Rounded.KeyboardArrowDown, "Nudge down") { onNudge(0f, 0.005f) }
                    NudgeButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Nudge right") { onNudge(0.005f, 0f) }
                }
            }
        }

        if (selectedOpacity != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.pro_opacity_label),
                    style = SaWLimTextStyles.Caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = SaWLimColors.TextSecondary
                )
                val maxRange = if (selected is StagedAnnotation.Highlight) 0.85f else 1f
                Slider(
                    value = selectedOpacity.coerceIn(0.1f, maxRange),
                    onValueChange = onOpacityChange,
                    valueRange = 0.1f..maxRange,
                    colors = SliderDefaults.colors(
                        thumbColor = SaWLimColors.GradientEnd,
                        activeTrackColor = SaWLimColors.GradientEnd,
                        inactiveTrackColor = SaWLimColors.Divider
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                )
                Text(
                    text = "${(selectedOpacity * 100).toInt()}%",
                    style = SaWLimTextStyles.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
                    color = SaWLimColors.TextPrimary
                )
            }
        }

        if (showTextControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StyleToggleChip(state.textStyle.isBold, { onUpdateTextStyle { it.copy(isBold = !it.isBold) } }) {
                    Icon(Icons.Outlined.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp))
                }
                StyleToggleChip(state.textStyle.isItalic, { onUpdateTextStyle { it.copy(isItalic = !it.isItalic) } }) {
                    Icon(Icons.Outlined.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp))
                }
                StyleToggleChip(state.textStyle.isUnderline, { onUpdateTextStyle { it.copy(isUnderline = !it.isUnderline) } }) {
                    Icon(Icons.Outlined.FormatUnderlined, contentDescription = "Underline", modifier = Modifier.size(16.dp))
                }
                StyleToggleChip(state.textStyle.isStrikethrough, { onUpdateTextStyle { it.copy(isStrikethrough = !it.isStrikethrough) } }) {
                    Icon(Icons.Outlined.StrikethroughS, contentDescription = stringResource(R.string.cd_strikethrough), modifier = Modifier.size(16.dp))
                }
                StyleToggleChip(state.textStyle.align == TextAlignMode.START, { onUpdateTextStyle { it.copy(align = TextAlignMode.START) } }) {
                    Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, contentDescription = "Align Left", modifier = Modifier.size(16.dp))
                }
                StyleToggleChip(state.textStyle.align == TextAlignMode.CENTER, { onUpdateTextStyle { it.copy(align = TextAlignMode.CENTER) } }) {
                    Icon(Icons.Outlined.FormatAlignCenter, contentDescription = "Align Center", modifier = Modifier.size(16.dp))
                }
                StyleToggleChip(state.textStyle.align == TextAlignMode.END, { onUpdateTextStyle { it.copy(align = TextAlignMode.END) } }) {
                    Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, contentDescription = "Align Right", modifier = Modifier.size(16.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .tactileInset(cornerRadius = 10.dp, depth = 3.dp)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "A-",
                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold),
                        color = SaWLimColors.TextPrimary,
                        modifier = Modifier
                            .clickable { onUpdateTextStyle { it.copy(fontSizePt = (it.fontSizePt - 2f).coerceAtLeast(8f)) } }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "${state.textStyle.fontSizePt.toInt()}pt",
                        style = SaWLimTextStyles.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
                        color = SaWLimColors.GradientEnd
                    )
                    Text(
                        text = "A+",
                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold),
                        color = SaWLimColors.TextPrimary,
                        modifier = Modifier
                            .clickable { onUpdateTextStyle { it.copy(fontSizePt = (it.fontSizePt + 2f).coerceAtMost(42f)) } }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                StyleToggleChip(state.textStyle.hasWhiteBackground, { onUpdateTextStyle { it.copy(hasWhiteBackground = !it.hasWhiteBackground) } }) {
                    Text(
                        stringResource(R.string.pro_bg_patch),
                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }

        if (showShapeControls) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    ShapeKind.RECTANGLE to stringResource(R.string.shape_rectangle),
                    ShapeKind.ELLIPSE to stringResource(R.string.shape_ellipse),
                    ShapeKind.LINE to stringResource(R.string.shape_line),
                    ShapeKind.ARROW to stringResource(R.string.pro_shape_arrow),
                    ShapeKind.CHECKMARK to stringResource(R.string.pro_shape_check),
                    ShapeKind.CROSS to stringResource(R.string.pro_shape_cross)
                ).forEach { (kind, label) ->
                    val active = state.activeShapeKind == kind
                    StyleToggleChip(active, { onSelectShapeKind(kind) }) {
                        Text(
                            label,
                            style = SaWLimTextStyles.Caption.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }
                StyleToggleChip(state.activeShapeFilled, onToggleShapeFilled) {
                    Text(
                        stringResource(R.string.pro_shape_fill),
                        style = SaWLimTextStyles.Caption,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NudgeButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .tactileRaised(cornerRadius = 7.dp, elevation = 3.dp)
            .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDesc, tint = SaWLimColors.TextPrimary, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun StyleToggleChip(active: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .height(29.dp)
            .tactileRaised(
                cornerRadius = 9.dp,
                pressed = active,
                elevation = 3.dp,
                backgroundColor = if (active) SaWLimColors.PromoBannerStart else SaWLimColors.Surface
            )
            .border(
                width = 1.dp,
                color = if (active) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.LocalContentColor.let {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides if (active) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary
            ) {
                content()
            }
        }
    }
}

@Composable
fun ProBottomStudioDock(
    activeMode: EditorWorkspaceMode,
    activeTool: ProEditorTool,
    onSelectMode: (EditorWorkspaceMode) -> Unit,
    onSelectTool: (ProEditorTool) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tactileRaised(cornerRadius = 20.dp, elevation = 10.dp)
            .padding(top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .tactileInset(cornerRadius = 14.dp, depth = 4.dp)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                EditorWorkspaceMode.EDIT to R.string.segment_edit,
                EditorWorkspaceMode.MARKUP to R.string.pro_mode_markup,
                EditorWorkspaceMode.SIGN_FILL to R.string.pro_mode_sign_fill,
                EditorWorkspaceMode.PAGES to R.string.edit_page_actions
            ).forEach { (mode, labelRes) ->
                val selected = activeMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .then(if (selected) Modifier.background(SaWLimColors.PrimaryGradient) else Modifier)
                        .clickable { onSelectMode(mode) }
                        .testTag("editor_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(labelRes),
                        color = if (selected) Color.White else SaWLimColors.TextSecondary,
                        style = SaWLimTextStyles.Caption.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }

        val tools = when (activeMode) {
            EditorWorkspaceMode.EDIT -> listOf(
                Triple(ProEditorTool.SELECT, R.string.pro_tool_select, Icons.Outlined.NearMe),
                Triple(ProEditorTool.EDIT_PDF_TEXT, R.string.edit_edit_text, Icons.Outlined.EditNote),
                Triple(ProEditorTool.ADD_TEXT, R.string.pro_tool_add_text, Icons.Outlined.Title),
                Triple(ProEditorTool.ADD_IMAGE, R.string.tool_image, Icons.Outlined.Image),
                Triple(ProEditorTool.WHITEOUT, R.string.pro_tool_whiteout, Icons.Outlined.AutoFixHigh),
                Triple(ProEditorTool.REDACT, R.string.pro_tool_redact, Icons.Outlined.Shield)
            )
            EditorWorkspaceMode.MARKUP -> listOf(
                Triple(ProEditorTool.PEN, R.string.tool_draw, Icons.Outlined.Edit),
                Triple(ProEditorTool.MARKER, R.string.pro_tool_marker, Icons.Outlined.BorderColor),
                Triple(ProEditorTool.HIGHLIGHT, R.string.tool_highlight, Icons.Outlined.TextFields),
                Triple(ProEditorTool.UNDERLINE, R.string.tool_underline, Icons.Outlined.FormatUnderlined),
                Triple(ProEditorTool.STRIKEOUT, R.string.tool_strike, Icons.Outlined.StrikethroughS),
                Triple(ProEditorTool.SHAPE, R.string.tool_shapes, Icons.Outlined.CropSquare),
                Triple(ProEditorTool.STICKY_NOTE, R.string.tool_note, Icons.Outlined.ChatBubbleOutline)
            )
            EditorWorkspaceMode.SIGN_FILL -> listOf(
                Triple(ProEditorTool.SIGNATURE, R.string.segment_sign, Icons.Outlined.Draw),
                Triple(ProEditorTool.AUTOFILL_NAME, R.string.pro_autofill_name, Icons.Outlined.Badge),
                Triple(ProEditorTool.STAMP, R.string.pro_tool_stamp, Icons.Outlined.Verified),
                Triple(ProEditorTool.CHECKMARK, R.string.pro_shape_check, Icons.Outlined.Check),
                Triple(ProEditorTool.CROSS, R.string.pro_shape_cross, Icons.Outlined.Close),
                Triple(ProEditorTool.DATE_STAMP, R.string.pro_tool_date, Icons.Outlined.CalendarToday)
            )
            EditorWorkspaceMode.PAGES -> emptyList()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tools.forEach { (tool, labelRes, icon) ->
                val selected = activeTool == tool
                Column(
                    modifier = Modifier
                        .width(68.dp)
                        .tactileRaised(
                            cornerRadius = 12.dp,
                            pressed = selected,
                            elevation = 4.dp,
                            backgroundColor = if (selected) SaWLimColors.PromoBannerStart else SaWLimColors.Surface
                        )
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectTool(tool) }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("edit_tool_${tool.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        icon,
                        contentDescription = stringResource(labelRes),
                        tint = if (selected) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(labelRes),
                        style = SaWLimTextStyles.Caption.copy(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

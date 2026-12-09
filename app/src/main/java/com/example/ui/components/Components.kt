package com.example.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalAppThemeMode
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.SaWLimTheme
import com.example.ui.theme.tactileInset
import com.example.ui.theme.tactileRaised
import com.example.util.Formatters

@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            ) > 0f
        } catch (_: Throwable) {
            true
        }
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    showTrailingArrow: Boolean = false,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animationsEnabled = rememberAnimationsEnabled()
    val isNeu = LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && animationsEnabled) 0.98f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "gradient_btn_scale"
    )
    val shape = RoundedCornerShape(if (isNeu) 16.dp else 28.dp)
    val labelColor = if (isNeu) SaWLimColors.GradientEnd else Color.White

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .scale(scale)
            .height(SaWLimDimens.PrimaryButtonHeight)
            .alpha(if (enabled) 1f else 0.4f)
            .then(
                if (isNeu) {
                    Modifier.tactileRaised(
                        cornerRadius = 16.dp,
                        pressed = isPressed && enabled,
                        elevation = 8.dp
                    )
                } else {
                    Modifier
                        .shadow(
                            elevation = 10.dp,
                            shape = shape,
                            ambientColor = SaWLimColors.ShadowCoral,
                            spotColor = SaWLimColors.ShadowCoral
                        )
                        .clip(shape)
                        .background(SaWLimColors.PrimaryGradient)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = if (isNeu) SaWLimColors.GradientEnd else Color.White),
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = SaWLimTextStyles.ButtonLabel.copy(color = labelColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showTrailingArrow) {
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun PdfIconTile(
    size: Dp,
    variant: DocType = DocType.Pdf,
    modifier: Modifier = Modifier
) {
    val (mainColor, darkColor, badgeLabel) = when (variant) {
        DocType.Pdf -> Triple(SaWLimColors.PdfRed, SaWLimColors.PdfRedDark, "PDF")
        DocType.Docx -> Triple(SaWLimColors.DocxBlue, Color(0xFF1D4ED8), "W")
        DocType.Txt -> Triple(SaWLimColors.ImageBlue, Color(0xFF1E64D8), "TXT")
        DocType.Xlsx -> Triple(SaWLimColors.XlsxGreen, Color(0xFF147D4B), "X")
        DocType.Pptx -> Triple(SaWLimColors.PptxOrange, Color(0xFFD94F16), "P")
        DocType.Other -> Triple(SaWLimColors.CompressViolet, Color(0xFF5B3CE0), "DOC")
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val padX = w * 0.12f
            val padY = h * 0.08f
            val docW = w - padX * 2f
            val docH = h - padY * 2f
            val fold = docW * 0.28f
            val corner = docW * 0.14f

            val bodyPath = Path().apply {
                moveTo(padX + corner, padY)
                lineTo(padX + docW - fold, padY)
                lineTo(padX + docW, padY + fold)
                lineTo(padX + docW, padY + docH - corner)
                quadraticTo(padX + docW, padY + docH, padX + docW - corner, padY + docH)
                lineTo(padX + corner, padY + docH)
                quadraticTo(padX, padY + docH, padX, padY + docH - corner)
                lineTo(padX, padY + corner)
                quadraticTo(padX, padY, padX + corner, padY)
                close()
            }
            drawPath(path = bodyPath, color = mainColor)

            // Bottom edge stripe
            val stripeH = docH * 0.12f
            val stripePath = Path().apply {
                moveTo(padX, padY + docH - stripeH - corner * 0.3f)
                lineTo(padX + docW, padY + docH - stripeH - corner * 0.3f)
                lineTo(padX + docW, padY + docH - corner)
                quadraticTo(padX + docW, padY + docH, padX + docW - corner, padY + docH)
                lineTo(padX + corner, padY + docH)
                quadraticTo(padX, padY + docH, padX, padY + docH - corner)
                close()
            }
            drawPath(path = stripePath, color = darkColor)

            // Folded corner highlight
            val foldPath = Path().apply {
                moveTo(padX + docW - fold, padY)
                lineTo(padX + docW - fold, padY + fold - corner * 0.3f)
                quadraticTo(
                    padX + docW - fold,
                    padY + fold,
                    padX + docW - fold + corner * 0.3f,
                    padY + fold
                )
                lineTo(padX + docW, padY + fold)
                close()
            }
            drawPath(path = foldPath, color = Color.White.copy(alpha = 0.35f))
        }
        Text(
            text = badgeLabel,
            color = Color.White,
            fontSize = if (size >= 52.dp) 13.sp else 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = size * 0.18f)
        )
    }
}

@Composable
fun FileRow(
    file: FileItem,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = SaWLimDimens.FileIconRowSize,
    minHeight: Dp = 72.dp,
    showFavoriteStar: Boolean = true,
    customSubtitle: String? = null
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val metadataText = customSubtitle ?: Formatters.formatFileMetadata(
        context = context,
        sizeBytes = file.sizeBytes,
        timestampMillis = file.lastOpened ?: file.lastModified
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeight)
            .tactileRaised(
                cornerRadius = SaWLimDimens.CardRadius,
                pressed = isPressed,
                elevation = 7.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onOpen
            )
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            PdfIconTile(
                size = iconSize,
                variant = file.type
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = file.name,
                    style = SaWLimTextStyles.CardTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!file.available) {
                        Text(
                            text = stringResource(R.string.file_unavailable_badge) + " • ",
                            style = SaWLimTextStyles.Caption.copy(
                                color = SaWLimColors.PdfRed,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = metadataText,
                        style = SaWLimTextStyles.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showFavoriteStar) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("favorite_button_${file.name}")
                ) {
                    Icon(
                        imageVector = if (file.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = stringResource(
                            if (file.isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                        ),
                        tint = if (file.isFavorite) SaWLimColors.Star else SaWLimColors.StarOutline,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            IconButton(
                onClick = onMenu,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("file_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.cd_more),
                    tint = SaWLimColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun ToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isNeu = LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 148.dp)
            .tactileRaised(
                cornerRadius = SaWLimDimens.ToolTileRadius,
                pressed = isPressed,
                elevation = 7.dp
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .then(
                        if (isNeu) {
                            Modifier.tactileInset(cornerRadius = 14.dp, depth = 4.dp)
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.14f))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = SaWLimTextStyles.ToolTitle,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = SaWLimTextStyles.Caption,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SaWLimFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNeu = LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC
    val textColor by animateColorAsState(
        targetValue = when {
            selected && !isNeu -> Color.White
            selected && isNeu -> SaWLimColors.GradientEnd
            else -> SaWLimColors.TextPrimary
        },
        animationSpec = tween(200),
        label = "chip_text_color"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .wrapHeightCenter(SaWLimDimens.FilterChipHeight)
            .then(
                when {
                    isNeu && selected -> Modifier.tactileInset(cornerRadius = 24.dp, depth = 4.dp)
                    isNeu -> Modifier.tactileRaised(cornerRadius = 24.dp, elevation = 5.dp)
                    selected -> Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SaWLimColors.PrimaryGradient)
                    else -> Modifier.tactileInset(cornerRadius = 24.dp, depth = 3.dp)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SaWLimTextStyles.ChipLabel.copy(
                color = textColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun Modifier.wrapHeightCenter(visualHeight: Dp): Modifier = this.height(visualHeight)

@Composable
fun SaWLimSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SaWLimDimens.SearchBarHeight)
            .tactileInset(cornerRadius = SaWLimDimens.SearchBarRadius, depth = 5.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.cd_search),
            tint = SaWLimColors.TextSecondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = SaWLimTextStyles.Body.copy(color = SaWLimColors.TextTertiary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = SaWLimTextStyles.Body.copy(color = SaWLimColors.TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .testTag("search_input")
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clear_search),
                    tint = SaWLimColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = SaWLimDimens.CircleIconButtonSize,
    tint: Color = SaWLimColors.TextPrimary,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .tactileRaised(
                    cornerRadius = size / 2f,
                    pressed = isPressed && enabled,
                    elevation = 6.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun ColorDotPicker(
    colors: List<Pair<Color, String>>,
    selectedColor: Color,
    onSelect: (Color) -> Unit,
    onPenClick: () -> Unit,
    penActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SaWLimDimens.PalettePillHeight)
            .tactileRaised(cornerRadius = 26.dp, elevation = 8.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            colors.forEach { (color, colorName) ->
                val isSelected = color == selectedColor
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .semantics { contentDescription = colorName }
                        .clip(CircleShape)
                        .clickable { onSelect(color) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .border(2.dp, SaWLimColors.SuccessCoral, CircleShape)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(SaWLimDimens.ColorDotSize)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
        }
        IconButton(
            onClick = onPenClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("pen_tool_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = stringResource(R.string.cd_pen),
                tint = if (penActive) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun StickyNoteBubble(
    text: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier = modifier
            .shadow(4.dp, shape, ambientColor = SaWLimColors.ShadowAmbient, spotColor = SaWLimColors.ShadowAmbient)
            .clip(shape)
            .background(Color(0xFFFEF3C7))
            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.5f), shape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(Color(0xFFD97706))
        )
        Text(
            text = text,
            style = SaWLimTextStyles.StickyNoteText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun PageCounterPill(
    current: Int,
    total: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .background(SaWLimColors.PageMuted)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.page_counter, current, total),
            style = SaWLimTextStyles.PillCounter
        )
    }
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isNeu = LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC
    val innerRadius = if (isNeu) 14.dp else 20.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .tactileInset(cornerRadius = if (isNeu) 16.dp else 24.dp, depth = 5.dp)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val textColor by animateColorAsState(
                targetValue = when {
                    selected && isNeu -> SaWLimColors.GradientEnd
                    selected -> Color.White
                    else -> SaWLimColors.TextSecondary
                },
                animationSpec = tween(200),
                label = "seg_color"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        when {
                            selected && isNeu -> Modifier.tactileRaised(cornerRadius = innerRadius, elevation = 4.dp)
                            selected -> Modifier
                                .clip(RoundedCornerShape(innerRadius))
                                .background(SaWLimColors.PrimaryGradient)
                            else -> Modifier.clip(RoundedCornerShape(innerRadius))
                        }
                    )
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = SaWLimTextStyles.ChipLabel.copy(
                        color = textColor,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun OnboardingDots(
    count: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { idx ->
            val isActive = idx == activeIndex
            val width by animateDpAsState(
                targetValue = if (isActive) 16.dp else 6.dp,
                animationSpec = tween(200),
                label = "dot_width"
            )
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(width)
                    .clip(RoundedCornerShape(50))
                    .background(if (isActive) SaWLimColors.GradientEnd else SaWLimColors.Divider)
            )
        }
    }
}

@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    heightFraction: Float = 0.42f
) {
    if (LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC) {
        Box(modifier = modifier.fillMaxSize().background(SaWLimColors.Background))
        return
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height * heightFraction
        if (w <= 0f || h <= 0f) return@Canvas
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    SaWLimColors.AuroraPink.copy(alpha = 0.55f),
                    Color.Transparent
                ),
                center = Offset(w * 0.22f, h * 0.25f),
                radius = w * 0.65f
            ),
            center = Offset(w * 0.22f, h * 0.25f),
            radius = w * 0.65f
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    SaWLimColors.AuroraCoral.copy(alpha = 0.38f),
                    Color.Transparent
                ),
                center = Offset(w * 0.85f, h * 0.18f),
                radius = w * 0.55f
            ),
            center = Offset(w * 0.85f, h * 0.18f),
            radius = w * 0.55f
        )
    }
}

data class KebabMenuItem(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun SaWLimKebabMenu(
    expanded: Boolean,
    items: List<KebabMenuItem>,
    onDismiss: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = SaWLimColors.Surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp
    ) {
        items.forEach { item ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = item.title,
                        style = SaWLimTextStyles.Body.copy(color = SaWLimColors.TextPrimary)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = SaWLimColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    onDismiss()
                    item.onClick()
                }
            )
        }
    }
}

@Composable
fun EmptyState(
    illustration: @Composable () -> Unit,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(180.dp),
            contentAlignment = Alignment.Center
        ) {
            illustration()
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = SaWLimTextStyles.SectionTitle,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = SaWLimTextStyles.Body,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            GradientButton(
                text = actionLabel,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(0.75f)
            )
        }
    }
}

@Composable
fun ProgressOverlay(
    progress: Float?,
    label: String,
    onCancel: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SaWLimColors.Scrim)
            .clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(SaWLimDimens.CardRadius)
        Column(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .shadow(12.dp, shape)
                .clip(shape)
                .background(SaWLimColors.Surface)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (progress != null) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = SaWLimColors.GradientEnd,
                    trackColor = SaWLimColors.SearchFill,
                    modifier = Modifier.size(48.dp)
                )
            } else {
                CircularProgressIndicator(
                    color = SaWLimColors.GradientEnd,
                    trackColor = SaWLimColors.SearchFill,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = label,
                style = SaWLimTextStyles.CardTitle,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onCancel) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = SaWLimTextStyles.ActionLink
                )
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = {
            Text(
                text = title,
                style = SaWLimTextStyles.SectionTitle
            )
        },
        text = {
            Text(
                text = body,
                style = SaWLimTextStyles.Body
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmText,
                    style = SaWLimTextStyles.ActionLink
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = dismissText,
                    style = SaWLimTextStyles.Body
                )
            }
        }
    )
}

@Composable
fun SaWLimSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val isNeu = LocalAppThemeMode.current == AppThemeMode.SOFT_NEUMORPHIC
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
    ) { data ->
        val msgLower = data.visuals.message.lowercase()
        val isError = msgLower.contains("fail") ||
            msgLower.contains("error") ||
            msgLower.contains("cannot") ||
            msgLower.contains("unable") ||
            msgLower.contains("invalid") ||
            msgLower.contains("not found") ||
            msgLower.contains("no file") ||
            msgLower.contains("no compatible")
        val isSuccess = !isError && (
            msgLower.contains("saved") ||
                msgLower.contains("copied") ||
                msgLower.contains("added") ||
                msgLower.contains("indexed") ||
                msgLower.contains("created") ||
                msgLower.contains("highlighted") ||
                msgLower.contains("redacted") ||
                msgLower.contains("complete") ||
                msgLower.contains("updated")
            )

        val statusIcon = when {
            isError -> Icons.Outlined.ErrorOutline
            isSuccess -> Icons.Outlined.CheckCircle
            else -> Icons.Outlined.Info
        }
        val statusColor = when {
            isError -> SaWLimColors.PdfRed
            isSuccess -> SaWLimColors.XlsxGreen
            else -> SaWLimColors.GradientEnd
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .height(IntrinsicSize.Min)
                    .tactileRaised(
                        cornerRadius = 16.dp,
                        elevation = if (isNeu) 10.dp else 12.dp
                    )
                    .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(16.dp))
                    .testTag("sawlim_snackbar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(
                            brush = if (isError) {
                                Brush.verticalGradient(listOf(SaWLimColors.PdfRed, SaWLimColors.PdfRedDark))
                            } else {
                                SaWLimColors.PrimaryGradient
                            }
                        )
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .tactileInset(cornerRadius = 10.dp, depth = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = data.visuals.message,
                    style = SaWLimTextStyles.Body.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = SaWLimColors.TextPrimary
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 13.dp)
                )
                data.visuals.actionLabel?.let { actionText ->
                    TextButton(
                        onClick = { data.performAction() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = actionText,
                            style = SaWLimTextStyles.ActionLink.copy(
                                color = SaWLimColors.GradientEnd,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
                if (data.visuals.withDismissAction) {
                    IconButton(
                        onClick = { data.dismiss() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = SaWLimColors.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
    }
}

enum class BottomNavTab(val labelRes: Int) {
    HOME(R.string.nav_home),
    FILES(R.string.nav_files),
    TOOLS(R.string.nav_tools),
    BOOKMARKS(R.string.nav_bookmarks),
    SETTINGS(R.string.nav_settings)
}

@Composable
fun AppBottomNav(
    selectedTab: BottomNavTab,
    onSelect: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = BottomNavTab.entries
    val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val animationsEnabled = rememberAnimationsEnabled()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SaWLimColors.Surface)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        HorizontalDivider(thickness = 1.dp, color = SaWLimColors.Divider)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(SaWLimDimens.BottomNavHeight)
        ) {
            val tabWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIdx + (tabWidth - 24.dp) / 2f,
                animationSpec = tween(
                    durationMillis = if (animationsEnabled) 250 else 0,
                    easing = FastOutSlowInEasing
                ),
                label = "bottom_nav_indicator"
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val color = if (isSelected) SaWLimColors.GradientEnd else SaWLimColors.TextSecondary
                    val icon = when (tab) {
                        BottomNavTab.HOME -> if (isSelected) Icons.Rounded.Home else Icons.Outlined.Home
                        BottomNavTab.FILES -> if (isSelected) Icons.Rounded.Folder else Icons.Outlined.Folder
                        BottomNavTab.TOOLS -> if (isSelected) Icons.Rounded.GridView else Icons.Outlined.GridView
                        BottomNavTab.BOOKMARKS -> if (isSelected) Icons.Rounded.Bookmark else Icons.Outlined.Bookmarks
                        BottomNavTab.SETTINGS -> if (isSelected) Icons.Rounded.Settings else Icons.Outlined.Settings
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("nav_tab_${tab.name.lowercase()}")
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = false),
                                onClick = { onSelect(tab) }
                            )
                            .padding(top = 10.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            style = SaWLimTextStyles.NavLabel.copy(color = color),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3dp rounded underline indicator, 24dp wide, sitting 4dp below label
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 6.dp)
                    .offset(x = indicatorOffset)
                    .width(24.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SaWLimColors.PrimaryGradient)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SharedComponentsPreview() {
    SaWLimTheme {
        Column(
            modifier = Modifier
                .background(SaWLimColors.Background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GradientButton(text = "Next", onClick = {}, showTrailingArrow = true)
            SaWLimSearchBar(query = "", onQueryChange = {}, placeholder = "Search files…")
            SegmentedControl(
                options = listOf("Edit", "Annotate", "Sign"),
                selectedIndex = 0,
                onSelect = {}
            )
            AppBottomNav(selectedTab = BottomNavTab.HOME, onSelect = {})
        }
    }
}

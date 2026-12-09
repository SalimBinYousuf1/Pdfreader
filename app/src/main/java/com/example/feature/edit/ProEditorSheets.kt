package com.example.feature.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DocumentOverlayConfig
import com.example.domain.model.NormPoint
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.SavedSignature
import com.example.domain.model.StampPreset
import com.example.ui.components.MarkdownRichText
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.ui.theme.tactileInset
import com.example.ui.theme.tactileRaised
import com.example.util.LegalTemplates

@Composable
fun ProRichTextDialog(
    title: String,
    hint: String,
    initialValue: String,
    baseColor: Color,
    baseBold: Boolean,
    baseItalic: Boolean,
    baseUnderline: Boolean,
    baseStrikethrough: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var tfv by remember {
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(initialValue.length)
            )
        )
    }
    var showPreview by remember { mutableStateOf(false) }
    var showClauses by remember { mutableStateOf(false) }

    fun wrapSelection(prefix: String, suffix: String) {
        val text = tfv.text
        val start = tfv.selection.min.coerceIn(0, text.length)
        val end = tfv.selection.max.coerceIn(start, text.length)
        val selected = text.substring(start, end)
        val inserted = if (selected.isNotEmpty()) "$prefix$selected$suffix" else "$prefix$suffix"
        val updated = text.substring(0, start) + inserted + text.substring(end)
        val cursorPos = if (selected.isNotEmpty()) start + inserted.length else start + prefix.length
        tfv = TextFieldValue(updated, TextRange(cursorPos.coerceIn(0, updated.length)))
    }

    fun insertBlockPrefix(prefix: String) {
        val text = tfv.text
        val pos = tfv.selection.start.coerceIn(0, text.length)
        val needsNewline = pos > 0 && text[pos - 1] != '\n'
        val fullInsert = if (needsNewline) "\n$prefix" else prefix
        val updated = text.substring(0, pos) + fullInsert + text.substring(pos)
        val nextPos = (pos + fullInsert.length).coerceIn(0, updated.length)
        tfv = TextFieldValue(updated, TextRange(nextPos))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = SaWLimTextStyles.SectionTitle, modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .tactileRaised(
                            cornerRadius = 10.dp,
                            pressed = showPreview,
                            elevation = 3.dp,
                            backgroundColor = if (showPreview) SaWLimColors.PromoBannerStart else SaWLimColors.Background
                        )
                        .border(
                            1.dp,
                            if (showPreview) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { showPreview = !showPreview }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = stringResource(if (showPreview) R.string.markdown_raw_toggle else R.string.markdown_preview_toggle),
                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (showPreview) SaWLimColors.GradientEnd else SaWLimColors.TextPrimary
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!showPreview) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val chips = listOf(
                            "B" to { wrapSelection("**", "**") },
                            "I" to { wrapSelection("*", "*") },
                            "U" to { wrapSelection("__", "__") },
                            "S" to { wrapSelection("~~", "~~") },
                            "`Code`" to { wrapSelection("`", "`") },
                            "H1" to { insertBlockPrefix("# ") },
                            "H2" to { insertBlockPrefix("## ") },
                            "• List" to { insertBlockPrefix("- ") },
                            "1. List" to { insertBlockPrefix("1. ") },
                            "> Quote" to { insertBlockPrefix("> ") },
                            "Rule" to { insertBlockPrefix("---\n") }
                        )
                        chips.forEach { (label, action) ->
                            Box(
                                modifier = Modifier
                                    .tactileRaised(cornerRadius = 8.dp, elevation = 2.dp)
                                    .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(8.dp))
                                    .clickable(onClick = action)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
                                    color = SaWLimColors.TextPrimary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .tactileRaised(
                                    cornerRadius = 8.dp,
                                    pressed = showClauses,
                                    elevation = 2.dp,
                                    backgroundColor = if (showClauses) SaWLimColors.PromoBannerStart else SaWLimColors.Surface
                                )
                                .border(
                                    1.dp,
                                    if (showClauses) SaWLimColors.GradientEnd else SaWLimColors.Divider,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { showClauses = !showClauses }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "§ Clauses",
                                style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
                                color = SaWLimColors.GradientEnd
                            )
                        }
                    }

                    if (showClauses) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LegalTemplates.clauseSnippets.forEach { snippet ->
                                Box(
                                    modifier = Modifier
                                        .tactileInset(cornerRadius = 9.dp, depth = 3.dp)
                                        .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(9.dp))
                                        .clickable {
                                            insertBlockPrefix(snippet.markdown + "\n")
                                        }
                                        .padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = stringResource(snippet.labelRes),
                                        style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                                        color = SaWLimColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tfv,
                        onValueChange = { tfv = it },
                        placeholder = { Text(hint, style = SaWLimTextStyles.Body) },
                        minLines = 4,
                        maxLines = 9,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 230.dp)
                    )

                    Text(
                        text = stringResource(R.string.markdown_hint_caption),
                        style = SaWLimTextStyles.Caption.copy(fontSize = 10.5.sp),
                        color = SaWLimColors.TextTertiary
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(12.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        MarkdownRichText(
                            source = tfv.text.ifBlank { hint },
                            color = if (tfv.text.isBlank()) Color(0xFF9AA0AE) else baseColor,
                            fontSize = 13.5.sp,
                            baseBold = baseBold,
                            baseItalic = baseItalic,
                            baseUnderline = baseUnderline,
                            baseStrikethrough = baseStrikethrough,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(tfv.text) }) {
                Text(stringResource(R.string.action_save), style = SaWLimTextStyles.ActionLink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}

@Composable
fun ProSignatureStudioDialog(
    savedSignatures: List<SavedSignature>,
    onSelectSavedSignature: (SavedSignature) -> Unit,
    onDeleteSavedSignature: (String) -> Unit,
    onConfirmDrawn: (List<List<NormPoint>>, Long, Boolean, String) -> Unit,
    onConfirmTyped: (String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(if (savedSignatures.isNotEmpty()) 0 else 1) }
    var strokes by remember { mutableStateOf<List<List<NormPoint>>>(emptyList()) }
    var activeStroke by remember { mutableStateOf<List<NormPoint>>(emptyList()) }
    var selectedColor by remember { mutableStateOf(SaWLimColors.InkBlack) }
    var saveToLibrary by remember { mutableStateOf(true) }
    var sigLabel by remember { mutableStateOf("") }
    var typedName by remember { mutableStateOf("") }

    val sigColors = listOf(
        SaWLimColors.InkBlack to stringResource(R.string.color_black),
        SaWLimColors.InkBlue to stringResource(R.string.color_blue),
        SaWLimColors.Ink to stringResource(R.string.color_red)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(stringResource(R.string.pro_signature_studio), style = SaWLimTextStyles.SectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Studio Tab Switcher
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SaWLimColors.SearchFill)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        0 to stringResource(R.string.pro_sig_saved),
                        1 to stringResource(R.string.pro_sig_draw),
                        2 to stringResource(R.string.pro_sig_type)
                    ).forEach { (idx, title) ->
                        val sel = activeTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) SaWLimColors.Surface else Color.Transparent)
                                .clickable { activeTab = idx }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                style = SaWLimTextStyles.Caption.copy(
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (sel) SaWLimColors.GradientEnd else SaWLimColors.TextSecondary
                            )
                        }
                    }
                }

                when (activeTab) {
                    0 -> {
                        if (savedSignatures.isEmpty()) {
                            Text(
                                text = stringResource(R.string.pro_sig_empty_saved),
                                style = SaWLimTextStyles.Body,
                                color = SaWLimColors.TextSecondary,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(savedSignatures, key = { it.id }) { sig ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SaWLimColors.Background,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(12.dp))
                                            .clickable { onSelectSavedSignature(sig) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Canvas(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                val inkCol = Color(sig.colorArgb.toInt())
                                                sig.strokes.forEach { pts ->
                                                    if (pts.size >= 2) {
                                                        val p = Path().apply {
                                                            moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                                            for (i in 1 until pts.size) {
                                                                lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                                            }
                                                        }
                                                        drawPath(
                                                            path = p,
                                                            color = inkCol,
                                                            style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                                        )
                                                    }
                                                }
                                            }
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                modifier = Modifier.padding(start = 8.dp)
                                            ) {
                                                Text(
                                                    text = sig.label,
                                                    style = SaWLimTextStyles.Caption.copy(fontWeight = FontWeight.SemiBold),
                                                    color = SaWLimColors.TextPrimary
                                                )
                                                IconButton(
                                                    onClick = { onDeleteSavedSignature(sig.id) },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_remove), tint = SaWLimColors.PdfRed, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.edit_sign_hint), style = SaWLimTextStyles.Caption)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                sigColors.forEach { (col, _) ->
                                    val isSel = col == selectedColor
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .border(if (isSel) 2.dp else 1.dp, if (isSel) SaWLimColors.GradientEnd else SaWLimColors.Divider, CircleShape)
                                            .clickable { selectedColor = col }
                                            .padding(3.dp)
                                    ) {
                                        Box(Modifier.fillMaxSize().clip(CircleShape).background(col))
                                    }
                                }
                            }
                        }

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SaWLimColors.Background)
                                .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(14.dp))
                        ) {
                            val bw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val bh = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(bw, bh) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                activeStroke = listOf(
                                                    NormPoint((start.x / bw).coerceIn(0f, 1f), (start.y / bh).coerceIn(0f, 1f))
                                                )
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                activeStroke = activeStroke + NormPoint(
                                                    (change.position.x / bw).coerceIn(0f, 1f),
                                                    (change.position.y / bh).coerceIn(0f, 1f)
                                                )
                                            },
                                            onDragEnd = {
                                                if (activeStroke.size >= 2) strokes = strokes + listOf(activeStroke)
                                                activeStroke = emptyList()
                                            },
                                            onDragCancel = { activeStroke = emptyList() }
                                        )
                                    }
                            ) {
                                val baselineY = size.height * 0.78f
                                drawLine(SaWLimColors.Divider, Offset(14.dp.toPx(), baselineY), Offset(size.width - 14.dp.toPx(), baselineY), 1.4.dp.toPx())
                                val all = if (activeStroke.size >= 2) strokes + listOf(activeStroke) else strokes
                                all.forEach { pts ->
                                    if (pts.size >= 2) {
                                        val p = Path().apply {
                                            moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                            for (i in 1 until pts.size) lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                        }
                                        drawPath(p, selectedColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = saveToLibrary, onCheckedChange = { saveToLibrary = it })
                            Text(stringResource(R.string.pro_sig_save_library), style = SaWLimTextStyles.Caption)
                        }
                        if (saveToLibrary) {
                            OutlinedTextField(
                                value = sigLabel,
                                onValueChange = { sigLabel = it },
                                label = { Text(stringResource(R.string.pro_sig_label_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.edit_sign_color), style = SaWLimTextStyles.Caption)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                sigColors.forEach { (col, _) ->
                                    val isSel = col == selectedColor
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .border(if (isSel) 2.dp else 1.dp, if (isSel) SaWLimColors.GradientEnd else SaWLimColors.Divider, CircleShape)
                                            .clickable { selectedColor = col }
                                            .padding(3.dp)
                                    ) {
                                        Box(Modifier.fillMaxSize().clip(CircleShape).background(col))
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = typedName,
                            onValueChange = { typedName = it },
                            label = { Text(stringResource(R.string.pro_sig_type_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (typedName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SaWLimColors.Background,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, SaWLimColors.Divider, RoundedCornerShape(12.dp))
                            ) {
                                Text(
                                    text = typedName,
                                    color = selectedColor,
                                    fontSize = 24.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeTab == 1) {
                TextButton(
                    onClick = {
                        val argb = selectedColor.toArgb().toLong() and 0xFFFFFFFFL
                        onConfirmDrawn(strokes, argb, saveToLibrary, sigLabel.ifBlank { "Signature" })
                    },
                    enabled = strokes.isNotEmpty()
                ) {
                    Text(stringResource(R.string.edit_sign_apply), style = SaWLimTextStyles.ActionLink)
                }
            } else if (activeTab == 2) {
                TextButton(
                    onClick = {
                        val argb = selectedColor.toArgb().toLong() and 0xFFFFFFFFL
                        onConfirmTyped(typedName.trim(), argb)
                    },
                    enabled = typedName.isNotBlank()
                ) {
                    Text(stringResource(R.string.edit_sign_apply), style = SaWLimTextStyles.ActionLink)
                }
            }
        },
        dismissButton = {
            Row {
                if (activeTab == 1 && strokes.isNotEmpty()) {
                    TextButton(onClick = { strokes = emptyList(); activeStroke = emptyList() }) {
                        Text(stringResource(R.string.edit_sign_clear), style = SaWLimTextStyles.Body)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
                }
            }
        }
    )
}

@Composable
fun ProStampPickerDialog(
    onSelectStamp: (StampPreset, String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var customLabel by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(stringResource(R.string.pro_stamp_title), style = SaWLimTextStyles.SectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StampPreset.entries.forEach { preset ->
                        val col = Color(preset.defaultColorArgb.toInt())
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = col.copy(alpha = 0.1f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, col, RoundedCornerShape(10.dp))
                                .clickable { onSelectStamp(preset, preset.defaultLabel, preset.defaultColorArgb) }
                        ) {
                            Text(
                                text = preset.defaultLabel,
                                color = col,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it },
                    label = { Text(stringResource(R.string.pro_stamp_custom_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            if (customLabel.isNotBlank()) {
                TextButton(onClick = { onSelectStamp(StampPreset.REVIEWED, customLabel.trim(), 0xFF7C3AEDL) }) {
                    Text(stringResource(R.string.pro_stamp_use_custom), style = SaWLimTextStyles.ActionLink)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}

@Composable
fun ProInsertPageDialog(
    onInsert: (PageBackgroundTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(stringResource(R.string.pro_insert_page), style = SaWLimTextStyles.SectionTitle) },
        text = {
            Column {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.template_blank), style = SaWLimTextStyles.Body) },
                    leadingContent = { Icon(Icons.Outlined.NoteAdd, contentDescription = null, tint = SaWLimColors.GradientEnd) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onInsert(PageBackgroundTemplate.BLANK) }
                )
                HorizontalDivider(color = SaWLimColors.Divider)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.template_lined), style = SaWLimTextStyles.Body) },
                    leadingContent = { Icon(Icons.Outlined.Reorder, contentDescription = null, tint = SaWLimColors.MergeBlue) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onInsert(PageBackgroundTemplate.LINED) }
                )
                HorizontalDivider(color = SaWLimColors.Divider)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.template_grid), style = SaWLimTextStyles.Body) },
                    leadingContent = { Icon(Icons.Outlined.GridOn, contentDescription = null, tint = SaWLimColors.CompressViolet) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onInsert(PageBackgroundTemplate.GRID) }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}

@Composable
fun ProSaveOptionsDialog(
    canOverwrite: Boolean,
    onOverwrite: () -> Unit,
    onSaveQuickCopy: () -> Unit,
    onExportAs: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(stringResource(R.string.action_save), style = SaWLimTextStyles.SectionTitle) },
        text = {
            Column {
                if (canOverwrite) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.overwrite_original), style = SaWLimTextStyles.Body) },
                        leadingContent = { Icon(Icons.Outlined.Save, contentDescription = null, tint = SaWLimColors.GradientEnd) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(onClick = onOverwrite)
                    )
                    HorizontalDivider(color = SaWLimColors.Divider)
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.edit_quick_save_copy), style = SaWLimTextStyles.Body) },
                    leadingContent = { Icon(Icons.Outlined.Description, contentDescription = null, tint = SaWLimColors.MergeBlue) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onSaveQuickCopy)
                )
                HorizontalDivider(color = SaWLimColors.Divider)
                ListItem(
                    headlineContent = { Text(stringResource(R.string.save_as_copy), style = SaWLimTextStyles.Body) },
                    leadingContent = { Icon(Icons.Outlined.SaveAs, contentDescription = null, tint = SaWLimColors.CompressViolet) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onExportAs)
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}

@Composable
fun ProWatermarkDialog(
    currentConfig: DocumentOverlayConfig,
    onApply: (DocumentOverlayConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var watermarkText by remember(currentConfig) { mutableStateOf(currentConfig.watermarkText) }
    var watermarkOpacity by remember(currentConfig) { mutableFloatStateOf(currentConfig.watermarkOpacity) }
    var showPageNumbers by remember(currentConfig) { mutableStateOf(currentConfig.showPageNumbers) }
    var headerPrefix by remember(currentConfig) { mutableStateOf(currentConfig.headerPrefix) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = { Text(stringResource(R.string.pro_watermark_title), style = SaWLimTextStyles.SectionTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = watermarkText,
                    onValueChange = { watermarkText = it },
                    label = { Text(stringResource(R.string.pro_watermark_text)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (watermarkText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.pro_opacity_label),
                            style = SaWLimTextStyles.Caption,
                            color = SaWLimColors.TextSecondary
                        )
                        Slider(
                            value = watermarkOpacity.coerceIn(0.05f, 0.45f),
                            onValueChange = { watermarkOpacity = it },
                            valueRange = 0.05f..0.45f,
                            colors = SliderDefaults.colors(
                                thumbColor = SaWLimColors.GradientEnd,
                                activeTrackColor = SaWLimColors.GradientEnd,
                                inactiveTrackColor = SaWLimColors.Divider
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(watermarkOpacity * 100).toInt()}%",
                            style = SaWLimTextStyles.MonoCaption.copy(fontWeight = FontWeight.SemiBold),
                            color = SaWLimColors.TextPrimary
                        )
                    }
                }

                OutlinedTextField(
                    value = headerPrefix,
                    onValueChange = { headerPrefix = it },
                    label = { Text(stringResource(R.string.pro_bates_prefix)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPageNumbers = !showPageNumbers },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.pro_page_numbers_toggle),
                        style = SaWLimTextStyles.Body.copy(fontSize = 14.sp),
                        color = SaWLimColors.TextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = showPageNumbers,
                        onCheckedChange = { showPageNumbers = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        DocumentOverlayConfig(
                            watermarkText = watermarkText.trim(),
                            watermarkOpacity = watermarkOpacity.coerceIn(0.05f, 0.45f),
                            showPageNumbers = showPageNumbers,
                            headerPrefix = headerPrefix.trim()
                        )
                    )
                }
            ) {
                Text(stringResource(R.string.action_ok), style = SaWLimTextStyles.ActionLink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}


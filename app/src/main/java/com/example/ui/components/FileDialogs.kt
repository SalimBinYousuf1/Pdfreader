package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.FileItem
import com.example.ui.theme.SaWLimColors
import com.example.ui.theme.SaWLimDimens
import com.example.ui.theme.SaWLimTextStyles
import com.example.util.Formatters

@Composable
fun FileKebabMenu(
    expanded: Boolean,
    file: FileItem,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveFromList: () -> Unit,
    onFileInfo: () -> Unit
) {
    val items = listOf(
        KebabMenuItem(stringResource(R.string.menu_rename), Icons.Outlined.Edit, onRename),
        KebabMenuItem(stringResource(R.string.menu_share), Icons.Outlined.Share, onShare),
        KebabMenuItem(
            title = stringResource(
                if (file.isFavorite) R.string.menu_remove_favorite else R.string.menu_add_favorite
            ),
            icon = if (file.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            onClick = onToggleFavorite
        ),
        KebabMenuItem(stringResource(R.string.menu_delete_from_list), Icons.Outlined.DeleteOutline, onRemoveFromList),
        KebabMenuItem(stringResource(R.string.menu_file_info), Icons.Outlined.Info, onFileInfo)
    )
    SaWLimKebabMenu(expanded = expanded, items = items, onDismiss = onDismiss)
}

@Composable
fun RenameFileDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = {
            Text(stringResource(R.string.dialog_rename_title), style = SaWLimTextStyles.SectionTitle)
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.dialog_rename_hint)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank()
            ) {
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
fun FileInfoDialog(
    file: FileItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sizeText = Formatters.formatFileSize(context, file.sizeBytes)
    val dateText = Formatters.formatRelativeDate(context, file.lastModified)
    val pagesText = file.pageCount?.let { Formatters.formatPageCount(context, it) } ?: "—"

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = {
            Text(stringResource(R.string.menu_file_info), style = SaWLimTextStyles.SectionTitle)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow(stringResource(R.string.info_name), file.name)
                InfoRow(stringResource(R.string.info_type), file.type.name.uppercase())
                InfoRow(stringResource(R.string.info_size), sizeText)
                InfoRow(stringResource(R.string.info_pages), pagesText)
                InfoRow(stringResource(R.string.info_modified), dateText)
                InfoRow(stringResource(R.string.info_location), file.uri)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_ok), style = SaWLimTextStyles.ActionLink)
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = SaWLimTextStyles.Caption)
        Text(
            text = value,
            style = SaWLimTextStyles.Body.copy(color = SaWLimColors.TextPrimary),
            maxLines = 2
        )
    }
}

@Composable
fun PasswordPromptDialog(
    errorText: String?,
    lockedSecondsLeft: Int,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val locked = lockedSecondsLeft > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(SaWLimDimens.CardRadius),
        containerColor = SaWLimColors.Surface,
        title = {
            Text(stringResource(R.string.password_required_title), style = SaWLimTextStyles.SectionTitle)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    enabled = !locked,
                    singleLine = true,
                    label = { Text(stringResource(R.string.password_hint)) },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (locked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.password_locked, lockedSecondsLeft),
                        style = SaWLimTextStyles.Caption.copy(color = SaWLimColors.PdfRed)
                    )
                } else if (errorText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorText,
                        style = SaWLimTextStyles.Caption.copy(color = SaWLimColors.PdfRed)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(password) },
                enabled = !locked && password.isNotEmpty()
            ) {
                Text(stringResource(R.string.action_open), style = SaWLimTextStyles.ActionLink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), style = SaWLimTextStyles.Body)
            }
        }
    )
}

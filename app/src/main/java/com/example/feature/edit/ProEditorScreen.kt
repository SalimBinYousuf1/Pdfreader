package com.example.feature.edit

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import com.example.ui.components.SaWLimSnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.ui.components.AuroraBackground
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.ProgressOverlay
import com.example.ui.components.TextInputDialog
import com.example.util.safeLaunch
import com.example.util.safeLaunchPhotoPicker
import kotlinx.coroutines.launch

@Composable
fun EditPdfRoute(
    viewModel: EditPdfViewModel,
    onBack: () -> Unit,
    onSavedAndReturn: () -> Unit,
    onOpenAnnotate: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val noPickerMsg = stringResource(R.string.error_no_file_picker)
    val savedMsg = stringResource(R.string.saved_snackbar)
    val saveCopyFmt = stringResource(R.string.edit_saved_copy_msg)
    val cantDeleteLast = stringResource(R.string.edit_cannot_delete_last_page)

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.armPendingPlacement(PendingPlacement.ImageUri(uri.toString()))
        }
    }

    val imageFallbackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.armPendingPlacement(PendingPlacement.ImageUri(uri.toString()))
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            viewModel.saveDocument(destinationUri = destUri, overwriteOriginal = false) { res ->
                scope.launch {
                    if (res.isSuccess) {
                        snackbarHostState.showSnackbar(savedMsg)
                        onSavedAndReturn()
                    } else {
                        snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "Save failed")
                    }
                }
            }
        }
    }

    val handleBack: () -> Unit = {
        if (state.isOrganizerOpen) {
            viewModel.setOrganizerOpen(false)
        } else if (state.hasUnsavedChanges) {
            viewModel.openDialog(EditorDialogState.UnsavedChangesConfirm)
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    EditPdfScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = handleBack,
        onToggleSearch = viewModel::toggleSearch,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onPrevSearch = viewModel::prevSearchMatch,
        onNextSearch = viewModel::nextSearchMatch,
        onHighlightAllMatches = {
            val count = viewModel.highlightAllMatches()
            if (count > 0) {
                scope.launch { snackbarHostState.showSnackbar("$count matches highlighted") }
            }
        },
        onRedactAllMatches = {
            val count = viewModel.redactAllMatches()
            if (count > 0) {
                scope.launch { snackbarHostState.showSnackbar("$count matches redacted") }
            }
        },
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onSelectMode = viewModel::setWorkspaceMode,
        onSelectTool = { tool ->
            viewModel.selectTool(
                tool = tool,
                onOpenImagePicker = {
                    val launched = safeLaunchPhotoPicker(imagePicker, imageFallbackPicker)
                    if (!launched) scope.launch { snackbarHostState.showSnackbar(noPickerMsg) }
                },
                onRequestSignature = {
                    viewModel.openDialog(EditorDialogState.SignatureStudio)
                }
            )
        },
        onSelectColor = viewModel::selectColor,
        onStrokeWidthChange = viewModel::setStrokeWidth,
        onOpacityChange = viewModel::setSelectedOpacity,
        onSelectShapeKind = viewModel::selectShapeKind,
        onToggleShapeFilled = viewModel::toggleShapeFilled,
        onUpdateTextStyle = viewModel::updateTextStyle,
        onNudge = viewModel::nudgeSelected,
        onToggleSnap = viewModel::toggleSnapGuides,
        onSelectAnnotation = viewModel::selectAnnotation,
        onZoomChange = viewModel::setZoomScale,
        onAddInkStroke = viewModel::addInkStroke,
        onAddBoxAnnotation = viewModel::addBoxAnnotation,
        onPlacePendingAt = viewModel::placePendingAt,
        onOpenTextDialog = viewModel::openDialog,
        onOpenNoteDialog = viewModel::openDialog,
        onBeginDragMutation = viewModel::beginDragMutation,
        onEndDragMutation = viewModel::endDragMutation,
        onMoveSelectedBy = { dx, dy -> viewModel.moveSelectedBy(dx, dy) },
        onResizeSelectedBy = viewModel::resizeSelectedBy,
        onDuplicateSelected = viewModel::duplicateSelected,
        onBringToFront = viewModel::bringSelectedToFront,
        onDeleteSelected = viewModel::deleteSelected,
        onPrevPage = { if (state.currentPageIndex > 0) viewModel.goToPage(state.currentPageIndex - 1) },
        onNextPage = { if (state.currentPageIndex < state.pageSlots.lastIndex) viewModel.goToPage(state.currentPageIndex + 1) },
        onOpenPageOrganizer = { viewModel.setOrganizerOpen(true) },
        onClosePageOrganizer = { viewModel.setOrganizerOpen(false) },
        onToggleOrganizerSelection = viewModel::toggleOrganizerSelectionMode,
        onToggleOrganizerSelectPage = viewModel::toggleOrganizerPageSelection,
        onRotateSelectedPages = { viewModel.rotateSelectedOrganizerPages(90) },
        onDeleteSelectedPages = {
            if (!viewModel.deleteSelectedOrganizerPages()) {
                scope.launch { snackbarHostState.showSnackbar(cantDeleteLast) }
            }
        },
        onExtractSelectedPages = {
            viewModel.extractSelectedOrganizerPages { res ->
                scope.launch {
                    if (res.isSuccess) {
                        snackbarHostState.showSnackbar(String.format(saveCopyFmt, res.getOrNull().orEmpty()))
                    } else {
                        snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "Extract failed")
                    }
                }
            }
        },
        onSelectOrganizerPage = { idx -> viewModel.goToPage(idx) },
        onSwapPages = viewModel::swapPages,
        onRotatePage = { idx -> viewModel.rotatePage(idx, 90) },
        onDuplicatePage = viewModel::duplicatePage,
        onDeletePage = { idx ->
            if (!viewModel.deletePage(idx)) {
                scope.launch { snackbarHostState.showSnackbar(cantDeleteLast) }
            }
        },
        onOpenInsertPage = { viewModel.openDialog(EditorDialogState.InsertPageSheet) },
        onOpenWatermark = { viewModel.openDialog(EditorDialogState.WatermarkStudio) },
        onOpenSaveOptions = { viewModel.openDialog(EditorDialogState.SaveOptions) },
        onOpenClearAll = { viewModel.openDialog(EditorDialogState.ClearAllConfirm) },
        onOpenAnnotate = onOpenAnnotate,
        onCancelPending = { viewModel.selectTool(ProEditorTool.SELECT) },
        onCancelSave = viewModel::cancelSave
    )

    when (val dlg = state.dialogState) {
        EditorDialogState.None -> Unit
        is EditorDialogState.AddOrEditText -> {
            ProRichTextDialog(
                title = stringResource(
                    if (dlg.replacingPdfSpanRect != null || dlg.existingId != null) R.string.edit_edit_text
                    else R.string.tool_text
                ),
                hint = stringResource(R.string.enter_text_hint),
                initialValue = dlg.initialText,
                baseColor = Color(state.selectedColorArgb.toInt()),
                baseBold = state.textStyle.isBold,
                baseItalic = state.textStyle.isItalic,
                baseUnderline = state.textStyle.isUnderline,
                baseStrikethrough = state.textStyle.isStrikethrough,
                onConfirm = { value -> viewModel.commitTextDialog(dlg, value) },
                onDismiss = viewModel::closeDialog
            )
        }
        is EditorDialogState.AddOrEditNote -> {
            TextInputDialog(
                title = stringResource(R.string.tool_note),
                hint = stringResource(R.string.enter_note_hint),
                initialValue = dlg.initialText,
                onConfirm = { value -> viewModel.commitStickyNote(dlg, value) },
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.SignatureStudio -> {
            ProSignatureStudioDialog(
                savedSignatures = state.savedSignatures,
                onSelectSavedSignature = { sig ->
                    viewModel.armPendingPlacement(PendingPlacement.SignatureStrokes(sig.strokes, sig.colorArgb))
                },
                onDeleteSavedSignature = viewModel::deleteSavedSignature,
                onConfirmDrawn = { strokes, colorArgb, saveToLib, label ->
                    if (saveToLib) viewModel.saveSignatureToLibrary(label, colorArgb, strokes)
                    viewModel.armPendingPlacement(PendingPlacement.SignatureStrokes(strokes, colorArgb))
                },
                onConfirmTyped = { text, colorArgb ->
                    viewModel.armPendingPlacement(PendingPlacement.TypedSignature(text, colorArgb))
                },
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.StampPicker -> {
            ProStampPickerDialog(
                onSelectStamp = { preset, customLabel, colorArgb ->
                    viewModel.armPendingPlacement(PendingPlacement.StampItem(preset, customLabel, colorArgb))
                },
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.WatermarkStudio -> {
            ProWatermarkDialog(
                currentConfig = state.documentOverlay,
                onApply = viewModel::updateDocumentOverlay,
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.InsertPageSheet -> {
            ProInsertPageDialog(
                onInsert = { tmpl -> viewModel.insertBlankPage(tmpl) },
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.SaveOptions -> {
            ProSaveOptionsDialog(
                canOverwrite = state.canOverwriteOriginal,
                onOverwrite = { viewModel.openDialog(EditorDialogState.OverwriteConfirm) },
                onSaveQuickCopy = {
                    viewModel.saveDocument(destinationUri = null, overwriteOriginal = false) { res ->
                        scope.launch {
                            if (res.isSuccess) {
                                snackbarHostState.showSnackbar(String.format(saveCopyFmt, res.getOrNull().orEmpty()))
                                onSavedAndReturn()
                            } else {
                                snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "Save failed")
                            }
                        }
                    }
                },
                onExportAs = {
                    viewModel.closeDialog()
                    val base = state.fileName.removeSuffix(".pdf").ifBlank { "Document" }
                    val ok = createDocumentLauncher.safeLaunch("${base}_edited.pdf")
                    if (!ok) scope.launch { snackbarHostState.showSnackbar(noPickerMsg) }
                },
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.OverwriteConfirm -> {
            ConfirmDialog(
                title = stringResource(R.string.confirm_overwrite_title),
                body = stringResource(R.string.confirm_overwrite_body),
                confirmText = stringResource(R.string.action_ok),
                dismissText = stringResource(R.string.action_cancel),
                onConfirm = {
                    viewModel.saveDocument(destinationUri = null, overwriteOriginal = true) { res ->
                        scope.launch {
                            if (res.isSuccess) {
                                snackbarHostState.showSnackbar(savedMsg)
                                onSavedAndReturn()
                            } else {
                                snackbarHostState.showSnackbar(res.exceptionOrNull()?.message ?: "Save failed")
                            }
                        }
                    }
                },
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.ClearAllConfirm -> {
            ConfirmDialog(
                title = stringResource(R.string.clear_annotations_title),
                body = stringResource(R.string.clear_annotations_body),
                confirmText = stringResource(R.string.action_clear),
                dismissText = stringResource(R.string.action_cancel),
                onConfirm = viewModel::clearAllAnnotations,
                onDismiss = viewModel::closeDialog
            )
        }
        EditorDialogState.UnsavedChangesConfirm -> {
            ConfirmDialog(
                title = stringResource(R.string.pro_unsaved_title),
                body = stringResource(R.string.pro_unsaved_body),
                confirmText = stringResource(R.string.pro_discard),
                dismissText = stringResource(R.string.action_cancel),
                onConfirm = {
                    viewModel.closeDialog()
                    onBack()
                },
                onDismiss = viewModel::closeDialog
            )
        }
    }
}

@Composable
fun EditPdfScreen(
    state: ProEditorUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPrevSearch: () -> Unit,
    onNextSearch: () -> Unit,
    onHighlightAllMatches: () -> Unit,
    onRedactAllMatches: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectMode: (EditorWorkspaceMode) -> Unit,
    onSelectTool: (ProEditorTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeFilled: () -> Unit,
    onUpdateTextStyle: ((ProTextStyleState) -> ProTextStyleState) -> Unit,
    onNudge: (Float, Float) -> Unit,
    onToggleSnap: () -> Unit,
    onSelectAnnotation: (String?) -> Unit,
    onZoomChange: (Float) -> Unit,
    onAddInkStroke: (List<NormPoint>) -> Unit,
    onAddBoxAnnotation: (NormRect) -> Unit,
    onPlacePendingAt: (Float, Float) -> Unit,
    onOpenTextDialog: (EditorDialogState.AddOrEditText) -> Unit,
    onOpenNoteDialog: (EditorDialogState.AddOrEditNote) -> Unit,
    onBeginDragMutation: () -> Unit,
    onEndDragMutation: () -> Unit,
    onMoveSelectedBy: (Float, Float) -> Unit,
    onResizeSelectedBy: (Float, Float) -> Unit,
    onDuplicateSelected: () -> Unit,
    onBringToFront: () -> Unit,
    onDeleteSelected: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onOpenPageOrganizer: () -> Unit,
    onClosePageOrganizer: () -> Unit,
    onToggleOrganizerSelection: () -> Unit,
    onToggleOrganizerSelectPage: (Int) -> Unit,
    onRotateSelectedPages: () -> Unit,
    onDeleteSelectedPages: () -> Unit,
    onExtractSelectedPages: () -> Unit,
    onSelectOrganizerPage: (Int) -> Unit,
    onSwapPages: (Int, Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onDeletePage: (Int) -> Unit,
    onOpenInsertPage: () -> Unit,
    onOpenWatermark: () -> Unit,
    onOpenSaveOptions: () -> Unit,
    onOpenClearAll: () -> Unit,
    onOpenAnnotate: () -> Unit,
    onCancelPending: () -> Unit,
    onCancelSave: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground()

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SaWLimSnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    ProEditorTopBar(
                        fileName = state.fileName,
                        hasUnsaved = state.hasUnsavedChanges,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        zoomScale = state.zoomScale,
                        isSearchOpen = state.isSearchOpen,
                        onBack = onBack,
                        onToggleSearch = onToggleSearch,
                        onUndo = onUndo,
                        onRedo = onRedo,
                        onResetZoom = { onZoomChange(1f) },
                        onSave = onOpenSaveOptions,
                        menuExpanded = menuExpanded,
                        onToggleMenu = { menuExpanded = !menuExpanded },
                        onDismissMenu = { menuExpanded = false },
                        onOpenWatermark = {
                            menuExpanded = false
                            onOpenWatermark()
                        },
                        onClearAll = {
                            menuExpanded = false
                            onOpenClearAll()
                        },
                        onOpenAnnotate = {
                            menuExpanded = false
                            onOpenAnnotate()
                        }
                    )

                    if (state.isOrganizerOpen) {
                        ProPageOrganizerGrid(
                            pageSlots = state.pageSlots,
                            thumbnails = state.thumbnails,
                            currentPageIndex = state.currentPageIndex,
                            selectionMode = state.organizerSelectionMode,
                            selectedIndices = state.selectedOrganizerIndices,
                            onToggleSelectionMode = onToggleOrganizerSelection,
                            onToggleSelectPage = onToggleOrganizerSelectPage,
                            onRotateSelected = onRotateSelectedPages,
                            onDeleteSelected = onDeleteSelectedPages,
                            onExtractSelected = onExtractSelectedPages,
                            onOpenWatermark = onOpenWatermark,
                            onSelectPage = onSelectOrganizerPage,
                            onSwapPages = onSwapPages,
                            onRotatePage = onRotatePage,
                            onDuplicatePage = onDuplicatePage,
                            onDeletePage = onDeletePage,
                            onInsertPage = onOpenInsertPage,
                            onClose = onClosePageOrganizer,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        FindAndRedactBar(
                            visible = state.isSearchOpen,
                            query = state.searchQuery,
                            matchCount = state.searchMatches.size,
                            activeIndex = state.activeSearchIndex,
                            onQueryChange = onSearchQueryChange,
                            onPrev = onPrevSearch,
                            onNext = onNextSearch,
                            onHighlightAll = onHighlightAllMatches,
                            onRedactAll = onRedactAllMatches,
                            onClose = onToggleSearch
                        )

                        ContextualStatusBanner(
                            state = state,
                            onCancelPending = onCancelPending
                        )

                        ProEditorCanvas(
                            state = state,
                            onSelectAnnotation = onSelectAnnotation,
                            onZoomChange = onZoomChange,
                            onAddInkStroke = onAddInkStroke,
                            onAddBoxAnnotation = onAddBoxAnnotation,
                            onPlacePendingAt = onPlacePendingAt,
                            onOpenTextDialog = onOpenTextDialog,
                            onOpenNoteDialog = onOpenNoteDialog,
                            onBeginDragMutation = onBeginDragMutation,
                            onEndDragMutation = onEndDragMutation,
                            onMoveSelectedBy = onMoveSelectedBy,
                            onResizeSelectedBy = onResizeSelectedBy,
                            onDuplicateSelected = onDuplicateSelected,
                            onBringToFront = onBringToFront,
                            onDeleteSelected = onDeleteSelected,
                            modifier = Modifier.weight(1f)
                        )

                        PageNavStrip(
                            currentPage = state.currentPageIndex,
                            totalPages = state.pageSlots.size.coerceAtLeast(1),
                            zoomScale = state.zoomScale,
                            onPrev = onPrevPage,
                            onNext = onNextPage,
                            onOpenOrganizer = onOpenPageOrganizer
                        )

                        ProPropertyInspector(
                            state = state,
                            onSelectColor = onSelectColor,
                            onStrokeWidthChange = onStrokeWidthChange,
                            onOpacityChange = onOpacityChange,
                            onSelectShapeKind = onSelectShapeKind,
                            onToggleShapeFilled = onToggleShapeFilled,
                            onUpdateTextStyle = onUpdateTextStyle,
                            onNudge = onNudge,
                            onToggleSnap = onToggleSnap
                        )

                        ProBottomStudioDock(
                            activeMode = state.workspaceMode,
                            activeTool = state.activeTool,
                            onSelectMode = onSelectMode,
                            onSelectTool = onSelectTool
                        )
                    }
                }

                if (state.isSaving) {
                    ProgressOverlay(
                        progress = null,
                        label = stringResource(R.string.tool_processing),
                        onCancel = onCancelSave
                    )
                }
            }
        }
    }
}

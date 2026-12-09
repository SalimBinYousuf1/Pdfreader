package com.example.feature.edit

import android.graphics.Bitmap
import com.example.data.prefs.AppPreferences
import com.example.domain.model.DocumentOverlayConfig
import com.example.domain.model.EditorPageSlot
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.PdfSearchMatch
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.StampPreset
import com.example.domain.model.TextAlignMode

enum class EditorWorkspaceMode {
    EDIT,
    MARKUP,
    SIGN_FILL,
    PAGES
}

enum class ProEditorTool(val defaultMode: EditorWorkspaceMode) {
    SELECT(EditorWorkspaceMode.EDIT),
    EDIT_PDF_TEXT(EditorWorkspaceMode.EDIT),
    ADD_TEXT(EditorWorkspaceMode.EDIT),
    ADD_IMAGE(EditorWorkspaceMode.EDIT),
    WHITEOUT(EditorWorkspaceMode.EDIT),
    REDACT(EditorWorkspaceMode.EDIT),

    PEN(EditorWorkspaceMode.MARKUP),
    MARKER(EditorWorkspaceMode.MARKUP),
    HIGHLIGHT(EditorWorkspaceMode.MARKUP),
    UNDERLINE(EditorWorkspaceMode.MARKUP),
    STRIKEOUT(EditorWorkspaceMode.MARKUP),
    SHAPE(EditorWorkspaceMode.MARKUP),
    STICKY_NOTE(EditorWorkspaceMode.MARKUP),

    SIGNATURE(EditorWorkspaceMode.SIGN_FILL),
    AUTOFILL_NAME(EditorWorkspaceMode.SIGN_FILL),
    STAMP(EditorWorkspaceMode.SIGN_FILL),
    CHECKMARK(EditorWorkspaceMode.SIGN_FILL),
    CROSS(EditorWorkspaceMode.SIGN_FILL),
    DATE_STAMP(EditorWorkspaceMode.SIGN_FILL);

    val isDragBoxTool: Boolean
        get() = this == HIGHLIGHT || this == UNDERLINE || this == STRIKEOUT ||
            this == SHAPE || this == WHITEOUT || this == REDACT

    val isFreehandTool: Boolean
        get() = this == PEN || this == MARKER
}

sealed interface PendingPlacement {
    data class SignatureStrokes(
        val strokes: List<List<com.example.domain.model.NormPoint>>,
        val colorArgb: Long
    ) : PendingPlacement

    data class TypedSignature(
        val text: String,
        val colorArgb: Long
    ) : PendingPlacement

    data class AutoFillName(val fullName: String) : PendingPlacement

    data class StampItem(
        val preset: StampPreset,
        val customLabel: String,
        val colorArgb: Long
    ) : PendingPlacement

    data class QuickShape(
        val kind: ShapeKind
    ) : PendingPlacement

    data object DateStamp : PendingPlacement

    data class ImageUri(val uriString: String) : PendingPlacement
}

data class EditorSnapshot(
    val pages: List<EditorPageSlot>,
    val annotations: List<StagedAnnotation>,
    val selectedId: String?
)

sealed interface EditorDialogState {
    data object None : EditorDialogState
    data class AddOrEditText(
        val existingId: String? = null,
        val initialText: String = "",
        val normX: Float = 0.12f,
        val normY: Float = 0.2f,
        val fontSizePt: Float = 14f,
        val replacingPdfSpanRect: com.example.domain.model.NormRect? = null
    ) : EditorDialogState

    data class AddOrEditNote(
        val existingId: String? = null,
        val initialText: String = "",
        val normX: Float = 0.25f,
        val normY: Float = 0.25f
    ) : EditorDialogState

    data object SignatureStudio : EditorDialogState
    data object StampPicker : EditorDialogState
    data object WatermarkStudio : EditorDialogState
    data object InsertPageSheet : EditorDialogState
    data object SaveOptions : EditorDialogState
    data object ClearAllConfirm : EditorDialogState
    data object OverwriteConfirm : EditorDialogState
    data object UnsavedChangesConfirm : EditorDialogState
}

data class ProTextStyleState(
    val fontSizePt: Float = 14f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val isStrikethrough: Boolean = false,
    val align: TextAlignMode = TextAlignMode.START,
    val hasWhiteBackground: Boolean = false
)

data class ProEditorUiState(
    val fileName: String = "Document.pdf",
    val userName: String = AppPreferences.DEFAULT_USER_NAME,
    val workspaceMode: EditorWorkspaceMode = EditorWorkspaceMode.EDIT,
    val activeTool: ProEditorTool = ProEditorTool.EDIT_PDF_TEXT,
    val activeShapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val activeShapeFilled: Boolean = false,
    val strokeWidthNorm: Float = 0.0055f,
    val textStyle: ProTextStyleState = ProTextStyleState(),
    val selectedColorArgb: Long = 0xFFE8193CL,
    val currentPageIndex: Int = 0,
    val pageSlots: List<EditorPageSlot> = emptyList(),
    val pageBitmap: Bitmap? = null,
    val pageAspectRatio: Float = 595f / 842f,
    val thumbnails: Map<String, Bitmap?> = emptyMap(),
    val detectedTextSpans: List<com.example.pdf.PdfTextSpan> = emptyList(),
    val isScanningText: Boolean = false,
    val annotations: List<StagedAnnotation> = emptyList(),
    val selectedAnnotationId: String? = null,
    val pendingPlacement: PendingPlacement? = null,
    val savedSignatures: List<com.example.domain.model.SavedSignature> = emptyList(),
    val dialogState: EditorDialogState = EditorDialogState.None,
    val zoomScale: Float = 1f,
    val snapGuidesEnabled: Boolean = true,
    val isSnappedCenterX: Boolean = false,
    val isSnappedCenterY: Boolean = false,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchMatches: List<PdfSearchMatch> = emptyList(),
    val activeSearchIndex: Int = -1,
    val documentOverlay: DocumentOverlayConfig = DocumentOverlayConfig(),
    val organizerSelectionMode: Boolean = false,
    val selectedOrganizerIndices: Set<Int> = emptySet(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
    val canOverwriteOriginal: Boolean = false,
    val isOrganizerOpen: Boolean = false,
    val isSaving: Boolean = false,
    val lastInsertedTemplate: PageBackgroundTemplate = PageBackgroundTemplate.BLANK
)

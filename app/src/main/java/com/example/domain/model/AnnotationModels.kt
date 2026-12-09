package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class NormPoint(
    val x: Float,
    val y: Float
)

@Serializable
data class NormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun normalized(): NormRect = NormRect(
        left = minOf(left, right).coerceIn(0f, 1f),
        top = minOf(top, bottom).coerceIn(0f, 1f),
        right = maxOf(left, right).coerceIn(0f, 1f),
        bottom = maxOf(top, bottom).coerceIn(0f, 1f)
    )

    fun translate(dx: Float, dy: Float): NormRect {
        val w = (right - left)
        val h = (bottom - top)
        val nl = (left + dx).coerceIn(0f, (1f - w).coerceAtLeast(0f))
        val nt = (top + dy).coerceIn(0f, (1f - h).coerceAtLeast(0f))
        return NormRect(nl, nt, nl + w, nt + h)
    }

    fun resizeBottomRight(dx: Float, dy: Float, minW: Float = 0.05f, minH: Float = 0.025f): NormRect {
        val n = normalized()
        val nr = (n.right + dx).coerceIn((n.left + minW).coerceAtMost(1f), 1f)
        val nb = (n.bottom + dy).coerceIn((n.top + minH).coerceAtMost(1f), 1f)
        return NormRect(n.left, n.top, nr, nb)
    }

    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

@Serializable
data class DocumentOverlayConfig(
    val watermarkText: String = "",
    val watermarkOpacity: Float = 0.14f,
    val showPageNumbers: Boolean = false,
    val headerPrefix: String = ""
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val matchedText: String,
    val rect: NormRect
)

enum class PdfPageSizePreset(val widthPt: Float, val heightPt: Float) {
    A4(595f, 842f),
    LETTER(612f, 792f),
    LEGAL(612f, 1008f)
}

enum class PdfOrientation {
    PORTRAIT,
    LANDSCAPE
}

enum class PdfTemplate {
    BLANK,
    LINED,
    GRID,
    CORNELL,
    DOCUMENT,
    LEGAL_PLEADING
}

enum class PageBackgroundTemplate {
    BLANK,
    LINED,
    GRID
}

data class PdfMakerConfig(
    val fileName: String,
    val title: String = "",
    val subtitle: String = "",
    val bodyText: String = "",
    val pageSize: PdfPageSizePreset = PdfPageSizePreset.A4,
    val orientation: PdfOrientation = PdfOrientation.PORTRAIT,
    val template: PdfTemplate = PdfTemplate.DOCUMENT,
    val minPageCount: Int = 1,
    val imageUris: List<String> = emptyList()
)

sealed interface PdfPageSource {
    data class Original(val originalIndex: Int) : PdfPageSource
    data class Blank(
        val widthPt: Float,
        val heightPt: Float,
        val template: PageBackgroundTemplate = PageBackgroundTemplate.BLANK
    ) : PdfPageSource
}

data class EditorPageSlot(
    val id: String,
    val source: PdfPageSource,
    val rotationDelta: Int = 0
)

@Serializable
enum class ShapeKind {
    RECTANGLE,
    ELLIPSE,
    LINE,
    ARROW,
    CHECKMARK,
    CROSS
}

@Serializable
enum class TextAlignMode {
    START,
    CENTER,
    END
}

@Serializable
enum class StampPreset(val defaultLabel: String, val defaultColorArgb: Long) {
    APPROVED("APPROVED", 0xFF16A34AL),
    CONFIDENTIAL("CONFIDENTIAL", 0xFFDC2626L),
    DRAFT("DRAFT", 0xFF2563EBL),
    REVIEWED("REVIEWED", 0xFF7C3AEDL),
    PAID("PAID", 0xFF059669L),
    COMPLETED("COMPLETED", 0xFFEA580CL),
    FILED("FILED", 0xFF1E3A8AL),
    CERTIFIED("CERTIFIED", 0xFF047857L),
    NOTARIZED("NOTARIZED", 0xFF4338CAL),
    EXHIBIT("EXHIBIT", 0xFFB45309L),
    ORIGINAL("ORIGINAL", 0xFF991B1BL)
}

@Serializable
data class SavedSignature(
    val id: String,
    val label: String,
    val colorArgb: Long,
    val strokes: List<List<NormPoint>>,
    val createdAt: Long = 0L
)

@Serializable
sealed interface StagedAnnotation {
    val id: String
    val pageIndex: Int
    val colorArgb: Long

    @Serializable
    data class InkStroke(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val strokeWidthNorm: Float = 0.006f,
        val points: List<NormPoint>,
        val opacity: Float = 1f
    ) : StagedAnnotation

    @Serializable
    data class Highlight(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val rect: NormRect,
        val opacity: Float = 0.38f
    ) : StagedAnnotation

    @Serializable
    data class Underline(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val rect: NormRect
    ) : StagedAnnotation

    @Serializable
    data class Strikeout(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val rect: NormRect
    ) : StagedAnnotation

    @Serializable
    data class Shape(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val kind: ShapeKind,
        val rect: NormRect,
        val strokeWidthNorm: Float = 0.0045f,
        val fillColorArgb: Long = 0L,
        val fillOpacity: Float = 0f,
        val opacity: Float = 1f
    ) : StagedAnnotation

    @Serializable
    data class FreeText(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val text: String,
        val rect: NormRect,
        val fontSizePt: Float = 14f,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val isUnderline: Boolean = false,
        val isStrikethrough: Boolean = false,
        val align: TextAlignMode = TextAlignMode.START,
        val bgColorArgb: Long = 0L,
        val bgOpacity: Float = 1f,
        val opacity: Float = 1f
    ) : StagedAnnotation

    @Serializable
    data class StickyNote(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val text: String,
        val rect: NormRect
    ) : StagedAnnotation

    @Serializable
    data class EmbeddedImage(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long = 0L,
        val imageUri: String,
        val rect: NormRect,
        val opacity: Float = 1f
    ) : StagedAnnotation

    @Serializable
    data class Redaction(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long = 0xFFFFFFFFL,
        val rect: NormRect
    ) : StagedAnnotation

    @Serializable
    data class Stamp(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val preset: StampPreset = StampPreset.APPROVED,
        val label: String = preset.defaultLabel,
        val rect: NormRect,
        val opacity: Float = 1f
    ) : StagedAnnotation
}

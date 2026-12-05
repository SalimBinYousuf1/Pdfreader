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
}

@Serializable
enum class ShapeKind {
    RECTANGLE,
    ELLIPSE,
    LINE
}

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
        val points: List<NormPoint>
    ) : StagedAnnotation

    @Serializable
    data class Highlight(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val rect: NormRect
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
        val rect: NormRect
    ) : StagedAnnotation

    @Serializable
    data class FreeText(
        override val id: String,
        override val pageIndex: Int,
        override val colorArgb: Long,
        val text: String,
        val rect: NormRect,
        val fontSizePt: Float = 14f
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
        val rect: NormRect
    ) : StagedAnnotation
}

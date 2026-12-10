package com.example.domain.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

enum class DocType(val extension: String, val mimeType: String) {
    Pdf("pdf", "application/pdf"),
    Docx("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    Txt("txt", "text/plain"),
    Xlsx("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    Pptx("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    Other("", "application/octet-stream");

    companion object {
        fun fromMimeAndName(mimeType: String?, name: String?): DocType {
            val lowerName = name.orEmpty().lowercase()
            val lowerMime = mimeType.orEmpty().lowercase()
            return when {
                lowerMime == "application/pdf" || lowerName.endsWith(".pdf") -> Pdf
                lowerMime == Docx.mimeType || lowerName.endsWith(".docx") -> Docx
                lowerMime.startsWith("text/") || lowerName.endsWith(".txt") -> Txt
                lowerMime == Xlsx.mimeType || lowerName.endsWith(".xlsx") -> Xlsx
                lowerMime == Pptx.mimeType || lowerName.endsWith(".pptx") -> Pptx
                else -> Other
            }
        }
    }
}

data class FileItem(
    val uri: String,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val lastOpened: Long?,
    val isFavorite: Boolean,
    val pageCount: Int?,
    val type: DocType,
    val mimeType: String,
    val available: Boolean = true
)

data class BookmarkItem(
    val id: Long,
    val uri: String,
    val fileName: String,
    val pageIndex: Int,
    val createdAt: Long,
    val sizeBytes: Long,
    val pageCount: Int?,
    val available: Boolean
)

enum class SortOrder(val key: String) {
    RECENT("RECENT"),
    NAME("NAME"),
    SIZE("SIZE");

    companion object {
        fun fromKey(key: String): SortOrder = entries.find { it.key == key } ?: RECENT
    }
}

enum class FilesFilter {
    ALL,
    RECENT,
    FAVORITES,
    LARGE_FILES
}

@Keep
@Serializable
enum class ToolType {
    MERGE,
    COMPRESS,
    ROTATE,
    PROTECT,
    UNLOCK,
    PDF_TO_IMAGE,
    IMAGE_TO_PDF,
    SPLIT,
    PDF_TO_WORD,
    WORD_TO_PDF,
    EXCEL_TO_PDF
}

enum class CompressionLevel {
    HIGH,
    MEDIUM,
    LOW
}

enum class ImageExportFormat(val extension: String, val mimeType: String) {
    PNG("png", "image/png"),
    JPG("jpg", "image/jpeg")
}

sealed interface ToolResult {
    data class Success(
        val outputUris: List<String>,
        val summary: String,
        val isBasicConversion: Boolean = false,
        val alreadyOptimized: Boolean = false
    ) : ToolResult

    data class Failure(val error: com.example.domain.error.AppError) : ToolResult
}

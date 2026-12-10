package com.example.data.saf

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.domain.model.DocType
import com.example.util.AppLogger
import com.example.util.DeviceStoragePermissionHelper
import com.example.util.PdfNotificationHelper
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class DocumentMetadata(
    val displayName: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
    val pageCount: Int?
)

class DocumentMetadataReader(private val context: Context) {

    suspend fun readMetadata(uri: Uri): DocumentMetadata? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName: String? = null
            var sizeBytes: Long? = null
            var lastModified = System.currentTimeMillis()

            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val file = uri.path?.let { File(it) }
                if (file != null && file.exists()) {
                    displayName = file.name
                    sizeBytes = file.length()
                    lastModified = file.lastModified()
                } else {
                    return@withContext null
                }
            } else {
                resolver.query(
                    uri,
                    arrayOf(
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                        if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            lastModified = cursor.getLong(modIdx)
                        }
                    }
                }
            }

            if (sizeBytes == null) {
                sizeBytes = resolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                    }
                    total
                } ?: 0L
            }

            val finalName = displayName?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "Document"

            val mimeType = resolver.getType(uri)
                ?: DocType.fromMimeAndName(null, finalName).mimeType

            val docType = DocType.fromMimeAndName(mimeType, finalName)
            val pageCount = if (docType == DocType.Pdf) {
                readPdfPageCount(uri)
            } else {
                null
            }

            DocumentMetadata(
                displayName = finalName,
                sizeBytes = sizeBytes ?: 0L,
                lastModified = lastModified,
                mimeType = mimeType,
                pageCount = pageCount
            )
        } catch (t: Throwable) {
            AppLogger.e("Metadata read failed", t)
            null
        }
    }

    private fun readPdfPageCount(uri: Uri): Int? {
        val rendererCount = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
        } catch (_: Throwable) {
            null
        }
        if (rendererCount != null) return rendererCount
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.numberOfPages
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}

class UriResolver(private val context: Context) {

    fun takePersistableReadPermission(uri: Uri) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some temporary providers (e.g. external ACTION_VIEW) do not support persistable grants.
        }
    }

    fun takePersistableTreePermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
        }
    }

    fun isUriAccessible(uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            when {
                uri.scheme == ContentResolver.SCHEME_FILE -> {
                    val path = uri.path ?: return false
                    File(path).let { it.exists() && it.canRead() }
                }
                uri.authority == MediaStore.AUTHORITY -> {
                    if (hasAllFilesAccess() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        true
                    } else {
                        context.contentResolver.query(
                            uri,
                            arrayOf(BaseColumns._ID),
                            null,
                            null,
                            null
                        )?.use { it.moveToFirst() } ?: false
                    }
                }
                uri.authority == "${context.packageName}.fileprovider" -> true
                else -> {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun hasWritePermission(uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            val path = uri.path ?: return false
            return File(path).canWrite()
        }
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == uri && perm.isWritePermission
        }
    }

    fun hasNotificationPermission(): Boolean =
        PdfNotificationHelper.hasNotificationPermission(context)

    fun hasAllFilesAccess(): Boolean =
        DeviceStoragePermissionHelper.hasAllFilesAccess(context)
}

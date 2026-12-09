package com.example.data.repository

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.AnnotationDao
import com.example.data.local.AnnotationEntity
import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.saf.DocumentMetadataReader
import com.example.data.saf.UriResolver
import com.example.domain.model.BookmarkItem
import com.example.domain.model.DocType
import com.example.domain.model.FileItem
import com.example.domain.model.StagedAnnotation
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class FileRepository(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val metadataReader: DocumentMetadataReader,
    private val uriResolver: UriResolver
) {
    fun observeAll(): Flow<List<FileItem>> = documentDao.observeAll().map { list ->
        list.map { it.toDomain(uriResolver.isUriAccessible(it.uri)) }
    }.flowOn(Dispatchers.IO)

    fun observeRecent(): Flow<List<FileItem>> = documentDao.observeRecent().map { list ->
        list.map { it.toDomain(uriResolver.isUriAccessible(it.uri)) }
    }.flowOn(Dispatchers.IO)

    fun observeFavorites(): Flow<List<FileItem>> = documentDao.observeFavorites().map { list ->
        list.map { it.toDomain(uriResolver.isUriAccessible(it.uri)) }
    }.flowOn(Dispatchers.IO)

    fun observeLargeFiles(): Flow<List<FileItem>> = documentDao.observeLargeFiles().map { list ->
        list.map { it.toDomain(uriResolver.isUriAccessible(it.uri)) }
    }.flowOn(Dispatchers.IO)

    fun observeByUri(uri: String): Flow<FileItem?> = documentDao.observeByUri(uri).map { entity ->
        entity?.toDomain(uriResolver.isUriAccessible(entity.uri))
    }.flowOn(Dispatchers.IO)

    suspend fun getByUri(uri: String): FileItem? = withContext(Dispatchers.IO) {
        documentDao.getByUri(uri)?.let { it.toDomain(uriResolver.isUriAccessible(it.uri)) }
    }

    suspend fun importUri(uri: Uri, markOpened: Boolean = false): FileItem? = withContext(Dispatchers.IO) {
        uriResolver.takePersistableReadPermission(uri)
        val uriStr = uri.toString()
        val existing = documentDao.getByUri(uriStr)
        val metadata = metadataReader.readMetadata(uri)
        val now = System.currentTimeMillis()

        val entity = if (existing != null) {
            existing.copy(
                displayName = metadata?.displayName ?: existing.displayName,
                sizeBytes = metadata?.sizeBytes ?: existing.sizeBytes,
                lastModified = metadata?.lastModified ?: existing.lastModified,
                lastOpened = if (markOpened) now else existing.lastOpened,
                pageCount = metadata?.pageCount ?: existing.pageCount,
                mimeType = metadata?.mimeType ?: existing.mimeType
            )
        } else {
            val fallbackName = uri.lastPathSegment?.substringAfterLast('/') ?: "Document"
            DocumentEntity(
                uri = uriStr,
                displayName = metadata?.displayName ?: fallbackName,
                sizeBytes = metadata?.sizeBytes ?: 0L,
                lastModified = metadata?.lastModified ?: now,
                lastOpened = if (markOpened) now else null,
                isFavorite = false,
                pageCount = metadata?.pageCount,
                mimeType = metadata?.mimeType ?: DocType.fromMimeAndName(null, fallbackName).mimeType,
                addedAt = now
            )
        }
        documentDao.upsert(entity)
        entity.toDomain(uriResolver.isUriAccessible(uriStr))
    }

    suspend fun syncBrowseFolder(treeUri: Uri, maxFiles: Int = 250): Int = withContext(Dispatchers.IO) {
        try {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
            if (!root.canRead()) return@withContext 0

            val supportedExtensions = setOf("pdf", "txt", "docx", "xlsx", "pptx")
            var importedCount = 0

            suspend fun scanDir(dir: DocumentFile, depth: Int) {
                if (importedCount >= maxFiles) return
                val children = try {
                    dir.listFiles()
                } catch (_: Throwable) {
                    emptyArray()
                }
                for (child in children) {
                    if (importedCount >= maxFiles) break
                    if (child.isDirectory) {
                        if (depth < 1) scanDir(child, depth + 1)
                    } else if (child.isFile) {
                        val name = child.name.orEmpty()
                        val ext = name.substringAfterLast('.', "").lowercase()
                        val mime = child.type.orEmpty().lowercase()
                        val docType = DocType.fromMimeAndName(mime, name)
                        if (ext in supportedExtensions || docType != DocType.Other) {
                            val uriStr = child.uri.toString()
                            val existing = documentDao.getByUri(uriStr)
                            val size = child.length().coerceAtLeast(0L)
                            val mod = child.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                            val resolvedMime = mime.ifBlank { docType.mimeType }
                            if (existing == null) {
                                val pageCount = if (docType == DocType.Pdf) {
                                    metadataReader.readMetadata(child.uri)?.pageCount
                                } else null
                                documentDao.upsert(
                                    DocumentEntity(
                                        uri = uriStr,
                                        displayName = name.ifBlank { "Document" },
                                        sizeBytes = size,
                                        lastModified = mod,
                                        lastOpened = null,
                                        isFavorite = false,
                                        pageCount = pageCount,
                                        mimeType = resolvedMime,
                                        addedAt = System.currentTimeMillis()
                                    )
                                )
                            } else {
                                documentDao.upsert(
                                    existing.copy(
                                        displayName = name.ifBlank { existing.displayName },
                                        sizeBytes = if (size > 0L) size else existing.sizeBytes,
                                        lastModified = mod,
                                        mimeType = resolvedMime
                                    )
                                )
                            }
                            importedCount++
                        }
                    }
                }
            }

            scanDir(root, 0)
            importedCount
        } catch (t: Throwable) {
            AppLogger.e("Failed to sync SAF browse folder", t)
            0
        }
    }

    suspend fun markOpened(uriString: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = documentDao.getByUri(uriString)
        if (existing != null) {
            documentDao.updateLastOpened(uriString, now)
        } else {
            importUri(Uri.parse(uriString), markOpened = true)
        }
    }

    suspend fun updatePageCount(uriString: String, pageCount: Int) = withContext(Dispatchers.IO) {
        documentDao.updatePageCount(uriString, pageCount)
    }

    suspend fun updateFileStats(uriString: String, sizeBytes: Long) = withContext(Dispatchers.IO) {
        documentDao.updateFileStats(uriString, System.currentTimeMillis(), sizeBytes)
    }

    suspend fun toggleFavorite(uriString: String) = withContext(Dispatchers.IO) {
        val current = documentDao.getByUri(uriString) ?: return@withContext
        documentDao.setFavorite(uriString, !current.isFavorite)
    }

    data class RenameResult(
        val renamedOnDevice: Boolean,
        val finalUri: String
    )

    /**
     * Renames a document on provider/device when supported, otherwise updates display name in SaWLim.
     */
    suspend fun renameFile(uriString: String, newName: String): RenameResult = withContext(Dispatchers.IO) {
        val sanitized = newName.trim().ifEmpty { return@withContext RenameResult(false, uriString) }
        val uri = Uri.parse(uriString)
        var renamedOnDevice = false
        var newUriString = uriString

        if (uri.scheme == ContentResolver.SCHEME_FILE && uri.path != null) {
            val file = File(uri.path!!)
            val target = File(file.parentFile, sanitized)
            if (file.exists() && file.renameTo(target)) {
                renamedOnDevice = true
                newUriString = Uri.fromFile(target).toString()
            }
        } else if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, sanitized)
                if (renamedUri != null) {
                    renamedOnDevice = true
                    newUriString = renamedUri.toString()
                    uriResolver.takePersistableReadPermission(renamedUri)
                }
            } catch (_: Throwable) {
                AppLogger.d("Provider does not allow rename")
            }
        }

        if (newUriString != uriString) {
            documentDao.migrateUriAndName(uriString, newUriString, sanitized)
        } else {
            documentDao.updateDisplayName(uriString, sanitized)
        }
        RenameResult(renamedOnDevice = renamedOnDevice, finalUri = newUriString)
    }

    suspend fun removeFromList(uriString: String) = withContext(Dispatchers.IO) {
        documentDao.deleteByUri(uriString)
    }

    suspend fun clearRecent() = withContext(Dispatchers.IO) {
        documentDao.clearRecent()
    }

    private fun DocumentEntity.toDomain(available: Boolean): FileItem {
        return FileItem(
            uri = uri,
            name = displayName,
            sizeBytes = sizeBytes,
            lastModified = lastModified,
            lastOpened = lastOpened,
            isFavorite = isFavorite,
            pageCount = pageCount,
            type = DocType.fromMimeAndName(mimeType, displayName),
            mimeType = mimeType,
            available = available
        )
    }
}

class BookmarkRepository(
    private val bookmarkDao: BookmarkDao,
    private val uriResolver: UriResolver
) {
    fun observeAll(): Flow<List<BookmarkItem>> = bookmarkDao.observeAllBookmarks().map { list ->
        list.map { item ->
            BookmarkItem(
                id = item.id,
                uri = item.uri,
                fileName = item.displayName,
                pageIndex = item.pageIndex,
                createdAt = item.createdAt,
                sizeBytes = item.sizeBytes,
                pageCount = item.pageCount,
                available = uriResolver.isUriAccessible(item.uri)
            )
        }
    }.flowOn(Dispatchers.IO)

    fun observeBookmarkedPages(uriString: String): Flow<Set<Int>> =
        bookmarkDao.observeBookmarkedPages(uriString).map { it.toSet() }

    suspend fun toggleBookmark(uriString: String, pageIndex: Int): Boolean = withContext(Dispatchers.IO) {
        val existing = bookmarkDao.getBookmark(uriString, pageIndex)
        if (existing != null) {
            bookmarkDao.delete(uriString, pageIndex)
            false
        } else {
            bookmarkDao.insert(
                BookmarkEntity(
                    uri = uriString,
                    pageIndex = pageIndex,
                    createdAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun removeBookmark(id: Long) = withContext(Dispatchers.IO) {
        bookmarkDao.deleteById(id)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        bookmarkDao.clearAll()
    }
}

class AnnotationRepository(
    private val annotationDao: AnnotationDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeAnnotations(uriString: String): Flow<List<StagedAnnotation>> =
        annotationDao.observeByUri(uriString).map { list ->
            list.mapNotNull { entity ->
                try {
                    json.decodeFromString<StagedAnnotation>(entity.payloadJson)
                } catch (_: Throwable) {
                    null
                }
            }
        }

    suspend fun getAnnotations(uriString: String): List<StagedAnnotation> = withContext(Dispatchers.IO) {
        annotationDao.getByUri(uriString).mapNotNull { entity ->
            try {
                json.decodeFromString<StagedAnnotation>(entity.payloadJson)
            } catch (_: Throwable) {
                null
            }
        }
    }

    suspend fun saveAnnotations(uriString: String, annotations: List<StagedAnnotation>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entities = annotations.map { ann ->
            AnnotationEntity(
                uri = uriString,
                pageIndex = ann.pageIndex,
                type = ann::class.simpleName ?: "Annotation",
                payloadJson = json.encodeToString(ann),
                createdAt = now
            )
        }
        annotationDao.deleteByUri(uriString)
        if (entities.isNotEmpty()) {
            annotationDao.insertAll(entities)
        }
    }
}

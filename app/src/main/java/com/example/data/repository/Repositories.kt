package com.example.data.repository

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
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

    data class ConnectedFolderInfo(
        val uri: String,
        val displayName: String,
        val canRead: Boolean,
        val canWrite: Boolean
    )

    fun getConnectedFolders(extraTreeUri: String? = null): List<ConnectedFolderInfo> {
        val result = linkedMapOf<String, ConnectedFolderInfo>()
        runCatching {
            context.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission }
                .forEach { perm ->
                    val uriStr = perm.uri.toString()
                    val isTree = runCatching { DocumentsContract.isTreeUri(perm.uri) }.getOrDefault(false) ||
                        uriStr.contains("/tree/")
                    if (isTree) {
                        val doc = runCatching { DocumentFile.fromTreeUri(context, perm.uri) }.getOrNull()
                        val fallbackLabel = perm.uri.lastPathSegment
                            ?.substringAfterLast(':')
                            ?.substringAfterLast('/')
                            ?.ifBlank { null }
                            ?: "Folder"
                        result[uriStr] = ConnectedFolderInfo(
                            uri = uriStr,
                            displayName = doc?.name?.takeIf { it.isNotBlank() } ?: fallbackLabel,
                            canRead = doc?.canRead() ?: false,
                            canWrite = perm.isWritePermission && (doc?.canWrite() ?: false)
                        )
                    }
                }
        }
        if (!extraTreeUri.isNullOrBlank() && !result.containsKey(extraTreeUri)) {
            val parsed = runCatching { Uri.parse(extraTreeUri) }.getOrNull()
            if (parsed != null) {
                val doc = runCatching { DocumentFile.fromTreeUri(context, parsed) }.getOrNull()
                if (doc != null && doc.canRead()) {
                    result[extraTreeUri] = ConnectedFolderInfo(
                        uri = extraTreeUri,
                        displayName = doc.name?.takeIf { it.isNotBlank() }
                            ?: parsed.lastPathSegment?.substringAfterLast(':')?.ifBlank { null }
                            ?: "Folder",
                        canRead = true,
                        canWrite = doc.canWrite()
                    )
                }
            }
        }
        return result.values.toList()
    }

    fun disconnectFolder(treeUri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    suspend fun syncAllAccessibleDocuments(extraTreeUri: String? = null): Int = withContext(Dispatchers.IO) {
        var total = 0
        val seenPaths = HashSet<String>()

        // Prune deleted local file:// entries so removed PDFs vanish automatically
        runCatching {
            val allExisting = documentDao.getAllOnce()
            allExisting.forEach { entity ->
                val uri = Uri.parse(entity.uri)
                if (uri.scheme == ContentResolver.SCHEME_FILE) {
                    val path = uri.path
                    if (path != null && !File(path).exists()) {
                        documentDao.deleteByUri(entity.uri)
                    }
                }
            }
        }

        total += syncAppExportsDirectory(seenPaths)

        if (uriResolver.hasAllFilesAccess()) {
            total += syncSharedStorageFilesystem(seenPaths, maxFiles = 500)
        } else {
            val folders = getConnectedFolders(extraTreeUri)
            folders.filter { it.canRead }.forEach { folder ->
                total += syncBrowseFolder(Uri.parse(folder.uri), maxFiles = 400)
            }
        }

        total += syncReadableMediaStorePdfs(seenPaths, maxFiles = 250)
        total
    }

    private suspend fun syncAppExportsDirectory(seenPaths: MutableSet<String>): Int {
        var count = 0
        runCatching {
            val exportsDir = File(context.filesDir, "exports")
            if (!exportsDir.exists()) return 0
            val supportedExtensions = setOf("pdf", "txt", "docx", "xlsx", "pptx")
            val files = exportsDir.listFiles().orEmpty()
            for (file in files) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase()
                if (ext !in supportedExtensions) continue
                seenPaths.add(file.absolutePath.lowercase())
                if (upsertLocalFile(file, forceRefreshMetadata = false)) {
                    count++
                }
            }
        }
        return count
    }

    private suspend fun syncSharedStorageFilesystem(
        seenPaths: MutableSet<String>,
        maxFiles: Int = 500
    ): Int {
        var count = 0
        runCatching {
            @Suppress("DEPRECATION")
            val root = Environment.getExternalStorageDirectory() ?: return 0
            if (!root.exists() || !root.canRead()) return 0

            val supportedExtensions = setOf("pdf", "txt", "docx", "xlsx", "pptx")
            val discovered = ArrayList<File>(128)
            val queue = ArrayDeque<Pair<File, Int>>()
            queue.add(root to 0)

            while (queue.isNotEmpty() && discovered.size < maxFiles * 2) {
                val (dir, depth) = queue.removeFirst()
                val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
                // Prioritize user-facing folders at root level first
                val ordered = if (depth == 0) {
                    val priority = mapOf("download" to 0, "downloads" to 0, "documents" to 1, "whatsapp" to 2, "telegram" to 3)
                    children.sortedBy { priority[it.name.lowercase()] ?: 10 }
                } else {
                    children.asList()
                }
                for (child in ordered) {
                    val name = child.name
                    if (name.startsWith(".")) continue
                    if (child.isDirectory) {
                        val lower = name.lowercase()
                        val rel = child.absolutePath.lowercase()
                        if (rel.endsWith("/android/data") || rel.endsWith("/android/obb") || lower == "cache") {
                            continue
                        }
                        if (depth < 6) {
                            queue.add(child to depth + 1)
                        }
                    } else if (child.isFile) {
                        val ext = child.extension.lowercase()
                        if (ext in supportedExtensions) {
                            discovered.add(child)
                        }
                    }
                }
            }

            discovered.sortByDescending { it.lastModified() }
            for (file in discovered.take(maxFiles)) {
                seenPaths.add(file.absolutePath.lowercase())
                if (upsertLocalFile(file, forceRefreshMetadata = false)) {
                    count++
                }
            }
        }.onFailure {
            AppLogger.e("Failed scanning shared storage filesystem", it)
        }
        return count
    }

    private suspend fun upsertLocalFile(file: File, forceRefreshMetadata: Boolean): Boolean {
        val uri = Uri.fromFile(file)
        val uriStr = uri.toString()
        val existing = documentDao.getByUri(uriStr)
        val docType = DocType.fromMimeAndName(null, file.name)
        val size = file.length().coerceAtLeast(0L)
        val mod = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
        if (existing == null) {
            val pageCount = if (docType == DocType.Pdf) {
                metadataReader.readMetadata(uri)?.pageCount
            } else null
            documentDao.upsert(
                DocumentEntity(
                    uri = uriStr,
                    displayName = file.name,
                    sizeBytes = size,
                    lastModified = mod,
                    lastOpened = null,
                    isFavorite = false,
                    pageCount = pageCount,
                    mimeType = docType.mimeType,
                    addedAt = System.currentTimeMillis()
                )
            )
            return true
        } else if (forceRefreshMetadata || existing.sizeBytes != size || existing.lastModified != mod) {
            val pageCount = if (docType == DocType.Pdf) {
                metadataReader.readMetadata(uri)?.pageCount ?: existing.pageCount
            } else existing.pageCount
            documentDao.upsert(
                existing.copy(
                    displayName = file.name,
                    sizeBytes = size,
                    lastModified = mod,
                    pageCount = pageCount,
                    mimeType = docType.mimeType
                )
            )
        }
        return true
    }

    private suspend fun syncReadableMediaStorePdfs(
        seenPaths: MutableSet<String>,
        maxFiles: Int = 250
    ): Int {
        var count = 0
        val hasFullAccess = uriResolver.hasAllFilesAccess()
        runCatching {
            val collection = if (hasFullAccess || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                MediaStore.Files.getContentUri("external")
            } else {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
            }
            @Suppress("DEPRECATION")
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.DATA
            )
            val selection =
                "${MediaStore.MediaColumns.MIME_TYPE} = ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("application/pdf", "%.pdf")
            val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            context.contentResolver.query(collection, projection, selection, args, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                while (cursor.moveToNext() && count < maxFiles) {
                    if (idCol < 0) break
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (!filePath.isNullOrBlank() && seenPaths.contains(filePath.lowercase())) {
                        continue
                    }
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    if (!uriResolver.isUriAccessible(contentUri.toString())) continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "Document.pdf"
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val modSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val modMs = if (modSec > 0L) modSec * 1000L else System.currentTimeMillis()
                    val uriStr = contentUri.toString()
                    val existing = documentDao.getByUri(uriStr)
                    if (existing == null) {
                        val pageCount = metadataReader.readMetadata(contentUri)?.pageCount
                        documentDao.upsert(
                            DocumentEntity(
                                uri = uriStr,
                                displayName = name.ifBlank { "Document.pdf" },
                                sizeBytes = size,
                                lastModified = modMs,
                                lastOpened = null,
                                isFavorite = false,
                                pageCount = pageCount,
                                mimeType = DocType.Pdf.mimeType,
                                addedAt = System.currentTimeMillis()
                            )
                        )
                    } else if (existing.sizeBytes != size || existing.lastModified != modMs) {
                        documentDao.upsert(
                            existing.copy(
                                displayName = name.ifBlank { existing.displayName },
                                sizeBytes = if (size > 0L) size else existing.sizeBytes,
                                lastModified = modMs
                            )
                        )
                    }
                    count++
                }
            }
        }
        return count
    }

    suspend fun syncBrowseFolder(treeUri: Uri, maxFiles: Int = 400): Int = withContext(Dispatchers.IO) {
        try {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
            if (!root.canRead()) return@withContext 0

            val supportedExtensions = setOf("pdf", "txt", "docx", "xlsx", "pptx")
            var importedCount = 0
            val visitedDirs = HashSet<String>()

            suspend fun scanDir(dir: DocumentFile, depth: Int) {
                if (importedCount >= maxFiles) return
                val dirKey = dir.uri.toString()
                if (!visitedDirs.add(dirKey)) return
                val children = try {
                    dir.listFiles()
                } catch (_: Throwable) {
                    emptyArray()
                }
                for (child in children) {
                    if (importedCount >= maxFiles) break
                    if (child.isDirectory) {
                        if (depth < 3) scanDir(child, depth + 1)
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

        val filePath = uri.path
        if (uri.scheme == ContentResolver.SCHEME_FILE && filePath != null) {
            val file = File(filePath)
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

package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY COALESCE(lastOpened, addedAt) DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents")
    suspend fun getAllOnce(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE lastOpened IS NOT NULL ORDER BY lastOpened DESC")
    fun observeRecent(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isFavorite = 1 ORDER BY COALESCE(lastOpened, addedAt) DESC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE sizeBytes > 5242880 ORDER BY sizeBytes DESC")
    fun observeLargeFiles(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE uri = :uri LIMIT 1")
    fun observeByUri(uri: String): Flow<DocumentEntity?>

    @Upsert
    suspend fun upsert(entity: DocumentEntity)

    @Query("UPDATE documents SET isFavorite = :isFavorite WHERE uri = :uri")
    suspend fun setFavorite(uri: String, isFavorite: Boolean)

    @Query("UPDATE documents SET lastOpened = :lastOpened WHERE uri = :uri")
    suspend fun updateLastOpened(uri: String, lastOpened: Long)

    @Query("UPDATE documents SET pageCount = :pageCount WHERE uri = :uri")
    suspend fun updatePageCount(uri: String, pageCount: Int)

    @Query("SELECT * FROM bookmarks WHERE uri = :uri")
    suspend fun getBookmarksForMigration(uri: String): List<BookmarkEntity>

    @Query("SELECT * FROM annotations WHERE uri = :uri")
    suspend fun getAnnotationsForMigration(uri: String): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarksForMigration(entities: List<BookmarkEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnnotationsForMigration(entities: List<AnnotationEntity>)

    @Transaction
    suspend fun migrateUriAndName(oldUri: String, newUri: String, newName: String) {
        val existing = getByUri(oldUri) ?: return
        val bookmarks = getBookmarksForMigration(oldUri)
        val annotations = getAnnotationsForMigration(oldUri)
        upsert(existing.copy(uri = newUri, displayName = newName))
        if (bookmarks.isNotEmpty()) {
            insertBookmarksForMigration(bookmarks.map { it.copy(id = 0L, uri = newUri) })
        }
        if (annotations.isNotEmpty()) {
            insertAnnotationsForMigration(annotations.map { it.copy(id = 0L, uri = newUri) })
        }
        deleteByUri(oldUri)
    }

    @Query("UPDATE documents SET displayName = :newName WHERE uri = :uri")
    suspend fun updateDisplayName(uri: String, newName: String)

    @Query("UPDATE documents SET lastModified = :lastModified, sizeBytes = :sizeBytes WHERE uri = :uri")
    suspend fun updateFileStats(uri: String, lastModified: Long, sizeBytes: Long)

    @Query("DELETE FROM documents WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("UPDATE documents SET lastOpened = NULL")
    suspend fun clearRecent()
}

@Dao
interface BookmarkDao {
    @Query(
        """
        SELECT b.id, b.uri, b.pageIndex, b.createdAt, d.displayName, d.sizeBytes, d.pageCount
        FROM bookmarks b
        INNER JOIN documents d ON b.uri = d.uri
        ORDER BY b.createdAt DESC
        """
    )
    fun observeAllBookmarks(): Flow<List<BookmarkWithDocument>>

    @Query("SELECT pageIndex FROM bookmarks WHERE uri = :uri")
    fun observeBookmarkedPages(uri: String): Flow<List<Int>>

    @Query("SELECT * FROM bookmarks WHERE uri = :uri AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getBookmark(uri: String, pageIndex: Int): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE uri = :uri AND pageIndex = :pageIndex")
    suspend fun delete(uri: String, pageIndex: Int)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAll()
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE uri = :uri ORDER BY createdAt ASC")
    fun observeByUri(uri: String): Flow<List<AnnotationEntity>>

    @Query("SELECT * FROM annotations WHERE uri = :uri ORDER BY createdAt ASC")
    suspend fun getByUri(uri: String): List<AnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AnnotationEntity>)

    @Query("DELETE FROM annotations WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)
}

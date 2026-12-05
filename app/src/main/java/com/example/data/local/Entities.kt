package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val lastOpened: Long?,
    val isFavorite: Boolean,
    val pageCount: Int?,
    val mimeType: String,
    val addedAt: Long
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["uri"],
            childColumns = ["uri"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["uri", "pageIndex"], unique = true)
    ]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uri: String,
    val pageIndex: Int,
    val createdAt: Long
)

@Entity(
    tableName = "annotations",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["uri"],
            childColumns = ["uri"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["uri"])
    ]
)
data class AnnotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val uri: String,
    val pageIndex: Int,
    val type: String,
    val payloadJson: String,
    val createdAt: Long
)

data class BookmarkWithDocument(
    val id: Long,
    val uri: String,
    val pageIndex: Int,
    val createdAt: Long,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int?
)

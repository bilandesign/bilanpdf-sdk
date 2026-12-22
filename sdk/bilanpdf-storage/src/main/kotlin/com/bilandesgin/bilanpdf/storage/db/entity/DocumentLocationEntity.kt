package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bilandesgin.bilanpdf.storage.model.AccessState

/**
 * One physical location (URI) of a document. The original file is never copied
 * or deleted by the storage layer.
 */
@Entity(
    tableName = "document_locations",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["uri"], unique = true),
        Index("documentId"),
        Index("folderId")
    ]
)
data class DocumentLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val folderId: Long? = null,
    val accessState: AccessState,
    val addedAt: Long,
    val lastSeenAt: Long
)

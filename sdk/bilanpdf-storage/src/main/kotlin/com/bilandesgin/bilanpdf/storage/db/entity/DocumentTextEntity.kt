package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Extracted text of one page. [normalizedText] is the search-friendly form
 * produced by the search layer, kept separate from the original text.
 */
@Entity(
    tableName = "document_text",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("documentId"),
        Index(value = ["documentId", "pageIndex"], unique = true)
    ]
)
data class DocumentTextEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val pageIndex: Int,
    val text: String,
    val normalizedText: String,
    val extractedAt: Long
)

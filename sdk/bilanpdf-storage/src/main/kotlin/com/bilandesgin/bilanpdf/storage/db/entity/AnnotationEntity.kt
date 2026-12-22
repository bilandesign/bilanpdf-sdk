package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.bilandesgin.bilanpdf.storage.model.AnnotationType

/**
 * A standard annotation. [id] is a stable UUID that can be mapped to the PDF
 * annotation name (/NM) when exporting.
 */
@Entity(
    tableName = "annotations",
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
        Index(value = ["documentId", "pageIndex"])
    ]
)
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val documentId: Long,
    val pageIndex: Int,
    val type: AnnotationType,
    val color: Int,
    val contents: String?,
    val createdAt: Long,
    val updatedAt: Long
)

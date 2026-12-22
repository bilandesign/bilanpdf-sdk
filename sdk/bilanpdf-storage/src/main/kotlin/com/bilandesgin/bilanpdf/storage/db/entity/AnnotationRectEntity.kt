package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** One normalized rectangle of an annotation, ordered by [rectIndex]. */
@Entity(
    tableName = "annotation_rects",
    primaryKeys = ["annotationId", "rectIndex"],
    foreignKeys = [
        ForeignKey(
            entity = AnnotationEntity::class,
            parentColumns = ["id"],
            childColumns = ["annotationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("annotationId")]
)
data class AnnotationRectEntity(
    val annotationId: String,
    val rectIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

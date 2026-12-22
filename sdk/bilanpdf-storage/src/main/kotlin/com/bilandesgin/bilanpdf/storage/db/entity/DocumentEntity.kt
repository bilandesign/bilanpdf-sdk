package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A logical document. Multiple [DocumentLocationEntity] rows point to the same
 * document when identical content exists in several places.
 *
 * [contentKey] is `v<algorithm>:<size>:<sha256>`; null until the file has been
 * fingerprinted. SQLite allows many nulls in a unique index.
 */
@Entity(
    tableName = "documents",
    indices = [Index(value = ["contentKey"], unique = true)]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val pageCount: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val contentKey: String? = null,
    val isFavorite: Boolean = false
)

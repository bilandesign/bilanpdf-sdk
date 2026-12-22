package com.bilandesgin.bilanpdf.storage.db

import androidx.room.Embedded
import androidx.room.Relation
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentLocationEntity

data class DocumentWithLocations(
    @Embedded val document: DocumentEntity,
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val locations: List<DocumentLocationEntity>
)

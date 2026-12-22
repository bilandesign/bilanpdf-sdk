package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions

/**
 * Full-text index over [DocumentTextEntity.normalizedText].
 *
 * External content: the indexed text lives in `document_text` and Room keeps
 * the index in sync through generated triggers.
 */
@Fts4(
    contentEntity = DocumentTextEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61
)
@Entity(tableName = "document_text_fts")
data class DocumentTextFts(
    val normalizedText: String
)

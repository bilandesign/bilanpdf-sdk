package com.bilandesgin.bilanpdf.storage.db

/** Last time a document was opened, for the "recent" library sort. */
data class DocumentOpenTime(
    val documentId: Long,
    val lastOpenedAt: Long
)

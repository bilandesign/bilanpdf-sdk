package com.bilandesgin.bilanpdf.storage.db

/** Last reading session of one document, for the history list. */
data class RecentDocument(
    val documentId: Long,
    val title: String,
    val startedAt: Long,
    val lastPage: Int
)

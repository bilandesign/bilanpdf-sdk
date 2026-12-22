package com.bilandesgin.bilanpdf.storage.db

/** One page matching a text search. */
data class SearchHit(
    val documentId: Long,
    val pageIndex: Int,
    val text: String
)

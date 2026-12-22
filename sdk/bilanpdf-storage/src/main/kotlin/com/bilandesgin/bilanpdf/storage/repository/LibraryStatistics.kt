package com.bilandesgin.bilanpdf.storage.repository

/** Aggregate counts for the library screen. */
data class LibraryStatistics(
    val documentCount: Int,
    val locationCount: Int,
    val totalSizeBytes: Long,
    val favoriteCount: Int,
    val tagCount: Int,
    val sessionCount: Int
)

/** Aggregate counts for reading data. */
data class ReadingStatistics(
    val bookmarkCount: Int,
    val noteCount: Int,
    val annotationCount: Int
)

package com.bilandesgin.bilanpdf.duplicates

/** Result of hashing one document location. */
data class FileFingerprint(
    val sizeBytes: Long,
    val sha256: String,
    val lastModified: Long
)

/** Current metadata of a document location, without reading its content. */
data class DocumentMetadata(
    val sizeBytes: Long,
    val lastModified: Long
)

package com.bilandesgin.bilanpdf.storage.repository

/** Result of adding one document location. */
data class AddDocumentResult(
    val documentId: Long,
    val locationId: Long,
    val isNew: Boolean
)

/** Summary of indexing a folder tree. */
data class FolderScanResult(
    val folderId: Long,
    val discovered: Int,
    val added: Int,
    val skipped: Int,
    val failed: Int
)

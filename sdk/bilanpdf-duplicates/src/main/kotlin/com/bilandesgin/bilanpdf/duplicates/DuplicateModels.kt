package com.bilandesgin.bilanpdf.duplicates

import com.bilandesgin.bilanpdf.storage.db.entity.DocumentLocationEntity

/** Locations whose bytes are identical (same size and SHA-256). */
data class DuplicateGroup(
    val sizeBytes: Long,
    val sha256: String,
    val locations: List<DocumentLocationEntity>
)

/** Outcome of one fingerprint scan. */
data class ScanSummary(
    val scanned: Int,
    val cached: Int,
    val failed: Int,
    val duplicateGroups: Int
)

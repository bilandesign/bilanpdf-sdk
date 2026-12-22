package com.bilandesgin.bilanpdf.duplicates

/** Stable identity of a document's bytes: algorithm version, size and SHA-256. */
object ContentKey {

    fun of(
        sizeBytes: Long,
        sha256: String,
        algorithmVersion: Int = DuplicateDetector.ALGORITHM_VERSION
    ): String = "v$algorithmVersion:$sizeBytes:$sha256"
}

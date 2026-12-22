package com.bilandesgin.bilanpdf.duplicates

import android.net.Uri
import java.io.InputStream

/** Computes a fingerprint for a document location. */
interface DocumentHasher {

    suspend fun hash(uri: Uri): FileFingerprint

    /** Current size and modification time, used to decide whether a cached hash is stale. */
    suspend fun metadata(uri: Uri): DocumentMetadata?

    /**
     * Opens the document bytes for a byte-by-byte duplicate check, or returns
     * null when the source cannot be read. Implementations may keep the
     * default (no verification) if they cannot expose a stream.
     */
    fun openStream(uri: Uri): InputStream? = null
}

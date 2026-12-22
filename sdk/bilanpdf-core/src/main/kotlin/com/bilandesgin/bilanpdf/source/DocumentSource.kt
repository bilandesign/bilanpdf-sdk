package com.bilandesgin.bilanpdf.source

import android.net.Uri
import java.io.File

/**
 * A source from which a PDF document can be opened.
 *
 * The original file is never copied by the core API; engines decide whether a
 * temporary copy is required (for example when a ContentProvider returns a
 * non-seekable descriptor).
 */
sealed class DocumentSource {

    /** Stable identifier used for logging and diagnostics. */
    abstract val id: String

    /** A regular file on disk. */
    data class LocalFile(val file: File) : DocumentSource() {
        override val id: String = file.absolutePath
    }

    /** A content URI granted through the Storage Access Framework. */
    data class ContentUri(val uri: Uri) : DocumentSource() {
        override val id: String = uri.toString()
    }

    /** An asset bundled with the application. */
    data class Asset(val path: String) : DocumentSource() {
        override val id: String = "asset:$path"
    }

    /** In-memory PDF bytes. The array is copied defensively. */
    class Bytes(data: ByteArray) : DocumentSource() {
        val data: ByteArray = data.copyOf()
        override val id: String = "bytes:${this.data.size}"
    }
}

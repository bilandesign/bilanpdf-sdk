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

    /**
     * A PDF downloaded from an `http`/`https` URL by the engine when the
     * document is opened. Opening is blocking network I/O, so callers must
     * open it off the main thread (as with every other source).
     *
     * Legacy AndroidPdfViewer had no URL API; this is an additive BilanPDF
     * source (also exposed as `PDFView.fromUrl` / legacy `UrlSource` in the
     * compatibility module). Downloads are bounded by [maxBytes] and the
     * two timeouts, follow redirects, and require a 2xx response. When
     * [cacheFile] is given, an existing non-empty file there is reused
     * without downloading (the caller owns invalidation/expiry); otherwise
     * the download goes to a temporary file deleted on close.
     */
    data class RemoteUrl(
        val url: String,
        val cacheFile: File? = null,
        val headers: Map<String, String> = emptyMap(),
        val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
        val maxBytes: Long = DEFAULT_MAX_BYTES
    ) : DocumentSource() {
        init {
            require(url.startsWith("http://") || url.startsWith("https://")) {
                "RemoteUrl requires an http(s) URL: $url"
            }
            require(maxBytes > 0) { "maxBytes must be positive" }
        }

        override val id: String = "url:$url"

        companion object {
            const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000
            const val DEFAULT_READ_TIMEOUT_MS = 60_000
            const val DEFAULT_MAX_BYTES = 256L * 1024 * 1024
        }
    }
}

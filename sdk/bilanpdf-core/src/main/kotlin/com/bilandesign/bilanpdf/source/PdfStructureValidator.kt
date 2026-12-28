package com.bilandesign.bilanpdf.source

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Cheap structural pre-flight for PDF input, run before the native engine
 * (PDFium) sees the bytes.
 *
 * PDFium is a native parser: feeding it truncated or non-PDF input can at
 * best fail with an opaque error and at worst crash the process. This
 * validator rejects inputs that cannot be PDFs at all (empty, or no
 * `%PDF-` header near the start) with a clear, catchable
 * [com.bilandesign.bilanpdf.CorruptPdfException]. A missing `%%EOF`
 * marker near the end is reported as a warning only, because incremental
 * updates and some producers make the marker hard to locate reliably;
 * such files are still handed to the engine.
 */
object PdfStructureValidator {

    /** Structural problems detected in a candidate PDF. */
    enum class Issue {
        /** Zero bytes. Fatal. */
        EMPTY,

        /** No `%PDF-` header within the first [HEADER_SEARCH_BYTES]. Fatal. */
        MISSING_HEADER,

        /** No `%%EOF` marker within the last [EOF_SEARCH_BYTES]. Warning only. */
        MISSING_EOF_MARKER
    }

    /** Result of validating one candidate PDF. */
    data class Report(
        val sizeBytes: Long,
        val issues: List<Issue>
    ) {
        /** True when the input cannot be a PDF and must not reach the engine. */
        val isFatal: Boolean
            get() = issues.any { it == Issue.EMPTY || it == Issue.MISSING_HEADER }

        /** Fatal issues, if any, for error reporting. */
        val fatalIssues: List<Issue>
            get() = issues.filter { it == Issue.EMPTY || it == Issue.MISSING_HEADER }
    }

    const val HEADER_SEARCH_BYTES = 1024
    const val EOF_SEARCH_BYTES = 2048

    private val HEADER = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D) // %PDF-
    private val EOF_MARKER = byteArrayOf(0x25, 0x25, 0x45, 0x4F, 0x46) // %%EOF

    /** Validates in-memory [data] without copying it. */
    fun validate(data: ByteArray): Report {
        if (data.isEmpty()) return Report(0, listOf(Issue.EMPTY))
        val issues = mutableListOf<Issue>()
        val headerTarget = data.copyOfRange(0, minOf(data.size, HEADER_SEARCH_BYTES))
        if (!contains(headerTarget, HEADER)) issues += Issue.MISSING_HEADER
        val tailStart = maxOf(0, data.size - EOF_SEARCH_BYTES)
        val tail = if (tailStart == 0) data else data.copyOfRange(tailStart, data.size)
        if (!contains(tail, EOF_MARKER)) issues += Issue.MISSING_EOF_MARKER
        return Report(data.size.toLong(), issues)
    }

    /**
     * Validates [file] by reading only its head and tail.
     *
     * @throws IOException if the file cannot be read.
     */
    fun validate(file: File): Report {
        val size = file.length()
        if (size <= 0L) return Report(size, listOf(Issue.EMPTY))
        RandomAccessFile(file, "r").use { raf ->
            val headSize = minOf(size, HEADER_SEARCH_BYTES.toLong()).toInt()
            val head = ByteArray(headSize)
            raf.readFully(head)
            val tailSize = minOf(size, EOF_SEARCH_BYTES.toLong()).toInt()
            val tail = ByteArray(tailSize)
            raf.seek(size - tailSize)
            raf.readFully(tail)
            return fromHeadTail(size, head, tail)
        }
    }

    /** Builds a report from already-read head/tail bytes (used by engines over descriptors). */
    fun fromHeadTail(sizeBytes: Long, head: ByteArray, tail: ByteArray): Report {
        if (sizeBytes <= 0L) return Report(sizeBytes, listOf(Issue.EMPTY))
        val issues = mutableListOf<Issue>()
        if (!contains(head, HEADER)) issues += Issue.MISSING_HEADER
        if (!contains(tail, EOF_MARKER)) issues += Issue.MISSING_EOF_MARKER
        return Report(sizeBytes, issues)
    }

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }
}

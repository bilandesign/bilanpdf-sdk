package com.bilandesign.bilanpdf.tools

/**
 * Bounds enforced while reading documents and writing results in [PdfTools].
 *
 * Defaults are deliberately generous enough for ordinary documents while
 * rejecting hostile or accidental runaway inputs with
 * [com.bilandesign.bilanpdf.ResourceLimitExceededException] (error code
 * `RESOURCE_LIMIT`).
 */
data class PdfResourceLimits @JvmOverloads constructor(
    /** Maximum number of bytes read from a source document. */
    val maxInputBytes: Long = DEFAULT_MAX_INPUT_BYTES,
    /** Maximum number of bytes written to a destination document. */
    val maxOutputBytes: Long = DEFAULT_MAX_OUTPUT_BYTES,
    /** Maximum number of pages accepted in a loaded or saved document. */
    val maxPages: Int = DEFAULT_MAX_PAGES
) {
    init {
        require(maxInputBytes > 0L) { "maxInputBytes must be positive" }
        require(maxOutputBytes > 0L) { "maxOutputBytes must be positive" }
        require(maxPages > 0) { "maxPages must be positive" }
    }

    companion object {
        const val DEFAULT_MAX_INPUT_BYTES = 256L * 1024 * 1024
        const val DEFAULT_MAX_OUTPUT_BYTES = 512L * 1024 * 1024
        const val DEFAULT_MAX_PAGES = 10_000
    }
}

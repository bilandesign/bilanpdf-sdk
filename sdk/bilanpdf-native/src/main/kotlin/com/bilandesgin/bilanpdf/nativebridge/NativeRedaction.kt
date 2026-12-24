package com.bilandesgin.bilanpdf.nativebridge

/**
 * JNI bridge to the Rust PDFium surgical-redaction entry points.
 *
 * Operates on the PDFium C API exposed by the `pdfium-android` library that
 * ships with the SDK. When the Rust library is not packaged, [isAvailable]
 * returns false and callers report the feature as unavailable.
 */
object NativeRedaction {

    const val ERROR_UNAVAILABLE = -1
    const val ERROR_PANIC = -2
    const val ERROR_INVALID_ARGS = -3
    const val ERROR_PAGE_RANGE = -4
    const val ERROR_FAILED = -5
    const val ERROR_PASSWORD = 4

    /**
     * PDFium is not thread-safe, and `pdfium-android` serializes every call on
     * the static `PdfiumCore.lock` monitor. Use the same monitor so redaction
     * does not race a document open, render or close in `PdfiumEngine`.
     */
    private val pdfiumLock: Any by lazy {
        try {
            val core = Class.forName("com.shockwave.pdfium.PdfiumCore")
            val field = core.getDeclaredField("lock")
            field.isAccessible = true
            field.get(null) ?: this
        } catch (_: Throwable) {
            this
        }
    }

    class Result internal constructor(
        val bytes: ByteArray?,
        val errorCode: Int
    ) {
        val isSuccess: Boolean get() = bytes != null && errorCode == 0
    }

    /** True when the Rust library (which hosts the redaction entry points) is loaded. */
    fun isAvailable(): Boolean = NativeText.isAvailable()

    /**
     * Removes every PDF page object and annotation intersecting the normalized
     * rectangles and paints black boxes over them, keeping the rest of the page
     * as vectors/text.
     *
     * [pageIndices] has one entry per rectangle; [bounds] holds four normalized
     * values per rectangle in `left, top, right, bottom` order, with a top-left
     * origin relative to the displayed page.
     */
    fun redact(
        input: ByteArray,
        pageIndices: IntArray,
        bounds: FloatArray,
        password: String?
    ): Result {
        if (bounds.size != pageIndices.size * 4) {
            return Result(null, ERROR_INVALID_ARGS)
        }
        if (pageIndices.isEmpty()) {
            return Result(input, 0)
        }
        if (!isAvailable()) {
            return Result(null, ERROR_UNAVAILABLE)
        }
        val bytes = try {
            synchronized(pdfiumLock) {
                redactNative(input, pageIndices, bounds, password)
            }
        } catch (_: Throwable) {
            null
        }
        if (bytes != null) {
            return Result(bytes, 0)
        }
        val error = lastError()
        return Result(null, if (error == 0) ERROR_UNAVAILABLE else error)
    }

    @JvmStatic
    private external fun redactNative(
        input: ByteArray,
        pageIndices: IntArray,
        bounds: FloatArray,
        password: String?
    ): ByteArray?

    @JvmStatic
    private external fun lastError(): Int
}

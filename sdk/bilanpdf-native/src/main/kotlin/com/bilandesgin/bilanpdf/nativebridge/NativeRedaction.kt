package com.bilandesgin.bilanpdf.nativebridge

import android.content.Context

/**
 * JNI bridge to the Rust PDFium surgical-redaction entry points.
 *
 * Operates on the PDFium C API exposed by the `pdfium-android` library that
 * ships with the SDK. When the Rust library is not packaged, [isAvailable]
 * returns false and callers report the feature as unavailable.
 *
 * PDFium lifecycle is owned by `pdfium-android`: its JNI layer reference-counts
 * `FPDF_InitLibrary`/`FPDF_DestroyLibrary` per open document. A redaction call
 * therefore keeps a `PdfiumCore` document open while Rust uses PDFium and holds
 * the same `PdfiumCore.lock` monitor, so Rust never initializes or destroys the
 * global PDFium library itself. If the shared lock cannot be resolved, the call
 * fails closed with [ERROR_UNAVAILABLE] instead of running unsynchronized.
 */
object NativeRedaction {

    const val ERROR_UNAVAILABLE = PdfiumSession.UNAVAILABLE
    const val ERROR_PANIC = PdfiumSession.PANIC
    const val ERROR_INVALID_ARGS = PdfiumSession.INVALID_ARGS
    const val ERROR_PAGE_RANGE = PdfiumSession.PAGE_RANGE
    const val ERROR_FAILED = PdfiumSession.FAILED
    const val ERROR_PASSWORD = PdfiumSession.PASSWORD
    const val ERROR_OPEN = PdfiumSession.OPEN

    /** Visible for tests: whether the shared `PdfiumCore.lock` was resolved. */
    internal fun isSharedPdfiumLockAvailable(): Boolean = PdfiumSession.isLockAvailable()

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
     * This overload uses the application context remembered by a previous
     * [redact] call with an explicit [Context]. Prefer the context overload.
     *
     * [pageIndices] has one entry per rectangle; [bounds] holds four normalized
     * values per rectangle in `left, top, right, bottom` order, with a top-left
     * origin relative to the displayed page.
     */
    @Deprecated(
        "Pass a Context so PDFium lifecycle stays owned by PdfiumCore",
        ReplaceWith("redact(context, input, pageIndices, bounds, password)")
    )
    fun redact(
        input: ByteArray,
        pageIndices: IntArray,
        bounds: FloatArray,
        password: String?
    ): Result = redactInternal(input, pageIndices, bounds, password)

    /**
     * Context-taking overload that keeps a `PdfiumCore` document open for the
     * duration of the native redaction so `pdfium-android` owns the global
     * PDFium init/destroy reference count.
     */
    fun redact(
        context: Context,
        input: ByteArray,
        pageIndices: IntArray,
        bounds: FloatArray,
        password: String?
    ): Result {
        PdfiumSession.rememberContext(context)
        return redactInternal(input, pageIndices, bounds, password)
    }

    private fun redactInternal(
        input: ByteArray,
        pageIndices: IntArray,
        bounds: FloatArray,
        password: String?
    ): Result {
        if (bounds.size != pageIndices.size * 4 || input.isEmpty()) {
            return Result(null, ERROR_INVALID_ARGS)
        }
        if (pageIndices.isEmpty()) {
            return Result(input, 0)
        }
        if (!isAvailable()) {
            return Result(null, ERROR_UNAVAILABLE)
        }

        val outcome = PdfiumSession.run(input, password) {
            redactNative(input, pageIndices, bounds, password)
        }
        if (outcome.errorCode != 0) return Result(null, outcome.errorCode)
        val bytes = outcome.value
        if (bytes != null) {
            return Result(bytes, 0)
        }
        val error = lastError()
        return Result(null, if (error == 0) ERROR_FAILED else error)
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

package com.bilandesgin.bilanpdf.nativebridge

import android.content.Context
import com.shockwave.pdfium.PdfPasswordException
import com.shockwave.pdfium.PdfiumCore
import java.lang.reflect.Modifier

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

    const val ERROR_UNAVAILABLE = -1
    const val ERROR_PANIC = -2
    const val ERROR_INVALID_ARGS = -3
    const val ERROR_PAGE_RANGE = -4
    const val ERROR_FAILED = -5
    const val ERROR_PASSWORD = 4
    const val ERROR_OPEN = -6

    @Volatile
    private var appContext: Context? = null

    /**
     * PDFium is not thread-safe, and `pdfium-android` serializes every call on
     * its private static `PdfiumCore.lock` monitor. We resolve that exact
     * monitor once (kept by the consumer ProGuard rule) so redaction cannot race
     * a document open, render, close or redaction in another thread. A missing
     * field makes redaction unavailable rather than silently using a different
     * monitor.
     */
    private val pdfiumLock: Any? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        resolvePdfiumLock()
    }

    private fun resolvePdfiumLock(): Any? = try {
        val core = Class.forName("com.shockwave.pdfium.PdfiumCore")
        val field = core.getDeclaredField("lock")
        if (!Modifier.isStatic(field.modifiers)) {
            null
        } else {
            field.isAccessible = true
            field.get(null)
        }
    } catch (_: Throwable) {
        null
    }

    /** Visible for tests: whether the shared `PdfiumCore.lock` was resolved. */
    internal fun isSharedPdfiumLockAvailable(): Boolean = pdfiumLock != null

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
        appContext = context.applicationContext ?: context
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
        val lock = pdfiumLock ?: return Result(null, ERROR_UNAVAILABLE)
        val context = appContext ?: return Result(null, ERROR_UNAVAILABLE)

        var failure: Int? = null
        val bytes = try {
            synchronized(lock) {
                val core = PdfiumCore(context)
                val keepAlive = try {
                    core.newDocument(input, password)
                } catch (_: PdfPasswordException) {
                    failure = ERROR_PASSWORD
                    null
                } catch (_: Throwable) {
                    failure = ERROR_OPEN
                    null
                }
                if (keepAlive == null) {
                    null
                } else {
                    try {
                        redactNative(input, pageIndices, bounds, password)
                    } catch (_: Throwable) {
                        failure = ERROR_FAILED
                        null
                    } finally {
                        try {
                            core.closeDocument(keepAlive)
                        } catch (_: Throwable) {
                            // The native call already finished; a close failure
                            // must not mask its result or crash the caller.
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            if (failure == null) failure = ERROR_UNAVAILABLE
            null
        }
        failure?.let { return Result(null, it) }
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

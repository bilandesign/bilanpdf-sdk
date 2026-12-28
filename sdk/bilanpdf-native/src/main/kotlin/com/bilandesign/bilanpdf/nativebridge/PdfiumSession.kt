package com.bilandesign.bilanpdf.nativebridge

import android.content.Context
import com.shockwave.pdfium.PdfPasswordException
import com.shockwave.pdfium.PdfiumCore
import java.lang.reflect.Modifier

/**
 * Shared PDFium session for the Rust/PDFium JNI bridges.
 *
 * `pdfium-android` serializes every PDFium call on its private static
 * `PdfiumCore.lock` monitor and owns the global PDFium library lifecycle
 * through the number of open `PdfiumCore` documents. Each bridge call therefore
 * runs under that exact monitor with a keep-alive document open, and fails
 * closed (`UNAVAILABLE`) when the monitor or a context cannot be resolved.
 */
internal object PdfiumSession {

    const val UNAVAILABLE = -1
    const val PANIC = -2
    const val INVALID_ARGS = -3
    const val PAGE_RANGE = -4
    const val FAILED = -5
    const val PASSWORD = 4
    const val OPEN = -6

    @Volatile
    private var appContext: Context? = null

    private val pdfiumLock: Any? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        try {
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
    }

    internal fun isLockAvailable(): Boolean = pdfiumLock != null

    internal fun rememberContext(context: Context) {
        appContext = context.applicationContext ?: context
    }

    internal class Outcome<T>(val value: T?, val errorCode: Int)

    /**
     * Runs [call] with a `PdfiumCore` keep-alive document open under the shared
     * lock. Returns `errorCode == 0` when [call] ran; if [value] is null the
     * caller reads its own thread-local native last error.
     */
    fun <T> run(input: ByteArray, password: String?, call: () -> T?): Outcome<T> {
        val lock = pdfiumLock ?: return Outcome(null, UNAVAILABLE)
        val context = appContext ?: return Outcome(null, UNAVAILABLE)
        var failure: Int? = null
        val value = try {
            synchronized(lock) {
                val core = PdfiumCore(context)
                val keepAlive = try {
                    core.newDocument(input, password)
                } catch (_: PdfPasswordException) {
                    failure = PASSWORD
                    null
                } catch (_: Throwable) {
                    failure = OPEN
                    null
                }
                if (keepAlive == null) {
                    null
                } else {
                    try {
                        call()
                    } catch (_: Throwable) {
                        failure = FAILED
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
            if (failure == null) failure = UNAVAILABLE
            null
        }
        failure?.let { return Outcome(null, it) }
        return Outcome(value, 0)
    }
}

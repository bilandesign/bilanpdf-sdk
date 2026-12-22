package com.bilandesgin.bilanpdf.nativebridge

/**
 * JNI bridge to the Rust text core (`native/bilanpdf-text`).
 *
 * The native library is built only when a Rust toolchain and the Android NDK
 * are available; [isAvailable] returns false otherwise and callers keep using
 * the Kotlin implementation.
 */
object NativeText {

    @Volatile
    private var loaded = false

    /** Loads `libbilanpdf_text.so` once; false when it is not packaged. */
    fun isAvailable(): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true
            loaded = try {
                System.loadLibrary("bilanpdf_text")
                true
            } catch (_: UnsatisfiedLinkError) {
                false
            }
        }
        return loaded
    }

    /** Rust normalization, or null when the native library is unavailable. */
    fun normalizeOrNull(input: String): String? {
        if (!isAvailable()) return null
        return try {
            normalize(input)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    private external fun normalize(input: String): String
}

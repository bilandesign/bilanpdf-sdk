package com.bilandesign.bilanpdf.nativebridge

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

    /** Rust visual-to-logical UAX #9 conversion, or null when the library is unavailable. */
    fun toLogicalOrNull(input: String): String? {
        if (!isAvailable()) return null
        return try {
            toLogical(input)
        } catch (_: Throwable) {
            null
        }
    }

    /** Rust strong-RTL detector, or null when the native library is unavailable. */
    fun isRtlOrNull(input: String): Boolean? {
        if (!isAvailable()) return null
        return try {
            isRtl(input)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    private external fun normalize(input: String): String

    @JvmStatic
    private external fun toLogical(input: String): String

    @JvmStatic
    private external fun isRtl(input: String): Boolean
}

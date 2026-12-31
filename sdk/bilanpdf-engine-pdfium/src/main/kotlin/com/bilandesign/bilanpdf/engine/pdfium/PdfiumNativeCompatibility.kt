package com.bilandesign.bilanpdf.engine.pdfium

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Works around old Android 5.x dynamic-linker/SONAME behavior in
 * pdfium-android 1.9.5-beta01.
 *
 * The AAR ships `libmodpdfium.so`, `libmodft2.so` and `libmodpng.so`, while
 * `libjniPdfium.so` records their original SONAMEs (`libpdfium.so`,
 * `libfreetype.so`, `libpng16.so`). On API 23+ loading the renamed libraries
 * first is enough. On API 21/22 the linker can resolve those names against the
 * system's older PDFium libraries or fail to find `libfreetype.so`.
 *
 * The verified API 21 workaround is to copy the bundled libraries to private
 * files, rewrite the three dependency names in the copied JNI library, and load
 * the patched copies before `PdfiumCore`. The original AAR files remain
 * untouched; later `System.loadLibrary` calls in `PdfiumCore` resolve to the
 * already-loaded libraries by SONAME.
 */
object PdfiumNativeCompatibility {

    private const val TAG = "BilanPdfiumNative"
    private const val PATCH_VERSION = 1

    @Volatile
    private var prepared = false

    @Synchronized
    fun ensure(context: Context) {
        if (prepared) return
        prepared = true

        // The normal library names work on API 23+.
        if (Build.VERSION.SDK_INT !in Build.VERSION_CODES.LOLLIPOP..Build.VERSION_CODES.LOLLIPOP_MR1) {
            return
        }

        try {
            val nativeDir = File(context.applicationInfo.nativeLibraryDir)
            val workDir = File(context.filesDir, "bilan-pdfium-native").apply { mkdirs() }
            val marker = File(workDir, "patch-version-$PATCH_VERSION")

            if (!marker.isFile) {
                workDir.listFiles()?.forEach { runCatching { it.delete() } }
                preparePatchedLibraries(nativeDir, workDir)
                marker.writeText(PATCH_VERSION.toString())
            }

            // Dependency order; the patched JNI library must be loaded last.
            listOf(
                "libc++_shared.so",
                "libmodft2.so",
                "libpngm.so",
                "libmodpdf.so",
                "libjniPdfium-patched.so"
            ).forEach { name ->
                val file = File(workDir, name)
                if (file.isFile) System.load(file.absolutePath)
            }
        } catch (t: Throwable) {
            // Continue to PdfiumCore's normal loader so the original upstream
            // error remains visible if this compatibility patch is insufficient.
            Log.w(TAG, "API 21/22 PDFium native compatibility preload failed", t)
        }
    }

    private fun preparePatchedLibraries(nativeDir: File, workDir: File) {
        copyLibrary(nativeDir, workDir, "libc++_shared.so", "libc++_shared.so")
        copyLibrary(nativeDir, workDir, "libmodft2.so", "libmodft2.so")
        copyLibrary(nativeDir, workDir, "libmodpng.so", "libpngm.so")
        copyLibrary(nativeDir, workDir, "libmodpdfium.so", "libmodpdf.so")
        copyLibrary(nativeDir, workDir, "libjniPdfium.so", "libjniPdfium-patched.so")

        // Make each copied dependency's SONAME match the names requested by the
        // patched JNI library.
        patchElfStrings(
            File(workDir, "libmodft2.so"),
            listOf("libfreetype.so".toByteArray() to "libmodft2.so".toByteArray())
        )
        patchElfStrings(
            File(workDir, "libpngm.so"),
            listOf("libpng16.so".toByteArray() to "libpngm.so".toByteArray())
        )
        patchElfStrings(
            File(workDir, "libmodpdf.so"),
            listOf("libpdfium.so".toByteArray() to "libmodpdf.so".toByteArray())
        )
        patchElfStrings(
            File(workDir, "libjniPdfium-patched.so"),
            listOf(
                "libpdfium.so".toByteArray() to "libmodpdf.so".toByteArray(),
                "libfreetype.so".toByteArray() to "libmodft2.so".toByteArray(),
                "libpng16.so".toByteArray() to "libpngm.so".toByteArray()
            )
        )
    }

    private fun copyLibrary(nativeDir: File, workDir: File, sourceName: String, targetName: String) {
        val source = File(nativeDir, sourceName)
        require(source.isFile) { "Missing bundled native library: $source" }
        val target = File(workDir, targetName)
        source.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.setReadable(true, false)
        target.setExecutable(true, false)
    }

    /**
     * Replaces NUL-terminated ELF dynamic strings in place. Replacement strings
     * must be no longer than the original; remaining bytes are NUL padding, so
     * ELF offsets and section sizes stay unchanged.
     */
    private fun patchElfStrings(file: File, replacements: List<Pair<ByteArray, ByteArray>>) {
        var bytes = file.readBytes()
        for ((oldValue, newValue) in replacements) {
            require(newValue.size <= oldValue.size) {
                "Replacement ${String(newValue)} is longer than ${String(oldValue)}"
            }
            val index = indexOf(bytes, oldValue)
            require(index >= 0) { "String not found in ${file.name}: ${String(oldValue)}" }
            val replacement = newValue + ByteArray(oldValue.size - newValue.size)
            System.arraycopy(replacement, 0, bytes, index, oldValue.size)
        }
        file.writeBytes(bytes)
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}

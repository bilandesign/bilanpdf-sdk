package com.bilandesgin.bilanpdf.ocr

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Installs Tesseract trained data into a writable `tessdata` directory.
 *
 * Tesseract4Android can only read language data from the app's private
 * storage on Android 10+. The OCR module bundles `ara` and `eng` from
 * tessdata_fast (Apache-2.0) under `assets/tessdata/`; callers can also place
 * extra `*.traineddata` files directly in their own directory.
 */
object Tessdata {

    /** Languages bundled in the OCR module's assets. */
    @JvmField
    val BUNDLED_LANGUAGES: List<String> = listOf("ara", "eng")

    private val LANGUAGE_PATTERN = Regex("^[a-z][a-z0-9_]{1,15}$")

    /** Default directory passed to [TesseractOcrEngine]; its parent is the Tesseract datapath. */
    @JvmStatic
    fun defaultDir(context: Context): File = File(context.filesDir, "tessdata")

    /**
     * Lowercases, deduplicates and validates language codes such as `ara` or
     * `eng`. Rejects anything that is not a plain language code to prevent
     * path traversal.
     */
    @JvmStatic
    fun normalizeLanguages(languages: List<String>): List<String> {
        val cleaned = languages.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            throw OcrException("At least one OCR language is required")
        }
        cleaned.forEach { language ->
            if (!LANGUAGE_PATTERN.matches(language)) {
                throw OcrException("Invalid OCR language code: '$language'")
            }
        }
        return cleaned
    }

    /**
     * Ensures every language in [languages] has a non-empty
     * `<language>.traineddata` in [tessdataDir], copying bundled assets when
     * missing. Missing assets raise [OcrException] instead of leaving a
     * partial install behind.
     */
    @JvmStatic
    @JvmOverloads
    fun install(
        context: Context,
        languages: List<String> = BUNDLED_LANGUAGES,
        tessdataDir: File = defaultDir(context),
        assetDir: String = "tessdata"
    ): File {
        val normalized = normalizeLanguages(languages)
        if (tessdataDir.exists() && !tessdataDir.isDirectory) {
            throw OcrException("OCR data path is not a directory: ${tessdataDir.absolutePath}")
        }
        if (!tessdataDir.exists() && !tessdataDir.mkdirs()) {
            throw OcrException("Cannot create OCR data directory: ${tessdataDir.absolutePath}")
        }

        for (language in normalized) {
            val target = File(tessdataDir, "$language.traineddata")
            if (target.isFile && target.length() > 0L) continue

            val temp = File(tessdataDir, "$language.traineddata.tmp")
            try {
                context.assets.open("$assetDir/$language.traineddata").use { input ->
                    FileOutputStream(temp).use { output -> input.copyTo(output) }
                }
                if (temp.length() == 0L) {
                    throw OcrException("Bundled OCR data for '$language' is empty")
                }
                if (target.exists() && !target.delete()) {
                    throw OcrException("Cannot replace OCR data file: ${target.absolutePath}")
                }
                if (!temp.renameTo(target)) {
                    // Some file systems refuse rename; fall back to copy.
                    FileOutputStream(target).use { output -> temp.inputStream().use { it.copyTo(output) } }
                    temp.delete()
                }
            } catch (e: OcrException) {
                temp.delete()
                throw e
            } catch (e: IOException) {
                temp.delete()
                throw OcrException(
                    "Bundled OCR language '$language' is unavailable; add '$language.traineddata' to $tessdataDir or assets/$assetDir",
                    e
                )
            }
        }
        return tessdataDir
    }
}

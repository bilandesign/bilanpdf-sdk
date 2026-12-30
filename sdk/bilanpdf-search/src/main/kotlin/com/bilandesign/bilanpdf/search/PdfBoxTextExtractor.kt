package com.bilandesign.bilanpdf.search

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.nativebridge.NativePdfText
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Text extraction using PDFBox-Android, optionally cross-checked with the
 * native PDFium text layer.
 *
 * Pages are processed one at a time to bound memory. The native layer is only
 * considered for bounded-size documents and its text is used only when it
 * matches PDFBox's normalized text: PDFium can omit glyphs wrapped in
 * `/ActualText` (Chrome/Skia print output), in which case PDFBox stays the
 * source of truth.
 */
class PdfBoxTextExtractor @JvmOverloads constructor(
    context: Context,
    private val preferNativeText: Boolean = true
) : TextExtractor {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    override suspend fun extract(uri: Uri): ExtractedText = withContext(Dispatchers.IO) {
        try {
            val nativeBytes = readForNative(uri)
            val stream = nativeBytes?.let(::ByteArrayInputStream)
                ?: appContext.contentResolver.openInputStream(uri)
                ?: throw BilanPdfException("Cannot open $uri")

            stream.use { input ->
                PDDocument.load(
                    input,
                    null,
                    MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY)
                ).use { document ->
                    val stripper = PDFTextStripper()
                    val pages = ArrayList<ExtractedPage>(document.numberOfPages)

                    for (pageNumber in 1..document.numberOfPages) {
                        currentCoroutineContext().ensureActive()
                        val pageIndex = pageNumber - 1
                        stripper.startPage = pageNumber
                        stripper.endPage = pageNumber
                        val pdfBoxText = stripper.getText(document)
                        val nativeText = nativeBytes?.let { bytes ->
                            extractNativeText(bytes, pageIndex)
                        }
                        pages.add(
                            ExtractedPage(
                                pageIndex,
                                NativeTextLayout.chooseText(nativeText, pdfBoxText)
                            )
                        )
                    }

                    ExtractedText(document.numberOfPages, pages)
                }
            }
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: Exception) {
            throw BilanPdfException("Failed to extract text from $uri", e)
        }
    }

    private fun extractNativeText(bytes: ByteArray, pageIndex: Int): String? {
        return try {
            val result = NativePdfText.extractPage(appContext, bytes, pageIndex)
            if (result.isSuccess) {
                result.page?.let { NativeTextLayout.toPlainText(it) }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Native PDFium text is only attempted for bounded-size inputs so a huge
     * PDF is not read completely into a ByteArray; PDFBox then streams it.
     */
    private fun readForNative(uri: Uri): ByteArray? {
        if (!preferNativeText || !NativePdfText.isAvailable()) return null
        val size = sizeOf(uri) ?: return null
        if (size <= 0L || size > MAX_NATIVE_TEXT_BYTES) return null
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sizeOf(uri: Uri): Long? = try {
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> uri.path?.let(::File)?.length()
            ContentResolver.SCHEME_CONTENT -> appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    private companion object {
        /** PDFBox spills to a temp file beyond this, instead of holding the whole PDF in memory. */
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024

        /** Upper bound for loading a document for the optional native text cross-check. */
        const val MAX_NATIVE_TEXT_BYTES = 32L * 1024 * 1024
    }
}

package com.bilandesgin.bilanpdf.search

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.BilanPdfException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Text extraction using PDFBox-Android.
 *
 * PDFium (our renderer) does not expose text extraction through pdfium-android,
 * so PDFBox handles text while PDFium handles rendering. Pages are processed
 * one at a time to bound memory.
 */
class PdfBoxTextExtractor(context: Context) : TextExtractor {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    override suspend fun extract(uri: Uri): ExtractedText = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.openInputStream(uri).use { input ->
                if (input == null) {
                    throw BilanPdfException("Cannot open $uri")
                }

                PDDocument.load(input, null, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
                    .use { document ->
                    val stripper = PDFTextStripper()
                    val pages = ArrayList<ExtractedPage>(document.numberOfPages)

                    for (pageNumber in 1..document.numberOfPages) {
                        currentCoroutineContext().ensureActive()
                        stripper.startPage = pageNumber
                        stripper.endPage = pageNumber
                        pages.add(ExtractedPage(pageNumber - 1, stripper.getText(document)))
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

    private companion object {
        /** PDFBox spills to a temp file beyond this, instead of holding the whole PDF in memory. */
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

package com.bilandesgin.bilanpdf.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.search.ExtractedPage
import com.bilandesgin.bilanpdf.search.ExtractedText
import com.bilandesgin.bilanpdf.search.TextExtractor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * [TextExtractor] that keeps the PDF text layer and falls back to OCR only for
 * pages without text (typically scanned pages).
 *
 * Rendering uses PDFBox-Android at [dpi] (capped by [maxImageDimension]) and
 * recognition uses a [TesseractOcrEngine] with [languages]. The engine is
 * created lazily and closed at the end of each extraction.
 */
class OcrTextExtractor @JvmOverloads constructor(
    context: Context,
    private val languages: List<String> = Tessdata.BUNDLED_LANGUAGES,
    private val dpi: Int = DEFAULT_DPI,
    private val maxImageDimension: Int = DEFAULT_MAX_DIMENSION,
    private val onProgress: ((pageIndex: Int, pageCount: Int, usedOcr: Boolean) -> Unit)? = null
) : TextExtractor {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    override suspend fun extract(uri: Uri): ExtractedText = withContext(Dispatchers.IO) {
        try {
            appContext.contentResolver.openInputStream(uri).use { input ->
                if (input == null) throw BilanPdfException("Cannot open $uri")

                PDDocument.load(input, null, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
                    .use { document ->
                        val pageCount = document.numberOfPages
                        val stripper = PDFTextStripper()
                        val renderer = PDFRenderer(document)
                        val pages = ArrayList<ExtractedPage>(pageCount)
                        var engine: TesseractOcrEngine? = null

                        try {
                            for (pageIndex in 0 until pageCount) {
                                currentCoroutineContext().ensureActive()
                                stripper.startPage = pageIndex + 1
                                stripper.endPage = pageIndex + 1
                                val textLayer = stripper.getText(document).trim()

                                val text = if (textLayer.isNotEmpty()) {
                                    textLayer
                                } else {
                                    val ocr = engine
                                        ?: TesseractOcrEngine(appContext, languages).also { engine = it }
                                    recognizePage(renderer, pageIndex, ocr)
                                }

                                pages.add(ExtractedPage(pageIndex, text))
                                onProgress?.invoke(pageIndex, pageCount, textLayer.isEmpty())
                            }
                        } finally {
                            engine?.close()
                        }

                        ExtractedText(pageCount, pages)
                    }
            }
        } catch (e: BilanPdfException) {
            throw e
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            throw BilanPdfException("Failed to extract text from $uri", t)
        }
    }

    private fun recognizePage(
        renderer: PDFRenderer,
        pageIndex: Int,
        engine: TesseractOcrEngine
    ): String {
        val page = renderer.renderImage(pageIndex, dpi / 72f)
        val bitmap = if (maxOf(page.width, page.height) > maxImageDimension) {
            val scale = maxImageDimension.toFloat() / maxOf(page.width, page.height)
            val scaled = Bitmap.createScaledBitmap(
                page,
                (page.width * scale).toInt().coerceAtLeast(1),
                (page.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled !== page) page.recycle()
            scaled
        } else {
            page
        }

        return try {
            engine.recognize(bitmap).text
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val DEFAULT_DPI = 200
        const val DEFAULT_MAX_DIMENSION = 2600
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

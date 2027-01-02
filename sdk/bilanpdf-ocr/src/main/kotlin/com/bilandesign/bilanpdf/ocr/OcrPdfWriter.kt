package com.bilandesign.bilanpdf.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.bilandesign.bilanpdf.BilanPdfException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Adds an invisible OCR text layer to scanned pages, producing a searchable
 * PDF that other readers can query, copy and read aloud.
 *
 * Pages that already have a text layer are copied untouched. Pages without
 * text are recognized even when they carry a `/Rotate` value: the recognized
 * words are mapped back from the displayed bitmap to the unrotated page space
 * and the invisible text matrix is rotated to match the display. The bundled
 * Amiri font (SIL OFL) covers Arabic and Latin; words the font cannot encode
 * are skipped instead of failing the page.
 */
class OcrPdfWriter @JvmOverloads constructor(
    context: Context,
    private val languages: List<String> = Tessdata.BUNDLED_LANGUAGES,
    private val dpi: Int = DEFAULT_DPI,
    private val maxImageDimension: Int = DEFAULT_MAX_DIMENSION,
    private val fontAsset: String = DEFAULT_FONT_ASSET,
    private val onProgress: ((pageIndex: Int, pageCount: Int, usedOcr: Boolean) -> Unit)? = null
) {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    /**
     * Writes a searchable copy of [source] to [destination].
     *
     * @return the number of pages that received an OCR text layer.
     */
    suspend fun makeSearchable(source: Uri, destination: Uri): Int =
        withContext(Dispatchers.IO) {
            try {
                appContext.contentResolver.openInputStream(source).use { input ->
                    if (input == null) throw BilanPdfException("Cannot open $source")

                    PDDocument.load(input, null, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
                        .use { document ->
                            val font = PDType0Font.load(
                                document,
                                appContext.assets.open(fontAsset),
                                true
                            )
                            val renderer = PDFRenderer(document)
                            val stripper = PDFTextStripper()
                            var ocrPages = 0

                            TesseractOcrEngine(appContext, languages).use { engine ->
                                for (pageIndex in 0 until document.numberOfPages) {
                                    currentCoroutineContext().ensureActive()
                                    val page = document.pages[pageIndex]
                                    val hasText = pageHasText(document, stripper, pageIndex)

                                    if (!hasText) {
                                        val recognized = recognizePage(renderer, pageIndex, engine)
                                        val placed = OcrTextPlacement.place(
                                            words = recognized.words,
                                            bitmapWidth = recognized.width,
                                            bitmapHeight = recognized.height,
                                            pageWidth = page.cropBox.width,
                                            pageHeight = page.cropBox.height,
                                            rotation = normalizedRotation(page.rotation)
                                        )
                                        if (writeInvisibleText(document, page, font, placed) > 0) {
                                            ocrPages++
                                        }
                                    }
                                    onProgress?.invoke(pageIndex, document.numberOfPages, !hasText)
                                }
                            }

                            val output = appContext.contentResolver.openOutputStream(destination, "wt")
                                ?: throw BilanPdfException("Cannot open output $destination")
                            output.use { document.save(it) }
                            ocrPages
                        }
                }
            } catch (e: BilanPdfException) {
                throw e
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                throw BilanPdfException("Failed to create a searchable PDF from $source", t)
            }
        }

    private data class RecognizedPage(
        val words: List<OcrWord>,
        val width: Int,
        val height: Int
    )

    private fun recognizePage(
        renderer: PDFRenderer,
        pageIndex: Int,
        engine: TesseractOcrEngine
    ): RecognizedPage {
        val rendered = renderer.renderImage(pageIndex, dpi / 72f)
        val bitmap = if (maxOf(rendered.width, rendered.height) > maxImageDimension) {
            val scale = maxImageDimension.toFloat() / maxOf(rendered.width, rendered.height)
            val scaled = Bitmap.createScaledBitmap(
                rendered,
                (rendered.width * scale).toInt().coerceAtLeast(1),
                (rendered.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled !== rendered) rendered.recycle()
            scaled
        } else {
            rendered
        }

        return try {
            val result = engine.recognize(bitmap)
            RecognizedPage(
                words = result.lines.flatMap { it.words },
                width = bitmap.width,
                height = bitmap.height
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun pageHasText(
        document: PDDocument,
        stripper: PDFTextStripper,
        pageIndex: Int
    ): Boolean {
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        return stripper.getText(document).isNotBlank()
    }

    /** Draws words with rendering mode 3 (invisible); returns how many succeeded. */
    private fun writeInvisibleText(
        document: PDDocument,
        page: PDPage,
        font: PDFont,
        words: List<PlacedWord>
    ): Int {
        if (words.isEmpty()) return 0

        var written = 0
        PDPageContentStream(
            document,
            page,
            PDPageContentStream.AppendMode.APPEND,
            true,
            true
        ).use { stream ->
            stream.setRenderingMode(RenderingMode.NEITHER)
            for (word in words) {
                try {
                    stream.beginText()
                    stream.setFont(font, word.fontSize)
                    if (word.rotationDegrees == 0f) {
                        stream.newLineAtOffset(word.x, word.y)
                    } else {
                        stream.setTextMatrix(
                            Matrix.getRotateInstance(
                                Math.toRadians(word.rotationDegrees.toDouble()),
                                word.x,
                                word.y
                            )
                        )
                    }
                    stream.showText(word.text)
                    stream.endText()
                    written++
                } catch (_: Throwable) {
                    // A glyph the font cannot encode: keep the rest of the page.
                }
            }
        }
        return written
    }

    private fun normalizedRotation(rotation: Int): Int {
        val normalized = ((rotation % 360) + 360) % 360
        return when (normalized) {
            90, 180, 270 -> normalized
            else -> 0
        }
    }

    private companion object {
        const val DEFAULT_DPI = 200
        const val DEFAULT_MAX_DIMENSION = 2600
        const val DEFAULT_FONT_ASSET = "fonts/Amiri-Regular.ttf"
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

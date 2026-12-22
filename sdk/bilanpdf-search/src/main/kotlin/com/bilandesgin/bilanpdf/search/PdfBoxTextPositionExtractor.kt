package com.bilandesgin.bilanpdf.search

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.PageIndexOutOfBoundsException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Extracts word rectangles with PDFBox text positions.
 *
 * Coordinates come from [TextPosition.getXDirAdj] / [TextPosition.getYDirAdj]
 * (top-left origin) and are normalized by the page crop box. The document is
 * loaded per call; callers should cache per page.
 */
class PdfBoxTextPositionExtractor(context: Context) {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    suspend fun extractPage(uri: Uri, pageIndex: Int): PageTextLayer =
        withContext(Dispatchers.IO) {
            require(pageIndex >= 0) { "pageIndex must be >= 0" }

            appContext.contentResolver.openInputStream(uri).use { input ->
                if (input == null) throw BilanPdfException("Cannot open $uri")

                PDDocument.load(input, null, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
                    .use { document ->
                        if (pageIndex >= document.numberOfPages) {
                            throw PageIndexOutOfBoundsException(pageIndex, document.numberOfPages)
                        }

                        val box = document.getPage(pageIndex).cropBox
                        val collector = PositionCollector().apply {
                            startPage = pageIndex + 1
                            endPage = pageIndex + 1
                        }
                        collector.getText(document)

                        PageTextLayer(
                            widthPoints = box.width,
                            heightPoints = box.height,
                            runs = collector.toRuns(box.width, box.height)
                        )
                    }
            }
        }

    private companion object {
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

private class PositionCollector : PDFTextStripper() {

    private val positions = mutableListOf<TextPosition>()

    override fun writeString(text: String, textPositions: List<TextPosition>) {
        positions.addAll(textPositions)
    }

    fun toRuns(pageWidth: Float, pageHeight: Float): List<PageTextRun> {
        if (pageWidth <= 0f || pageHeight <= 0f) return emptyList()

        val result = mutableListOf<PageTextRun>()
        var word: MutableWord? = null

        fun flush() {
            word?.let { result.add(it.toRun(pageWidth, pageHeight)) }
            word = null
        }

        for (position in positions) {
            val text = position.unicode
            if (text.isBlank()) {
                flush()
                continue
            }

            val left = position.xDirAdj
            // yDirAdj is the baseline measured from the top, not the top edge.
            val bottom = position.yDirAdj
            val top = bottom - position.heightDir
            val right = left + position.widthDirAdj

            val current = word
            val referenceHeight = current?.height?.coerceAtLeast(1f) ?: 1f
            if (current == null ||
                kotlin.math.abs(top - current.top) > referenceHeight * 0.6f ||
                left - current.right > referenceHeight * 0.5f
            ) {
                flush()
                word = MutableWord(text, left, top, right, bottom)
            } else {
                current.append(text, left, top, right, bottom)
            }
        }
        flush()

        return result.mapNotNull { run ->
            // Runs are already normalized, so the threshold is in page units.
            run.takeIf { it.right - it.left > 1e-4f && it.bottom - it.top > 1e-4f }
        }
    }

    private class MutableWord(
        var text: String,
        var left: Float,
        var top: Float,
        var right: Float,
        var bottom: Float
    ) {
        val height: Float get() = bottom - top

        fun append(text: String, left: Float, top: Float, right: Float, bottom: Float) {
            this.text += text
            this.left = min(this.left, left)
            this.top = min(this.top, top)
            this.right = max(this.right, right)
            this.bottom = max(this.bottom, bottom)
        }

        fun toRun(pageWidth: Float, pageHeight: Float): PageTextRun = PageTextRun(
            text = ArabicText.toLogical(text),
            left = (left / pageWidth).coerceIn(0f, 1f),
            top = (top / pageHeight).coerceIn(0f, 1f),
            right = (right / pageWidth).coerceIn(0f, 1f),
            bottom = (bottom / pageHeight).coerceIn(0f, 1f)
        )
    }
}

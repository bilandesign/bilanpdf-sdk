package com.bilandesign.bilanpdf.search

import com.bilandesign.bilanpdf.nativebridge.NativePdfText
import kotlin.math.abs
import kotlin.math.max

/**
 * Converts the character boxes returned by [NativePdfText] into visual lines
 * and word-like runs.
 *
 * PDFium returns characters in content order without bidi resolution. Groups
 * are built from the normalized boxes (0..1, top-left origin) so each run has
 * the rectangle of its glyphs. Callers must compare the resulting text with
 * PDFBox before preferring it: PDFium's text page can omit glyphs covered by
 * marked-content `/ActualText` (common in PDFs printed by Chrome/Skia), so
 * native text is only accepted when it preserves the text PDFBox extracts.
 */
internal object NativeTextLayout {

    fun toPageTextLayer(page: NativePdfText.Page): PageTextLayer {
        if (page.widthPoints <= 0f || page.heightPoints <= 0f) {
            return PageTextLayer(page.widthPoints, page.heightPoints, emptyList())
        }
        val lines = groupLines(page.chars)
        val runs = ArrayList<PageTextRun>()
        for (line in lines) {
            val visual = line.sortedBy { it.left }
            for (word in splitWords(visual)) {
                val raw = word.joinToString("") { it.text }
                val text = ArabicText.toLogical(raw)
                if (text.isBlank()) continue
                runs.add(
                    PageTextRun(
                        text = text,
                        left = word.minOf { it.left }.coerceIn(0f, 1f),
                        top = word.minOf { it.top }.coerceIn(0f, 1f),
                        right = word.maxOf { it.right }.coerceIn(0f, 1f),
                        bottom = word.maxOf { it.bottom }.coerceIn(0f, 1f)
                    )
                )
            }
        }
        return PageTextLayer(page.widthPoints, page.heightPoints, runs)
    }

    fun toPlainText(page: NativePdfText.Page): String {
        val lines = groupLines(page.chars)
        return lines.joinToString("\n") { line ->
            val words = splitWords(line.sortedBy { it.left })
            val raw = words.joinToString(" ") { word -> word.joinToString("") { it.text } }
            ArabicText.toLogical(raw)
        }.trim()
    }

    /**
     * Chooses the native page text only when it is equivalent to PDFBox's
     * normalized text. PDFBox remains authoritative when PDFium drops text
     * (for example glyphs inside `/ActualText`) or reorders it differently.
     */
    fun chooseText(nativeText: String?, pdfBoxText: String): String {
        if (nativeText.isNullOrBlank()) return pdfBoxText
        val nativeNormalized = TextNormalizer.normalize(nativeText)
        val pdfBoxNormalized = TextNormalizer.normalize(pdfBoxText)
        if (nativeNormalized.isEmpty()) return pdfBoxText
        if (pdfBoxNormalized.isEmpty()) return nativeText
        return if (nativeNormalized == pdfBoxNormalized) nativeText else pdfBoxText
    }

    /**
     * Chooses the native text layer only when its text matches the PDFBox
     * layer, so selection/copy/TTS never lose words that PDFium omitted.
     */
    fun chooseLayer(nativeLayer: PageTextLayer?, pdfBoxLayer: PageTextLayer): PageTextLayer {
        if (nativeLayer == null || nativeLayer.runs.isEmpty()) return pdfBoxLayer
        val nativeText = nativeLayer.runs.joinToString(" ") { it.text }
        val pdfBoxText = pdfBoxLayer.runs.joinToString(" ") { it.text }
        val nativeNormalized = TextNormalizer.normalize(nativeText)
        val pdfBoxNormalized = TextNormalizer.normalize(pdfBoxText)
        if (nativeNormalized.isEmpty()) return pdfBoxLayer
        if (pdfBoxNormalized.isEmpty()) return nativeLayer
        return if (nativeNormalized == pdfBoxNormalized) nativeLayer else pdfBoxLayer
    }

    private fun groupLines(
        chars: List<NativePdfText.CharBox>
    ): List<List<NativePdfText.CharBox>> {
        val visible = chars.filter {
            it.text.isNotBlank() && it.right > it.left && it.bottom > it.top
        }
        if (visible.isEmpty()) return emptyList()
        val lines = ArrayList<MutableList<NativePdfText.CharBox>>()
        for (ch in visible.sortedBy { (it.top + it.bottom) / 2f }) {
            val line = lines.lastOrNull()
            if (line != null) {
                val center = (ch.top + ch.bottom) / 2f
                val lineTop = line.minOf { it.top }
                val lineBottom = line.maxOf { it.bottom }
                val height = (lineBottom - lineTop).coerceAtLeast(1e-4f)
                if (abs(center - (lineTop + lineBottom) / 2f) <= height * 0.6f) {
                    line.add(ch)
                    continue
                }
            }
            lines.add(mutableListOf(ch))
        }
        return lines
    }

    private fun splitWords(
        line: List<NativePdfText.CharBox>
    ): List<List<NativePdfText.CharBox>> {
        val words = ArrayList<List<NativePdfText.CharBox>>()
        var current = ArrayList<NativePdfText.CharBox>()
        for (ch in line) {
            val previous = current.lastOrNull()
            if (previous != null) {
                val height = max(previous.bottom - previous.top, ch.bottom - ch.top)
                    .coerceAtLeast(1e-4f)
                if (ch.left - previous.right > height * 0.5f) {
                    words.add(current)
                    current = ArrayList()
                }
            }
            current.add(ch)
        }
        if (current.isNotEmpty()) words.add(current)
        return words
    }
}

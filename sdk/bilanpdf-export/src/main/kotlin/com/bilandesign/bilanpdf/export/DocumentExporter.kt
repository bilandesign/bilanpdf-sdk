package com.bilandesign.bilanpdf.export

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.bilandesign.bilanpdf.BilanPdfDocument
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.annotations.AnnotationExporter
import com.bilandesign.bilanpdf.annotations.PdfAnnotation
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.tools.PdfTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One place to write document derivatives: extracted text, Markdown,
 * rendered page images and annotations.
 *
 * Every method writes to [Uri] destinations through the ContentResolver, so
 * SAF documents and plain files work the same way, and never modifies the
 * source document.
 */
class DocumentExporter(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver
    private val tools = PdfTools(appContext)
    private val annotations = AnnotationExporter(appContext)

    /** Extracts the text layer of [source] into [destination] as UTF-8. */
    suspend fun exportText(source: Uri, destination: Uri) {
        writeText(destination, tools.extractText(source))
    }

    /** Writes an already-built Markdown (or plain) summary. */
    suspend fun exportMarkdown(markdown: String, destination: Uri) {
        writeText(destination, markdown)
    }

    /**
     * Renders [pageIndex] of [document] at [width] pixels and saves it as PNG.
     *
     * @return the rendered height in pixels.
     */
    suspend fun exportPageImage(
        document: BilanPdfDocument,
        pageIndex: Int,
        width: Int,
        destination: Uri
    ): Int = withContext(Dispatchers.IO) {
        require(width > 0) { "width must be positive" }
        val info = document.pageInfo(pageIndex)
        val height = (width / info.widthPoints * info.heightPoints).toInt().coerceAtLeast(1)
        val rendered = document.renderPage(pageIndex, RenderOptions(width, height))
            as BitmapRenderResult
        try {
            resolver.openOutputStream(destination, "wt")?.use { output ->
                if (!rendered.bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw BilanPdfException("Cannot encode the page image")
                }
            } ?: throw BilanPdfException("Cannot open output $destination")
        } finally {
            rendered.bitmap.recycle()
        }
        height
    }

    /**
     * Exports extracted text as a UTF-8 HTML document.
     *
     * This is text-oriented: original PDF layout, images and links are not
     * preserved. Each source page becomes a `<section>` and the document uses
     * RTL direction when Arabic characters dominate the text.
     */
    suspend fun exportHtml(
        source: Uri,
        destination: Uri,
        title: String? = null
    ): Int = withContext(Dispatchers.IO) {
        val text = tools.extractText(source)
        val pages = text.split('\u000C')
        val allText = pages.joinToString("\n")
        val rtl = allText.count { it in '\u0600'..'\u06FF' } >
            allText.count { it.isLetter() && it !in '\u0600'..'\u06FF' }
        val htmlTitle = escapeHtml(title?.takeIf { it.isNotBlank() } ?: "BilanPDF Export")
        val sections = mutableListOf<String>()
        pages.forEachIndexed { index, pageText ->
            val lines = pageText.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n") { "<p>${escapeHtml(it)}</p>" }
            sections += "<section class=\"page\" data-page=\"${index + 1}\">$lines</section>"
        }
        val direction = if (rtl) "rtl" else "ltr"
        val language = if (rtl) "ar" else "en"
        val html = buildString {
            append("<!doctype html><html lang=\"").append(language).append("\" dir=\"").append(direction).append("\"><head>")
            append("<meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
            append("<title>").append(htmlTitle).append("</title>")
            append("<style>body{font-family:Arial,sans-serif;max-width:900px;margin:2rem auto;padding:0 1rem}section.page{border-bottom:1px solid #ddd;padding:1rem 0}p{white-space:pre-wrap;margin:.25rem 0}</style>")
            append("</head><body><main>").append(sections.joinToString("\n")).append("</main></body></html>")
        }
        writeText(destination, html)
        pages.size
    }

    /** Writes [list] into a copy of [source] as standard PDF annotations. */
    suspend fun exportAnnotations(
        source: Uri,
        list: List<PdfAnnotation>,
        destination: Uri
    ) {
        annotations.export(source, list, destination)
    }

    /**
     * Converts [source] to an editable Word document: one paragraph per text
     * line, a page break between pages, Arabic paragraphs marked RTL.
     *
     * This is a local, text-oriented conversion: the original layout, tables
     * and images are not preserved (Word can still read the text and edit it).
     *
     * @param title optional document title written as the first paragraph.
     * @return the number of paragraphs written.
     */
    suspend fun exportDocx(source: Uri, destination: Uri, title: String? = null): Int =
        withContext(Dispatchers.IO) {
            val text = tools.extractText(source)
            val paragraphs = mutableListOf<DocxParagraph>()
            title?.takeIf { it.isNotBlank() }?.let {
                paragraphs += DocxParagraph(it, DocxStyle.TITLE)
            }

            text.split('\u000C').forEachIndexed { pageIndex, page ->
                if (pageIndex > 0 && page.isNotBlank()) {
                    paragraphs += DocxParagraph("", pageBreakBefore = true)
                }
                page.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { line ->
                        paragraphs += DocxParagraph(line)
                    }
            }

            val docx = DocxBuilder.build(paragraphs)
            resolver.openOutputStream(destination, "wt")?.use { it.write(docx) }
                ?: throw BilanPdfException("Cannot open output $destination")
            paragraphs.size
        }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private suspend fun writeText(destination: Uri, text: String) {
        withContext(Dispatchers.IO) {
            resolver.openOutputStream(destination, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: throw BilanPdfException("Cannot open output $destination")
        }
    }
}

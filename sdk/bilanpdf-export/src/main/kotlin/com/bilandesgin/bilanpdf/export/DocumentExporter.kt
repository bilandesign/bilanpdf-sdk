package com.bilandesgin.bilanpdf.export

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.annotations.AnnotationExporter
import com.bilandesgin.bilanpdf.annotations.PdfAnnotation
import com.bilandesgin.bilanpdf.engine.BitmapRenderResult
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.tools.PdfTools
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
            resolver.openOutputStream(destination, "w")?.use { output ->
                if (!rendered.bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw BilanPdfException("Cannot encode the page image")
                }
            } ?: throw BilanPdfException("Cannot open output $destination")
        } finally {
            rendered.bitmap.recycle()
        }
        height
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
            resolver.openOutputStream(destination, "w")?.use { it.write(docx) }
                ?: throw BilanPdfException("Cannot open output $destination")
            paragraphs.size
        }

    private suspend fun writeText(destination: Uri, text: String) {
        withContext(Dispatchers.IO) {
            resolver.openOutputStream(destination, "w")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: throw BilanPdfException("Cannot open output $destination")
        }
    }
}

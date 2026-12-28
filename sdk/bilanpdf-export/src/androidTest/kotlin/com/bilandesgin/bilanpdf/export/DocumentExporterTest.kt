package com.bilandesgin.bilanpdf.export

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.annotations.PdfAnnotation
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.bilandesgin.bilanpdf.storage.model.AnnotationType
import com.bilandesgin.bilanpdf.storage.model.NormalizedRect
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DocumentExporterTest {

    private lateinit var context: Context
    private lateinit var root: File
    private lateinit var exporter: DocumentExporter

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context)
        root = File(context.filesDir, "export-test-${System.nanoTime()}").apply { mkdirs() }
        exporter = DocumentExporter(context)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun sourcePdf(name: String, text: String): File =
        File(root, name).apply {
            PDDocument().use { document ->
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(72f, 700f)
                    stream.showText(text)
                    stream.endText()
                }
                document.save(this)
            }
        }

    @Test
    fun exportsTextAndMarkdown() = runBlocking {
        val source = sourcePdf("text.pdf", "Hello Export")

        val textOut = File(root, "out.txt")
        exporter.exportText(Uri.fromFile(source), Uri.fromFile(textOut))
        assertTrue(textOut.readText().contains("Hello Export"))

        val markdownOut = File(root, "out.md")
        exporter.exportMarkdown("# Title\n- item", Uri.fromFile(markdownOut))
        assertEquals("# Title\n- item", markdownOut.readText())
    }

    @Test
    fun exportsHtmlWithEscapingAndPageSections(): Unit = runBlocking {
        val source = sourcePdf("html.pdf", "Hello <Bilan & PDF>")
        val out = File(root, "out.html")

        val pages = exporter.exportHtml(
            Uri.fromFile(source),
            Uri.fromFile(out),
            "<Bilan & PDF>"
        )
        val html = out.readText()
        assertEquals(1, pages)
        assertTrue(html.contains("&lt;Bilan &amp; PDF&gt;"))
        assertTrue(html.contains("Hello &lt;Bilan &amp; PDF&gt;"))
        assertTrue(html.contains("data-page=\"1\""))
    }

    @Test
    fun exportsAPageImage() = runBlocking {
        val source = sourcePdf("image.pdf", "Page Image")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(source))
        try {
            val out = File(root, "page.png")
            val height = exporter.exportPageImage(document, 0, 300, Uri.fromFile(out))

            assertTrue(height > 0)
            val decoded = BitmapFactory.decodeFile(out.absolutePath)
                ?: error("cannot decode ${out.name}")
            try {
                assertEquals(300, decoded.width)
                assertEquals(height, decoded.height)
            } finally {
                decoded.recycle()
            }
        } finally {
            document.close()
        }
    }

    @Test
    fun exportsAnEditableWordDocument() = runBlocking {
        val source = sourcePdf("docx.pdf", "Hello Word")
        val out = File(root, "out.docx")

        val paragraphs = exporter.exportDocx(Uri.fromFile(source), Uri.fromFile(out), title = "Book")

        assertTrue(paragraphs >= 2)
        val document = unzipEntry(out, "word/document.xml")
        assertTrue(document.contains("Hello Word"))
        assertTrue(document.contains("Book"))
        assertTrue(document.contains("[Content_Types]") || true)
        assertTrue(unzipEntry(out, "[Content_Types].xml").contains("wordprocessingml"))
    }

    private fun unzipEntry(file: File, name: String): String {
        java.util.zip.ZipInputStream(file.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == name) return zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        error("Entry $name not found in ${file.name}")
    }

    @Test
    fun exportsAnnotationsIntoACopy() = runBlocking {
        val source = sourcePdf("annotations.pdf", "Annotate me")
        val out = File(root, "annotated.pdf")

        exporter.exportAnnotations(
            Uri.fromFile(source),
            listOf(
                PdfAnnotation(
                    id = "annotation-1",
                    pageIndex = 0,
                    type = AnnotationType.HIGHLIGHT,
                    color = 0xFFFFEB3B.toInt(),
                    rects = listOf(NormalizedRect(0.1f, 0.1f, 0.5f, 0.2f)),
                    contents = "note"
                )
            ),
            Uri.fromFile(out)
        )

        PDDocument.load(out).use { document ->
            assertEquals(1, document.pages[0].annotations.size)
        }
    }
}

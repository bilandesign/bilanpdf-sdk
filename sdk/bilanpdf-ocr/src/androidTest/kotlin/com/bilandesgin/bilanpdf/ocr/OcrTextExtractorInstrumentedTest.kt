package com.bilandesgin.bilanpdf.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class OcrTextExtractorInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        // Standard fonts and colour spaces need PDFBox's Android resources.
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context)
    }

    private fun textBitmap(text: String): Bitmap {
        val bitmap = Bitmap.createBitmap(1200, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 120f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText(text, 40f, 200f, paint)
        return bitmap
    }

    /** A PDF whose only page content is an image, so it has no text layer. */
    private fun scannedPdf(): File {
        val bitmap = textBitmap("HELLO WORLD")
        val png = try {
            ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }

        val file = File(context.filesDir, "ocr-scanned.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle(600f, 160f))
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(document, png, "scan")
            PDPageContentStream(document, page).use { stream ->
                stream.drawImage(image, 0f, 0f, 600f, 160f)
            }
            document.save(file)
        }
        return file
    }

    /** A PDF with a real text layer. */
    private fun textPdf(): File {
        val file = File(context.filesDir, "ocr-text-layer.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 24f)
                stream.newLineAtOffset(72f, 700f)
                stream.showText("Hello Layer")
                stream.endText()
            }
            document.save(file)
        }
        return file
    }

    @Test
    fun extractsScannedPageWithOcr() {
        runBlocking {
            val file = scannedPdf()
            val progress = mutableListOf<Triple<Int, Int, Boolean>>()

            val extracted = OcrTextExtractor(
                context = context,
                languages = listOf("eng"),
                dpi = 150,
                maxImageDimension = 1200,
                onProgress = { page, count, usedOcr -> progress.add(Triple(page, count, usedOcr)) }
            ).extract(Uri.fromFile(file))

            assertTrue(extracted.pageCount >= 1)
            val text = extracted.pages.first().text.uppercase()
            assertTrue("Expected OCR text, got '$text'", text.contains("HELLO") || text.contains("WORLD"))
            assertTrue(progress.isNotEmpty())
            assertTrue("The scanned page should use OCR", progress.first().third)
            file.delete()
        }
    }

    @Test
    fun keepsTheTextLayerWithoutOcr() {
        runBlocking {
            val file = textPdf()
            val progress = mutableListOf<Triple<Int, Int, Boolean>>()

            val extracted = OcrTextExtractor(
                context = context,
                languages = listOf("eng"),
                onProgress = { page, count, usedOcr -> progress.add(Triple(page, count, usedOcr)) }
            ).extract(Uri.fromFile(file))

            assertTrue(extracted.pages.first().text.contains("Hello Layer"))
            assertFalse("A page with a text layer must not run OCR", progress.first().third)
            file.delete()
        }
    }
}

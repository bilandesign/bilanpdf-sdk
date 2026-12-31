package com.bilandesign.bilanpdf.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class OcrPdfWriterInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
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

        val file = File(context.filesDir, "searchable-source.pdf")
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

    private fun textPdf(): File {
        val file = File(context.filesDir, "searchable-text.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 24f)
                stream.newLineAtOffset(72f, 700f)
                stream.showText("Already searchable")
                stream.endText()
            }
            document.save(file)
        }
        return file
    }

    @Test
    fun addsAnInvisibleTextLayerToScannedPages() {
        runBlocking {
            val source = scannedPdf()
            val destination = File(context.filesDir, "searchable-output.pdf")

            val ocrPages = OcrPdfWriter(context, languages = listOf("eng")).makeSearchable(
                Uri.fromFile(source),
                Uri.fromFile(destination)
            )

            assertEquals(1, ocrPages)
            PDDocument.load(destination).use { document ->
                val text = PDFTextStripper().getText(document).uppercase()
                assertTrue("Expected OCR text, got '$text'", text.contains("HELLO") || text.contains("WORLD"))
                assertEquals(1, document.numberOfPages)
            }
            source.delete()
            destination.delete()
        }
    }

    /**
     * Scanned page with /Rotate 90. The stored 600x160 bitmap is rotated +90
     * counter-clockwise inside a 160x600 unrotated page, so the page's
     * clockwise /Rotate 90 displays the text upright.
     */
    private fun rotatedScannedPdf(): File {
        val bitmap = textBitmap("HELLO WORLD")
        val png = try {
            ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }

        val file = File(context.filesDir, "searchable-rotated-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle(160f, 600f))
            page.rotation = 90
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(document, png, "scan")
            PDPageContentStream(document, page).use { stream ->
                stream.saveGraphicsState()
                stream.transform(Matrix.getRotateInstance(Math.toRadians(90.0), 160f, 0f))
                stream.drawImage(image, 0f, 0f, 600f, 160f)
                stream.restoreGraphicsState()
            }
            document.save(file)
        }
        return file
    }

    @Test
    fun addsAnInvisibleTextLayerToRotatedScannedPages() {
        runBlocking {
            val source = rotatedScannedPdf()
            val destination = File(context.filesDir, "searchable-rotated-output.pdf")
            val progress = mutableListOf<Triple<Int, Int, Boolean>>()

            val ocrPages = OcrPdfWriter(
                context,
                languages = listOf("eng"),
                onProgress = { page, count, usedOcr ->
                    progress.add(Triple(page, count, usedOcr))
                }
            ).makeSearchable(
                Uri.fromFile(source),
                Uri.fromFile(destination)
            )

            assertEquals(1, ocrPages)
            assertEquals(listOf(Triple(0, 1, true)), progress)
            PDDocument.load(destination).use { document ->
                val text = PDFTextStripper().getText(document).uppercase()
                assertTrue("Expected OCR text, got '$text'", text.contains("HELLO") || text.contains("WORLD"))
                assertEquals(90, document.pages[0].rotation)
                assertEquals(1, document.numberOfPages)
            }
            source.delete()
            destination.delete()
        }
    }

    @Test
    fun keepsPagesThatAlreadyHaveText() {
        runBlocking {
            val source = textPdf()
            val destination = File(context.filesDir, "searchable-text-output.pdf")

            val ocrPages = OcrPdfWriter(context, languages = listOf("eng")).makeSearchable(
                Uri.fromFile(source),
                Uri.fromFile(destination)
            )

            assertEquals(0, ocrPages)
            PDDocument.load(destination).use { document ->
                assertTrue(PDFTextStripper().getText(document).contains("Already searchable"))
            }
            source.delete()
            destination.delete()
        }
    }
}

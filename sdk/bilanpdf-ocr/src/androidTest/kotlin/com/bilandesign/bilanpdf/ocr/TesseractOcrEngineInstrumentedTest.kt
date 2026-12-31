package com.bilandesign.bilanpdf.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TesseractOcrEngineInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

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

    /** Renders Arabic with the bundled Amiri font (the same font OcrPdfWriter embeds). */
    private fun arabicBitmap(text: String): Bitmap {
        val bitmap = Bitmap.createBitmap(1200, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 140f
            typeface = Typeface.createFromAsset(context.assets, "fonts/Amiri-Regular.ttf")
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(text, 1150f, 260f, paint)
        return bitmap
    }

    @Test
    fun recognizesEnglishTextOnDevice() {
        val root = File(context.filesDir, "ocr-test-en")
        val tessdataDir = File(root, "tessdata")
        root.deleteRecursively()

        val bitmap = textBitmap("HELLO WORLD")
        try {
            TesseractOcrEngine(context, listOf("eng"), tessdataDir).use { engine ->
                val result = engine.recognize(bitmap)
                assertFalse("Expected recognized text, got '${result.text}'", result.isEmpty)
                assertTrue(
                    "Expected HELLO/WORLD in '${result.text}'",
                    result.text.uppercase().contains("HELLO") ||
                        result.text.uppercase().contains("WORLD")
                )
                assertTrue(result.lines.isNotEmpty())
                assertTrue(result.meanConfidence > 0f)
                assertEquals("eng", result.language)
            }

            val installed = File(tessdataDir, "eng.traineddata")
            assertTrue(installed.isFile)
            assertTrue(installed.length() > 0L)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun initializesWithBundledArabicAndEnglish() {
        val root = File(context.filesDir, "ocr-test-bilingual")
        val tessdataDir = File(root, "tessdata")
        root.deleteRecursively()

        val bitmap = textBitmap("TEST 123")
        try {
            TesseractOcrEngine(context, Tessdata.BUNDLED_LANGUAGES, tessdataDir).use { engine ->
                assertEquals("ara+eng", engine.language)
                val result = engine.recognize(bitmap)
                assertNotNull(result)
                assertFalse(
                    "Tesseract should report a language rather than failing initialization",
                    result.language.isEmpty()
                )
            }
            assertTrue(File(tessdataDir, "ara.traineddata").isFile)
            assertTrue(File(tessdataDir, "eng.traineddata").isFile)
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun recognizesArabicTextOnDevice() {
        val root = File(context.filesDir, "ocr-test-ar")
        val tessdataDir = File(root, "tessdata")
        root.deleteRecursively()

        val bitmap = arabicBitmap("العلم نور")
        try {
            TesseractOcrEngine(context, listOf("ara"), tessdataDir).use { engine ->
                val result = engine.recognize(bitmap)
                assertFalse("Expected recognized Arabic text, got ''", result.text.isBlank())
                assertTrue(
                    "Expected العلم or نور in '${result.text}'",
                    result.text.contains("العلم") || result.text.contains("نور")
                )
                assertEquals("ara", result.language)
            }
            assertTrue(File(tessdataDir, "ara.traineddata").isFile)
        } finally {
            bitmap.recycle()
        }
    }

    @Test(expected = OcrException::class)
    fun missingLanguageFailsWithOcrException() {
        val root = File(context.filesDir, "ocr-test-missing")
        val tessdataDir = File(root, "tessdata")
        root.deleteRecursively()
        val bitmap = textBitmap("X")
        try {
            TesseractOcrEngine(context, listOf("zzz"), tessdataDir).use { engine ->
                engine.recognize(bitmap)
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test(expected = OcrException::class)
    fun recognizeAfterCloseFails() {
        val engine = TesseractOcrEngine(
            context,
            listOf("eng"),
            File(File(context.filesDir, "ocr-test-closed"), "tessdata")
        )
        engine.close()
        engine.recognize(textBitmap("HELLO"))
    }

    private fun assertEquals(expected: String, actual: String) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}

package com.bilandesgin.bilanpdf.nativebridge

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bilandesgin.bilanpdf.search.PdfBoxTextPositionExtractor
import kotlinx.coroutines.runBlocking
import androidx.test.platform.app.InstrumentationRegistry
import com.shockwave.pdfium.PdfiumCore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.concurrent.CountDownLatch

/**
 * Device checks for the Rust/PDFium text layer (`FPDFText_*`): text order,
 * normalized boxes, rotated/cropped display mapping, encrypted documents,
 * malformed inputs and PDFium lifecycle after the reference count reaches zero.
 */
@RunWith(AndroidJUnit4::class)
class NativePdfTextTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context)
    }

    private fun requireNativeOrSkip() {
        val required = InstrumentationRegistry.getArguments()
            .getString("bilanpdfRequireNative") == "true"
        if (required) {
            assertTrue(
                "Rust native library is required but unavailable",
                NativePdfText.isAvailable()
            )
        } else {
            assumeTrue("Rust native library not built", NativePdfText.isAvailable())
        }
    }

    private fun pdfBytes(
        text: String,
        fontSize: Float = 18f,
        rotation: Int = 0,
        userPassword: String? = null
    ): ByteArray {
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            page.rotation = rotation
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, fontSize)
                stream.newLineAtOffset(72f, 700f)
                stream.showText(text)
                stream.endText()
            }
            if (userPassword != null) {
                val policy = StandardProtectionPolicy(
                    userPassword,
                    userPassword,
                    AccessPermission()
                )
                policy.encryptionKeyLength = 128
                document.protect(policy)
            }
            val output = ByteArrayOutputStream()
            document.save(output)
            return output.toByteArray()
        }
    }

    @Test
    fun extractsEnglishTextWithNormalizedBoxes() {
        requireNativeOrSkip()
        val source = pdfBytes("Hello PDFium")
        val result = NativePdfText.extractPage(context, source, 0)
        assertTrue("expected success, got ${result.errorCode}", result.isSuccess)
        val page = result.page!!
        assertEquals(595.28f, page.widthPoints, 1f)
        assertEquals(841.89f, page.heightPoints, 1f)
        assertEquals("Hello PDFium", page.text.trim())
        assertTrue(page.chars.isNotEmpty())

        val visible = page.chars.filter { !it.text.isBlank() }
        assertEquals("HelloPDFium", visible.joinToString("") { it.text })
        for (ch in page.chars) {
            assertTrue("left=${ch.left}", ch.left in 0f..1f)
            assertTrue("top=${ch.top}", ch.top in 0f..1f)
            assertTrue("right=${ch.right}", ch.right in 0f..1f)
            assertTrue("bottom=${ch.bottom}", ch.bottom in 0f..1f)
            assertTrue("right >= left for '${ch.text}'", ch.right >= ch.left)
            assertTrue("bottom >= top for '${ch.text}'", ch.bottom >= ch.top)
        }

        // "Hello PDFium" starts at x=72pt, baseline y=700pt on an A4 page.
        val h = visible.first()
        assertEquals("H", h.text)
        assertEquals(72f / 595.28f, h.left, 0.02f)
        assertEquals((841.89f - 718f) / 841.89f, h.top, 0.03f)
        val l = visible.last()
        assertEquals("m", l.text)
        assertTrue(l.right > h.right)
    }

    @Test
    fun rotatedPageBoxesMatchDisplayedOrientation() {
        requireNativeOrSkip()
        val source = pdfBytes("ROTATED", rotation = 90)
        val result = NativePdfText.extractPage(context, source, 0)
        assertTrue("expected success, got ${result.errorCode}", result.isSuccess)
        val page = result.page!!
        // A4 rotated 90 degrees: displayed width/height swap.
        assertEquals(841.89f, page.widthPoints, 1f)
        assertEquals(595.28f, page.heightPoints, 1f)
        assertEquals("ROTATED", page.text.trim())
        page.chars.filter { !it.text.isBlank() }.forEach { ch ->
            assertTrue("left=${ch.left}", ch.left in 0f..1f)
            assertTrue("top=${ch.top}", ch.top in 0f..1f)
            assertTrue("right=${ch.right}", ch.right in 0f..1f)
            assertTrue("bottom=${ch.bottom}", ch.bottom in 0f..1f)
        }
    }

    @Test
    fun extractsArabicCodePointsFromSharedFixture() {
        requireNativeOrSkip()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("arabic-test.pdf")
            .use { it.readBytes() }
        val result = NativePdfText.extractPage(context, source, 0)
        assertTrue("expected success, got ${result.errorCode}", result.isSuccess)
        val page = result.page!!
        assertTrue(page.chars.isNotEmpty())
        assertTrue(
            "expected Arabic code points, got: ${page.text.take(80)}",
            page.chars.any { it.codePoint in 0x0600..0x06FF }
        )
        assertTrue(page.text.isNotBlank())
        page.chars.forEach { ch ->
            assertTrue(ch.left in 0f..1f && ch.right in 0f..1f)
            assertTrue(ch.top in 0f..1f && ch.bottom in 0f..1f)
        }
    }

    @Test
    fun encryptedDocumentsUsePasswordErrors() {
        requireNativeOrSkip()
        val source = pdfBytes("SECRET", userPassword = "secret")

        val missing = NativePdfText.extractPage(context, source, 0)
        assertEquals(NativePdfText.ERROR_PASSWORD, missing.errorCode)
        val wrong = NativePdfText.extractPage(context, source, 0, "wrong")
        assertEquals(NativePdfText.ERROR_PASSWORD, wrong.errorCode)

        val correct = NativePdfText.extractPage(context, source, 0, "secret")
        assertTrue("expected success, got ${correct.errorCode}", correct.isSuccess)
        assertEquals("SECRET", correct.page!!.text.trim())
    }

    @Test
    fun malformedAndOutOfRangeInputsFailClosed() {
        requireNativeOrSkip()
        val source = pdfBytes("KEEP")

        val negativePage = NativePdfText.extractPage(context, source, -1)
        assertEquals(NativePdfText.ERROR_PAGE_RANGE, negativePage.errorCode)

        val outOfRange = NativePdfText.extractPage(context, source, 99)
        assertEquals(NativePdfText.ERROR_PAGE_RANGE, outOfRange.errorCode)

        val empty = NativePdfText.extractPage(context, ByteArray(0), 0)
        assertEquals(NativePdfText.ERROR_INVALID_ARGS, empty.errorCode)

        val notPdf = NativePdfText.extractPage(context, byteArrayOf(1, 2, 3), 0)
        assertFalse(notPdf.isSuccess)
        assertTrue(notPdf.page == null)
        assertNotNull(notPdf.errorCode)
    }

    /**
     * Logs Rust/PDFium vs PDFBox extraction timings on the same Arabic fixture;
     * this checks both extract text and records numbers without asserting a
     * hardware-dependent threshold.
     */
    @Test
    fun benchmarkTextLayerAgainstPdfBox() = runBlocking {
        requireNativeOrSkip()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("arabic-test.pdf")
            .use { it.readBytes() }
        val file = java.io.File(context.cacheDir, "native-text-benchmark.pdf").apply {
            writeBytes(source)
        }
        try {
            val extractor = PdfBoxTextPositionExtractor(context)
            // Warm up both paths.
            repeat(2) {
                NativePdfText.extractPage(context, source, 0)
                extractor.extractPage(Uri.fromFile(file), 0)
            }
            val iterations = 20
            val nativeNanos = kotlin.system.measureNanoTime {
                repeat(iterations) { NativePdfText.extractPage(context, source, 0) }
            }
            val pdfBoxNanos = kotlin.system.measureNanoTime {
                repeat(iterations) { extractor.extractPage(Uri.fromFile(file), 0) }
            }
            android.util.Log.i(
                "NativePdfTextTest",
                "extractPage x$iterations: rustPdfium=${nativeNanos / 1_000_000.0}ms " +
                    "pdfBox=${pdfBoxNanos / 1_000_000.0}ms"
            )
            assertTrue(NativePdfText.extractPage(context, source, 0).isSuccess)
            assertTrue(extractor.extractPage(Uri.fromFile(file), 0).runs.isNotEmpty())
        } finally {
            file.delete()
        }
    }

    @Test
    fun sharedPdfiumLockIsResolvedForTextLayer() {
        assertTrue(
            "PdfiumCore.lock must resolve so text extraction shares PDFium's monitor",
            NativePdfText.isSharedPdfiumLockAvailable()
        )
    }

    @Test
    fun concurrentExtractionAndPdfiumOpenCloseStayHealthy() {
        requireNativeOrSkip()
        val source = pdfBytes("CONCURRENT")

        val results = Collections.synchronizedList(mutableListOf<String>())
        val failures = Collections.synchronizedList(mutableListOf<Throwable>())
        val start = CountDownLatch(1)

        val threads = (0 until 4).map { worker ->
            Thread {
                try {
                    start.await()
                    repeat(6) { iteration ->
                        if ((worker + iteration) % 2 == 0) {
                            val result = NativePdfText.extractPage(context, source, 0)
                            check(result.isSuccess) { "extraction failed: ${result.errorCode}" }
                            results.add(result.page!!.text.trim())
                        } else {
                            val core = PdfiumCore(context)
                            val document = core.newDocument(source)
                            try {
                                check(core.getPageCount(document) == 1)
                            } finally {
                                core.closeDocument(document)
                            }
                        }
                    }
                } catch (error: Throwable) {
                    failures.add(error)
                }
            }.also { it.start() }
        }

        start.countDown()
        threads.forEach { it.join(30_000) }

        assertTrue("worker threads did not finish", threads.none { it.isAlive })
        assertTrue("concurrent failures: $failures", failures.isEmpty())
        assertEquals(12, results.size)
        assertTrue(results.all { it == "CONCURRENT" })
    }

    @Test
    fun extractionSurvivesPdfiumReferenceCountDroppingToZero() {
        requireNativeOrSkip()
        val source = pdfBytes("LIFECYCLE")
        repeat(8) { iteration ->
            val core = PdfiumCore(context)
            val document = core.newDocument(source)
            core.closeDocument(document)

            val result = NativePdfText.extractPage(context, source, 0)
            assertTrue("iteration $iteration failed: ${result.errorCode}", result.isSuccess)
            assertEquals("LIFECYCLE", result.page!!.text.trim())
        }
    }
}

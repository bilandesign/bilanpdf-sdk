package com.bilandesign.bilanpdf.nativebridge

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.concurrent.CountDownLatch

/**
 * Lifecycle, synchronization and fail-closed checks for the Rust/PDFium
 * surgical redaction bridge.
 *
 * `pdfium-android` owns `FPDF_InitLibrary`/`FPDF_DestroyLibrary` through its
 * per-document reference count. These tests force that count to reach zero
 * between redaction calls, run redaction concurrently with `PdfiumCore`
 * documents, and check that malformed input fails with an error code instead of
 * crashing or unwinding through FFI.
 */
@RunWith(AndroidJUnit4::class)
class NativeRedactionLifecycleTest {

    private lateinit var context: Context

    // A normalized top-left rectangle covering the "SECRET" line (y = 700 in a
    // 842pt-tall A4 page) and nothing on the "KEEP" line (y = 500).
    private val region = floatArrayOf(0.05f, 0.10f, 0.60f, 0.22f)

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
                NativeRedaction.isAvailable()
            )
        } else {
            assumeTrue("Rust native library not built", NativeRedaction.isAvailable())
        }
    }

    private fun pdfBytes(vararg lines: Pair<String, Float>, userPassword: String? = null): ByteArray {
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                for ((text, y) in lines) {
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(72f, y)
                    stream.showText(text)
                    stream.endText()
                }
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

    private fun textOf(bytes: ByteArray): String =
        PDDocument.load(bytes).use { PDFTextStripper().getText(it) }

    @Test
    fun sharedPdfiumLockIsResolved() {
        assertTrue(
            "PdfiumCore.lock must resolve so redaction shares PDFium's monitor",
            NativeRedaction.isSharedPdfiumLockAvailable()
        )
    }

    @Test
    fun redactionSurvivesPdfiumReferenceCountDroppingToZero() {
        requireNativeOrSkip()
        val source = pdfBytes("SECRET" to 700f, "KEEP" to 500f)

        repeat(8) { iteration ->
            // Open and close a document first so pdfium-android's reference
            // count reaches zero (calling FPDF_DestroyLibrary). The next
            // redaction must still succeed because the bridge re-opens a
            // keep-alive document through PdfiumCore.
            val core = PdfiumCore(context)
            val document = core.newDocument(source)
            core.closeDocument(document)

            val result = NativeRedaction.redact(
                context = context,
                input = source,
                pageIndices = intArrayOf(0),
                bounds = region,
                password = null
            )
            assertTrue("iteration $iteration failed: ${result.errorCode}", result.isSuccess)
            val text = textOf(result.bytes!!)
            assertTrue("iteration $iteration lost KEEP: $text", text.contains("KEEP"))
            assertFalse("iteration $iteration kept SECRET: $text", text.contains("SECRET"))
        }
    }

    @Test
    fun concurrentRedactionAndPdfiumOpenCloseStayHealthy() {
        requireNativeOrSkip()
        val source = pdfBytes("SECRET" to 700f, "KEEP" to 500f)
        val outputs = Collections.synchronizedList(mutableListOf<ByteArray>())
        val failures = Collections.synchronizedList(mutableListOf<Throwable>())
        val start = CountDownLatch(1)

        val threads = (0 until 4).map { worker ->
            Thread {
                try {
                    start.await()
                    repeat(6) { iteration ->
                        if ((worker + iteration) % 2 == 0) {
                            val result = NativeRedaction.redact(
                                context = context,
                                input = source,
                                pageIndices = intArrayOf(0),
                                bounds = region,
                                password = null
                            )
                            check(result.isSuccess) { "redaction failed: ${result.errorCode}" }
                            outputs.add(result.bytes!!)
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
        assertEquals(12, outputs.size)
        outputs.forEach { output ->
            val text = textOf(output)
            assertTrue("lost KEEP: $text", text.contains("KEEP"))
            assertFalse("kept SECRET: $text", text.contains("SECRET"))
        }
    }

    @Test
    fun malformedAndOutOfRangeInputsFailClosed() {
        requireNativeOrSkip()
        val source = pdfBytes("SECRET" to 700f, "KEEP" to 500f)

        val mismatchedBounds = NativeRedaction.redact(
            context = context,
            input = source,
            pageIndices = intArrayOf(0),
            bounds = floatArrayOf(0.1f, 0.1f, 0.2f),
            password = null
        )
        assertEquals(NativeRedaction.ERROR_INVALID_ARGS, mismatchedBounds.errorCode)

        val emptyInput = NativeRedaction.redact(
            context = context,
            input = ByteArray(0),
            pageIndices = intArrayOf(0),
            bounds = region,
            password = null
        )
        assertEquals(NativeRedaction.ERROR_INVALID_ARGS, emptyInput.errorCode)

        val outOfRange = NativeRedaction.redact(
            context = context,
            input = source,
            pageIndices = intArrayOf(99),
            bounds = region,
            password = null
        )
        assertEquals(NativeRedaction.ERROR_PAGE_RANGE, outOfRange.errorCode)

        val notPdf = NativeRedaction.redact(
            context = context,
            input = byteArrayOf(1, 2, 3),
            pageIndices = intArrayOf(0),
            bounds = region,
            password = null
        )
        assertFalse(notPdf.isSuccess)
        assertTrue(notPdf.bytes == null)
    }

    @Test
    fun encryptedDocumentUsesPasswordErrorsAndRemovesSecurity() {
        requireNativeOrSkip()
        val protectedPdf = pdfBytes("SECRET" to 700f, "KEEP" to 500f, userPassword = "secret")

        val wrongPassword = NativeRedaction.redact(
            context = context,
            input = protectedPdf,
            pageIndices = intArrayOf(0),
            bounds = region,
            password = "wrong"
        )
        assertFalse(wrongPassword.isSuccess)
        assertEquals(NativeRedaction.ERROR_PASSWORD, wrongPassword.errorCode)

        val rightPassword = NativeRedaction.redact(
            context = context,
            input = protectedPdf,
            pageIndices = intArrayOf(0),
            bounds = region,
            password = "secret"
        )
        assertTrue("expected success, got ${rightPassword.errorCode}", rightPassword.isSuccess)
        // No password is passed: the output must no longer be encrypted.
        val text = textOf(rightPassword.bytes!!)
        assertTrue("lost KEEP: $text", text.contains("KEEP"))
        assertFalse("kept SECRET: $text", text.contains("SECRET"))
    }
}

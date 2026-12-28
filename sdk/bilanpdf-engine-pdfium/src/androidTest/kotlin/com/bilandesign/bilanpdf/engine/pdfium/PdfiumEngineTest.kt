package com.bilandesign.bilanpdf.engine.pdfium

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import com.bilandesign.bilanpdf.BilanPDF
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.CorruptPdfException
import com.bilandesign.bilanpdf.DocumentClosedException
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.source.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfiumEngineTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sampleBytes(): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets
            .open("sample.pdf")
            .use { it.readBytes() }

    @Test
    fun opensRendersAndClosesLocalFile() {
        val file = File(context.filesDir, "sample-local.pdf")
        file.writeBytes(sampleBytes())

        val engine = PdfiumEngine(context)
        val document = BilanPDF.open(engine, DocumentSource.LocalFile(file))

        try {
            assertEquals(3, document.pageCount)
            assertNotNull(document.metadata())

            val first = document.pageInfo(0)
            val third = document.pageInfo(2)
            assertTrue(first.widthPoints > 0f)
            assertTrue(first.heightPoints > 0f)
            assertTrue(third.heightPoints != first.heightPoints)

            val result = document.renderPage(0, RenderOptions(200, 280))
            assertEquals(200, result.width)
            assertEquals(280, result.height)
            assertTrue(result is BitmapRenderResult)
            assertNotNull((result as BitmapRenderResult).bitmap)
        } finally {
            document.close()
        }

        assertTrue(document.isClosed)
    }

    @Test
    fun regionRenderMatchesTheFullRenderCrop() {
        val engine = PdfiumEngine(context)
        val document = BilanPDF.open(engine, DocumentSource.Bytes(sampleBytes()))

        try {
            val fullWidth = 600
            val info = document.pageInfo(0)
            val fullHeight = (fullWidth / info.widthPoints * info.heightPoints).toInt()

            val full = (document.renderPage(0, RenderOptions(fullWidth, fullHeight))
                as BitmapRenderResult).bitmap

            fun region(left: Int, top: Int, width: Int, height: Int): Bitmap =
                (document.renderPage(
                    0,
                    RenderOptions(
                        fullWidth,
                        fullHeight,
                        region = com.bilandesign.bilanpdf.engine.RenderRegion(left, top, width, height)
                    )
                ) as BitmapRenderResult).bitmap

            fun report(label: String, left: Int, top: Int, width: Int, height: Int) {
                val part = region(left, top, width, height)
                try {
                    var exact = 0
                    var total = 0
                    var diff = 0L
                    for (y in 5 until height - 5) {
                        for (x in 5 until width - 5) {
                            val expected = full.getPixel(left + x, top + y)
                            val actual = part.getPixel(x, y)
                            if (expected == actual) exact++
                            diff += kotlin.math.abs(
                                (expected and 0xFF) - (actual and 0xFF)
                            )
                            total++
                        }
                    }
                    val accuracy = exact.toDouble() / total
                    val meanDiff = diff.toDouble() / total
                    android.util.Log.i(
                        "PdfiumEngineTest",
                        "$label exact=${accuracy * 100}% meanDiff=$meanDiff"
                    )
                    // The same scale and integer offsets should give identical
                    // pixels; a few antialiased glyph edges differ because the
                    // page is transformed independently for each call.
                    assertTrue("$label exact=$accuracy", accuracy > 0.99)
                    assertTrue("$label meanDiff=$meanDiff", meanDiff < 1.0)
                } finally {
                    part.recycle()
                }
            }

            try {
                report("origin", 0, 0, 200, 160)
                report("right", 150, 0, 200, 160)
                report("down", 0, 120, 200, 160)
                report("both", 150, 120, 200, 160)
            } finally {
                full.recycle()
            }
        } finally {
            document.close()
        }
    }

    @Test
    fun readsPageLinks() {
        val engine = PdfiumEngine(context)
        val document = BilanPDF.open(engine, DocumentSource.Asset("link-test.pdf"))

        try {
            val links = document.links(0)
            assertEquals(1, links.size)
            val link = links.single()
            val info = document.pageInfo(0)
            android.util.Log.i(
                "PdfiumEngineTest",
                "links page=${info.widthPoints}x${info.heightPoints} $link"
            )
            assertEquals("https://example.com", link.uri)
            assertTrue(link.left in 0f..1f)
            assertTrue(link.top in 0f..1f)
            assertTrue(link.right > link.left)
            assertTrue(link.bottom > link.top)
        } finally {
            document.close()
        }
    }

    @Test
    fun repeatedOpenRenderCloseKeepsNativeMemoryBounded() {
        val engine = PdfiumEngine(context)
        val bytes = sampleBytes()
        val before = android.os.Debug.getNativeHeapAllocatedSize()

        repeat(50) {
            val document = BilanPDF.open(engine, DocumentSource.Bytes(bytes))
            assertEquals(3, document.pageCount)

            // Opening the same index several times must reuse the page.
            document.pageInfo(0)
            (document.renderPage(0, RenderOptions(160, 220)) as BitmapRenderResult)
                .bitmap.recycle()
            document.pageInfo(0)
            (document.renderPage(0, RenderOptions(160, 220)) as BitmapRenderResult)
                .bitmap.recycle()

            document.close()
        }

        val growth = android.os.Debug.getNativeHeapAllocatedSize() - before
        assertTrue("native heap grew by $growth bytes", growth < 64L * 1024 * 1024)
    }

    @Test
    fun corruptBytesAreRejectedBeforeTheEngine() {
        val engine = PdfiumEngine(context)
        assertThrows(CorruptPdfException::class.java) {
            BilanPDF.open(engine, DocumentSource.Bytes("definitely not a pdf".toByteArray()))
        }
        assertThrows(CorruptPdfException::class.java) {
            BilanPDF.open(engine, DocumentSource.Bytes(ByteArray(0)))
        }
    }

    @Test
    fun corruptFileIsRejectedBeforeTheEngine() {
        val engine = PdfiumEngine(context)
        val file = File(context.filesDir, "corrupt-local.pdf")
        file.writeBytes("definitely not a pdf".toByteArray())
        assertThrows(CorruptPdfException::class.java) {
            BilanPDF.open(engine, DocumentSource.LocalFile(file))
        }
    }

    @Test
    fun remoteUrlDownloadsAndOpensLocalFixture() {
        val engine = PdfiumEngine(context)
        val bytes = sampleBytes()
        java.net.ServerSocket(0).use { server ->
            val thread = Thread {
                try {
                    server.accept().use { socket ->
                        // Drain the request headers, then reply with the fixture.
                        val input = socket.getInputStream()
                        val buffer = ByteArray(4096)
                        var request = ""
                        while (!request.contains("\r\n\r\n")) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            request += String(buffer, 0, read, Charsets.ISO_8859_1)
                        }
                        val output = socket.getOutputStream()
                        val headers = "HTTP/1.1 200 OK\r\nContent-Type: application/pdf\r\n" +
                            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                        output.write(headers.toByteArray(Charsets.ISO_8859_1))
                        output.write(bytes)
                        output.flush()
                    }
                } catch (_: Exception) {
                }
            }
            thread.start()
            val url = "http://127.0.0.1:${server.localPort}/sample.pdf"
            val document = BilanPDF.open(engine, DocumentSource.RemoteUrl(url))
            try {
                thread.join(10_000)
                assertEquals(3, document.pageCount)
            } finally {
                document.close()
            }
        }
    }

    @Test
    fun remoteUrlRejectsNonHttpAndHttpErrors() {
        val engine = PdfiumEngine(context)
        assertThrows(IllegalArgumentException::class.java) {
            DocumentSource.RemoteUrl("file:///data/sample.pdf")
        }
        // Nothing listens on this port: a connect failure, clearly reported.
        assertThrows(BilanPdfException::class.java) {
            BilanPDF.open(
                engine,
                DocumentSource.RemoteUrl(
                    "http://127.0.0.1:1/sample.pdf",
                    connectTimeoutMs = 2_000,
                    readTimeoutMs = 2_000
                )
            )
        }
    }

    @Test
    fun opensFromBytesAndCloseIsIdempotent() {
        val engine = PdfiumEngine(context)
        val document = BilanPDF.open(engine, DocumentSource.Bytes(sampleBytes()))

        assertEquals(3, document.pageCount)

        document.close()
        document.close()

        assertTrue(document.isClosed)
        assertThrows(DocumentClosedException::class.java) { document.pageCount }
    }
}

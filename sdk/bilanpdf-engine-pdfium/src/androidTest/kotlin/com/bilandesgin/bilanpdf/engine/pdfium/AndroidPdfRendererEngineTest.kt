package com.bilandesgin.bilanpdf.engine.pdfium

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.DocumentPasswordException
import com.bilandesgin.bilanpdf.engine.BitmapRenderResult
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class AndroidPdfRendererEngineTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sampleBytes(): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets
            .open("sample.pdf")
            .use { it.readBytes() }

    private fun hasNonWhiteContent(result: BitmapRenderResult): Boolean {
        val bitmap = result.bitmap
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) {
                if (bitmap.getPixel(x, y) != android.graphics.Color.WHITE) return true
            }
        }
        return false
    }

    @Test
    fun opensRendersAndReportsMetadata() {
        val engine = AndroidPdfRendererEngine(context)
        val document = BilanPDF.open(engine, DocumentSource.Bytes(sampleBytes()))
        try {
            assertEquals(3, document.pageCount)
            val info = document.pageInfo(0)
            assertEquals(595f, info.widthPoints, 1f)
            assertEquals(842f, info.heightPoints, 1f)
            val rendered = document.renderPage(0, RenderOptions(300, 420))
            assertTrue(rendered is BitmapRenderResult)
            val result = rendered as BitmapRenderResult
            assertEquals(300, result.width)
            assertEquals(420, result.height)
            assertTrue("expected visible page content", hasNonWhiteContent(result))
            result.bitmap.recycle()
            assertNotNull(document.metadata())
        } finally {
            document.close()
        }
    }

    @Test
    fun readsLinksThroughPdfBox() {
        val engine = AndroidPdfRendererEngine(context)
        val document = BilanPDF.open(engine, DocumentSource.Asset("link-test.pdf"))
        try {
            assertEquals(3, document.pageCount)
            val links = document.links(0)
            assertEquals(1, links.size)
            val link = links.single()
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
    fun opensEncryptedDocumentAfterDecryption() {
        val encrypted = ByteArrayOutputStream().use { out ->
            PDDocument().use { document ->
                document.addPage(PDPage(PDRectangle(300f, 400f)))
                val policy = StandardProtectionPolicy(
                    "owner-secret",
                    "secret",
                    AccessPermission()
                )
                policy.encryptionKeyLength = 128
                document.protect(policy)
                document.save(out)
            }
            out.toByteArray()
        }
        val engine = AndroidPdfRendererEngine(context)
        assertThrows(DocumentPasswordException::class.java) {
            BilanPDF.open(engine, DocumentSource.Bytes(encrypted))
        }
        assertThrows(DocumentPasswordException::class.java) {
            BilanPDF.open(engine, DocumentSource.Bytes(encrypted), "wrong")
        }
        val document = BilanPDF.open(engine, DocumentSource.Bytes(encrypted), "secret")
        try {
            assertEquals(1, document.pageCount)
            val rendered = document.renderPage(0, RenderOptions(150, 200))
            assertEquals(150, rendered.width)
            assertEquals(200, rendered.height)
            (rendered as BitmapRenderResult).bitmap.recycle()
        } finally {
            document.close()
        }
    }
}

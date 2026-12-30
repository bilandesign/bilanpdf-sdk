package com.bilandesign.bilanpdf.engine.pdfium

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.BilanPDF
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.engine.RenderRegion
import com.bilandesign.bilanpdf.source.DocumentSource
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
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
    fun matchesPdfiumGeometryMetadataAndRegionRendering() {
        val bytes = ByteArrayOutputStream().use { out ->
            PDDocument().use { document ->
                val page = PDPage(PDRectangle(500f, 700f)).apply {
                    cropBox = PDRectangle(50f, 60f, 400f, 500f)
                    rotation = 90
                }
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.addRect(100f, 200f, 200f, 120f)
                    stream.fill()
                }
                document.documentInformation.apply {
                    title = "Engine parity"
                    author = "BilanDesign"
                    creationDate = java.util.Calendar.getInstance().apply {
                        timeInMillis = 1700000000000L
                    }
                }
                document.save(out)
            }
            out.toByteArray()
        }

        val pdfium = BilanPDF.open(PdfiumEngine(context), DocumentSource.Bytes(bytes))
        val android = BilanPDF.open(AndroidPdfRendererEngine(context), DocumentSource.Bytes(bytes))
        try {
            assertEquals(pdfium.pageCount, android.pageCount)
            val pdfiumInfo = pdfium.pageInfo(0)
            val androidInfo = android.pageInfo(0)
            Log.i(
                "EngineParity",
                "pdfium=${pdfiumInfo.widthPoints}x${pdfiumInfo.heightPoints} rot=${pdfiumInfo.rotation}; " +
                    "android=${androidInfo.widthPoints}x${androidInfo.heightPoints} rot=${androidInfo.rotation}"
            )
            assertEquals(pdfiumInfo.widthPoints, androidInfo.widthPoints, 1f)
            assertEquals(pdfiumInfo.heightPoints, androidInfo.heightPoints, 1f)

            val pdfiumMeta = pdfium.metadata()
            val androidMeta = android.metadata()
            assertEquals(pdfiumMeta.title, androidMeta.title)
            assertEquals(pdfiumMeta.author, androidMeta.author)
            assertEquals(pdfiumMeta.creationDate, androidMeta.creationDate)

            val fullPdfium = pdfium.renderPage(0, RenderOptions(200, 200)) as BitmapRenderResult
            val fullAndroid = android.renderPage(0, RenderOptions(200, 200)) as BitmapRenderResult
            assertEquals(200, fullPdfium.width)
            assertEquals(200, fullPdfium.height)
            assertEquals(200, fullAndroid.width)
            assertEquals(200, fullAndroid.height)
            assertTrue(hasNonWhiteContent(fullPdfium))
            assertTrue(hasNonWhiteContent(fullAndroid))
            fullPdfium.bitmap.recycle()
            fullAndroid.bitmap.recycle()

            val region = RenderRegion(30, 40, 100, 100)
            val regionPdfium = pdfium.renderPage(
                0,
                RenderOptions(200, 200, region = region)
            ) as BitmapRenderResult
            val regionAndroid = android.renderPage(
                0,
                RenderOptions(200, 200, region = region)
            ) as BitmapRenderResult
            assertEquals(100, regionPdfium.width)
            assertEquals(100, regionPdfium.height)
            assertEquals(100, regionAndroid.width)
            assertEquals(100, regionAndroid.height)
            regionPdfium.bitmap.recycle()
            regionAndroid.bitmap.recycle()

            val noAnnotations = android.renderPage(
                0,
                RenderOptions(200, 200, renderAnnotations = false)
            ) as BitmapRenderResult
            assertEquals(200, noAnnotations.width)
            assertEquals(200, noAnnotations.height)
            assertTrue(hasNonWhiteContent(noAnnotations))
            noAnnotations.bitmap.recycle()

            val noAnnotationsRegion = android.renderPage(
                0,
                RenderOptions(200, 200, renderAnnotations = false, region = region)
            ) as BitmapRenderResult
            assertEquals(100, noAnnotationsRegion.width)
            assertEquals(100, noAnnotationsRegion.height)
            noAnnotationsRegion.bitmap.recycle()
        } finally {
            pdfium.close()
            android.close()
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

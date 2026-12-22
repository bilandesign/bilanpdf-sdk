package com.bilandesgin.bilanpdf.viewer

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class BilanPdfPageViewTest {

    @Test
    fun rendersFirstPageAndNavigates() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext

        val file = File(context.filesDir, "viewer-sample.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }

        val document: BilanPdfDocument =
            BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))

        val renderedPage = AtomicReference<Int>()
        val error = AtomicReference<Throwable>()
        val firstRender = CountDownLatch(1)

        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
        }
        view.onPageRendered = { page ->
            renderedPage.set(page)
            firstRender.countDown()
        }
        view.onError = { error.set(it); firstRender.countDown() }

        instrumentation.runOnMainSync {
            view.setDocument(document)
            view.goToPage(0)
        }

        assertTrue("render timed out", firstRender.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        assertEquals(0, renderedPage.get())
        assertEquals(3, view.pageCount)

        val secondRender = CountDownLatch(1)
        view.onPageRendered = { page ->
            renderedPage.set(page)
            secondRender.countDown()
        }
        instrumentation.runOnMainSync { view.goToPage(2) }

        assertTrue("page change timed out", secondRender.await(15, TimeUnit.SECONDS))
        assertEquals(2, renderedPage.get())

        val rotatedRender = CountDownLatch(1)
        view.onPageRendered = { rotatedRender.countDown() }
        instrumentation.runOnMainSync { view.setRotation(90) }
        instrumentation.waitForIdleSync()

        assertEquals(90, view.rotation)
        assertEquals(null, error.get())

        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
    }
}

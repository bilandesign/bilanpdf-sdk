package com.github.barteksc.pdfviewer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.barteksc.pdfviewer.listener.OnLoadCompleteListener
import com.github.barteksc.pdfviewer.listener.OnPageChangeListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Uses the legacy AndroidPdfViewer API exactly as existing apps do, to prove
 * that only the dependency has to change.
 */
@RunWith(AndroidJUnit4::class)
class PDFViewCompatTest {

    @Test
    fun legacyApiWorksUnchanged() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = instrumentation.context.assets.open("sample.pdf").use { it.readBytes() }
        val loaded = CountDownLatch(1)
        var pages = -1
        var error: Throwable? = null
        lateinit var view: PDFView

        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromBytes(bytes)
                .defaultPage(0)
                .nightMode(false)
                .onPageChange(object : OnPageChangeListener {
                    override fun onPageChanged(page: Int, pageCount: Int) = Unit
                })
                .enableAnnotationRendering(true)
                .enableSwipe(true)
                .swipeHorizontal(false)
                .enableDoubletap(true)
                .autoSpacing(true)
                .fitEachPage(true)
                .pageSnap(false)
                .pageFling(true)
                .spacing(10)
                .onError { error = it }
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        pages = nbPages
                        loaded.countDown()
                    }
                })
                .load()
        }

        assertTrue("document did not load: $error", loaded.await(20, TimeUnit.SECONDS))
        assertEquals(3, pages)

        instrumentation.runOnMainSync {
            view.jumpTo(2, true)
            assertEquals(2, view.currentPage)
            assertEquals(3, view.pageCount)
            assertNotNull(view.getDocumentMeta())
            assertNotNull(view.getTableOfContents())
            view.recycle()
        }
    }
}

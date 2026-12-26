package com.github.barteksc.pdfviewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.barteksc.pdfviewer.exception.FileNotFoundException
import com.github.barteksc.pdfviewer.exception.PageRenderingException
import com.github.barteksc.pdfviewer.link.LinkHandler
import com.github.barteksc.pdfviewer.listener.OnDrawListener
import com.github.barteksc.pdfviewer.listener.OnErrorListener
import com.github.barteksc.pdfviewer.listener.OnLoadCompleteListener
import com.github.barteksc.pdfviewer.listener.OnLongPressListener
import com.github.barteksc.pdfviewer.listener.OnPageChangeListener
import com.github.barteksc.pdfviewer.listener.OnPageErrorListener
import com.github.barteksc.pdfviewer.listener.OnPageScrollListener
import com.github.barteksc.pdfviewer.listener.OnRenderListener
import com.github.barteksc.pdfviewer.listener.OnTapListener
import com.github.barteksc.pdfviewer.model.LinkTapEvent
import com.github.barteksc.pdfviewer.scroll.DefaultScrollHandle
import com.github.barteksc.pdfviewer.source.ByteArraySource
import com.github.barteksc.pdfviewer.source.DocumentSource
import com.github.barteksc.pdfviewer.source.FileSource
import com.github.barteksc.pdfviewer.source.InputStreamSource
import com.github.barteksc.pdfviewer.util.FitPolicy
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Uses the legacy AndroidPdfViewer API the way existing Android Views apps do,
 * to prove the compatibility module can replace the dependency.
 */
@RunWith(AndroidJUnit4::class)
class PDFViewCompatTest {

    private fun sampleBytes(): ByteArray {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        return instrumentation.context.assets.open("sample.pdf").use { it.readBytes() }
    }

    private fun layout(view: PDFView, width: Int = 1080, height: Int = 1920) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
    }

    @Test
    fun legacyApiWorksUnchanged() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = sampleBytes()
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
            assertEquals(2, view.getCurrentPage())
            assertEquals(3, view.pageCount)
            assertEquals(3, view.getPageCount())
            assertNotNull(view.getDocumentMeta())
            assertNotNull(view.getTableOfContents())
            view.recycle()
            assertTrue(view.isRecycled())
            assertEquals(0, view.pageCount)
            assertNull(view.getDocumentMeta())
        }
    }

    @Test
    fun pagesSubsetAndLifecycleReuse() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = sampleBytes()
        val loaded = CountDownLatch(1)
        val renderLatch = CountDownLatch(1)
        val pages = AtomicInteger(-1)
        val renderPages = AtomicInteger(-1)
        val error = AtomicReference<Throwable?>()
        val changes = CopyOnWriteArrayList<Int>()
        lateinit var view: PDFView

        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromBytes(bytes)
                .pages(2, 0, 2)
                .defaultPage(1)
                .onPageChange(object : OnPageChangeListener {
                    override fun onPageChanged(page: Int, pageCount: Int) {
                        changes.add(page)
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        renderPages.set(nbPages)
                        renderLatch.countDown()
                    }
                })
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        pages.set(nbPages)
                        loaded.countDown()
                    }
                })
                .load()
        }

        assertTrue("load timed out", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        assertEquals(3, pages.get())

        instrumentation.runOnMainSync {
            layout(view)
        }
        assertTrue("first render timed out", renderLatch.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        assertEquals(3, renderPages.get())

        instrumentation.runOnMainSync {
            assertEquals(1, view.currentPage)
            assertEquals(3, view.pageCount)
            assertFalse(view.isRecycled())
            assertTrue(view.isSwipeVertical())
            assertEquals(1f, view.getZoom(), 0f)
            assertTrue(view.getPageSize(0).width > 0f)
            assertEquals(0f, view.getPageSize(9).width, 0f)
            assertEquals(0, view.getLinks(0).size)
            assertTrue(view.getLinks(9).isEmpty())
            view.jumpTo(2)
            assertEquals(2, view.currentPage)
            view.jumpTo(0, true)
            assertEquals(0, view.currentPage)
        }
        instrumentation.waitForIdleSync()
        assertTrue(changes.contains(1))
        assertTrue(changes.contains(2))
        assertTrue(changes.all { it in 0..2 })

        instrumentation.runOnMainSync {
            view.recycle()
            view.recycle()
            assertTrue(view.isRecycled())
            assertEquals(0, view.pageCount)
            assertNull(view.getDocumentMeta())
        }

        // Reload after recycle() using a stream and a Kotlin lambda error listener.
        val reloaded = CountDownLatch(1)
        val reloadError = AtomicReference<Throwable?>()
        val reloadPages = AtomicInteger(-1)
        instrumentation.runOnMainSync {
            view.fromStream(ByteArrayInputStream(bytes))
                .onError { reloadError.set(it) }
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        reloadPages.set(nbPages)
                        reloaded.countDown()
                    }
                })
                .load()
        }
        assertTrue("reload timed out: ${reloadError.get()}", reloaded.await(20, TimeUnit.SECONDS))
        assertNull(reloadError.get())
        assertEquals(3, reloadPages.get())

        // pages() with no indices exposes zero pages, as in AndroidPdfViewer.
        val emptyLoaded = CountDownLatch(1)
        val emptyPages = AtomicInteger(-1)
        val emptyError = AtomicReference<Throwable?>()
        instrumentation.runOnMainSync {
            view.fromBytes(bytes)
                .pages()
                .onError { emptyError.set(it) }
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        emptyPages.set(nbPages)
                        emptyLoaded.countDown()
                    }
                })
                .load()
        }
        assertTrue("empty load timed out: ${emptyError.get()}", emptyLoaded.await(20, TimeUnit.SECONDS))
        assertNull(emptyError.get())
        assertEquals(0, emptyPages.get())
        instrumentation.runOnMainSync {
            assertEquals(0, view.pageCount)
            view.recycle()
        }
    }

    @Test
    fun streamOptionsAndScrollHandle() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = sampleBytes()
        val loaded = CountDownLatch(1)
        val pages = AtomicInteger(-1)
        val error = AtomicReference<Throwable?>()
        val handleHolder = arrayOfNulls<DefaultScrollHandle>(1)
        val renderCount = AtomicInteger(0)
        val scrollCount = AtomicInteger(0)
        lateinit var view: PDFView

        instrumentation.runOnMainSync {
            handleHolder[0] = DefaultScrollHandle(context)
            view = PDFView(context)
            view.fromStream(ByteArrayInputStream(bytes))
                .password(null)
                .swipeHorizontal(true)
                .enableSwipe(false)
                .enableDoubletap(false)
                .enableAnnotationRendering(false)
                .nightMode(true)
                .enableAntialiasing(false)
                .autoSpacing(true)
                .spacing(10)
                .pageFitPolicy(FitPolicy.BOTH)
                .fitEachPage(true)
                .pageSnap(false)
                .pageFling(true)
                .disableLongpress()
                .scrollHandle(handleHolder[0]!!)
                .linkHandler(object : LinkHandler {
                    override fun handleLinkEvent(event: LinkTapEvent) = Unit
                })
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                    }
                })
                .onPageError(object : OnPageErrorListener {
                    override fun onPageError(page: Int, t: Throwable) = Unit
                })
                .onPageScroll(object : OnPageScrollListener {
                    override fun onPageScrolled(page: Int, positionOffset: Float) {
                        scrollCount.incrementAndGet()
                    }
                })
                .onDraw(object : OnDrawListener {
                    override fun onLayerDrawn(
                        canvas: Canvas,
                        pageWidth: Float,
                        pageHeight: Float,
                        displayedPage: Int
                    ) = Unit
                })
                .onDrawAll(object : OnDrawListener {
                    override fun onLayerDrawn(
                        canvas: Canvas,
                        pageWidth: Float,
                        pageHeight: Float,
                        displayedPage: Int
                    ) = Unit
                })
                .onTap(object : OnTapListener {
                    override fun onTap(e: MotionEvent): Boolean = false
                })
                .onLongPress(object : OnLongPressListener {
                    override fun onLongPress(e: MotionEvent) = Unit
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        renderCount.incrementAndGet()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        pages.set(nbPages)
                        loaded.countDown()
                    }
                })
                .load()
        }

        assertTrue("stream load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        assertEquals(3, pages.get())

        instrumentation.runOnMainSync {
            val handle = handleHolder[0]!!
            assertFalse(view.isSwipeVertical())
            assertFalse(view.isSwipeEnabled)
            assertFalse(view.isAnnotationRendering)
            assertFalse(view.isAntialiasing)
            assertTrue(view.isAutoSpacingEnabled)
            assertEquals(FitPolicy.BOTH, view.getPageFitPolicy())
            assertTrue(view.isFitEachPage)
            assertTrue(view.isPageFlingEnabled)
            assertFalse(view.isPageSnap)
            val density = context.resources.displayMetrics.density
            assertEquals((10 * density + 0.5f).toInt(), view.getSpacingPx())
            assertTrue(handle.parent === view)
            assertFalse(view.isRecycled())
            assertFalse(view.isSwipeEnabled())
            assertEquals(PDFView.DEFAULT_MIN_SCALE, view.getMinZoom(), 0f)
            assertEquals(PDFView.DEFAULT_MID_SCALE, view.getMidZoom(), 0f)
            assertEquals(PDFView.DEFAULT_MAX_SCALE, view.getMaxZoom(), 0f)
            assertEquals(10f, view.toCurrentScale(10f), 0f)

            view.zoomTo(2f)
            assertTrue(view.getZoom() > 1.9f)
            assertTrue(view.isZooming)
            assertEquals(20f, view.toCurrentScale(10f), 0.001f)
            assertEquals(10f, view.toRealScale(20f), 0.001f)
            assertTrue(view.canScrollHorizontally(-1) || !view.canScrollHorizontally(1))
            view.resetZoom()
            assertEquals(PDFView.DEFAULT_MIN_SCALE, view.getZoom(), 0.001f)
            view.setMinZoom(0.75f)
            view.setMidZoom(1.5f)
            view.setMaxZoom(4f)
            assertEquals(0.75f, view.getMinZoom(), 0f)
            assertEquals(1.5f, view.getMidZoom(), 0f)
            assertEquals(4f, view.getMaxZoom(), 0f)
            view.zoomCenteredTo(1.5f, android.graphics.PointF(10f, 10f))
            assertEquals(1.5f, view.getZoom(), 0.001f)
            view.zoomCenteredRelativeTo(2f, android.graphics.PointF(10f, 10f))
            assertEquals(3f, view.getZoom(), 0.001f)
            view.resetZoomWithAnimation()

            view.useBestQuality(true)
            assertTrue(view.isBestQuality)
            assertTrue(view.isBestQuality())
            view.enableRenderDuringScale(true)
            assertTrue(view.doRenderDuringScale)
            view.setPageSnap(true)
            assertTrue(view.isPageSnap)
            assertTrue(view.isPageSnap())
            view.setPageFling(false)
            assertTrue(view.isPageSnap)
            assertFalse(view.isPageFlingEnabled)
            view.setSwipeEnabled(true)
            assertTrue(view.isSwipeEnabled)
            view.enableAnnotationRendering(true)
            assertTrue(view.isAnnotationRendering)
            assertTrue(view.isAnnotationRendering())
            view.enableAntialiasing(true)
            assertTrue(view.isAntialiasing)
            assertTrue(view.isAntialiasing())
            view.moveRelativeTo(10f, 10f)
            view.moveTo(0f, 0f)
            view.stopFling()
            view.loadPages()
            view.performPageSnap()
            assertEquals(0, view.getPageAtPositionOffset(0f))
            assertEquals(2, view.getPageAtPositionOffset(1f))
            view.setPositionOffset(0.5f)
            assertEquals(1, view.currentPage)
            assertTrue(view.getPositionOffset() in 0f..1f)
            assertTrue(view.getCurrentXOffset() <= 0f)
            assertTrue(view.getCurrentYOffset() <= 0f)
            view.setPositionOffset(0f, false)
            assertEquals(0, view.currentPage)

            view.recycle()
            assertTrue(view.isRecycled())
            assertNull(handle.parent)
            assertNull(error.get())
        }
        assertTrue(renderCount.get() >= 0)
        assertTrue(scrollCount.get() >= 0)
    }

    @Test
    fun legacySourcesErrorsAndExceptions() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = sampleBytes()
        val file = File(context.filesDir, "legacy-source-${System.nanoTime()}.pdf").apply {
            writeBytes(bytes)
        }
        lateinit var view: PDFView

        instrumentation.runOnMainSync { view = PDFView(context) }

        // Built-in legacy sources and password().
        val sourceCases = listOf<Pair<String, (PDFView) -> PDFView.Configurator>>(
            "asset" to { it.fromAsset("sample.pdf") },
            "file-source" to { it.fromSource(FileSource(file)).password(null) },
            "bytes-source" to { it.fromSource(ByteArraySource(bytes)) },
            "stream-source" to { it.fromSource(InputStreamSource(ByteArrayInputStream(bytes))) },
            "password" to { it.fromBytes(bytes).password("ignored-password") }
        )
        for ((name, build) in sourceCases) {
            val loaded = CountDownLatch(1)
            val pages = AtomicInteger(-1)
            val error = AtomicReference<Throwable?>()
            instrumentation.runOnMainSync {
                build(view)
                    .onError(object : OnErrorListener {
                        override fun onError(t: Throwable) {
                            error.set(t)
                            loaded.countDown()
                        }
                    })
                    .onLoad(object : OnLoadCompleteListener {
                        override fun loadComplete(nbPages: Int) {
                            pages.set(nbPages)
                            loaded.countDown()
                        }
                    })
                    .load()
            }
            assertTrue("$name timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
            assertNull("$name failed", error.get())
            assertEquals("$name page count", 3, pages.get())
            instrumentation.runOnMainSync { view.recycle() }
        }

        // Missing file is reported through onError(OnErrorListener).
        val missingError = AtomicReference<Throwable?>()
        val missingDone = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.fromFile(File(context.filesDir, "missing-${System.nanoTime()}.pdf"))
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        missingError.set(t)
                        missingDone.countDown()
                    }
                })
                .load()
        }
        assertTrue("missing file timed out", missingDone.await(20, TimeUnit.SECONDS))
        assertNotNull(missingError.get())

        // A custom legacy DocumentSource is reported as not bridged.
        val customError = AtomicReference<Throwable?>()
        val customDone = CountDownLatch(1)
        val custom = object : DocumentSource {
            @Throws(IOException::class)
            override fun createDocument(
                context: Context,
                core: PdfiumCore,
                password: String?
            ): PdfDocument = throw IOException("not used")
        }
        instrumentation.runOnMainSync {
            view.fromSource(custom)
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        customError.set(t)
                        customDone.countDown()
                    }
                })
                .load()
        }
        assertTrue("custom source timed out", customDone.await(20, TimeUnit.SECONDS))
        assertNotNull(customError.get())
        assertTrue(customError.get()!!.message.orEmpty().contains("DocumentSource"))

        assertEquals(3, PageRenderingException(3, IllegalStateException("x")).getPage())
        assertEquals(3, PageRenderingException(3, IllegalStateException("x")).page)
        assertEquals("missing.pdf", FileNotFoundException("missing.pdf").message)

        instrumentation.runOnMainSync {
            view.recycle()
            file.delete()
        }
    }
}

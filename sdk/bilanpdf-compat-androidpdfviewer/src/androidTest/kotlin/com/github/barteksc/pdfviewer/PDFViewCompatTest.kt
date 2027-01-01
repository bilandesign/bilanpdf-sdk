package com.github.barteksc.pdfviewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.github.barteksc.pdfviewer.exception.FileNotFoundException
import com.github.barteksc.pdfviewer.exception.PageRenderingException
import com.github.barteksc.pdfviewer.link.DefaultLinkHandler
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
import com.github.barteksc.pdfviewer.listener.Callbacks
import com.github.barteksc.pdfviewer.model.LinkTapEvent
import com.github.barteksc.pdfviewer.model.PagePart
import com.github.barteksc.pdfviewer.scroll.DefaultScrollHandle
import com.github.barteksc.pdfviewer.scroll.ScrollHandle
import com.github.barteksc.pdfviewer.source.AssetSource
import com.github.barteksc.pdfviewer.source.ByteArraySource
import com.github.barteksc.pdfviewer.source.DocumentSource
import com.github.barteksc.pdfviewer.source.FileSource
import com.github.barteksc.pdfviewer.source.InputStreamSource
import com.github.barteksc.pdfviewer.source.UriSource
import com.github.barteksc.pdfviewer.util.ArrayUtils
import com.github.barteksc.pdfviewer.util.Constants
import com.github.barteksc.pdfviewer.util.FileUtils
import com.github.barteksc.pdfviewer.util.FitPolicy
import com.github.barteksc.pdfviewer.util.MathUtils
import com.github.barteksc.pdfviewer.util.PageSizeCalculator
import com.github.barteksc.pdfviewer.util.Util
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import com.shockwave.pdfium.util.Size
import org.junit.Assert.assertArrayEquals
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
import java.util.concurrent.LinkedBlockingQueue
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

    private fun doubleTap(view: View, x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        fun send(action: Int, offset: Long) {
            val event = MotionEvent.obtain(downTime, downTime + offset, action, x, y, 0)
            try {
                view.dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
        send(MotionEvent.ACTION_DOWN, 0)
        send(MotionEvent.ACTION_UP, 20)
        send(MotionEvent.ACTION_DOWN, 120)
        send(MotionEvent.ACTION_UP, 140)
    }

    private fun tap(view: View, x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(downTime, downTime + 30, MotionEvent.ACTION_UP, x, y, 0)
        try {
            view.dispatchTouchEvent(down)
            view.dispatchTouchEvent(up)
        } finally {
            down.recycle()
            up.recycle()
        }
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
            assertEquals(Util.getDP(context, 10), view.getSpacingPx())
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
            assertFalse(view.canScrollHorizontally(-1))
            assertTrue(view.canScrollHorizontally(1))
            assertFalse(view.canScrollVertically(-1))
            assertTrue(view.canScrollVertically(1))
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
            assertEquals(0.75f, view.getZoom(), 0.001f)

            // Legacy zoomTo does not clamp to minZoom/maxZoom; zoomCenteredTo does.
            view.setMaxZoom(2f)
            view.zoomTo(3f)
            assertEquals(3f, view.getZoom(), 0.001f)
            view.setMinZoom(1.25f)
            view.zoomTo(0.5f)
            assertEquals(0.5f, view.getZoom(), 0.001f)
            // Invalid legacy zoom values are ignored instead of throwing.
            view.zoomTo(0f)
            assertEquals(0.5f, view.getZoom(), 0.001f)
            view.zoomTo(-2f)
            assertEquals(0.5f, view.getZoom(), 0.001f)
            view.zoomTo(Float.NaN)
            assertEquals(0.5f, view.getZoom(), 0.001f)
            view.zoomCenteredTo(3f, android.graphics.PointF(10f, 10f))
            assertEquals(2f, view.getZoom(), 0.001f)
            view.setMinZoom(0.75f)
            view.setMaxZoom(4f)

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

        // A failing custom legacy DocumentSource is reported through onError.
        val customError = AtomicReference<Throwable?>()
        val customDone = CountDownLatch(1)
        val custom = object : DocumentSource {
            @Throws(IOException::class)
            override fun createDocument(
                context: Context,
                core: PdfiumCore,
                password: String?
            ): PdfDocument = throw IOException("custom source failure")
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

    @Test
    fun customDocumentSourceIsBridged() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val linkBytes = context.assets.open("link-test.pdf").use { it.readBytes() }
        lateinit var view: PDFView
        instrumentation.runOnMainSync { view = PDFView(context) }

        var receivedPassword: String? = null
        var receivedContext: Context? = null
        val custom = object : DocumentSource {
            @Throws(IOException::class)
            override fun createDocument(
                context: Context,
                core: PdfiumCore,
                password: String?
            ): PdfDocument {
                receivedContext = context
                receivedPassword = password
                return core.newDocument(linkBytes)
            }
        }

        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val pages = AtomicInteger(-1)
        val error = AtomicReference<Throwable?>()
        instrumentation.runOnMainSync {
            view.fromSource(custom)
                .password("custom-pass")
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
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

        assertTrue("custom source load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        assertEquals(3, pages.get())
        assertEquals("custom-pass", receivedPassword)
        assertTrue(receivedContext === context.applicationContext)

        instrumentation.runOnMainSync { layout(view) }
        assertTrue("custom source render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync {
            assertNotNull(view.getDocumentMeta())
            assertNotNull(view.getTableOfContents())
            val links = view.getLinks(0)
            assertEquals(1, links.size)
            assertEquals("https://example.com", links.single().uri)
            assertEquals(3, view.pageCount)
            view.recycle()
        }

        // Legacy PdfPasswordException from a custom source maps to BilanPDF's
        // DocumentPasswordException, the same error type the built-ins report.
        val passwordError = AtomicReference<Throwable?>()
        val passwordDone = CountDownLatch(1)
        val locked = object : DocumentSource {
            @Throws(IOException::class)
            override fun createDocument(
                context: Context,
                core: PdfiumCore,
                password: String?
            ): PdfDocument = throw com.shockwave.pdfium.PdfPasswordException("locked")
        }
        instrumentation.runOnMainSync {
            view.fromSource(locked)
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        passwordError.set(t)
                        passwordDone.countDown()
                    }
                })
                .load()
        }
        assertTrue("password error timed out", passwordDone.await(20, TimeUnit.SECONDS))
        assertTrue(
            "expected DocumentPasswordException, got ${passwordError.get()}",
            passwordError.get() is DocumentPasswordException
        )
        instrumentation.runOnMainSync { view.recycle() }
    }

    @Test
    fun encryptedPdfPasswordHandling() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        lateinit var view: PDFView
        instrumentation.runOnMainSync { view = PDFView(context) }

        // Wrong and missing passwords fail through onError without loading pages.
        for ((name, password) in listOf<Pair<String, String?>>(
            "wrong-password" to "not-the-password",
            "missing-password" to null
        )) {
            val done = CountDownLatch(1)
            val failure = AtomicReference<Throwable?>()
            val pages = AtomicInteger(-1)
            instrumentation.runOnMainSync {
                var configurator = view.fromAsset("encrypted.pdf")
                if (password != null) configurator = configurator.password(password)
                configurator
                    .onError(object : OnErrorListener {
                        override fun onError(t: Throwable) {
                            failure.set(t)
                            done.countDown()
                        }
                    })
                    .onLoad(object : OnLoadCompleteListener {
                        override fun loadComplete(nbPages: Int) {
                            pages.set(nbPages)
                            done.countDown()
                        }
                    })
                    .load()
            }
            assertTrue("$name timed out", done.await(20, TimeUnit.SECONDS))
            assertTrue(
                "$name reported ${failure.get()} instead of a password error",
                failure.get() is DocumentPasswordException
            )
            assertEquals("$name should not deliver pages", -1, pages.get())
            instrumentation.runOnMainSync {
                assertTrue(view.isRecycled())
                view.recycle()
            }
        }

        // The same view opens the encrypted fixture once the correct password is supplied.
        val loaded = CountDownLatch(1)
        val pages = AtomicInteger(-1)
        val error = AtomicReference<Throwable?>()
        instrumentation.runOnMainSync {
            view.fromAsset("encrypted.pdf")
                .password("bilan-secret")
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
        assertTrue("encrypted load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        assertEquals(3, pages.get())
        instrumentation.runOnMainSync {
            assertFalse(view.isRecycled())
            assertEquals("BilanPDF encrypted compat fixture", view.getDocumentMeta()?.title)
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun linkFixtureReportsLinksAndDispatchesTap() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val tapped = CountDownLatch(1)
        val pages = AtomicInteger(-1)
        val error = AtomicReference<Throwable?>()
        val tapEvent = AtomicReference<LinkTapEvent?>()
        lateinit var view: PDFView

        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("link-test.pdf")
                .linkHandler(object : LinkHandler {
                    override fun handleLinkEvent(event: LinkTapEvent) {
                        tapEvent.set(event)
                        tapped.countDown()
                    }
                })
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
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

        assertTrue("link fixture load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        assertEquals(3, pages.get())

        instrumentation.runOnMainSync { layout(view) }
        assertTrue("link fixture render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())

        var tapX = 0f
        var tapY = 0f
        instrumentation.runOnMainSync {
            // The page size changes when the bitmap arrives; lay out again before hit testing.
            layout(view)
            val links = view.getLinks(0)
            assertEquals(1, links.size)
            val link = links.single()
            assertEquals("https://example.com", link.uri)
            assertNull(link.destPageIdx)
            val rect = link.bounds
            assertEquals(50f, rect.left, 1f)
            assertEquals(122f, rect.top, 1f)
            assertEquals(150f, rect.right, 1f)
            assertEquals(142f, rect.bottom, 1f)

            val pageSize = view.getPageSize(0)
            // fitEachPage is false by default in AndroidPdfViewer: every page
            // is scaled by viewportWidth / originalMaxWidth. Page 0 is 595 pt
            // wide, the widest page is 612 pt, so 1080 * 595 / 612 = 1050 px.
            assertEquals(1050f, pageSize.width, 1f)
            assertEquals(1485f, pageSize.height, 1f)
            tapX = (rect.centerX() / 595f) * pageSize.width
            tapY = (rect.centerY() / 842f) * pageSize.height
        }

        instrumentation.runOnMainSync {
            val downTime = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, tapX, tapY, 0)
            val up = MotionEvent.obtain(downTime, downTime + 30, MotionEvent.ACTION_UP, tapX, tapY, 0)
            try {
                view.dispatchTouchEvent(down)
                view.dispatchTouchEvent(up)
            } finally {
                down.recycle()
                up.recycle()
            }
        }
        assertTrue("link tap not dispatched: ${error.get()}", tapped.await(5, TimeUnit.SECONDS))
        assertNull(error.get())
        val event = tapEvent.get()
        assertNotNull(event)
        assertEquals("https://example.com", event!!.link.uri)
        assertNull(event.link.destPageIdx)
        assertEquals(tapX, event.originalX, 1f)
        assertEquals(tapY, event.originalY, 1f)
        val mapped = event.mappedLinkRect
        assertTrue(mapped.left < mapped.right)
        assertTrue(mapped.top < mapped.bottom)
        assertTrue(event.originalX in mapped.left..mapped.right)
        assertTrue(event.originalY in mapped.top..mapped.bottom)

        // DefaultLinkHandler jumps to an internal destination present in the pages list.
        instrumentation.runOnMainSync {
            val internal = PdfDocument.Link(RectF(), 2, null)
            DefaultLinkHandler(view).handleLinkEvent(
                LinkTapEvent(0f, 0f, 0f, 0f, RectF(), internal)
            )
            assertEquals(2, view.currentPage)
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun layoutOptionsRtlAndQualityFlagsAreHonoured() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("mixed-sizes.pdf")
                .pageFitPolicy(FitPolicy.WIDTH)
                .fitEachPage(false)
                .autoSpacing(true)
                .spacing(10)
                .rtl(true)
                .pageSnap(true)
                .pageFling(false)
                .enableAntialiasing(false)
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .load()
        }
        assertTrue("load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync { layout(view) }
        assertTrue("render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())

        instrumentation.runOnMainSync {
            // Re-layout after the page metrics pass so sizes reflect the real layout.
            layout(view)
            assertFalse(view.isFitEachPage)
            assertTrue(view.isAutoSpacingEnabled)
            assertEquals(Util.getDP(context, 10), view.spacingPx)
            assertTrue(view.isPageSnap)
            assertFalse(view.isPageFlingEnabled)
            assertTrue(view.isRtlEnabled())
            assertFalse(view.isAntialiasing)

            // fitEachPage=false scales every page by viewportWidth / max width:
            // max width is 400 pt -> 2.7x; pages are (200x400), (400x200), (200x200).
            assertEquals(540f, view.getPageSize(0).width, 1f)
            assertEquals(1080f, view.getPageSize(0).height, 1f)
            assertEquals(1080f, view.getPageSize(1).width, 1f)
            assertEquals(540f, view.getPageSize(1).height, 1f)
            assertEquals(540f, view.getPageSize(2).width, 1f)
            assertEquals(540f, view.getPageSize(2).height, 1f)

            view.enableAntialiasing(true)
            assertTrue(view.isAntialiasing)
            view.setPageSnap(false)
            view.setPageFling(true)
            assertFalse(view.isPageSnap)
            assertTrue(view.isPageFlingEnabled)
            view.useBestQuality(true)
            assertTrue(view.isBestQuality)
            view.enableRenderDuringScale(true)
            assertTrue(view.doRenderDuringScale)
            view.enableRenderDuringScale(false)
            assertFalse(view.doRenderDuringScale)

            // Double tap follows AndroidPdfViewer's mid -> max -> min cycle.
            view.zoomTo(PDFView.DEFAULT_MIN_SCALE)
            layout(view)
            doubleTap(view, 540f, 480f)
            assertEquals(PDFView.DEFAULT_MID_SCALE, view.getZoom(), 0.01f)
            doubleTap(view, 540f, 480f)
            assertEquals(PDFView.DEFAULT_MAX_SCALE, view.getZoom(), 0.01f)
            doubleTap(view, 540f, 480f)
            assertEquals(PDFView.DEFAULT_MIN_SCALE, view.getZoom(), 0.01f)
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun drawCallbacksAndContinuousPositionOffset() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val drawPages = CopyOnWriteArrayList<Int>()
        val drawAllPages = CopyOnWriteArrayList<Int>()
        val drawSizes = CopyOnWriteArrayList<Triple<Int, Float, Float>>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("sample.pdf")
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .onDraw(object : OnDrawListener {
                    override fun onLayerDrawn(
                        canvas: Canvas,
                        pageWidth: Float,
                        pageHeight: Float,
                        pageNr: Int
                    ) {
                        drawPages.add(pageNr)
                        drawSizes.add(Triple(pageNr, pageWidth, pageHeight))
                    }
                })
                .onDrawAll(object : OnDrawListener {
                    override fun onLayerDrawn(
                        canvas: Canvas,
                        pageWidth: Float,
                        pageHeight: Float,
                        pageNr: Int
                    ) {
                        drawAllPages.add(pageNr)
                    }
                })
                .load()
        }
        assertTrue("load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync { layout(view) }
        assertTrue("render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())

        instrumentation.runOnMainSync {
            // The detached view has no window-driven draw pass.
            val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            try {
                view.draw(canvas)
            } finally {
                bitmap.recycle()
            }
        }
        assertTrue("onDraw not called: $drawPages", drawPages.contains(0))
        assertTrue("onDrawAll not called: $drawAllPages", drawAllPages.contains(0))
        // sample.pdf page 0 is 595x842 pt and max width is 612 pt, so at
        // fitEachPage=false it is drawn at 1050x1485 px.
        val page0 = drawSizes.first { it.first == 0 }
        assertEquals(1050f, page0.second, 2f)
        assertEquals(1485f, page0.third, 2f)

        instrumentation.runOnMainSync {
            // sample.pdf fit-width heights: 1485, 1397, 2117 -> 4999 px document
            // in a 1920 px viewport, max scroll 3079 px. Offset 770 px at
            // progress 0.25 puts the viewport centre (1730 px) in page 1.
            assertEquals(0f, view.getPositionOffset(), 0.001f)
            assertEquals(0, view.getCurrentPage())
            view.setPositionOffset(0.25f, false)
            assertEquals(0.25f, view.getPositionOffset(), 0.01f)
            assertEquals(1, view.getCurrentPage())
            view.setPositionOffset(1f, false)
            assertEquals(1f, view.getPositionOffset(), 0.01f)
            assertEquals(2, view.getCurrentPage())
            assertEquals(2, view.getPageAtPositionOffset(1f))
            assertEquals(0, view.getPageAtPositionOffset(0f))
            view.setPositionOffset(0f, false)
            assertEquals(0f, view.getPositionOffset(), 0.01f)
            assertEquals(0, view.getCurrentPage())
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun linkCoordinatesScaleWithZoomAndScroll() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val zoomReady = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val events = LinkedBlockingQueue<LinkTapEvent>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("link-test.pdf")
                .linkHandler(object : LinkHandler {
                    override fun handleLinkEvent(event: LinkTapEvent) {
                        events.add(event)
                    }
                })
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                        zoomReady.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .load()
        }
        assertTrue("link load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync { layout(view) }
        assertTrue("link render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())

        instrumentation.runOnMainSync {
            layout(view)
            view.zoomTo(2f)
            view.inner.onPageReady = { page -> if (page == 0) zoomReady.countDown() }
            layout(view)
        }
        assertTrue("zoom render timed out: ${error.get()}", zoomReady.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.waitForIdleSync()

        var tapX = 0f
        var tapY = 0f
        instrumentation.runOnMainSync {
            // Re-layout after the metrics pass; locate the drawn page frame
            // because a zoomed page can be panned on both axes. The item root
            // holds the page frame directly (no inner scroll container).
            layout(view)
            val item = view.inner.getChildAt(0) as ViewGroup
            val frame = item.getChildAt(0) as ViewGroup
            val pageLeft = item.left + frame.left + frame.translationX
            val pageTop = item.top + frame.top + frame.translationY
            // Link bounds are (50,122)-(150,142) on a 595x842 pt page; tap the
            // link centre. At zoom 2 that page frame is 2100x2970 px.
            assertEquals(2100f, frame.width.toFloat(), 1f)
            assertEquals(2970f, frame.height.toFloat(), 1f)
            tapX = pageLeft + (100f / 595f) * frame.width
            tapY = pageTop + (132f / 842f) * frame.height
            tap(view, tapX, tapY)
        }
        val first = events.poll(5, TimeUnit.SECONDS)
        assertNotNull("zoom link tap not dispatched", first)
        assertEquals(tapX, first!!.originalX, 1f)
        assertEquals(tapY, first.originalY, 1f)
        val firstRect = RectF(first.mappedLinkRect)
        // In document space the link is 100/595*2100 = 352.94 by
        // 20/842*2970 = 70.55 px and starts at origin (30, 0).
        assertEquals(352.94f, firstRect.width(), 1.5f)
        assertEquals(70.55f, firstRect.height(), 1.5f)
        assertEquals(30f + (50f / 595f) * 2100f, firstRect.left, 1.5f)
        assertEquals(0f + (122f / 842f) * 2970f, firstRect.top, 1.5f)
        assertEquals(firstRect.centerX(), first.documentX, 1.5f)
        assertEquals(firstRect.centerY(), first.documentY, 1.5f)

        // After scrolling 100 px down, the same view-space tap moves with the
        // content, while document coordinates and the mapped rect stay put.
        instrumentation.runOnMainSync { view.moveTo(0f, -100f) }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertEquals(-100f, view.getCurrentYOffset(), 2f)
            tap(view, tapX, tapY - 100f)
        }
        val second = events.poll(5, TimeUnit.SECONDS)
        assertNotNull("scrolled link tap not dispatched", second)
        assertEquals(tapX, second!!.originalX, 1f)
        assertEquals(tapY - 100f, second.originalY, 1f)
        assertEquals(first.documentX, second.documentX, 1.5f)
        assertEquals(first.documentY, second.documentY, 1.5f)
        assertEquals(first.mappedLinkRect.left, second.mappedLinkRect.left, 1f)
        assertEquals(first.mappedLinkRect.top, second.mappedLinkRect.top, 1f)
        assertEquals(first.mappedLinkRect.right, second.mappedLinkRect.right, 1f)
        assertEquals(first.mappedLinkRect.bottom, second.mappedLinkRect.bottom, 1f)

        instrumentation.runOnMainSync {
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun legacyUtilityTypesAreCallableFromKotlin() {
        val part = PagePart(1, null, RectF(0f, 0f, 2f, 2f), false, 4)
        assertEquals(1, part.page)
        assertEquals(4, part.cacheOrder)
        part.cacheOrder = 5
        assertEquals(5, part.getCacheOrder())
        assertTrue(part == PagePart(1, null, RectF(0f, 0f, 2f, 2f), true, 5))
        assertFalse(part == PagePart(2, null, RectF(0f, 0f, 2f, 2f), true, 5))

        val callbacks = Callbacks()
        callbacks.setOnError(null)
        assertNull(callbacks.onError)
        assertFalse(callbacks.callOnPageError(0, IllegalStateException("x")))

        assertEquals(3, ArrayUtils.deleteDuplicatedPages(intArrayOf(0, 0, 1, 2, 2)).size)
        assertEquals(2, MathUtils.limit(5, 0, 2))
        assertEquals(3, MathUtils.ceil(2.1f))
        assertEquals(120, Constants.Cache.CACHE_SIZE)
        assertEquals(10f, Constants.Pinch.MAXIMUM_ZOOM, 0.01f)
        val fitted = PageSizeCalculator(
            FitPolicy.BOTH,
            Size(100, 200),
            Size(200, 100),
            Size(400, 400),
            false
        ).calculate(Size(100, 200))
        assertTrue(fitted.width > 0f && fitted.height > 0f)
    }

    @Test
    fun zoomBoundsSurviveLoadAndRecycle() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = sampleBytes()
        val loaded = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.setMinZoom(0.5f)
            view.setMidZoom(1.25f)
            view.setMaxZoom(2.5f)
            view.fromBytes(bytes)
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .load()
        }
        assertTrue("zoom-bounds load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync {
            assertEquals(0.5f, view.getMinZoom(), 0.001f)
            assertEquals(1.25f, view.getMidZoom(), 0.001f)
            assertEquals(2.5f, view.getMaxZoom(), 0.001f)
            view.recycle()
            assertEquals(0.5f, view.getMinZoom(), 0.001f)
            assertEquals(1.25f, view.getMidZoom(), 0.001f)
            assertEquals(2.5f, view.getMaxZoom(), 0.001f)
        }
    }

    @Test
    fun invalidZoomBoundsAreNormalizedForGetters() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        lateinit var view: PDFView
        instrumentation.runOnMainSync { view = PDFView(context) }

        instrumentation.runOnMainSync {
            view.setMinZoom(0f)
            view.setMaxZoom(Float.NaN)
            assertEquals(PDFView.DEFAULT_MIN_SCALE, view.getMinZoom(), 0.001f)
            assertEquals(PDFView.DEFAULT_MAX_SCALE, view.getMaxZoom(), 0.001f)

            view.setMinZoom(5f)
            view.setMaxZoom(2f)
            assertEquals(2f, view.getMaxZoom(), 0.001f)
            assertEquals(2f, view.getMinZoom(), 0.001f)
            view.recycle()
        }
    }

    @Test
    fun detachingFromWindowRecyclesTheView() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(
            android.content.Intent(context, CompatTestHostActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as CompatTestHostActivity
        val loaded = CountDownLatch(1)
        lateinit var view: PDFView

        instrumentation.runOnMainSync {
            view = PDFView(context)
            activity.root.addView(view, ViewGroup.LayoutParams(1080, 1920))
            view.fromBytes(sampleBytes())
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) = loaded.countDown()
                })
                .load()
        }
        assertTrue("document did not load", loaded.await(20, TimeUnit.SECONDS))

        instrumentation.runOnMainSync {
            activity.root.removeView(view)
            assertTrue("detaching the legacy view should recycle it", view.isRecycled())
            activity.finish()
        }
        instrumentation.waitForIdleSync()
    }

    @Test
    fun zoomWithAnimationAnimatesOnAttachedView() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val intent = android.content.Intent(context, CompatTestHostActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as CompatTestHostActivity
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            activity.root.addView(view, ViewGroup.LayoutParams(1080, 1920))
            view.fromAsset("sample.pdf")
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .load()
        }
        assertTrue("animation fixture load timed out", loaded.await(20, TimeUnit.SECONDS))
        assertTrue("animation fixture render timed out", rendered.await(20, TimeUnit.SECONDS))
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            view.zoomTo(1f)
            view.zoomWithAnimation(2f)
        }
        waitForZoom(instrumentation, view, 2f)
        instrumentation.runOnMainSync { view.resetZoomWithAnimation() }
        waitForZoom(instrumentation, view, 1f)
        instrumentation.runOnMainSync {
            view.recycle()
            activity.finish()
        }
        instrumentation.waitForIdleSync()
    }

    private fun waitForZoom(
        instrumentation: android.app.Instrumentation,
        view: PDFView,
        expected: Float,
        timeoutMs: Long = 10000
    ) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            var z = 0f
            instrumentation.runOnMainSync { z = view.getZoom() }
            if (kotlin.math.abs(z - expected) < 0.02f) return
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("zoom animation timed out: expected $expected, was $z")
            }
            Thread.sleep(20)
        }
    }

    @Test
    fun horizontalLegacyGeometryAndNavigation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("mixed-sizes.pdf")
                .swipeHorizontal(true)
                .pageFitPolicy(FitPolicy.WIDTH)
                .fitEachPage(false)
                .autoSpacing(false)
                .spacing(0)
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .load()
        }
        assertTrue("horizontal load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync { layout(view) }
        assertTrue("horizontal render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())

        instrumentation.runOnMainSync {
            layout(view)
            assertFalse(view.isSwipeVertical())
            // mixed-sizes.pdf pages are 200x400, 400x200, 200x200.
            assertEquals(540f, view.getPageSize(0).width, 1f)
            assertEquals(1080f, view.getPageSize(0).height, 1f)
            assertEquals(1080f, view.getPageSize(1).width, 1f)
            assertEquals(540f, view.getPageSize(1).height, 1f)
            assertEquals(540f, view.getPageSize(2).width, 1f)
            assertEquals(540f, view.getPageSize(2).height, 1f)
            assertEquals(0f, view.getPositionOffset(), 0.01f)
            assertEquals(0, view.currentPage)
            assertTrue(view.canScrollHorizontally(1))
            assertFalse(view.canScrollHorizontally(-1))
            assertFalse(view.canScrollVertically(1))
            assertFalse(view.canScrollVertically(-1))
            assertEquals(0f, view.getCurrentXOffset(), 1f)
            // The tallest page is 1080 px in a 1920 px viewport.
            assertEquals(420f, view.getCurrentYOffset(), 1f)

            view.moveTo(-540f, 0f)
            assertEquals(-540f, view.getCurrentXOffset(), 2f)
            assertEquals(420f, view.getCurrentYOffset(), 2f)
            assertEquals(0.5f, view.getPositionOffset(), 0.02f)

            view.setPositionOffset(0f, false)
            assertEquals(0, view.currentPage)
            assertEquals(0f, view.getPositionOffset(), 0.02f)
            view.setPositionOffset(0.5f, false)
            assertEquals(0.5f, view.getPositionOffset(), 0.02f)
            assertEquals(1, view.currentPage)
            view.setPositionOffset(0f, false)

            // fitToWidth changes only the zoom, not the fit policy, and keeps
            // getPageSize at zoom 1.
            view.fitToWidth(0)
            assertEquals(2f, view.getZoom(), 0.01f)
            assertEquals(FitPolicy.WIDTH, view.getPageFitPolicy())
            assertEquals(0, view.currentPage)
            assertEquals(540f, view.getPageSize(0).width, 1f)
            view.zoomCenteredTo(1.5f, android.graphics.PointF(100f, 100f))
            assertEquals(1.5f, view.getZoom(), 0.01f)
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun computeScrollIsDeclaredAndSafeAfterLoad() {
        assertEquals(
            "computeScroll",
            PDFView::class.java.getDeclaredMethod("computeScroll").name
        )
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("sample.pdf")
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .load()
        }
        assertTrue("load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync { layout(view) }
        assertTrue("render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync {
            view.computeScroll()
            view.computeScroll()
            assertEquals(3, view.getPageCount())
            assertEquals(0, view.getCurrentPage())
            assertFalse(view.isRecycled())
            view.recycle()
            assertTrue(view.isRecycled())
        }
    }

    @Test
    fun legacyXmlLayoutInflatesPdfView() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val intent = android.content.Intent(context, CompatTestHostActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent)
        try {
            instrumentation.runOnMainSync {
                val inflated = android.view.LayoutInflater.from(activity).inflate(
                    com.github.barteksc.test.R.layout.compat_legacy_pdf_view,
                    null
                )
                val view = inflated.findViewById<PDFView>(com.github.barteksc.test.R.id.legacy_pdf_view)
                assertNotNull("PDFView was not inflated from XML", view)
                assertTrue(view is PDFView)
                view.recycle()
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun fileUtilsCopyAndAssetHelpersMatchLegacyContract() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val payload = "BilanPDF FileUtils".toByteArray()
        val copied = File(context.cacheDir, "fileutils-copy-${System.nanoTime()}.bin")
        copied.delete()
        try {
            FileUtils.copy(ByteArrayInputStream(payload), copied)
            assertArrayEquals(payload, copied.readBytes())

            val assetFile = FileUtils.fileFromAsset(context, "sample.pdf")
            try {
                assertEquals(File(context.cacheDir, "sample.pdf-pdfview.pdf"), assetFile)
                assertTrue(assetFile.isFile)
                assertArrayEquals(sampleBytes(), assetFile.readBytes())
            } finally {
                assetFile.delete()
            }
        } finally {
            copied.delete()
        }
    }

    @Test
    fun builtInDocumentSourcesCreateLegacyPdfDocuments() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = sampleBytes()
        val file = File(context.cacheDir, "legacy-source-contract-${System.nanoTime()}.pdf")
        file.writeBytes(bytes)
        val core = PdfiumCore(context)
        try {
            val sources = listOf(
                "asset" to AssetSource("sample.pdf"),
                "bytes" to ByteArraySource(bytes),
                "stream" to InputStreamSource(ByteArrayInputStream(bytes)),
                "file" to FileSource(file),
                "uri" to UriSource(android.net.Uri.fromFile(file))
            )
            for ((name, source) in sources) {
                val document = source.createDocument(context, core, null)
                try {
                    assertEquals("$name page count", 3, core.getPageCount(document))
                } finally {
                    core.closeDocument(document)
                }
            }
        } finally {
            file.delete()
            File(context.cacheDir, "sample.pdf-pdfview.pdf").delete()
        }
    }

    @Test
    fun legacyViewConfigurationDefaultsAndRecycleRetention() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.runOnMainSync {
            val view = PDFView(context)

            // These are the field defaults in the original PDFView. The
            // Configurator separately applies pageSnap/pageFling=false unless
            // the builder explicitly enables them.
            assertTrue(view.isPageSnap)
            assertTrue(view.isPageFlingEnabled)
            assertTrue(view.isSwipeEnabled)
            assertTrue(view.isAntialiasing)
            assertFalse(view.isAutoSpacingEnabled)
            assertFalse(view.isFitEachPage)
            assertEquals(0, view.spacingPx)
            assertEquals(FitPolicy.WIDTH, view.pageFitPolicy)

            view.setPageSnap(false)
            view.setPageFling(true)
            view.setSwipeEnabled(false)
            view.enableAntialiasing(false)
            view.setNightMode(true)
            view.useBestQuality(true)
            view.enableRenderDuringScale(true)
            view.recycle()

            assertTrue(view.isRecycled())
            assertFalse(view.isPageSnap)
            assertTrue(view.isPageFlingEnabled)
            assertFalse(view.isSwipeEnabled)
            assertFalse(view.isAntialiasing)
            assertTrue(view.isBestQuality)
            assertTrue(view.doRenderDuringScale)
            assertEquals(FitPolicy.WIDTH, view.pageFitPolicy)
        }
    }

    @Test
    fun legacyProtectedLifecycleAndDrawHooksAreDeclaredAndSafe() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        try {
            instrumentation.runOnMainSync {
                val view = PDFView(context)
                layout(view, 320, 480)

                val attached = PDFView::class.java.getDeclaredMethod("onAttachedToWindow")
                val sizeChanged = PDFView::class.java.getDeclaredMethod(
                    "onSizeChanged",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
                val draw = PDFView::class.java.getDeclaredMethod("onDraw", Canvas::class.java)
                listOf(attached, sizeChanged, draw).forEach { it.isAccessible = true }

                attached.invoke(view)
                sizeChanged.invoke(view, 320, 480, 240, 320)
                draw.invoke(view, canvas)
                sizeChanged.invoke(view, 320, 480, 320, 480)
                draw.invoke(view, canvas)

                assertEquals(android.graphics.Color.WHITE, bitmap.getPixel(0, 0))
                view.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun customScrollHandleReceivesLifecycleAndProgress() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val loaded = CountDownLatch(1)
        val rendered = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val pageNums = CopyOnWriteArrayList<Int>()
        val scrolls = CopyOnWriteArrayList<Float>()
        var setupCount = 0
        var destroyCount = 0
        val handle = object : ScrollHandle {
            override fun setScroll(position: Float) { scrolls.add(position) }
            override fun setupLayout(pdfView: PDFView) { setupCount++ }
            override fun destroyLayout() { destroyCount++ }
            override fun setPageNum(pageNum: Int) { pageNums.add(pageNum) }
            override fun shown(): Boolean = true
            override fun show() = Unit
            override fun hide() = Unit
            override fun hideDelayed() = Unit
        }
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromAsset("sample.pdf")
                .scrollHandle(handle)
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        loaded.countDown()
                        rendered.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .onRender(object : OnRenderListener {
                    override fun onInitiallyRendered(nbPages: Int) {
                        rendered.countDown()
                    }
                })
                .load()
        }
        assertTrue("load timed out: ${error.get()}", loaded.await(20, TimeUnit.SECONDS))
        assertNull(error.get())
        instrumentation.runOnMainSync { layout(view) }
        assertTrue("render timed out: ${error.get()}", rendered.await(20, TimeUnit.SECONDS))
        assertNull(error.get())

        instrumentation.runOnMainSync {
            assertTrue("setupLayout was not called", setupCount >= 1)
            assertTrue("initial page number was not delivered", pageNums.contains(1))
            view.setPositionOffset(0.5f, true)
            assertTrue("scroll progress was not delivered", scrolls.isNotEmpty())
            assertEquals(0.5f, scrolls.last(), 0.02f)
            view.recycle()
            assertEquals(1, destroyCount)
        }
    }

    @Test
    fun urlSourceReportsDownloadErrors() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val failed = CountDownLatch(1)
        val loaded = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: PDFView
        instrumentation.runOnMainSync {
            view = PDFView(context)
            view.fromUrl("http://127.0.0.1:1/sample.pdf")
                .onError(object : OnErrorListener {
                    override fun onError(t: Throwable) {
                        error.set(t)
                        failed.countDown()
                    }
                })
                .onLoad(object : OnLoadCompleteListener {
                    override fun loadComplete(nbPages: Int) {
                        loaded.countDown()
                    }
                })
                .load()
        }
        assertTrue("url error timed out: ${error.get()}", failed.await(20, TimeUnit.SECONDS))
        assertTrue("a failed download must not deliver pages", loaded.count == 1L)
        val failure = error.get()
        assertTrue(
            "expected a download BilanPdfException, got $failure",
            failure is com.bilandesign.bilanpdf.BilanPdfException &&
                (failure.message ?: "").contains("download")
        )
        instrumentation.runOnMainSync { view.recycle() }
    }
}

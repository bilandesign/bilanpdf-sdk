package com.bilandesgin.bilanpdf.viewer

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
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

    @Test
    fun zoomBoundsAndAnchoredZoom() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "viewer-zoom.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
        val document: BilanPdfDocument =
            BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))

        val firstRender = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); firstRender.countDown() }
            view.onPageReady = { page -> if (page == 0) firstRender.countDown() }
            view.setDocument(document)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 1080, 1920)
        }
        assertTrue("initial render timed out", firstRender.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        instrumentation.runOnMainSync {
            view.setZoomBounds(1f, 3f)
            assertEquals(1f, view.minZoomLevel, 0f)
            assertEquals(3f, view.maxZoomLevel, 0f)
            view.setZoom(5f)
            assertEquals(3f, view.zoomLevel, 0f)
            view.setZoom(0.25f)
            assertEquals(1f, view.zoomLevel, 0f)

            view.setZoomBounds(0.5f, 4f)
            view.setZoom(1f)
            // Detached views do not receive a layout pass automatically; lay
            // out before the anchored call so the current holder is available.
            relayout(view)
        }
        instrumentation.runOnMainSync {
            // Anchored zoom keeps the content at the focus point; the vertical
            // scroll offset becomes positive instead of recentering the page.
            view.setZoomAround(2f, 540f, 300f)
            assertEquals(2f, view.zoomLevel, 0f)
            relayout(view)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertEquals(null, error.get())
            assertTrue(
                "expected anchored scroll offset, got ${view.computeVerticalScrollOffset()}",
                view.computeVerticalScrollOffset() > 0
            )
            view.setZoomAround(10f, 540f, 300f)
            assertEquals(4f, view.zoomLevel, 0f)
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun fitEachPageAndAutoSpacingMatchLegacyLayout() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "mixed-sizes.pdf", "viewer-mixed.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))

        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        val firstReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); firstReady.countDown() }
            view.onPageReady = { page -> if (page == 0) firstReady.countDown() }
            view.setFitMode(PageFitMode.WIDTH)
            view.setFitEachPage(false)
            view.setAutoSpacing(false)
            view.setPageSpacing(0)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("initial render timed out", firstReady.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        // Wait for the asynchronous page-metrics pass and lay out again.
        waitFor(instrumentation) {
            val (w, h) = view.pageSizeAt(0, 1f)
            kotlin.math.abs(w - 540f) < 1f && kotlin.math.abs(h - 1080f) < 1f
        }
        val finalReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.onPageReady = { page -> if (page == 0) finalReady.countDown() }
            relayout(view)
        }
        assertTrue("layout render timed out", finalReady.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        instrumentation.runOnMainSync {
            // Largest page (400x200) sets the width scale 1080/400 = 2.7.
            val p0 = view.pageSizeAt(0, 1f)
            val p1 = view.pageSizeAt(1, 1f)
            val p2 = view.pageSizeAt(2, 1f)
            assertEquals(540f, p0.first, 1f)
            assertEquals(1080f, p0.second, 1f)
            assertEquals(1080f, p1.first, 1f)
            assertEquals(540f, p1.second, 1f)
            assertEquals(540f, p2.first, 1f)
            assertEquals(540f, p2.second, 1f)
            assertEquals(2160f, view.documentLengthAt(1f), 2f)

            // Smaller pages are centered like AndroidPdfViewer's secondary offset.
            assertEquals(270f, view.pageOriginInDocument(0).first, 1f)
            assertEquals(0f, view.pageOriginInDocument(0).second, 1f)
            assertEquals(0f, view.pageOriginInDocument(1).first, 1f)
            assertEquals(1080f, view.pageOriginInDocument(1).second, 1f)
            assertEquals(270f, view.pageOriginInDocument(2).first, 1f)
            assertEquals(1620f, view.pageOriginInDocument(2).second, 1f)

            val bounds0 = view.pageViewBoundsForTest(0)
            val bounds1 = view.pageViewBoundsForTest(1)
            assertNotNull(bounds0)
            assertNotNull(bounds1)
            assertEquals(270f, bounds0!!.left, 1f)
            assertEquals(540f, bounds0.width(), 1f)
            assertEquals(0f, bounds0.top, 1f)
            assertEquals(1080f, bounds0.height(), 1f)
            assertEquals(0f, bounds1!!.left, 1f)
            assertEquals(1080f, bounds1.width(), 1f)
            assertEquals(1080f, bounds1.top, 1f)
            // document 2160 px in a 1920 px viewport.
            assertEquals(240f, view.maxScrollOffsetPx(), 2f)
        }

        // autoSpacing + spacing (20 px) centers short pages vertically.
        val autoReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.setAutoSpacing(true)
            view.setPageSpacing(20)
            view.onPageReady = { page -> if (page == 0) autoReady.countDown() }
            relayout(view)
            view.goToPage(0)
        }
        assertTrue("autoSpacing layout timeout", autoReady.await(15, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            assertEquals(5800f, view.documentLengthAt(1f), 2f)
            assertEquals(420f, view.pageOriginInDocument(0).second, 1f)
            assertEquals(2630f, view.pageOriginInDocument(1).second, 1f)
            assertEquals(4570f, view.pageOriginInDocument(2).second, 1f)
            assertEquals(270f, view.pageOriginInDocument(0).first, 1f)
            val bounds0 = view.pageViewBoundsForTest(0)
            assertNotNull(bounds0)
            assertEquals(420f, bounds0!!.top, 1f)
            // Page 0 is vertically centered in the 1920 px viewport.
            assertEquals(960f, bounds0.centerY(), 1f)
        }

        // fitEachPage=true fits every page independently to the column width.
        val eachReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.setAutoSpacing(false)
            view.setPageSpacing(0)
            view.setFitEachPage(true)
            view.onPageReady = { page -> if (page == 0) eachReady.countDown() }
            relayout(view)
            view.goToPage(0)
        }
        assertTrue("fitEachPage layout timeout", eachReady.await(15, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            assertEquals(1080f, view.pageSizeAt(0, 1f).first, 1f)
            assertEquals(2160f, view.pageSizeAt(0, 1f).second, 1f)
            assertEquals(1080f, view.pageSizeAt(1, 1f).first, 1f)
            assertEquals(540f, view.pageSizeAt(1, 1f).second, 1f)
            assertEquals(1080f, view.pageSizeAt(2, 1f).first, 1f)
            assertEquals(1080f, view.pageSizeAt(2, 1f).second, 1f)
            assertEquals(3780f, view.documentLengthAt(1f), 2f)
            assertEquals(0f, view.pageOriginInDocument(0).first, 1f)
        }

        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
    }

    @Test
    fun horizontalRtlReversesOrderAndFlingDirection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "viewer-rtl.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setRtlEnabled(true)
            view.setPageFlingEnabled(true)
            view.setPageSnapEnabled(false)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("rtl render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        instrumentation.runOnMainSync {
            relayout(view)
            val lm = view.layoutManager as LinearLayoutManager
            assertTrue("expected reversed horizontal layout", lm.reverseLayout)
            assertTrue("expected horizontal layout", lm.canScrollHorizontally())
            assertTrue(view.isHorizontal)
            assertEquals(0, view.currentPage)

            // In RTL, negative RecyclerView velocity reveals the next page.
            assertTrue(view.fling(-4000, 0))
            assertEquals(1, view.currentPage)
            view.stopScroll()
            view.goToPage(1)
            assertTrue(view.fling(4000, 0))
            assertEquals(0, view.currentPage)
            view.stopScroll()
        }

        // Switching RTL off restores normal horizontal order/direction.
        val ltrReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.onPageReady = { page -> if (page == 0) ltrReady.countDown() }
            view.setRtlEnabled(false)
            relayout(view)
            view.goToPage(0)
        }
        assertTrue("ltr layout timeout", ltrReady.await(15, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            val lm = view.layoutManager as LinearLayoutManager
            assertFalse(lm.reverseLayout)
            assertTrue(view.fling(4000, 0))
            assertEquals(1, view.currentPage)
            view.stopScroll()
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun pageSnapAndPageFlingAreIndependent() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "viewer-snap.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val intent = Intent(context, TestHostActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as TestHostActivity
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setPageSnapEnabled(true)
            view.setPageFlingEnabled(false)
            activity.root.addView(view, FrameLayout.LayoutParams(1080, 1920))
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("snap render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 100f }
        instrumentation.runOnMainSync {
            relayout(view)
            assertTrue(view.isPageSnapEnabled())
            assertFalse(view.isPageFlingEnabled())
            view.scrollToContentOffset(400f)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertTrue("expected partial scroll, got ${view.contentOffsetPx()}",
                view.contentOffsetPx() > 300f)
            view.performPageSnap()
        }
        waitFor(instrumentation) { view.contentOffsetPx() < 5f }

        instrumentation.runOnMainSync {
            view.setPageSnapEnabled(false)
            view.setPageFlingEnabled(true)
            assertFalse(view.isPageSnapEnabled())
            assertTrue(view.isPageFlingEnabled())
            view.goToPage(0)
            relayout(view)
            view.scrollToContentOffset(400f)
            view.performPageSnap()
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertTrue("pageSnap=false should not snap", view.contentOffsetPx() > 300f)
            view.goToPage(0)
            relayout(view)
            assertTrue(view.fling(0, 4000))
            assertEquals(1, view.currentPage)
            view.stopScroll()
            view.release()
            activity.finish()
        }
        instrumentation.waitForIdleSync()
        document.close()
        file.delete()
    }

    @Test
    fun midZoomDoubleTapAndQualityFlags() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "viewer-midzoom.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDocument(document)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 1080, 1920)
        }
        assertTrue("midZoom render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        instrumentation.runOnMainSync {
            relayout(view)
            view.setZoomBounds(1f, 3f)
            view.setMidZoom(1.5f)
            view.setZoom(1f)
            doubleTap(view, 540f, 960f)
            assertEquals(1.5f, view.zoomLevel, 0.01f)
            doubleTap(view, 540f, 960f)
            assertEquals(3f, view.zoomLevel, 0.01f)
            doubleTap(view, 540f, 960f)
            assertEquals(1f, view.zoomLevel, 0.01f)

            val baseBudget = view.effectivePixelBudgetForTest()
            view.setBestQuality(true)
            assertEquals(baseBudget * 2, view.effectivePixelBudgetForTest())
            view.setBestQuality(false)
            assertEquals(baseBudget, view.effectivePixelBudgetForTest())

            view.setRenderDuringScaleEnabled(true)
            assertTrue(view.isRenderDuringScaleEnabledForTest())
            view.setRenderDuringScaleEnabled(false)
            assertFalse(view.isRenderDuringScaleEnabledForTest())
            relayout(view)

            val image = view.imageForTest(0)
            assertNotNull(image)
            assertTrue(image!!.isAntialiasingEnabledForTest())
            view.setAntialiasing(false)
            assertFalse(image.isAntialiasingEnabledForTest())
            view.setAntialiasing(true)
            assertTrue(image.isAntialiasingEnabledForTest())
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun continuousNavigationAndOnDrawCallback() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "viewer-nav.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val drawCalls = CopyOnWriteArrayList<Triple<Int, Float, Float>>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.onDrawPage = { canvas, w, h, page ->
                drawCalls.add(Triple(page, w, h))
                val save = canvas.save()
                canvas.drawRect(1f, 1f, 3f, 3f, android.graphics.Paint())
                canvas.restoreToCount(save)
            }
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("nav render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 100f }
        instrumentation.runOnMainSync { relayout(view) }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            // Draw manually: the detached view has no window-driven draw pass.
            val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            try {
                view.draw(canvas)
            } finally {
                bitmap.recycle()
            }
        }
        assertTrue("onDrawPage was not called", drawCalls.isNotEmpty())
        val firstDraw = drawCalls.first()
        assertEquals(0, firstDraw.first)
        assertTrue("unexpected page width ${firstDraw.second}", firstDraw.second in 1070f..1090f)
        assertTrue("unexpected page height ${firstDraw.third}", firstDraw.third in 1518f..1540f)

        instrumentation.runOnMainSync {
            assertEquals(0f, view.positionOffsetValue(), 0.001f)
            // sample.pdf pages are 595x842, 612x792, 400x1200; fit-width
            // heights are 1528, 1397 and 3240 px -> document 6165 px, viewport
            // 1920 px, max scroll 4245 px. At 0.25 progress the viewport centre
            // is 1061 + 960 = 2021 px, inside page 1; at 0.5 it is 3083 px,
            // already inside page 2.
            view.scrollToProgress(0.25f)
            assertEquals(1, view.currentPage)
            assertEquals(0.25f, view.positionOffsetValue(), 0.01f)
            assertEquals(1, view.pageAtPositionOffset(0.25f))
            view.scrollToProgress(0.5f)
            assertEquals(2, view.currentPage)
            assertEquals(0.5f, view.positionOffsetValue(), 0.01f)
            assertEquals(2, view.pageAtPositionOffset(0.5f))
            view.scrollToProgress(1f)
            assertEquals(2, view.currentPage)
            assertEquals(1f, view.positionOffsetValue(), 0.01f)
            view.scrollToContentOffset(0f)
            assertEquals(0, view.currentPage)
            assertEquals(0f, view.positionOffsetValue(), 0.01f)
            assertEquals(0, view.pageAtPositionOffset(0f))
            assertEquals(2, view.pageAtPositionOffset(1f))
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun horizontalOnDrawTranslatesToDrawnPage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-draw.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val sizes = CopyOnWriteArrayList<Pair<Float, Float>>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.onDrawPage = { canvas, width, height, page ->
                if (page == 0) {
                    sizes.add(width to height)
                    val paint = android.graphics.Paint().apply {
                        color = android.graphics.Color.RED
                        style = android.graphics.Paint.Style.FILL
                    }
                    val save = canvas.save()
                    // Draw in page-local coordinates; the viewer must translate
                    // to where the letterboxed page is drawn.
                    canvas.drawRect(10f, 10f, 30f, 30f, paint)
                    canvas.restoreToCount(save)
                }
            }
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        // Flush the page-metrics rebind (notifyDataSetChanged on a detached
        // view needs an explicit layout pass), then wait until its render has
        // applied the real bitmap (FIT_CENTER then has a non-identity matrix).
        instrumentation.runOnMainSync { relayout(view) }
        waitFor(instrumentation) {
            val image = view.imageForTest(0)
            (image?.drawable?.intrinsicWidth ?: 0) > 100 && !image!!.imageMatrix.isIdentity
        }
        instrumentation.waitForIdleSync()
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        instrumentation.runOnMainSync {
            relayout(view)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
        }
        assertTrue("horizontal onDrawPage was not called", sizes.isNotEmpty())
        val (w, h) = sizes.first()
        assertEquals(1080f, w, 2f)
        assertEquals(1528f, h, 3f)
        // sample.pdf page 0 is 595x842 -> fit width 1080x1528, letterboxed
        // vertically at top = (1920 - 1528) / 2 = 196.
        val inside = bitmap.getPixel(20, 216)
        val above = bitmap.getPixel(20, 20)
        assertTrue("expected red marker inside page, got ${Integer.toHexString(inside)}",
            android.graphics.Color.red(inside) > 200 &&
                android.graphics.Color.green(inside) < 80 &&
                android.graphics.Color.blue(inside) < 80)
        assertFalse("marker was not translated into the page area",
            android.graphics.Color.red(above) > 200 &&
                android.graphics.Color.green(above) < 80 &&
                android.graphics.Color.blue(above) < 80)
        bitmap.recycle()
        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
    }

    private fun openAsset(context: android.content.Context, asset: String, name: String): File {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        return File(context.filesDir, name).apply {
            writeBytes(instrumentation.context.assets.open(asset).use { it.readBytes() })
        }
    }

    private fun waitFor(
        instrumentation: android.app.Instrumentation,
        timeoutMs: Long = 15000,
        condition: () -> Boolean
    ) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            var ok = false
            instrumentation.runOnMainSync { ok = condition() }
            if (ok) return
            if (SystemClock.uptimeMillis() > deadline) {
                throw AssertionError("condition timed out after ${timeoutMs}ms")
            }
            Thread.sleep(30)
        }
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

    private fun relayout(view: BilanPdfPageView) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 1080, 1920)
    }
}

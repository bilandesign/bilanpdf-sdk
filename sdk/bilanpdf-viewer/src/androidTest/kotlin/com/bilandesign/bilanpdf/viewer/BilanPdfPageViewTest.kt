package com.bilandesign.bilanpdf.viewer

import android.content.ComponentCallbacks2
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
import com.bilandesign.bilanpdf.BilanPdfDocument
import com.bilandesign.bilanpdf.BilanPDF
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesign.bilanpdf.source.DocumentSource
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
        view.onPageReady = { rotatedRender.countDown() }
        instrumentation.runOnMainSync {
            view.setRotation(90)
            relayout(view)
        }
        assertTrue("rotated render timed out", rotatedRender.await(15, TimeUnit.SECONDS))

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
    fun horizontalLayoutReportsDocumentGeometryAndMoveTo() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-layout.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        lateinit var view: BilanPdfPageView
        val ready = CountDownLatch(1)

        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setFitMode(PageFitMode.WIDTH)
            view.setFitEachPage(false)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal layout render timed out", ready.await(15, TimeUnit.SECONDS))

        instrumentation.runOnMainSync {
            relayout(view)
            val w = view.pageSizeAt(0, 1f).first
            val h = view.pageSizeAt(0, 1f).second
            assertTrue("horizontal width $w", w > 0f)
            assertTrue("horizontal height $h", h > 0f)
            assertTrue(view.documentLengthAt(1f) >= w)

            val applied = view.moveDocumentTo(-100f, -50f)
            assertEquals(-100f, applied.first, 2f)
            assertEquals(-50f, applied.second, 2f)
            assertEquals(-100f, view.documentOffsetX(), 2f)
            assertEquals(-50f, view.documentOffsetY(), 2f)

            val origin = view.pageOriginInDocument(0)
            assertEquals(0f, origin.first, 2f)

            // Cross-axis pan is clamped to the widest page height.
            val clamped = view.moveDocumentTo(100f, -100000f)
            assertEquals(0f, clamped.first, 2f)
            assertTrue(clamped.second <= 0f)
            assertEquals(clamped.second, view.documentOffsetY(), 2f)

            view.release()
        }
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
                    // Draw in page-local coordinates; the frame is the page.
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
        // applied the real bitmap.
        instrumentation.runOnMainSync { relayout(view) }
        waitFor(instrumentation) {
            val image = view.imageForTest(0)
            (image?.drawable?.intrinsicWidth ?: 0) > 100
        }
        instrumentation.waitForIdleSync()
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        var frameTop = 0f
        instrumentation.runOnMainSync {
            relayout(view)
            val bounds = view.pageViewBoundsForTest(0)
            assertNotNull(bounds)
            frameTop = bounds!!.top
            // sample.pdf page 0 is 595x842. With fitEachPage=true the page is
            // 1080x1528 and sits at the secondary offset of the tallest page:
            // (2117 - 1528) / 2 = 294.5 px.
            assertEquals(1080f, bounds.width(), 2f)
            assertEquals(1528f, bounds.height(), 3f)
            assertEquals(294.5f, frameTop, 2f)
            assertEquals(view.pageOriginInDocument(0).second, frameTop, 2f)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
        }
        assertTrue("horizontal onDrawPage was not called", sizes.isNotEmpty())
        val (w, h) = sizes.first()
        assertEquals(1080f, w, 2f)
        assertEquals(1528f, h, 3f)
        val inside = bitmap.getPixel(20, (frameTop + 20f).toInt())
        val above = bitmap.getPixel(20, (frameTop - 20f).toInt().coerceAtLeast(0))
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

    @Test
    fun horizontalFitEachPageAndAutoSpacingMatchLegacyLayout() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "mixed-sizes.pdf", "viewer-horizontal-mixed.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setFitMode(PageFitMode.WIDTH)
            view.setFitEachPage(false)
            view.setAutoSpacing(false)
            view.setPageSpacing(0)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) {
            val (w, h) = view.pageSizeAt(0, 1f)
            kotlin.math.abs(w - 540f) < 1f && kotlin.math.abs(h - 1080f) < 1f
        }
        val finalReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.onPageReady = { page -> if (page == 0) finalReady.countDown() }
            relayout(view)
        }
        assertTrue("horizontal layout render timed out", finalReady.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        instrumentation.runOnMainSync {
            relayout(view)
            // fitEachPage=false uses the largest page as reference:
            // (200x400) -> 540x1080, (400x200) -> 1080x540, (200x200) -> 540x540.
            assertEquals(540f, view.pageSizeAt(0, 1f).first, 1f)
            assertEquals(1080f, view.pageSizeAt(0, 1f).second, 1f)
            assertEquals(1080f, view.pageSizeAt(1, 1f).first, 1f)
            assertEquals(540f, view.pageSizeAt(1, 1f).second, 1f)
            assertEquals(540f, view.pageSizeAt(2, 1f).first, 1f)
            assertEquals(540f, view.pageSizeAt(2, 1f).second, 1f)
            assertEquals(2160f, view.documentLengthAt(1f), 2f)
            // Horizontal origin = (offset, secondaryOffset): page 1 and 2 are
            // vertically centered against the tallest page (1080 - 540) / 2.
            assertEquals(0f, view.pageOriginInDocument(0).first, 1f)
            assertEquals(0f, view.pageOriginInDocument(0).second, 1f)
            assertEquals(540f, view.pageOriginInDocument(1).first, 1f)
            assertEquals(270f, view.pageOriginInDocument(1).second, 1f)
            assertEquals(1620f, view.pageOriginInDocument(2).first, 1f)
            assertEquals(270f, view.pageOriginInDocument(2).second, 1f)

            val bounds0 = view.pageViewBoundsForTest(0)
            val bounds1 = view.pageViewBoundsForTest(1)
            assertNotNull(bounds0)
            assertNotNull(bounds1)
            // Tallest page is 1080 px in a 1920 px viewport, so the strip is
            // centered at (1920 - 1080) / 2 = 420.
            assertEquals(0f, bounds0!!.left, 1f)
            assertEquals(420f, bounds0.top, 1f)
            assertEquals(540f, bounds0.width(), 1f)
            assertEquals(1080f, bounds0.height(), 1f)
            assertEquals(540f, bounds1!!.left, 1f)
            assertEquals(690f, bounds1.top, 1f)
            assertEquals(1080f, bounds1.width(), 1f)
            assertEquals(540f, bounds1.height(), 1f)
            assertEquals(1080f, view.maxScrollOffsetPx(), 2f)
            assertEquals(0f, view.documentOffsetX(), 1f)
            assertEquals(420f, view.documentOffsetY(), 1f)
        }

        val autoReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.setAutoSpacing(true)
            view.setPageSpacing(20)
            view.onPageReady = { page -> if (page == 0) autoReady.countDown() }
            relayout(view)
            view.goToPage(0)
        }
        assertTrue("horizontal autoSpacing timeout", autoReady.await(15, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(3280f, view.documentLengthAt(1f), 2f)
            assertEquals(270f, view.pageOriginInDocument(0).first, 1f)
            assertEquals(1100f, view.pageOriginInDocument(1).first, 1f)
            assertEquals(2470f, view.pageOriginInDocument(2).first, 1f)
            assertEquals(2200f, view.maxScrollOffsetPx(), 2f)
            val bounds0 = view.pageViewBoundsForTest(0)
            assertNotNull(bounds0)
            // Page 0 is horizontally centered in the 1080 px viewport.
            assertEquals(540f, bounds0!!.centerX(), 1f)
        }

        val eachReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.setAutoSpacing(false)
            view.setPageSpacing(0)
            view.setFitEachPage(true)
            view.onPageReady = { page -> if (page == 0) eachReady.countDown() }
            relayout(view)
            view.goToPage(0)
        }
        assertTrue("horizontal fitEachPage timeout", eachReady.await(15, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(1080f, view.pageSizeAt(0, 1f).first, 1f)
            assertEquals(2160f, view.pageSizeAt(0, 1f).second, 1f)
            assertEquals(1080f, view.pageSizeAt(1, 1f).first, 1f)
            assertEquals(540f, view.pageSizeAt(1, 1f).second, 1f)
            assertEquals(1080f, view.pageSizeAt(2, 1f).first, 1f)
            assertEquals(1080f, view.pageSizeAt(2, 1f).second, 1f)
            assertEquals(3240f, view.documentLengthAt(1f), 2f)
            assertEquals(0f, view.pageOriginInDocument(0).first, 1f)
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun horizontalZoomAnchorsAndCrossAxisPan() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-zoom.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal zoom render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) {
            val (w, h) = view.pageSizeAt(0, 1f)
            kotlin.math.abs(w - 1080f) < 1f && kotlin.math.abs(h - 1528f) < 2f
        }
        instrumentation.runOnMainSync {
            relayout(view)
            // sample.pdf fitEachPage=true: 1080x1528, 1080x1397, 1080x3240.
            assertEquals(3240f, view.documentLengthAt(1f), 2f)
            // Tallest page (400x1200 -> 1080x3240? no: fit width 1080x3240)
            // Hmm secondary uses optimalMaxHeight (2117): (2117 - 1528)/2 = 294.5.
            assertEquals(294.5f, view.pageOriginInDocument(0).second, 1f)
            assertEquals(0f, view.documentOffsetX(), 1f)
            assertEquals(0f, view.documentOffsetY(), 1f)
            view.setZoomAround(2f, 540f, 1000f)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(2f, view.zoomLevel, 0.01f)
            assertEquals(6480f, view.documentLengthAt(), 2f)
            assertEquals(2160f, view.pageSizeAt(0).first, 1f)
            assertEquals(3056f, view.pageSizeAt(0).second, 1f)
            // Zoom is centered on the focus point in document space.
            assertEquals(-540f, view.documentOffsetX(), 4f)
            assertEquals(-1000f, view.documentOffsetY(), 4f)
            assertEquals(5400f, view.maxScrollOffsetPx(), 2f)
            assertTrue(view.canScrollDocumentHorizontally(-1))
            assertTrue(view.canScrollDocumentVertically(-1))
            val clamped = view.moveDocumentTo(0f, -100000f)
            assertEquals(0f, clamped.first, 2f)
            assertEquals(-2314f, clamped.second, 6f)
            assertEquals(-2314f, view.documentOffsetY(), 6f)
            view.setZoom(1f)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(1f, view.zoomLevel, 0.01f)
            assertEquals(3240f, view.documentLengthAt(), 2f)
            assertEquals(1080f, view.pageSizeAt(0).first, 1f)
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun touchDragDrivesCrossAxisPanInBothDisplayModes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-touch-cross-axis.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 100f }

        // Vertical list: a horizontal finger drag must move the X cross axis.
        instrumentation.runOnMainSync {
            relayout(view)
            view.setZoom(2f)
        }
        waitFor(instrumentation) { view.zoomLevel > 1.9f }
        instrumentation.runOnMainSync {
            relayout(view)
            view.moveDocumentTo(0f, view.documentOffsetY())
        }
        val beforeX = FloatArray(1)
        val afterX = FloatArray(1)
        instrumentation.runOnMainSync { beforeX[0] = view.documentOffsetX() }
        instrumentation.runOnMainSync { drag(view, 900f, 960f, 250f, 960f) }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { afterX[0] = view.documentOffsetX() }
        assertTrue(
            "horizontal drag should pan the X cross axis: ${beforeX[0]} -> ${afterX[0]}",
            afterX[0] < beforeX[0] - 100f
        )

        // Horizontal list: a vertical finger drag must move the Y cross axis.
        instrumentation.runOnMainSync {
            view.setZoom(1f)
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            relayout(view)
        }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 100f }
        instrumentation.runOnMainSync {
            relayout(view)
            view.setZoom(2f)
        }
        waitFor(instrumentation) { view.zoomLevel > 1.9f }
        instrumentation.runOnMainSync {
            relayout(view)
            view.moveDocumentTo(view.documentOffsetX(), 0f)
        }
        val beforeY = FloatArray(1)
        val afterY = FloatArray(1)
        instrumentation.runOnMainSync { beforeY[0] = view.documentOffsetY() }
        instrumentation.runOnMainSync { drag(view, 540f, 1500f, 540f, 400f) }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { afterY[0] = view.documentOffsetY() }
        assertTrue(
            "vertical drag should pan the Y cross axis: ${beforeY[0]} -> ${afterY[0]}",
            afterY[0] < beforeY[0] - 100f
        )

        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
    }

    @Test
    fun horizontalPageSnapAndBoundedFling() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-snap.pdf")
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
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setFitEachPage(false)
            view.setPageSnapEnabled(true)
            view.setPageFlingEnabled(false)
            activity.root.addView(view, FrameLayout.LayoutParams(1080, 1920))
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal snap render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 500f }
        instrumentation.runOnMainSync {
            relayout(view)
            view.scrollToContentOffset(1100f)
            assertTrue(
                "expected partial scroll, got ${view.contentOffsetPx()}",
                view.contentOffsetPx() > 900f
            )
            view.performPageSnap()
        }
        // Page 1 starts at 1050 px and is 1080 px wide, so it snaps to 1050.
        waitFor(instrumentation) {
            kotlin.math.abs(view.contentOffsetPx() - 1050f) < 5f
        }

        instrumentation.runOnMainSync {
            view.setPageSnapEnabled(false)
            view.setPageFlingEnabled(true)
            view.setZoom(2f)
            view.goToPage(0)
            relayout(view)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            relayout(view)
            view.scrollToContentOffset(500f)
        }
        instrumentation.waitForIdleSync()
        var handled = false
        instrumentation.runOnMainSync {
            // Page 0 is 2100 px wide at 2x in a 1080 px viewport and the
            // viewport is inside it: the fling pans within the page, clamped
            // to 2100 - 1080 = 1020 px.
            handled = view.onFlingListener?.onFling(4000, 0) == true
        }
        assertTrue("bounded horizontal fling should be handled", handled)
        waitFor(instrumentation) {
            kotlin.math.abs(view.contentOffsetPx() - 1020f) < 8f
        }
        instrumentation.runOnMainSync {
            view.release()
            activity.finish()
        }
        instrumentation.waitForIdleSync()
        document.close()
        file.delete()
    }

    @Test
    fun verticalBoundedFlingPansInsideThePage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-vertical-bounded-fling.pdf")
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
            view.setPageSnapEnabled(false)
            view.setPageFlingEnabled(true)
            activity.root.addView(view, FrameLayout.LayoutParams(1080, 1920))
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("vertical fling render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 500f }

        instrumentation.runOnMainSync {
            relayout(view)
            view.setZoom(2f)
            view.goToPage(0)
        }
        instrumentation.waitForIdleSync()
        waitFor(instrumentation) { view.zoomLevel > 1.9f }
        instrumentation.runOnMainSync {
            relayout(view)
            view.scrollToContentOffset(500f)
        }
        instrumentation.waitForIdleSync()

        var handled = false
        instrumentation.runOnMainSync {
            // At 2x the first page is taller than the 1920 px viewport, so a
            // vertical fling pans within that page instead of turning it.
            handled = view.onFlingListener?.onFling(0, 4000) == true
        }
        assertTrue("bounded vertical fling should be handled", handled)
        waitFor(instrumentation) { view.contentOffsetPx() > 900f }
        instrumentation.runOnMainSync {
            assertEquals("bounded fling must not turn the page", 0, view.currentPage)
            view.release()
            activity.finish()
        }
        instrumentation.waitForIdleSync()
        document.close()
        file.delete()
    }

    @Test
    fun horizontalRtlOffsetsFollowLogicalOrder() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-rtl-offset.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setFitEachPage(false)
            view.setRtlEnabled(true)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal rtl render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) {
            kotlin.math.abs(view.pageSizeAt(0, 1f).first - 1050f) < 1f
        }
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(2835f, view.documentLengthAt(1f), 2f)
            assertEquals(1050f, view.pageOriginInDocument(1).first, 1f)
            view.goToPage(1)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(1, view.currentPage)
            assertEquals(1050f, view.contentOffsetPx(), 12f)
            val bounds1 = view.pageViewBoundsForTest(1)
            assertNotNull(bounds1)
            assertEquals(0f, bounds1!!.left, 2f)
            assertEquals(360f, bounds1.top, 1.5f)
            assertEquals(1080f, bounds1.width(), 2f)
            assertEquals(1397f, bounds1.height(), 2f)
            view.goToPage(0)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            relayout(view)
            assertEquals(0, view.currentPage)
            assertEquals(0f, view.contentOffsetPx(), 12f)
            val bounds0 = view.pageViewBoundsForTest(0)
            assertNotNull(bounds0)
            assertEquals(30f, bounds0!!.left, 2f)
            assertEquals(316f, bounds0.top, 1.5f)
            assertEquals(1050f, bounds0.width(), 2f)
            assertEquals(1485f, bounds0.height(), 2f)
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun horizontalLinkCoordinatesMapToPageSpace() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-link.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        val taps = CopyOnWriteArrayList<PageLinkTap>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal link render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) {
            kotlin.math.abs(view.pageSizeAt(0, 1f).first - 1080f) < 1f
        }
        instrumentation.runOnMainSync {
            view.onLinkTap = { tap -> taps.add(tap) }
            view.setLinks(
                0,
                listOf(PdfLink(0.1f, 0.1f, 0.3f, 0.3f, uri = "https://example.com"))
            )
            relayout(view)
            val bounds = view.pageViewBoundsForTest(0)
            assertNotNull(bounds)
            tap(view, bounds!!.left + bounds.width() * 0.2f, bounds.top + bounds.height() * 0.2f)
        }
        waitFor(instrumentation) { taps.isNotEmpty() }
        val event = taps.single()
        val bounds = view.pageViewBoundsForTest(0)!!
        assertEquals(0, event.displayPage)
        assertEquals("https://example.com", event.link.uri)
        assertEquals(bounds.left, event.pageLeft, 2f)
        assertEquals(bounds.top, event.pageTop, 2f)
        assertEquals(bounds.width(), event.pageWidth, 2f)
        assertEquals(bounds.height(), event.pageHeight, 2f)
        assertEquals(bounds.left + bounds.width() * 0.1f, event.linkLeft, 2f)
        assertEquals(bounds.top + bounds.height() * 0.1f, event.linkTop, 2f)
        assertEquals(bounds.left + bounds.width() * 0.3f, event.linkRight, 2f)
        assertEquals(bounds.top + bounds.height() * 0.3f, event.linkBottom, 2f)
        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
    }

    @Test
    fun horizontalRotationSwapsPageGeometryAndRenders() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-horizontal-rotation.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDisplayMode(PageDisplayMode.HORIZONTAL)
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("horizontal rotation render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) {
            kotlin.math.abs(view.pageSizeAt(0, 1f).first - 1080f) < 1f
        }
        val rotatedReady = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.onPageReady = { page -> if (page == 0) rotatedReady.countDown() }
            view.setRotation(90)
            relayout(view)
        }
        assertTrue("rotated horizontal render timed out", rotatedReady.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        instrumentation.runOnMainSync {
            relayout(view)
            // The 595x842 page rotates to 842x595 pt, then fits the
            // horizontal viewport width: 1080 x floor(1080 / (842/595)) = 1080x763.
            assertEquals(1080f, view.pageSizeAt(0, 1f).first, 2f)
            assertEquals(763f, view.pageSizeAt(0, 1f).second, 2f)
            val bounds = view.pageViewBoundsForTest(0)
            assertNotNull(bounds)
            assertEquals(1080f, bounds!!.width(), 2f)
            assertEquals(763f, bounds.height(), 2f)
            assertEquals(960f, bounds.centerY(), 2f)
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun doubleTapAnimatesOnAttachedView() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-doubletap-attached.pdf")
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
            activity.root.addView(view, FrameLayout.LayoutParams(1080, 1920))
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("double tap render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        waitFor(instrumentation) { view.pageSizeAt(0, 1f).first > 100f }
        instrumentation.runOnMainSync {
            relayout(view)
            view.setZoomBounds(1f, 3f)
            view.setMidZoom(1.5f)
            view.setZoom(1f)
            view.setDoubleTapEnabled(true)
            assertTrue(view.isAttachedToWindow)
            doubleTap(view, 540f, 960f)
        }
        waitFor(instrumentation) {
            kotlin.math.abs(view.zoomLevel - 1.5f) < 0.02f
        }
        instrumentation.runOnMainSync {
            assertEquals(null, error.get())
            view.release()
            activity.finish()
        }
        instrumentation.waitForIdleSync()
        document.close()
        file.delete()
    }

    @Test
    fun invalidatingRendersRecyclesCachedBitmaps() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-cache-recycle.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        val first = view.cachedBitmapForTest(0)
        assertNotNull(first)
        assertFalse(first!!.isRecycled)

        instrumentation.runOnMainSync { view.setRotation(90) }
        assertTrue(
            "cached page bitmap should be recycled when renders are invalidated",
            first.isRecycled
        )

        val rotated = CountDownLatch(1)
        instrumentation.runOnMainSync {
            view.onPageReady = { page -> if (page == 0) rotated.countDown() }
            relayout(view)
        }
        assertTrue("rotated render timed out", rotated.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        val second = view.cachedBitmapForTest(0)
        assertNotNull(second)
        assertFalse(second!!.isRecycled)
        instrumentation.runOnMainSync { view.release() }
        assertTrue(
            "cached page bitmap should be recycled on release",
            second.isRecycled
        )

        document.close()
        file.delete()
    }

    @Test
    fun invalidationDuringOpenKeepsViewUsable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-invalidate-during-open.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDocument(document)
            // Invalidate while page metrics/rendering may still be queued.
            view.setRotation(90)
            relayout(view)
        }
        assertTrue("render after invalidation timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        instrumentation.runOnMainSync {
            val bitmap = view.cachedBitmapForTest(0)
            assertNotNull(bitmap)
            assertFalse(bitmap!!.isRecycled)
            view.release()
        }
        document.close()
        file.delete()
    }

    @Test
    fun releaseWhileRenderIsPendingIsSafe() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-release-pending.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it) }
            view.setDocument(document)
            relayout(view)
            view.release()
        }
        instrumentation.waitForIdleSync()
        assertTrue("cached bitmap must be empty after release", view.cachedBitmapForTest(0) == null)
        assertEquals(null, error.get())
        document.close()
        file.delete()
    }

    @Test
    fun trimMemoryKeepsDisplayedPageBitmapAlive() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-trim-page.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }
        val displayed = view.cachedBitmapForTest(0)
        assertNotNull(displayed)
        assertFalse(displayed!!.isRecycled)

        instrumentation.runOnMainSync {
            view.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        }
        assertTrue("page cache should be empty after trimMemory", view.cachedBitmapForTest(0) == null)
        assertFalse("displayed bitmap must not be recycled", displayed.isRecycled)
        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
    }

    @Test
    fun trimMemoryKeepsDisplayedTileBitmapAlive() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = openAsset(context, "sample.pdf", "viewer-trim-tile.pdf")
        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val ready = CountDownLatch(1)
        val error = AtomicReference<Throwable?>()
        lateinit var view: BilanPdfPageView
        instrumentation.runOnMainSync {
            view = BilanPdfPageView(context)
            view.onError = { error.set(it); ready.countDown() }
            view.onPageReady = { page -> if (page == 0) ready.countDown() }
            view.setDocument(document)
            relayout(view)
        }
        assertTrue("initial render timed out", ready.await(15, TimeUnit.SECONDS))
        error.get()?.let { throw AssertionError("render failed", it) }

        instrumentation.runOnMainSync {
            view.setZoom(4f)
            relayout(view)
        }
        waitFor(instrumentation) { view.isPageTiledForTest(0) }
        waitFor(instrumentation) {
            val tile = view.firstCachedTileForTest()
            tile != null && view.imageForTest(0)?.isShowingBitmap(tile) == true
        }
        val displayedTile = view.firstCachedTileForTest()
        assertNotNull(displayedTile)
        assertFalse(displayedTile!!.isRecycled)

        instrumentation.runOnMainSync {
            view.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        }
        assertFalse("displayed tile must not be recycled", displayedTile.isRecycled)
        instrumentation.runOnMainSync { view.release() }
        document.close()
        file.delete()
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

    /** Dispatches a single-pointer drag; call on the main thread. */
    private fun drag(
        view: View,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        steps: Int = 14
    ) {
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(
            downTime, downTime, MotionEvent.ACTION_DOWN, startX, startY, 0
        )
        view.dispatchTouchEvent(down)
        down.recycle()
        for (step in 1..steps) {
            val eventTime = downTime + 16L * step
            val x = startX + (endX - startX) * step / steps
            val y = startY + (endY - startY) * step / steps
            val move = MotionEvent.obtain(
                downTime, eventTime, MotionEvent.ACTION_MOVE, x, y, 0
            )
            view.dispatchTouchEvent(move)
            move.recycle()
        }
        val up = MotionEvent.obtain(
            downTime,
            downTime + 16L * (steps + 1),
            MotionEvent.ACTION_UP,
            endX,
            endY,
            0
        )
        view.dispatchTouchEvent(up)
        up.recycle()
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

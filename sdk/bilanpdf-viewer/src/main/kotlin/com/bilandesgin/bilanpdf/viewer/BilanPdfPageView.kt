package com.bilandesgin.bilanpdf.viewer

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.LruCache
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.engine.BitmapRenderResult
import com.bilandesgin.bilanpdf.engine.PdfLink
import com.bilandesgin.bilanpdf.engine.PdfPageInfo
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.engine.RenderRegion
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Continuous, vertically scrolling PDF viewer.
 *
 * Pages are rendered lazily on one worker thread, cached in an LRU cache sized
 * to a fraction of the heap, and re-rendered when a recycled item is rebound.
 * The caller owns the document and must close it; call [release] when done.
 */
class BilanPdfPageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pageAdapter = PageAdapter()

    private val tapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!doubleTapEnabled) return false
                val mid = midZoomValue
                    .takeIf { it.isFinite() && it > 0f }
                    ?.coerceIn(minZoom, maxZoom)
                    ?: minOf(DEFAULT_MID_ZOOM, maxZoom)
                val target = when {
                    zoom < mid -> mid
                    zoom < maxZoom -> maxZoom
                    else -> minZoom
                }
                setZoomAround(target, e.x, e.y)
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (onTap?.invoke(e) == true) return true
                handleLinkTap(e.x, e.y)
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                onLongPress?.invoke(e)
            }
        }
    )

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private var pending = 1f

            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                pending = zoom
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                pending = (pending * detector.scaleFactor).coerceIn(minZoom, maxZoom)
                if (renderDuringScaleEnabled && pending != zoom) {
                    setZoomAround(pending, detector.focusX, detector.focusY)
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                if (pending != zoom) {
                    setZoomAround(pending, detector.focusX, detector.focusY)
                }
            }
        }
    )

    private val cache = object : LruCache<Int, Bitmap>(cacheSizeBytes()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    /** One tile of a large page, in the full-page render space. */
    private data class TileKey(
        val generation: Int,
        val page: Int,
        val column: Int,
        val row: Int
    )

    /** Full-page state while a holder is in tiled mode. */
    private class TileState(
        val page: Int,
        val generation: Int,
        val width: Int,
        val height: Int
    )

    /** Small bitmaps of huge pages; the viewport only keeps a few alive. */
    private val tileCache = object : LruCache<TileKey, Bitmap>(cacheSizeBytes()) {
        override fun sizeOf(key: TileKey, value: Bitmap): Int = value.byteCount
    }

    /** Tiles queued or rendering, and tiles that failed for this generation. */
    private val tilesRendering = ConcurrentHashMap.newKeySet<TileKey>()
    private val failedTiles = ConcurrentHashMap.newKeySet<TileKey>()

    /** Pixel budget for one rendered page: the cache budget at 4 bytes per pixel. */
    private val bitmapPixelBudget: Long = cacheSizeBytes().toLong() / BYTES_PER_PIXEL

    /**
     * Invalidates in-flight renders when the page size changes (zoom, fit,
     * display mode, two-page, document). Without it a slow task could put a
     * bitmap rendered for the old size back into the cache.
     */
    private val renderLock = Any()

    /** Prefetched pages currently queued or rendering, keyed by generation and page. */
    private val prefetching = ConcurrentHashMap.newKeySet<Long>()

    @Volatile
    private var renderGeneration = 0

    /** Page height / width, filled lazily so zoom can anchor on the page center. */
    private val pageAspects = ConcurrentHashMap<Int, Float>()

    /** Normalized annotation rectangles by page index. */
    private val annotations = HashMap<Int, List<PageAnnotationMark>>()

    /** Link rectangles by page index. */
    private val links = HashMap<Int, List<PdfLink>>()

    /** Optional display order over a subset of document pages (display index -> document page). */
    @Volatile
    private var pageOrder: List<Int>? = null

    /** Whether PDF annotations are passed to the engine when rendering. */
    @Volatile
    private var annotationRendering = true

    /** Called on the main thread for a tapped link. */
    var onLinkTapped: ((pageIndex: Int, link: PdfLink) -> Unit)? = null

    /** Like [onLinkTapped], with tap and mapped link coordinates. */
    var onLinkTap: ((PageLinkTap) -> Unit)? = null

    /** Called on a single tap; returning true consumes the tap (no link handling). */
    var onTap: ((MotionEvent) -> Boolean)? = null

    /** Called when the user long-presses a page, while long press is enabled. */
    var onLongPress: ((MotionEvent) -> Unit)? = null

    /**
     * Called at the end of each page overlay's draw with the overlay canvas,
     * its width and height in pixels, and the display position.
     */
    var onDrawPage: ((canvas: Canvas, width: Float, height: Float, displayPage: Int) -> Unit)? = null

    /** Selectable text runs by page index. */
    private val textRuns = HashMap<Int, List<PageTextRun>>()

    private var selectionMode = SelectionMode.OFF

    /** Color used by [SelectionMode.MARKER] (ARGB). */
    @Volatile
    var markerColor: Int = DEFAULT_MARKER_COLOR

    /** Called on the main thread when a marker stroke creates a highlight. */
    var onHighlightAdded: ((pageIndex: Int, mark: PageAnnotationMark) -> Unit)? = null

    /** Called on the main thread when [undoLastHighlight] removes one. */
    var onHighlightRemoved: ((pageIndex: Int, mark: PageAnnotationMark) -> Unit)? = null

    private data class MarkerEntry(val page: Int, val mark: PageAnnotationMark)

    /** Highlights created in marker mode during this session, newest last. */
    private val markerHistory = ArrayDeque<MarkerEntry>()

    /** Called on the main thread with the selected words in selection mode. */
    var onTextSelected: ((pageIndex: Int, runs: List<PageTextRun>) -> Unit)? = null

    private val nightFilter = ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                -0.85f, 0f, 0f, 0f, 222f,
                0f, -0.85f, 0f, 0f, 222f,
                0f, 0f, -0.85f, 0f, 222f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )

    @Volatile
    private var document: BilanPdfDocument? = null

    @Volatile
    private var zoom = 1f

    @Volatile
    private var minZoom = MIN_ZOOM

    @Volatile
    private var maxZoom = MAX_ZOOM

    /** Content point kept under the focus of an in-progress zoom, if any. */
    private var pendingFocus: ZoomFocus? = null

    private data class ZoomFocus(
        val page: Int,
        val normalizedX: Float,
        val focusXInItem: Float,
        val normalizedY: Float,
        val focusY: Float
    )

    @Volatile
    private var nightMode = false

    @Volatile
    private var released = false

    @Volatile
    private var doubleTapEnabled = true

    @Volatile
    private var swipeEnabled = true

    @Volatile
    private var pageSpacingPx = 0

    /** Page size in PDF points by display position, for AndroidPdfViewer-style layout. */
    private val pageMetrics = ConcurrentHashMap<Int, PageLayoutCalculator.PageSpec>()

    @Volatile
    private var metricsToken = 0

    /**
     * True once every displayed page's point size has been read (or the page
     * metrics load was skipped because there are no pages). Main-thread only.
     */
    private var metricsLoaded = false

    /** Main-thread callbacks waiting for the current page metrics pass. */
    private val metricsWaiters = ArrayList<() -> Unit>()

    private var fitMode = PageFitMode.WIDTH
    private var displayMode = PageDisplayMode.VERTICAL
    private var doublePage = false
    private var pageSnapEnabled = false
    private var pageFlingEnabled = false
    private var fitEachPage = true
    private var autoSpacing = false
    private var rtlEnabled = false
    private var bestQualityEnabled = false
    private var renderDuringScaleEnabled = false

    @Volatile
    private var antialiasingEnabled = true

    @Volatile
    private var midZoomValue = DEFAULT_MID_ZOOM

    private var rotationDegrees = 0
    private var current = 0

    /** Called on the main thread whenever the visible page changes. */
    var onPageRendered: ((pageIndex: Int) -> Unit)? = null

    /** Called on the main thread when a page bitmap is ready to display. */
    var onPageReady: ((pageIndex: Int) -> Unit)? = null

    /** Called on the main thread when rendering fails. */
    var onError: ((Throwable) -> Unit)? = null

    /** Called on the main thread with the page index when that page fails to render. */
    var onPageError: ((pageIndex: Int, error: Throwable) -> Unit)? = null

    /** Called on the main thread while scrolling with the document progress in 0..1. */
    var onPageScrolled: ((pageIndex: Int, positionOffset: Float) -> Unit)? = null

    val pageCount: Int
        get() = pageOrder?.size ?: document?.pageCount ?: 0

    val currentPage: Int
        get() = current

    /** Current zoom factor as last applied by [setZoom]. */
    val zoomLevel: Float
        get() = zoom

    init {
        // Page direction is controlled explicitly (setRtlEnabled), so the
        // RecyclerView itself must not additionally mirror horizontal layout
        // when the app locale is RTL.
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        layoutManager = LinearLayoutManager(context)
        adapter = pageAdapter
        itemAnimator = null

        onFlingListener = object : OnFlingListener() {
            override fun onFling(velocityX: Int, velocityY: Int): Boolean =
                handlePageFling(velocityX, velocityY)
        }

        addOnScrollListener(object : OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == SCROLL_STATE_IDLE && pageSnapEnabled && !released) {
                    snapToCurrentPage()
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                // The page at the viewport center is the one being read. Using
                // the first visible child would report the previous page while
                // a short last page cannot fill the screen.
                val position = pageAtViewportCenter()
                if (position != NO_POSITION && position != current) {
                    current = position
                    pendingFocus = null
                    onPageRendered?.invoke(position)
                    // onDraw listeners are keyed to the current page.
                    if (onDrawPage != null) {
                        forEachVisibleHolder { it.overlay.invalidate() }
                    }
                }
                onPageScrolled?.invoke(current, positionOffsetValue())
                if (dy != 0 || dx != 0) {
                    forEachVisibleHolder { holder ->
                        if (holder.tiles != null) refreshTiles(holder)
                        if (onDrawPage != null) holder.overlay.invalidate()
                    }
                }
            }
        })
    }

    fun setDocument(document: BilanPdfDocument?) {
        if (released) return
        pendingFocus = null
        this.document = document
        metricsToken++
        metricsLoaded = false
        metricsWaiters.clear()
        pageMetrics.clear()
        pageAspects.clear()
        invalidateRenders()
        current = 0
        startPageMetricsLoad()
        pageAdapter.notifyDataSetChanged()
        if (document != null) {
            scrollToPosition(0)
        }
    }

    /**
     * Library hook (not intended for app code): runs [callback] on the main
     * thread once the current page metrics pass is complete. Used by
     * `bilanpdf-compat-androidpdfviewer` so `onLoadComplete` does not fire
     * before largest-page/fit-each-page geometry is available.
     */
    @JvmSynthetic
    fun awaitPageMetrics(callback: () -> Unit) {
        if (metricsLoaded) callback() else metricsWaiters.add(callback)
    }

    /**
     * Shows only [pages] in this order (document page indices). `null` restores
     * the full document order. Invalid pages are ignored.
     */
    fun setPageOrder(pages: List<Int>?) {
        if (released) return
        val doc = document
        pendingFocus = null
        pageOrder = when {
            pages == null -> null
            doc == null -> emptyList()
            else -> pages.filter { it in 0 until doc.pageCount }
        }
        metricsToken++
        metricsLoaded = false
        pageMetrics.clear()
        pageAspects.clear()
        invalidateRenders()
        current = 0
        startPageMetricsLoad()
        pageAdapter.notifyDataSetChanged()
        if (pageCount > 0) scrollToPosition(0)
    }

    /**
     * Reads every displayed page's point size on the worker thread so the
     * AndroidPdfViewer-style layout (largest-page scaling and auto-spacing) has
     * all page geometry before pages are laid out.
     */
    private fun startPageMetricsLoad() {
        val doc = document
        val count = pageCount
        if (doc == null || count <= 0) {
            metricsLoaded = true
            flushMetricsWaiters()
            return
        }
        val token = ++metricsToken
        val order = pageOrder?.toList()
        try {
            executor.execute {
                if (released || token != metricsToken) return@execute
                var changed = false
                for (position in 0 until count) {
                    if (released || token != metricsToken) return@execute
                    val sourcePage = order?.getOrNull(position) ?: position
                    try {
                        val info = doc.pageInfo(sourcePage)
                        if (info.widthPoints > 0f && info.heightPoints > 0f) {
                            pageMetrics[position] = PageLayoutCalculator.PageSpec(
                                info.widthPoints,
                                info.heightPoints
                            )
                            pageAspects[position] = info.heightPoints / info.widthPoints
                            changed = true
                        }
                    } catch (_: Throwable) {
                        // A broken page keeps the per-page fallback size.
                    }
                }
                mainHandler.post {
                    if (!released && token == metricsToken) {
                        metricsLoaded = true
                        if (changed) {
                            // Rebind so pages previously laid out with
                            // placeholder sizes pick up the final geometry.
                            pageAdapter.notifyDataSetChanged()
                        }
                        flushMetricsWaiters()
                    }
                }
            }
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun flushMetricsWaiters() {
        if (metricsWaiters.isEmpty()) return
        val waiters = metricsWaiters.toList()
        metricsWaiters.clear()
        waiters.forEach { it() }
    }

    /** Document page index displayed at [displayPosition]. */
    fun documentPageAt(displayPosition: Int): Int =
        pageOrder?.getOrNull(displayPosition) ?: displayPosition

    /** Display position for a document page, or -1 when it is not in the current page order. */
    fun displayPositionForDocumentPage(documentPage: Int): Int {
        val order = pageOrder ?: return documentPage
        return order.indexOf(documentPage)
    }

    fun goToPage(index: Int) {
        goToPage(index, smooth = false)
    }

    /** Jumps to [index]; when [smooth] is true the list scrolls there with an animation. */
    fun goToPage(index: Int, smooth: Boolean) {
        val count = pageCount
        if (count == 0) return
        val target = index.coerceIn(0, count - 1)
        current = target
        pendingFocus = null
        if (smooth) smoothScrollToPosition(target) else scrollToPosition(target)
        onPageRendered?.invoke(target)
    }

    // ------------------------------------------------------------ layout and compatibility queries

    private fun currentColumnWidth(): Int {
        val span = if (doublePage && displayMode == PageDisplayMode.VERTICAL) 2 else 1
        val full = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        return (full / span).coerceAtLeast(1)
    }

    private fun currentViewportHeight(): Int =
        (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).coerceAtLeast(1)

    /** Computes the vertical layout; returns null in horizontal mode or before page metrics arrive. */
    private fun layoutFor(
        columnWidth: Float,
        viewportHeight: Float
    ): PageLayoutCalculator.Layout? {
        if (displayMode != PageDisplayMode.VERTICAL) return null
        val count = pageCount
        if (count <= 0 || columnWidth <= 0f || viewportHeight <= 0f) return null
        val rotated = rotationDegrees % 180 != 0
        val specs = ArrayList<PageLayoutCalculator.PageSpec>(count)
        for (index in 0 until count) {
            val metric = pageMetrics[index] ?: return null
            specs.add(
                if (rotated) {
                    PageLayoutCalculator.PageSpec(metric.height, metric.width)
                } else {
                    metric
                }
            )
        }
        return PageLayoutCalculator.calculate(
            sizes = specs,
            viewportWidth = columnWidth,
            viewportHeight = viewportHeight,
            fitMode = fitMode,
            fitEachPage = fitEachPage,
            autoSpacing = autoSpacing,
            spacingPx = pageSpacingPx.toFloat(),
            vertical = true
        )
    }

    private fun currentLayout(): PageLayoutCalculator.Layout? =
        layoutFor(currentColumnWidth().toFloat(), currentViewportHeight().toFloat())

    /** Display position of the page at the viewport center, or [NO_POSITION]. */
    private fun pageAtViewportCenter(): Int {
        if (displayMode == PageDisplayMode.VERTICAL) {
            val layout = currentLayout()
            if (layout != null) {
                val offset = contentOffsetPx() + currentViewportHeight() / 2f
                return PageLayoutCalculator.pageAtOffset(layout, offset, zoom)
                    .coerceIn(0, layout.pages.lastIndex)
            }
        }
        val center = findChildViewUnder(width / 2f, height / 2f)
        if (center != null) return getChildAdapterPosition(center)
        return (layoutManager as? LinearLayoutManager)?.findFirstVisibleItemPosition()
            ?: NO_POSITION
    }

    /** Effective per-page bitmap budget; best quality doubles it. */
    private fun effectiveBitmapPixelBudget(): Long =
        if (bestQualityEnabled) bitmapPixelBudget * 2 else bitmapPixelBudget

    internal fun effectivePixelBudgetForTest(): Long = effectiveBitmapPixelBudget()

    internal fun isPageTiledForTest(position: Int): Boolean =
        (findViewHolderForAdapterPosition(position) as? PageHolder)?.tiles != null

    internal fun imageForTest(position: Int): TiledImageView? =
        (findViewHolderForAdapterPosition(position) as? PageHolder)?.image

    internal fun isRenderDuringScaleEnabledForTest(): Boolean = renderDuringScaleEnabled

    /** Page frame bounds in view coordinates (including current scroll). */
    internal fun pageViewBoundsForTest(position: Int): RectF? {
        val holder = findViewHolderForAdapterPosition(position) as? PageHolder ?: return null
        val left = holder.itemView.left + holder.container.left + holder.frame.left -
            holder.scroll.scrollX
        val top = holder.itemView.top + holder.container.top + holder.frame.top -
            holder.scroll.scrollY
        return RectF(
            left.toFloat(),
            top.toFloat(),
            left + holder.frame.width.toFloat(),
            top + holder.frame.height.toFloat()
        )
    }

    /**
     * Displayed page size in pixels at [zoomLevel] (at zoom 1 by default for
     * compatibility callers passing 1f). Horizontal mode fits the page to the
     * viewport; vertical mode uses the AndroidPdfViewer-style layout.
     */
    fun pageSizeAt(index: Int, zoomLevel: Float = zoom): Pair<Float, Float> {
        if (index !in 0 until pageCount) return 0f to 0f
        val safeZoom = if (zoomLevel.isFinite() && zoomLevel > 0f) zoomLevel else 1f
        if (displayMode == PageDisplayMode.HORIZONTAL) {
            val metric = pageMetrics[index]
            val aspect = metric?.takeIf { it.width > 0f && it.height > 0f }
                ?.let { it.height / it.width }
                ?: pageAspects[index]
                ?: PLACEHOLDER_ASPECT
            val viewportWidth =
                (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
                    .coerceAtLeast(1).toFloat()
            val viewportHeight =
                (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels)
                    .coerceAtLeast(1).toFloat()
            var w = viewportWidth
            var h = w * aspect
            if (h > viewportHeight) {
                h = viewportHeight
                w = h / aspect
            }
            return w * safeZoom to h * safeZoom
        }
        val geometry = currentLayout()?.pages?.getOrNull(index)
        if (geometry != null) return geometry.width * safeZoom to geometry.height * safeZoom
        val metric = pageMetrics[index]
        val aspect = metric?.takeIf { it.width > 0f && it.height > 0f }
            ?.let { it.height / it.width }
            ?: pageAspects[index]
            ?: PLACEHOLDER_ASPECT
        val (w, h) = verticalFrameSize(
            aspect,
            currentColumnWidth(),
            currentViewportHeight(),
            1f
        )
        return w * safeZoom to h * safeZoom
    }

    fun pageWidthAt(index: Int, zoomLevel: Float = zoom): Float =
        pageSizeAt(index, zoomLevel).first

    fun pageHeightAt(index: Int, zoomLevel: Float = zoom): Float =
        pageSizeAt(index, zoomLevel).second

    /** Document length along the scrolling axis in pixels at [zoomLevel]. */
    fun documentLengthAt(zoomLevel: Float = zoom): Float {
        val count = pageCount
        if (count <= 0) return 0f
        val safeZoom = if (zoomLevel.isFinite() && zoomLevel > 0f) zoomLevel else 1f
        if (displayMode == PageDisplayMode.VERTICAL) {
            val layout = currentLayout()
            if (layout != null) return layout.documentLength * safeZoom
            var total = 0f
            for (index in 0 until count) total += pageSizeAt(index, 1f).second
            total += pageSpacingPx * (count - 1)
            return total * safeZoom
        }
        val viewport = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
            .coerceAtLeast(1).toFloat()
        return count * viewport
    }

    /** Current scroll offset along the primary axis, in pixels from the document start. */
    fun contentOffsetPx(): Float = primaryScrollOffsetPx().toFloat()

    /** Maximum scroll offset along the primary axis in pixels. */
    fun maxScrollOffsetPx(): Float {
        if (displayMode == PageDisplayMode.VERTICAL) {
            val layout = currentLayout()
            if (layout != null) {
                val viewport = currentViewportHeight().toFloat()
                return (layout.documentLength * zoom - viewport).coerceAtLeast(0f)
            }
            return (computeVerticalScrollRange() - computeVerticalScrollExtent())
                .coerceAtLeast(0).toFloat()
        }
        val range = (computeHorizontalScrollRange() - computeHorizontalScrollExtent()).toFloat()
        if (range > 0f) return range
        val count = pageCount
        val viewport = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
            .coerceAtLeast(1).toFloat()
        return ((count - 1).coerceAtLeast(0) * viewport)
    }

    /** Continuous document progress in 0..1 based on the current offsets. */
    fun positionOffsetValue(): Float {
        val max = maxScrollOffsetPx()
        if (max <= 0f) return 0f
        return (primaryScrollOffsetPx() / max).coerceIn(0f, 1f)
    }

    /** Scrolls instantly to a primary-axis content offset in pixels. */
    fun scrollToContentOffset(offsetPx: Float): Boolean {
        if (displayMode == PageDisplayMode.VERTICAL) {
            val viewport = height.takeIf { it > 0 } ?: 0
            val max = maxScrollOffsetPx()
            val target = offsetPx.coerceIn(0f, max)
            val current = primaryScrollOffsetPx().toFloat()
            val delta = target - current
            if (abs(delta) < 0.5f) return false
            scrollBy(0, delta.roundToInt())
            return true
        }
        val max = maxScrollOffsetPx()
        val target = offsetPx.coerceIn(0f, max)
        val current = primaryScrollOffsetPx().toFloat()
        val delta = target - current
        if (abs(delta) < 0.5f) return false
        scrollBy(delta.roundToInt(), 0)
        return true
    }

    /** Scrolls to a continuous document progress in 0..1, like `setPositionOffset`. */
    fun scrollToProgress(progress: Float) {
        val count = pageCount
        if (count <= 0) return
        val clamped = progress.coerceIn(0f, 1f)
        val targetOffset = maxScrollOffsetPx() * clamped
        scrollToContentOffset(targetOffset)
        val targetPage = if (displayMode == PageDisplayMode.VERTICAL) {
            val layout = currentLayout()
            if (layout != null) {
                PageLayoutCalculator.pageAtOffset(
                    layout,
                    targetOffset + currentViewportHeight() / 2f,
                    zoom
                ).coerceIn(0, count - 1)
            } else {
                pageAtPositionOffset(clamped)
            }
        } else {
            val viewport = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
                .coerceAtLeast(1).toFloat()
            ((targetOffset + viewport / 2f) / viewport).toInt().coerceIn(0, count - 1)
        }
        if (targetPage != current) {
            current = targetPage
            pendingFocus = null
            onPageRendered?.invoke(targetPage)
        }
    }

    /** Page index at a document progress in 0..1, matching AndroidPdfViewer's lookup. */
    fun pageAtPositionOffset(progress: Float): Int {
        val count = pageCount
        if (count <= 0) return 0
        val clamped = progress.coerceIn(0f, 1f)
        if (displayMode == PageDisplayMode.VERTICAL) {
            val layout = currentLayout()
            if (layout != null) {
                return PageLayoutCalculator.pageAtOffset(
                    layout,
                    layout.documentLength * zoom * clamped,
                    zoom
                )
            }
        }
        return (clamped * count).toInt().coerceIn(0, count - 1)
    }

    /**
     * True when the visible viewport is completely inside the current page
     * along the scrolling axis (AndroidPdfViewer's `pageFillsScreen`).
     */
    fun pageFillsScreen(): Boolean {
        if (pageCount <= 0 || current !in 0 until pageCount) return false
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val viewport = (if (vertical) currentViewportHeight() else width).toFloat()
        if (viewport <= 0f) return false
        if (vertical) {
            val layout = currentLayout()
            val geometry = layout?.pages?.getOrNull(current)
            if (layout != null && geometry != null) {
                val pageOffset = geometry.offset * zoom
                val pageLength = geometry.height * zoom
                val scroll = primaryScrollOffsetPx().toFloat()
                return scroll > pageOffset && scroll + viewport < pageOffset + pageLength
            }
        }
        val size = pageSizeAt(current, 1f)
        val pageLength = if (vertical) size.second else size.first
        return pageLength > viewport
    }

    /**
     * True when the whole document length at zoom 1 fits inside the viewport,
     * matching AndroidPdfViewer's `documentFitsView`.
     */
    fun documentFitsView(): Boolean {
        if (pageCount <= 0) return false
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val viewport = (if (vertical) currentViewportHeight() else width).toFloat()
        if (viewport <= 0f) return false
        return documentLengthAt(1f) < viewport
    }

    /**
     * Top-left corner of a displayed page in document coordinates at the
     * current zoom, matching AndroidPdfViewer's page offsets: primary-axis page
     * offset and cross-axis secondary offset, in pixels.
     */
    fun pageOriginInDocument(index: Int): Pair<Float, Float> {
        if (index !in 0 until pageCount) return 0f to 0f
        if (displayMode == PageDisplayMode.VERTICAL) {
            val layout = currentLayout()
            val geometry = layout?.pages?.getOrNull(index)
            if (geometry != null) {
                return (geometry.secondaryOffset * zoom) to (geometry.offset * zoom)
            }
            // Fallback before page metrics arrive: stack pages with spacing.
            var y = 0f
            for (i in 0 until index) {
                y += pageSizeAt(i, zoom).second + pageSpacingPx * zoom
            }
            return 0f to y
        }
        val viewportWidth =
            (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
                .coerceAtLeast(1).toFloat()
        val viewportHeight =
            (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels)
                .coerceAtLeast(1).toFloat()
        val size = pageSizeAt(index, 1f)
        val secondaryY = ((viewportHeight - size.second * zoom) / 2f).coerceAtLeast(0f)
        return (index * viewportWidth) to secondaryY
    }

    private fun primaryScrollOffsetPx(): Int =
        if (displayMode == PageDisplayMode.VERTICAL) {
            exactVerticalScrollOffset() ?: computeVerticalScrollOffset()
        } else {
            computeHorizontalScrollOffset()
        }

    /**
     * Exact vertical scroll offset in pixels. RecyclerView's scrollbar offset
     * estimates the offset from the average item height, which drifts with
     * pages of different sizes; this derives it from the laid-out first child
     * and the page layout geometry instead.
     */
    private fun exactVerticalScrollOffset(): Int? {
        val layout = currentLayout() ?: return null
        val holder = firstVisibleHolder() ?: return null
        val position = holder.bindingAdapterPosition
        if (position !in layout.pages.indices) return null
        val z = zoom
        var start = 0
        for (index in 0 until position) {
            val page = layout.pages[index]
            start += (page.leadingMargin * z).roundToInt().coerceAtLeast(0)
            start += (page.height * z).roundToInt().coerceAtLeast(1)
            start += (page.trailingMargin * z).roundToInt().coerceAtLeast(0)
        }
        start += (layout.pages[position].leadingMargin * z).roundToInt().coerceAtLeast(0)
        return (start - holder.itemView.top).coerceAtLeast(0)
    }

    private fun firstVisibleHolder(): PageHolder? {
        var best: PageHolder? = null
        var bestPos = Int.MAX_VALUE
        for (index in 0 until childCount) {
            val holder = getChildViewHolder(getChildAt(index)) as? PageHolder ?: continue
            val pos = holder.bindingAdapterPosition
            if (pos == NO_POSITION) continue
            if (pos < bestPos) {
                bestPos = pos
                best = holder
            }
        }
        return best
    }

    private fun handlePageFling(velocityX: Int, velocityY: Int): Boolean {
        if (!pageFlingEnabled || released) return false
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val primaryVelocity = if (vertical) velocityY else velocityX
        if (primaryVelocity == 0) return false
        // Only fling along the swiping axis, like AndroidPdfViewer's
        // checkDoPageFling (which compares abs velocities).
        if (vertical) {
            if (abs(velocityX) >= abs(velocityY)) return false
        } else {
            if (abs(velocityY) >= abs(velocityX)) return false
        }
        if (pageFillsScreen()) {
            // Bounded fling: stay inside the page that already fills the viewport.
            if (!vertical) {
                val layout = if (pageCount > 0) currentLayout() else null
                if (layout == null) return false
                return boundedPageFling(layout, primaryVelocity, vertical = false)
            }
            val layout = currentLayout() ?: return false
            return boundedPageFling(layout, primaryVelocity, vertical = true)
        }
        if (pageCount <= 1) return false
        val forward = if (!vertical && rtlEnabled) {
            primaryVelocity < 0
        } else {
            primaryVelocity > 0
        }
        val target = (current + if (forward) 1 else -1).coerceIn(0, pageCount - 1)
        if (target == current) return true
        goToPage(target, smooth = true)
        return true
    }

    private fun boundedPageFling(
        layout: PageLayoutCalculator.Layout,
        velocity: Int,
        vertical: Boolean
    ): Boolean {
        val geometry = layout.pages.getOrNull(current) ?: return false
        val viewport = (if (vertical) currentViewportHeight() else width).toFloat()
        if (vertical) {
            val pageOffset = geometry.offset * zoom
            val pageLength = geometry.height * zoom
            val minScroll = pageOffset
            val maxScroll = (pageOffset + pageLength - viewport).coerceAtLeast(minScroll)
            val scroll = primaryScrollOffsetPx().toFloat()
            val delta = (velocity * 0.25f).coerceIn(-viewport, viewport)
            val target = (scroll + delta).coerceIn(minScroll, maxScroll)
            val move = target - scroll
            if (abs(move) > 1f) smoothScrollBy(0, move.roundToInt())
        } else {
            // Horizontal mode fits one page per screen; a bounded fling is a no-op.
            return true
        }
        return true
    }

    /** Snaps the current page to the viewport edge, when page snapping is enabled. */
    fun performPageSnap() {
        if (!pageSnapEnabled || released) return
        snapToCurrentPage()
    }

    private fun snapToCurrentPage() {
        if (pageCount <= 0 || released) return
        if (displayMode == PageDisplayMode.HORIZONTAL) {
            if (pageCount <= 1) return
            val viewport = width.toFloat()
            if (viewport <= 0f) return
            val scroll = primaryScrollOffsetPx().toFloat()
            val focus = ((scroll + viewport / 2f) / viewport).toInt()
                .coerceIn(0, pageCount - 1)
            val maxScroll = maxScrollOffsetPx()
            val target = (focus * viewport).coerceIn(0f, maxScroll)
            val delta = target - scroll
            if (abs(delta) > 1f) smoothScrollBy(delta.roundToInt(), 0)
            return
        }
        val layout = currentLayout() ?: return
        val viewport = height.toFloat()
        if (viewport <= 0f) return
        val scroll = primaryScrollOffsetPx().toFloat()
        if (scroll <= 0f) return
        val maxScroll = (layout.documentLength * zoom - viewport).coerceAtLeast(0f)
        val page = PageLayoutCalculator.pageAtOffset(layout, scroll + viewport / 2f, zoom)
            .coerceIn(0, layout.pages.lastIndex)
        val geometry = layout.pages[page]
        val pageOffset = geometry.offset * zoom
        val pageLength = geometry.height * zoom
        val target = when {
            viewport >= pageLength -> pageOffset - (viewport - pageLength) / 2f
            scroll <= pageOffset -> pageOffset
            scroll + viewport > pageOffset + pageLength ->
                pageOffset - viewport + pageLength
            else -> return
        }
        val clamped = target.coerceIn(0f, maxScroll)
        val delta = clamped - scroll
        if (abs(delta) > 1f) smoothScrollBy(0, delta.roundToInt())
    }

    /** Uses the largest page as the layout reference (off) or fits every page (on). */
    fun setFitEachPage(enabled: Boolean) {
        if (fitEachPage == enabled) return
        fitEachPage = enabled
        pendingFocus = null
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
    }

    /** Adds vertical slack so short pages are centered in the viewport. */
    fun setAutoSpacing(enabled: Boolean) {
        if (autoSpacing == enabled) return
        autoSpacing = enabled
        pageAdapter.notifyDataSetChanged()
    }

    /** Reverses horizontal page order and swipe direction for RTL reading. */
    fun setRtlEnabled(enabled: Boolean) {
        if (rtlEnabled == enabled) return
        rtlEnabled = enabled
        if (displayMode == PageDisplayMode.HORIZONTAL) {
            applyLayoutManager()
            scrollToPosition(current)
        }
    }

    /** Toggles bitmap filtering/antialiasing on displayed pages. */
    fun setAntialiasing(enabled: Boolean) {
        antialiasingEnabled = enabled
        forEachVisibleHolder { it.image.setAntialiasing(enabled) }
    }

    /** Higher per-page pixel budget before pages are downscaled or tiled. */
    fun setBestQuality(enabled: Boolean) {
        if (bestQualityEnabled == enabled) return
        bestQualityEnabled = enabled
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
    }

    /** When enabled, pinch zoom re-renders pages as the scale gesture updates. */
    fun setRenderDuringScaleEnabled(enabled: Boolean) {
        renderDuringScaleEnabled = enabled
    }

    /** Zoom used by the first double-tap step (AndroidPdfViewer's mid scale). */
    fun setMidZoom(value: Float) {
        midZoomValue = value
    }

    fun isPageSnapEnabled(): Boolean = pageSnapEnabled

    fun isPageFlingEnabled(): Boolean = pageFlingEnabled

    fun setPageSnapEnabled(enabled: Boolean) {
        pageSnapEnabled = enabled
    }

    fun setPageFlingEnabled(enabled: Boolean) {
        pageFlingEnabled = enabled
    }

    /** Layout manager for the current mode, double-page setting and RTL state. */
    private fun applyLayoutManager() {
        val horizontal = displayMode == PageDisplayMode.HORIZONTAL
        layoutManager = when {
            horizontal -> LinearLayoutManager(
                context,
                LinearLayoutManager.HORIZONTAL,
                rtlEnabled
            )
            doublePage -> GridLayoutManager(context, 2)
            else -> LinearLayoutManager(context)
        }
    }

    /**
     * Sets the allowed zoom range. Defaults to 0.5..4.0; the legacy compat
     * module applies AndroidPdfViewer's 1.0..3.0 defaults (or user values).
     */
    fun setZoomBounds(min: Float, max: Float) {
        require(min.isFinite() && max.isFinite() && min > 0f && max >= min) {
            "Zoom bounds must satisfy 0 < min <= max"
        }
        if (minZoom == min && maxZoom == max) return
        minZoom = min
        maxZoom = max
        val clamped = zoom.coerceIn(min, max)
        if (clamped != zoom) {
            pendingFocus = null
            applyZoom(clamped)
        }
    }

    /** Current allowed zoom range. */
    val minZoomLevel: Float
        get() = minZoom

    val maxZoomLevel: Float
        get() = maxZoom

    fun setZoom(zoom: Float) {
        val target = zoom.coerceIn(minZoom, maxZoom)
        if (target == this.zoom) return
        pendingFocus = null
        applyZoom(target)
    }

    private fun applyZoom(target: Float) {
        zoom = target
        // Horizontal mode fits one page per screen; the zoom is kept for when
        // the user switches back to vertical mode.
        if (displayMode == PageDisplayMode.HORIZONTAL) return
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
        centerCurrentPage()
    }

    /**
     * Changes the zoom while keeping the page content under
     * ([focusX], [focusY]) (view coordinates) in place. Falls back to
     * [setZoom] when the current page is not laid out yet.
     */
    fun setZoomAround(zoom: Float, focusX: Float, focusY: Float) {
        val target = zoom.coerceIn(minZoom, maxZoom)
        if (displayMode == PageDisplayMode.HORIZONTAL) {
            this.zoom = target
            return
        }
        if (target == this.zoom) return

        val aspect = pageAspects[current]
        val holder = findViewHolderForAdapterPosition(current) as? PageHolder
        if (aspect == null || holder == null ||
            holder.frame.width <= 0 || holder.frame.height <= 0
        ) {
            setZoom(target)
            return
        }

        val frameLeft =
            holder.itemView.left + holder.container.left + holder.frame.left - holder.scroll.scrollX
        val contentTop = focusY - holder.itemView.top - holder.container.top - holder.frame.top
        val normalizedX = ((focusX - frameLeft) / holder.frame.width).coerceIn(0f, 1f)
        val normalizedY = (contentTop / holder.frame.height).coerceIn(0f, 1f)
        val focusInItemX = focusX - holder.itemView.left

        val spanCount = if (doublePage && displayMode == PageDisplayMode.VERTICAL) 2 else 1
        val targetWidth = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) / spanCount
        val targetHeight = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val geometry = currentLayout()?.pages?.getOrNull(current)
        val newHeight = geometry?.let { it.height * target } ?: run {
            val base = verticalFrameSize(aspect, targetWidth, targetHeight, 1f).second
            base * target
        }
        val topMargin = geometry?.let {
            (it.leadingMargin * target).roundToInt().coerceAtLeast(0)
        } ?: 0

        pendingFocus = ZoomFocus(
            page = current,
            normalizedX = normalizedX,
            focusXInItem = focusInItemX,
            normalizedY = normalizedY,
            focusY = focusY
        )
        this.zoom = target
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
        // scrollToPositionWithOffset positions the decorated start (before the
        // item's top margin); subtract the margin so the page top lands on the
        // anchor.
        val pageOffset = (focusY - normalizedY * newHeight).toInt() - topMargin
        (layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(current, pageOffset)
    }

    /** Keeps the current page's middle in view after a zoom change. */
    private fun centerCurrentPage() {
        if (displayMode != PageDisplayMode.VERTICAL) return
        post {
            // An anchored zoom already positioned the page; do not overwrite it.
            if (pendingFocus != null) return@post
            val pageHeight = pageSizeAt(current, zoom).second
            if (pageHeight <= 0f) return@post
            val margin = currentLayout()?.pages?.getOrNull(current)?.let {
                (it.leadingMargin * zoom).roundToInt().coerceAtLeast(0)
            } ?: 0
            val offset = -((pageHeight - height) / 2).toInt().coerceAtLeast(0) - margin
            (layoutManager as? LinearLayoutManager)
                ?.scrollToPositionWithOffset(current, offset)
        }
    }

    /** Centers the horizontally scrollable page, so zoom grows from its middle. */
    private fun centerScroll(holder: PageHolder) {
        holder.scroll.post {
            val childWidth = holder.container.width.takeIf { it > 0 }
                ?: holder.container.layoutParams.width
            val max = (childWidth - holder.scroll.width).coerceAtLeast(0)
            holder.scroll.scrollTo(max / 2, 0)
        }
    }

    /**
     * Applies the horizontal anchor of [setZoomAround] once the page has its
     * final width, or falls back to centering. Runs after [PageHolder]'s
     * geometry is updated.
     */
    private fun centerOrApplyPendingFocus(holder: PageHolder, position: Int) {
        val focus = pendingFocus
        if (focus == null || focus.page != position) {
            centerScroll(holder)
            return
        }
        pendingFocus = null
        holder.scroll.post {
            val containerWidth = holder.container.width.takeIf { it > 0 }
                ?: holder.container.layoutParams.width
            val frameWidth = holder.frame.width.takeIf { it > 0 }
                ?: holder.frame.layoutParams.width
            val frameLeft = if (holder.frame.width > 0) {
                holder.frame.left
            } else {
                ((containerWidth - frameWidth) / 2).coerceAtLeast(0)
            }
            val max = (containerWidth - holder.scroll.width).coerceAtLeast(0)
            val desired = (frameLeft + focus.normalizedX * frameWidth - focus.focusXInItem).toInt()
            holder.scroll.scrollTo(desired.coerceIn(0, max), 0)
        }
    }

    /**
     * Rotates every page clockwise by [degrees] (0, 90, 180 or 270) for
     * display only: the document and the cached bitmaps are unchanged.
     * Rotation applies to the vertical display modes.
     */
    fun setRotation(degrees: Int) {
        val normalized = ((degrees % 360) + 360) % 360
        require(normalized % 90 == 0) { "rotation must be a multiple of 90" }
        if (rotationDegrees == normalized) return
        rotationDegrees = normalized
        pendingFocus = null
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
    }

    /** Current display rotation in degrees (0, 90, 180 or 270). */
    val rotation: Int
        get() = rotationDegrees

    /** Switches between width-driven and height-driven page sizing. */
    fun setFitMode(mode: PageFitMode) {
        if (fitMode == mode) return
        fitMode = mode
        if (displayMode == PageDisplayMode.HORIZONTAL) return
        pendingFocus = null
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
    }

    /**
     * Replaces the annotation rectangles drawn over pages. Rects are
     * normalized to the page (0..1); empty lists remove a page's marks.
     */
    fun setAnnotations(marks: Map<Int, List<PageAnnotationMark>>) {
        annotations.clear()
        annotations.putAll(marks)
        pageAdapter.notifyDataSetChanged()
    }

    /** Supplies link rectangles for one page (normalized to the page). */
    fun setLinks(page: Int, value: List<PdfLink>) {
        links[page] = value
    }

    /**
     * Maps a tap to the page under it and reports the link, if any. The
     * ImageView matrix handles both vertical and horizontal layouts.
     */
    private fun handleLinkTap(x: Float, y: Float): Boolean {
        val child = findChildViewUnder(x, y) ?: return false
        val position = getChildAdapterPosition(child)
        if (position == NO_POSITION) return false
        val pageLinks = links[position]?.takeIf { it.isNotEmpty() } ?: return false
        val holder = getChildViewHolder(child) as? PageHolder ?: return false
        val drawable = holder.image.drawable ?: return false

        val frameLeft = child.left + holder.container.left + holder.frame.left -
            holder.scroll.scrollX
        val frameTop = child.top + holder.container.top + holder.frame.top -
            holder.scroll.scrollY
        val localX = x - frameLeft
        val localY = y - frameTop

        val link = PageLinkHitTester.hit(
            links = pageLinks,
            x = localX,
            y = localY,
            imageMatrix = holder.image.imageMatrix,
            drawableWidth = drawable.intrinsicWidth,
            drawableHeight = drawable.intrinsicHeight
        ) ?: return false

        onLinkTapped?.invoke(position, link)

        // Actual drawn page rectangle inside the holder frame (FIT_CENTER in
        // horizontal mode can letterbox a page narrower than the frame).
        val imageBounds = RectF(
            0f,
            0f,
            drawable.intrinsicWidth.toFloat(),
            drawable.intrinsicHeight.toFloat()
        )
        holder.image.imageMatrix.mapRect(imageBounds)
        val pageLeft = frameLeft + imageBounds.left
        val pageTop = frameTop + imageBounds.top
        val pageWidth = imageBounds.width().takeIf { it > 0f }
            ?: (holder.frame.width.takeIf { it > 0 } ?: drawable.intrinsicWidth).toFloat()
        val pageHeight = imageBounds.height().takeIf { it > 0f }
            ?: (holder.frame.height.takeIf { it > 0 } ?: drawable.intrinsicHeight).toFloat()
        val bounds = floatArrayOf(
            link.left * drawable.intrinsicWidth,
            link.top * drawable.intrinsicHeight,
            link.right * drawable.intrinsicWidth,
            link.bottom * drawable.intrinsicHeight
        )
        holder.image.imageMatrix.mapPoints(bounds)
        onLinkTap?.invoke(
            PageLinkTap(
                displayPage = position,
                link = link,
                tapX = x,
                tapY = y,
                pageLeft = pageLeft,
                pageTop = pageTop,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                linkLeft = pageLeft + bounds[0] - imageBounds.left,
                linkTop = pageTop + bounds[1] - imageBounds.top,
                linkRight = pageLeft + bounds[2] - imageBounds.left,
                linkBottom = pageTop + bounds[3] - imageBounds.top
            )
        )
        return true
    }

    /** Supplies selectable words for one page (normalized rectangles). */
    fun setTextRuns(page: Int, runs: List<PageTextRun>) {
        textRuns[page] = runs
        forEachVisibleHolder { holder ->
            if (holder.bindingAdapterPosition == page) {
                holder.overlay.setTextRuns(runs)
            }
        }
    }

    /** Enables text selection or the marker pen; scrolling pauses while active. */
    fun setSelectionMode(mode: SelectionMode) {
        selectionMode = mode
        forEachVisibleHolder { it.overlay.setSelectionMode(mode != SelectionMode.OFF) }
    }

    /** @deprecated use [setSelectionMode] with a [SelectionMode]. */
    @Deprecated("Use setSelectionMode(SelectionMode)")
    fun setSelectionMode(enabled: Boolean) {
        setSelectionMode(if (enabled) SelectionMode.TEXT else SelectionMode.OFF)
    }

    /** Current selection behavior. */
    val selectionModeValue: SelectionMode
        get() = selectionMode

    /**
     * Removes the last highlight painted in marker mode.
     *
     * @return false when there is nothing to undo.
     */
    fun undoLastHighlight(): Boolean {
        val entry = markerHistory.removeLastOrNull() ?: return false
        val marks = annotations[entry.page].orEmpty().toMutableList()
        val removed = marks.remove(entry.mark)
        annotations[entry.page] = marks
        forEachVisibleHolder { holder ->
            if (holder.bindingAdapterPosition == entry.page) holder.overlay.setMarks(marks)
        }
        if (removed) onHighlightRemoved?.invoke(entry.page, entry.mark)
        return removed
    }

    /** True when [undoLastHighlight] has something to remove. */
    fun canUndoHighlight(): Boolean = markerHistory.isNotEmpty()

    private fun addHighlight(page: Int, mark: PageAnnotationMark) {
        val marks = annotations[page].orEmpty().toMutableList()
        marks.add(mark)
        annotations[page] = marks
        markerHistory.addLast(MarkerEntry(page, mark))
        forEachVisibleHolder { holder ->
            if (holder.bindingAdapterPosition == page) holder.overlay.setMarks(marks)
        }
        onHighlightAdded?.invoke(page, mark)
    }

    private fun forEachVisibleHolder(block: (PageHolder) -> Unit) {
        for (index in 0 until childCount) {
            val holder = getChildViewHolder(getChildAt(index)) as? PageHolder ?: continue
            block(holder)
        }
    }

    /**
     * Switches between continuous vertical scrolling and one-page-per-screen
     * horizontal flipping. In horizontal mode the page is fitted to the screen
     * and zoom is applied only after switching back to vertical.
     */
    fun setDisplayMode(mode: PageDisplayMode) {
        if (displayMode == mode) return
        pendingFocus = null
        displayMode = mode
        if (mode == PageDisplayMode.HORIZONTAL) doublePage = false

        applyLayoutManager()
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
        scrollToPosition(current)
    }

    /**
     * Shows two pages per row (portrait grid). Ignored visually in horizontal
     * mode, where enabling it switches back to vertical first.
     */
    fun setDoublePage(enabled: Boolean) {
        if (doublePage == enabled) return
        doublePage = enabled

        if (displayMode == PageDisplayMode.HORIZONTAL) {
            if (!enabled) return
            displayMode = PageDisplayMode.VERTICAL
        }

        applyLayoutManager()
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
        scrollToPosition(current)
    }

    private fun invalidateRenders() {
        synchronized(renderLock) {
            renderGeneration++
            cache.evictAll()
            tileCache.evictAll()
            tilesRendering.clear()
            failedTiles.clear()
        }
    }

    private fun cachedBitmap(generation: Int, page: Int): Bitmap? =
        synchronized(renderLock) {
            if (generation != renderGeneration) null else cache.get(page)
        }

    private fun storeBitmap(generation: Int, page: Int, bitmap: Bitmap): Boolean =
        synchronized(renderLock) {
            if (generation != renderGeneration) {
                false
            } else {
                cache.put(page, bitmap)
                true
            }
        }

    /** Darkens rendered pages for night reading. Purely a display filter; the
     * bitmaps and the document are unchanged.
     */
    fun setPageNightMode(enabled: Boolean) {
        nightMode = enabled
        pageAdapter.notifyDataSetChanged()
    }

    /** Whether the PDF's own annotations are rendered into page bitmaps. */
    fun setAnnotationRendering(enabled: Boolean) {
        if (annotationRendering == enabled) return
        annotationRendering = enabled
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
    }

    /** Enables or disables double-tap zoom. */
    fun setDoubleTapEnabled(enabled: Boolean) {
        doubleTapEnabled = enabled
    }

    /** Enables or disables long-press callbacks. */
    fun setLongPressEnabled(enabled: Boolean) {
        tapDetector.setIsLongpressEnabled(enabled)
    }

    /** Whether the horizontal one-page display mode is active. */
    val isHorizontal: Boolean
        get() = displayMode == PageDisplayMode.HORIZONTAL

    /** Enables or disables touch scrolling; taps still reach link/text handling. */
    fun setSwipeEnabled(enabled: Boolean) {
        swipeEnabled = enabled
    }

    /** Adds a horizontal/vertical gap between pages, in pixels. */
    fun setPageSpacing(px: Int) {
        val value = px.coerceAtLeast(0)
        if (pageSpacingPx == value) return
        pageSpacingPx = value
        pageAdapter.notifyDataSetChanged()
    }

    /**
     * Convenience switch kept for the Compose wrapper: enables both page
     * snapping after scrolling and one-page-at-a-time flinging. Off by default.
     */
    fun setSnapEnabled(enabled: Boolean) {
        setPageSnapEnabled(enabled)
        setPageFlingEnabled(enabled)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // Feed the detectors once for every event, even when the inner
        // HorizontalScrollView consumes the gesture.
        tapDetector.onTouchEvent(event)
        if (swipeEnabled) scaleDetector.onTouchEvent(event)
        if (!swipeEnabled) return true
        return super.dispatchTouchEvent(event)
    }

    /**
     * Drops cached page and tile bitmaps when the system is low on memory.
     * Call from `Activity.onTrimMemory`.
     */
    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            synchronized(renderLock) {
                cache.evictAll()
                tileCache.evictAll()
                tilesRendering.clear()
                failedTiles.clear()
            }
        }
    }

    /**
     * Stops the worker and drops cached bitmaps. The document is not closed.
     *
     * Queued callbacks and renders check the released flag, so nothing touches
     * the document or the views after this returns. In-flight native renders
     * still finish, but the document lock in [BilanPdfDocument] keeps `close()`
     * from racing with them.
     */
    fun release() {
        released = true
        mainHandler.removeCallbacksAndMessages(null)
        executor.shutdown()
        invalidateRenders()
        annotations.clear()
        textRuns.clear()
        links.clear()
        metricsWaiters.clear()
        selectionMode = SelectionMode.OFF
        markerHistory.clear()
        pendingFocus = null
        onHighlightAdded = null
        onHighlightRemoved = null
        onTextSelected = null
        onLinkTapped = null
        onLinkTap = null
        onTap = null
        onLongPress = null
        onDrawPage = null
        forEachVisibleHolder { it.overlay.onDrawOverlay = null }
        onPageScrolled = null
        onPageReady = null
        onPageError = null
        pageOrder = null
        document = null
        // notifyDataSetChanged throws while RecyclerView is laying out or
        // scrolling, which can happen when release() runs from onDispose during
        // activity destruction; defer it in that case.
        if (isComputingLayout) {
            post { pageAdapter.notifyDataSetChanged() }
        } else {
            pageAdapter.notifyDataSetChanged()
        }
    }

    private inner class PageAdapter : Adapter<PageHolder>() {

        override fun getItemCount(): Int = pageCount

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
            val scroll = HorizontalScrollView(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                isFillViewport = false
                isHorizontalScrollBarEnabled = false
            }
            // The container is at least as wide as the viewport and centers the
            // page frame, so narrower pages (fitEachPage=false or zoomed-out)
            // are centered like AndroidPdfViewer's secondary page offset while
            // wider pages still pan horizontally.
            val container = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val frame = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.CENTER_HORIZONTAL }
            }
            val image = TiledImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(if (nightMode) Color.BLACK else Color.WHITE)
            }
            val overlay = AnnotationOverlayView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            overlay.bind(image)
            frame.addView(image)
            frame.addView(overlay)
            container.addView(frame)
            scroll.addView(container)
            val holder = PageHolder(scroll, container, frame, image, overlay)
            scroll.setOnScrollChangeListener { _, _, _, _, _ -> refreshTiles(holder) }
            return holder
        }

        override fun onViewRecycled(holder: PageHolder) {
            holder.tiles = null
            holder.image.clearTiles()
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            val doc = document ?: return
            val sourcePage = documentPageAt(position)
            val token = ++holder.token
            val generation = renderGeneration
            val night = nightMode
            val renderAnnotations = annotationRendering

            holder.image.setImageBitmap(null)
            holder.image.scaleType = ImageView.ScaleType.FIT_CENTER
            holder.tiles = null
            holder.image.clearTiles()
            holder.image.colorFilter = if (night) nightFilter else null
            holder.overlay.setMarks(annotations[position].orEmpty())
            holder.overlay.setTextRuns(textRuns[position].orEmpty())
            holder.overlay.setSelectionMode(selectionMode != SelectionMode.OFF)
            holder.overlay.onTextSelected = { runs ->
                if (selectionMode == SelectionMode.MARKER && runs.isNotEmpty()) {
                    addHighlight(
                        position,
                        PageAnnotationMark(runs.map { it.rect }, markerColor)
                    )
                }
                onTextSelected?.invoke(position, runs)
            }

            val horizontal = displayMode == PageDisplayMode.HORIZONTAL
            holder.overlay.onDrawOverlay = onDrawPage?.let { listener ->
                { canvas, w, h ->
                    if (!horizontal) {
                        // The frame is exactly the zoomed page, so overlay-local
                        // coordinates are already page-local.
                        listener(canvas, w, h, position)
                    } else {
                        // Horizontal mode letterboxes the page inside the
                        // viewport frame; expose page-local coordinates and the
                        // drawn page size like AndroidPdfViewer's onDraw.
                        val drawable = holder.image.drawable
                        val drawableWidth = drawable?.intrinsicWidth ?: -1
                        val drawableHeight = drawable?.intrinsicHeight ?: -1
                        // A bound holder waiting for its bitmap can hold an empty
                        // BitmapDrawable with intrinsic size -1x-1; skip it.
                        if (drawableWidth > 0 && drawableHeight > 0) {
                            val bounds = RectF(
                                0f,
                                0f,
                                drawableWidth.toFloat(),
                                drawableHeight.toFloat()
                            )
                            holder.image.imageMatrix.mapRect(bounds)
                            if (bounds.width() > 0f && bounds.height() > 0f) {
                                val save = canvas.save()
                                canvas.translate(bounds.left, bounds.top)
                                try {
                                    listener(canvas, bounds.width(), bounds.height(), position)
                                } finally {
                                    canvas.restoreToCount(save)
                                }
                            }
                        }
                    }
                }
            }
            // Horizontal mode stretches the match_parent frame to the viewport.
            holder.scroll.isFillViewport = horizontal
            val currentZoom = zoom
            val spanCount = if (doublePage && !horizontal) 2 else 1
            val targetWidth =
                (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) / spanCount
            val targetHeight =
                height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels

            val layout = if (horizontal) null else currentLayout()
            val geometry = layout?.pages?.getOrNull(position)
            val displaySize: Pair<Int, Int>? = if (horizontal) {
                null
            } else if (geometry != null) {
                val w = (geometry.width * currentZoom).roundToInt().coerceAtLeast(1)
                val h = (geometry.height * currentZoom).roundToInt().coerceAtLeast(1)
                w to h
            } else {
                // Before all page metrics arrive, keep the old per-page
                // placeholder so first paint is immediate.
                val aspect = pageAspects[position] ?: PLACEHOLDER_ASPECT
                verticalFrameSize(aspect, targetWidth, targetHeight, currentZoom)
            }

            if (horizontal) {
                holder.container.minimumWidth = 0
                holder.scroll.layoutParams = LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.MATCH_PARENT
                ).apply {
                    if (pageSpacingPx > 0) {
                        setMargins(pageSpacingPx / 2, 0, pageSpacingPx - pageSpacingPx / 2, 0)
                    }
                }
                holder.container.layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                holder.frame.layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ).apply { gravity = Gravity.NO_GRAVITY }
            } else {
                val displayW = displaySize!!.first
                val displayH = displaySize.second
                val leadingMargin = geometry?.let {
                    (it.leadingMargin * currentZoom).roundToInt().coerceAtLeast(0)
                } ?: (pageSpacingPx / 2)
                val trailingMargin = geometry?.let {
                    (it.trailingMargin * currentZoom).roundToInt().coerceAtLeast(0)
                } ?: (pageSpacingPx - pageSpacingPx / 2)
                holder.scroll.layoutParams = LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, leadingMargin, 0, trailingMargin)
                }
                val columnWidth = currentColumnWidth()
                // The document strip is as wide as the widest page at this
                // zoom, so smaller pages keep their AndroidPdfViewer secondary
                // offset and the horizontal pan range matches the strip.
                val stripWidth = ((layout?.maxWidth ?: 0f) * currentZoom)
                    .roundToInt().coerceAtLeast(0)
                val containerWidth = maxOf(columnWidth, displayW, stripWidth)
                holder.container.layoutParams = FrameLayout.LayoutParams(
                    containerWidth,
                    displayH
                )
                // HorizontalScrollView measures its child with an UNSPECIFIED
                // width, so the layoutParams width alone cannot make the
                // container fill the column; minimumWidth does.
                holder.container.minimumWidth = containerWidth
                holder.frame.layoutParams = FrameLayout.LayoutParams(displayW, displayH).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }
            centerScroll(holder)

            if (released) return

            val pageDisplaySize = displaySize
            val rotatedQuarter = rotationDegrees % 180 != 0
            val pageRenderSize = pageDisplaySize?.let { display ->
                if (rotatedQuarter) display.second to display.first else display
            }
            val pixelBudget = effectiveBitmapPixelBudget()

            try {
                executor.execute {
                    if (released || token != holder.token || generation != renderGeneration) {
                        return@execute
                    }

                    try {
                        val cached = cachedBitmap(generation, position)
                        val bitmap = cached ?: run {
                            val info = doc.pageInfo(sourcePage)
                            if (info.widthPoints > 0f && info.heightPoints > 0f) {
                                pageAspects[position] = info.heightPoints / info.widthPoints
                            }

                            // A page too large for one bitmap is composed from
                            // viewport tiles instead of being downscaled.
                            val full = if (horizontal) {
                                capPageSize(horizontalFullSize(info, targetWidth, targetHeight))
                            } else {
                                capPageSize(pageRenderSize ?: verticalRenderFallback(
                                    info, targetWidth, targetHeight, currentZoom
                                ))
                            }
                            if (full.first.toLong() * full.second > pixelBudget) {
                                val displayW = if (horizontal) full.first else pageDisplaySize!!.first
                                val displayH = if (horizontal) full.second else pageDisplaySize!!.second
                                mainHandler.post {
                                    if (!released && token == holder.token &&
                                        generation == renderGeneration
                                    ) {
                                        enterTiledMode(
                                            holder,
                                            position,
                                            generation,
                                            full.first,
                                            full.second,
                                            displayW,
                                            displayH
                                        )
                                    }
                                }
                                return@execute
                            }

                            val (bitmapWidth, bitmapHeight) =
                                PageBitmapSize.scaleToBudget(full, pixelBudget)

                            val rendered = doc.renderPage(
                                sourcePage,
                                RenderOptions(
                                    bitmapWidth,
                                    bitmapHeight,
                                    renderAnnotations = renderAnnotations
                                )
                            ) as BitmapRenderResult

                            if (released || !storeBitmap(generation, position, rendered.bitmap)) {
                                rendered.bitmap.recycle()
                                return@execute
                            }
                            rendered.bitmap
                        }

                        if (released || generation != renderGeneration) return@execute
                        mainHandler.post {
                            if (!released && token == holder.token &&
                                generation == renderGeneration
                            ) {
                                holder.image.setImageBitmap(bitmap)
                                if (horizontal) {
                                    holder.image.scaleType = ImageView.ScaleType.FIT_CENTER
                                    holder.frame.layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                } else {
                                    applyPageGeometry(
                                        holder,
                                        bitmap.width,
                                        bitmap.height,
                                        pageDisplaySize ?: (bitmap.width to bitmap.height)
                                    )
                                }
                                holder.image.setAntialiasing(antialiasingEnabled)
                                holder.tiles = null
                                // The overlay may have been drawn before the
                                // bitmap existed; redraw it now.
                                holder.overlay.invalidate()
                                centerOrApplyPendingFocus(holder, position)
                                onPageReady?.invoke(position)
                            }
                            if (token == holder.token && generation == renderGeneration) {
                                prefetchAround(position, targetWidth, targetHeight)
                            }
                        }
                    } catch (t: Throwable) {
                        mainHandler.post {
                            if (!released && token == holder.token) {
                                onPageError?.invoke(position, t)
                                onError?.invoke(t)
                            }
                        }
                    }
                }
            } catch (_: RejectedExecutionException) {
                // Released between the flag check and the submission.
            }
        }
    }

    /**
     * Switches one holder to tiled mode: the frame keeps the full page size so
     * scrolling, links and the annotation overlay keep working, while only the
     * visible tiles are rendered.
     */
    private fun enterTiledMode(
        holder: PageHolder,
        page: Int,
        generation: Int,
        width: Int,
        height: Int,
        displayWidth: Int,
        displayHeight: Int
    ) {
        holder.tiles = TileState(page, generation, width, height)
        val horizontal = displayMode == PageDisplayMode.HORIZONTAL
        holder.frame.layoutParams = if (horizontal) {
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        } else {
            FrameLayout.LayoutParams(
                displayWidth,
                displayHeight
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        holder.image.showTiles(width, height)
        holder.image.scaleType = ImageView.ScaleType.MATRIX
        holder.image.imageMatrix = if (horizontal) {
            // Horizontal mode letterboxes the page inside the full-viewport
            // frame; tile coordinates are already in fit-to-viewport pixels.
            val viewportWidth = holder.scroll.width.takeIf { it > 0 }
                ?: width.takeIf { it > 0 }
                ?: resources.displayMetrics.widthPixels
            val viewportHeight = holder.scroll.height.takeIf { it > 0 }
                ?: height.takeIf { it > 0 }
                ?: resources.displayMetrics.heightPixels
            Matrix().apply {
                postTranslate(
                    ((viewportWidth - width) / 2f).coerceAtLeast(0f),
                    ((viewportHeight - height) / 2f).coerceAtLeast(0f)
                )
            }
        } else {
            rotationMatrix(rotationDegrees, width, height, displayWidth, displayHeight)
        }
        holder.image.setAntialiasing(antialiasingEnabled)
        holder.overlay.invalidate()
        centerOrApplyPendingFocus(holder, page)
        refreshTiles(holder)
        onPageReady?.invoke(page)
    }

    /** Page aspect as displayed after rotation. */
    private fun displayedAspect(aspect: Float): Float =
        if (rotationDegrees % 180 == 0) aspect else 1f / aspect

    /**
     * Frame size (width to height) for a page with unrotated aspect (h/w) in
     * the vertical display modes at [zoom]. Mirrors the bitmap geometry used
     * once the page is rendered, so zoom anchoring and placeholders agree.
     */
    private fun verticalFrameSize(
        aspect: Float,
        targetWidth: Int,
        targetHeight: Int,
        zoom: Float
    ): Pair<Int, Int> {
        val displayAspect = displayedAspect(aspect)
        return when {
            fitMode == PageFitMode.HEIGHT && !doublePage -> {
                val h = (targetHeight * zoom).toInt().coerceAtLeast(1)
                h to (h / displayAspect).toInt().coerceAtLeast(1)
            }
            fitMode == PageFitMode.BOTH && !doublePage ->
                PageBitmapSize.calculateFitFull(
                    widthPoints = 1f,
                    heightPoints = displayAspect,
                    viewportWidth = targetWidth,
                    viewportHeight = targetHeight,
                    zoom = zoom,
                    fallbackAspect = displayAspect
                )
            else -> {
                val w = (targetWidth * zoom).toInt().coerceAtLeast(1)
                w to (w * displayAspect).toInt().coerceAtLeast(1)
            }
        }
    }

    private fun applyPageGeometry(
        holder: PageHolder,
        bitmapWidth: Int,
        bitmapHeight: Int,
        displaySize: Pair<Int, Int>
    ) {
        // Layout owns the frame size; a budget-downscaled bitmap is stretched
        // to the same frame instead of shrinking the page.
        if (rotationDegrees == 0) {
            holder.image.scaleType = ImageView.ScaleType.FIT_CENTER
        } else {
            holder.image.scaleType = ImageView.ScaleType.MATRIX
            holder.image.imageMatrix = rotationMatrix(
                rotationDegrees,
                bitmapWidth,
                bitmapHeight,
                displaySize.first,
                displaySize.second
            )
        }
    }

    /**
     * Maps unrotated content of [width]×[height] into the rotated frame of
     * [targetWidth]×[targetHeight]: rotate about the origin, translate back
     * into positive coordinates, then scale to the frame.
     */
    private fun rotationMatrix(
        degrees: Int,
        width: Int,
        height: Int,
        targetWidth: Int = width,
        targetHeight: Int = height
    ): Matrix = Matrix().apply {
        when (degrees % 360) {
            90 -> {
                postRotate(90f)
                postTranslate(height.toFloat(), 0f)
            }
            180 -> {
                postRotate(180f)
                postTranslate(width.toFloat(), height.toFloat())
            }
            270 -> {
                postRotate(270f)
                postTranslate(0f, width.toFloat())
            }
        }
        val rotatedWidth = if (degrees % 180 != 0) height.toFloat() else width.toFloat()
        val rotatedHeight = if (degrees % 180 != 0) width.toFloat() else height.toFloat()
        if (rotatedWidth > 0f && rotatedHeight > 0f &&
            targetWidth > 0 && targetHeight > 0
        ) {
            postScale(targetWidth / rotatedWidth, targetHeight / rotatedHeight)
        }
    }

    /**
     * Renders the tiles intersecting the current viewport and updates the
     * holder with the ones already cached. Runs on the main thread.
     */
    private fun refreshTiles(holder: PageHolder) {
        val state = holder.tiles ?: return
        if (released || state.generation != renderGeneration) return
        if (holder.bindingAdapterPosition != state.page) return

        val scrollX = holder.scroll.scrollX
        val viewportWidth = holder.scroll.width.takeIf { it > 0 } ?: width
        val pageTop = holder.itemView.top + holder.container.top + holder.frame.top
        val visibleTop = (-pageTop).coerceAtLeast(0)
        val visibleBottom = (height - pageTop).coerceAtMost(state.height)

        val columns = PageTileGrid.visibleColumns(
            state.width,
            scrollX,
            scrollX + viewportWidth,
            TILE_SIZE
        )
        val rows = PageTileGrid.visibleRows(
            state.height,
            visibleTop,
            visibleBottom,
            TILE_SIZE
        )
        if (columns.isEmpty() || rows.isEmpty()) {
            holder.image.clearTiles()
            return
        }

        val placements = ArrayList<TilePlacement>()
        for (row in rows) {
            for (column in columns) {
                val key = TileKey(state.generation, state.page, column, row)
                val bitmap = tileCache.get(key)
                if (bitmap != null) {
                    placements.add(TilePlacement(bitmap, column * TILE_SIZE, row * TILE_SIZE))
                } else {
                    requestTile(key, state.width, state.height)
                }
            }
        }
        holder.image.setTiles(placements)
    }

    /** Queues one tile render, deduplicating requests and failures. */
    private fun requestTile(key: TileKey, fullWidth: Int, fullHeight: Int) {
        if (key in failedTiles || !tilesRendering.add(key)) return

        val left = key.column * TILE_SIZE
        val top = key.row * TILE_SIZE
        val tileWidth = PageTileGrid.tileWidth(fullWidth, key.column, TILE_SIZE)
        val tileHeight = PageTileGrid.tileHeight(fullHeight, key.row, TILE_SIZE)

        try {
            executor.execute {
                try {
                    if (released || key.generation != renderGeneration) return@execute
                    val doc = document ?: return@execute

                    val rendered = doc.renderPage(
                        documentPageAt(key.page),
                        RenderOptions(
                            fullWidth,
                            fullHeight,
                            renderAnnotations = annotationRendering,
                            region = RenderRegion(left, top, tileWidth, tileHeight)
                        )
                    ) as BitmapRenderResult

                    val stored = synchronized(renderLock) {
                        if (key.generation != renderGeneration) {
                            false
                        } else {
                            tileCache.put(key, rendered.bitmap)
                            true
                        }
                    }
                    if (!stored) {
                        rendered.bitmap.recycle()
                        return@execute
                    }

                    mainHandler.post {
                        if (released || key.generation != renderGeneration) return@post
                        forEachVisibleHolder { holder ->
                            if (holder.tiles?.page == key.page) refreshTiles(holder)
                        }
                    }
                } catch (_: Throwable) {
                    // One optional tile failed; the rest of the page still shows.
                    failedTiles.add(key)
                } finally {
                    tilesRendering.remove(key)
                }
            }
        } catch (_: RejectedExecutionException) {
            tilesRendering.remove(key)
        }
    }

    /** Horizontal page mode always fits one page inside the viewport. */
    private fun horizontalFullSize(
        info: PdfPageInfo,
        targetWidth: Int,
        targetHeight: Int
    ): Pair<Int, Int> = PageBitmapSize.calculateFitFull(
        widthPoints = info.widthPoints,
        heightPoints = info.heightPoints,
        viewportWidth = targetWidth,
        viewportHeight = targetHeight,
        zoom = 1f,
        fallbackAspect = PLACEHOLDER_ASPECT
    )

    /** Fallback unrotated render size before all page metrics have loaded. */
    private fun verticalRenderFallback(
        info: PdfPageInfo,
        targetWidth: Int,
        targetHeight: Int,
        zoomValue: Float
    ): Pair<Int, Int> {
        val aspect = if (info.widthPoints > 0f && info.heightPoints > 0f) {
            info.heightPoints / info.widthPoints
        } else {
            PLACEHOLDER_ASPECT
        }
        val display = verticalFrameSize(aspect, targetWidth, targetHeight, zoomValue)
        return if (rotationDegrees % 180 != 0) {
            display.second to display.first
        } else {
            display
        }
    }

    /** Bounds the scrollable page size for absurd zoom levels. */
    private fun capPageSize(size: Pair<Int, Int>): Pair<Int, Int> {
        val longest = maxOf(size.first, size.second)
        if (longest <= MAX_PAGE_DIMENSION) return size
        val scale = MAX_PAGE_DIMENSION.toFloat() / longest
        return (size.first * scale).toInt().coerceAtLeast(1) to
            (size.second * scale).toInt().coerceAtLeast(1)
    }

    /**
     * Renders the neighboring pages on the same single worker so scrolling
     * lands on cached bitmaps. Failures are ignored: the page still renders
     * normally when bound. The LRU cache bounds the extra memory.
     */
    private fun prefetchAround(position: Int, targetWidth: Int, targetHeight: Int) {
        val doc = document ?: return
        if (released) return
        val generation = renderGeneration
        val displayCount = try {
            pageCount
        } catch (_: Throwable) {
            // The caller may have closed the document while the render callback
            // was queued; preloading is optional, so give up quietly.
            return
        }
        for (position in PagePreload.around(position, displayCount)) {
            if (cachedBitmap(generation, position) != null) continue
            val key = (generation.toLong() shl 32) or (position.toLong() and 0xffffffffL)
            if (!prefetching.add(key)) continue

            val sourcePage = documentPageAt(position)
            val info = try {
                doc.pageInfo(sourcePage)
            } catch (_: Throwable) {
                prefetching.remove(key)
                continue
            }
            if (info.widthPoints > 0f && info.heightPoints > 0f) {
                pageAspects[position] = info.heightPoints / info.widthPoints
            }
            val horizontal = displayMode == PageDisplayMode.HORIZONTAL
            val full = if (horizontal) {
                capPageSize(horizontalFullSize(info, targetWidth, targetHeight))
            } else {
                val geometry = currentLayout()?.pages?.getOrNull(position)
                val display = if (geometry != null) {
                    (geometry.width * zoom).roundToInt().coerceAtLeast(1) to
                        (geometry.height * zoom).roundToInt().coerceAtLeast(1)
                } else {
                    verticalFrameSize(
                        pageAspects[position] ?: PLACEHOLDER_ASPECT,
                        targetWidth,
                        targetHeight,
                        zoom
                    )
                }
                val render = if (rotationDegrees % 180 != 0) {
                    display.second to display.first
                } else {
                    display
                }
                capPageSize(render)
            }
            val budget = effectiveBitmapPixelBudget()
            if (full.first.toLong() * full.second > budget) {
                // Large pages are tiled when bound; they are not stored whole.
                prefetching.remove(key)
                continue
            }
            val (bitmapWidth, bitmapHeight) = PageBitmapSize.scaleToBudget(full, budget)

            try {
                executor.execute {
                    try {
                        if (released || generation != renderGeneration) return@execute
                        if (cachedBitmap(generation, position) != null) return@execute
                        val rendered = doc.renderPage(
                            sourcePage,
                            RenderOptions(
                                bitmapWidth,
                                bitmapHeight,
                                renderAnnotations = annotationRendering
                            )
                        ) as BitmapRenderResult
                        if (released || generation != renderGeneration ||
                            !storeBitmap(generation, position, rendered.bitmap)
                        ) {
                            rendered.bitmap.recycle()
                        }
                    } catch (_: Throwable) {
                        // A prefetched page is optional; binding renders it.
                    } finally {
                        prefetching.remove(key)
                    }
                }
            } catch (_: RejectedExecutionException) {
                prefetching.remove(key)
            }
        }
    }

    private class PageHolder(
        val scroll: HorizontalScrollView,
        val container: FrameLayout,
        val frame: FrameLayout,
        val image: TiledImageView,
        val overlay: AnnotationOverlayView
    ) : ViewHolder(scroll) {
        @Volatile
        var token: Int = 0

        /** Non-null while this holder displays a page composed from tiles. */
        var tiles: TileState? = null
    }

    private companion object {
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 4f
        const val DEFAULT_MID_ZOOM = 2f
        const val PLACEHOLDER_ASPECT = 1.414f
        const val BYTES_PER_PIXEL = 4
        const val TILE_SIZE = 512
        const val MAX_PAGE_DIMENSION = 8192
        val DEFAULT_MARKER_COLOR: Int = 0xFFFFEB3B.toInt()

        fun cacheSizeBytes(): Int {
            val max = Runtime.getRuntime().maxMemory()
            return (max / 8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }
}

package com.bilandesign.bilanpdf.viewer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bilandesign.bilanpdf.BilanPdfDocument
import com.bilandesign.bilanpdf.DocumentClosedException
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.engine.RenderRegion
import java.util.Collections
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
    private var doubleTapAnimator: ValueAnimator? = null
    private var tileSizePx = TILE_SIZE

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
                if (isAttachedToWindow) {
                    animateZoomTo(target, e.x, e.y)
                } else {
                    setZoomAround(target, e.x, e.y)
                }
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

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                // The RecyclerView owns the primary-axis scroll. Only forward
                // the cross-axis component here; the cross offset helpers are
                // no-ops when the page fits the cross viewport.
                if (!crossAxisTouchPanningAllowed()) return false
                if (displayMode == PageDisplayMode.VERTICAL) {
                    if (distanceX != 0f) scrollVerticalCrossBy(distanceX)
                } else {
                    if (distanceY != 0f) scrollHorizontalCrossBy(distanceY)
                }
                return false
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
        override fun entryRemoved(
            evicted: Boolean,
            key: Int,
            oldValue: Bitmap,
            newValue: Bitmap?
        ) {
            if (oldValue !== newValue) recycleEvictedBitmap(oldValue)
        }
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
        override fun entryRemoved(
            evicted: Boolean,
            key: TileKey,
            oldValue: Bitmap,
            newValue: Bitmap?
        ) {
            if (oldValue !== newValue) recycleEvictedBitmap(oldValue)
        }
    }

    /** Tiles queued or rendering, and tiles that failed for this generation. */
    private val tilesRendering =
        Collections.newSetFromMap(ConcurrentHashMap<TileKey, Boolean>())
    private val failedTiles =
        Collections.newSetFromMap(ConcurrentHashMap<TileKey, Boolean>())

    /** Pixel budget for one rendered page: the cache budget at 4 bytes per pixel. */
    private val bitmapPixelBudget: Long = cacheSizeBytes().toLong() / BYTES_PER_PIXEL

    /**
     * Invalidates in-flight renders when the page size changes (zoom, fit,
     * display mode, two-page, document). Without it a slow task could put a
     * bitmap rendered for the old size back into the cache.
     */
    private val renderLock = Any()

    /** Prefetched pages currently queued or rendering, keyed by generation and page. */
    private val prefetching =
        Collections.newSetFromMap(ConcurrentHashMap<Long, Boolean>())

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

    /**
     * Cross-axis pan in horizontal mode (0..maxHeight*zoom - viewportHeight).
     * The equivalent AndroidPdfViewer Y offset is negative while the strip is
     * larger than the viewport, or a positive centering offset when it fits.
     */
    private var horizontalCrossOffsetPx = 0f

    /**
     * Cross-axis pan in vertical mode (0..maxWidth*zoom - columnWidth).
     * The equivalent AndroidPdfViewer X offset follows the same rule.
     */
    private var verticalCrossOffsetPx = 0f

    /**
     * AndroidPdfViewer-style document offsets (currentXOffset, currentYOffset)
     * to apply once the next layout has the new geometry.
     */
    private var pendingDocumentOffsets: Pair<Float, Float>? = null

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
        get() = pageOrder?.size ?: try {
            document?.pageCount ?: 0
        } catch (_: DocumentClosedException) {
            // The owner can close a document before setDocument(null/new)
            // reaches this view; treat the closed document as empty.
            0
        }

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
                    pendingDocumentOffsets = null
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
        pendingDocumentOffsets = null
        horizontalCrossOffsetPx = 0f
        verticalCrossOffsetPx = 0f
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
        pendingDocumentOffsets = null
        horizontalCrossOffsetPx = 0f
        verticalCrossOffsetPx = 0f
        val count = try {
            doc?.pageCount ?: 0
        } catch (_: DocumentClosedException) {
            0
        }
        pageOrder = when {
            pages == null -> null
            doc == null -> emptyList()
            else -> pages.filter { it in 0 until count }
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
        pendingDocumentOffsets = null
        if (smooth) smoothScrollToPosition(target) else scrollToPosition(target)
        onPageRendered?.invoke(target)
    }

    // ------------------------------------------------------------ layout and compatibility queries

    private fun currentViewportWidth(): Int =
        (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).coerceAtLeast(1)

    private fun currentColumnWidth(): Int {
        val span = if (doublePage && displayMode == PageDisplayMode.VERTICAL) 2 else 1
        return (currentViewportWidth() / span).coerceAtLeast(1)
    }

    private fun currentViewportHeight(): Int =
        (height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels).coerceAtLeast(1)

    private fun viewportPrimary(): Float =
        if (displayMode == PageDisplayMode.VERTICAL) {
            currentViewportHeight().toFloat()
        } else {
            currentViewportWidth().toFloat()
        }

    private fun viewportCross(): Float =
        if (displayMode == PageDisplayMode.VERTICAL) {
            currentColumnWidth().toFloat()
        } else {
            currentViewportHeight().toFloat()
        }

    /**
     * Computes the AndroidPdfViewer-style layout for both display modes;
     * returns null before every displayed page's point metrics have arrived.
     */
    private fun layoutFor(
        viewportWidth: Float,
        viewportHeight: Float,
        vertical: Boolean = displayMode == PageDisplayMode.VERTICAL
    ): PageLayoutCalculator.Layout? {
        val count = pageCount
        if (count <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) return null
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
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            fitMode = fitMode,
            fitEachPage = fitEachPage,
            autoSpacing = autoSpacing,
            spacingPx = pageSpacingPx.toFloat(),
            vertical = vertical
        )
    }

    private fun currentLayout(): PageLayoutCalculator.Layout? =
        if (displayMode == PageDisplayMode.VERTICAL) {
            layoutFor(
                currentColumnWidth().toFloat(),
                currentViewportHeight().toFloat(),
                vertical = true
            )
        } else {
            layoutFor(
                currentViewportWidth().toFloat(),
                currentViewportHeight().toFloat(),
                vertical = false
            )
        }

    /** Display position of the page at the viewport center, or [NO_POSITION]. */
    private fun pageAtViewportCenter(): Int {
        val layout = currentLayout()
        if (layout != null) {
            val offset = contentOffsetPx() + viewportPrimary() / 2f
            return PageLayoutCalculator.pageAtOffset(layout, offset, zoom)
                .coerceIn(0, layout.pages.lastIndex)
        }
        val center = findChildViewUnder(width / 2f, height / 2f)
        if (center != null) return getChildAdapterPosition(center)
        return (layoutManager as? LinearLayoutManager)?.findFirstVisibleItemPosition()
            ?: NO_POSITION
    }

    /** Effective per-page bitmap budget; best quality doubles it. */
    /** Tile edge in pixels for large pages (default 512). */
    fun setTileSize(sizePx: Int) {
        require(sizePx in 64..2048) { "tile size must be in 64..2048" }
        if (tileSizePx == sizePx) return
        tileSizePx = sizePx
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
    }

    private fun effectiveBitmapPixelBudget(): Long =
        if (bestQualityEnabled) bitmapPixelBudget * 2 else bitmapPixelBudget

    internal fun effectivePixelBudgetForTest(): Long = effectiveBitmapPixelBudget()

    internal fun cachedBitmapForTest(page: Int): Bitmap? =
        synchronized(renderLock) { cache.get(page) }

    internal fun cachedTileCountForTest(): Int =
        synchronized(renderLock) { tileCache.size() }

    internal fun firstCachedTileForTest(): Bitmap? =
        synchronized(renderLock) { tileCache.snapshot().values.firstOrNull() }

    internal fun isPageTiledForTest(position: Int): Boolean =
        (findViewHolderForAdapterPosition(position) as? PageHolder)?.tiles != null

    internal fun imageForTest(position: Int): TiledImageView? =
        (findViewHolderForAdapterPosition(position) as? PageHolder)?.image

    internal fun isRenderDuringScaleEnabledForTest(): Boolean = renderDuringScaleEnabled

    /** Page frame bounds in view coordinates (including current scroll). */
    internal fun pageViewBoundsForTest(position: Int): RectF? {
        val holder = findViewHolderForAdapterPosition(position) as? PageHolder ?: return null
        val left = holder.itemView.left + holder.frame.left + holder.frame.translationX
        val top = holder.itemView.top + holder.frame.top + holder.frame.translationY
        val lp = holder.frame.layoutParams
        val frameWidth = holder.frame.width.takeIf { it > 0 } ?: (lp?.width ?: 0)
        val frameHeight = holder.frame.height.takeIf { it > 0 } ?: (lp?.height ?: 0)
        return RectF(
            left,
            top,
            left + frameWidth,
            top + frameHeight
        )
    }

    /**
     * Displayed page size in pixels at [zoomLevel] (at zoom 1 by default for
     * compatibility callers passing 1f). Both display modes use the
     * AndroidPdfViewer-style layout geometry.
     */
    fun pageSizeAt(index: Int, zoomLevel: Float = zoom): Pair<Float, Float> {
        if (index !in 0 until pageCount) return 0f to 0f
        val safeZoom = if (zoomLevel.isFinite() && zoomLevel > 0f) zoomLevel else 1f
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

    /** AndroidPdfViewer-style X document offset. */
    fun documentOffsetX(): Float = currentDocumentOffsetPair().first

    /** AndroidPdfViewer-style Y document offset. */
    fun documentOffsetY(): Float = currentDocumentOffsetPair().second

    private fun currentDocumentOffsetPair(): Pair<Float, Float> {
        val layout = currentLayout()
        if (layout != null) return currentDocumentOffsets(layout)
        val scroll = -primaryScrollOffsetPx().toFloat()
        return if (displayMode == PageDisplayMode.HORIZONTAL) scroll to 0f else 0f to scroll
    }

    private fun currentDocumentOffsets(
        layout: PageLayoutCalculator.Layout
    ): Pair<Float, Float> {
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val primaryViewport = viewportPrimary()
        val crossViewport = viewportCross()
        val docLength = layout.documentLength * zoom
        val primary = if (docLength < primaryViewport) {
            (primaryViewport - docLength) / 2f
        } else {
            -primaryScrollOffsetPx().toFloat()
        }
        val strip = (if (vertical) layout.maxWidth else layout.maxHeight) * zoom
        val cross = if (strip < crossViewport) {
            (crossViewport - strip) / 2f
        } else {
            -(if (vertical) verticalCrossOffsetPx else horizontalCrossOffsetPx)
        }
        return if (vertical) cross to primary else primary to cross
    }

    /**
     * Moves to AndroidPdfViewer-style document offsets, clamping both axes like
     * `PDFView.moveTo`. Returns the offsets actually applied.
     */
    fun moveDocumentTo(offsetX: Float, offsetY: Float): Pair<Float, Float> {
        val layout = currentLayout()
        if (layout == null) {
            val vertical = displayMode == PageDisplayMode.VERTICAL
            val applied = if (vertical) {
                0f to offsetY.coerceIn(-maxScrollOffsetPx(), 0f)
            } else {
                offsetX.coerceIn(-maxScrollOffsetPx(), 0f) to 0f
            }
            scrollToContentOffset(if (vertical) -applied.second else -applied.first)
            onPageScrolled?.invoke(current, positionOffsetValue())
            return applied
        }
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val primaryViewport = viewportPrimary()
        val crossViewport = viewportCross()
        val appliedX: Float
        val appliedY: Float
        val targetScroll: Float
        if (vertical) {
            val strip = layout.maxWidth * zoom
            appliedX = if (strip < crossViewport) {
                (crossViewport - strip) / 2f
            } else {
                offsetX.coerceIn(-(strip - crossViewport), 0f)
            }
            val content = layout.documentLength * zoom
            appliedY = if (content < primaryViewport) {
                (primaryViewport - content) / 2f
            } else {
                offsetY.coerceIn(-(content - primaryViewport), 0f)
            }
            verticalCrossOffsetPx = if (strip < crossViewport) {
                0f
            } else {
                (-appliedX).coerceIn(0f, strip - crossViewport)
            }
            horizontalCrossOffsetPx = 0f
            targetScroll = if (content < primaryViewport) 0f else -appliedY
        } else {
            val strip = layout.maxHeight * zoom
            appliedY = if (strip < crossViewport) {
                (crossViewport - strip) / 2f
            } else {
                offsetY.coerceIn(-(strip - crossViewport), 0f)
            }
            val content = layout.documentLength * zoom
            appliedX = if (content < primaryViewport) {
                (primaryViewport - content) / 2f
            } else {
                offsetX.coerceIn(-(content - primaryViewport), 0f)
            }
            horizontalCrossOffsetPx = if (strip < crossViewport) {
                0f
            } else {
                (-appliedY).coerceIn(0f, strip - crossViewport)
            }
            verticalCrossOffsetPx = 0f
            targetScroll = if (content < primaryViewport) 0f else -appliedX
        }
        scrollToContentOffset(targetScroll)
        updateVisibleHolderPositions()
        onPageScrolled?.invoke(current, positionOffsetValue())
        return appliedX to appliedY
    }

    /** Loads/shows the page at the current viewport center (official `loadPageByOffset`). */
    fun loadPageByOffset() {
        val count = pageCount
        if (count <= 0) return
        val layout = currentLayout()
        val page = if (layout != null) {
            val vertical = displayMode == PageDisplayMode.VERTICAL
            val offset = if (vertical) documentOffsetY() else documentOffsetX()
            PageLayoutCalculator.pageAtOffset(
                layout,
                -(offset - viewportPrimary() / 2f),
                zoom
            ).coerceIn(0, count - 1)
        } else {
            pageAtPositionOffset(positionOffsetValue())
        }
        if (page in 0 until pageCount && page != current) {
            current = page
            onPageRendered?.invoke(page)
        }
    }

    /** Document length along the scrolling axis in pixels at [zoomLevel]. */
    fun documentLengthAt(zoomLevel: Float = zoom): Float {
        val count = pageCount
        if (count <= 0) return 0f
        val safeZoom = if (zoomLevel.isFinite() && zoomLevel > 0f) zoomLevel else 1f
        val layout = currentLayout()
        if (layout != null) return layout.documentLength * safeZoom
        var total = 0f
        if (displayMode == PageDisplayMode.VERTICAL) {
            for (index in 0 until count) total += pageSizeAt(index, 1f).second
        } else {
            for (index in 0 until count) total += pageSizeAt(index, 1f).first
        }
        total += pageSpacingPx * (count - 1)
        return total * safeZoom
    }

    /** Current scroll offset along the primary axis, in pixels from the document start. */
    fun contentOffsetPx(): Float = primaryScrollOffsetPx().toFloat()

    /** Maximum scroll offset along the primary axis in pixels. */
    fun maxScrollOffsetPx(): Float {
        val layout = currentLayout()
        if (layout != null) {
            return (layout.documentLength * zoom - viewportPrimary()).coerceAtLeast(0f)
        }
        return if (displayMode == PageDisplayMode.VERTICAL) {
            (computeVerticalScrollRange() - computeVerticalScrollExtent())
                .coerceAtLeast(0).toFloat()
        } else {
            (computeHorizontalScrollRange() - computeHorizontalScrollExtent())
                .coerceAtLeast(0).toFloat()
        }
    }

    /** Continuous document progress in 0..1 based on the current offsets. */
    fun positionOffsetValue(): Float {
        val max = maxScrollOffsetPx()
        if (max <= 0f) return 0f
        return (primaryScrollOffsetPx() / max).coerceIn(0f, 1f)
    }

    /** Scrolls instantly to a primary-axis content offset in pixels. */
    fun scrollToContentOffset(offsetPx: Float): Boolean {
        val max = maxScrollOffsetPx()
        val target = offsetPx.coerceIn(0f, max)
        val current = primaryScrollOffsetPx().toFloat()
        val delta = target - current
        if (abs(delta) < 0.5f) return false
        val px = delta.roundToInt()
        if (displayMode == PageDisplayMode.VERTICAL) {
            scrollBy(0, px)
        } else {
            scrollBy(if (rtlEnabled) -px else px, 0)
        }
        return true
    }

    /** Scrolls to a continuous document progress in 0..1, like `setPositionOffset`. */
    fun scrollToProgress(progress: Float) {
        val count = pageCount
        if (count <= 0) return
        val clamped = progress.coerceIn(0f, 1f)
        val targetOffset = maxScrollOffsetPx() * clamped
        scrollToContentOffset(targetOffset)
        val layout = currentLayout()
        val targetPage = if (layout != null) {
            PageLayoutCalculator.pageAtOffset(
                layout,
                targetOffset + viewportPrimary() / 2f,
                zoom
            ).coerceIn(0, count - 1)
        } else {
            pageAtPositionOffset(clamped)
        }
        if (targetPage != current) {
            current = targetPage
            pendingDocumentOffsets = null
            onPageRendered?.invoke(targetPage)
        }
    }

    /** Page index at a document progress in 0..1, matching AndroidPdfViewer's lookup. */
    fun pageAtPositionOffset(progress: Float): Int {
        val count = pageCount
        if (count <= 0) return 0
        val clamped = progress.coerceIn(0f, 1f)
        val layout = currentLayout()
        if (layout != null) {
            return PageLayoutCalculator.pageAtOffset(
                layout,
                layout.documentLength * zoom * clamped,
                zoom
            ).coerceIn(0, count - 1)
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
        val viewport = viewportPrimary()
        if (viewport <= 0f) return false
        val layout = currentLayout()
        val geometry = layout?.pages?.getOrNull(current)
        if (layout != null && geometry != null) {
            val currentOffset = if (vertical) documentOffsetY() else documentOffsetX()
            val start = -geometry.offset * zoom
            val pageLength = (if (vertical) geometry.height else geometry.width) * zoom
            val end = start - pageLength
            return start > currentOffset && end < currentOffset - viewport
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
        val viewport = viewportPrimary()
        if (viewport <= 0f) return false
        return documentLengthAt(1f) < viewport
    }

    /** AndroidPdfViewer's `canScrollHorizontally` over the document geometry. */
    fun canScrollDocumentHorizontally(direction: Int): Boolean {
        val layout = currentLayout() ?: return true
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val offsetX = documentOffsetX()
        return if (vertical) {
            when {
                direction < 0 -> offsetX < 0f
                direction > 0 -> offsetX + layout.maxWidth * zoom > currentColumnWidth()
                else -> false
            }
        } else {
            when {
                direction < 0 -> offsetX < 0f
                direction > 0 -> offsetX + layout.documentLength * zoom > currentViewportWidth()
                else -> false
            }
        }
    }

    /** AndroidPdfViewer's `canScrollVertically` over the document geometry. */
    fun canScrollDocumentVertically(direction: Int): Boolean {
        val layout = currentLayout() ?: return true
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val offsetY = documentOffsetY()
        return if (vertical) {
            when {
                direction < 0 -> offsetY < 0f
                direction > 0 -> offsetY + layout.documentLength * zoom > currentViewportHeight()
                else -> false
            }
        } else {
            when {
                direction < 0 -> offsetY < 0f
                direction > 0 -> offsetY + layout.maxHeight * zoom > currentViewportHeight()
                else -> false
            }
        }
    }

    /**
     * Top-left corner of a displayed page in document coordinates at the
     * current zoom, matching AndroidPdfViewer's page offsets: primary-axis page
     * offset and cross-axis secondary offset, in pixels.
     */
    fun pageOriginInDocument(index: Int): Pair<Float, Float> {
        if (index !in 0 until pageCount) return 0f to 0f
        val layout = currentLayout()
        val geometry = layout?.pages?.getOrNull(index)
        if (geometry != null) {
            return if (displayMode == PageDisplayMode.VERTICAL) {
                (geometry.secondaryOffset * zoom) to (geometry.offset * zoom)
            } else {
                (geometry.offset * zoom) to (geometry.secondaryOffset * zoom)
            }
        }
        if (displayMode == PageDisplayMode.VERTICAL) {
            var y = 0f
            for (i in 0 until index) {
                y += pageSizeAt(i, zoom).second + pageSpacingPx * zoom
            }
            return 0f to y
        }
        var x = 0f
        for (i in 0 until index) {
            x += pageSizeAt(i, zoom).first + pageSpacingPx * zoom
        }
        return x to 0f
    }

    private fun primaryScrollOffsetPx(): Int =
        exactPrimaryScrollOffset() ?: if (displayMode == PageDisplayMode.VERTICAL) {
            computeVerticalScrollOffset()
        } else {
            computeHorizontalScrollOffset()
        }

    private fun itemExtentPx(
        geometry: PageLayoutCalculator.PageGeometry,
        vertical: Boolean,
        z: Float
    ): Int {
        val leading = (geometry.leadingMargin * z).roundToInt().coerceAtLeast(0)
        val trailing = (geometry.trailingMargin * z).roundToInt().coerceAtLeast(0)
        val primary = if (vertical) geometry.height else geometry.width
        val body = (primary * z).roundToInt().coerceAtLeast(1)
        return leading + body + trailing
    }

    /**
     * Exact primary scroll offset in pixels, derived from the laid-out first
     * child and the page layout geometry instead of RecyclerView's average-size
     * scrollbar estimate (which drifts with pages of different sizes).
     */
    private fun exactPrimaryScrollOffset(): Int? {
        if (doublePage && displayMode == PageDisplayMode.VERTICAL) return null
        val layout = currentLayout() ?: return null
        val holder = firstVisibleHolder() ?: return null
        val position = holder.bindingAdapterPosition
        if (position !in layout.pages.indices) return null
        val vertical = displayMode == PageDisplayMode.VERTICAL
        var before = 0
        for (index in 0 until position) {
            before += itemExtentPx(layout.pages[index], vertical, zoom)
        }
        return if (vertical) {
            (paddingTop + before - holder.itemView.top).coerceAtLeast(0)
        } else if (rtlEnabled) {
            var total = 0
            for (page in layout.pages) total += itemExtentPx(page, false, zoom)
            val itemWidth = itemExtentPx(layout.pages[position], false, zoom)
            val physicalItemLeft = total - (before + itemWidth)
            val physicalScroll = physicalItemLeft - (holder.itemView.left - paddingLeft)
            (total - currentViewportWidth() - physicalScroll).coerceAtLeast(0)
        } else {
            (paddingLeft + before - holder.itemView.left).coerceAtLeast(0)
        }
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

    private fun layoutCrossOffset(
        vertical: Boolean,
        layout: PageLayoutCalculator.Layout
    ): Float {
        return if (vertical) {
            val strip = layout.maxWidth * zoom
            val viewport = currentColumnWidth().toFloat()
            if (strip < viewport) (viewport - strip) / 2f else -verticalCrossOffsetPx
        } else {
            val strip = layout.maxHeight * zoom
            val viewport = currentViewportHeight().toFloat()
            if (strip < viewport) (viewport - strip) / 2f else -horizontalCrossOffsetPx
        }
    }

    private fun applyHolderPosition(
        holder: PageHolder,
        position: Int,
        layout: PageLayoutCalculator.Layout?
    ) {
        val geometry = layout?.pages?.getOrNull(position) ?: return
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val cross = layoutCrossOffset(vertical, layout)
        if (vertical) {
            holder.frame.translationX = geometry.secondaryOffset * zoom + cross
            holder.frame.translationY = 0f
        } else {
            holder.frame.translationX = 0f
            holder.frame.translationY = geometry.secondaryOffset * zoom + cross
        }
    }

    private fun updateVisibleHolderPositions() {
        val layout = currentLayout()
        forEachVisibleHolder { holder ->
            val pos = holder.bindingAdapterPosition
            if (pos != NO_POSITION) applyHolderPosition(holder, pos, layout)
            if (holder.tiles != null) refreshTiles(holder)
            holder.overlay.invalidate()
        }
    }

    /**
     * Cross-axis touch panning follows the same gate as AndroidPdfViewer:
     * allowed while swiping is enabled, or while zoomed in even if swipe is
     * disabled. Text/marker selection drags own the gesture in selection mode.
     */
    private fun crossAxisTouchPanningAllowed(): Boolean =
        selectionMode == SelectionMode.OFF && (swipeEnabled || zoom > minZoom)

    private fun scrollHorizontalCrossBy(distance: Float) {
        if (displayMode != PageDisplayMode.HORIZONTAL || !distance.isFinite()) return
        val layout = currentLayout() ?: return
        val maxCross =
            (layout.maxHeight * zoom - currentViewportHeight().toFloat()).coerceAtLeast(0f)
        if (maxCross <= 0f) return
        val next = (horizontalCrossOffsetPx + distance).coerceIn(0f, maxCross)
        if (abs(next - horizontalCrossOffsetPx) < 0.01f) return
        horizontalCrossOffsetPx = next
        updateVisibleHolderPositions()
        onPageScrolled?.invoke(current, positionOffsetValue())
    }

    private fun scrollVerticalCrossBy(distance: Float) {
        if (displayMode != PageDisplayMode.VERTICAL || !distance.isFinite()) return
        val layout = currentLayout() ?: return
        val maxCross =
            (layout.maxWidth * zoom - currentColumnWidth().toFloat()).coerceAtLeast(0f)
        if (maxCross <= 0f) return
        val next = (verticalCrossOffsetPx + distance).coerceIn(0f, maxCross)
        if (abs(next - verticalCrossOffsetPx) < 0.01f) return
        verticalCrossOffsetPx = next
        updateVisibleHolderPositions()
        onPageScrolled?.invoke(current, positionOffsetValue())
    }

    private fun smoothPrimaryBy(delta: Float) {
        if (abs(delta) < 0.5f) return
        val px = delta.roundToInt()
        if (displayMode == PageDisplayMode.VERTICAL) {
            smoothScrollBy(0, px)
        } else {
            smoothScrollBy(if (rtlEnabled) -px else px, 0)
        }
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
            val layout = currentLayout() ?: return false
            return boundedPageFling(layout, primaryVelocity, vertical)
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
        val viewport = viewportPrimary()
        val pageOffset = geometry.offset * zoom
        val pageLength = (if (vertical) geometry.height else geometry.width) * zoom
        val minScroll = pageOffset
        val maxScroll = (pageOffset + pageLength - viewport).coerceAtLeast(minScroll)
        val scroll = primaryScrollOffsetPx().toFloat()
        val logicalVelocity = if (!vertical && rtlEnabled) -velocity else velocity
        val delta = (logicalVelocity * 0.25f).coerceIn(-viewport, viewport)
        val target = (scroll + delta).coerceIn(minScroll, maxScroll)
        val move = target - scroll
        if (abs(move) > 1f) smoothPrimaryBy(move)
        return true
    }

    /** Snaps the current page to the viewport edge, when page snapping is enabled. */
    fun performPageSnap() {
        if (!pageSnapEnabled || released) return
        snapToCurrentPage()
    }

    private fun snapToCurrentPage() {
        if (pageCount <= 0 || released) return
        val layout = currentLayout() ?: return
        val vertical = displayMode == PageDisplayMode.VERTICAL
        val viewport = viewportPrimary()
        if (viewport <= 0f) return
        val scroll = primaryScrollOffsetPx().toFloat()
        val maxScroll = (layout.documentLength * zoom - viewport).coerceAtLeast(0f)
        if (maxScroll <= 0f) return
        val page = when {
            scroll < 1f -> 0
            scroll > maxScroll - 1f -> layout.pages.lastIndex
            else -> PageLayoutCalculator.pageAtOffset(layout, scroll + viewport / 2f, zoom)
                .coerceIn(0, layout.pages.lastIndex)
        }
        val geometry = layout.pages[page]
        val pageOffset = geometry.offset * zoom
        val pageLength = (if (vertical) geometry.height else geometry.width) * zoom
        val target = when {
            viewport >= pageLength -> pageOffset - (viewport - pageLength) / 2f
            scroll <= pageOffset -> pageOffset
            scroll + viewport > pageOffset + pageLength ->
                pageOffset - viewport + pageLength
            else -> return
        }
        val clamped = target.coerceIn(0f, maxScroll)
        smoothPrimaryBy(clamped - scroll)
    }

    /** Uses the largest page as the layout reference (off) or fits every page (on). */
    fun setFitEachPage(enabled: Boolean) {
        if (fitEachPage == enabled) return
        fitEachPage = enabled
        pendingDocumentOffsets = null
        horizontalCrossOffsetPx = 0f
        verticalCrossOffsetPx = 0f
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
        applyZoom(target)
    }

    /**
     * Library hook that sets the zoom without clamping to [minZoom]/[maxZoom],
     * matching the legacy AndroidPdfViewer `zoomTo(float)` semantics. The value
     * must be positive and finite.
     */
    @JvmSynthetic
    fun setZoomUnchecked(zoom: Float) {
        require(zoom.isFinite() && zoom > 0f) { "zoom must be positive and finite" }
        if (zoom == this.zoom) return
        applyZoom(zoom)
    }

    private fun applyZoom(target: Float) {
        zoom = target
        pendingDocumentOffsets = null
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
        post {
            clampCrossOffsets()
            updateVisibleHolderPositions()
        }
    }

    private fun animateZoomTo(target: Float, focusX: Float, focusY: Float) {
        doubleTapAnimator?.cancel()
        val from = zoom
        if (from == target) return
        doubleTapAnimator = ValueAnimator.ofFloat(from, target).apply {
            duration = ZOOM_ANIMATION_DURATION
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                setZoomAround(value, focusX, focusY)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (doubleTapAnimator === this@apply) doubleTapAnimator = null
                }
            })
            start()
        }
    }

    private fun clampCrossOffsets() {
        val layout = currentLayout() ?: return
        horizontalCrossOffsetPx = if (displayMode == PageDisplayMode.HORIZONTAL) {
            horizontalCrossOffsetPx.coerceIn(
                0f,
                (layout.maxHeight * zoom - currentViewportHeight().toFloat())
                    .coerceAtLeast(0f)
            )
        } else {
            0f
        }
        verticalCrossOffsetPx = if (displayMode == PageDisplayMode.VERTICAL) {
            verticalCrossOffsetPx.coerceIn(
                0f,
                (layout.maxWidth * zoom - currentColumnWidth().toFloat())
                    .coerceAtLeast(0f)
            )
        } else {
            0f
        }
    }

    /**
     * Changes the zoom while keeping the document content under
     * ([focusX], [focusY]) (view coordinates) in place, like
     * AndroidPdfViewer's `zoomCenteredTo`.
     */
    fun setZoomAround(zoom: Float, focusX: Float, focusY: Float) {
        val target = zoom.coerceIn(minZoom, maxZoom)
        if (target == this.zoom) return
        val dzoom = target / this.zoom
        val oldX = documentOffsetX()
        val oldY = documentOffsetY()
        val baseX = oldX * dzoom + (focusX - focusX * dzoom)
        val baseY = oldY * dzoom + (focusY - focusY * dzoom)
        this.zoom = target
        pendingDocumentOffsets = baseX to baseY
        invalidateRenders()
        pageAdapter.notifyDataSetChanged()
        moveDocumentTo(baseX, baseY)
        post {
            val pending = pendingDocumentOffsets
            if (pending != null) {
                pendingDocumentOffsets = null
                moveDocumentTo(pending.first, pending.second)
            }
        }
    }

    /**
     * Rotates every page clockwise by [degrees] (0, 90, 180 or 270) for
     * display only: the document and the cached bitmaps are unchanged.
     */
    fun setRotation(degrees: Int) {
        val normalized = ((degrees % 360) + 360) % 360
        require(normalized % 90 == 0) { "rotation must be a multiple of 90" }
        if (rotationDegrees == normalized) return
        rotationDegrees = normalized
        pendingDocumentOffsets = null
        horizontalCrossOffsetPx = 0f
        verticalCrossOffsetPx = 0f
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
        pendingDocumentOffsets = null
        horizontalCrossOffsetPx = 0f
        verticalCrossOffsetPx = 0f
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

        val frameLeft = child.left + holder.frame.left + holder.frame.translationX
        val frameTop = child.top + holder.frame.top + holder.frame.translationY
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
     * Switches between continuous vertical scrolling and horizontal page
     * flipping. Both modes use the AndroidPdfViewer-style page layout.
     */
    fun setDisplayMode(mode: PageDisplayMode) {
        if (displayMode == mode) return
        pendingDocumentOffsets = null
        horizontalCrossOffsetPx = 0f
        verticalCrossOffsetPx = 0f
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
        if (Looper.myLooper() == Looper.getMainLooper()) {
            clearVisibleBitmaps()
        }
        synchronized(renderLock) {
            renderGeneration++
            cache.evictAll()
            tileCache.evictAll()
            tilesRendering.clear()
            failedTiles.clear()
        }
    }

    /**
     * Detaches bitmaps from attached holders before their cache entries are
     * evicted, so [recycleEvictedBitmap] can recycle them synchronously without
     * ever recycling a bitmap that is still being drawn.
     */
    private fun clearVisibleBitmaps() {
        forEachVisibleHolder { holder ->
            holder.image.setImageBitmap(null)
            holder.image.clearTiles()
            holder.tiles = null
        }
    }

    /**
     * Recycles a bitmap removed from an LRU cache. Evictions that happen on the
     * render worker are re-checked on the main thread; a bitmap still attached to
     * a visible holder is left to the GC instead of being recycled under it.
     */
    private fun recycleEvictedBitmap(bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (!isBitmapDisplayed(bitmap)) bitmap.recycle()
        } else {
            mainHandler.post {
                if (!bitmap.isRecycled && !isBitmapDisplayed(bitmap)) bitmap.recycle()
            }
        }
    }

    private fun isBitmapDisplayed(bitmap: Bitmap): Boolean {
        var displayed = false
        forEachVisibleHolder { holder ->
            if (holder.image.isShowingBitmap(bitmap)) displayed = true
        }
        return displayed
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
        // Feed the detectors once for every event, so cross-axis pan and
        // pinch zoom also work while the RecyclerView consumes the pan.
        tapDetector.onTouchEvent(event)
        if (swipeEnabled) scaleDetector.onTouchEvent(event)
        // AndroidPdfViewer still allows panning a zoomed page when swipe is
        // disabled (DragPinchManager.onScroll: isZooming() || isSwipeEnabled()).
        if (!swipeEnabled && zoom <= minZoom) return true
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
        doubleTapAnimator?.cancel()
        doubleTapAnimator = null
        mainHandler.removeCallbacksAndMessages(null)
        executor.shutdown()
        invalidateRenders()
        annotations.clear()
        textRuns.clear()
        links.clear()
        metricsWaiters.clear()
        selectionMode = SelectionMode.OFF
        markerHistory.clear()
        pendingDocumentOffsets = null
        onHighlightAdded = null
        onHighlightRemoved = null
        onTextSelected = null
        onLinkTapped = null
        onLinkTap = null
        onTap = null
        onLongPress = null
        onDrawPage = null
        forEachVisibleHolder { it.overlay.onDrawOverlay = null }
        onPageRendered = null
        onPageScrolled = null
        onPageReady = null
        onPageError = null
        onError = null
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
            val item = FrameLayout(context).apply {
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                clipChildren = false
            }
            val frame = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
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
            item.addView(frame)
            return PageHolder(item, frame, image, overlay)
        }

        override fun onViewRecycled(holder: PageHolder) {
            holder.tiles = null
            holder.image.setImageBitmap(null)
            holder.image.clearTiles()
            holder.overlay.onTextSelected = null
            holder.overlay.onDrawOverlay = null
        }

        override fun onBindViewHolder(holder: PageHolder, position: Int) {
            val doc = document ?: return
            if (released || doc.isClosed) return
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

            holder.overlay.onDrawOverlay = onDrawPage?.let { listener ->
                { canvas, w, h ->
                    // The frame is exactly the zoomed page in both display
                    // modes, so overlay-local coordinates are page-local.
                    listener(canvas, w, h, position)
                }
            }
            val horizontal = displayMode == PageDisplayMode.HORIZONTAL
            val currentZoom = zoom
            val spanCount = if (doublePage && !horizontal) 2 else 1
            val targetWidth =
                (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) / spanCount
            val targetHeight =
                height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels

            val layout = currentLayout()
            val geometry = layout?.pages?.getOrNull(position)
            val displaySize: Pair<Int, Int> = if (geometry != null) {
                (geometry.width * currentZoom).roundToInt().coerceAtLeast(1) to
                    (geometry.height * currentZoom).roundToInt().coerceAtLeast(1)
            } else {
                // Before all page metrics arrive, keep the old per-page
                // placeholder so first paint is immediate.
                val aspect = pageAspects[position] ?: PLACEHOLDER_ASPECT
                verticalFrameSize(aspect, targetWidth, targetHeight, currentZoom)
            }
            val displayW = displaySize.first
            val displayH = displaySize.second
            val leadingMargin = geometry?.let {
                (it.leadingMargin * currentZoom).roundToInt().coerceAtLeast(0)
            } ?: (if (horizontal) 0 else pageSpacingPx / 2)
            val trailingMargin = geometry?.let {
                (it.trailingMargin * currentZoom).roundToInt().coerceAtLeast(0)
            } ?: (if (horizontal) 0 else pageSpacingPx - pageSpacingPx / 2)

            val itemParams = holder.item.layoutParams as LayoutParams
            if (horizontal) {
                itemParams.width = leadingMargin + displayW + trailingMargin
                itemParams.height = LayoutParams.MATCH_PARENT
            } else {
                itemParams.width = LayoutParams.MATCH_PARENT
                itemParams.height = leadingMargin + displayH + trailingMargin
            }
            holder.item.layoutParams = itemParams
            holder.frame.layoutParams = FrameLayout.LayoutParams(displayW, displayH).apply {
                leftMargin = if (horizontal) leadingMargin else 0
                topMargin = if (horizontal) 0 else leadingMargin
            }
            applyHolderPosition(holder, position, layout)

            if (released) return

            val rotatedQuarter = rotationDegrees % 180 != 0
            val pageRenderSize = if (rotatedQuarter) displayH to displayW else displayW to displayH
            val pixelBudget = effectiveBitmapPixelBudget()

            try {
                executor.execute {
                    if (released || doc.isClosed ||
                        token != holder.token || generation != renderGeneration
                    ) {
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
                            val full = capPageSize(pageRenderSize)
                            if (full.first.toLong() * full.second > pixelBudget) {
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

                        if (released || doc.isClosed ||
                            generation != renderGeneration
                        ) {
                            return@execute
                        }
                        mainHandler.post {
                            if (!released && !doc.isClosed &&
                                token == holder.token &&
                                generation == renderGeneration
                            ) {
                                holder.image.setImageBitmap(bitmap)
                                applyPageGeometry(
                                    holder,
                                    bitmap.width,
                                    bitmap.height,
                                    displaySize
                                )
                                holder.image.setAntialiasing(antialiasingEnabled)
                                holder.tiles = null
                                // The overlay may have been drawn before the
                                // bitmap existed; redraw it now.
                                holder.overlay.invalidate()
                                applyHolderPosition(holder, position, currentLayout())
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
        val existing = holder.frame.layoutParams
        holder.frame.layoutParams = FrameLayout.LayoutParams(
            displayWidth,
            displayHeight
        ).apply {
            leftMargin = (existing as? ViewGroup.MarginLayoutParams)?.leftMargin ?: 0
            topMargin = (existing as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        }
        holder.image.showTiles(width, height)
        holder.image.scaleType = ImageView.ScaleType.MATRIX
        holder.image.imageMatrix =
            rotationMatrix(rotationDegrees, width, height, displayWidth, displayHeight)
        holder.image.setAntialiasing(antialiasingEnabled)
        holder.overlay.invalidate()
        applyHolderPosition(holder, page, currentLayout())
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

        val frameLeft = holder.frame.left + holder.frame.translationX + holder.itemView.left
        val frameTop = holder.frame.top + holder.frame.translationY + holder.itemView.top
        val frameWidth = holder.frame.layoutParams?.width?.takeIf { it > 0 }
            ?: holder.frame.width.coerceAtLeast(1)
        val frameHeight = holder.frame.layoutParams?.height?.takeIf { it > 0 }
            ?: holder.frame.height.coerceAtLeast(1)
        val scaleX = state.width.toFloat() / frameWidth
        val scaleY = state.height.toFloat() / frameHeight
        val visibleLeft = ((0f - frameLeft) * scaleX).roundToInt().coerceAtLeast(0)
        val visibleRight = ((width - frameLeft) * scaleX).roundToInt().coerceAtMost(state.width)
        val visibleTop = ((0f - frameTop) * scaleY).roundToInt().coerceAtLeast(0)
        val visibleBottom = ((height - frameTop) * scaleY).roundToInt().coerceAtMost(state.height)
        if (visibleRight <= visibleLeft || visibleBottom <= visibleTop) {
            holder.image.clearTiles()
            return
        }

        val columns = PageTileGrid.visibleColumns(
            state.width,
            visibleLeft,
            visibleRight,
            tileSizePx
        )
        val rows = PageTileGrid.visibleRows(
            state.height,
            visibleTop,
            visibleBottom,
            tileSizePx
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
                    placements.add(
                        TilePlacement(bitmap, column * tileSizePx, row * tileSizePx)
                    )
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

        val left = key.column * tileSizePx
        val top = key.row * tileSizePx
        val tileWidth = PageTileGrid.tileWidth(fullWidth, key.column, tileSizePx)
        val tileHeight = PageTileGrid.tileHeight(fullHeight, key.row, tileSizePx)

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
            val full = capPageSize(render)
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
        val item: FrameLayout,
        val frame: FrameLayout,
        val image: TiledImageView,
        val overlay: AnnotationOverlayView
    ) : ViewHolder(item) {
        @Volatile
        var token: Int = 0

        /** Non-null while this holder displays a page composed from tiles. */
        var tiles: TileState? = null
    }

    private companion object {
        const val MIN_ZOOM = 0.5f
        const val MAX_ZOOM = 4f
        const val DEFAULT_MID_ZOOM = 2f
        const val ZOOM_ANIMATION_DURATION = 400L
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

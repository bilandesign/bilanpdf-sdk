package com.bilandesgin.bilanpdf.viewer

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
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
                setZoomAround(if (zoom > 1.5f) 1f else 2f, e.x, e.y)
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
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                setZoomAround(pending, detector.focusX, detector.focusY)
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

    private var fitMode = PageFitMode.WIDTH
    private var displayMode = PageDisplayMode.VERTICAL
    private var doublePage = false
    private var snapEnabled = false
    private var rotationDegrees = 0
    private var current = 0
    private var snapHelper: PagerSnapHelper? = null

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
        layoutManager = LinearLayoutManager(context)
        adapter = pageAdapter
        itemAnimator = null

        addOnScrollListener(object : OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                // The page at the viewport center is the one being read. Using
                // the first visible child would report the previous page while
                // a short last page cannot fill the screen.
                val center = findChildViewUnder(width / 2f, height / 2f)
                val position = if (center != null) {
                    getChildAdapterPosition(center)
                } else {
                    (layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()
                }
                if (position != NO_POSITION && position != current) {
                    current = position
                    pendingFocus = null
                    onPageRendered?.invoke(position)
                }
                val vertical = displayMode == PageDisplayMode.VERTICAL
                val range = (if (vertical) {
                    computeVerticalScrollRange() - computeVerticalScrollExtent()
                } else {
                    computeHorizontalScrollRange() - computeHorizontalScrollExtent()
                }).coerceAtLeast(1)
                val offset = if (vertical) computeVerticalScrollOffset() else computeHorizontalScrollOffset()
                onPageScrolled?.invoke(current, (offset.toFloat() / range).coerceIn(0f, 1f))
                if (dy != 0) {
                    forEachVisibleHolder { holder ->
                        if (holder.tiles != null) refreshTiles(holder)
                    }
                }
            }
        })
    }

    fun setDocument(document: BilanPdfDocument?) {
        if (released) return
        pendingFocus = null
        this.document = document
        invalidateRenders()
        current = 0
        pageAdapter.notifyDataSetChanged()
        if (document != null) {
            scrollToPosition(0)
        }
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
        pageAspects.clear()
        invalidateRenders()
        current = 0
        pageAdapter.notifyDataSetChanged()
        if (pageCount > 0) scrollToPosition(0)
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

        val frameLeft = holder.itemView.left + holder.frame.left - holder.scroll.scrollX
        val contentTop = focusY - holder.itemView.top - holder.frame.top
        val normalizedX = ((focusX - frameLeft) / holder.frame.width).coerceIn(0f, 1f)
        val normalizedY = (contentTop / holder.frame.height).coerceIn(0f, 1f)
        val focusInItemX = focusX - holder.itemView.left

        val spanCount = if (doublePage && displayMode == PageDisplayMode.VERTICAL) 2 else 1
        val targetWidth = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) / spanCount
        val targetHeight = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val newHeight = verticalFrameSize(aspect, targetWidth, targetHeight, target).second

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
        val pageOffset = (focusY - normalizedY * newHeight).toInt()
        (layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(current, pageOffset)
    }

    /** Keeps the current page's middle in view after a zoom change. */
    private fun centerCurrentPage() {
        if (displayMode != PageDisplayMode.VERTICAL) return
        post {
            // An anchored zoom already positioned the page; do not overwrite it.
            if (pendingFocus != null) return@post
            val aspect = pageAspects[current] ?: return@post
            val span = if (doublePage) 2 else 1
            val pageHeight = ((width.coerceAtLeast(1) / span) * zoom * aspect).toInt()
            val offset = -((pageHeight - height) / 2).coerceAtLeast(0)
            (layoutManager as? LinearLayoutManager)
                ?.scrollToPositionWithOffset(current, offset)
        }
    }

    /** Centers the horizontally scrollable page, so zoom grows from its middle. */
    private fun centerScroll(holder: PageHolder) {
        holder.scroll.post {
            val childWidth = holder.frame.width.takeIf { it > 0 }
                ?: holder.frame.layoutParams.width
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
            val childWidth = holder.frame.width.takeIf { it > 0 }
                ?: holder.frame.layoutParams.width
            val max = (childWidth - holder.scroll.width).coerceAtLeast(0)
            val desired = (focus.normalizedX * childWidth - focus.focusXInItem).toInt()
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

        val localX = x - child.left + holder.scroll.scrollX
        val localY = y - child.top + holder.scroll.scrollY

        val link = PageLinkHitTester.hit(
            links = pageLinks,
            x = localX,
            y = localY,
            imageMatrix = holder.image.imageMatrix,
            drawableWidth = drawable.intrinsicWidth,
            drawableHeight = drawable.intrinsicHeight
        ) ?: run {
            android.util.Log.d(
                "BilanPdfPageView",
                "link miss page=$position tap=($x,$y) local=($localX,$localY) drawable=${drawable.intrinsicWidth}x${drawable.intrinsicHeight} links=$pageLinks"
            )
            return false
        }

        onLinkTapped?.invoke(position, link)

        val pageLeft = (child.left - holder.scroll.scrollX + holder.frame.left).toFloat()
        val pageTop = (child.top - holder.scroll.scrollY + holder.frame.top).toFloat()
        val pageWidth = holder.frame.width.takeIf { it > 0 } ?: drawable.intrinsicWidth
        val pageHeight = holder.frame.height.takeIf { it > 0 } ?: drawable.intrinsicHeight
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
                pageWidth = pageWidth.toFloat(),
                pageHeight = pageHeight.toFloat(),
                linkLeft = pageLeft + bounds[0],
                linkTop = pageTop + bounds[1],
                linkRight = pageLeft + bounds[2],
                linkBottom = pageTop + bounds[3]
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

        layoutManager = LinearLayoutManager(
            context,
            if (mode == PageDisplayMode.HORIZONTAL) {
                LinearLayoutManager.HORIZONTAL
            } else {
                LinearLayoutManager.VERTICAL
            },
            false
        )

        reattachSnap()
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

        layoutManager = GridLayoutManager(context, if (enabled) 2 else 1)
        reattachSnap()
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

    private fun reattachSnap() {
        if (!snapEnabled) return
        snapHelper?.attachToRecyclerView(null)
        snapHelper = PagerSnapHelper().also { it.attachToRecyclerView(this) }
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

    /** Snaps to a full page after each fling. Off by default. */
    fun setSnapEnabled(enabled: Boolean) {
        snapEnabled = enabled
        if (enabled == (snapHelper != null)) return
        if (enabled) {
            snapHelper = PagerSnapHelper().also { it.attachToRecyclerView(this) }
        } else {
            snapHelper?.attachToRecyclerView(null)
            snapHelper = null
        }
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
                isFillViewport = true
                isHorizontalScrollBarEnabled = false
            }
            val frame = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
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
            scroll.addView(frame)
            val holder = PageHolder(scroll, frame, image, overlay)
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
            holder.overlay.onDrawOverlay = onDrawPage?.let { listener ->
                { canvas, w, h -> listener(canvas, w, h, position) }
            }
            holder.overlay.onTextSelected = { runs ->
                if (selectionMode == SelectionMode.MARKER && runs.isNotEmpty()) {
                    addHighlight(
                        position,
                        PageAnnotationMark(runs.map { it.rect }, markerColor)
                    )
                }
                onTextSelected?.invoke(position, runs)
            }

            holder.scroll.layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                if (displayMode == PageDisplayMode.HORIZONTAL) {
                    LayoutParams.MATCH_PARENT
                } else {
                    LayoutParams.WRAP_CONTENT
                }
            ).apply {
                if (pageSpacingPx > 0) {
                    if (displayMode == PageDisplayMode.HORIZONTAL) {
                        setMargins(pageSpacingPx / 2, 0, pageSpacingPx - pageSpacingPx / 2, 0)
                    } else {
                        setMargins(0, pageSpacingPx / 2, 0, pageSpacingPx - pageSpacingPx / 2)
                    }
                }
            }

            val spanCount = if (doublePage && displayMode == PageDisplayMode.VERTICAL) 2 else 1
            val targetWidth =
                (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) / spanCount
            val targetHeight =
                height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels

            if (displayMode == PageDisplayMode.HORIZONTAL) {
                holder.frame.layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            } else {
                // Two-page mode always fits the column width, otherwise a
                // height-fitted page would overlap its neighbour.
                val placeholder =
                    verticalFrameSize(PLACEHOLDER_ASPECT, targetWidth, targetHeight, zoom)
                holder.frame.layoutParams =
                    FrameLayout.LayoutParams(placeholder.first, placeholder.second)
            }
            centerScroll(holder)

            if (released) return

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
                            val full = capPageSize(fullBitmapSize(info, targetWidth, targetHeight))
                            if (full.first.toLong() * full.second > bitmapPixelBudget) {
                                mainHandler.post {
                                    if (!released && token == holder.token &&
                                        generation == renderGeneration
                                    ) {
                                        enterTiledMode(holder, position, generation, full.first, full.second)
                                    }
                                }
                                return@execute
                            }

                            val (bitmapWidth, bitmapHeight) =
                                bitmapSize(info, targetWidth, targetHeight, zoom)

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
                                if (displayMode == PageDisplayMode.HORIZONTAL) {
                                    holder.image.scaleType = ImageView.ScaleType.FIT_CENTER
                                    holder.frame.layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                } else {
                                    applyPageGeometry(holder, bitmap.width, bitmap.height)
                                }
                                holder.image.setImageBitmap(bitmap)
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
        height: Int
    ) {
        holder.tiles = TileState(page, generation, width, height)
        val rotated = rotationDegrees % 180 != 0
        holder.frame.layoutParams = FrameLayout.LayoutParams(
            if (rotated) height else width,
            if (rotated) width else height
        )
        holder.image.showTiles(width, height)
        holder.image.scaleType = ImageView.ScaleType.MATRIX
        holder.image.imageMatrix = rotationMatrix(rotationDegrees, width, height)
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

    private fun applyPageGeometry(holder: PageHolder, bitmapWidth: Int, bitmapHeight: Int) {
        val rotated = rotationDegrees % 180 != 0
        holder.frame.layoutParams = FrameLayout.LayoutParams(
            if (rotated) bitmapHeight else bitmapWidth,
            if (rotated) bitmapWidth else bitmapHeight
        )
        if (rotationDegrees == 0) {
            holder.image.scaleType = ImageView.ScaleType.FIT_CENTER
        } else {
            holder.image.scaleType = ImageView.ScaleType.MATRIX
            holder.image.imageMatrix =
                rotationMatrix(rotationDegrees, bitmapWidth, bitmapHeight)
        }
    }

    /**
     * Maps unrotated content of [width]×[height] into the rotated frame:
     * rotate about the origin, then translate back into positive coordinates.
     */
    private fun rotationMatrix(degrees: Int, width: Int, height: Int): Matrix =
        Matrix().apply {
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
        val pageTop = holder.itemView.top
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

    /** Full display size of a page at the current mode, zoom and fit. */
    private fun fullBitmapSize(
        info: PdfPageInfo,
        targetWidth: Int,
        targetHeight: Int
    ): Pair<Int, Int> = when {
        displayMode == PageDisplayMode.HORIZONTAL -> PageBitmapSize.calculateFitFull(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            viewportWidth = targetWidth,
            viewportHeight = targetHeight,
            zoom = zoom,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
        fitMode == PageFitMode.HEIGHT && !doublePage -> PageBitmapSize.calculateHeightFull(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            targetHeight = targetHeight,
            zoom = zoom,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
        fitMode == PageFitMode.BOTH && !doublePage -> PageBitmapSize.calculateFitFull(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            viewportWidth = targetWidth,
            viewportHeight = targetHeight,
            zoom = zoom,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
        else -> PageBitmapSize.calculateFull(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            targetWidth = targetWidth,
            zoom = zoom,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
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
            val (bitmapWidth, bitmapHeight) =
                bitmapSize(info, targetWidth, targetHeight, zoom)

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

    /**
     * Scales the requested page size down to the pixel budget, and clamps the
     * page aspect so a malformed PDF cannot request an enormous bitmap.
     */
    private fun bitmapSize(
        info: PdfPageInfo,
        targetWidth: Int,
        targetHeight: Int,
        zoom: Float
    ): Pair<Int, Int> = when {
        displayMode == PageDisplayMode.HORIZONTAL -> PageBitmapSize.calculateFit(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            viewportWidth = targetWidth,
            viewportHeight = targetHeight,
            zoom = 1f,
            pixelBudget = bitmapPixelBudget,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
        fitMode == PageFitMode.HEIGHT && !doublePage -> PageBitmapSize.calculateHeight(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            targetHeight = targetHeight,
            zoom = zoom,
            pixelBudget = bitmapPixelBudget,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
        fitMode == PageFitMode.BOTH && !doublePage -> PageBitmapSize.calculateFit(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            viewportWidth = targetWidth,
            viewportHeight = targetHeight,
            zoom = zoom,
            pixelBudget = bitmapPixelBudget,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
        else -> PageBitmapSize.calculate(
            widthPoints = info.widthPoints,
            heightPoints = info.heightPoints,
            targetWidth = targetWidth,
            zoom = zoom,
            pixelBudget = bitmapPixelBudget,
            fallbackAspect = PLACEHOLDER_ASPECT
        )
    }

    private class PageHolder(
        val scroll: HorizontalScrollView,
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

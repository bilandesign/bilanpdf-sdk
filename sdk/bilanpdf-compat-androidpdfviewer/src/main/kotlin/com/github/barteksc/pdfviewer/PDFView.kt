package com.github.barteksc.pdfviewer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.animation.DecelerateInterpolator
import android.widget.RelativeLayout
import androidx.recyclerview.widget.RecyclerView
import com.bilandesign.bilanpdf.BilanPDF
import com.bilandesign.bilanpdf.BilanPdfDocument
import com.bilandesign.bilanpdf.engine.PdfBookmark
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesign.bilanpdf.source.DocumentSource as BilanSource
import com.bilandesign.bilanpdf.viewer.BilanPdfPageView
import com.bilandesign.bilanpdf.viewer.PageDisplayMode
import com.bilandesign.bilanpdf.viewer.PageFitMode
import com.bilandesign.bilanpdf.viewer.PageLinkTap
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
import com.github.barteksc.pdfviewer.model.LinkTapEvent
import com.github.barteksc.pdfviewer.model.PagePart
import com.github.barteksc.pdfviewer.scroll.ScrollHandle
import com.github.barteksc.pdfviewer.source.BilanBackedSource
import com.github.barteksc.pdfviewer.source.DocumentSource
import com.github.barteksc.pdfviewer.util.Constants
import com.github.barteksc.pdfviewer.util.FitPolicy
import com.github.barteksc.pdfviewer.util.Util
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.util.SizeF
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.roundToInt

/**
 * Compatibility implementation of AndroidPdfViewer's `PDFView`, backed by
 * BilanPDF. It owns its compatibility code and opens the document itself; it
 * does not include or call AndroidPdfViewer.
 *
 * Remove the original AndroidPdfViewer dependency before adding this module:
 * both define the `com.github.barteksc.pdfviewer` package.
 */
open class PDFView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RelativeLayout(context, attrs, defStyleAttr) {

    internal val engine = PdfiumEngine(context)
    internal var inner = BilanPdfPageView(context)
    private var loader = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var zoomAnimator: ValueAnimator? = null

    /** Document opened by this view. Closed by [recycle] and before reloading. */
    @Volatile
    internal var ownedDocument: BilanPdfDocument? = null

    @Volatile
    private var loadGeneration = 0

    @Volatile
    private var isRecycledFlag = true

    @Volatile
    private var renderNotified = false

    // Per-load callbacks (cleared by recycle()).
    private var errorCallback: ((Throwable) -> Unit)? = null
    private var pageErrorListener: OnPageErrorListener? = null
    private var pageChangeListener: OnPageChangeListener? = null
    private var pageScrollListener: OnPageScrollListener? = null
    private var loadListener: OnLoadCompleteListener? = null
    private var renderListener: OnRenderListener? = null
    private var tapListener: OnTapListener? = null
    private var longPressListener: OnLongPressListener? = null
    private var drawListener: OnDrawListener? = null
    private var drawAllListener: OnDrawListener? = null
    private var linkHandler: LinkHandler? = null
    private var scrollHandle: ScrollHandle? = null
    private var scrollHandleSetup = false

    // View state.
    @Volatile
    private var swipeEnabledFlag = true

    @Volatile
    private var annotationRenderingFlag = false

    @Volatile
    private var antialiasingFlag = true

    @Volatile
    private var spacingPxValue = 0

    @Volatile
    private var autoSpacingFlag = false

    @Volatile
    private var pageSnapFlag = true

    @Volatile
    private var pageFlingFlag = true

    @Volatile
    private var fitEachPageFlag = false

    @Volatile
    private var fitPolicyValue = FitPolicy.WIDTH

    @Volatile
    private var nightModeFlag = false

    @Volatile
    private var bestQualityFlag = false

    @Volatile
    private var renderDuringScaleFlag = false

    /** Explicit RTL choice from [setRtlEnabled]/Configurator; null follows layout direction. */
    @Volatile
    private var rtlOverride: Boolean? = null

    init {
        setWillNotDraw(false)
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun onRtlPropertiesChanged(layoutDirection: Int) {
        super.onRtlPropertiesChanged(layoutDirection)
        val rtl = rtlOverride ?: (layoutDirection == LAYOUT_DIRECTION_RTL)
        if (!isRecycledFlag) inner.setRtlEnabled(rtl)
    }

    /** Reverses horizontal page order/swipe direction. When unset, follows layout direction. */
    open fun setRtlEnabled(enabled: Boolean) {
        rtlOverride = enabled
        inner.setRtlEnabled(enabled)
    }

    open fun isRtlEnabled(): Boolean =
        rtlOverride ?: (layoutDirection == LAYOUT_DIRECTION_RTL)

    // ---------------------------------------------------------------- legacy getters

    @get:JvmName("currentPageValue")
    val currentPage: Int
        get() = inner.currentPage

    open fun getCurrentPage(): Int = currentPage

    @get:JvmName("pageCountValue")
    val pageCount: Int
        get() = inner.pageCount

    open fun getPageCount(): Int = pageCount

    /** Live zoom of the underlying page view, clamped between [minZoom] and [maxZoom]. */
    @get:JvmName("zoomValue")
    val zoom: Float
        get() = inner.zoomLevel

    open fun getZoom(): Float = zoom

    @get:JvmName("currentXOffsetValue")
    val currentXOffset: Float
        get() = inner.documentOffsetX()

    open fun getCurrentXOffset(): Float = currentXOffset

    @get:JvmName("currentYOffsetValue")
    val currentYOffset: Float
        get() = inner.documentOffsetY()

    open fun getCurrentYOffset(): Float = currentYOffset

    @get:JvmName("positionOffsetValue")
    @set:JvmName("positionOffsetValue")
    var positionOffset: Float
        get() = inner.positionOffsetValue()
        set(value) {
            setPositionOffset(value, true)
        }

    open fun getPositionOffset(): Float = positionOffset

    @get:JvmName("swipeVerticalValue")
    val isSwipeVertical: Boolean
        get() = !inner.isHorizontal

    open fun isSwipeVertical(): Boolean = isSwipeVertical

    @get:JvmName("swipeEnabledValue")
    @set:JvmName("swipeEnabledValue")
    var isSwipeEnabled: Boolean
        get() = swipeEnabledFlag
        set(value) {
            setSwipeEnabled(value)
        }

    open fun isSwipeEnabled(): Boolean = isSwipeEnabled

    @get:JvmName("annotationRenderingValue")
    val isAnnotationRendering: Boolean
        get() = annotationRenderingFlag

    open fun isAnnotationRendering(): Boolean = isAnnotationRendering

    @get:JvmName("antialiasingValue")
    val isAntialiasing: Boolean
        get() = antialiasingFlag

    open fun isAntialiasing(): Boolean = isAntialiasing

    @get:JvmName("spacingPxValue")
    val spacingPx: Int
        get() = spacingPxValue

    open fun getSpacingPx(): Int = spacingPx

    @get:JvmName("autoSpacingValue")
    val isAutoSpacingEnabled: Boolean
        get() = autoSpacingFlag

    open fun isAutoSpacingEnabled(): Boolean = isAutoSpacingEnabled

    @get:JvmName("pageFlingValue")
    val isPageFlingEnabled: Boolean
        get() = pageFlingFlag

    open fun isPageFlingEnabled(): Boolean = isPageFlingEnabled

    @get:JvmName("pageSnapValue")
    val isPageSnap: Boolean
        get() = pageSnapFlag

    open fun isPageSnap(): Boolean = isPageSnap

    @get:JvmName("pageFitPolicyValue")
    val pageFitPolicy: FitPolicy
        get() = fitPolicyValue

    open fun getPageFitPolicy(): FitPolicy = pageFitPolicy

    @get:JvmName("fitEachPageValue")
    val isFitEachPage: Boolean
        get() = fitEachPageFlag

    open fun isFitEachPage(): Boolean = isFitEachPage

    @get:JvmName("bestQualityValue")
    val isBestQuality: Boolean
        get() = bestQualityFlag

    open fun isBestQuality(): Boolean = isBestQuality

    @get:JvmName("zoomingValue")
    val isZooming: Boolean
        get() = zoom != minZoom

    open fun isZooming(): Boolean = isZooming

    @get:JvmName("renderDuringScaleValue")
    val doRenderDuringScale: Boolean
        get() = renderDuringScaleFlag

    open fun doRenderDuringScale(): Boolean = doRenderDuringScale

    @get:JvmName("minZoomValue")
    @set:JvmName("minZoomValue")
    var minZoom: Float = DEFAULT_MIN_SCALE
        set(value) {
            field = value
            syncZoomBounds()
        }

    open fun getMinZoom(): Float = effectiveZoomBounds().first

    open fun setMinZoom(minZoom: Float) {
        this.minZoom = minZoom
    }

    @get:JvmName("midZoomValue")
    @set:JvmName("midZoomValue")
    var midZoom: Float = DEFAULT_MID_SCALE
        set(value) {
            field = value
            inner.setMidZoom(
                value.takeIf { it.isFinite() && it > 0f } ?: DEFAULT_MID_SCALE
            )
        }

    open fun getMidZoom(): Float = midZoom

    open fun setMidZoom(midZoom: Float) {
        this.midZoom = midZoom
    }

    @get:JvmName("maxZoomValue")
    @set:JvmName("maxZoomValue")
    var maxZoom: Float = DEFAULT_MAX_SCALE
        set(value) {
            field = value
            syncZoomBounds()
        }

    open fun getMaxZoom(): Float = effectiveZoomBounds().second

    open fun setMaxZoom(maxZoom: Float) {
        this.maxZoom = maxZoom
    }

    /** Normalized bounds actually applied to the inner viewer. */
    private fun effectiveZoomBounds(): Pair<Float, Float> {
        val max = maxZoom.takeIf { it.isFinite() && it > 0f } ?: DEFAULT_MAX_SCALE
        val min = minZoom.takeIf { it.isFinite() && it > 0f }?.coerceAtMost(max)
            ?: minOf(DEFAULT_MIN_SCALE, max)
        return min to max
    }

    /** Applies the legacy zoom limits to the viewer; invalid values fall back to defaults. */
    private fun syncZoomBounds() {
        val (min, max) = effectiveZoomBounds()
        inner.setZoomBounds(min, max)
    }

    open fun isRecycled(): Boolean = isRecycledFlag

    override fun canScrollHorizontally(direction: Int): Boolean =
        inner.canScrollDocumentHorizontally(direction)

    override fun canScrollVertically(direction: Int): Boolean =
        inner.canScrollDocumentVertically(direction)

    /**
     * Matches AndroidPdfViewer's public `computeScroll()` entry point.
     * BilanPDF's fling/snap animations run on the inner RecyclerView and
     * ValueAnimator, so this delegates to the inner view instead of the
     * legacy AnimationManager.
     */
    override fun computeScroll() {
        super.computeScroll()
        if (isInEditMode) return
        inner.computeScroll()
    }

    /**
     * Explicit legacy drawing entry point. Page bitmaps, overlays and
     * [com.github.barteksc.pdfviewer.listener.OnDrawListener] callbacks are
     * drawn by the inner [BilanPdfPageView]; this override preserves the
     * original protected method and the legacy background fill.
     */
    override fun onDraw(canvas: Canvas) {
        if (isInEditMode) return
        if (background == null) {
            canvas.drawColor(if (nightModeFlag) Color.BLACK else Color.WHITE)
        }
        super.onDraw(canvas)
    }

    open fun toRealScale(size: Float): Float = size / getZoom()

    open fun toCurrentScale(size: Float): Float = size * getZoom()

    // ---------------------------------------------------------------- sources

    open fun fromAsset(asset: String): Configurator =
        Configurator(this) { BilanSource.Asset(asset) }

    open fun fromFile(file: File): Configurator =
        Configurator(this) { BilanSource.LocalFile(file) }

    open fun fromUri(uri: Uri): Configurator =
        Configurator(this) { BilanSource.ContentUri(uri) }

    open fun fromBytes(bytes: ByteArray): Configurator =
        Configurator(this) { BilanSource.Bytes(bytes) }

    /** Reads [stream] once on a worker thread, closes it, and opens the bytes. */
    open fun fromStream(stream: InputStream): Configurator =
        Configurator(this) { BilanSource.Bytes(stream.use { it.readBytes() }) }

    /**
     * Additive (non-legacy) entry point: downloads the PDF from [url]
     * on a worker thread (timeouts and a size limit apply; see
     * [BilanSource.RemoteUrl]) and opens it. Legacy AndroidPdfViewer
     * offered no URL loading.
     */
    open fun fromUrl(url: String): Configurator =
        Configurator(this) { BilanSource.RemoteUrl(url) }

    /**
     * Accepts both the built-in legacy sources ([com.github.barteksc.pdfviewer.source.AssetSource],
     * `FileSource`, `UriSource`, `ByteArraySource`, `InputStreamSource`) and custom
     * implementations. Built-ins map directly to BilanPDF sources; custom sources
     * are called with a [com.shockwave.pdfium.PdfiumCore] and their pdfium document
     * is rendered through [LegacyPdfEngine].
     */
    open fun fromSource(source: DocumentSource): Configurator {
        val backed = source as? BilanBackedSource
        return if (backed != null) {
            Configurator(
                this,
                sourceFactory = { context -> backed.toBilanSource(context) }
            )
        } else {
            Configurator(
                this,
                legacySource = source,
                sourceFactory = { BilanSource.Bytes(ByteArray(0)) }
            )
        }
    }

    // ---------------------------------------------------------------- navigation and state

    open fun jumpTo(page: Int, animate: Boolean) {
        if (pageCount <= 0) return
        val target = page.coerceIn(0, pageCount - 1)
        inner.goToPage(target, animate)
    }

    open fun jumpTo(page: Int) {
        jumpTo(page, false)
    }

    open fun setNightMode(nightMode: Boolean) {
        nightModeFlag = nightMode
        inner.setPageNightMode(nightMode)
    }

    open fun setSwipeEnabled(enableSwipe: Boolean) {
        swipeEnabledFlag = enableSwipe
        inner.setSwipeEnabled(enableSwipe)
    }

    open fun enableAnnotationRendering(annotationRendering: Boolean) {
        annotationRenderingFlag = annotationRendering
        inner.setAnnotationRendering(annotationRendering)
    }

    open fun enableAntialiasing(enableAntialiasing: Boolean) {
        antialiasingFlag = enableAntialiasing
        inner.setAntialiasing(enableAntialiasing)
    }

    open fun setPageSnap(pageSnap: Boolean) {
        pageSnapFlag = pageSnap
        syncSnap()
    }

    open fun setPageFling(pageFling: Boolean) {
        pageFlingFlag = pageFling
        syncSnap()
    }

    private fun syncSnap() {
        inner.setPageSnapEnabled(pageSnapFlag)
        inner.setPageFlingEnabled(pageFlingFlag)
    }

    open fun useBestQuality(bestQuality: Boolean) {
        bestQualityFlag = bestQuality
        inner.setBestQuality(bestQuality)
    }

    open fun enableRenderDuringScale(enable: Boolean) {
        renderDuringScaleFlag = enable
        inner.setRenderDuringScaleEnabled(enable)
    }

    open fun zoomTo(zoom: Float) {
        // The legacy view ignored invalid zoom values instead of throwing;
        // preserve that lenient behavior for Java/Kotlin callers.
        if (!zoom.isFinite() || zoom <= 0f) return
        inner.setZoomUnchecked(zoom)
    }

    open fun zoomCenteredTo(zoom: Float, pivot: PointF) {
        val target = zoom.takeIf { it.isFinite() }?.coerceIn(minZoom, maxZoom) ?: minZoom
        inner.setZoomAround(target, pivot.x, pivot.y)
    }

    open fun zoomCenteredRelativeTo(dzoom: Float, pivot: PointF) {
        val relative = dzoom.takeIf { it.isFinite() && it > 0f } ?: 1f
        val target = (getZoom() * relative).coerceIn(minZoom, maxZoom)
        zoomCenteredTo(target, pivot)
    }

    open fun resetZoom() {
        zoomTo(minZoom)
    }

    open fun resetZoomWithAnimation() {
        zoomWithAnimation(minZoom)
    }

    open fun zoomWithAnimation(scale: Float) {
        zoomWithAnimation(width / 2f, height / 2f, scale)
    }

    open fun zoomWithAnimation(centerX: Float, centerY: Float, scale: Float) {
        val target = scale.takeIf { it.isFinite() }?.coerceIn(minZoom, maxZoom) ?: return
        val from = getZoom()
        if (!isAttachedToWindow || width <= 0 || height <= 0) {
            zoomCenteredTo(target, PointF(centerX, centerY))
            loadPages()
            inner.performPageSnap()
            scrollHandle?.hideDelayed()
            return
        }
        zoomAnimator?.cancel()
        zoomAnimator = ValueAnimator.ofFloat(from, target).apply {
            duration = ZOOM_ANIMATION_DURATION
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                zoomCenteredTo(value, PointF(centerX, centerY))
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    loadPages()
                    inner.performPageSnap()
                    scrollHandle?.hideDelayed()
                }

                override fun onAnimationCancel(animation: Animator) {
                    loadPages()
                    scrollHandle?.hideDelayed()
                }
            })
            start()
        }
    }

    open fun fitToWidth(page: Int) {
        val target = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val pageWidth = if (target in 0 until pageCount) {
            inner.pageSizeAt(target, 1f).first
        } else {
            0f
        }
        val viewWidth = width.takeIf { it > 0 }?.toFloat() ?: 0f
        if (pageWidth > 0f && viewWidth > 0f) {
            // AndroidPdfViewer's fitToWidth uses zoomTo() and is not clamped
            // by min/max zoom; use the unchecked path for exact width fit.
            inner.setZoomUnchecked(viewWidth / pageWidth)
        } else {
            inner.setZoom(1f)
        }
        inner.goToPage(target)
    }

    open fun moveTo(offsetX: Float, offsetY: Float) {
        moveTo(offsetX, offsetY, true)
    }

    open fun moveTo(offsetX: Float, offsetY: Float, moveHandle: Boolean) {
        inner.moveDocumentTo(offsetX, offsetY)
        inner.loadPageByOffset()
        if (moveHandle) scrollHandle?.setScroll(getPositionOffset())
    }

    open fun moveRelativeTo(dx: Float, dy: Float) {
        moveTo(currentXOffset + dx, currentYOffset + dy)
    }

    open fun setPositionOffset(progress: Float) {
        setPositionOffset(progress, true)
    }

    open fun setPositionOffset(progress: Float, moveHandle: Boolean) {
        if (pageCount <= 0) return
        val clamped = progress.coerceIn(0f, 1f)
        inner.scrollToProgress(clamped)
        if (moveHandle) scrollHandle?.setScroll(clamped)
    }

    open fun stopFling() {
        inner.stopScroll()
    }

    open fun loadPages() {
        if (isRecycledFlag || pageCount <= 0) return
        inner.adapter?.notifyDataSetChanged()
        inner.requestLayout()
        inner.invalidate()
    }

    /**
     * Legacy rendering callback kept for API compatibility. BilanPDF's
     * RecyclerView-backed viewer renders and caches its own page bitmaps, so
     * this only requests a relayout/redraw of the visible pages.
     */
    open fun onBitmapRendered(part: PagePart) {
        if (isRecycledFlag) return
        inner.requestLayout()
        inner.invalidate()
    }

    open fun performPageSnap() {
        if (pageCount > 0) inner.performPageSnap()
    }

    open fun getPageAtPositionOffset(positionOffset: Float): Int =
        inner.pageAtPositionOffset(positionOffset)

    /** Base page size in view pixels at zoom 1, like AndroidPdfViewer's PdfFile. */
    open fun getPageSize(pageIndex: Int): SizeF {
        if (pageIndex !in 0 until pageCount) return SizeF(0f, 0f)
        val (width, height) = inner.pageSizeAt(pageIndex, 1f)
        return SizeF(width, height)
    }

    open fun documentFitsView(): Boolean = inner.documentFitsView()

    open fun pageFillsScreen(): Boolean = inner.pageFillsScreen()

    // ---------------------------------------------------------------- document data

    /** Legacy document metadata, or null before loading. */
    open fun getDocumentMeta(): PdfDocument.Meta? {
        val meta = ownedDocument?.metadata() ?: return null
        return object : PdfDocument.Meta() {
            override fun getTitle(): String? = meta.title
            override fun getAuthor(): String? = meta.author
            override fun getSubject(): String? = meta.subject
            override fun getKeywords(): String? = meta.keywords
            override fun getCreator(): String? = meta.creator
            override fun getProducer(): String? = meta.producer
            override fun getCreationDate(): String? = meta.creationDate
            override fun getModDate(): String? = meta.modificationDate
        }
    }

    /** Legacy outline as pdfium bookmark objects. */
    open fun getTableOfContents(): List<PdfDocument.Bookmark> =
        ownedDocument?.tableOfContents()?.map { it.toLegacy() } ?: emptyList()

    /**
     * Link rectangles for a displayed page (0-based page index in the loaded
     * page list). Bounds are in PDF points, like pdfium's link rectangles.
     */
    open fun getLinks(page: Int): List<PdfDocument.Link> {
        val doc = ownedDocument ?: return emptyList()
        if (page !in 0 until pageCount) return emptyList()
        val sourcePage = inner.documentPageAt(page)
        val info = runCatching { doc.pageInfo(sourcePage) }.getOrNull() ?: return emptyList()
        return runCatching { doc.links(sourcePage) }.getOrDefault(emptyList()).map { link ->
            PdfDocument.Link(
                RectF(
                    link.left * info.widthPoints,
                    link.top * info.heightPoints,
                    link.right * info.widthPoints,
                    link.bottom * info.heightPoints
                ),
                link.pageIndex,
                link.uri
            )
        }
    }

    private fun PdfBookmark.toLegacy(): PdfDocument.Bookmark =
        object : PdfDocument.Bookmark() {
            override fun getTitle(): String = this@toLegacy.title
            override fun getPageIdx(): Long = this@toLegacy.pageIndex.toLong()
            override fun getChildren(): List<PdfDocument.Bookmark> =
                this@toLegacy.children.map { it.toLegacy() }
            override fun hasChildren(): Boolean = this@toLegacy.children.isNotEmpty()
        }

    /** Display position of a document page, or -1 when it is not in the current pages() subset. */
    internal fun displayPageForDocumentPage(documentPage: Int): Int =
        inner.displayPositionForDocumentPage(documentPage)

    // ---------------------------------------------------------------- lifecycle

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The inner BilanPdfPageView owns its render executors. The legacy
        // "PDF renderer" HandlerThread is therefore intentionally absent.
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // The MATCH_PARENT inner view receives its own size change, and
        // RecyclerView restores the document position for the new viewport.
    }

    override fun onDetachedFromWindow() {
        recycle()
        super.onDetachedFromWindow()
    }

    /**
     * Releases the current document and view and prepares this `PDFView` for a
     * later `load()`. Safe to call more than once.
     */
    open fun recycle() {
        zoomAnimator?.cancel()
        zoomAnimator = null
        loadGeneration++
        errorCallback = null
        pageErrorListener = null
        pageChangeListener = null
        pageScrollListener = null
        loadListener = null
        renderListener = null
        tapListener = null
        longPressListener = null
        drawListener = null
        drawAllListener = null
        linkHandler = null
        if (scrollHandleSetup) {
            scrollHandle?.destroyLayout()
            scrollHandleSetup = false
        }
        scrollHandle = null
        ownedDocument?.let { runCatching { it.close() } }
        ownedDocument = null
        inner.setDocument(null)
        inner.release()
        removeView(inner)
        inner = BilanPdfPageView(context)
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        loader.shutdown()
        isRecycledFlag = true
        renderNotified = false
        // AndroidPdfViewer's recycle() releases document/rendering state but
        // retains view configuration fields. The next Configurator.load()
        // reapplies its own values before showing a new document.
    }

    internal fun load(configurator: Configurator) {
        recycle()
        val generation = loadGeneration
        bindListeners(configurator)
        val sourceFactory = configurator.sourceFactory
        val password = configurator.passwordValue
        val appContext = context.applicationContext
        try {
            val executor = if (loader.isShutdown) {
                Executors.newSingleThreadExecutor().also { loader = it }
            } else {
                loader
            }
            executor.execute {
                if (generation != loadGeneration) return@execute
                val opened = try {
                    val legacySource = configurator.legacySource
                    if (legacySource != null) {
                        BilanPDF.open(
                            LegacyPdfEngine(appContext, legacySource),
                            BilanSource.Bytes(ByteArray(0)),
                            password
                        )
                    } else {
                        val source = sourceFactory(appContext)
                        BilanPDF.open(engine, source, password)
                    }
                } catch (t: Throwable) {
                    mainHandler.post {
                        if (generation == loadGeneration) {
                            deliverLoadError(t)
                        }
                    }
                    return@execute
                }
                // Link extraction opens/queries every page through JNI. Do it
                // on the loader thread so very large documents (e.g. 1,500+
                // pages) do not block the main thread before loadComplete.
                val documentLinks = ArrayList<List<PdfLink>>(opened.pageCount)
                for (pageIndex in 0 until opened.pageCount) {
                    if (generation != loadGeneration) break
                    documentLinks += runCatching { opened.links(pageIndex) }
                        .getOrDefault(emptyList())
                }
                mainHandler.post {
                    if (generation != loadGeneration) {
                        runCatching { opened.close() }
                    } else {
                        applyLoaded(configurator, opened, documentLinks)
                    }
                }
            }
        } catch (t: RejectedExecutionException) {
            mainHandler.post {
                if (generation == loadGeneration) deliverLoadError(t)
            }
        }
    }

    private fun bindListeners(configurator: Configurator) {
        errorCallback = configurator.errorCallback
        pageErrorListener = configurator.pageErrorListener
        pageChangeListener = configurator.pageChangeListener
        pageScrollListener = configurator.pageScrollListener
        loadListener = configurator.loadListener
        renderListener = configurator.renderListener
        tapListener = configurator.tapListener
        longPressListener = configurator.longPressListener
        drawListener = configurator.drawListener
        drawAllListener = configurator.drawAllListener
        linkHandler = configurator.linkHandlerRef ?: DefaultLinkHandler(this)
    }

    private fun deliverLoadError(error: Throwable) {
        val callback = errorCallback
        if (callback != null) {
            callback(error)
        } else {
            pageErrorListener?.onPageError(-1, error)
        }
    }

    private fun applyLoaded(
        configurator: Configurator,
        opened: BilanPdfDocument,
        documentLinks: List<List<PdfLink>>
    ) {
        ownedDocument = opened
        isRecycledFlag = false
        renderNotified = false

        inner.setDisplayMode(
            if (configurator.swipeHorizontalEnabled) PageDisplayMode.HORIZONTAL else PageDisplayMode.VERTICAL
        )
        swipeEnabledFlag = configurator.swipeEnabled
        inner.setSwipeEnabled(swipeEnabledFlag)
        inner.setDoubleTapEnabled(configurator.doubleTapEnabled)
        annotationRenderingFlag = configurator.annotationRendering
        inner.setAnnotationRendering(annotationRenderingFlag)
        nightModeFlag = configurator.nightModeEnabled
        inner.setPageNightMode(nightModeFlag)
        inner.setLongPressEnabled(configurator.longPressEnabled)
        antialiasingFlag = configurator.antialiasing
        inner.setAntialiasing(antialiasingFlag)
        spacingPxValue = Util.getDP(context, configurator.spacingDp)
        inner.setPageSpacing(spacingPxValue)
        inner.setTileSize(Constants.PART_SIZE.roundToInt().coerceIn(64, 2048))
        autoSpacingFlag = configurator.autoSpacingEnabled
        inner.setAutoSpacing(autoSpacingFlag)
        fitPolicyValue = configurator.fitPolicy
        inner.setFitMode(toPageFitMode(fitPolicyValue))
        fitEachPageFlag = configurator.fitEachPageEnabled
        inner.setFitEachPage(fitEachPageFlag)
        pageSnapFlag = configurator.pageSnapEnabled
        pageFlingFlag = configurator.pageFlingEnabled
        syncSnap()
        rtlOverride = configurator.rtlEnabled
        inner.setRtlEnabled(rtlOverride ?: (layoutDirection == LAYOUT_DIRECTION_RTL))
        inner.setBestQuality(bestQualityFlag)
        inner.setRenderDuringScaleEnabled(renderDuringScaleFlag)
        inner.setMidZoom(
            midZoom.takeIf { it.isFinite() && it > 0f } ?: DEFAULT_MID_SCALE
        )
        syncZoomBounds()
        inner.setZoom(1f)

        inner.onPageRendered = { page ->
            if (scrollHandleSetup) scrollHandle?.setPageNum(page + 1)
            pageChangeListener?.onPageChanged(page, inner.pageCount)
        }
        inner.onPageReady = { _ ->
            if (!renderNotified) {
                renderNotified = true
                renderListener?.onInitiallyRendered(inner.pageCount)
            }
        }
        inner.onError = { error -> errorCallback?.invoke(error) }
        inner.onPageError = { page, error ->
            val listener = pageErrorListener
            if (listener != null) {
                listener.onPageError(page, error)
            } else {
                errorCallback?.invoke(error)
            }
        }
        inner.onPageScrolled = { page, offset ->
            if (scrollHandleSetup &&
                inner.scrollState != RecyclerView.SCROLL_STATE_IDLE
            ) {
                scrollHandle?.setScroll(offset)
                scrollHandle?.setPageNum(page + 1)
            }
            pageScrollListener?.onPageScrolled(page, offset)
        }
        inner.onTap = { event -> tapListener?.onTap(event) ?: false }
        inner.onLongPress = { event -> longPressListener?.onLongPress(event) }
        if (drawListener != null || drawAllListener != null) {
            inner.onDrawPage = { canvas, pageWidth, pageHeight, page ->
                drawAllListener?.onLayerDrawn(canvas, pageWidth, pageHeight, page)
                if (page == inner.currentPage) {
                    drawListener?.onLayerDrawn(canvas, pageWidth, pageHeight, page)
                }
            }
        }
        inner.onLinkTap = { tap -> dispatchLegacyLinkTap(tap) }

        inner.setDocument(opened)
        configurator.pageNumbers?.let { pages ->
            inner.setPageOrder(pages.toList())
        }
        // Link parsing already happened on the loader thread; only the
        // display-position mapping and view updates stay on the main thread.
        for (position in 0 until inner.pageCount) {
            val sourcePage = inner.documentPageAt(position)
            val pageLinks = documentLinks.getOrNull(sourcePage).orEmpty()
            if (pageLinks.isNotEmpty()) inner.setLinks(position, pageLinks)
        }

        scrollHandle = configurator.scrollHandleRef
        scrollHandle?.let { handle ->
            handle.setupLayout(this)
            scrollHandleSetup = true
            handle.setPageNum(1)
        }

        // Fire onLoadComplete only after all page sizes are known, so the
        // listener sees the final largest-page layout rather than placeholder
        // per-page geometry (matches AndroidPdfViewer's load order).
        inner.awaitPageMetrics {
            if (ownedDocument === opened && !isRecycledFlag) {
                loadListener?.loadComplete(inner.pageCount)
                inner.goToPage(configurator.defaultPageNumber)
            }
        }
    }

    private fun dispatchLegacyLinkTap(tap: PageLinkTap) {
        val doc = ownedDocument ?: return
        val sourcePage = inner.documentPageAt(tap.displayPage)
        val info = runCatching { doc.pageInfo(sourcePage) }.getOrNull() ?: return
        val legacyLink = PdfDocument.Link(
            RectF(
                tap.link.left * info.widthPoints,
                tap.link.top * info.heightPoints,
                tap.link.right * info.widthPoints,
                tap.link.bottom * info.heightPoints
            ),
            tap.link.pageIndex,
            tap.link.uri
        )
        // AndroidPdfViewer's LinkTapEvent carries document-space coordinates:
        // -currentOffset + tap, and the mapped link rect in the same space.
        val (originX, originY) = inner.pageOriginInDocument(tap.displayPage)
        val localX = tap.tapX - tap.pageLeft
        val localY = tap.tapY - tap.pageTop
        val mappedLeft = originX + (tap.linkLeft - tap.pageLeft)
        val mappedTop = originY + (tap.linkTop - tap.pageTop)
        val mappedRight = originX + (tap.linkRight - tap.pageLeft)
        val mappedBottom = originY + (tap.linkBottom - tap.pageTop)
        val event = LinkTapEvent(
            tap.tapX,
            tap.tapY,
            originX + localX,
            originY + localY,
            RectF(mappedLeft, mappedTop, mappedRight, mappedBottom),
            legacyLink
        )
        linkHandler?.handleLinkEvent(event)
    }

    /** Legacy scale constants, as public static fields on `PDFView`. */
    companion object {
        const val DEFAULT_MIN_SCALE = 1.0f
        const val DEFAULT_MID_SCALE = 1.75f
        const val DEFAULT_MAX_SCALE = 3.0f
        const val PLACEHOLDER_ASPECT = 1.414f
        private const val ZOOM_ANIMATION_DURATION = 400L

        fun toPageFitMode(policy: FitPolicy): PageFitMode = when (policy) {
            FitPolicy.WIDTH -> PageFitMode.WIDTH
            FitPolicy.HEIGHT -> PageFitMode.HEIGHT
            FitPolicy.BOTH -> PageFitMode.BOTH
        }
    }

    /**
     * Legacy builder returned by `fromAsset`, `fromFile`, `fromUri`, `fromBytes`,
     * `fromStream` and `fromSource`.
     */
    open class Configurator internal constructor(
        private val view: PDFView,
        internal val legacySource: DocumentSource? = null,
        internal val sourceFactory: (Context) -> BilanSource
    ) {
        internal var pageNumbers: IntArray? = null
        internal var swipeEnabled = true
        internal var doubleTapEnabled = true
        internal var annotationRendering = false
        internal var swipeHorizontalEnabled = false
        internal var defaultPageNumber = 0
        internal var passwordValue: String? = null
        internal var nightModeEnabled = false
        internal var antialiasing = true
        internal var spacingDp = 0
        internal var autoSpacingEnabled = false
        internal var fitPolicy = FitPolicy.WIDTH
        internal var fitEachPageEnabled = false
        internal var pageSnapEnabled = false
        internal var pageFlingEnabled = false
        internal var rtlEnabled: Boolean? = null
        internal var longPressEnabled = true
        internal var scrollHandleRef: ScrollHandle? = null
        internal var linkHandlerRef: LinkHandler? = null
        internal var loadListener: OnLoadCompleteListener? = null
        internal var errorCallback: ((Throwable) -> Unit)? = null
        internal var pageErrorListener: OnPageErrorListener? = null
        internal var pageChangeListener: OnPageChangeListener? = null
        internal var pageScrollListener: OnPageScrollListener? = null
        internal var renderListener: OnRenderListener? = null
        internal var tapListener: OnTapListener? = null
        internal var longPressListener: OnLongPressListener? = null
        internal var drawListener: OnDrawListener? = null
        internal var drawAllListener: OnDrawListener? = null

        /** Legacy subset/order of document pages. Invalid indices are ignored. */
        open fun pages(vararg pageNumbers: Int) = apply {
            this.pageNumbers = pageNumbers.copyOf()
        }

        open fun enableSwipe(enableSwipe: Boolean) = apply { swipeEnabled = enableSwipe }

        open fun enableDoubletap(enableDoubletap: Boolean) =
            apply { doubleTapEnabled = enableDoubletap }

        open fun enableAnnotationRendering(annotationRendering: Boolean) =
            apply { this.annotationRendering = annotationRendering }

        open fun onDraw(onDrawListener: OnDrawListener?) = apply { drawListener = onDrawListener }

        open fun onDrawAll(onDrawAllListener: OnDrawListener?) =
            apply { drawAllListener = onDrawAllListener }

        open fun onLoad(onLoadCompleteListener: OnLoadCompleteListener?) =
            apply { loadListener = onLoadCompleteListener }

        open fun onPageScroll(onPageScrollListener: OnPageScrollListener?) =
            apply { pageScrollListener = onPageScrollListener }

        open fun onError(onErrorListener: OnErrorListener?) = apply {
            errorCallback = onErrorListener?.let { listener -> { error -> listener.onError(error) } }
        }

        /** Kotlin function overload kept from 0.2.0; hidden from Java so Java lambdas target [OnErrorListener]. */
        @JvmSynthetic
        open fun onError(block: (Throwable) -> Unit) = apply {
            errorCallback = block
        }

        open fun onPageError(onPageErrorListener: OnPageErrorListener?) =
            apply { pageErrorListener = onPageErrorListener }

        open fun onPageChange(onPageChangeListener: OnPageChangeListener?) =
            apply { pageChangeListener = onPageChangeListener }

        open fun onRender(onRenderListener: OnRenderListener?) =
            apply { renderListener = onRenderListener }

        open fun onTap(onTapListener: OnTapListener?) = apply { tapListener = onTapListener }

        open fun onLongPress(onLongPressListener: OnLongPressListener?) =
            apply { longPressListener = onLongPressListener }

        open fun linkHandler(linkHandler: LinkHandler?) = apply { linkHandlerRef = linkHandler }

        open fun defaultPage(defaultPage: Int) = apply { defaultPageNumber = defaultPage }

        open fun swipeHorizontal(swipeHorizontal: Boolean) =
            apply { swipeHorizontalEnabled = swipeHorizontal }

        open fun password(password: String?) = apply { passwordValue = password }

        open fun scrollHandle(scrollHandle: ScrollHandle?) = apply { scrollHandleRef = scrollHandle }

        open fun enableAntialiasing(antialiasing: Boolean) = apply { this.antialiasing = antialiasing }

        /** Spacing between pages in dp (as in AndroidPdfViewer). */
        open fun spacing(spacing: Int) = apply { this.spacingDp = spacing }

        open fun autoSpacing(autoSpacing: Boolean) = apply { autoSpacingEnabled = autoSpacing }

        open fun pageFitPolicy(pageFitPolicy: FitPolicy?) =
            apply { if (pageFitPolicy != null) fitPolicy = pageFitPolicy }

        open fun fitEachPage(fitEachPage: Boolean) = apply { fitEachPageEnabled = fitEachPage }

        open fun pageSnap(pageSnap: Boolean) = apply { pageSnapEnabled = pageSnap }

        open fun pageFling(pageFling: Boolean) = apply { pageFlingEnabled = pageFling }

        /** Extension (not in legacy AndroidPdfViewer): reverse horizontal pages for RTL. */
        open fun rtl(rtl: Boolean) = apply { rtlEnabled = rtl }

        open fun nightMode(nightMode: Boolean) = apply { nightModeEnabled = nightMode }

        open fun disableLongpress() = apply { this.longPressEnabled = false }

        open fun load() {
            view.load(this)
        }
    }
}

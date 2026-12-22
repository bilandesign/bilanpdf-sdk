package com.github.barteksc.pdfviewer

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.widget.FrameLayout
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.engine.PdfBookmark
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.bilandesgin.bilanpdf.viewer.BilanPdfPageView
import com.bilandesgin.bilanpdf.viewer.PageDisplayMode
import com.github.barteksc.pdfviewer.listener.OnLoadCompleteListener
import com.github.barteksc.pdfviewer.listener.OnPageChangeListener
import com.shockwave.pdfium.PdfDocument
import java.io.File
import java.util.concurrent.Executors

/**
 * Drop-in replacement for AndroidPdfViewer's `PDFView`, backed by BilanPDF.
 *
 * The legacy API (`fromAsset(...).load()`, `jumpTo`, `getCurrentPage`,
 * `getTableOfContents`, `recycle`, ...) is preserved so existing apps only
 * change their Gradle dependency. Remove the original AndroidPdfViewer
 * dependency: both define the `com.github.barteksc.pdfviewer` package.
 */
class PDFView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    internal val engine = PdfiumEngine(context)
    internal val inner = BilanPdfPageView(context)
    private val loader = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Document opened by this view (closed by [recycle]). Main thread only. */
    internal var ownedDocument: BilanPdfDocument? = null

    internal var errorListener: ((Throwable) -> Unit)? = null

    init {
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** Zero-based current page, as in the legacy API. */
    val currentPage: Int
        get() = inner.currentPage

    val pageCount: Int
        get() = inner.pageCount

    fun fromAsset(asset: String): Configurator =
        Configurator(this, DocumentSource.Asset(asset))

    fun fromFile(file: File): Configurator =
        Configurator(this, DocumentSource.LocalFile(file))

    fun fromUri(uri: Uri): Configurator =
        Configurator(this, DocumentSource.ContentUri(uri))

    fun fromBytes(bytes: ByteArray): Configurator =
        Configurator(this, DocumentSource.Bytes(bytes))

    /** Legacy API: jumps to a zero-based page. Animation is not supported. */
    @Suppress("UNUSED_PARAMETER")
    fun jumpTo(page: Int, animate: Boolean) {
        inner.goToPage(page)
    }

    /** Legacy document metadata, or null before loading. */
    fun getDocumentMeta(): PdfDocument.Meta? {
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
    fun getTableOfContents(): List<PdfDocument.Bookmark> =
        ownedDocument?.tableOfContents()?.map { it.toLegacy() } ?: emptyList()

    /** Legacy API: releases the view and closes the document. */
    fun recycle() {
        inner.setDocument(null)
        ownedDocument?.close()
        ownedDocument = null
        loader.shutdown()
        inner.release()
    }

    internal fun loadAsync(configurator: Configurator) {
        loader.execute {
            try {
                val opened = BilanPDF.open(engine, configurator.source)
                mainHandler.post {
                    ownedDocument?.close()
                    ownedDocument = opened
                    inner.onPageRendered = { page ->
                        configurator.pageListener?.onPageChanged(page, opened.pageCount)
                    }
                    inner.onError = { error -> errorListener?.invoke(error) }
                    inner.setDocument(opened)
                    inner.goToPage(configurator.defaultPage)
                    configurator.nightMode?.let { inner.setPageNightMode(it) }
                    configurator.loadListener?.loadComplete(opened.pageCount)
                }
            } catch (t: Throwable) {
                mainHandler.post { errorListener?.invoke(t) }
            }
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

    /**
     * Legacy builder returned by `fromAsset`/`fromFile`/`fromUri`. Options that
     * have no BilanPDF equivalent are accepted and ignored.
     */
    class Configurator internal constructor(
        private val view: PDFView,
        internal val source: DocumentSource
    ) {
        internal var defaultPage = 0
        internal var nightMode: Boolean? = null
        internal var pageListener: OnPageChangeListener? = null
        internal var loadListener: OnLoadCompleteListener? = null

        fun defaultPage(page: Int) = apply { defaultPage = page }

        fun nightMode(enabled: Boolean) = apply { nightMode = enabled }

        fun onPageChange(listener: OnPageChangeListener) = apply { pageListener = listener }

        fun onLoad(listener: OnLoadCompleteListener) = apply { loadListener = listener }

        fun onError(listener: (Throwable) -> Unit) = apply { view.errorListener = listener }

        fun enableAnnotationRendering(enabled: Boolean) = apply { }

        fun enableSwipe(enabled: Boolean) = apply { }

        fun swipeHorizontal(enabled: Boolean) = apply {
            view.inner.setDisplayMode(
                if (enabled) PageDisplayMode.HORIZONTAL else PageDisplayMode.VERTICAL
            )
        }

        fun enableDoubletap(enabled: Boolean) = apply { }

        fun enableAntialiasing(enabled: Boolean) = apply { }

        fun autoSpacing(enabled: Boolean) = apply { }

        fun fitEachPage(enabled: Boolean) = apply { }

        fun pageSnap(enabled: Boolean) = apply { view.inner.setSnapEnabled(enabled) }

        fun pageFling(enabled: Boolean) = apply { }

        fun spacing(dp: Int) = apply { }

        fun load() {
            view.loadAsync(this)
        }
    }
}

package com.bilandesgin.bilanpdf.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.engine.PdfLink
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.bilandesgin.bilanpdf.viewer.BilanPdfPageView
import com.bilandesgin.bilanpdf.viewer.PageAnnotationMark
import com.bilandesgin.bilanpdf.viewer.PageDisplayMode
import com.bilandesgin.bilanpdf.viewer.PageFitMode
import com.bilandesgin.bilanpdf.viewer.PageTextRun
import com.bilandesgin.bilanpdf.viewer.SelectionMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Imperative controller for [BilanPdfViewer].
 *
 * Reads [currentPage] and [pageCount] from Compose snapshots, and forwards the
 * other actions to the underlying [BilanPdfPageView]. Calls must be made on the
 * main thread; before the view is attached they are ignored.
 */
@Stable
class BilanPdfViewerState {

    internal var view: BilanPdfPageView? = null
        private set

    /** Page currently at the center of the viewport (zero-based). */
    var currentPage by mutableIntStateOf(0)
        private set

    /** Number of pages in the attached document. */
    var pageCount by mutableIntStateOf(0)
        private set

    val isAttached: Boolean get() = view != null

    internal fun attach(target: BilanPdfPageView) {
        view = target
        pageCount = target.pageCount
        currentPage = target.currentPage
    }

    internal fun detach(target: BilanPdfPageView) {
        if (view === target) {
            view = null
            pageCount = 0
        }
    }

    internal fun onPageRendered(index: Int) {
        currentPage = index
    }

    fun goToPage(page: Int) {
        val target = view ?: return
        target.goToPage(page)
        currentPage = page.coerceIn(0, (target.pageCount - 1).coerceAtLeast(0))
    }

    fun setZoom(zoom: Float) {
        view?.setZoom(zoom)
    }

    fun setDisplayMode(mode: PageDisplayMode) {
        view?.setDisplayMode(mode)
    }

    fun setFitMode(mode: PageFitMode) {
        view?.setFitMode(mode)
    }

    fun setDoublePage(enabled: Boolean) {
        view?.setDoublePage(enabled)
    }

    fun setSnapEnabled(enabled: Boolean) {
        view?.setSnapEnabled(enabled)
    }

    fun setPageNightMode(enabled: Boolean) {
        view?.setPageNightMode(enabled)
    }

    fun setRotation(degrees: Int) {
        view?.setRotation(degrees)
    }

    fun setMarkerColor(color: Int) {
        view?.markerColor = color
    }

    fun undoLastHighlight(): Boolean = view?.undoLastHighlight() ?: false

    fun canUndoHighlight(): Boolean = view?.canUndoHighlight() ?: false

    fun setSelectionMode(enabled: Boolean) {
        view?.setSelectionMode(enabled)
    }

    fun setAnnotations(marks: Map<Int, List<PageAnnotationMark>>) {
        view?.setAnnotations(marks)
    }

    fun setLinks(page: Int, links: List<PdfLink>) {
        view?.setLinks(page, links)
    }

    fun setTextRuns(page: Int, runs: List<PageTextRun>) {
        view?.setTextRuns(page, runs)
    }
}

/** Remembers a [BilanPdfViewerState] across recompositions. */
@Composable
fun rememberBilanPdfViewerState(): BilanPdfViewerState = remember { BilanPdfViewerState() }

/**
 * Opens [source] on the IO dispatcher and closes it when the composition ends.
 *
 * The document is owned by this helper until disposal; the viewer composed
 * after it is released first (Compose disposes effects in reverse order), so
 * the document stays valid while the view lives. Errors are reported through
 * [onError] and result in a null document.
 */
@Composable
fun rememberBilanPdfDocument(
    engine: PdfEngine,
    source: DocumentSource,
    password: String? = null,
    onError: (Throwable) -> Unit = {}
): BilanPdfDocument? {
    val currentOnError by rememberUpdatedState(onError)
    val holder = remember { DocumentHolder() }
    val documentState = remember { mutableStateOf<BilanPdfDocument?>(null) }

    LaunchedEffect(engine, source, password) {
        val generation = ++holder.generation
        val opened = withContext(Dispatchers.IO + NonCancellable) {
            try {
                BilanPDF.open(engine, source, password)
            } catch (t: Throwable) {
                currentOnError(t)
                null
            }
        }
        if (generation != holder.generation) {
            opened?.close()
            return@LaunchedEffect
        }
        val previous = holder.document
        holder.document = opened
        documentState.value = opened
        previous?.close()
    }

    DisposableEffect(Unit) {
        onDispose {
            holder.generation++
            val current = holder.document
            holder.document = null
            documentState.value = null
            current?.close()
        }
    }

    return documentState.value
}

private class DocumentHolder {
    var document: BilanPdfDocument? = null
    var generation: Int = 0
}

/**
 * Compose wrapper around [BilanPdfPageView].
 *
 * The caller owns [document] and must close it. The view is released when the
 * composable leaves the composition.
 *
 * @param page zero-based page to display.
 * @param zoom display scale (0.5x..4x).
 * @param state optional controller for navigation and display settings.
 */
@Composable
fun BilanPdfViewer(
    document: BilanPdfDocument?,
    modifier: Modifier = Modifier,
    page: Int = 0,
    zoom: Float = 1f,
    displayMode: PageDisplayMode = PageDisplayMode.VERTICAL,
    fitMode: PageFitMode = PageFitMode.WIDTH,
    doublePage: Boolean = false,
    snapEnabled: Boolean = false,
    nightMode: Boolean = false,
    rotation: Int = 0,
    selectionMode: SelectionMode = SelectionMode.OFF,
    markerColor: Int = 0xFFFFEB3B.toInt(),
    annotations: Map<Int, List<PageAnnotationMark>> = emptyMap(),
    links: Map<Int, List<PdfLink>> = emptyMap(),
    textRuns: Map<Int, List<PageTextRun>> = emptyMap(),
    state: BilanPdfViewerState = rememberBilanPdfViewerState(),
    onPageRendered: (pageIndex: Int) -> Unit = {},
    onError: (Throwable) -> Unit = {},
    onLinkTapped: (pageIndex: Int, link: PdfLink) -> Unit = { _, _ -> },
    onTextSelected: (pageIndex: Int, runs: List<PageTextRun>) -> Unit = { _, _ -> },
    onHighlightAdded: (pageIndex: Int, mark: PageAnnotationMark) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val view = remember { BilanPdfPageView(context) }
    val currentOnPageRendered by rememberUpdatedState(onPageRendered)
    val currentOnError by rememberUpdatedState(onError)
    val currentOnLinkTapped by rememberUpdatedState(onLinkTapped)
    val currentOnTextSelected by rememberUpdatedState(onTextSelected)
    val currentOnHighlightAdded by rememberUpdatedState(onHighlightAdded)
    val currentState by rememberUpdatedState(state)
    val viewState = remember { ViewerState() }

    AndroidView(
        factory = { view },
        modifier = modifier,
        update = { pdfView ->
            pdfView.onPageRendered = { index ->
                currentState.onPageRendered(index)
                currentOnPageRendered(index)
            }
            pdfView.onError = { error -> currentOnError(error) }
            pdfView.onLinkTapped = { index, link -> currentOnLinkTapped(index, link) }
            pdfView.onTextSelected = { index, runs -> currentOnTextSelected(index, runs) }
            pdfView.onHighlightAdded = { index, mark -> currentOnHighlightAdded(index, mark) }

            if (viewState.document !== document) {
                viewState.document = document
                // -1 forces goToPage(0) below, so the initial page is reported
                // even when the requested page is 0 and no scroll happens.
                viewState.page = -1
                viewState.zoom = -1f
                pdfView.setDocument(document)
                // Attach after setDocument so pageCount reflects the document.
                currentState.attach(pdfView)
            }

            if (viewState.zoom != zoom) {
                viewState.zoom = zoom
                pdfView.setZoom(zoom)
            }

            if (viewState.page != page) {
                viewState.page = page
                pdfView.goToPage(page)
            }

            if (viewState.displayMode != displayMode) {
                viewState.displayMode = displayMode
                pdfView.setDisplayMode(displayMode)
            }

            if (viewState.fitMode != fitMode) {
                viewState.fitMode = fitMode
                pdfView.setFitMode(fitMode)
            }

            if (viewState.doublePage != doublePage) {
                viewState.doublePage = doublePage
                pdfView.setDoublePage(doublePage)
            }

            if (viewState.snapEnabled != snapEnabled) {
                viewState.snapEnabled = snapEnabled
                pdfView.setSnapEnabled(snapEnabled)
            }

            if (viewState.nightMode != nightMode) {
                viewState.nightMode = nightMode
                pdfView.setPageNightMode(nightMode)
            }

            if (viewState.rotation != rotation) {
                viewState.rotation = rotation
                pdfView.setRotation(rotation)
            }

            if (viewState.selectionMode != selectionMode) {
                viewState.selectionMode = selectionMode
                pdfView.setSelectionMode(selectionMode)
            }

            if (viewState.markerColor != markerColor) {
                viewState.markerColor = markerColor
                pdfView.markerColor = markerColor
            }

            // Collections are compared by identity: callers should remember
            // them (stable instances) to avoid re-applying on every frame.
            if (viewState.annotations !== annotations) {
                viewState.annotations = annotations
                pdfView.setAnnotations(annotations)
            }

            if (viewState.links !== links) {
                viewState.links = links
                links.forEach { (page, value) -> pdfView.setLinks(page, value) }
            }

            if (viewState.textRuns !== textRuns) {
                viewState.textRuns = textRuns
                textRuns.forEach { (page, value) -> pdfView.setTextRuns(page, value) }
            }
        }
    )

    DisposableEffect(Unit) {
        onDispose {
            state.detach(view)
            view.release()
        }
    }
}

private class ViewerState {
    var document: BilanPdfDocument? = null
    var page: Int = -1
    var zoom: Float = -1f
    var displayMode: PageDisplayMode? = null
    var fitMode: PageFitMode? = null
    var doublePage: Boolean? = null
    var snapEnabled: Boolean? = null
    var nightMode: Boolean? = null
    var rotation: Int = -1
    var selectionMode: SelectionMode? = null
    var markerColor: Int? = null
    var annotations: Map<Int, List<PageAnnotationMark>>? = null
    var links: Map<Int, List<PdfLink>>? = null
    var textRuns: Map<Int, List<PageTextRun>>? = null
}

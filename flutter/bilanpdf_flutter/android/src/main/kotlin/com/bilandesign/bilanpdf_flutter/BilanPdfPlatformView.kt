package com.bilandesign.bilanpdf_flutter

import android.content.Context
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import com.bilandesign.bilanpdf.BilanPDF
import com.bilandesign.bilanpdf.BilanPdfDocument
import com.bilandesign.bilanpdf.engine.PdfBookmark
import com.bilandesign.bilanpdf.annotations.AnnotationExporter
import com.bilandesign.bilanpdf.annotations.AnnotationImporter
import com.bilandesign.bilanpdf.annotations.PdfAnnotation
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesign.bilanpdf.export.DocumentExporter
import com.bilandesign.bilanpdf.ocr.OcrPdfWriter
import com.bilandesign.bilanpdf.ocr.TesseractOcrEngine
import com.bilandesign.bilanpdf.search.ExtractedText
import com.bilandesign.bilanpdf.search.PdfBoxTextExtractor
import com.bilandesign.bilanpdf.search.PdfBoxTextPositionExtractor
import com.bilandesign.bilanpdf.search.SearchSnippet
import com.bilandesign.bilanpdf.search.TextNormalizer
import com.bilandesign.bilanpdf.signatures.PdfSignatureOptions
import com.bilandesign.bilanpdf.signatures.PdfSigner
import com.bilandesign.bilanpdf.signatures.SignerCredentials
import com.bilandesign.bilanpdf.source.DocumentSource
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.bilandesign.bilanpdf.tools.PdfTools
import com.bilandesign.bilanpdf.tools.PdfFormDataFormat
import com.bilandesign.bilanpdf.tools.RedactionMode
import com.bilandesign.bilanpdf.tools.PdfCropMargins
import com.bilandesign.bilanpdf.tools.PdfImageFormat
import com.bilandesign.bilanpdf.tools.PdfTextWidget
import com.bilandesign.bilanpdf.tools.PdfCheckBoxWidget
import com.bilandesign.bilanpdf.tools.PdfChoiceWidget
import com.bilandesign.bilanpdf.tools.PdfRadioGroupWidget
import com.bilandesign.bilanpdf.tools.PdfStampPlacement
import com.bilandesign.bilanpdf.viewer.BilanPdfPageView
import com.bilandesign.bilanpdf.viewer.PageAnnotationMark
import com.bilandesign.bilanpdf.viewer.PageDisplayMode
import com.bilandesign.bilanpdf.viewer.PageFitMode
import com.bilandesign.bilanpdf.viewer.PageTextRun
import com.bilandesign.bilanpdf.viewer.SelectionMode
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.platform.PlatformView
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * One embedded [BilanPdfPageView].
 *
 * Opening and closing run on a worker; all view calls are posted to the main
 * thread. The document is closed before the view is disposed.
 */
class BilanPdfPlatformView(
    context: Context,
    private val viewId: Int,
    initialUri: String?,
    initialAsset: String?,
    initialPage: Int,
    private val engine: PdfiumEngine,
    private val onSelection: (Map<String, Any?>) -> Unit,
    private val onLink: (Map<String, Any?>) -> Unit,
    private val onPage: (Map<String, Any?>) -> Unit,
    private val onDisposed: () -> Unit = {}
) : PlatformView {

    private val view = BilanPdfPageView(context)
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val textExtractor by lazy { PdfBoxTextPositionExtractor(appContext) }
    private val searchTextExtractor by lazy { PdfBoxTextExtractor(appContext) }
    private val pdfTools by lazy { PdfTools(appContext) }

    private var cachedText: ExtractedText? = null
    private var tesseract: TesseractOcrEngine? = null

    private val textLayers = mutableMapOf<Int, List<PageTextRun>>()
    private val annotationMarks = mutableMapOf<Int, MutableList<PageAnnotationMark>>()
    private val linkCache = mutableMapOf<Int, List<PdfLink>>()
    private val linkLoading = mutableSetOf<Int>()

    @Volatile
    private var document: BilanPdfDocument? = null
    private val documentLock = Any()

    @Volatile
    private var disposed = false

    private var sourceUri: Uri? = null

    init {
        view.onTextSelected = { page, runs ->
            onSelection(
                mapOf(
                    "viewId" to viewId,
                    "page" to page,
                    "runs" to runs.map {
                        mapOf("text" to it.text, "rect" to it.rect.toMap())
                    }
                )
            )
        }

        view.onPageRendered = { page ->
            ensureLinks(page)
            onPage(mapOf("viewId" to viewId, "page" to page))
        }

        view.onLinkTapped = { _, link ->
            Log.d(TAG, "link tapped page=${link.pageIndex} uri=${link.uri}")
            val page = link.pageIndex
            if (page != null) {
                handler.post { view.goToPage(page) }
            } else {
                link.uri?.let { uri ->
                    onLink(mapOf("viewId" to viewId, "uri" to uri))
                }
            }
        }

        if (initialUri != null || initialAsset != null) {
            open(initialUri, initialAsset, initialPage, result = null)
        }
    }

    override fun getView(): View = view

    fun open(uri: String?, asset: String?, page: Int, result: MethodChannel.Result?) {
        executor.execute {
            try {
                val openedUri: Uri
                val source: DocumentSource

                when {
                    asset != null -> {
                        // Stable per-asset file in filesDir (not cacheDir):
                        // the OS may delete cached files while the document is
                        // still open, which breaks later text extraction.
                        val file = File(
                            appContext.filesDir,
                            "bilanpdf-flutter-${asset.hashCode()}.pdf"
                        )
                        // Always refresh: the bundled asset can change between
                        // app updates while the file in filesDir survives.
                        appContext.assets.open("flutter_assets/$asset").use { input ->
                            file.outputStream().use { output -> input.copyTo(output) }
                        }
                        openedUri = Uri.fromFile(file)
                        source = DocumentSource.LocalFile(file)
                    }
                    uri != null -> {
                        val parsed = Uri.parse(uri)
                        if (parsed.scheme == null) {
                            val file = File(uri)
                            openedUri = Uri.fromFile(file)
                            source = DocumentSource.LocalFile(file)
                        } else {
                            openedUri = parsed
                            source = DocumentSource.ContentUri(parsed)
                        }
                    }
                    else -> error("uri or asset is required")
                }

                val opened = BilanPDF.open(engine, source)
                val previous = synchronized(documentLock) {
                    if (disposed) {
                        opened.close()
                        result?.error("disposed", "View was disposed", null)
                        return@execute
                    }
                    val old = document
                    document = opened
                    old
                }
                sourceUri = openedUri
                textLayers.clear()
                annotationMarks.clear()
                linkCache.clear()
                linkLoading.clear()
                cachedText = null
                previous?.close()

                handler.post {
                    if (disposed) {
                        result?.error("disposed", "View was disposed", null)
                        return@post
                    }
                    view.setSelectionMode(false)
                    view.setAnnotations(emptyMap())
                    view.setDocument(opened)
                    view.goToPage(page)
                    result?.success(null)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to open $uri / $asset", t)
                handler.post { result?.error("open_failed", t.message, null) }
            }
        }
    }

    fun goToPage(page: Int) = onMain { view.goToPage(page) }

    private fun ensureLinks(page: Int) {
        if (linkCache.containsKey(page) || !linkLoading.add(page)) return

        executor.execute {
            try {
                val links = document?.links(page) ?: emptyList()
                linkCache[page] = links
                Log.d(TAG, "links page=$page count=${links.size}")
                handler.post { view.setLinks(page, links) }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to read links for page $page", t)
            } finally {
                linkLoading.remove(page)
            }
        }
    }

    fun setZoom(zoom: Float) = onMain { view.setZoom(zoom) }

    fun setDisplayMode(mode: String) = onMain {
        view.setDisplayMode(
            if (mode == "horizontal") PageDisplayMode.HORIZONTAL else PageDisplayMode.VERTICAL
        )
    }

    fun setFitMode(mode: String) = onMain {
        view.setFitMode(if (mode == "height") PageFitMode.HEIGHT else PageFitMode.WIDTH)
    }

    fun setDoublePage(enabled: Boolean) = onMain { view.setDoublePage(enabled) }

    fun setPageNightMode(enabled: Boolean) = onMain { view.setPageNightMode(enabled) }

    fun setSnapEnabled(enabled: Boolean) = onMain { view.setSnapEnabled(enabled) }

    fun setRotation(degrees: Int) = onMain { view.setRotation(degrees) }

    /** Enables the marker pen with an ARGB color, or disables selection. */
    fun setMarkerMode(enabled: Boolean, color: Int, result: MethodChannel.Result) {
        view.markerColor = color
        view.setSelectionMode(
            if (enabled) SelectionMode.MARKER else SelectionMode.OFF
        )
        result.success(null)
    }

    /** Removes the last marker highlight; returns true when one was removed. */
    fun undoLastHighlight(result: MethodChannel.Result) {
        result.success(view.undoLastHighlight())
    }

    fun pageCount(result: MethodChannel.Result) {
        executor.execute {
            val count = try {
                document?.pageCount ?: 0
            } catch (t: Throwable) {
                0
            }
            handler.post { result.success(count) }
        }
    }

    fun tableOfContents(result: MethodChannel.Result) {
        executor.execute {
            val toc = try {
                document?.tableOfContents()?.map { it.toMap() } ?: emptyList()
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to read the table of contents", t)
                emptyList<Map<String, Any?>>()
            }
            handler.post { result.success(toc) }
        }
    }

    fun setSelectionMode(enabled: Boolean, result: MethodChannel.Result) {
        if (!enabled) {
            onMain { view.setSelectionMode(false) }
            result.success(null)
            return
        }

        val source = sourceUri
        if (source == null) {
            result.error("no_document", "Open a document first", null)
            return
        }
        val page = view.currentPage

        executor.execute {
            try {
                val runs = textLayers.getOrPut(page) {
                    val layer = runBlocking { textExtractor.extractPage(source, page) }
                    layer.runs.map {
                        PageTextRun(it.text, RectF(it.left, it.top, it.right, it.bottom))
                    }
                }

                handler.post {
                    if (disposed) {
                        result.error("disposed", "View was disposed", null)
                        return@post
                    }
                    view.setTextRuns(page, runs)
                    view.setSelectionMode(true)
                    result.success(null)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to build the text layer", t)
                handler.post { result.error("selection_failed", t.message, null) }
            }
        }
    }

    fun search(query: String, result: MethodChannel.Result) {
        if (query.isBlank()) {
            result.success(emptyList<Map<String, Any?>>())
            return
        }

        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val text = cachedText
                    ?: runBlocking { searchTextExtractor.extract(source) }
                        .also { cachedText = it }

                val normalizedQuery = TextNormalizer.normalize(query)
                val hits = text.pages
                    .filter { TextNormalizer.normalize(it.text).contains(normalizedQuery) }
                    .take(MAX_SEARCH_HITS)
                    .map {
                        mapOf(
                            "page" to it.pageIndex,
                            "snippet" to SearchSnippet.around(it.text, query, 80)
                        )
                    }

                handler.post { result.success(hits) }
            } catch (t: Throwable) {
                Log.e(TAG, "Search failed", t)
                handler.post { result.error("search_failed", t.message, null) }
            }
        }
    }

    fun formFields(password: String?, result: MethodChannel.Result) {
        executor.execute {
            val fields = try {
                val source = sourceUri ?: error("Open a document first")
                runBlocking { pdfTools.formFields(source, password) }.map {
                    mapOf(
                        "name" to it.name,
                        "kind" to it.kind.name,
                        "value" to it.value,
                        "options" to it.options
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to read form fields", t)
                emptyList<Map<String, Any?>>()
            }
            handler.post { result.success(fields) }
        }
    }

    fun fillForm(
        values: Map<String, String>,
        password: String?,
        result: MethodChannel.Result
    ) {
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val destination = File(
                    appContext.cacheDir,
                    "bilanpdf-filled-${System.currentTimeMillis()}.pdf"
                )
                runBlocking {
                    pdfTools.fillForm(
                        source,
                        values,
                        Uri.fromFile(destination),
                        password
                    )
                }
                handler.post { result.success(destination.absolutePath) }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to fill the form", t)
                handler.post { result.error("fill_failed", t.message, null) }
            }
        }
    }

    fun setAnnotations(raw: List<*>, result: MethodChannel.Result) {
        annotationMarks.clear()

        for (entry in raw) {
            val map = entry as? Map<*, *> ?: continue
            val page = (map["page"] as? Number)?.toInt() ?: 0
            val mark = map.toMark() ?: continue
            annotationMarks.getOrPut(page) { mutableListOf() }.add(mark)
        }

        renderAnnotations()
        result.success(null)
    }

    fun addAnnotation(
        page: Int,
        color: Int,
        rawRects: List<*>,
        result: MethodChannel.Result
    ) {
        val rects = rawRects.mapNotNull { it.toRectF() }
        if (rects.isEmpty()) {
            result.error("bad_args", "rects must not be empty", null)
            return
        }

        annotationMarks.getOrPut(page) { mutableListOf() }
            .add(PageAnnotationMark(rects, color))
        renderAnnotations()
        result.success(null)
    }

    fun clearAnnotations(result: MethodChannel.Result) {
        annotationMarks.clear()
        renderAnnotations()
        result.success(null)
    }

    private fun renderAnnotations() {
        val snapshot = annotationMarks.mapValues { it.value.toList() }
        onMain { view.setAnnotations(snapshot) }
    }

    fun extractText(result: MethodChannel.Result) {
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val text = runBlocking { pdfTools.extractText(source) }
                handler.post { result.success(text) }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to extract text", t)
                handler.post { result.error("extract_failed", t.message, null) }
            }
        }
    }

    fun compress(
        jpegQuality: Int,
        maxImageDimension: Int,
        result: MethodChannel.Result
    ) {
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val destination = File(
                    appContext.filesDir,
                    "bilanpdf-compressed-${System.currentTimeMillis()}.pdf"
                )
                val images = runBlocking {
                    pdfTools.compressPdf(
                        source,
                        Uri.fromFile(destination),
                        maxImageDimension = maxImageDimension,
                        jpegQuality = jpegQuality
                    )
                }
                handler.post {
                    result.success(
                        mapOf(
                            "path" to destination.absolutePath,
                            "images" to images
                        )
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to compress the document", t)
                handler.post { result.error("compress_failed", t.message, null) }
            }
        }
    }

    fun sign(
        keystorePath: String,
        password: String,
        reason: String?,
        result: MethodChannel.Result
    ) {
        val passwordChars = password.toCharArray()
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val destination = File(
                    appContext.filesDir,
                    "bilanpdf-signed-${System.currentTimeMillis()}.pdf"
                )
                val info = runBlocking {
                    val credentials = FileInputStream(keystorePath).use {
                        SignerCredentials.fromPkcs12(it, passwordChars)
                    }
                    appContext.contentResolver.openInputStream(source)?.use { input ->
                        FileOutputStream(destination).use { output ->
                            PdfSigner.sign(
                                input,
                                output,
                                credentials,
                                PdfSignatureOptions(reason = reason)
                            )
                        }
                    } ?: error("Cannot open the document")
                }
                handler.post {
                    result.success(
                        mapOf(
                            "path" to destination.absolutePath,
                            "valid" to info.valid,
                            "signer" to info.signerName
                        )
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to sign the document", t)
                handler.post { result.error("sign_failed", t.message, null) }
            } finally {
                passwordChars.fill('\u0000')
            }
        }
    }

    fun extractPages(pages: List<Int>, result: MethodChannel.Result) =
        runTool(result, "extract_failed") { source, destination ->
            pdfTools.extractPages(source, pages, destination)
        }

    fun rotatePages(pages: List<Int>, rotation: Int, result: MethodChannel.Result) =
        runTool(result, "rotate_failed") { source, destination ->
            pdfTools.rotatePages(source, pages, rotation, destination)
        }

    fun cropPages(
        pages: List<Int>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        result: MethodChannel.Result
    ) = runTool(result, "crop_failed") { source, destination ->
        pdfTools.cropPages(source, pages, PdfCropMargins(left, top, right, bottom), destination)
    }

    fun setMetadata(
        title: String?,
        author: String?,
        subject: String?,
        keywords: String?,
        creator: String?,
        producer: String?,
        result: MethodChannel.Result
    ) = runTool(result, "metadata_failed") { source, destination ->
        pdfTools.setMetadata(
            source, destination, title, author, subject, keywords, creator, producer
        )
    }

    fun flattenForm(result: MethodChannel.Result) =
        runTool(result, "flatten_failed") { source, destination ->
            pdfTools.flattenForm(source, destination)
        }

    fun removePages(pages: List<Int>, result: MethodChannel.Result) =
        runTool(result, "remove_failed") { source, destination ->
            pdfTools.removePages(source, pages, destination)
        }

    fun reorderPages(order: List<Int>, result: MethodChannel.Result) =
        runTool(result, "reorder_failed") { source, destination ->
            pdfTools.reorderPages(source, order, destination)
        }

    fun addPageNumbers(startAt: Int, fontSize: Float, result: MethodChannel.Result) =
        runTool(result, "page_numbers_failed") { source, destination ->
            pdfTools.addPageNumbers(source, destination, startAt, fontSize)
        }

    fun addWatermark(text: String, fontSize: Float, result: MethodChannel.Result) =
        runTool(result, "watermark_failed") { source, destination ->
            pdfTools.addWatermark(source, destination, text, fontSize)
        }

    fun nUp(
        columns: Int,
        rows: Int,
        dpi: Int,
        marginPoints: Double,
        gutterPoints: Double,
        password: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "nup_failed") {
            val source = sourceUri ?: error("Open a document first")
            val destinationFile = File(
                appContext.filesDir,
                "bilanpdf-nup-${System.currentTimeMillis()}.pdf"
            )
            val destination = Uri.fromFile(destinationFile)
            val options = com.bilandesign.bilanpdf.tools.PdfNupOptions(
                columns = columns,
                rows = rows,
                dpi = dpi,
                marginPoints = marginPoints.toFloat(),
                gutterPoints = gutterPoints.toFloat()
            )
            runBlocking { pdfTools.nUp(source, destination, options, password) }
            destinationFile.absolutePath
        }
    }

    fun compareText(
        right: String,
        leftPassword: String?,
        rightPassword: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "compare_text_failed") {
            val left = sourceUri ?: error("Open a document first")
            val rightUri = toUri(right)
            val comparison = runBlocking {
                pdfTools.compareText(left, rightUri, leftPassword, rightPassword)
            }
            mapOf(
                "identicalText" to comparison.identicalText,
                "leftPageCount" to comparison.leftPageCount,
                "rightPageCount" to comparison.rightPageCount,
                "pages" to comparison.pages.map { diff ->
                    mapOf(
                        "pageIndex" to diff.pageIndex,
                        "leftText" to diff.leftText,
                        "rightText" to diff.rightText,
                        "changed" to diff.changed,
                        "similarity" to diff.similarity
                    )
                }
            )
        }
    }

    fun preflight(password: String?, result: MethodChannel.Result) {
        runOnWorker(result, "preflight_failed") {
            val source = sourceUri ?: error("Open a document first")
            val report = runBlocking { pdfTools.preflight(source, password) }
            mapOf(
                "pageCount" to report.pageCount,
                "encrypted" to report.encrypted,
                "hasXmpMetadata" to report.hasXmpMetadata,
                "pdfAIdentification" to report.pdfAIdentification,
                "imageCount" to report.imageCount,
                "hasErrors" to report.hasErrors,
                "hasWarnings" to report.hasWarnings,
                "fonts" to report.fonts.map { font ->
                    mapOf(
                        "name" to font.name,
                        "subtype" to font.subtype,
                        "embedded" to font.embedded,
                        "pageIndices" to font.pageIndices
                    )
                },
                "findings" to report.findings.map { finding ->
                    mapOf(
                        "code" to finding.code,
                        "severity" to finding.severity.name,
                        "message" to finding.message,
                        "pageIndex" to finding.pageIndex
                    )
                }
            )
        }
    }

    fun inspect(password: String?, result: MethodChannel.Result) {
        runOnWorker(result, "inspect_failed") {
            val source = sourceUri ?: error("Open a document first")
            val report = runBlocking { pdfTools.inspect(source, password) }
            mapOf(
                "pageCount" to report.pageCount,
                "encrypted" to report.encrypted,
                "metadata" to mapOf(
                    "title" to report.metadata.title,
                    "author" to report.metadata.author,
                    "subject" to report.metadata.subject,
                    "keywords" to report.metadata.keywords,
                    "creator" to report.metadata.creator,
                    "producer" to report.metadata.producer,
                    "creationDate" to report.metadata.creationDate,
                    "modificationDate" to report.metadata.modificationDate
                ),
                "pages" to report.pages.map { page ->
                    mapOf(
                        "pageIndex" to page.pageIndex,
                        "rotation" to page.rotation,
                        "width" to page.cropBox.width,
                        "height" to page.cropBox.height
                    )
                },
                "links" to report.links.map { link ->
                    mapOf(
                        "pageIndex" to link.pageIndex,
                        "uri" to link.uri,
                        "actionType" to link.actionType,
                        "left" to link.left,
                        "top" to link.top,
                        "right" to link.right,
                        "bottom" to link.bottom
                    )
                },
                "attachments" to report.attachments.map { attachment ->
                    mapOf(
                        "name" to attachment.name,
                        "sizeBytes" to attachment.sizeBytes,
                        "description" to attachment.description,
                        "mimeType" to attachment.mimeType
                    )
                },
                "outlineEntries" to report.outlineEntries,
                "formFieldCount" to report.formFieldCount,
                "objects" to mapOf(
                    "totalObjects" to report.objects.totalObjects,
                    "reachableObjects" to report.objects.reachableObjects,
                    "unreachableObjects" to report.objects.unreachableObjects,
                    "unresolvedReferences" to report.objects.unresolvedReferences,
                    "structuralObjects" to report.objects.structuralObjects
                ),
                "hasErrors" to report.hasErrors,
                "hasWarnings" to report.hasWarnings,
                "findings" to report.findings.map { finding ->
                    mapOf(
                        "code" to finding.code,
                        "severity" to finding.severity.name,
                        "message" to finding.message,
                        "pageIndex" to finding.pageIndex
                    )
                }
            )
        }
    }

    fun diffText(
        right: String,
        leftPassword: String?,
        rightPassword: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "diff_text_failed") {
            val left = sourceUri ?: error("Open a document first")
            val report = runBlocking {
                pdfTools.diffText(left, toUri(right), leftPassword, rightPassword)
            }
            mapOf(
                "identicalText" to report.identicalText,
                "leftPageCount" to report.leftPageCount,
                "rightPageCount" to report.rightPageCount,
                "pages" to report.pages.map { page ->
                    mapOf(
                        "pageIndex" to page.pageIndex,
                        "changed" to page.changed,
                        "leftLength" to page.leftLength,
                        "rightLength" to page.rightLength,
                        "added" to page.added,
                        "removed" to page.removed,
                        "segments" to page.segments.map { segment ->
                            mapOf(
                                "type" to segment.type.name,
                                "text" to segment.text
                            )
                        }
                    )
                }
            )
        }
    }

    fun visualDiff(
        right: String,
        maxDimension: Int,
        colorTolerance: Int,
        changeThreshold: Float,
        leftPassword: String?,
        rightPassword: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "visual_diff_failed") {
            val left = sourceUri ?: error("Open a document first")
            val options = com.bilandesign.bilanpdf.tools.PdfVisualDiffOptions(
                maxDimension = maxDimension,
                colorTolerance = colorTolerance,
                changeThreshold = changeThreshold
            )
            val report = runBlocking {
                pdfTools.visualDiff(left, toUri(right), options, leftPassword, rightPassword)
            }
            mapOf(
                "identical" to report.identical,
                "leftPageCount" to report.leftPageCount,
                "rightPageCount" to report.rightPageCount,
                "pages" to report.pages.map { page ->
                    mapOf(
                        "pageIndex" to page.pageIndex,
                        "presentInLeft" to page.presentInLeft,
                        "presentInRight" to page.presentInRight,
                        "leftWidth" to page.leftWidth,
                        "leftHeight" to page.leftHeight,
                        "rightWidth" to page.rightWidth,
                        "rightHeight" to page.rightHeight,
                        "differenceRatio" to page.differenceRatio,
                        "changed" to page.changed
                    )
                }
            )
        }
    }

    fun exportFormData(formatCode: String, password: String?, result: MethodChannel.Result) {
        runOnWorker(result, "export_form_data_failed") {
            val source = sourceUri ?: error("Open a document first")
            val format = parseFormDataFormat(formatCode)
            val extension = if (format == PdfFormDataFormat.FDF) "fdf" else "xfdf"
            val destination = File(
                appContext.filesDir,
                "bilanpdf-formdata-${System.currentTimeMillis()}.$extension"
            )
            val fields = runBlocking {
                pdfTools.exportFormData(source, Uri.fromFile(destination), format, password)
            }
            mapOf(
                "path" to destination.absolutePath,
                "fields" to fields
            )
        }
    }

    fun importFormData(
        formDataPath: String,
        formatCode: String,
        password: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "import_form_data_failed") {
            val source = sourceUri ?: error("Open a document first")
            val format = parseFormDataFormat(formatCode)
            val destination = File(
                appContext.filesDir,
                "bilanpdf-imported-form-${System.currentTimeMillis()}.pdf"
            )
            val fields = runBlocking {
                pdfTools.importFormData(
                    source,
                    toUri(formDataPath),
                    Uri.fromFile(destination),
                    format,
                    password
                )
            }
            mapOf(
                "path" to destination.absolutePath,
                "fields" to fields
            )
        }
    }

    private fun parseFormDataFormat(value: String): PdfFormDataFormat =
        if (value.equals("fdf", ignoreCase = true)) {
            PdfFormDataFormat.FDF
        } else {
            PdfFormDataFormat.XFDF
        }

    fun listAttachments(password: String?, result: MethodChannel.Result) {
        runOnWorker(result, "list_attachments_failed") {
            val source = sourceUri ?: error("Open a document first")
            runBlocking {
                pdfTools.listAttachments(source, password).map { attachment ->
                    mapOf(
                        "name" to attachment.name,
                        "sizeBytes" to attachment.sizeBytes,
                        "description" to attachment.description,
                        "mimeType" to attachment.mimeType
                    )
                }
            }
        }
    }

    fun addAttachments(
        attachments: List<Map<String, Any?>>,
        password: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "add_attachments_failed") {
            val source = sourceUri ?: error("Open a document first")
            val inputs = attachments.map { map ->
                com.bilandesign.bilanpdf.tools.PdfAttachmentInput(
                    name = map["name"] as? String ?: "",
                    content = toUri(map["content"] as? String ?: ""),
                    description = map["description"] as? String
                )
            }
            val destinationFile = File(
                appContext.filesDir,
                "bilanpdf-attachments-${System.currentTimeMillis()}.pdf"
            )
            val destination = Uri.fromFile(destinationFile)
            runBlocking { pdfTools.addAttachments(source, destination, inputs, password) }
            destinationFile.absolutePath
        }
    }

    fun extractAttachment(
        name: String,
        destinationPath: String,
        password: String?,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "extract_attachment_failed") {
            val source = sourceUri ?: error("Open a document first")
            val destination = if (destinationPath.isBlank()) {
                val file = File(
                    appContext.filesDir,
                    "bilanpdf-attachment-${name.hashCode().toString(16)}"
                )
                Uri.fromFile(file)
            } else {
                toUri(destinationPath)
            }
            runBlocking { pdfTools.extractAttachment(source, name, destination, password) }
            if (destination.scheme == null || destination.scheme == "file") {
                destination.path ?: destination.toString()
            } else {
                destination.toString()
            }
        }
    }

    fun preparePdfA(
        profileCode: String,
        title: String?,
        password: String?,
        claimConformance: Boolean,
        result: MethodChannel.Result
    ) {
        runOnWorker(result, "pdfa_failed") {
            val source = sourceUri ?: error("Open a document first")
            val destinationFile = File(appContext.filesDir, "bilanpdf-pdfa-${System.currentTimeMillis()}.pdf")
            val profile = when (profileCode) {
                "PDF/A-1b" -> com.bilandesign.bilanpdf.tools.PdfAProfile.PDF_A_1B
                "PDF/A-3b" -> com.bilandesign.bilanpdf.tools.PdfAProfile.PDF_A_3B
                else -> com.bilandesign.bilanpdf.tools.PdfAProfile.PDF_A_2B
            }
            val preparation = runBlocking {
                pdfTools.preparePdfA(
                    source,
                    Uri.fromFile(destinationFile),
                    profile,
                    title,
                    password,
                    claimConformance
                )
            }
            mapOf(
                "path" to destinationFile.absolutePath,
                "profile" to preparation.profile.code,
                "xmpWritten" to preparation.xmpWritten,
                "conformanceClaimed" to preparation.conformanceClaimed
            )
        }
    }

    fun optimizePdf(maxImageDimension: Int, jpegQuality: Int, password: String?, result: MethodChannel.Result) {
        runOnWorker(result, "optimize_failed") {
            val source = sourceUri ?: error("Open a document first")
            val destinationFile = File(appContext.filesDir, "bilanpdf-optimized-${System.currentTimeMillis()}.pdf")
            val replaced = runBlocking {
                pdfTools.optimizePdf(source, Uri.fromFile(destinationFile), maxImageDimension, jpegQuality, password)
            }
            mapOf("path" to destinationFile.absolutePath, "replacedImages" to replaced)
        }
    }

    fun protectWithPassword(password: String, result: MethodChannel.Result) =
        runTool(result, "protect_failed") { source, destination ->
            pdfTools.protectWithPassword(source, destination, password)
        }

    fun removePassword(password: String, result: MethodChannel.Result) =
        runTool(result, "unprotect_failed") { source, destination ->
            pdfTools.removePassword(source, password, destination)
        }

    fun mergeWith(others: List<String>, result: MethodChannel.Result) =
        runTool(result, "merge_failed") { source, destination ->
            pdfTools.merge(listOf(source) + others.map(::toUri), destination)
        }

    fun insertPagesFrom(other: String, atIndex: Int, result: MethodChannel.Result) =
        runTool(result, "insert_failed") { source, destination ->
            pdfTools.insertPages(source, toUri(other), atIndex, destination)
        }

    fun imagesToPdf(images: List<String>, result: MethodChannel.Result) =
        runTool(result, "images_failed") { _, destination ->
            pdfTools.imagesToPdf(images.map(::toUri), destination)
        }

    fun addTextField(
        page: Int,
        name: String,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        fontSize: Float,
        result: MethodChannel.Result
    ) = runTool(result, "add_field_failed") { source, destination ->
        pdfTools.addTextField(
            source,
            PdfTextWidget(page, name, left, bottom, width, height, fontSize),
            destination
        )
    }

    fun addCheckBox(
        page: Int,
        name: String,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        checked: Boolean,
        result: MethodChannel.Result
    ) = runTool(result, "add_field_failed") { source, destination ->
        pdfTools.addCheckBox(
            source,
            PdfCheckBoxWidget(page, name, left, bottom, width, height, checked),
            destination
        )
    }

    fun addChoiceField(
        page: Int,
        name: String,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        options: List<String>,
        selected: List<String>,
        multiSelect: Boolean,
        fontSize: Float,
        result: MethodChannel.Result
    ) = runTool(result, "add_field_failed") { source, destination ->
        pdfTools.addChoiceField(
            source,
            PdfChoiceWidget(
                page, name, left, bottom, width, height,
                options, selected, multiSelect, fontSize
            ),
            destination
        )
    }

    fun addRadioGroup(
        page: Int,
        name: String,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        options: List<String>,
        selected: String?,
        spacing: Float,
        result: MethodChannel.Result
    ) = runTool(result, "add_field_failed") { source, destination ->
        pdfTools.addRadioGroup(
            source,
            PdfRadioGroupWidget(
                page, name, left, bottom, width, height, options, selected, spacing
            ),
            destination
        )
    }

    fun stampImage(
        image: String,
        page: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        result: MethodChannel.Result
    ) = runTool(result, "stamp_failed") { source, destination ->
        pdfTools.stampImage(
            source,
            toUri(image),
            PdfStampPlacement(page, left, top, width, height),
            destination
        )
    }

    /** Writes the annotations currently shown on the pages into a new PDF. */
    fun exportAnnotations(result: MethodChannel.Result) {
        // Snapshot on the main thread: the view mutates the marks.
        val snapshot = annotationMarks.mapValues { it.value.toList() }

        runOnWorker(result, "export_annotations_failed") {
            val source = sourceUri ?: error("Open a document first")
            val destination = File(
                appContext.filesDir,
                "bilanpdf-annotated-${System.currentTimeMillis()}.pdf"
            )
            val list = snapshot.entries.flatMap { (page, marks) ->
                marks.map { mark ->
                    PdfAnnotation(
                        id = java.util.UUID.randomUUID().toString(),
                        pageIndex = page,
                        type = AnnotationType.HIGHLIGHT,
                        color = mark.color,
                        rects = mark.rects.map {
                            NormalizedRect(it.left, it.top, it.right, it.bottom)
                        },
                        contents = null
                    )
                }
            }
            if (list.isEmpty()) error("No annotations to export")
            runBlocking {
                AnnotationExporter(appContext).export(source, list, Uri.fromFile(destination))
            }
            destination.absolutePath
        }
    }

    /** Reads standard PDF annotations and returns them as Dart maps. */
    fun importAnnotations(path: String, result: MethodChannel.Result) {
        runOnWorker(result, "import_annotations_failed") {
            runBlocking { AnnotationImporter(appContext).import(toUri(path)) }.map {
                mapOf(
                    "page" to it.pageIndex,
                    "color" to it.color,
                    "rects" to it.rects.map { rect ->
                        mapOf(
                            "left" to rect.left,
                            "top" to rect.top,
                            "right" to rect.right,
                            "bottom" to rect.bottom
                        )
                    }
                )
            }
        }
    }

    /**
     * Redacts normalized rectangles per page and returns the path of the new
     * PDF. [mode] is `secure` (default) or `surgical`.
     */
    fun redact(
        regions: Map<*, *>,
        mode: String,
        password: String?,
        dpi: Int,
        result: MethodChannel.Result
    ) = runTool(result, "redact_failed") { source, destination ->
        val redactionMode = when (mode.lowercase()) {
            "secure" -> RedactionMode.SECURE
            "surgical" -> RedactionMode.SURGICAL
            else -> error("Unknown redaction mode: $mode")
        }
        val regionsByPage = regions.entries.associate { (key, value) ->
            val page = (key as? Number)?.toInt()
                ?: key.toString().toIntOrNull()
                ?: error("Invalid page index: $key")
            val rects = (value as? List<*>)?.mapNotNull { it.toRectF() } ?: emptyList()
            page to rects
        }
        pdfTools.redact(
            source,
            regionsByPage,
            destination,
            redactionMode,
            password,
            dpi
        )
    }

    fun extractImages(result: MethodChannel.Result) {
        runOnWorker(result, "extract_images_failed") {
            val source = sourceUri ?: error("Open a document first")
            val outputDir = File(appContext.filesDir, "images-${System.currentTimeMillis()}")
                .apply { mkdirs() }
            runBlocking {
                pdfTools.extractImages(source) { slot ->
                    val extension = if (slot.format == PdfImageFormat.JPEG) "jpg" else "png"
                    Uri.fromFile(
                        File(outputDir, "p${slot.pageIndex + 1}-${slot.imageIndex + 1}.$extension")
                    )
                }
            }.map {
                mapOf(
                    "path" to it.destination.path,
                    "page" to it.slot.pageIndex,
                    "width" to it.slot.width,
                    "height" to it.slot.height
                )
            }
        }
    }

    private fun toUri(value: String): Uri {
        val parsed = Uri.parse(value)
        return if (parsed.scheme == null) Uri.fromFile(File(value)) else parsed
    }

    /**
     * Runs a document tool on the source and returns the path of the new PDF.
     * The work stays on the platform view's worker thread.
     */
    private fun runTool(
        result: MethodChannel.Result,
        errorCode: String,
        block: suspend (source: Uri, destination: Uri) -> Unit
    ) {
        runOnWorker(result, errorCode) {
            val source = sourceUri ?: error("Open a document first")
            val destination = File(
                appContext.filesDir,
                "bilanpdf-${System.currentTimeMillis()}.pdf"
            )
            runBlocking { block(source, Uri.fromFile(destination)) }
            destination.absolutePath
        }
    }

    /** Runs [block] on the worker thread and posts its value (or error) back. */
    private fun runOnWorker(
        result: MethodChannel.Result,
        errorCode: String,
        block: () -> Any?
    ) {
        executor.execute {
            try {
                val value = block()
                handler.post { result.success(value) }
            } catch (t: Throwable) {
                Log.e(TAG, "Native call failed: $errorCode", t)
                handler.post { result.error(errorCode, t.message, null) }
            }
        }
    }

    fun exportDocx(title: String?, result: MethodChannel.Result) {
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val destination = File(
                    appContext.filesDir,
                    "bilanpdf-${System.currentTimeMillis()}.docx"
                )
                val paragraphs = runBlocking {
                    DocumentExporter(appContext).exportDocx(
                        source,
                        Uri.fromFile(destination),
                        title
                    )
                }
                handler.post {
                    result.success(
                        mapOf(
                            "path" to destination.absolutePath,
                            "paragraphs" to paragraphs
                        )
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to export DOCX", t)
                handler.post { result.error("docx_failed", t.message, null) }
            }
        }
    }

    fun exportHtml(title: String?, result: MethodChannel.Result) {
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val destination = File(
                    appContext.filesDir,
                    "bilanpdf-${System.currentTimeMillis()}.html"
                )
                val pages = runBlocking {
                    DocumentExporter(appContext).exportHtml(
                        source,
                        Uri.fromFile(destination),
                        title
                    )
                }
                handler.post {
                    result.success(mapOf("path" to destination.absolutePath, "pages" to pages))
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to export HTML", t)
                handler.post { result.error("html_failed", t.message, null) }
            }
        }
    }

    fun makeSearchable(result: MethodChannel.Result) {
        executor.execute {
            try {
                val source = sourceUri ?: error("Open a document first")
                val destination = File(
                    appContext.filesDir,
                    "bilanpdf-searchable-${System.currentTimeMillis()}.pdf"
                )
                val pages = runBlocking {
                    OcrPdfWriter(appContext).makeSearchable(source, Uri.fromFile(destination))
                }
                handler.post {
                    result.success(
                        mapOf(
                            "path" to destination.absolutePath,
                            "pages" to pages
                        )
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to create a searchable PDF", t)
                handler.post { result.error("searchable_failed", t.message, null) }
            }
        }
    }

    fun ocrPage(page: Int, result: MethodChannel.Result) {
        executor.execute {
            try {
                val doc = document ?: error("Open a document first")
                val info = doc.pageInfo(page)
                val width = OCR_WIDTH
                val height = (width / info.widthPoints * info.heightPoints)
                    .toInt().coerceAtLeast(1)
                val rendered = doc.renderPage(page, RenderOptions(width, height))
                    as BitmapRenderResult
                val text = try {
                    ocrEngine().recognize(rendered.bitmap).text
                } finally {
                    rendered.bitmap.recycle()
                }
                handler.post { result.success(text) }
            } catch (t: Throwable) {
                Log.e(TAG, "OCR failed", t)
                handler.post { result.error("ocr_failed", t.message, null) }
            }
        }
    }

    private fun ocrEngine(): TesseractOcrEngine =
        tesseract ?: TesseractOcrEngine(appContext).also { tesseract = it }

    fun close() {
        handler.post {
            if (disposed) return@post
            view.setDocument(null)
            executor.execute {
                val previous = document
                document = null
                previous?.close()
            }
        }
    }

    private fun onMain(block: () -> Unit) {
        handler.post { if (!disposed) block() }
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        handler.removeCallbacksAndMessages(null)
        view.release()
        tesseract?.close()
        tesseract = null

        val previous = synchronized(documentLock) {
            val current = document
            document = null
            current
        }
        previous?.close()
        executor.shutdown()
        onDisposed()
    }

    private fun PdfBookmark.toMap(): Map<String, Any?> = mapOf(
        "title" to title,
        "page" to pageIndex,
        "children" to children.map { it.toMap() }
    )

    private fun Map<*, *>.toMark(): PageAnnotationMark? {
        val color = (this["color"] as? Number)?.toInt() ?: DEFAULT_COLOR
        val rawRects = this["rects"] as? List<*> ?: return null
        val rects = rawRects.mapNotNull { it.toRectF() }
        return if (rects.isEmpty()) null else PageAnnotationMark(rects, color)
    }

    private fun Any?.toRectF(): RectF? {
        val map = this as? Map<*, *> ?: return null
        val left = (map["left"] as? Number)?.toFloat() ?: return null
        val top = (map["top"] as? Number)?.toFloat() ?: return null
        val right = (map["right"] as? Number)?.toFloat() ?: return null
        val bottom = (map["bottom"] as? Number)?.toFloat() ?: return null

        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(0f, 1f)
        val b = bottom.coerceIn(0f, 1f)
        return if (r > l && b > t) RectF(l, t, r, b) else null
    }

    private fun RectF.toMap(): Map<String, Float> = mapOf(
        "left" to left,
        "top" to top,
        "right" to right,
        "bottom" to bottom
    )

    private companion object {
        const val TAG = "BilanPdfFlutter"
        const val MAX_SEARCH_HITS = 50
        const val OCR_WIDTH = 2000
        val DEFAULT_COLOR: Int = 0xFFFFEB3B.toInt()
    }
}

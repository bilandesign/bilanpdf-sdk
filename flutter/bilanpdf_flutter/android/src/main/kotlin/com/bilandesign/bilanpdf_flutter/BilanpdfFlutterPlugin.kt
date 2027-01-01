package com.bilandesign.bilanpdf_flutter

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesign.bilanpdf.storage.BilanPdfDatabase
import com.bilandesign.bilanpdf.storage.backup.DatabaseBackup
import com.bilandesign.bilanpdf.storage.db.DocumentWithLocations
import com.bilandesign.bilanpdf.storage.repository.LibraryRepository
import com.bilandesign.bilanpdf.storage.repository.ReadingRepository
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Registers the BilanPDF platform view, routes controller calls to the
 * matching view instance, and exposes the persistent document library.
 */
class BilanpdfFlutterPlugin : FlutterPlugin, MethodChannel.MethodCallHandler {

    private lateinit var channel: MethodChannel
    private lateinit var engine: PdfiumEngine
    private lateinit var appContext: Context
    private val views = ConcurrentHashMap<Int, BilanPdfPlatformView>()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var libraryExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    // Only touched on libraryExecutor.
    private var database: BilanPdfDatabase? = null
    private var library: LibraryRepository? = null
    private var readingRepository: ReadingRepository? = null

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        appContext = binding.applicationContext
        engine = PdfiumEngine(appContext)
        if (libraryExecutor.isShutdown) {
            libraryExecutor = Executors.newSingleThreadExecutor()
        }
        channel = MethodChannel(binding.binaryMessenger, CHANNEL)
        channel.setMethodCallHandler(this)
        binding.platformViewRegistry.registerViewFactory(
            VIEW_TYPE,
            BilanPdfViewFactory(
                engine = engine,
                views = views,
                onSelection = { payload -> channel.invokeMethod("onTextSelected", payload) },
                onLink = { payload -> channel.invokeMethod("onLink", payload) },
                onPage = { payload -> channel.invokeMethod("onPageChanged", payload) }
            )
        )
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel.setMethodCallHandler(null)
        val activeViews = views.values.toList()
        views.clear()
        activeViews.forEach { runCatching { it.dispose() } }

        // Serialized after any in-flight library call, then the executor drains.
        if (!libraryExecutor.isShutdown) {
            libraryExecutor.execute {
                database?.close()
                database = null
                library = null
                readingRepository = null
            }
            libraryExecutor.shutdown()
        }
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        if (handleLibraryCall(call, result)) return

        val viewId = call.argument<Int>("viewId")
        if (viewId == null) {
            result.error("bad_args", "viewId is required", null)
            return
        }

        val view = views[viewId]
        if (view == null) {
            result.error("no_view", "Unknown view $viewId", null)
            return
        }

        when (call.method) {
            "open" -> view.open(
                uri = call.argument("uri"),
                asset = call.argument("asset"),
                page = call.argument<Int>("page") ?: 0,
                result = result
            )
            "goToPage" -> {
                view.goToPage(call.argument("page") ?: 0)
                result.success(null)
            }
            "setZoom" -> {
                view.setZoom((call.argument<Double>("zoom") ?: 1.0).toFloat())
                result.success(null)
            }
            "setDisplayMode" -> {
                view.setDisplayMode(call.argument("mode") ?: "vertical")
                result.success(null)
            }
            "setFitMode" -> {
                view.setFitMode(call.argument("mode") ?: "width")
                result.success(null)
            }
            "setDoublePage" -> {
                view.setDoublePage(call.argument("enabled") ?: false)
                result.success(null)
            }
            "setPageNightMode" -> {
                view.setPageNightMode(call.argument("enabled") ?: false)
                result.success(null)
            }
            "setSnapEnabled" -> {
                view.setSnapEnabled(call.argument("enabled") ?: false)
                result.success(null)
            }
            "setRotation" -> {
                view.setRotation(call.argument("degrees") ?: 0)
                result.success(null)
            }
            "setMarkerMode" -> view.setMarkerMode(
                call.argument("enabled") ?: false,
                call.argument("color") ?: 0xFFFFEB3B.toInt(),
                result
            )
            "undoLastHighlight" -> view.undoLastHighlight(result)
            "pageCount" -> view.pageCount(result)
            "tableOfContents" -> view.tableOfContents(result)
            "setSelectionMode" ->
                view.setSelectionMode(call.argument("enabled") ?: false, result)
            "setAnnotations" -> {
                val raw = (call.arguments as? Map<*, *>)?.get("annotations") as? List<*>
                    ?: emptyList<Any>()
                view.setAnnotations(raw, result)
            }
            "addAnnotation" -> view.addAnnotation(
                page = call.argument("page") ?: 0,
                color = call.argument("color") ?: 0xFFFFEB3B.toInt(),
                rawRects = call.argument("rects") as? List<*> ?: emptyList<Any>(),
                result = result
            )
            "clearAnnotations" -> view.clearAnnotations(result)
            "search" -> view.search(call.argument("query") ?: "", result)
            "formFields" -> view.formFields(call.argument("password"), result)
            "fillForm" -> {
                val values = (call.argument("values") as? Map<*, *>)
                    ?.entries
                    ?.associate { it.key.toString() to it.value.toString() }
                    ?: emptyMap()
                view.fillForm(values, call.argument("password"), result)
            }
            "extractText" -> view.extractText(result)
            "compress" -> view.compress(
                jpegQuality = call.argument("jpegQuality") ?: 75,
                maxImageDimension = call.argument("maxImageDimension") ?: 1600,
                result = result
            )
            "sign" -> view.sign(
                keystorePath = call.argument("keystorePath") ?: "",
                password = call.argument("password") ?: "",
                reason = call.argument("reason"),
                result = result
            )
            "exportDocx" -> view.exportDocx(call.argument("title"), result)
            "exportHtml" -> view.exportHtml(call.argument("title"), result)
            "makeSearchable" -> view.makeSearchable(result)
            "ocrPage" -> view.ocrPage(call.argument("page") ?: 0, result)
            "extractPages" -> view.extractPages(
                call.argument<List<Int>>("pages") ?: emptyList(),
                result
            )
            "rotatePages" -> view.rotatePages(
                call.argument<List<Int>>("pages") ?: emptyList(),
                call.argument("rotation") ?: 90,
                result
            )
            "cropPages" -> view.cropPages(
                call.argument<List<Int>>("pages") ?: emptyList(),
                (call.argument<Double>("left") ?: 0.0).toFloat(),
                (call.argument<Double>("top") ?: 0.0).toFloat(),
                (call.argument<Double>("right") ?: 0.0).toFloat(),
                (call.argument<Double>("bottom") ?: 0.0).toFloat(),
                result
            )
            "setMetadata" -> view.setMetadata(
                call.argument("title"),
                call.argument("author"),
                call.argument("subject"),
                call.argument("keywords"),
                call.argument("creator"),
                call.argument("producer"),
                result
            )
            "flattenForm" -> view.flattenForm(result)
            "removePages" -> view.removePages(
                call.argument<List<Int>>("pages") ?: emptyList(),
                result
            )
            "reorderPages" -> view.reorderPages(
                call.argument<List<Int>>("order") ?: emptyList(),
                result
            )
            "addPageNumbers" -> view.addPageNumbers(
                call.argument("startAt") ?: 1,
                (call.argument<Double>("fontSize") ?: 10.0).toFloat(),
                result
            )
            "addWatermark" -> view.addWatermark(
                call.argument("text") ?: "",
                (call.argument<Double>("fontSize") ?: 48.0).toFloat(),
                result
            )
            "preparePdfA" -> view.preparePdfA(
                call.argument("profile") ?: "PDF/A-2b",
                call.argument("title"),
                call.argument("password"),
                call.argument("claimConformance") ?: false,
                result
            )
            "optimizePdf" -> view.optimizePdf(
                call.argument("maxImageDimension") ?: 1600,
                call.argument("jpegQuality") ?: 75,
                call.argument("password"),
                result
            )
            "protectWithPassword" -> view.protectWithPassword(
                call.argument("password") ?: "",
                result
            )
            "removePassword" -> view.removePassword(
                call.argument("password") ?: "",
                result
            )
            "mergeWith" -> view.mergeWith(
                call.argument<List<String>>("others") ?: emptyList(),
                result
            )
            "insertPagesFrom" -> view.insertPagesFrom(
                call.argument("other") ?: "",
                call.argument("atIndex") ?: 0,
                result
            )
            "nUp" -> view.nUp(
                call.argument("columns") ?: 2,
                call.argument("rows") ?: 2,
                call.argument("dpi") ?: 150,
                call.argument("marginPoints") ?: 18.0,
                call.argument("gutterPoints") ?: 8.0,
                call.argument("password"),
                result
            )
            "compareText" -> view.compareText(
                call.argument("right") ?: "",
                call.argument("leftPassword"),
                call.argument("rightPassword"),
                result
            )
            "preflight" -> view.preflight(
                call.argument("password"),
                result
            )
            "inspect" -> view.inspect(
                call.argument("password"),
                result
            )
            "diffText" -> view.diffText(
                call.argument("right") ?: "",
                call.argument("leftPassword"),
                call.argument("rightPassword"),
                result
            )
            "visualDiff" -> view.visualDiff(
                call.argument("right") ?: "",
                call.argument("maxDimension") ?: 1024,
                call.argument("colorTolerance") ?: 16,
                (call.argument<Number>("changeThreshold") ?: 0.0005).toFloat(),
                call.argument("leftPassword"),
                call.argument("rightPassword"),
                result
            )
            "exportFormData" -> view.exportFormData(
                call.argument("format") ?: "xfdf",
                call.argument("password"),
                result
            )
            "importFormData" -> view.importFormData(
                call.argument("formData") ?: "",
                call.argument("format") ?: "xfdf",
                call.argument("password"),
                result
            )
            "imagesToPdf" -> view.imagesToPdf(
                call.argument<List<String>>("images") ?: emptyList(),
                result
            )
            "listAttachments" -> view.listAttachments(
                call.argument("password"), result
            )
            "addAttachments" -> view.addAttachments(
                call.argument<List<Map<String, Any?>>>("attachments") ?: emptyList(),
                call.argument("password"), result
            )
            "extractAttachment" -> view.extractAttachment(
                call.argument("name") ?: "",
                call.argument("destination") ?: "",
                call.argument("password"), result
            )
            "extractImages" -> view.extractImages(result)
            "redact" -> view.redact(
                regions = call.argument("regions") as? Map<*, *> ?: emptyMap<Any, Any>(),
                mode = call.argument("mode") ?: "secure",
                password = call.argument("password"),
                dpi = call.argument("dpi") ?: 200,
                result = result
            )
            "addTextField" -> view.addTextField(
                call.argument("page") ?: 0,
                call.argument("name") ?: "",
                (call.argument<Double>("left") ?: 0.0).toFloat(),
                (call.argument<Double>("bottom") ?: 0.0).toFloat(),
                (call.argument<Double>("width") ?: 0.0).toFloat(),
                (call.argument<Double>("height") ?: 0.0).toFloat(),
                (call.argument<Double>("fontSize") ?: 12.0).toFloat(),
                result
            )
            "addCheckBox" -> view.addCheckBox(
                call.argument("page") ?: 0,
                call.argument("name") ?: "",
                (call.argument<Double>("left") ?: 0.0).toFloat(),
                (call.argument<Double>("bottom") ?: 0.0).toFloat(),
                (call.argument<Double>("width") ?: 0.0).toFloat(),
                (call.argument<Double>("height") ?: 0.0).toFloat(),
                call.argument("checked") ?: false,
                result
            )
            "addChoiceField" -> view.addChoiceField(
                call.argument("page") ?: 0,
                call.argument("name") ?: "",
                (call.argument<Double>("left") ?: 0.0).toFloat(),
                (call.argument<Double>("bottom") ?: 0.0).toFloat(),
                (call.argument<Double>("width") ?: 0.0).toFloat(),
                (call.argument<Double>("height") ?: 0.0).toFloat(),
                call.argument<List<String>>("options") ?: emptyList(),
                call.argument<List<String>>("selected") ?: emptyList(),
                call.argument("multiSelect") ?: false,
                (call.argument<Double>("fontSize") ?: 12.0).toFloat(),
                result
            )
            "addRadioGroup" -> view.addRadioGroup(
                call.argument("page") ?: 0,
                call.argument("name") ?: "",
                (call.argument<Double>("left") ?: 0.0).toFloat(),
                (call.argument<Double>("bottom") ?: 0.0).toFloat(),
                (call.argument<Double>("width") ?: 0.0).toFloat(),
                (call.argument<Double>("height") ?: 0.0).toFloat(),
                call.argument<List<String>>("options") ?: emptyList(),
                call.argument("selected"),
                (call.argument<Double>("spacing") ?: 6.0).toFloat(),
                result
            )
            "stampImage" -> view.stampImage(
                call.argument("image") ?: "",
                call.argument("page") ?: 0,
                (call.argument<Double>("left") ?: 0.0).toFloat(),
                (call.argument<Double>("top") ?: 0.0).toFloat(),
                (call.argument<Double>("width") ?: 0.0).toFloat(),
                (call.argument<Double>("height") ?: 0.0).toFloat(),
                result
            )
            "exportAnnotations" -> view.exportAnnotations(result)
            "importAnnotations" -> view.importAnnotations(
                call.argument("path") ?: "",
                result
            )
            "close" -> {
                view.close()
                result.success(null)
            }
            else -> result.notImplemented()
        }
    }

    /** Handles app-wide library calls that do not belong to a view. */
    private fun handleLibraryCall(call: MethodCall, result: MethodChannel.Result): Boolean {
        when (call.method) {
            "libraryAdd" -> runLibrary(result) {
                val raw = call.argument<String>("uri") ?: error("uri is required")
                val parsed = Uri.parse(raw)
                val uri = if (parsed.scheme == null) Uri.fromFile(java.io.File(raw)) else parsed
                runBlocking { library().addDocument(uri) }?.let {
                    mapOf(
                        "documentId" to it.documentId,
                        "locationId" to it.locationId,
                        "isNew" to it.isNew
                    )
                }
            }
            "libraryList" -> runLibrary(result) {
                runBlocking { library().listDocuments() }.map { it.toMap() }
            }
            "libraryRemoveLocation" -> runLibrary(result) {
                val id = call.argument<Int>("locationId")?.toLong() ?: error("locationId is required")
                runBlocking { library().removeLocation(id) }
            }
            "librarySetFavorite" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val favorite = call.argument<Boolean>("favorite") ?: false
                runBlocking { library().setFavorite(id, favorite) }
                null
            }
            "libraryAddTag" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val name = call.argument<String>("name") ?: error("name is required")
                runBlocking { library().addTag(id, name) }.let {
                    mapOf("id" to it.id, "name" to it.name)
                }
            }
            "libraryRemoveTag" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val tagId = call.argument<Int>("tagId")?.toLong() ?: error("tagId is required")
                runBlocking { library().removeTag(id, tagId) }
                null
            }
            "libraryTags" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { library().tags(id) }.map { mapOf("id" to it.id, "name" to it.name) }
            }
            "libraryAllTags" -> runLibrary(result) {
                runBlocking { library().allTags() }.map { mapOf("id" to it.id, "name" to it.name) }
            }
            "libraryFolders" -> runLibrary(result) {
                runBlocking { library().folders() }.map {
                    mapOf("id" to it.id, "displayName" to it.displayName, "treeUri" to it.treeUri)
                }
            }
            "libraryRemoveFolder" -> runLibrary(result) {
                val id = call.argument<Int>("folderId")?.toLong() ?: error("folderId is required")
                runBlocking { library().removeFolder(id) }
                null
            }
            "libraryStatistics" -> runLibrary(result) {
                val stats = runBlocking { library().statistics() }
                mapOf(
                    "documents" to stats.documentCount,
                    "locations" to stats.locationCount,
                    "sizeBytes" to stats.totalSizeBytes,
                    "favorites" to stats.favoriteCount,
                    "tags" to stats.tagCount,
                    "sessions" to stats.sessionCount
                )
            }
            "libraryRecent" -> runLibrary(result) {
                val limit = call.argument<Int>("limit") ?: 20
                runBlocking { library().recentDocuments(limit) }.map {
                    mapOf(
                        "documentId" to it.documentId,
                        "title" to it.title,
                        "startedAt" to it.startedAt,
                        "lastPage" to it.lastPage
                    )
                }
            }
            "readingStatistics" -> runLibrary(result) {
                val stats = runBlocking { reading().statistics() }
                mapOf(
                    "bookmarks" to stats.bookmarkCount,
                    "notes" to stats.noteCount,
                    "annotations" to stats.annotationCount
                )
            }
            "readingBookmarks" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { reading().bookmarks(id) }.map {
                    mapOf("id" to it.id, "page" to it.pageIndex, "label" to it.label)
                }
            }
            "readingAddBookmark" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val page = call.argument<Int>("page") ?: 0
                runBlocking { reading().addBookmark(id, page, call.argument("label")) }
            }
            "readingRemoveBookmark" -> runLibrary(result) {
                val id = call.argument<Int>("id")?.toLong() ?: error("id is required")
                runBlocking { reading().removeBookmark(id) }
                null
            }
            "readingNotes" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { reading().notes(id) }.map {
                    mapOf("id" to it.id, "page" to it.pageIndex, "text" to it.note)
                }
            }
            "readingAddNote" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val page = call.argument<Int>("page") ?: 0
                val text = call.argument<String>("text") ?: error("text is required")
                runBlocking { reading().addNote(id, page, text) }
            }
            "readingRemoveNote" -> runLibrary(result) {
                val id = call.argument<Int>("id")?.toLong() ?: error("id is required")
                runBlocking { reading().removeNote(id) }
                null
            }
            "readingQuotes" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { reading().quotes(id) }.map {
                    mapOf("id" to it.id, "page" to it.pageIndex, "quote" to it.quote)
                }
            }
            "readingAddQuote" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val page = call.argument<Int>("page") ?: 0
                val quote = call.argument<String>("quote") ?: error("quote is required")
                runBlocking { reading().addQuote(id, page, quote) }
            }
            "libraryBackup" -> runLibrary(result) {
                val db = database ?: BilanPdfDatabase.build(appContext).also { database = it }
                val destination = File(
                    appContext.filesDir,
                    "bilanpdf-backup-${System.currentTimeMillis()}.db"
                )
                runBlocking { DatabaseBackup(appContext).export(db, Uri.fromFile(destination)) }
                destination.absolutePath
            }
            "libraryRestore" -> runLibrary(result) {
                val db = database ?: BilanPdfDatabase.build(appContext).also { database = it }
                val path = call.argument<String>("path") ?: error("path is required")
                val backup = DatabaseBackup(appContext)
                val info = runBlocking {
                    backup.prepareRestore(db, Uri.fromFile(File(path)))
                } ?: error("The selected file is not a valid BilanPDF backup")
                if (!backup.commitPendingRestore()) error("Cannot stage the restore")
                mapOf(
                    "documents" to info.documents,
                    "locations" to info.locations,
                    "schemaVersion" to info.schemaVersion
                )
            }
            "libraryFavorites" -> runLibrary(result) {
                runBlocking { library().listFavorites() }.map { it.toMap() }
            }
            "libraryDocument" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { library().document(id) }?.toMap()
            }
            "librarySearch" -> runLibrary(result) {
                val query = call.argument<String>("query") ?: error("query is required")
                val limit = call.argument<Int>("limit") ?: 20
                runBlocking { library().searchDocuments(query, limit) }.map { it.toMap() }
            }
            "libraryDocumentsWithTag" -> runLibrary(result) {
                val id = call.argument<Int>("tagId")?.toLong() ?: error("tagId is required")
                runBlocking { library().documentsWithTag(id) }.map { it.toMap() }
            }
            "libraryAddFolder" -> runLibrary(result) {
                val raw = call.argument<String>("uri") ?: error("uri is required")
                val parsed = Uri.parse(raw)
                val uri = if (parsed.scheme == null) Uri.fromFile(java.io.File(raw)) else parsed
                val scan = runBlocking { library().addFolder(uri) }
                mapOf(
                    "discovered" to scan.discovered,
                    "added" to scan.added,
                    "skipped" to scan.skipped,
                    "failed" to scan.failed
                )
            }
            "libraryRelink" -> runLibrary(result) {
                val id = call.argument<Int>("locationId")?.toLong() ?: error("locationId is required")
                val raw = call.argument<String>("uri") ?: error("uri is required")
                val parsed = Uri.parse(raw)
                val uri = if (parsed.scheme == null) Uri.fromFile(java.io.File(raw)) else parsed
                runBlocking { library().relinkLocation(id, uri) }
            }
            "libraryDeleteOriginal" -> runLibrary(result) {
                val id = call.argument<Int>("locationId")?.toLong() ?: error("locationId is required")
                runBlocking { library().deleteOriginal(id) }
            }
            "libraryUpdatePageCount" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val pageCount = call.argument<Int>("pageCount") ?: 0
                runBlocking { library().updatePageCount(id, pageCount) }
                null
            }
            "readingProgress" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { reading().progress(id) }?.let {
                    mapOf(
                        "page" to it.pageIndex,
                        "zoom" to it.zoom,
                        "displayMode" to it.displayMode
                    )
                }
            }
            "readingSaveProgress" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                val page = call.argument<Int>("page") ?: 0
                val zoom = (call.argument<Double>("zoom") ?: 1.0).toFloat()
                val mode = call.argument<String>("displayMode") ?: "vertical"
                runBlocking { reading().saveProgress(id, page, 0, zoom, mode) }
                null
            }
            "readingClearProgress" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { reading().clearProgress(id) }
                null
            }
            "readingSearchNotes" -> runLibrary(result) {
                val query = call.argument<String>("query") ?: error("query is required")
                val limit = call.argument<Int>("limit") ?: 20
                runBlocking { reading().searchNotes(query, limit) }.map {
                    mapOf("id" to it.id, "page" to it.pageIndex, "text" to it.note)
                }
            }
            "readingAnnotations" -> runLibrary(result) {
                val id = call.argument<Int>("documentId")?.toLong() ?: error("documentId is required")
                runBlocking { reading().annotations(id) }.map {
                    mapOf(
                        "id" to it.annotation.id,
                        "page" to it.annotation.pageIndex,
                        "type" to it.annotation.type.name,
                        "color" to it.annotation.color,
                        "contents" to it.annotation.contents,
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
            "readingRemoveAnnotation" -> runLibrary(result) {
                val id = call.argument<String>("id") ?: error("id is required")
                runBlocking { reading().removeAnnotation(id) }
                null
            }
            else -> return false
        }
        return true
    }

    private fun runLibrary(result: MethodChannel.Result, block: () -> Any?) {
        libraryExecutor.execute {
            try {
                val value = block()
                mainHandler.post { result.success(value) }
            } catch (t: Throwable) {
                mainHandler.post { result.error("library_failed", t.message, null) }
            }
        }
    }

    private fun library(): LibraryRepository {
        library?.let { return it }
        val db = database ?: BilanPdfDatabase.build(appContext).also { database = it }
        return LibraryRepository(db.libraryDao(), appContext.contentResolver)
            .also { library = it }
    }

    private fun reading(): ReadingRepository {
        readingRepository?.let { return it }
        val db = database ?: BilanPdfDatabase.build(appContext).also { database = it }
        return ReadingRepository(db.readingDao()).also { readingRepository = it }
    }

    private fun DocumentWithLocations.toMap(): Map<String, Any?> = mapOf(
        "id" to document.id,
        "title" to document.title,
        "favorite" to document.isFavorite,
        "pageCount" to document.pageCount,
        "updatedAt" to document.updatedAt,
        "locations" to locations.map {
            mapOf(
                "id" to it.id,
                "uri" to it.uri,
                "displayName" to it.displayName,
                "sizeBytes" to it.sizeBytes,
                "accessState" to it.accessState.name
            )
        }
    )

    companion object {
        const val CHANNEL = "bilanpdf_flutter"
        const val VIEW_TYPE = "bilanpdf_view"
    }
}

package com.bilandesign.bilanpdf.java

import android.content.Context
import android.graphics.RectF
import android.net.Uri
import com.bilandesign.bilanpdf.annotations.AnnotationExporter
import com.bilandesign.bilanpdf.annotations.AnnotationImporter
import com.bilandesign.bilanpdf.annotations.PdfAnnotation
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.export.DocumentExporter
import com.bilandesign.bilanpdf.search.PdfBoxTextExtractor
import com.bilandesign.bilanpdf.search.SearchRepository
import com.bilandesign.bilanpdf.signatures.PdfSignatureInfo
import com.bilandesign.bilanpdf.signatures.PdfSignatureOptions
import com.bilandesign.bilanpdf.signatures.PdfSignatureVerifier
import com.bilandesign.bilanpdf.signatures.PdfSigner
import com.bilandesign.bilanpdf.signatures.SignerCredentials
import com.bilandesign.bilanpdf.storage.BilanPdfDatabase
import com.bilandesign.bilanpdf.storage.db.DocumentWithLocations
import com.bilandesign.bilanpdf.storage.db.DocumentTextDao
import com.bilandesign.bilanpdf.storage.db.SearchHit
import com.bilandesign.bilanpdf.storage.db.entity.BookmarkEntity
import com.bilandesign.bilanpdf.storage.db.entity.FolderEntity
import com.bilandesign.bilanpdf.storage.db.entity.PrivateNoteEntity
import com.bilandesign.bilanpdf.storage.db.entity.ReadingProgressEntity
import com.bilandesign.bilanpdf.storage.db.entity.TagEntity
import com.bilandesign.bilanpdf.storage.model.AccessState
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.AnnotationWithRects
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.bilandesign.bilanpdf.storage.repository.AddDocumentResult
import com.bilandesign.bilanpdf.storage.repository.FolderScanResult
import com.bilandesign.bilanpdf.storage.repository.LibraryRepository
import com.bilandesign.bilanpdf.storage.repository.LibraryStatistics
import com.bilandesign.bilanpdf.storage.repository.ReadingRepository
import com.bilandesign.bilanpdf.storage.repository.ReadingStatistics
import com.bilandesign.bilanpdf.tools.PdfAttachment
import com.bilandesign.bilanpdf.tools.PdfAttachmentInput
import com.bilandesign.bilanpdf.tools.PdfDocumentComparison
import com.bilandesign.bilanpdf.tools.PdfDocumentInspection
import com.bilandesign.bilanpdf.tools.PdfDocumentVisualDiff
import com.bilandesign.bilanpdf.tools.PdfEditResult
import com.bilandesign.bilanpdf.tools.PdfFormDataFormat
import com.bilandesign.bilanpdf.tools.PdfNupOptions
import com.bilandesign.bilanpdf.tools.PdfPreflightReport
import com.bilandesign.bilanpdf.tools.PdfResourceLimits
import com.bilandesign.bilanpdf.tools.PdfTextDiffReport
import com.bilandesign.bilanpdf.tools.PdfVisualDiffOptions
import com.bilandesign.bilanpdf.tools.PdfAProfile
import com.bilandesign.bilanpdf.tools.PdfAPreparationResult
import com.bilandesign.bilanpdf.tools.PdfCheckBoxWidget
import com.bilandesign.bilanpdf.tools.PdfChoiceWidget
import com.bilandesign.bilanpdf.tools.PdfCropMargins
import com.bilandesign.bilanpdf.tools.PdfExtractedImage
import com.bilandesign.bilanpdf.tools.PdfFormField
import com.bilandesign.bilanpdf.tools.PdfImageSlot
import com.bilandesign.bilanpdf.tools.PdfRadioGroupWidget
import com.bilandesign.bilanpdf.tools.PdfStampPlacement
import com.bilandesign.bilanpdf.tools.PdfTextWidget
import com.bilandesign.bilanpdf.tools.PdfTools
import com.bilandesign.bilanpdf.tools.DocumentEditSession
import com.bilandesign.bilanpdf.tools.RedactionMode
import com.bilandesign.bilanpdf.viewer.BilanPdfPageView
import com.bilandesign.bilanpdf.viewer.PageAnnotationMark
import com.bilandesign.bilanpdf.viewer.PageTextRun
import kotlinx.coroutines.runBlocking
import java.security.cert.X509Certificate
import java.util.function.BiConsumer
import java.util.function.Consumer
import java.util.function.IntConsumer

/**
 * Blocking, Java-friendly facade over [PdfTools].
 *
 * Every method blocks the calling thread until the operation finishes, so
 * call it from a background thread on Android (never the main thread).
 */
class PdfToolsJava @JvmOverloads constructor(
    context: Context,
    limits: PdfResourceLimits = PdfResourceLimits()
) {

    private val tools = PdfTools(context, limits)

    /**
     * Applies the operations performed by [block] on a working copy and writes
     * the result to [destination] only if the whole block succeeds.
     */
    fun edit(
        source: Uri,
        destination: Uri,
        password: String?,
        block: Consumer<DocumentEditSession>
    ): PdfEditResult = blocking {
        tools.edit(source, destination, password) { block.accept(this) }
    }

    fun merge(sources: List<Uri>, destination: Uri) =
        blocking { tools.merge(sources, destination) }

    fun extractPages(source: Uri, pages: List<Int>, destination: Uri) =
        blocking { tools.extractPages(source, pages, destination) }

    fun removePages(source: Uri, pages: List<Int>, destination: Uri) =
        blocking { tools.removePages(source, pages, destination) }

    fun reorderPages(source: Uri, order: List<Int>, destination: Uri) =
        blocking { tools.reorderPages(source, order, destination) }

    fun insertPages(source: Uri, other: Uri, atIndex: Int, destination: Uri) =
        blocking { tools.insertPages(source, other, atIndex, destination) }

    fun cropPages(
        source: Uri,
        pages: List<Int>,
        margins: PdfCropMargins,
        destination: Uri
    ) = blocking { tools.cropPages(source, pages, margins, destination) }

    @JvmOverloads
    fun setMetadata(
        source: Uri,
        destination: Uri,
        title: String? = null,
        author: String? = null,
        subject: String? = null,
        keywords: String? = null,
        creator: String? = null,
        producer: String? = null
    ) = blocking {
        tools.setMetadata(
            source,
            destination,
            title,
            author,
            subject,
            keywords,
            creator,
            producer
        )
    }

    fun rotatePages(source: Uri, pages: List<Int>, rotation: Int, destination: Uri) =
        blocking { tools.rotatePages(source, pages, rotation, destination) }

    @JvmOverloads
    fun addPageNumbers(source: Uri, destination: Uri, startAt: Int = 1, fontSize: Float = 10f) =
        blocking { tools.addPageNumbers(source, destination, startAt, fontSize) }

    @JvmOverloads
    fun addWatermark(source: Uri, destination: Uri, text: String, fontSize: Float = 48f) =
        blocking { tools.addWatermark(source, destination, text, fontSize) }

    @JvmOverloads
    fun nUp(
        source: Uri,
        destination: Uri,
        options: PdfNupOptions = PdfNupOptions(),
        password: String? = null
    ) = blocking { tools.nUp(source, destination, options, password) }

    @JvmOverloads
    fun compareText(
        left: Uri,
        right: Uri,
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfDocumentComparison = blocking {
        tools.compareText(left, right, leftPassword, rightPassword)
    }

    @JvmOverloads
    fun preflight(source: Uri, password: String? = null): PdfPreflightReport = blocking {
        tools.preflight(source, password)
    }

    fun inspect(source: Uri, password: String? = null): PdfDocumentInspection = blocking {
        tools.inspect(source, password)
    }

    fun diffText(
        left: Uri,
        right: Uri,
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfTextDiffReport = blocking {
        tools.diffText(left, right, leftPassword, rightPassword)
    }

    fun exportFormData(
        source: Uri,
        destination: Uri,
        format: PdfFormDataFormat = PdfFormDataFormat.XFDF,
        password: String? = null
    ): Int = blocking {
        tools.exportFormData(source, destination, format, password)
    }

    fun importFormData(
        source: Uri,
        formData: Uri,
        destination: Uri,
        format: PdfFormDataFormat = PdfFormDataFormat.XFDF,
        password: String? = null
    ): Int = blocking {
        tools.importFormData(source, formData, destination, format, password)
    }

    @JvmOverloads
    fun visualDiff(
        left: Uri,
        right: Uri,
        options: PdfVisualDiffOptions = PdfVisualDiffOptions(),
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfDocumentVisualDiff = blocking {
        tools.visualDiff(left, right, options, leftPassword, rightPassword)
    }

    @JvmOverloads
    fun listAttachments(source: Uri, password: String? = null): List<PdfAttachment> =
        blocking { tools.listAttachments(source, password) }

    @JvmOverloads
    fun addAttachments(
        source: Uri,
        destination: Uri,
        attachments: List<PdfAttachmentInput>,
        password: String? = null
    ) = blocking { tools.addAttachments(source, destination, attachments, password) }

    @JvmOverloads
    fun extractAttachment(
        source: Uri,
        name: String,
        destination: Uri,
        password: String? = null
    ) = blocking { tools.extractAttachment(source, name, destination, password) }

    @JvmOverloads
    fun preparePdfA(
        source: Uri,
        destination: Uri,
        profile: PdfAProfile = PdfAProfile.PDF_A_2B,
        title: String? = null,
        password: String? = null,
        claimConformance: Boolean = false
    ): PdfAPreparationResult = blocking {
        tools.preparePdfA(source, destination, profile, title, password, claimConformance)
    }

    @JvmOverloads
    fun optimizePdf(
        source: Uri,
        destination: Uri,
        maxImageDimension: Int = 1600,
        jpegQuality: Int = 75,
        password: String? = null
    ): Int = blocking {
        tools.optimizePdf(source, destination, maxImageDimension, jpegQuality, password)
    }

    fun protectWithPassword(source: Uri, destination: Uri, password: String) =
        blocking { tools.protectWithPassword(source, destination, password) }

    fun removePassword(source: Uri, password: String, destination: Uri) =
        blocking { tools.removePassword(source, password, destination) }

    fun imagesToPdf(images: List<Uri>, destination: Uri) =
        blocking { tools.imagesToPdf(images, destination) }

    fun stampImage(source: Uri, image: Uri, placement: PdfStampPlacement, destination: Uri) =
        blocking { tools.stampImage(source, image, placement, destination) }

    fun extractText(source: Uri): String = blocking { tools.extractText(source) }

    @JvmOverloads
    fun formFields(source: Uri, password: String? = null): List<PdfFormField> =
        blocking { tools.formFields(source, password) }

    @JvmOverloads
    fun fillForm(
        source: Uri,
        values: Map<String, String>,
        destination: Uri,
        password: String? = null
    ) = blocking { tools.fillForm(source, values, destination, password) }

    fun addTextField(source: Uri, field: PdfTextWidget, destination: Uri) =
        blocking { tools.addTextField(source, field, destination) }

    fun addCheckBox(source: Uri, field: PdfCheckBoxWidget, destination: Uri) =
        blocking { tools.addCheckBox(source, field, destination) }

    fun addChoiceField(source: Uri, field: PdfChoiceWidget, destination: Uri) =
        blocking { tools.addChoiceField(source, field, destination) }

    fun addRadioGroup(source: Uri, field: PdfRadioGroupWidget, destination: Uri) =
        blocking { tools.addRadioGroup(source, field, destination) }

    fun flattenForm(source: Uri, destination: Uri): Int =
        blocking { tools.flattenForm(source, destination) }

    @JvmOverloads
    fun redact(
        source: Uri,
        regionsByPage: Map<Int, List<RectF>>,
        destination: Uri,
        password: String? = null,
        dpi: Int = 200
    ) = blocking {
        tools.redact(source, regionsByPage, destination, password, dpi)
    }

    @JvmOverloads
    fun redact(
        source: Uri,
        regionsByPage: Map<Int, List<RectF>>,
        destination: Uri,
        mode: RedactionMode,
        password: String? = null,
        dpi: Int = 200
    ) = blocking {
        tools.redact(source, regionsByPage, destination, mode, password, dpi)
    }

    fun extractImages(
        source: Uri,
        destination: (PdfImageSlot) -> Uri?
    ): List<PdfExtractedImage> = blocking { tools.extractImages(source, destination) }

    @JvmOverloads
    fun compressPdf(
        source: Uri,
        destination: Uri,
        maxImageDimension: Int = 1600,
        jpegQuality: Int = 75
    ): Int = blocking {
        tools.compressPdf(source, destination, maxImageDimension, jpegQuality)
    }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}

/**
 * Blocking, Java-friendly facade over [SearchRepository].
 *
 * Call from a background thread; indexing reads the whole PDF.
 */
class SearchJava(context: Context, dao: DocumentTextDao) {

    private val repository = SearchRepository(dao, PdfBoxTextExtractor(context))

    fun indexDocument(documentId: Long, uri: Uri): IndexSummary =
        blocking { repository.indexDocument(documentId, uri) }
            .let { IndexSummary(it.pageCount, it.pagesWithText) }

    @JvmOverloads
    fun search(query: String, limit: Int = 50): List<SearchHit> =
        blocking { repository.search(query, limit) }

    @JvmOverloads
    fun searchInDocument(documentId: Long, query: String, limit: Int = 50): List<SearchHit> =
        blocking { repository.searchInDocument(documentId, query, limit) }

    fun isIndexed(documentId: Long): Boolean = blocking { repository.isIndexed(documentId) }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}

/** Java-readable summary of an indexed document. */
data class IndexSummary(val pageCount: Int, val pagesWithText: Int)

/**
 * Blocking, Java-friendly facade over [PdfSigner] and
 * [PdfSignatureVerifier].
 *
 * Call from a background thread: signing reads the whole PDF.
 */
class PdfSignerJava {

    /**
     * Signs [input] into [output] with a PKCS#12 keystore.
     *
     * @return details of the new signature.
     */
    @JvmOverloads
    fun sign(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        keystore: java.io.InputStream,
        password: CharArray,
        options: PdfSignatureOptions = PdfSignatureOptions()
    ): PdfSignatureInfo {
        val credentials = SignerCredentials.fromPkcs12(keystore, password)
        return PdfSigner.sign(input, output, credentials, options)
    }

    /**
     * Verifies every signature of [pdf]; [trustedRoots] may be empty when only
     * the cryptographic validity matters.
     */
    @JvmOverloads
    fun verifyAll(
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate> = emptySet()
    ): List<PdfSignatureInfo> = PdfSignatureVerifier.verifyAll(pdf, trustedRoots)

    /** Verifies the last signature of [pdf]. */
    @JvmOverloads
    fun verifyLast(
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate> = emptySet()
    ): PdfSignatureInfo = PdfSignatureVerifier.verifyLast(pdf, trustedRoots)
}

/**
 * Blocking, Java-friendly facade over [DocumentExporter].
 *
 * Writes text, Markdown, page images and annotations to any destination URI.
 */
class DocumentExporterJava(context: Context) {

    private val exporter = DocumentExporter(context)

    fun exportText(source: Uri, destination: Uri) =
        blocking { exporter.exportText(source, destination) }

    fun exportMarkdown(markdown: String, destination: Uri) =
        blocking { exporter.exportMarkdown(markdown, destination) }

    /** Exports extracted text as a UTF-8 HTML document. */
    @JvmOverloads
    fun exportHtml(source: Uri, destination: Uri, title: String? = null): Int =
        blocking { exporter.exportHtml(source, destination, title) }

    /** Converts a PDF to an editable Word document; returns the paragraph count. */
    @JvmOverloads
    fun exportDocx(source: Uri, destination: Uri, title: String? = null): Int =
        blocking { exporter.exportDocx(source, destination, title) }

    @JvmOverloads
    fun exportPageImage(
        document: com.bilandesign.bilanpdf.BilanPdfDocument,
        pageIndex: Int,
        width: Int,
        destination: Uri
    ): Int = blocking { exporter.exportPageImage(document, pageIndex, width, destination) }

    fun exportAnnotations(
        source: Uri,
        annotations: List<com.bilandesign.bilanpdf.annotations.PdfAnnotation>,
        destination: Uri
    ) = blocking { exporter.exportAnnotations(source, annotations, destination) }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}

/**
 * Blocking, Java-friendly facade over [LibraryRepository].
 *
 * Build the database once (`BilanPdfDatabase.build(context)`) and pass it in;
 * call from a background thread.
 */
class LibraryJava(context: Context, database: BilanPdfDatabase) {

    private val repository = LibraryRepository(database.libraryDao(), context.contentResolver)

    @JvmOverloads
    fun addDocument(uri: Uri, folderId: Long? = null): AddDocumentResult? =
        blocking { repository.addDocument(uri, folderId) }

    fun addFolder(treeUri: Uri): FolderScanResult = blocking { repository.addFolder(treeUri) }

    fun listDocuments(): List<DocumentWithLocations> = blocking { repository.listDocuments() }

    fun listFavorites(): List<DocumentWithLocations> = blocking { repository.listFavorites() }

    @JvmOverloads
    fun searchDocuments(query: String, limit: Int = 20): List<DocumentWithLocations> =
        blocking { repository.searchDocuments(query, limit) }

    fun document(documentId: Long): DocumentWithLocations? = blocking { repository.document(documentId) }

    fun documentCount(): Int = blocking { repository.documentCount() }

    fun setFavorite(documentId: Long, favorite: Boolean) =
        blocking { repository.setFavorite(documentId, favorite) }

    fun renameDocument(documentId: Long, title: String) =
        blocking { repository.renameDocument(documentId, title) }

    fun updatePageCount(documentId: Long, pageCount: Int) =
        blocking { repository.updatePageCount(documentId, pageCount) }

    fun removeLocation(locationId: Long): Boolean = blocking { repository.removeLocation(locationId) }

    fun deleteOriginal(locationId: Long): Boolean = blocking { repository.deleteOriginal(locationId) }

    fun relinkLocation(locationId: Long, uri: Uri): Boolean =
        blocking { repository.relinkLocation(locationId, uri) }

    fun markAccessState(uri: Uri, state: AccessState) =
        blocking { repository.markAccessState(uri, state) }

    fun addTag(documentId: Long, name: String): TagEntity =
        blocking { repository.addTag(documentId, name) }

    fun removeTag(documentId: Long, tagId: Long) = blocking { repository.removeTag(documentId, tagId) }

    fun tags(documentId: Long): List<TagEntity> = blocking { repository.tags(documentId) }

    fun allTags(): List<TagEntity> = blocking { repository.allTags() }

    fun documentsWithTag(tagId: Long): List<DocumentWithLocations> =
        blocking { repository.documentsWithTag(tagId) }

    fun folders(): List<FolderEntity> = blocking { repository.folders() }

    fun removeFolder(folderId: Long) = blocking { repository.removeFolder(folderId) }

    fun statistics(): LibraryStatistics = blocking { repository.statistics() }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}

/** Blocking, Java-friendly facade over [ReadingRepository]. */
class ReadingJava(database: BilanPdfDatabase) {

    private val repository = ReadingRepository(database.readingDao())

    @JvmOverloads
    fun addBookmark(documentId: Long, pageIndex: Int, label: String? = null): Long =
        blocking { repository.addBookmark(documentId, pageIndex, label) }

    fun bookmarks(documentId: Long): List<BookmarkEntity> = blocking { repository.bookmarks(documentId) }

    fun removeBookmark(id: Long) = blocking { repository.removeBookmark(id) }

    @JvmOverloads
    fun addNote(documentId: Long, pageIndex: Int, note: String, quote: String? = null): Long =
        blocking { repository.addNote(documentId, pageIndex, note, quote) }

    fun notes(documentId: Long): List<PrivateNoteEntity> = blocking { repository.notes(documentId) }

    @JvmOverloads
    fun searchNotes(query: String, limit: Int = 20): List<PrivateNoteEntity> =
        blocking { repository.searchNotes(query, limit) }

    fun removeNote(id: Long) = blocking { repository.removeNote(id) }

    fun addQuote(documentId: Long, pageIndex: Int, quote: String): Long =
        blocking { repository.addQuote(documentId, pageIndex, quote) }

    fun quotes(documentId: Long): List<PrivateNoteEntity> = blocking { repository.quotes(documentId) }

    @JvmOverloads
    fun saveProgress(
        documentId: Long,
        pageIndex: Int,
        scrollY: Int = 0,
        zoom: Float = 1f,
        displayMode: String = "vertical"
    ) = blocking { repository.saveProgress(documentId, pageIndex, scrollY, zoom, displayMode) }

    fun progress(documentId: Long): ReadingProgressEntity? = blocking { repository.progress(documentId) }

    fun clearProgress(documentId: Long) = blocking { repository.clearProgress(documentId) }

    @JvmOverloads
    fun addAnnotation(
        documentId: Long,
        pageIndex: Int,
        type: AnnotationType,
        color: Int,
        rects: List<NormalizedRect>,
        contents: String? = null,
        id: String? = null
    ): AnnotationWithRects = blocking {
        if (id == null) {
            repository.addAnnotation(documentId, pageIndex, type, color, rects, contents)
        } else {
            repository.addAnnotation(documentId, pageIndex, type, color, rects, contents, id)
        }
    }

    fun annotations(documentId: Long): List<AnnotationWithRects> =
        blocking { repository.annotations(documentId) }

    fun removeAnnotation(id: String) = blocking { repository.removeAnnotation(id) }

    fun statistics(): ReadingStatistics = blocking { repository.statistics() }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}

/** Blocking, Java-friendly facade over the annotation exporter/importer. */
class AnnotationsJava(context: Context) {

    private val exporter = AnnotationExporter(context)
    private val importer = AnnotationImporter(context)

    fun export(source: Uri, annotations: List<PdfAnnotation>, destination: Uri) =
        runBlocking { exporter.export(source, annotations, destination) }

    fun importAnnotations(source: Uri): List<PdfAnnotation> = runBlocking { importer.import(source) }
}

/**
 * Adapters that turn Kotlin function properties of [BilanPdfPageView] into
 * standard Java functional interfaces, so Java callers do not have to return
 * `kotlin.Unit`.
 */
object JavaPdfViewListeners {

    @JvmStatic
    fun onPageRendered(view: BilanPdfPageView, listener: IntConsumer?) {
        view.onPageRendered = listener?.let { callback -> { page: Int -> callback.accept(page) } }
    }

    @JvmStatic
    fun onError(view: BilanPdfPageView, listener: Consumer<Throwable>?) {
        view.onError = listener?.let { callback -> { error -> callback.accept(error) } }
    }

    @JvmStatic
    fun onLinkTapped(view: BilanPdfPageView, listener: BiConsumer<Int, PdfLink>?) {
        view.onLinkTapped = listener?.let { callback ->
            { page, link -> callback.accept(page, link) }
        }
    }

    @JvmStatic
    fun onTextSelected(view: BilanPdfPageView, listener: BiConsumer<Int, List<PageTextRun>>?) {
        view.onTextSelected = listener?.let { callback ->
            { page, runs -> callback.accept(page, runs) }
        }
    }

    @JvmStatic
    fun onHighlightAdded(view: BilanPdfPageView, listener: BiConsumer<Int, PageAnnotationMark>?) {
        view.onHighlightAdded = listener?.let { callback ->
            { page, mark -> callback.accept(page, mark) }
        }
    }
}

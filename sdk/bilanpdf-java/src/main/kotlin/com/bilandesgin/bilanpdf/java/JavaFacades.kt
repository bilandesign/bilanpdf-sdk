package com.bilandesgin.bilanpdf.java

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.export.DocumentExporter
import com.bilandesgin.bilanpdf.search.PdfBoxTextExtractor
import com.bilandesgin.bilanpdf.search.SearchRepository
import com.bilandesgin.bilanpdf.signatures.PdfSignatureInfo
import com.bilandesgin.bilanpdf.signatures.PdfSignatureOptions
import com.bilandesgin.bilanpdf.signatures.PdfSignatureVerifier
import com.bilandesgin.bilanpdf.signatures.PdfSigner
import com.bilandesgin.bilanpdf.signatures.SignerCredentials
import com.bilandesgin.bilanpdf.storage.db.DocumentTextDao
import com.bilandesgin.bilanpdf.storage.db.SearchHit
import com.bilandesgin.bilanpdf.tools.PdfCheckBoxWidget
import com.bilandesgin.bilanpdf.tools.PdfChoiceWidget
import com.bilandesgin.bilanpdf.tools.PdfExtractedImage
import com.bilandesgin.bilanpdf.tools.PdfFormField
import com.bilandesgin.bilanpdf.tools.PdfImageSlot
import com.bilandesgin.bilanpdf.tools.PdfStampPlacement
import com.bilandesgin.bilanpdf.tools.PdfTextWidget
import com.bilandesgin.bilanpdf.tools.PdfTools
import kotlinx.coroutines.runBlocking
import java.security.cert.X509Certificate

/**
 * Blocking, Java-friendly facade over [PdfTools].
 *
 * Every method blocks the calling thread until the operation finishes, so
 * call it from a background thread on Android (never the main thread).
 */
class PdfToolsJava(context: Context) {

    private val tools = PdfTools(context)

    fun merge(sources: List<Uri>, destination: Uri) =
        blocking { tools.merge(sources, destination) }

    fun extractPages(source: Uri, pages: List<Int>, destination: Uri) =
        blocking { tools.extractPages(source, pages, destination) }

    fun removePages(source: Uri, pages: List<Int>, destination: Uri) =
        blocking { tools.removePages(source, pages, destination) }

    fun reorderPages(source: Uri, order: List<Int>, destination: Uri) =
        blocking { tools.reorderPages(source, order, destination) }

    fun rotatePages(source: Uri, pages: List<Int>, rotation: Int, destination: Uri) =
        blocking { tools.rotatePages(source, pages, rotation, destination) }

    @JvmOverloads
    fun addPageNumbers(source: Uri, destination: Uri, startAt: Int = 1, fontSize: Float = 10f) =
        blocking { tools.addPageNumbers(source, destination, startAt, fontSize) }

    @JvmOverloads
    fun addWatermark(source: Uri, destination: Uri, text: String, fontSize: Float = 48f) =
        blocking { tools.addWatermark(source, destination, text, fontSize) }

    fun protectWithPassword(source: Uri, destination: Uri, password: String) =
        blocking { tools.protectWithPassword(source, destination, password) }

    fun removePassword(source: Uri, password: String, destination: Uri) =
        blocking { tools.removePassword(source, password, destination) }

    fun imagesToPdf(images: List<Uri>, destination: Uri) =
        blocking { tools.imagesToPdf(images, destination) }

    fun stampImage(source: Uri, image: Uri, placement: PdfStampPlacement, destination: Uri) =
        blocking { tools.stampImage(source, image, placement, destination) }

    fun extractText(source: Uri): String = blocking { tools.extractText(source) }

    fun formFields(source: Uri): List<PdfFormField> = blocking { tools.formFields(source) }

    fun fillForm(source: Uri, values: Map<String, String>, destination: Uri) =
        blocking { tools.fillForm(source, values, destination) }

    fun addTextField(source: Uri, field: PdfTextWidget, destination: Uri) =
        blocking { tools.addTextField(source, field, destination) }

    fun addCheckBox(source: Uri, field: PdfCheckBoxWidget, destination: Uri) =
        blocking { tools.addCheckBox(source, field, destination) }

    fun addChoiceField(source: Uri, field: PdfChoiceWidget, destination: Uri) =
        blocking { tools.addChoiceField(source, field, destination) }

    fun flattenForm(source: Uri, destination: Uri): Int =
        blocking { tools.flattenForm(source, destination) }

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

    /** Converts a PDF to an editable Word document; returns the paragraph count. */
    @JvmOverloads
    fun exportDocx(source: Uri, destination: Uri, title: String? = null): Int =
        blocking { exporter.exportDocx(source, destination, title) }

    @JvmOverloads
    fun exportPageImage(
        document: com.bilandesgin.bilanpdf.BilanPdfDocument,
        pageIndex: Int,
        width: Int,
        destination: Uri
    ): Int = blocking { exporter.exportPageImage(document, pageIndex, width, destination) }

    fun exportAnnotations(
        source: Uri,
        annotations: List<com.bilandesgin.bilanpdf.annotations.PdfAnnotation>,
        destination: Uri
    ) = blocking { exporter.exportAnnotations(source, annotations, destination) }

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { block() }
}

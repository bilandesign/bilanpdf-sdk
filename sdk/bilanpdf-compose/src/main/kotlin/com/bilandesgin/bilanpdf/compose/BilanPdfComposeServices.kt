package com.bilandesgin.bilanpdf.compose

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.annotations.AnnotationImporter
import com.bilandesgin.bilanpdf.annotations.PdfAnnotation
import com.bilandesgin.bilanpdf.export.DocumentExporter
import com.bilandesgin.bilanpdf.ocr.OcrPdfWriter
import com.bilandesgin.bilanpdf.ocr.OcrTextExtractor
import com.bilandesgin.bilanpdf.ocr.Tessdata
import com.bilandesgin.bilanpdf.search.ExtractedText
import com.bilandesgin.bilanpdf.signatures.PdfSignatureInfo
import com.bilandesgin.bilanpdf.signatures.PdfSignatureOptions
import com.bilandesgin.bilanpdf.signatures.PdfSignatureVerifier
import com.bilandesgin.bilanpdf.signatures.PdfSigner
import com.bilandesgin.bilanpdf.signatures.SignerCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.security.cert.X509Certificate

/** Compose-friendly facade over OCR extraction and searchable-PDF creation. */
class BilanPdfComposeOcr(context: Context) {

    private val appContext = context.applicationContext

    /**
     * Extracts text page by page, using OCR only on pages that have no text
     * layer. Blocks on large documents, so call it from a coroutine.
     */
    suspend fun extractText(
        uri: Uri,
        languages: List<String> = Tessdata.BUNDLED_LANGUAGES,
        onProgress: ((pageIndex: Int, pageCount: Int, usedOcr: Boolean) -> Unit)? = null
    ): ExtractedText = OcrTextExtractor(appContext, languages, onProgress = onProgress).extract(uri)

    /**
     * Writes a searchable copy of [source] with an invisible OCR text layer
     * on pages that have none.
     *
     * @return the number of pages that received an OCR text layer.
     */
    suspend fun makeSearchable(
        source: Uri,
        destination: Uri,
        languages: List<String> = Tessdata.BUNDLED_LANGUAGES,
        onProgress: ((pageIndex: Int, pageCount: Int, usedOcr: Boolean) -> Unit)? = null
    ): Int = OcrPdfWriter(
        appContext,
        languages = languages,
        onProgress = onProgress
    ).makeSearchable(source, destination)
}

/** Compose-friendly facade over [PdfSigner] and [PdfSignatureVerifier]. */
class BilanPdfComposeSigning {

    /**
     * Signs [input] into [output] and returns details of the new signature.
     * Runs on the IO dispatcher.
     */
    suspend fun sign(
        input: InputStream,
        output: OutputStream,
        credentials: SignerCredentials,
        options: PdfSignatureOptions = PdfSignatureOptions()
    ): PdfSignatureInfo = withContext(Dispatchers.IO) {
        PdfSigner.sign(input, output, credentials, options)
    }

    /**
     * Loads the first key entry of a PKCS#12 keystore and signs [input] into
     * [output]. Runs on the IO dispatcher.
     */
    suspend fun signWithPkcs12(
        input: InputStream,
        output: OutputStream,
        keystore: InputStream,
        password: CharArray,
        options: PdfSignatureOptions = PdfSignatureOptions()
    ): PdfSignatureInfo = withContext(Dispatchers.IO) {
        val credentials = SignerCredentials.fromPkcs12(keystore, password)
        PdfSigner.sign(input, output, credentials, options)
    }

    /** Verifies every signature in [pdf]; empty [trustedRoots] skips chain trust. */
    suspend fun verifyAll(
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate> = emptySet()
    ): List<PdfSignatureInfo> = withContext(Dispatchers.IO) {
        PdfSignatureVerifier.verifyAll(pdf, trustedRoots)
    }

    /** Verifies the last signature in [pdf]. */
    suspend fun verifyLast(
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate> = emptySet()
    ): PdfSignatureInfo = withContext(Dispatchers.IO) {
        PdfSignatureVerifier.verifyLast(pdf, trustedRoots)
    }
}

/** Compose-friendly facade over [DocumentExporter]. */
class BilanPdfComposeExport(context: Context) {

    private val exporter = DocumentExporter(context.applicationContext)
    private val appContext = context.applicationContext
    private val annotationImporter = AnnotationImporter(appContext)

    suspend fun exportText(source: Uri, destination: Uri) =
        exporter.exportText(source, destination)

    suspend fun exportMarkdown(markdown: String, destination: Uri) =
        exporter.exportMarkdown(markdown, destination)

    /** Exports extracted text as a text-oriented UTF-8 HTML document. */
    suspend fun exportHtml(
        source: Uri,
        destination: Uri,
        title: String? = null
    ): Int = exporter.exportHtml(source, destination, title)

    /**
     * Converts a PDF into an editable Word document and returns the number of
     * paragraphs written. Layout and images are not preserved.
     */
    suspend fun exportDocx(source: Uri, destination: Uri, title: String? = null): Int =
        exporter.exportDocx(source, destination, title)

    suspend fun exportPageImage(
        document: BilanPdfDocument,
        pageIndex: Int,
        width: Int,
        destination: Uri
    ): Int = exporter.exportPageImage(document, pageIndex, width, destination)

    suspend fun exportAnnotations(
        source: Uri,
        annotations: List<PdfAnnotation>,
        destination: Uri
    ) = exporter.exportAnnotations(source, annotations, destination)

    /** Reads the annotations embedded in [source] back into app models. */
    suspend fun importAnnotations(source: Uri): List<PdfAnnotation> =
        annotationImporter.import(source)
}

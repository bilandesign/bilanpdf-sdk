package com.bilandesign.bilanpdf.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.RectF
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.ResourceLimitExceededException
import com.bilandesign.bilanpdf.ocr.Tessdata
import com.bilandesign.bilanpdf.signatures.PdfSignatureOptions
import com.bilandesign.bilanpdf.signatures.SignerCredentials
import com.bilandesign.bilanpdf.storage.BilanPdfDatabase
import com.bilandesign.bilanpdf.storage.backup.DatabaseBackup
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.bilandesign.bilanpdf.tools.PdfCheckBoxWidget
import com.bilandesign.bilanpdf.tools.PdfChoiceWidget
import com.bilandesign.bilanpdf.tools.PdfCropMargins
import com.bilandesign.bilanpdf.tools.PdfRadioGroupWidget
import com.bilandesign.bilanpdf.tools.PdfResourceLimits
import com.bilandesign.bilanpdf.tools.PdfStampPlacement
import com.bilandesign.bilanpdf.tools.PdfTextWidget
import com.bilandesign.bilanpdf.tools.RedactionMode
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Date
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class BilanPdfComposeOperationsTest {

    private lateinit var context: Context
    private lateinit var sourceFile: File
    private lateinit var outputDir: File
    private lateinit var database: BilanPdfDatabase

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context)
        sourceFile = File(context.filesDir, "compose-ops-sample.pdf").apply {
            writeBytes(
                InstrumentationRegistry.getInstrumentation().context.assets
                    .open("sample.pdf")
                    .use { it.readBytes() }
            )
        }
        outputDir = File(context.filesDir, "compose-ops-${System.nanoTime()}").apply { mkdirs() }
        database = Room.inMemoryDatabaseBuilder(context, BilanPdfDatabase::class.java)
            .setDriver(BundledSQLiteDriver())
            .addCallback(com.bilandesign.bilanpdf.storage.db.SearchIndexCallback)
            .build()
    }

    @After
    fun tearDown() {
        database.close()
        sourceFile.delete()
        outputDir.deleteRecursively()
    }

    private fun output(name: String): Uri = Uri.fromFile(File(outputDir, name))

    private fun outputFile(uri: Uri): File = File(requireNotNull(uri.path))

    private fun pageText(file: File, pageNumber: Int): String =
        PDDocument.load(file).use { document ->
            PDFTextStripper().apply {
                startPage = pageNumber
                endPage = pageNumber
            }.getText(document)
        }

    private fun pngBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.drawText(
            "B",
            20f,
            60f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.RED
                textSize = 48f
            }
        )
        val bytes = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        bitmap.recycle()
        return bytes
    }

    private fun scannedPdf(name: String): File {
        val bitmap = Bitmap.createBitmap(1200, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.drawText(
            "HELLO WORLD",
            40f,
            200f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 120f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
        )
        val png = try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
        val file = File(outputDir, name)
        PDDocument().use { document ->
            val page = PDPage(PDRectangle(600f, 160f))
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(document, png, "scan")
            PDPageContentStream(document, page).use { stream ->
                stream.drawImage(image, 0f, 0f, 600f, 160f)
            }
            document.save(file)
        }
        return file
    }

    @Test
    fun toolsWrapPageEditingOperations() = runBlocking {
        val tools = BilanPdfComposeTools(context)
        val source = Uri.fromFile(sourceFile)
        assertTrue(tools.extractText(source).contains("Page 1"))

        val merged = output("merged.pdf")
        tools.merge(listOf(source, source), merged)
        PDDocument.load(outputFile(merged)).use { assertEquals(6, it.numberOfPages) }

        val extracted = output("extracted.pdf")
        tools.extractPages(source, listOf(2), extracted)
        PDDocument.load(outputFile(extracted)).use { assertEquals(1, it.numberOfPages) }
        assertTrue(pageText(outputFile(extracted), 1).contains("Page 3"))

        val removed = output("removed.pdf")
        tools.removePages(source, listOf(0), removed)
        PDDocument.load(outputFile(removed)).use { assertEquals(2, it.numberOfPages) }

        val reordered = output("reordered.pdf")
        tools.reorderPages(source, listOf(2, 1, 0), reordered)
        assertTrue(pageText(outputFile(reordered), 1).contains("Page 3"))

        val inserted = output("inserted.pdf")
        tools.insertPages(source, extracted, 1, inserted)
        PDDocument.load(outputFile(inserted)).use { assertEquals(4, it.numberOfPages) }

        val cropped = output("cropped.pdf")
        tools.cropPages(source, listOf(0), PdfCropMargins(0.1f, 0.1f, 0.1f, 0.1f), cropped)
        assertTrue(outputFile(cropped).length() > 0)

        val rotated = output("rotated.pdf")
        tools.rotatePages(source, listOf(0), 90, rotated)
        PDDocument.load(outputFile(rotated)).use { assertEquals(90, it.pages[0].rotation) }

        val metadata = output("metadata.pdf")
        tools.setMetadata(source, metadata, title = "Compose title", author = "Bilan")
        PDDocument.load(outputFile(metadata)).use { document ->
            assertEquals("Compose title", document.documentInformation.title)
            assertEquals("Bilan", document.documentInformation.author)
        }

        val numbered = output("numbered.pdf")
        tools.addPageNumbers(source, numbered, startAt = 1)
        assertTrue(pageText(outputFile(numbered), 1).contains("1 / 3"))

        val watermarked = output("watermarked.pdf")
        tools.addWatermark(source, watermarked, "BILANPDF", fontSize = 24f)
        assertTrue(outputFile(watermarked).length() > sourceFile.length())

        val protectedPdf = output("protected.pdf")
        tools.protectWithPassword(source, protectedPdf, "secret")
        PDDocument.load(outputFile(protectedPdf), "secret").use {
            assertEquals(3, it.numberOfPages)
        }
        val unlocked = output("unlocked.pdf")
        tools.removePassword(protectedPdf, "secret", unlocked)
        PDDocument.load(outputFile(unlocked)).use { assertEquals(3, it.numberOfPages) }

        val compressed = output("compressed.pdf")
        tools.compressPdf(source, compressed)
        assertTrue(outputFile(compressed).length() > 0)
        PDDocument.load(outputFile(compressed)).use { assertEquals(3, it.numberOfPages) }

        val pngFile = File(outputDir, "stamp.png").apply { writeBytes(pngBytes()) }
        val pngUri = Uri.fromFile(pngFile)
        val fromImages = output("from-images.pdf")
        tools.imagesToPdf(listOf(pngUri), fromImages)
        PDDocument.load(outputFile(fromImages)).use { assertEquals(1, it.numberOfPages) }
        val images = tools.extractImages(fromImages) { slot -> output("extracted-${slot.imageIndex}.png") }
        assertEquals(1, images.size)
        assertTrue(File(requireNotNull(images.first().destination.path)).length() > 0)

        val stamped = output("stamped.pdf")
        tools.stampImage(source, pngUri, PdfStampPlacement(0, 0.1f, 0.1f, 0.2f, 0.2f), stamped)
        assertTrue(outputFile(stamped).length() > 0)
    }

    @Test
    fun formsAndRedactionWorkThroughComposeWrappers() = runBlocking {
        val tools = BilanPdfComposeTools(context)
        val source = Uri.fromFile(sourceFile)

        val withText = output("form-text.pdf")
        tools.addTextField(
            source,
            PdfTextWidget(0, "fullName", 50f, 50f, 180f, 24f),
            withText
        )
        val withCheck = output("form-check.pdf")
        tools.addCheckBox(
            withText,
            PdfCheckBoxWidget(0, "agree", 50f, 90f, 18f, 18f),
            withCheck
        )
        val withChoice = output("form-choice.pdf")
        tools.addChoiceField(
            withCheck,
            PdfChoiceWidget(0, "country", 50f, 130f, 120f, 24f, listOf("AE", "FR", "US")),
            withChoice
        )
        val withRadio = output("form-radio.pdf")
        tools.addRadioGroup(
            withChoice,
            PdfRadioGroupWidget(0, "size", 50f, 180f, 16f, 16f, listOf("S", "M")),
            withRadio
        )

        val fields = tools.formFields(withRadio)
        assertTrue(fields.map { it.name }.containsAll(listOf("fullName", "agree", "country", "size")))
        assertEquals(listOf("AE", "FR", "US"), fields.first { it.name == "country" }.options)

        val filled = output("form-filled.pdf")
        tools.fillForm(withRadio, mapOf("fullName" to "Bilan Test"), filled)
        assertEquals(
            "Bilan Test",
            tools.formFields(filled).first { it.name == "fullName" }.value
        )

        val flattened = output("form-flattened.pdf")
        assertTrue(tools.flattenForm(filled, flattened) >= 1)
        assertTrue(tools.formFields(flattened).none { it.name == "fullName" })

        val redactedSecure = output("redacted-secure.pdf")
        tools.redact(
            source,
            mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.95f, 0.95f))),
            redactedSecure,
            mode = RedactionMode.SECURE,
            dpi = 144
        )
        PDDocument.load(outputFile(redactedSecure)).use { assertEquals(3, it.numberOfPages) }
        assertFalse(pageText(outputFile(redactedSecure), 1).contains("Page 1"))
        assertTrue(pageText(outputFile(redactedSecure), 2).contains("Page 2"))

        // Default mode is secure; explicit SECURE and default produce textless page 1.
        val redactedDefault = output("redacted-default.pdf")
        tools.redact(
            source,
            mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.95f, 0.95f))),
            redactedDefault
        )
        assertFalse(pageText(outputFile(redactedDefault), 1).contains("Page 1"))
    }

    @Test
    fun preflightInspectDiffFormDataAndLimitsWorkThroughComposeWrappers() = runBlocking {
        val tools = BilanPdfComposeTools(context)
        val source = Uri.fromFile(sourceFile)

        val preflight = tools.preflight(source)
        assertEquals(3, preflight.pageCount)

        val inspection = tools.inspect(source)
        assertEquals(3, inspection.pageCount)
        assertEquals(3, inspection.pages.size)

        val textDiff = tools.diffText(source, source)
        assertTrue(textDiff.identicalText)
        assertEquals(3, textDiff.leftPageCount)

        val visualDiff = tools.visualDiff(source, source)
        assertTrue(visualDiff.identical)
        assertEquals(3, visualDiff.leftPageCount)

        val withText = output("compose-extra-form-source.pdf")
        tools.addTextField(source, PdfTextWidget(0, "name", 50f, 50f, 180f, 24f), withText)
        val filled = output("compose-extra-form-filled.pdf")
        tools.fillForm(withText, mapOf("name" to "Bilan"), filled)
        val exported = output("compose-extra-form-data.xfdf")
        val exportedFields = tools.exportFormData(filled, exported)
        assertTrue(exportedFields >= 1)
        val imported = output("compose-extra-form-imported.pdf")
        val importedFields = tools.importFormData(withText, exported, imported)
        assertEquals(exportedFields, importedFields)
        assertEquals(
            "Bilan",
            tools.formFields(imported).first { it.name == "name" }.value
        )

        val limited = BilanPdfComposeTools(
            context,
            PdfResourceLimits(maxInputBytes = 128L)
        )
        val error = try {
            limited.extractText(source)
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertNotNull("expected ResourceLimitExceededException from custom limits", error)
        assertEquals("inputBytes", error!!.limitName)
    }

    @Test
    fun storageSearchLibraryReadingAndBackupWork() = runBlocking {
        val storage = BilanPdfComposeStorage(context, database)
        val source = Uri.fromFile(sourceFile)

        val added = storage.addDocument(source)
        assertNotNull(added)
        val documentId = added!!.documentId
        storage.setFavorite(documentId, true)
        assertTrue(storage.listDocuments().any { it.document.id == documentId })
        assertTrue(storage.listFavorites().any { it.document.id == documentId })
        assertTrue(storage.document(documentId) != null)
        assertEquals(1, storage.documentCount())

        val tag = storage.addTag(documentId, "compose")
        assertTrue(storage.tags(documentId).any { it.name == "compose" })
        assertTrue(storage.documentsWithTag(tag.id).any { it.document.id == documentId })
        storage.removeTag(documentId, tag.id)
        assertTrue(storage.tags(documentId).isEmpty())

        val indexed = storage.indexDocument(documentId, source)
        assertEquals(3, indexed.pageCount)
        assertEquals(3, indexed.pagesWithText)
        assertTrue(storage.isIndexed(documentId))
        val hits = storage.searchInDocument(documentId, "Page", limit = 10)
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { it.documentId == documentId })
        assertTrue(storage.search("Page").any { it.documentId == documentId })

        val bookmarkId = storage.addBookmark(documentId, 2, "chapter")
        assertTrue(storage.bookmarks(documentId).any { it.label == "chapter" })
        val noteId = storage.addNote(documentId, 1, "compose note", quote = "Page 2")
        assertTrue(storage.searchNotes("compose").any { it.id == noteId })
        storage.addQuote(documentId, 0, "quoted line")
        assertTrue(storage.quotes(documentId).any { it.quote == "quoted line" })
        storage.saveProgress(documentId, 2, zoom = 1.5f, displayMode = "horizontal")
        val progress = storage.progress(documentId)
        assertEquals(2, progress?.pageIndex)
        assertEquals("horizontal", progress?.displayMode)

        val annotation = storage.addAnnotation(
            documentId,
            1,
            AnnotationType.HIGHLIGHT,
            0xFFFFEB3B.toInt(),
            listOf(NormalizedRect(0.1f, 0.2f, 0.5f, 0.3f))
        )
        assertTrue(storage.annotations(documentId).any { it.annotation.id == annotation.annotation.id })
        storage.removeAnnotation(annotation.annotation.id)
        assertTrue(storage.annotations(documentId).isEmpty())

        storage.removeNote(noteId)
        storage.removeBookmark(bookmarkId)
        assertTrue(storage.bookmarks(documentId).isEmpty())
        assertTrue(storage.readingStatistics().let { it.bookmarkCount == 0 && it.noteCount == 0 })

        val backupUri = output("backup.db")
        val backupSize = storage.exportBackup(backupUri)
        assertTrue(backupSize > 0)
        val info = storage.prepareRestore(backupUri)
        assertNotNull(info)
        assertTrue(info!!.documents >= 1)
        assertFalse(storage.hasPendingRestore())
        assertTrue(storage.commitPendingRestore())
        assertTrue(storage.hasPendingRestore())
        // The pending file would be applied by a later process start; clean it
        // so the shared app filesDir stays untouched for other tests.
        assertTrue(File(context.filesDir, DatabaseBackup.PENDING_NAME).delete())
        assertFalse(storage.hasPendingRestore())

        assertNotNull(storage.prepareRestore(backupUri))
        storage.discardStagedRestore()
        assertFalse(storage.commitPendingRestore())

        storage.clearProgress(documentId)
        assertNull(storage.progress(documentId))
        assertTrue(storage.removeLocation(added.locationId))
    }

    @Test
    fun ocrAndDocxExportWorkThroughComposeWrappers() = runBlocking {
        val source = Uri.fromFile(sourceFile)
        val export = BilanPdfComposeExport(context)

        val docx = output("document.docx")
        assertTrue(export.exportDocx(source, docx, title = "Bilan") > 0)
        val docxFile = outputFile(docx)
        assertTrue(docxFile.length() > 0)
        ZipFile(docxFile).use { zip ->
            assertNotNull(zip.getEntry("word/document.xml"))
        }

        val textOut = output("document.txt")
        export.exportText(source, textOut)
        assertTrue(outputFile(textOut).readText().contains("Page 1"))

        val markdownOut = output("document.md")
        export.exportMarkdown("# Bilan", markdownOut)
        assertEquals("# Bilan", outputFile(markdownOut).readText())

        val imageOut = output("page.png")
        val engine = com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine(context)
        val document = com.bilandesign.bilanpdf.BilanPDF.open(
            engine,
            com.bilandesign.bilanpdf.source.DocumentSource.LocalFile(sourceFile)
        )
        try {
            assertTrue(export.exportPageImage(document, 0, 240, imageOut) > 0)
            assertTrue(outputFile(imageOut).length() > 0)
        } finally {
            document.close()
        }

        val annotations = listOf(
            com.bilandesign.bilanpdf.annotations.PdfAnnotation(
                id = "compose-highlight",
                pageIndex = 0,
                type = AnnotationType.HIGHLIGHT,
                color = 0xFFFFEB3B.toInt(),
                rects = listOf(NormalizedRect(0.1f, 0.1f, 0.4f, 0.2f)),
                contents = "Compose note"
            )
        )
        val annotated = output("annotated.pdf")
        export.exportAnnotations(source, annotations, annotated)
        val imported = export.importAnnotations(annotated)
        assertTrue(imported.any { it.id == "compose-highlight" && it.type == AnnotationType.HIGHLIGHT })
        assertTrue(imported.first { it.id == "compose-highlight" }.contents == "Compose note")

        val ocr = BilanPdfComposeOcr(context)
        val extracted = ocr.extractText(source, languages = listOf("eng"))
        assertEquals(3, extracted.pageCount)
        assertTrue(extracted.pages.all { it.text.isNotBlank() })

        val scanned = scannedPdf("scanned.pdf")
        val searchable = output("searchable.pdf")
        val ocrPages = ocr.makeSearchable(
            Uri.fromFile(scanned),
            searchable,
            languages = listOf("eng")
        )
        assertEquals(1, ocrPages)
        PDDocument.load(outputFile(searchable)).use { document ->
            val text = PDFTextStripper().getText(document).uppercase()
            assertTrue("Expected OCR text, got '$text'", text.contains("HELLO") || text.contains("WORLD"))
        }
        assertTrue(Tessdata.BUNDLED_LANGUAGES.containsAll(listOf("ara", "eng")))

        val storage = BilanPdfComposeStorage(context, database)
        val scannedUri = Uri.fromFile(scanned)
        val added = storage.addDocument(scannedUri)
        assertNotNull(added)
        val indexed = storage.indexDocumentWithOcr(
            added!!.documentId,
            scannedUri,
            languages = listOf("eng")
        )
        assertEquals(1, indexed.pageCount)
        assertTrue(indexed.pagesWithText >= 1)
        assertTrue(storage.search("HELLO").any { it.documentId == added.documentId } ||
            storage.search("WORLD").any { it.documentId == added.documentId })
    }

    private fun createCertificate(): Pair<java.security.KeyPair, X509Certificate> {
        val provider = BouncyCastleProvider()
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val subject = X500Name("CN=Compose Tester, O=BilanPDF Test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            subject,
            pair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(pair.private)
        val certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))
        return pair to certificate
    }

    @Test
    fun signingSignsAndVerifiesThroughComposeWrapper() = runBlocking {
        val (pair, certificate) = createCertificate()
        val signing = BilanPdfComposeSigning()
        val pdf = sourceFile.readBytes()

        val signed = ByteArrayOutputStream()
        val info = signing.sign(
            ByteArrayInputStream(pdf),
            signed,
            SignerCredentials(pair.private, listOf(certificate)),
            PdfSignatureOptions(reason = "Compose test")
        )
        assertTrue(info.valid)
        assertTrue(info.coversWholeDocument)

        val verified = signing.verifyLast(signed.toByteArray(), setOf(certificate))
        assertTrue(verified.valid)
        assertEquals(true, verified.chainTrusted)
        assertEquals(1, signing.verifyAll(signed.toByteArray(), setOf(certificate)).size)

        val password = "changeit".toCharArray()
        val keystore = KeyStore.getInstance("PKCS12").apply {
            load(null, password)
            setKeyEntry("signer", pair.private, password, arrayOf(certificate))
        }
        val p12 = ByteArrayOutputStream().also { keystore.store(it, password) }.toByteArray()
        val signedPkcs12 = ByteArrayOutputStream()
        val pkcs12Info = signing.signWithPkcs12(
            ByteArrayInputStream(pdf),
            signedPkcs12,
            ByteArrayInputStream(p12),
            password,
            PdfSignatureOptions(reason = "Compose PKCS12")
        )
        assertTrue(pkcs12Info.valid)
        assertTrue(signing.verifyLast(signedPkcs12.toByteArray(), setOf(certificate)).valid)
    }

    @Test
    fun operationStateTracksResultAndError() = runBlocking {
        val state = BilanPdfOperationState<Int>()
        assertEquals(42, state.run { 42 })
        assertEquals(42, state.result)
        assertNull(state.error)
        assertFalse(state.isRunning)

        val failed: Int? = state.run { throw IllegalStateException("boom") }
        assertNull(failed)
        assertTrue(state.error is IllegalStateException)
        assertEquals(42, state.result)
        assertFalse(state.isRunning)

        state.reset()
        assertNull(state.result)
        assertNull(state.error)
    }
}

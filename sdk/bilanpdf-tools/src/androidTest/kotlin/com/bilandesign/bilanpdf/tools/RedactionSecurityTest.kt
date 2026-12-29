package com.bilandesign.bilanpdf.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.nativebridge.NativeRedaction
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode
import com.tom_roush.pdfbox.pdmodel.PDJavascriptNameTreeNode
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import com.tom_roush.pdfbox.pdmodel.documentinterchange.logicalstructure.PDMarkInfo
import com.tom_roush.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureTreeRoot
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionJavaScript
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationFileAttachment
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Security corpus for both redaction modes: document-level scrubbing
 * (Info/XMP, AcroForm/widgets, embedded files/JavaScript, actions, outlines,
 * structure tree), Arabic/English text, images, Form XObjects, annotations,
 * rotation/CropBox, encryption and multi-page documents.
 */
@RunWith(AndroidJUnit4::class)
class RedactionSecurityTest {

    private lateinit var context: Context
    private lateinit var tools: PdfTools
    private lateinit var outputDir: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context)
        tools = PdfTools(context)
        outputDir = File(context.filesDir, "redaction-security-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        outputDir.deleteRecursively()
    }

    private fun output(name: String): Uri =
        Uri.fromFile(File(outputDir, name))

    private fun requireNativeOrSkip() {
        val required = InstrumentationRegistry.getArguments()
            .getString("bilanpdfRequireNative") == "true"
        if (required) {
            assertTrue(
                "Rust native library is required but unavailable",
                NativeRedaction.isAvailable()
            )
        } else {
            assumeTrue("Rust native library not built", NativeRedaction.isAvailable())
        }
    }

    private fun pageText(file: File, pageNumber: Int): String =
        PDDocument.load(file).use { document ->
            PDFTextStripper().apply {
                startPage = pageNumber
                endPage = pageNumber
            }.getText(document)
        }

    private fun pdfDecodedStreams(file: File): String {
        val builder = StringBuilder()
        PDDocument.load(file).use { document ->
            for (entry in document.document.objects) {
                val base = entry.`object`
                if (base !is COSStream) continue
                val bytes = try {
                    base.createInputStream().use { it.readBytes() }
                } catch (_: Exception) {
                    continue
                }
                builder.append(String(bytes, Charsets.ISO_8859_1)).append('\n')
            }
        }
        return builder.toString()
    }

    private fun arabicFontFile(): File {
        val candidates = listOf(
            "/system/fonts/NotoNaskhArabic-Regular.ttf",
            "/system/fonts/NotoSansArabic-Regular.ttf",
            "/system/fonts/NotoSansArabicUI-Regular.ttf",
            "/product/fonts/NotoNaskhArabic-Regular.ttf"
        )
        return candidates.map(::File).firstOrNull { it.isFile }
            ?: error("No Arabic system font found on this device: $candidates")
    }

    private fun jsAdditionalActions(script: String): COSDictionary {
        val action = COSDictionary()
        action.setItem(COSName.getPDFName("S"), COSName.JAVA_SCRIPT)
        action.setItem(COSName.getPDFName("JS"), COSString(script))
        val actions = COSDictionary()
        actions.setItem(COSName.getPDFName("WC"), action)
        return actions
    }

    private fun xmpMetadata(document: PDDocument, marker: String): PDMetadata {
        val xml = "<?xpacket begin='' id='W5M0MpCehiHzreSzNTczkc9d'?>" +
            "<x:xmpmeta xmlns:x='adobe:ns:meta/'>" +
            "<rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#'>" +
            "<rdf:Description rdf:about='' xmlns:dc='http://purl.org/dc/elements/1.1/'>" +
            "<dc:title>$marker</dc:title></rdf:Description></rdf:RDF></x:xmpmeta>" +
            "<?xpacket end='w'?>"
        return PDMetadata(document, xml.byteInputStream(Charsets.UTF_8))
    }

    private fun pngBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        return try {
            ByteArrayOutputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                stream.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Builds a two-page PDF containing every document-level and page-level
     * construct the redaction sanitizer is expected to remove, plus content
     * that must be kept on the page outside the redaction region.
     */
    private fun createSensitivePdf(
        file: File,
        password: String? = null,
        arabicSecret: String? = null,
        arabicKeep: String? = null
    ) {
        PDDocument().use { document ->
            val page1 = PDPage(PDRectangle.A4)
            val page2 = PDPage(PDRectangle.A4).apply {
                rotation = 90
                cropBox = PDRectangle(40f, 40f, 460f, 700f)
            }
            document.addPage(page1)
            document.addPage(page2)

            val arabicFont = if (arabicSecret != null || arabicKeep != null) {
                PDType0Font.load(document, arabicFontFile())
            } else {
                null
            }

            // Page 1: sensitive English/Arabic text, an image and a Form XObject.
            val image = PDImageXObject.createFromByteArray(document, pngBytes(), "secret-image")
            val form = PDFormXObject(document).apply {
                setBBox(PDRectangle(220f, 60f))
                setResources(
                    PDResources().apply {
                        put(COSName.getPDFName("F1"), PDType1Font.HELVETICA)
                    }
                )
            }
            PDPageContentStream(
                document,
                form,
                form.getContentStream().createOutputStream()
            ).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(4f, 20f)
                stream.showText("FORM-XOBJ-SECRET")
                stream.endText()
            }
            PDPageContentStream(document, page1).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 16f)
                stream.newLineAtOffset(72f, 680f)
                stream.showText("SECRET-CONTENT-EN")
                stream.endText()

                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 16f)
                stream.newLineAtOffset(72f, 520f)
                stream.showText("KEEP-CONTENT-EN")
                stream.endText()

                if (arabicFont != null) {
                    if (arabicSecret != null) {
                        stream.beginText()
                        stream.setFont(arabicFont, 16f)
                        stream.newLineAtOffset(72f, 720f)
                        stream.showText(arabicSecret)
                        stream.endText()
                    }
                    if (arabicKeep != null) {
                        stream.beginText()
                        stream.setFont(arabicFont, 16f)
                        stream.newLineAtOffset(72f, 480f)
                        stream.showText(arabicKeep)
                        stream.endText()
                    }
                }

                stream.drawImage(image, 72f, 300f, 80f, 80f)
                stream.saveGraphicsState()
                stream.transform(Matrix.getTranslateInstance(72f, 160f))
                stream.drawForm(form)
                stream.restoreGraphicsState()
            }

            // Page 2 (unaffected): text, rotation and CropBox that must survive.
            PDPageContentStream(document, page2).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 16f)
                stream.newLineAtOffset(72f, 700f)
                stream.showText("PAGE2-KEEP")
                stream.endText()
            }

            // AcroForm with a widget on each page.
            val acroForm = PDAcroForm(document)
            acroForm.defaultResources = PDResources().apply {
                put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            }
            document.documentCatalog.acroForm = acroForm
            fun addTextField(name: String, value: String, page: PDPage, rect: PDRectangle) {
                val field = PDTextField(acroForm).apply {
                    partialName = name
                    defaultAppearance = "/Helv 12 Tf 0 g"
                    this.value = value
                }
                acroForm.fields.add(field)
                val widget = PDAnnotationWidget().apply {
                    this.page = page
                    rectangle = rect
                }
                field.setWidgets(listOf(widget))
                page.annotations.add(widget)
            }
            addTextField("secretField1", "FORM-FIELD-SECRET", page1, PDRectangle(300f, 340f, 150f, 24f))
            addTextField("secretField2", "FORM-FIELD2-SECRET", page2, PDRectangle(300f, 340f, 150f, 24f))

            // Embedded file, JavaScript name tree, outlines and structure tree.
            val attachment = PDComplexFileSpecification().apply {
                setFile("secret.txt")
                setFileUnicode("secret.txt")
                setEmbeddedFile(
                    PDEmbeddedFile(
                        document,
                        "EMBEDDED-SECRET".byteInputStream(Charsets.UTF_8)
                    )
                )
            }
            val embeddedFiles = PDEmbeddedFilesNameTreeNode().apply {
                setNames(mapOf("secret.txt" to attachment))
            }
            val javascript = PDJavascriptNameTreeNode().apply {
                setNames(mapOf("secretJs" to PDActionJavaScript("app.alert('JS-NAME-SECRET')")))
            }
            val nameDictionary = PDDocumentNameDictionary(document.documentCatalog)
            nameDictionary.setEmbeddedFiles(embeddedFiles)
            nameDictionary.setJavascript(javascript)
            document.documentCatalog.names = nameDictionary

            val outline = PDDocumentOutline()
            outline.addLast(PDOutlineItem().apply { title = "OUTLINE-SECRET" })
            document.documentCatalog.documentOutline = outline
            document.documentCatalog.structureTreeRoot = PDStructureTreeRoot()
            document.documentCatalog.markInfo = PDMarkInfo().apply { isMarked = true }

            // OpenAction + catalog and page additional actions (JavaScript).
            document.documentCatalog.openAction =
                PDActionJavaScript("app.alert('OPEN-ACTION-SECRET')")
            document.documentCatalog.cosObject.setItem(
                COSName.AA,
                jsAdditionalActions("app.alert('CAT-AA-SECRET')")
            )
            page2.cosObject.setItem(
                COSName.AA,
                jsAdditionalActions("app.alert('PAGE-AA-SECRET')")
            )

            // XMP metadata on the catalog, page 1 and page 1 resources.
            document.documentCatalog.metadata = xmpMetadata(document, "CATALOG-XMP-SECRET")
            page1.metadata = xmpMetadata(document, "PAGE-XMP-SECRET")
            val resources = page1.resources ?: PDResources().also { page1.resources = it }
            resources.cosObject.setItem(
                COSName.METADATA,
                xmpMetadata(document, "RESOURCE-XMP-SECRET").cosObject
            )

            // Hidden page data: embedded thumbnail, private piece info and
            // last-modified stamp.
            val thumbnail = document.document.createCOSStream()
            thumbnail.createOutputStream(COSName.FLATE_DECODE).use {
                it.write("THUMB-SECRET".toByteArray(Charsets.UTF_8))
            }
            page1.cosObject.setItem(COSName.THUMB, thumbnail)
            page1.cosObject.setItem(
                COSName.PIECE_INFO,
                COSDictionary().apply {
                    setString(COSName.getPDFName("Private"), "PIECEINFO-SECRET")
                }
            )
            page1.cosObject.setItem(
                COSName.LAST_MODIFIED,
                COSString("LAST-MODIFIED-SECRET")
            )
            val page2Thumbnail = document.document.createCOSStream()
            page2Thumbnail.createOutputStream(COSName.FLATE_DECODE).use {
                it.write("PAGE2-THUMB-SECRET".toByteArray(Charsets.UTF_8))
            }
            page2.cosObject.setItem(COSName.THUMB, page2Thumbnail)

            // Page 2 annotations: a kept note with a JS action and a file attachment.
            val note = PDAnnotationText().apply {
                contents = "PAGE2-NOTE"
                rectangle = PDRectangle(100f, 560f, 24f, 24f)
            }
            note.cosObject.setItem(
                COSName.getPDFName("A"),
                PDActionJavaScript("app.alert('ANNOT-JS-SECRET')").cosObject
            )
            page2.annotations.add(note)
            val fileAnnotation = PDAnnotationFileAttachment().apply {
                rectangle = PDRectangle(100f, 100f, 20f, 20f)
                setFile(attachment)
            }
            page2.annotations.add(fileAnnotation)

            // Info dictionary with every standard entry.
            document.documentInformation.apply {
                title = "INFO-TITLE-SECRET"
                author = "INFO-AUTHOR-SECRET"
                subject = "INFO-SUBJECT-SECRET"
                keywords = "INFO-KEYWORDS-SECRET"
                creator = "INFO-CREATOR-SECRET"
                producer = "INFO-PRODUCER-SECRET"
            }

            if (password != null) {
                val policy = StandardProtectionPolicy(password, password, AccessPermission())
                policy.encryptionKeyLength = 128
                document.protect(policy)
            }
            document.save(file)
        }
    }

    private val docLevelSecrets = listOf(
        "INFO-TITLE-SECRET",
        "INFO-AUTHOR-SECRET",
        "INFO-SUBJECT-SECRET",
        "INFO-KEYWORDS-SECRET",
        "INFO-CREATOR-SECRET",
        "INFO-PRODUCER-SECRET",
        "CATALOG-XMP-SECRET",
        "PAGE-XMP-SECRET",
        "RESOURCE-XMP-SECRET",
        "FORM-FIELD-SECRET",
        "FORM-FIELD2-SECRET",
        "EMBEDDED-SECRET",
        "JS-NAME-SECRET",
        "OPEN-ACTION-SECRET",
        "CAT-AA-SECRET",
        "PAGE-AA-SECRET",
        "ANNOT-JS-SECRET",
        "OUTLINE-SECRET",
        "THUMB-SECRET",
        "PAGE2-THUMB-SECRET",
        "PIECEINFO-SECRET",
        "LAST-MODIFIED-SECRET"
    )

    /**
     * Asserts that document-level sensitive data is absent from the output
     * both structurally (PDFBox object model) and as decoded raw/stream text.
     */
    private fun assertDocumentSanitized(file: File, extraSecrets: List<String> = emptyList()) {
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        val streams = pdfDecodedStreams(file)
        for (marker in docLevelSecrets + extraSecrets) {
            assertFalse("'$marker' leaked in the raw file", raw.contains(marker))
            assertFalse("'$marker' leaked in a decoded stream", streams.contains(marker))
        }

        PDDocument.load(file).use { document ->
            assertFalse("redacted output must be unencrypted", document.isEncrypted)
            val extractedText = PDFTextStripper().getText(document)
            for (marker in docLevelSecrets + extraSecrets) {
                assertFalse(
                    "'$marker' was recovered by text extraction",
                    extractedText.contains(marker)
                )
            }
            val info = document.documentInformation
            assertTrue("document info keys remain: ${info.metadataKeys}", info.metadataKeys.isEmpty())
            assertNull(info.title)
            assertNull(info.author)
            assertNull(info.subject)
            assertNull(info.keywords)
            assertNull(info.creator)
            assertNull(info.producer)

            val catalog = document.documentCatalog
            val catalogDict = catalog.cosObject
            assertNull(catalog.metadata)
            assertNull(catalog.acroForm)
            assertNull(catalog.documentOutline)
            assertNull(catalog.structureTreeRoot)
            assertNull(catalog.markInfo)
            assertNull(catalog.openAction)
            // getActions() lazily creates an empty dictionary, so check the raw entry.
            assertFalse(catalogDict.containsKey(COSName.AA))
            assertFalse(catalogDict.containsKey(COSName.NAMES))
            assertFalse(catalogDict.containsKey(COSName.getPDFName("AF")))
            assertFalse(catalogDict.containsKey(COSName.COLLECTION))
            assertFalse(catalogDict.containsKey(COSName.EMBEDDED_FILES))

            val visited: MutableSet<COSBase> =
                Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
            assertNoMetadata(catalogDict, visited)
            assertNoMetadata(document.documentInformation.cosObject, visited)

            for (page in document.pages) {
                val pageDict = page.cosObject
                assertFalse(pageDict.containsKey(COSName.METADATA))
                assertFalse(pageDict.containsKey(COSName.AA))
                assertFalse(pageDict.containsKey(COSName.getPDFName("AF")))
                assertFalse(pageDict.containsKey(COSName.THUMB))
                assertFalse(pageDict.containsKey(COSName.PIECE_INFO))
                assertFalse(pageDict.containsKey(COSName.LAST_MODIFIED))
                val annotations = page.annotations
                for (annotation in annotations) {
                    val dict = annotation.cosObject
                    val subtype = dict.getCOSName(COSName.getPDFName("Subtype"))
                    assertFalse(
                        "widget annotation survived sanitization",
                        subtype == COSName.getPDFName("Widget")
                    )
                    assertFalse(
                        "file attachment annotation survived sanitization",
                        subtype == COSName.getPDFName("FileAttachment")
                    )
                    assertNull(dict.getDictionaryObject(COSName.AA))
                    val action = dict.getDictionaryObject(COSName.getPDFName("A")) as? COSDictionary
                    assertFalse(
                        "JavaScript action survived on an annotation",
                        action?.getCOSName(COSName.getPDFName("S")) == COSName.JAVA_SCRIPT
                    )
                }
            }
        }
    }

    private fun assertNoMetadata(node: COSBase?, visited: MutableSet<COSBase>) {
        if (node == null || !visited.add(node)) return
        when (node) {
            is COSObject -> assertNoMetadata(node.getObject(), visited)
            is COSDictionary -> {
                assertFalse(
                    "/Metadata survived in a dictionary: ${node.keySet()}",
                    node.containsKey(COSName.METADATA)
                )
                for (key in node.keySet().toList()) {
                    assertNoMetadata(node.getDictionaryObject(key), visited)
                }
            }
            is COSArray -> {
                for (i in 0 until node.size()) {
                    assertNoMetadata(node.get(i), visited)
                }
            }
        }
    }

    @Test
    fun secureRedactionRemovesDocumentLevelSecretsAndPageContent() = runBlocking {
        val source = File(outputDir, "secure-sensitive.pdf")
        createSensitivePdf(source)
        // Sanity check: the corpus really contains the sensitive constructs.
        assertDocumentHasSecrets(source)

        val destination = output("secure-sanitized.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.08f, 0.80f, 0.30f))),
            destination = destination,
            mode = RedactionMode.SECURE
        )

        val file = File(destination.path!!)
        assertDocumentSanitized(file, listOf("SECRET-CONTENT-EN", "FORM-XOBJ-SECRET"))
        assertTrue("redacted page must have no extractable text", pageText(file, 1).isBlank())

        PDDocument.load(file).use { document ->
            assertEquals(2, document.numberOfPages)
            val page1 = document.pages[0]
            val page1XObjects = page1.resources?.xObjectNames?.toList().orEmpty()
            assertEquals(
                "the redacted page should only reference its replacement raster",
                1,
                page1XObjects.size
            )
            val replacement = page1.resources?.getXObject(page1XObjects.single())
            assertTrue(replacement is PDImageXObject)
            assertTrue((replacement as PDImageXObject).width > 100)
            assertTrue(replacement.height > 100)
            val page2 = document.pages[1]
            assertEquals(90, page2.rotation)
            assertEquals(460f, page2.cropBox.width, 0.5f)
            assertEquals(700f, page2.cropBox.height, 0.5f)
            val annotations = page2.annotations
            assertEquals(1, annotations.size)
            assertEquals("PAGE2-NOTE", annotations.single().contents)
        }
        assertTrue(
            "unaffected page should keep its text",
            pageText(file, 2).filterNot { it.isWhitespace() }.contains("PAGE2-KEEP")
        )
    }

    @Test
    fun surgicalRedactionRemovesDocumentLevelSecretsAndKeepsOtherContent() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-sensitive.pdf")
        createSensitivePdf(source)
        assertDocumentHasSecrets(source)

        val destination = output("surgical-sanitized.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.08f, 0.80f, 0.30f))),
            destination = destination,
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        assertDocumentSanitized(file, listOf("SECRET-CONTENT-EN"))
        val text = pageText(file, 1)
        assertTrue("expected KEEP to remain, got: $text", text.contains("KEEP-CONTENT-EN"))
        assertFalse("SECRET should be removed, got: $text", text.contains("SECRET-CONTENT-EN"))

        PDDocument.load(file).use { document ->
            assertEquals(2, document.numberOfPages)
            val page2 = document.pages[1]
            assertEquals(90, page2.rotation)
            assertEquals(460f, page2.cropBox.width, 0.5f)
            assertEquals(700f, page2.cropBox.height, 0.5f)
            val annotations = page2.annotations
            assertEquals(1, annotations.size)
            assertEquals("PAGE2-NOTE", annotations.single().contents)
        }
        assertTrue(
            "unaffected page should keep its text",
            pageText(file, 2).filterNot { it.isWhitespace() }.contains("PAGE2-KEEP")
        )
    }

    @Test
    fun redactionHandlesArabicAndEncryptedDocumentsInBothModes() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "arabic-encrypted-source.pdf")
        val arabicSecret = "سريعربي"
        val arabicKeep = "عامعربي"
        createSensitivePdf(
            file = source,
            password = "secret",
            arabicSecret = arabicSecret,
            arabicKeep = arabicKeep
        )

        // PDFBox extracts an unshaped Arabic run in reverse (visual) order, so
        // match either direction for the corpus checks.
        fun String.containsArabic(word: String): Boolean =
            contains(word) || contains(word.reversed())

        // Sanity check with the password: Arabic lines and encrypted doc-level data exist.
        PDDocument.load(source, "secret").use { document ->
            val pageText = PDFTextStripper().apply { startPage = 1; endPage = 1 }.getText(document)
            assertTrue(
                "corpus should contain the Arabic secret, got: $pageText",
                pageText.containsArabic(arabicSecret)
            )
            assertTrue(
                "corpus should contain the Arabic keep line, got: $pageText",
                pageText.containsArabic(arabicKeep)
            )
            assertEquals("INFO-TITLE-SECRET", document.documentInformation.title)
            assertTrue(document.isEncrypted)
        }

        val secureDestination = output("arabic-encrypted-secure.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.08f, 0.80f, 0.30f))),
            destination = secureDestination,
            password = "secret",
            mode = RedactionMode.SECURE
        )
        val secureFile = File(secureDestination.path!!)
        assertDocumentSanitized(secureFile, listOf("SECRET-CONTENT-EN"))
        assertTrue(pageText(secureFile, 1).isBlank())
        assertTrue(
            "unaffected page should keep its text",
            pageText(secureFile, 2).filterNot { it.isWhitespace() }.contains("PAGE2-KEEP")
        )

        val surgicalDestination = output("arabic-encrypted-surgical.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.08f, 0.80f, 0.30f))),
            destination = surgicalDestination,
            password = "secret",
            mode = RedactionMode.SURGICAL
        )
        val surgicalFile = File(surgicalDestination.path!!)
        assertDocumentSanitized(surgicalFile, listOf("SECRET-CONTENT-EN"))
        val surgicalText = pageText(surgicalFile, 1)
        assertFalse(
            "Arabic secret should be removed, got: $surgicalText",
            surgicalText.containsArabic(arabicSecret)
        )
        assertFalse("English secret should be removed, got: $surgicalText", surgicalText.contains("SECRET-CONTENT-EN"))
        assertTrue(
            "Arabic keep line should remain, got: $surgicalText",
            surgicalText.containsArabic(arabicKeep)
        )
        assertTrue("English keep line should remain, got: $surgicalText", surgicalText.contains("KEEP-CONTENT-EN"))
    }

    @Test
    fun degenerateOrEmptyRegionsStillSanitizeTheDocument() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "noop-regions-source.pdf")
        createSensitivePdf(source)

        val secureDestination = output("noop-regions-secure.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to emptyList()),
            destination = secureDestination,
            mode = RedactionMode.SECURE
        )
        val secureFile = File(secureDestination.path!!)
        assertDocumentSanitized(secureFile)
        assertTrue(pageText(secureFile, 1).contains("SECRET-CONTENT-EN"))

        val surgicalDestination = output("noop-regions-surgical.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.5f, 0.5f, 0.5f, 0.5f))),
            destination = surgicalDestination,
            mode = RedactionMode.SURGICAL
        )
        val surgicalFile = File(surgicalDestination.path!!)
        assertDocumentSanitized(surgicalFile)
        assertTrue(pageText(surgicalFile, 1).contains("SECRET-CONTENT-EN"))
    }

    /** Confirms the corpus itself carries the sensitive data before redaction. */
    private fun assertDocumentHasSecrets(file: File) {
        val raw = file.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(raw.contains("INFO-TITLE-SECRET"))
        assertTrue(raw.contains("OUTLINE-SECRET"))
        PDDocument.load(file).use { document ->
            assertEquals("INFO-TITLE-SECRET", document.documentInformation.title)
            assertNotNull(document.documentCatalog.metadata)
            assertNotNull(document.documentCatalog.acroForm)
            assertNotNull(document.documentCatalog.documentOutline)
            assertNotNull(document.documentCatalog.structureTreeRoot)
            assertNotNull(document.documentCatalog.markInfo)
            assertNotNull(document.documentCatalog.openAction)
            assertNotNull(document.documentCatalog.names)
            assertNotNull(document.documentCatalog.names!!.getEmbeddedFiles())
            assertNotNull(document.documentCatalog.names!!.getJavaScript())
            assertTrue(document.pages[0].annotations.any { it is PDAnnotationWidget })
        }
    }
}

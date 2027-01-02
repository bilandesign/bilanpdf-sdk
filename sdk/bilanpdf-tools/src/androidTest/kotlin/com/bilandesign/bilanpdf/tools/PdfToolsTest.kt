package com.bilandesign.bilanpdf.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.BilanPdfErrorCode
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.bilandesign.bilanpdf.PageIndexOutOfBoundsException
import com.bilandesign.bilanpdf.ResourceLimitExceededException
import com.bilandesign.bilanpdf.nativebridge.NativeRedaction
import com.tom_roush.pdfbox.contentstream.PDContentStream
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDOutputIntent
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionJavaScript
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationFileAttachment
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationSquareCircle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfToolsTest {

    private lateinit var context: Context
    private lateinit var tools: PdfTools
    private lateinit var source: File
    private lateinit var outputDir: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        tools = PdfTools(context)

        // filesDir, not cacheDir: the system purges cache files when the
        // emulator runs low on storage, even while the tests are running.
        source = File(context.filesDir, "tools-sample.pdf").apply {
            writeBytes(
                InstrumentationRegistry.getInstrumentation().context.assets
                    .open("sample.pdf")
                    .use { it.readBytes() }
            )
        }
        outputDir = File(context.filesDir, "tools-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        source.delete()
        outputDir.deleteRecursively()
    }

    private fun output(name: String): Uri =
        Uri.fromFile(File(outputDir, name))

    private fun pageText(file: File, pageNumber: Int): String =
        PDDocument.load(file).use { document ->
            PDFTextStripper().apply {
                startPage = pageNumber
                endPage = pageNumber
            }.getText(document)
        }

    private fun contentTokens(stream: PDContentStream): List<Any> {
        val parser = PDFStreamParser(stream)
        parser.parse()
        return parser.tokens ?: emptyList()
    }

    private fun operatorNames(tokens: List<Any>): List<String> =
        tokens.filterIsInstance<Operator>().map { it.name }

    private fun cmykTestColorSpace() = object : PDColorSpace() {
        override fun getCOSObject(): COSBase = COSName.DEVICECMYK
        override fun getName(): String = "DeviceCMYK"
        override fun getNumberOfComponents(): Int = 4
        override fun getDefaultDecode(bitDepth: Int): FloatArray =
            floatArrayOf(0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f)

        override fun getInitialColor(): PDColor = PDColor(floatArrayOf(0f, 0f, 0f, 1f), this)
        override fun toRGB(value: FloatArray): FloatArray = floatArrayOf(
            (1f - value[0]) * (1f - value[3]),
            (1f - value[1]) * (1f - value[3]),
            (1f - value[2]) * (1f - value[3])
        )
        override fun toRGBImage(value: Bitmap?): Bitmap? = value
    }

    private fun assertRgbTriplet(tokens: List<Any>, operatorName: String, expected: List<Float>) {
        val index = tokens.indexOfFirst { it is Operator && it.name == operatorName }
        assertTrue("expected operator $operatorName in $tokens", index >= 3)
        val actual = tokens.subList(index - 3, index).map { (it as COSNumber).floatValue() }
        assertEquals(expected, actual)
    }

    /**
     * When the instrumentation is run with `bilanpdfRequireNative=true` (CI and
     * release verification), a missing Rust library fails the test instead of
     * silently skipping it.
     */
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

    @Test
    fun mergeConcatenatesPages() = runBlocking {
        val destination = output("merged.pdf")
        tools.merge(listOf(Uri.fromFile(source), Uri.fromFile(source)), destination)

        PDDocument.load(File(destination.path!!)).use {
            assertEquals(6, it.numberOfPages)
        }
    }

    @Test
    fun extractPagesKeepsRequestedOrder() = runBlocking {
        val destination = output("extracted.pdf")
        tools.extractPages(Uri.fromFile(source), listOf(2, 0), destination)

        val file = File(destination.path!!)
        PDDocument.load(file).use {
            assertEquals(2, it.numberOfPages)
        }
        assertTrue(pageText(file, 1).contains("Page 3"))
        assertTrue(pageText(file, 2).contains("Page 1"))
    }

    @Test
    fun removePagesKeepsTheRest() = runBlocking {
        val destination = output("removed.pdf")
        tools.removePages(Uri.fromFile(source), listOf(0), destination)

        val file = File(destination.path!!)
        PDDocument.load(file).use {
            assertEquals(2, it.numberOfPages)
        }
        assertTrue(pageText(file, 1).contains("Page 2"))
    }

    @Test
    fun reorderPagesRewritesOrder() = runBlocking {
        val destination = output("reordered.pdf")
        tools.reorderPages(Uri.fromFile(source), listOf(2, 1, 0), destination)

        val file = File(destination.path!!)
        assertTrue(pageText(file, 1).contains("Page 3"))
        assertTrue(pageText(file, 3).contains("Page 1"))
    }

    @Test
    fun rotatePagesUpdatesRotation() = runBlocking {
        val destination = output("rotated.pdf")
        tools.rotatePages(Uri.fromFile(source), listOf(0), 90, destination)

        PDDocument.load(File(destination.path!!)).use {
            assertEquals(90, it.pages[0].rotation)
            assertEquals(0, it.pages[1].rotation)
        }
    }

    @Test
    fun addPageNumbersWritesLabelOnEveryPage() = runBlocking {
        val destination = output("numbered.pdf")
        tools.addPageNumbers(Uri.fromFile(source), destination, startAt = 1)

        val text = PDDocument.load(File(destination.path!!)).use { PDFTextStripper().getText(it) }
        assertTrue(text.contains("1 / 3"))
        assertTrue(text.contains("2 / 3"))
        assertTrue(text.contains("3 / 3"))
    }

    @Test
    fun addPageNumbersPlacesLabelAtVisualBottomCenterOnRotatedPage() = runBlocking {
        val rotatedSource = File(outputDir, "numbered-rotated-source.pdf")
        createPdfWithLayout(rotatedSource, emptyList(), rotation = 90)
        val destination = output("numbered-rotated.pdf")

        tools.addPageNumbers(Uri.fromFile(rotatedSource), destination, startAt = 1)

        PDDocument.load(File(destination.path!!)).use { document ->
            assertEquals(90, document.pages[0].rotation)
            val bitmap = PDFRenderer(document).renderImage(0, 2f)
            try {
                val left = (bitmap.width * 0.40f).toInt()
                val right = (bitmap.width * 0.60f).toInt()
                val top = (bitmap.height * 0.940f).toInt()
                val bottom = (bitmap.height * 0.995f).toInt()
                val pixels = IntArray((right - left) * (bottom - top))
                bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
                val darkPixels = pixels.count { pixel ->
                    Color.red(pixel) < 120 && Color.green(pixel) < 120 && Color.blue(pixel) < 120
                }
                assertTrue(
                    "expected page-number glyphs near visual bottom center, darkPixels=$darkPixels",
                    darkPixels > 20
                )
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun addWatermarkWritesTextOnEveryPage() = runBlocking {
        val destination = output("watermarked.pdf")
        tools.addWatermark(Uri.fromFile(source), destination, "BILANPDF")

        PDDocument.load(File(destination.path!!)).use { document ->
            for (page in document.pages) {
                val content = StringBuilder()
                val streams = page.contentStreams
                while (streams.hasNext()) {
                    content.append(
                        streams.next().createInputStream().bufferedReader().readText()
                    )
                }
                val text = content.toString()
                assertTrue(
                    "watermark missing. content=${text.take(300)}",
                    text.contains("BILANPDF") || text.contains("42494C414E504446")
                )
            }
        }
    }

    @Test
    fun preparePdfAAndOptimizeWriteOutputsWithoutClaimingConformance(): Unit = runBlocking {
        val pdfADestination = output("prepared-pdfa.pdf")
        val result = tools.preparePdfA(
            Uri.fromFile(source),
            pdfADestination,
            PdfAProfile.PDF_A_2B,
            "Archival copy"
        )
        assertEquals(PdfAProfile.PDF_A_2B, result.profile)
        assertTrue(result.xmpWritten)
        assertFalse(result.conformanceClaimed)

        PDDocument.load(File(pdfADestination.path!!)).use { document ->
            assertTrue(document.documentCatalog.cosObject.containsKey(COSName.METADATA))
            val xmp = document.documentCatalog.metadata?.createInputStream()
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                .orEmpty()
            assertFalse(
                "default preparation must not write pdfaid conformance identifiers: $xmp",
                xmp.contains("pdfaid:part") || xmp.contains("pdfaid:conformance")
            )
        }
        assertTrue(tools.preflight(pdfADestination).pdfAIdentification == null)

        val claimedDestination = output("prepared-pdfa-claimed.pdf")
        val claimed = tools.preparePdfA(
            Uri.fromFile(source),
            claimedDestination,
            PdfAProfile.PDF_A_2B,
            "Archival copy",
            null,
            true
        )
        assertTrue(claimed.conformanceClaimed)
        PDDocument.load(File(claimedDestination.path!!)).use { document ->
            val xmp = document.documentCatalog.metadata?.createInputStream()
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                .orEmpty()
            assertTrue(xmp.contains("<pdfaid:part>2</pdfaid:part>"))
            assertTrue(xmp.contains("<pdfaid:conformance>B</pdfaid:conformance>"))
        }
        assertEquals("PDF/A-2B", tools.preflight(claimedDestination).pdfAIdentification)

        val optimized = output("optimized.pdf")
        tools.optimizePdf(Uri.fromFile(source), optimized)
        assertTrue(File(optimized.path!!).length() > 0)
        PDDocument.load(File(optimized.path!!)).use { document ->
            assertEquals(3, document.numberOfPages)
        }
    }

    @Test
    fun preparePdfAAddsBundledSrgbOutputIntentWhenSourceHasNone(): Unit = runBlocking {
        val destination = output("prepared-outputintent.pdf")
        tools.preparePdfA(
            Uri.fromFile(source),
            destination,
            PdfAProfile.PDF_A_2B,
            "OutputIntent probe"
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val intents = document.documentCatalog.outputIntents
            assertEquals(1, intents.size)
            val intent = intents.single()
            assertEquals("sRGB IEC61966-2.1", intent.outputConditionIdentifier)
            assertEquals("http://www.color.org", intent.registryName)
            val profile = intent.destOutputIntent
            assertNotNull(profile)
            val profileBytes = profile.createInputStream().use { it.readBytes() }
            // ICC profiles carry the 'acsp' signature at byte offset 36.
            assertEquals("acsp", String(profileBytes, 36, 4, Charsets.US_ASCII))
            assertTrue(profileBytes.size > 1000)
        }
    }

    @Test
    fun preparePdfAPreservesAnExistingOutputIntent(): Unit = runBlocking {
        // First preparation adds the bundled intent; preparing the result again
        // must not append a second one.
        val first = output("prepared-first.pdf")
        tools.preparePdfA(Uri.fromFile(source), first, PdfAProfile.PDF_A_2B, "First")
        val second = output("prepared-second.pdf")
        tools.preparePdfA(Uri.fromFile(File(first.path!!)), second, PdfAProfile.PDF_A_2B, "Second")

        PDDocument.load(File(second.path!!)).use { document ->
            assertEquals(1, document.documentCatalog.outputIntents.size)
            assertEquals(
                "sRGB IEC61966-2.1",
                document.documentCatalog.outputIntents.single().outputConditionIdentifier
            )
        }
    }

    @Test
    fun preparePdfAEmbedsStandard14FontsAndPreservesText(): Unit = runBlocking {
        val destination = output("prepared-embedded-fonts.pdf")
        tools.preparePdfA(
            Uri.fromFile(source),
            destination,
            PdfAProfile.PDF_A_2B,
            "Font embedding probe",
            claimConformance = true
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            for (page in document.pages) {
                val resources = page.resources ?: continue
                for (fontName in resources.fontNames) {
                    val font = resources.getFont(fontName)
                    val descriptor = font.fontDescriptor
                    val embedded = descriptor?.fontFile != null ||
                        descriptor.fontFile2 != null ||
                        descriptor.fontFile3 != null
                    assertTrue(
                        "font $fontName should be embedded after PDF/A preparation",
                        embedded
                    )
                }
            }
            val text = PDFTextStripper().getText(document)
            assertTrue("expected ASCII line preserved, got: $text", text.contains("Page 1 of 3"))
            assertTrue("expected label preserved, got: $text", text.contains("BilanPDF validation"))
        }
    }

    @Test
    fun preparePdfASubstitutesStandard14WithMetricCompatibleStyles(): Unit = runBlocking {
        val sourceFile = File(outputDir, "standard14-styles.pdf")
        val faces = listOf(
            PDType1Font.HELVETICA to "Sans regular",
            PDType1Font.HELVETICA_BOLD to "Sans bold",
            PDType1Font.HELVETICA_OBLIQUE to "Sans italic",
            PDType1Font.TIMES_ROMAN to "Serif regular",
            PDType1Font.TIMES_BOLD_ITALIC to "Serif bold italic",
            PDType1Font.COURIER to "Mono regular"
        )
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                var y = 760f
                for ((face, label) in faces) {
                    stream.beginText()
                    stream.setFont(face, 12f)
                    stream.newLineAtOffset(50f, y)
                    stream.showText(label)
                    stream.endText()
                    y -= 24f
                }
            }
            document.save(sourceFile)
        }

        val destination = output("prepared-standard14-styles.pdf")
        tools.preparePdfA(
            Uri.fromFile(sourceFile),
            destination,
            PdfAProfile.PDF_A_2B,
            "Metric-compatible substitution",
            claimConformance = true
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val resources = document.pages.single().resources
            val fonts = resources.fontNames.map { name ->
                resources.getFont(name).also { font ->
                    val descriptor = font.fontDescriptor
                    val embedded = descriptor?.fontFile != null ||
                        descriptor?.fontFile2 != null ||
                        descriptor?.fontFile3 != null
                    assertTrue("font $name should be embedded", embedded)
                }
            }
            val names = fonts.map { it.name.lowercase() }.toSet()
            assertEquals("expected six distinct substituted faces: $names", 6, names.size)
            for (expected in listOf(
                "liberationsans",
                "liberationsans-bold",
                "liberationsans-italic",
                "liberationserif",
                "liberationserif-bolditalic",
                "liberationmono"
            )) {
                assertTrue("expected $expected among $names", expected in names)
            }

            val sansRegular = fonts.first { it.name.equals("LiberationSans", ignoreCase = true) }
            val sample = "Metric parity 123"
            assertEquals(
                PDType1Font.HELVETICA.getStringWidth(sample),
                sansRegular.getStringWidth(sample),
                0.01f
            )

            val text = PDFTextStripper().getText(document)
            for ((_, label) in faces) {
                assertTrue("expected '$label' preserved, got: $text", text.contains(label))
            }
        }
    }

    @Test
    fun preparePdfA3BClaimsPart3AndKeepsTransparency(): Unit = runBlocking {
        val sourceFile = File(outputDir, "pdfa3-transparency-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.beginText()
                stream.newLineAtOffset(50f, 760f)
                stream.showText("PDF/A-3B transparency")
                stream.endText()
                stream.setGraphicsStateParameters(
                    PDExtendedGraphicsState().apply { setNonStrokingAlphaConstant(0.5f) }
                )
                stream.setNonStrokingColor(0.2f, 0.4f, 0.8f)
                stream.addRect(50f, 500f, 120f, 40f)
                stream.fill()
            }
            document.save(sourceFile)
        }

        val destination = output("prepared-pdfa3b-transparency.pdf")
        val result = tools.preparePdfA(
            Uri.fromFile(sourceFile),
            destination,
            PdfAProfile.PDF_A_3B,
            "PDF/A-3B transparency probe",
            claimConformance = true
        )
        assertEquals(PdfAProfile.PDF_A_3B, result.profile)
        assertTrue(result.conformanceClaimed)

        PDDocument.load(File(destination.path!!)).use { document ->
            val xmp = document.documentCatalog.metadata?.createInputStream()
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                .orEmpty()
            assertTrue(xmp.contains("<pdfaid:part>3</pdfaid:part>"))
            assertTrue(xmp.contains("<pdfaid:conformance>B</pdfaid:conformance>"))
            val resources = document.pages.single().resources
            val gsName = resources.extGStateNames.toList().single()
            val gs = resources.getExtGState(gsName)
            assertNotNull("transparency graphics state should survive preparation", gs)
            assertTrue(gs.cosObject.getFloat(COSName.getPDFName("ca"), 1f) < 0.999f)
            val text = PDFTextStripper().getText(document)
            assertTrue("expected text preserved, got: $text", text.contains("PDF/A-3B transparency"))
        }

        val report = tools.preflight(destination)
        assertEquals("PDF/A-3B", report.pdfAIdentification)
        assertTrue(report.findings.any { it.code == "TRANSPARENCY" })
    }

    @Test
    fun preparePdfAAddsPrintFlagToAnnotationsWithoutF(): Unit = runBlocking {
        val sourceFile = File(outputDir, "annotation-without-f.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val link = PDAnnotationLink()
            link.rectangle = PDRectangle(72f, 700f, 200f, 24f)
            page.annotations.add(link)
            document.save(sourceFile)
        }

        val destination = output("prepared-annotation-flags.pdf")
        tools.preparePdfA(Uri.fromFile(sourceFile), destination, PdfAProfile.PDF_A_2B, "Flags")

        PDDocument.load(File(destination.path!!)).use { document ->
            val annotations = document.pages.single().annotations
            assertEquals(1, annotations.size)
            assertTrue(
                "Print flag (bit 3, value 4) should be set: ${annotations.single().annotationFlags}",
                annotations.single().annotationFlags and 4 != 0
            )
        }
    }

    @Test
    fun preparePdfAAddsMissingAnnotationAppearances(): Unit = runBlocking {
        val input = File(outputDir, "annotation-appearance-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.beginText()
                stream.newLineAtOffset(50f, 760f)
                stream.showText("Annotated PDF/A")
                stream.endText()
            }
            val square = PDAnnotationSquareCircle(PDAnnotationSquareCircle.SUB_TYPE_SQUARE).apply {
                rectangle = PDRectangle(50f, 600f, 100f, 60f)
            }
            val sticky = PDAnnotationText().apply {
                rectangle = PDRectangle(400f, 700f, 20f, 20f)
            }
            val highlight = PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT).apply {
                rectangle = PDRectangle(50f, 755f, 120f, 20f)
                quadPoints = floatArrayOf(50f, 775f, 170f, 775f, 50f, 755f, 170f, 755f)
            }
            page.annotations = listOf(square, sticky, highlight)
            document.save(input)
        }

        val destination = output("prepared-annotation-appearances.pdf")
        tools.preparePdfA(
            Uri.fromFile(input),
            destination,
            PdfAProfile.PDF_A_2B,
            "Annotation appearances",
            claimConformance = true
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val annotations = document.pages.single().annotations
            assertEquals(3, annotations.size)
            for (annotation in annotations) {
                val appearance = annotation.cosObject.getCOSDictionary(COSName.getPDFName("AP"))
                assertNotNull("annotation ${annotation.subtype} should have /AP", appearance)
                val normal = appearance!!.getDictionaryObject(COSName.getPDFName("N"))
                assertTrue("annotation ${annotation.subtype} should have /N stream", normal is COSStream)
            }
            val text = PDFTextStripper().getText(document)
            assertTrue("expected text preserved, got: $text", text.contains("Annotated PDF/A"))
        }
    }

    @Test
    fun preparePdfANormalizesOptionalContentByProfile(): Unit = runBlocking {
        val input = File(outputDir, "optional-content-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.beginText()
                stream.newLineAtOffset(50f, 760f)
                stream.showText("Optional content PDF/A")
                stream.endText()
            }
            val ocg = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.getPDFName("OCG"))
                setString(COSName.NAME, "Layer 1")
            }
            val ocgs = COSArray().apply { add(ocg) }
            val d = COSDictionary().apply {
                setItem(COSName.getPDFName("OCGs"), ocgs)
                setItem(COSName.getPDFName("Order"), COSArray().apply { add(ocg) })
            }
            document.documentCatalog.cosObject.setItem(
                COSName.getPDFName("OCProperties"),
                COSDictionary().apply {
                    setItem(COSName.getPDFName("OCGs"), ocgs)
                    setItem(COSName.getPDFName("D"), d)
                }
            )
            document.save(input)
        }

        val destination2b = output("prepared-ocg-2b.pdf")
        tools.preparePdfA(
            Uri.fromFile(input),
            destination2b,
            PdfAProfile.PDF_A_2B,
            "Optional content",
            claimConformance = true
        )
        PDDocument.load(File(destination2b.path!!)).use { document ->
            val properties = document.documentCatalog.cosObject
                .getCOSDictionary(COSName.getPDFName("OCProperties"))
            assertNotNull("PDF/A-2B may keep optional content", properties)
            val config = properties!!.getCOSDictionary(COSName.getPDFName("D"))
            assertNotNull(config)
            assertEquals(
                "Default",
                config!!.getString(COSName.getPDFName("Name"))
            )
        }

        val destination1b = output("prepared-ocg-1b.pdf")
        tools.preparePdfA(
            Uri.fromFile(input),
            destination1b,
            PdfAProfile.PDF_A_1B,
            "Optional content",
            claimConformance = true
        )
        PDDocument.load(File(destination1b.path!!)).use { document ->
            assertFalse(
                "PDF/A-1B forbids OCProperties",
                document.documentCatalog.cosObject
                    .containsKey(COSName.getPDFName("OCProperties"))
            )
            val text = PDFTextStripper().getText(document)
            assertTrue("expected text preserved, got: $text", text.contains("Optional content PDF/A"))
        }
    }

    @Test
    fun preparePdfAConvertsDeviceCmykContentToRgb(): Unit = runBlocking {
        val input = File(outputDir, "cmyk-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val raw = byteArrayOf(
                0, -1, -1, 0,          // CMYK 0,1,1,0 -> red
                -1, -1, 0, 0,          // CMYK 1,1,0,0 -> blue
                -128, -128, -128, -128, // mid gray
                0, 0, 0, 0             // white
            )
            // Constructor order in pdfbox-android: width, height, bitsPerComponent.
            val image = PDImageXObject(
                document,
                ByteArrayInputStream(raw),
                null,
                2,
                2,
                8,
                cmykTestColorSpace()
            )
            PDPageContentStream(document, page).use { stream ->
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.beginText()
                stream.newLineAtOffset(50f, 760f)
                stream.showText("CMYK PDF/A")
                stream.endText()
                stream.setNonStrokingColor(0f, 1f, 1f, 0f)
                stream.addRect(50f, 500f, 100f, 40f)
                stream.fill()
                stream.setStrokingColor(1f, 0f, 0f, 0f)
                stream.setLineWidth(2f)
                stream.addRect(50f, 560f, 100f, 40f)
                stream.stroke()
                stream.drawImage(image, 200f, 500f, 50f, 50f)
            }
            document.save(input)
        }

        val destination = output("prepared-cmyk-rgb.pdf")
        tools.preparePdfA(
            Uri.fromFile(input),
            destination,
            PdfAProfile.PDF_A_2B,
            "CMYK conversion",
            claimConformance = true
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val page = document.pages.single()
            val tokens = contentTokens(page)
            val operators = operatorNames(tokens)
            assertFalse("DeviceCMYK fill operator must be converted: $operators", "k" in operators)
            assertFalse("DeviceCMYK stroke operator must be converted: $operators", "K" in operators)
            assertRgbTriplet(tokens, "rg", listOf(1f, 0f, 0f))
            assertRgbTriplet(tokens, "RG", listOf(0f, 1f, 1f))
            val text = PDFTextStripper().getText(document)
            assertTrue("expected text preserved, got: $text", text.contains("CMYK PDF/A"))

            var convertedImages = 0
            for (name in page.resources.xObjectNames) {
                val xObject = page.resources.getXObject(name)
                if (xObject !is PDImageXObject) continue
                convertedImages++
                val dict = xObject.cosObject
                val colorSpace = dict.getDictionaryObject(COSName.COLORSPACE) as? COSName
                assertEquals("DeviceRGB", colorSpace?.name)
                assertNull(
                    "converted image must not keep an SMask",
                    dict.getDictionaryObject(COSName.getPDFName("SMask"))
                )
                val bitmap = xObject.image
                assertEquals(Color.rgb(255, 0, 0), bitmap.getPixel(0, 0))
                assertEquals(Color.rgb(0, 0, 255), bitmap.getPixel(1, 0))
                assertEquals(Color.rgb(255, 255, 255), bitmap.getPixel(1, 1))
                val gray = Color.red(bitmap.getPixel(0, 1))
                assertTrue("expected mid gray pixel, got channel $gray", gray in 62..64)
            }
            assertEquals("expected one converted image XObject", 1, convertedImages)
        }
    }

    @Test
    fun preparePdfAConvertsDeviceCmykInFormsAndInlineImages(): Unit = runBlocking {
        val input = File(outputDir, "cmyk-form-inline-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val form = PDAppearanceStream(document).apply {
                bBox = PDRectangle(0f, 0f, 100f, 100f)
                resources = PDResources()
            }
            PDPageContentStream(document, form).use { stream ->
                stream.setNonStrokingColor(0f, 1f, 1f, 0f)
                stream.addRect(10f, 10f, 50f, 50f)
                stream.fill()
            }
            val resources = page.resources ?: PDResources().also { page.resources = it }
            val formName = resources.add(form)
            val content = document.document.createCOSStream()
            val bytes = ByteArrayOutputStream().apply {
                write(
                    (
                        "q /DeviceCMYK cs 0 1 1 0 sc 20 20 100 100 re f " +
                            "BI /W 2 /H 2 /CS /DeviceCMYK /BPC 8 ID "
                        ).toByteArray(Charsets.ISO_8859_1)
                )
                write(byteArrayOf(0, -1, -1, 0, -1, -1, 0, 0, -128, -128, -128, -128, 0, 0, 0, 0))
                write(" EI Q\n".toByteArray(Charsets.ISO_8859_1))
                write("/$formName Do\n".toByteArray(Charsets.ISO_8859_1))
            }.toByteArray()
            content.createOutputStream(COSName.FLATE_DECODE).use { it.write(bytes) }
            page.cosObject.setItem(COSName.CONTENTS, content)
            document.save(input)
        }

        val destination = output("prepared-cmyk-form-inline.pdf")
        tools.preparePdfA(
            Uri.fromFile(input),
            destination,
            PdfAProfile.PDF_A_2B,
            "CMYK form and inline",
            claimConformance = true
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val page = document.pages.single()
            val tokens = contentTokens(page)
            val operators = operatorNames(tokens)
            assertFalse("DeviceCMYK fill operator must be converted: $operators", "k" in operators)
            assertFalse("DeviceCMYK stroke operator must be converted: $operators", "K" in operators)
            val csIndex = tokens.indexOfFirst {
                it is Operator && (it.name == "cs" || it.name == "CS")
            }
            assertTrue("expected cs operator", csIndex > 0)
            val csName = tokens[csIndex - 1] as COSName
            assertEquals("DeviceRGB", csName.name)
            assertRgbTriplet(tokens, "sc", listOf(1f, 0f, 0f))

            val inline = tokens.filterIsInstance<Operator>().firstOrNull { it.name == "BI" }
            assertNotNull("expected inline image", inline)
            val inlineCs = inline!!.imageParameters
                ?.getDictionaryObject(COSName.getPDFName("CS")) as? COSName
            assertEquals("DeviceRGB", inlineCs?.name)
            val inlineData = inline.imageData
            assertNotNull(inlineData)
            assertTrue("inline image data too short: ${inlineData!!.size}", inlineData.size >= 12)
            val expectedRgb = byteArrayOf(
                0xFF.toByte(), 0, 0,
                0, 0, 0xFF.toByte(),
                63, 63, 63,
                0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()
            )
            assertEquals(
                "inline image pixels should be converted to RGB",
                expectedRgb.toList(),
                inlineData.copyOfRange(0, 12).toList()
            )

            var convertedForm = false
            for (name in page.resources.xObjectNames) {
                val xObject = page.resources.getXObject(name)
                if (xObject !is PDFormXObject) continue
                convertedForm = true
                val formTokens = contentTokens(xObject)
                val formOperators = operatorNames(formTokens)
                assertFalse("form CMYK fill must be converted: $formOperators", "k" in formOperators)
                assertRgbTriplet(formTokens, "rg", listOf(1f, 0f, 0f))
            }
            assertTrue("expected a converted form XObject", convertedForm)
        }
    }

    @Test
    fun preparePdfAPreservesDeviceCmykWithCmykOutputIntent(): Unit = runBlocking {
        val input = File(outputDir, "cmyk-output-intent-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val icc = ByteArray(128).apply {
                "CMYK".toByteArray(Charsets.US_ASCII).copyInto(this, 16)
                "acsp".toByteArray(Charsets.US_ASCII).copyInto(this, 36)
            }
            val intent = PDOutputIntent(document, ByteArrayInputStream(icc)).apply {
                info = "FOGRA39"
                outputCondition = "Coated FOGRA39"
                outputConditionIdentifier = "FOGRA39"
                registryName = "http://www.color.org"
            }
            document.documentCatalog.addOutputIntent(intent)
            PDPageContentStream(document, page).use { stream ->
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.beginText()
                stream.newLineAtOffset(50f, 760f)
                stream.showText("CMYK output intent")
                stream.endText()
                stream.setNonStrokingColor(0f, 1f, 1f, 0f)
                stream.addRect(50f, 500f, 100f, 40f)
                stream.fill()
            }
            document.save(input)
        }

        val destination = output("prepared-cmyk-output-intent.pdf")
        tools.preparePdfA(
            Uri.fromFile(input),
            destination,
            PdfAProfile.PDF_A_2B,
            "CMYK output intent",
            claimConformance = true
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val intents = document.documentCatalog.outputIntents
            assertEquals(1, intents.size)
            assertEquals("FOGRA39", intents.single().outputConditionIdentifier)
            val tokens = contentTokens(document.pages.single())
            val operators = operatorNames(tokens)
            assertTrue(
                "DeviceCMYK content with a CMYK OutputIntent must be preserved: $operators",
                "k" in operators
            )
            assertFalse("no RGB conversion expected: $operators", "rg" in operators)
            val text = PDFTextStripper().getText(document)
            assertTrue("expected text preserved, got: $text", text.contains("CMYK output intent"))
        }
    }

    @Test
    fun operationsTruncateExistingDestination(): Unit = runBlocking {
        val large = File(outputDir, "truncate-large-source.pdf")
        PDDocument().use { document ->
            repeat(3) { index ->
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.setFont(PDType1Font.HELVETICA, 12f)
                    stream.beginText()
                    stream.newLineAtOffset(50f, 760f)
                    stream.showText("Large destination truncation source page $index")
                    stream.endText()
                }
            }
            document.save(large)
        }
        val small = File(outputDir, "truncate-small-source.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.beginText()
                stream.newLineAtOffset(50f, 760f)
                stream.showText("Small destination truncation source")
                stream.endText()
            }
            document.save(small)
        }

        val destination = output("truncate-destination.pdf")
        tools.merge(listOf(Uri.fromFile(large)), destination)
        val firstLength = File(destination.path!!).length()
        tools.merge(listOf(Uri.fromFile(small)), destination)
        val secondLength = File(destination.path!!).length()
        assertTrue(
            "replacing an existing destination must truncate it ($firstLength -> $secondLength)",
            secondLength < firstLength
        )
        PDDocument.load(File(destination.path!!)).use { document ->
            assertEquals(1, document.numberOfPages)
            val text = PDFTextStripper().getText(document)
            assertTrue("expected small document text, got: $text", text.contains("Small destination truncation source"))
        }
    }

    @Test
    fun nUpComposesSourcePagesAndCompareTextFindsChanges(): Unit = runBlocking {
        val nupDestination = output("nup.pdf")
        tools.nUp(
            Uri.fromFile(source),
            nupDestination,
            PdfNupOptions(columns = 2, rows = 2, dpi = 72)
        )
        PDDocument.load(File(nupDestination.path!!)).use { document ->
            assertEquals(1, document.numberOfPages)
            assertEquals(PDRectangle.A4.width, document.pages[0].mediaBox.width, 0.5f)
        }

        val same = tools.compareText(Uri.fromFile(source), Uri.fromFile(source))
        assertTrue(same.identicalText)
        assertEquals(3, same.leftPageCount)
        assertEquals(3, same.rightPageCount)

        val different = output("different.pdf")
        tools.addWatermark(Uri.fromFile(source), different, "DIFFERENT", 24f)
        val changed = tools.compareText(Uri.fromFile(source), different)
        assertTrue(!changed.identicalText)
        assertTrue(changed.pages.any { it.changed })
    }

    @Test
    fun visualDiffDetectsChangedAndMissingPages() = runBlocking {
        val same = tools.visualDiff(Uri.fromFile(source), Uri.fromFile(source))
        assertTrue(same.identical)
        assertEquals(3, same.leftPageCount)
        assertEquals(3, same.rightPageCount)
        assertTrue(same.pages.all { !it.changed && it.differenceRatio == 0f })

        val different = output("visual-different.pdf")
        tools.addWatermark(Uri.fromFile(source), different, "DIFFERENT", 24f)
        val changed = tools.visualDiff(Uri.fromFile(source), different)
        assertFalse(changed.identical)
        assertTrue(changed.pages.any { it.changed })
        assertTrue(
            changed.pages.any { it.presentInLeft && it.presentInRight && it.differenceRatio > 0f }
        )

        val single = output("visual-single.pdf")
        tools.extractPages(Uri.fromFile(source), listOf(0), single)
        val fewer = tools.visualDiff(Uri.fromFile(source), single)
        assertEquals(3, fewer.leftPageCount)
        assertEquals(1, fewer.rightPageCount)
        assertEquals(3, fewer.pages.size)
        assertFalse(fewer.pages[0].changed)
        assertTrue(fewer.pages[1].changed)
        assertFalse(fewer.pages[1].presentInRight)
    }

    @Test
    fun nUpRejectsInvalidLayout(): Unit = runBlocking {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                tools.nUp(
                    Uri.fromFile(source),
                    output("bad-nup.pdf"),
                    PdfNupOptions(columns = 0, rows = 2)
                )
            }
        }
    }

    @Test
    fun arabicWatermarkEmbedsFontAndKeepsText() = runBlocking {
        val destination = output("arabic-watermarked.pdf")
        val text = "علامة مائية"
        tools.addWatermark(Uri.fromFile(source), destination, text)

        PDDocument.load(File(destination.path!!)).use { document ->
            val page = document.pages[0]
            val fonts = page.resources.fontNames.map { page.resources.getFont(it) }
            assertTrue(
                "expected an embedded Type0 Arabic font, got $fonts",
                fonts.any { it is PDType0Font && it.isEmbedded }
            )
            val extracted = PDFTextStripper().getText(document)
            val normalized = java.text.Normalizer.normalize(extracted, java.text.Normalizer.Form.NFKC)
            val extractedLetters = normalized.filter { !it.isWhitespace() }.toSet()
            val expectedLetters = text.filter { !it.isWhitespace() }.toSet()
            assertTrue(
                "Arabic watermark missing from extracted text: $normalized",
                extractedLetters.containsAll(expectedLetters)
            )
        }
    }

    @Test
    fun addsListsAndExtractsAttachments() = runBlocking {
        val payload = File(outputDir, "notes.txt").apply { writeText("attachment payload") }
        val destination = output("with-attachments.pdf")
        tools.addAttachments(
            Uri.fromFile(source),
            destination,
            listOf(
                PdfAttachmentInput("notes.txt", Uri.fromFile(payload), "Reading notes"),
                PdfAttachmentInput("second.bin", Uri.fromFile(payload))
            )
        )

        val listed = tools.listAttachments(destination)
        assertEquals(listOf("notes.txt", "second.bin"), listed.map { it.name })
        val notes = listed.first { it.name == "notes.txt" }
        assertEquals("Reading notes", notes.description)
        assertEquals(payload.length().toInt(), notes.sizeBytes)

        val extracted = File(outputDir, "extracted.txt")
        tools.extractAttachment(destination, "notes.txt", Uri.fromFile(extracted))
        assertEquals("attachment payload", extracted.readText())

        val missing = File(outputDir, "missing.txt")
        try {
            tools.extractAttachment(destination, "missing.txt", Uri.fromFile(missing))
            fail("expected missing attachment to fail")
        } catch (e: BilanPdfException) {
            assertTrue(e.message.orEmpty().contains("not found"))
        }
    }

    @Test
    fun protectWithPasswordEncryptsTheCopy() = runBlocking {
        val destination = output("protected.pdf")
        tools.protectWithPassword(Uri.fromFile(source), destination, "secret")

        val file = File(destination.path!!)
        assertThrows(InvalidPasswordException::class.java) { PDDocument.load(file) }

        PDDocument.load(file, "secret").use {
            assertEquals(3, it.numberOfPages)
        }
    }

    @Test
    fun wrongPasswordIsReportedAsDocumentPasswordException() = runBlocking {
        val protectedUri = output("protected-password-error.pdf")
        tools.protectWithPassword(Uri.fromFile(source), protectedUri, "secret")
        assertThrows(DocumentPasswordException::class.java) {
            runBlocking {
                tools.preparePdfA(
                    protectedUri,
                    output("password-error.pdf"),
                    PdfAProfile.PDF_A_2B,
                    null,
                    "wrong"
                )
            }
        }
        val prepared = tools.preparePdfA(
            protectedUri,
            output("password-ok.pdf"),
            PdfAProfile.PDF_A_2B,
            null,
            "secret"
        )
        assertTrue(prepared.xmpWritten)
    }

    @Test
    fun imagesToPdfCreatesOnePagePerImage() = runBlocking {
        val first = File(outputDir, "first.png").apply {
            val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val second = File(outputDir, "second.png").apply {
            val bitmap = Bitmap.createBitmap(60, 90, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }

        val destination = output("images.pdf")
        tools.imagesToPdf(listOf(Uri.fromFile(first), Uri.fromFile(second)), destination)

        PDDocument.load(File(destination.path!!)).use {
            assertEquals(2, it.numberOfPages)
            assertEquals(120f, it.pages[0].mediaBox.width, 0.5f)
            assertEquals(80f, it.pages[0].mediaBox.height, 0.5f)
        }
    }

    @Test
    fun imagesToPdfSubsamplesOversizedSourceImages() = runBlocking {
        val largeImage = File(outputDir, "large-source.png").apply {
            val bitmap = Bitmap.createBitmap(2560, 1440, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }

        val destination = output("large-images-subsampled.pdf")
        tools.imagesToPdf(listOf(Uri.fromFile(largeImage)), destination)

        PDDocument.load(File(destination.path!!)).use { document ->
            assertEquals(1, document.numberOfPages)
            val page = document.pages[0]
            assertTrue(
                "decoded page should be bounded by 2048: ${page.mediaBox.width}x${page.mediaBox.height}",
                page.mediaBox.width <= 2048f && page.mediaBox.height <= 2048f
            )
            assertEquals(16f / 9f, page.mediaBox.width / page.mediaBox.height, 0.02f)
        }
    }

    @Test
    fun extractTextReturnsTheDocumentText() = runBlocking {
        val text = tools.extractText(Uri.fromFile(source))
        assertTrue(text.contains("Page 1"))
    }

    @Test
    fun removePasswordWritesAnUnprotectedCopy() = runBlocking {
        val protectedFile = File(outputDir, "protected.pdf")
        tools.protectWithPassword(Uri.fromFile(source), Uri.fromFile(protectedFile), "secret")

        val decrypted = output("decrypted.pdf")
        tools.removePassword(Uri.fromFile(protectedFile), "secret", decrypted)

        PDDocument.load(File(decrypted.path!!)).use {
            assertEquals(3, it.numberOfPages)
        }
    }

    @Test
    fun removePasswordAcceptsBothDistinctOwnerAndUserPasswords() = runBlocking {
        val encrypted = File(outputDir, "distinct-owner-user-passwords.pdf")
        PDDocument.load(source).use { document ->
            val policy = StandardProtectionPolicy(
                "owner-secret",
                "user-secret",
                AccessPermission()
            )
            policy.encryptionKeyLength = 128
            document.protect(policy)
            document.save(encrypted)
        }

        assertThrows(InvalidPasswordException::class.java) {
            PDDocument.load(encrypted)
        }
        PDDocument.load(encrypted, "user-secret").use {
            assertEquals(3, it.numberOfPages)
        }
        PDDocument.load(encrypted, "owner-secret").use {
            assertEquals(3, it.numberOfPages)
        }

        val removedWithUser = output("distinct-password-user-removed.pdf")
        tools.removePassword(Uri.fromFile(encrypted), "user-secret", removedWithUser)
        PDDocument.load(File(removedWithUser.path!!)).use { document ->
            assertFalse(document.isEncrypted)
            assertEquals(3, document.numberOfPages)
        }

        val removedWithOwner = output("distinct-password-owner-removed.pdf")
        tools.removePassword(Uri.fromFile(encrypted), "owner-secret", removedWithOwner)
        PDDocument.load(File(removedWithOwner.path!!)).use { document ->
            assertFalse(document.isEncrypted)
            assertEquals(3, document.numberOfPages)
        }
    }

    private fun createFormPdf(file: File) {
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.LETTER)
            document.addPage(page)

            val form = PDAcroForm(document)
            document.documentCatalog.acroForm = form

            val field = PDTextField(form).apply {
                partialName = "name"
                defaultAppearance = "/Helv 12 Tf 0 g"
            }
            form.fields.add(field)

            val widget = PDAnnotationWidget().apply {
                this.page = page
                rectangle = PDRectangle(50f, 700f, 200f, 20f)
            }
            field.widgets.add(widget)
            page.annotations.add(widget)

            form.defaultResources = PDResources().apply {
                put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            }
            document.save(file)
        }
    }

    @Test
    fun listsAndFillsFormFields() = runBlocking {
        val form = File(outputDir, "form.pdf")
        createFormPdf(form)

        val fields = tools.formFields(Uri.fromFile(form))
        assertEquals(1, fields.size)
        assertEquals("name", fields.single().name)

        val filled = output("filled.pdf")
        tools.fillForm(Uri.fromFile(form), mapOf("name" to "Bilan"), filled)

        PDDocument.load(File(filled.path!!)).use {
            assertEquals(
                "Bilan",
                it.documentCatalog.acroForm.getField("name")!!.valueAsString
            )
        }
    }

    @Test
    fun stampsAnImageOnThePage() = runBlocking {
        val stamp = File(outputDir, "stamp.png").apply {
            val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }

        val destination = output("stamped.pdf")
        tools.stampImage(
            source = Uri.fromFile(source),
            image = Uri.fromFile(stamp),
            placement = PdfStampPlacement(
                pageIndex = 0,
                left = 0.5f,
                top = 0.5f,
                width = 0.3f,
                height = 0.1f
            ),
            destination = destination
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val rendered = PDFRenderer(document).renderImage(0)
            try {
                val x = (rendered.width * 0.65f).toInt()
                val y = (rendered.height * 0.55f).toInt()
                val pixel = rendered.getPixel(x, y)
                assertTrue("expected a red stamp, got $pixel", Color.red(pixel) > 200)
            } finally {
                rendered.recycle()
            }
        }
    }

    @Test
    fun stampImageSubsamplesOversizedSourceBitmap() = runBlocking {
        val stamp = File(outputDir, "stamp-oversized.png").apply {
            val bitmap = Bitmap.createBitmap(2560, 1440, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val destination = output("stamped-oversized.pdf")

        tools.stampImage(
            source = Uri.fromFile(source),
            image = Uri.fromFile(stamp),
            placement = PdfStampPlacement(
                pageIndex = 0,
                left = 0.40f,
                top = 0.40f,
                width = 0.20f,
                height = 0.10f
            ),
            destination = destination
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val images = document.pages[0].resources.xObjectNames
                .mapNotNull { name -> document.pages[0].resources.getXObject(name) as? PDImageXObject }
            assertTrue("expected stamp image XObject", images.isNotEmpty())
            val stampImage = images.maxByOrNull { it.width * it.height }!!
            assertTrue(
                "stamp source should be subsampled below 2048, got ${stampImage.width}x${stampImage.height}",
                stampImage.width <= 2048 && stampImage.height <= 2048
            )

            val rendered = PDFRenderer(document).renderImage(0, 1f)
            try {
                val pixel = rendered.getPixel(
                    (rendered.width * 0.50f).toInt(),
                    (rendered.height * 0.45f).toInt()
                )
                assertTrue(
                    "expected red stamp after subsampling, got #${Integer.toHexString(pixel)}",
                    Color.red(pixel) > 200 && Color.green(pixel) < 100 && Color.blue(pixel) < 100
                )
            } finally {
                rendered.recycle()
            }
        }
    }

    @Test
    fun stampsAnImageAtVisualTopRightOnRotatedPage() = runBlocking {
        val rotatedSource = File(outputDir, "stamp-rotated-source.pdf")
        createPdfWithLayout(rotatedSource, emptyList(), rotation = 90)
        val stamp = File(outputDir, "stamp-rotated.png").apply {
            val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }

        val destination = output("stamped-rotated.pdf")
        tools.stampImage(
            source = Uri.fromFile(rotatedSource),
            image = Uri.fromFile(stamp),
            placement = PdfStampPlacement(
                pageIndex = 0,
                left = 0.80f,
                top = 0.05f,
                width = 0.15f,
                height = 0.10f
            ),
            destination = destination
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            assertEquals(90, document.pages[0].rotation)
            val rendered = PDFRenderer(document).renderImage(0, 2f)
            try {
                val x = (rendered.width * 0.875f).toInt()
                val y = (rendered.height * 0.100f).toInt()
                val pixel = rendered.getPixel(x, y)
                assertTrue(
                    "expected red stamp at visual top-right, got #${Integer.toHexString(pixel)}",
                    Color.red(pixel) > 200 && Color.green(pixel) < 100 && Color.blue(pixel) < 100
                )
            } finally {
                rendered.recycle()
            }
        }
    }

    @Test
    fun extractsEmbeddedImagesWithMetadata() = runBlocking {
        val first = File(outputDir, "extract-first.png").apply {
            val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val second = File(outputDir, "extract-second.png").apply {
            val bitmap = Bitmap.createBitmap(60, 90, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val pdf = output("with-images.pdf")
        tools.imagesToPdf(listOf(Uri.fromFile(first), Uri.fromFile(second)), pdf)

        val extracted = tools.extractImages(pdf) { slot ->
            Uri.fromFile(File(outputDir, "out-${slot.imageIndex}.img"))
        }

        assertEquals(2, extracted.size)
        assertEquals(listOf(0, 1), extracted.map { it.slot.pageIndex })
        assertEquals(listOf(0, 1), extracted.map { it.slot.imageIndex })
        assertEquals(listOf(120, 60), extracted.map { it.slot.width })
        assertEquals(listOf(80, 90), extracted.map { it.slot.height })
        extracted.forEach { image ->
            val file = File(image.destination.path!!)
            assertTrue(file.isFile)
            assertTrue(file.length() > 0L)
            BitmapFactory.decodeFile(file.absolutePath)?.let { decoded ->
                try {
                    assertEquals(image.slot.width, decoded.width)
                    assertEquals(image.slot.height, decoded.height)
                } finally {
                    decoded.recycle()
                }
            } ?: fail("cannot decode ${file.name}")
        }
    }

    @Test
    fun extractImagesFindsImagesInsideFormXObjects() = runBlocking {
        val png = File(outputDir, "form-image.png").apply {
            val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.MAGENTA)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val pdf = output("with-form-image.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(
                document,
                png.readBytes(),
                "form-image"
            )
            val form = PDFormXObject(document).apply {
                setBBox(PDRectangle(64f, 48f))
                resources = PDResources().apply { put(COSName.getPDFName("Im0"), image) }
            }
            PDPageContentStream(
                document,
                form,
                form.contentStream.createOutputStream()
            ).use { stream ->
                stream.drawImage(image, 0f, 0f, 64f, 48f)
            }
            page.resources = PDResources().apply { put(COSName.getPDFName("Fm0"), form) }
            PDPageContentStream(document, page).use { stream ->
                stream.drawForm(form)
            }
            document.save(File(pdf.path!!))
        }

        val extracted = tools.extractImages(pdf) { slot ->
            Uri.fromFile(File(outputDir, "form-out-${slot.imageIndex}.png"))
        }
        assertEquals(1, extracted.size)
        assertEquals(0, extracted.single().slot.pageIndex)
        assertEquals(64, extracted.single().slot.width)
        assertEquals(48, extracted.single().slot.height)
        assertEquals("Im0", extracted.single().slot.name)
        assertTrue(File(extracted.single().destination.path!!).length() > 0)
    }

    @Test
    fun preflightReportsFontsImagesXmpActiveContentAndEncryption() = runBlocking {
        val input = File(outputDir, "preflight.pdf")
        val imageBitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        imageBitmap.eraseColor(Color.RED)
        val imageBytes = ByteArrayOutputStream().use { out ->
            imageBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            imageBitmap.recycle()
            out.toByteArray()
        }
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(document, imageBytes, "img")
            PDPageContentStream(document, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(50f, 700f)
                stream.showText("Preflight")
                stream.endText()
                stream.drawImage(image, 50f, 500f, 32f, 24f)
            }
            val resources = page.resources ?: PDResources().also { page.resources = it }
            resources.put(
                COSName.getPDFName("GS0"),
                PDExtendedGraphicsState().apply { setNonStrokingAlphaConstant(0.5f) }
            )
            val xmp = "<?xpacket begin='' id='W5M0MpCehiHzreSzNTczkc9d'?>" +
                "<x:xmpmeta xmlns:x='adobe:ns:meta/'>" +
                "<rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#'>" +
                "<rdf:Description rdf:about='' xmlns:pdfaid='http://www.aiim.org/pdfa/ns/id/'>" +
                "<pdfaid:part>2</pdfaid:part><pdfaid:conformance>B</pdfaid:conformance>" +
                "</rdf:Description></rdf:RDF></x:xmpmeta>" +
                "<?xpacket end='w'?>"
            document.documentCatalog.metadata =
                PDMetadata(document, xmp.byteInputStream(Charsets.UTF_8))
            document.documentCatalog.openAction = PDActionJavaScript("app.alert('x')")
            document.save(input)
        }

        val report = tools.preflight(Uri.fromFile(input))
        assertEquals(1, report.pageCount)
        assertFalse(report.encrypted)
        assertTrue(report.hasXmpMetadata)
        assertEquals("PDF/A-2B", report.pdfAIdentification)
        assertTrue(report.imageCount >= 1)
        assertTrue(report.fonts.any { !it.embedded })
        assertTrue(report.findings.any { it.code == "ACTIVE_CONTENT_OPEN_ACTION" })
        assertTrue(report.findings.any { it.code == "FONT_NOT_EMBEDDED" })
        assertTrue(report.findings.any { it.code == "TRANSPARENCY" })
        assertFalse(report.hasErrors)

        val protectedFile = output("preflight-protected.pdf")
        tools.protectWithPassword(Uri.fromFile(input), protectedFile, "secret")
        val protectedReport = tools.preflight(protectedFile, "secret")
        assertTrue(protectedReport.encrypted)
        assertTrue(protectedReport.findings.any { it.code == "ENCRYPTED" })
        assertEquals(report.pageCount, protectedReport.pageCount)
    }

    @Test
    fun extractImagesSkipsWhenDestinationReturnsNull() = runBlocking {
        val image = File(outputDir, "skip.png").apply {
            val bitmap = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.GREEN)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val pdf = output("skip-images.pdf")
        tools.imagesToPdf(listOf(Uri.fromFile(image)), pdf)

        val extracted = tools.extractImages(pdf) { null }

        assertTrue(extracted.isEmpty())
    }

    @Test
    fun compressPdfShrinksLargeImages() = runBlocking {
        val noisy = File(outputDir, "noisy.png").apply {
            val bitmap = Bitmap.createBitmap(1600, 1600, Bitmap.Config.ARGB_8888)
            val random = java.util.Random(42)
            val pixels = IntArray(bitmap.width * bitmap.height)
            for (index in pixels.indices) {
                pixels[index] = Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            }
            bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val pdf = output("large-images.pdf")
        tools.imagesToPdf(listOf(Uri.fromFile(noisy)), pdf)
        val originalSize = File(pdf.path!!).length()

        val compressed = output("compressed.pdf")
        val replaced = tools.compressPdf(
            source = pdf,
            destination = compressed,
            maxImageDimension = 400,
            jpegQuality = 60
        )

        assertTrue("expected at least one recompressed image", replaced >= 1)
        val compressedSize = File(compressed.path!!).length()
        assertTrue(
            "expected the copy to shrink ($originalSize -> $compressedSize)",
            compressedSize < originalSize
        )
        PDDocument.load(File(compressed.path!!)).use {
            assertEquals(1, it.numberOfPages)
        }
    }

    @Test
    fun addsATextFieldThatCanBeFilled() = runBlocking {
        val created = output("field-created.pdf")
        tools.addTextField(
            source = Uri.fromFile(source),
            field = PdfTextWidget(
                pageIndex = 0,
                name = "email",
                left = 72f,
                bottom = 600f,
                width = 220f,
                height = 24f,
                fontSize = 11f
            ),
            destination = created
        )

        val fields = tools.formFields(created)
        assertEquals(1, fields.size)
        assertEquals("email", fields.single().name)
        assertEquals(PdfFormFieldKind.TEXT, fields.single().kind)

        val filled = output("field-filled.pdf")
        tools.fillForm(created, mapOf("email" to "reader@example.com"), filled)

        PDDocument.load(File(filled.path!!)).use {
            assertEquals(
                "reader@example.com",
                it.documentCatalog.acroForm.getField("email")!!.valueAsString
            )
        }
    }

    @Test
    fun addsACheckBoxThatCanBeCheckedAndCleared() = runBlocking {
        val created = output("checkbox.pdf")
        tools.addCheckBox(
            source = Uri.fromFile(source),
            widget = PdfCheckBoxWidget(
                pageIndex = 0,
                name = "agree",
                left = 72f,
                bottom = 520f,
                width = 18f,
                height = 18f,
                checked = true
            ),
            destination = created
        )

        val fields = tools.formFields(created)
        assertEquals(1, fields.size)
        assertEquals("agree", fields.single().name)
        assertEquals(PdfFormFieldKind.CHECKBOX, fields.single().kind)

        val cleared = output("checkbox-cleared.pdf")
        tools.fillForm(created, mapOf("agree" to "off"), cleared)
        PDDocument.load(File(cleared.path!!)).use {
            assertEquals("Off", it.documentCatalog.acroForm.getField("agree")!!.valueAsString)
        }
    }

    @Test
    fun addsAChoiceFieldWithOptions() = runBlocking {
        val created = output("choice.pdf")
        tools.addChoiceField(
            source = Uri.fromFile(source),
            widget = PdfChoiceWidget(
                pageIndex = 0,
                name = "level",
                left = 72f,
                bottom = 460f,
                width = 160f,
                height = 22f,
                options = listOf("Beginner", "Intermediate", "Expert"),
                selected = listOf("Intermediate")
            ),
            destination = created
        )

        val fields = tools.formFields(created)
        assertEquals(1, fields.size)
        assertEquals("level", fields.single().name)
        assertEquals(PdfFormFieldKind.CHOICE, fields.single().kind)
        assertEquals(listOf("Beginner", "Intermediate", "Expert"), fields.single().options)

        val filled = output("choice-filled.pdf")
        tools.fillForm(created, mapOf("level" to "Expert"), filled)
        PDDocument.load(File(filled.path!!)).use {
            assertTrue(
                it.documentCatalog.acroForm.getField("level")!!.valueAsString.contains("Expert")
            )
        }
    }

    @Test
    fun addsARadioGroupAndSelectsAnOption() = runBlocking {
        val created = output("radio.pdf")
        tools.addRadioGroup(
            source = Uri.fromFile(source),
            widget = PdfRadioGroupWidget(
                pageIndex = 0,
                name = "color",
                left = 72f,
                bottom = 400f,
                width = 16f,
                height = 16f,
                options = listOf("Red", "Green", "Blue"),
                selected = "Green"
            ),
            destination = created
        )

        val fields = tools.formFields(created)
        assertEquals(1, fields.size)
        assertEquals("color", fields.single().name)
        assertEquals(PdfFormFieldKind.RADIO, fields.single().kind)

        val filled = output("radio-filled.pdf")
        tools.fillForm(created, mapOf("color" to "Blue"), filled)
        PDDocument.load(File(filled.path!!)).use {
            assertTrue(
                it.documentCatalog.acroForm.getField("color")!!.valueAsString.contains("Blue")
            )
        }
    }

    @Test
    fun flattenFormBakesFieldsIntoThePage() = runBlocking {
        val form = File(outputDir, "flatten-form.pdf")
        createFormPdf(form)
        val filled = output("flatten-filled.pdf")
        tools.fillForm(Uri.fromFile(form), mapOf("name" to "Bilan"), filled)

        val flattened = output("flattened.pdf")
        val count = tools.flattenForm(filled, flattened)

        assertEquals(1, count)
        PDDocument.load(File(flattened.path!!)).use {
            assertEquals(null, it.documentCatalog.acroForm)
            assertTrue(it.pages[0].annotations.isEmpty())
        }
    }

    /**
     * Collects the decoded string operands from every stream in the PDF, so
     * hex-encoded text such as `<534543524554>` is checked as `SECRET`.
     */
    private fun pdfStreamStrings(file: File): String {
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
                val parser = PDFStreamParser(bytes)
                try {
                    parser.parse()
                } catch (_: Exception) {
                    continue
                }
                for (token in parser.tokens) {
                    if (token is COSString) {
                        builder.append(token.string).append('\n')
                    }
                }
            }
        }
        return builder.toString()
    }

    private fun createPdfWithLines(file: File, vararg lines: Pair<String, Float>) {
        createPdfWithLayout(file, lines.map { Triple(it.first, 72f, it.second) })
    }

    private fun createPdfWithLayout(
        file: File,
        lines: List<Triple<String, Float, Float>>,
        rotation: Int = 0,
        mediaBox: PDRectangle = PDRectangle.A4,
        cropBox: PDRectangle? = null,
        annotations: List<Pair<String, PDRectangle>> = emptyList()
    ) {
        PDDocument().use { document ->
            val page = PDPage(mediaBox)
            page.rotation = rotation
            if (cropBox != null) page.cropBox = cropBox
            for ((text, rect) in annotations) {
                val annotation = PDAnnotationText()
                annotation.contents = text
                annotation.rectangle = rect
                page.annotations.add(annotation)
            }
            document.addPage(page)
            PDPageContentStream(document, page).use { stream ->
                // A separate text object per line, so surgical redaction can
                // remove one line while keeping the other.
                for ((text, x, y) in lines) {
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(x, y)
                    stream.showText(text)
                    stream.endText()
                }
            }
            document.save(file)
        }
    }

    private fun createPdfWithUnusedAndBrokenReference(file: File) {
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R /Broken 99 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >>",
            "<< /Type /Unused /Note (orphan object) >>"
        )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = IntArray(objects.size + 1)
        for ((index, body) in objects.withIndex()) {
            offsets[index + 1] = out.length
            out.append(index + 1).append(" 0 obj\n")
                .append(body).append("\nendobj\n")
        }
        val xrefOffset = out.length
        out.append("xref\n0 ").append(objects.size + 1).append('\n')
        out.append("0000000000 65535 f \n")
        for (index in 1..objects.size) {
            out.append(String.format("%010d 00000 n \n", offsets[index]))
        }
        out.append("trailer\n<< /Size ")
            .append(objects.size + 1)
            .append(" /Root 1 0 R >>\nstartxref\n")
            .append(xrefOffset)
            .append("\n%%EOF\n")
        file.writeText(out.toString(), Charsets.ISO_8859_1)
    }

    private fun createSimplePdf(file: File, vararg texts: String) {
        PDDocument().use { document ->
            for (text in texts) {
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 18f)
                    stream.newLineAtOffset(72f, 700f)
                    stream.showText(text)
                    stream.endText()
                }
            }
            document.save(file)
        }
    }

    @Test
    fun insertPagesMergesAtTheGivenIndex() = runBlocking {
        val other = File(outputDir, "other.pdf")
        createSimplePdf(other, "Inserted A", "Inserted B")

        val destination = output("inserted.pdf")
        tools.insertPages(Uri.fromFile(source), Uri.fromFile(other), atIndex = 1, destination)

        val file = File(destination.path!!)
        PDDocument.load(file).use { assertEquals(5, it.numberOfPages) }
        assertTrue(pageText(file, 1).contains("Page 1"))
        assertTrue(pageText(file, 2).contains("Inserted A"))
        assertTrue(pageText(file, 3).contains("Inserted B"))
        assertTrue(pageText(file, 4).contains("Page 2"))
    }

    @Test
    fun cropPagesShrinksTheCropBox() = runBlocking {
        val destination = output("cropped.pdf")
        tools.cropPages(
            source = Uri.fromFile(source),
            pages = listOf(0),
            margins = PdfCropMargins(left = 0.1f, top = 0.1f, right = 0.1f, bottom = 0.1f),
            destination = destination
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            val original = document.pages[0].mediaBox
            val cropped = document.pages[0].cropBox
            assertEquals(original.width * 0.8f, cropped.width, 1f)
            assertEquals(original.height * 0.8f, cropped.height, 1f)
            assertEquals(document.pages[1].mediaBox.width, document.pages[1].cropBox.width, 1f)
        }
    }

    @Test
    fun setMetadataUpdatesTheDocumentInfo() = runBlocking {
        val destination = output("metadata.pdf")
        tools.setMetadata(
            source = Uri.fromFile(source),
            destination = destination,
            title = "Bilan",
            author = "Designer",
            keywords = "pdf, arabic"
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            assertEquals("Bilan", document.documentInformation.title)
            assertEquals("Designer", document.documentInformation.author)
            assertEquals("pdf, arabic", document.documentInformation.keywords)
        }
    }

    @Test
    fun redactsTextFromThePageContent() = runBlocking {
        val source = File(outputDir, "redact-source.pdf")
        createSimplePdf(source, "SECRET", "SECOND PAGE")

        val destination = output("redacted.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.8f, 0.35f))),
            destination = destination
        )

        val file = File(destination.path!!)
        PDDocument.load(file).use {
            assertTrue(pageText(file, 1).isBlank())
            assertTrue(pageText(file, 2).contains("SECOND PAGE"))
        }
        assertTrue(
            "redacted text is still in the file",
            !file.readBytes().toString(Charsets.ISO_8859_1).contains("SECRET")
        )
    }

    @Test
    fun redactsAnEncryptedDocumentWithItsPassword() = runBlocking {
        val source = File(outputDir, "redact-protected-source.pdf")
        createSimplePdf(source, "SECRET")
        val protected = output("redact-protected.pdf")
        tools.protectWithPassword(Uri.fromFile(source), protected, "secret")

        val destination = output("redacted-protected.pdf")
        tools.redact(
            source = protected,
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.8f, 0.35f))),
            destination = destination,
            password = "secret"
        )

        PDDocument.load(File(destination.path!!)).use { document ->
            assertTrue(PDFTextStripper().getText(document).isBlank())
        }
    }

    @Test
    fun redactsOverlappingRegionsOnSeveralPages() = runBlocking {
        val source = File(outputDir, "redact-multi.pdf")
        createSimplePdf(source, "ONE", "TWO", "THREE")

        val destination = output("redacted-multi.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(
                0 to listOf(
                    RectF(0f, 0f, 0.5f, 0.5f),
                    RectF(0.25f, 0.25f, 0.75f, 0.75f)
                ),
                2 to listOf(RectF(0.1f, 0.1f, 0.9f, 0.9f))
            ),
            destination = destination
        )

        val file = File(destination.path!!)
        PDDocument.load(file).use {
            assertTrue(pageText(file, 1).isBlank())
            assertTrue(pageText(file, 2).contains("TWO"))
            assertTrue(pageText(file, 3).isBlank())
        }
    }

    @Test
    fun surgicalRedactionRemovesOnlyIntersectingObjectsAndPaintsBlack() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-source.pdf")
        createPdfWithLines(source, "SECRET" to 700f, "KEEP" to 500f)

        val destination = output("surgical.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.10f, 0.60f, 0.22f))),
            destination = destination,
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        val text = pageText(file, 1)
        assertTrue("expected KEEP to remain, got: $text", text.contains("KEEP"))
        assertTrue("SECRET should be removed, got: $text", !text.contains("SECRET"))
        val strings = pdfStreamStrings(file)
        assertTrue(
            "KEEP should still be stored in the PDF streams; strings=$strings",
            strings.contains("KEEP")
        )
        assertTrue(
            "SECRET should not remain in any PDF stream; strings=$strings",
            !strings.contains("SECRET")
        )

        // The painted black rectangle is visible at the center of the region.
        PDDocument.load(file).use { document ->
            val bitmap = PDFRenderer(document).renderImage(0, 1f)
            try {
                val pixel = bitmap.getPixel(
                    (0.30f * bitmap.width).toInt(),
                    (0.16f * bitmap.height).toInt()
                )
                assertTrue(
                    "expected black redaction box, got #${Integer.toHexString(pixel)}",
                    Color.red(pixel) < 16 && Color.green(pixel) < 16 && Color.blue(pixel) < 16
                )
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun surgicalRedactionKeepsOtherPagesAndSupportsPassword() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-multi-source.pdf")
        createSimplePdf(source, "SECRET", "SECOND PAGE")
        val protected = output("surgical-multi-protected.pdf")
        tools.protectWithPassword(Uri.fromFile(source), protected, "secret")

        val destination = output("surgical-multi.pdf")
        tools.redact(
            source = protected,
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.8f, 0.35f))),
            destination = destination,
            password = "secret",
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        assertTrue(!pageText(file, 1).contains("SECRET"))
        assertTrue(pageText(file, 2).contains("SECOND PAGE"))
    }

    @Test
    fun surgicalRedactionRejectsWrongPasswordAndBadPage() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-protected-source.pdf")
        createSimplePdf(source, "SECRET")
        val protected = output("surgical-protected.pdf")
        tools.protectWithPassword(Uri.fromFile(source), protected, "secret")

        try {
            tools.redact(
                source = protected,
                regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.05f, 0.8f, 0.35f))),
                destination = output("surgical-wrong-password.pdf"),
                password = "wrong",
                mode = RedactionMode.SURGICAL
            )
            fail("expected DocumentPasswordException")
        } catch (_: DocumentPasswordException) {
            // expected
        }

        try {
            tools.redact(
                source = Uri.fromFile(source),
                regionsByPage = mapOf(3 to listOf(RectF(0.05f, 0.05f, 0.8f, 0.35f))),
                destination = output("surgical-bad-page.pdf"),
                mode = RedactionMode.SURGICAL
            )
            fail("expected PageIndexOutOfBoundsException")
        } catch (_: PageIndexOutOfBoundsException) {
            // expected
        }
    }

    @Test
    fun surgicalRedactionSupportsMultipleRegionsOnOnePage() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-regions-source.pdf")
        createPdfWithLayout(
            source,
            listOf(
                Triple("SECRET", 72f, 700f),
                Triple("ALSO", 72f, 620f),
                Triple("KEEP", 72f, 450f)
            )
        )
        val destination = output("surgical-regions.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(
                0 to listOf(
                    RectF(0.05f, 0.10f, 0.60f, 0.22f),
                    // Reversed corners normalize to the second line.
                    RectF(0.60f, 0.35f, 0.05f, 0.22f)
                )
            ),
            destination = destination,
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        val text = pageText(file, 1)
        assertTrue("expected KEEP to remain, got: $text", text.contains("KEEP"))
        assertTrue("SECRET should be removed, got: $text", !text.contains("SECRET"))
        assertTrue("ALSO should be removed, got: $text", !text.contains("ALSO"))
        val strings = pdfStreamStrings(file)
        assertTrue("KEEP should remain in the page stream", strings.contains("KEEP"))
        assertTrue("SECRET should not remain in the page stream", !strings.contains("SECRET"))
        assertTrue("ALSO should not remain in the page stream", !strings.contains("ALSO"))

        PDDocument.load(file).use { document ->
            val bitmap = PDFRenderer(document).renderImage(0, 1f)
            try {
                for ((x, y) in listOf(0.30f to 0.16f, 0.30f to 0.28f)) {
                    val pixel = bitmap.getPixel(
                        (x * bitmap.width).toInt(),
                        (y * bitmap.height).toInt()
                    )
                    assertTrue(
                        "expected black redaction box at ($x, $y), got #${Integer.toHexString(pixel)}",
                        Color.red(pixel) < 16 && Color.green(pixel) < 16 && Color.blue(pixel) < 16
                    )
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun surgicalRedactionMapsCoordinatesOnRotatedPages() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-rotated-source.pdf")
        createPdfWithLayout(
            source,
            listOf(
                Triple("SECRET", 72f, 700f),
                Triple("KEEP", 72f, 500f)
            ),
            rotation = 90
        )

        val destination = output("surgical-rotated.pdf")
        // With /Rotate 90 the first line is displayed near the right edge
        // (x = y / 842, y = x / 595 on the 842x595 displayed page).
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.75f, 0.05f, 0.95f, 0.35f))),
            destination = destination,
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        // PDFTextStripper can insert line breaks between glyphs on a rotated
        // page, so compare without whitespace.
        val text = pageText(file, 1).filterNot { it.isWhitespace() }
        assertTrue("expected KEEP to remain, got: $text", text.contains("KEEP"))
        assertTrue("SECRET should be removed, got: $text", !text.contains("SECRET"))
        assertTrue(
            "SECRET should not remain in the page stream",
            !pdfStreamStrings(file).contains("SECRET")
        )
        PDDocument.load(file).use { document ->
            assertEquals(90, document.pages[0].rotation)
            val bitmap = PDFRenderer(document).renderImage(0, 1f)
            try {
                val pixel = bitmap.getPixel(
                    (0.85f * bitmap.width).toInt(),
                    (0.20f * bitmap.height).toInt()
                )
                assertTrue(
                    "expected black redaction box on rotated page, got #${Integer.toHexString(pixel)}",
                    Color.red(pixel) < 16 && Color.green(pixel) < 16 && Color.blue(pixel) < 16
                )
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun secureRedactionOnRotatedPageBakesDisplayedGeometry() = runBlocking {
        val source = File(outputDir, "secure-rotated-source.pdf")
        createPdfWithLayout(
            source,
            listOf(
                Triple("SECRET", 72f, 700f),
                Triple("KEEP", 72f, 500f)
            ),
            rotation = 90
        )

        val destination = output("secure-rotated.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.75f, 0.05f, 0.95f, 0.35f))),
            destination = destination,
            mode = RedactionMode.SECURE
        )

        val file = File(destination.path!!)
        PDDocument.load(file).use { document ->
            val page = document.pages[0]
            assertEquals(0, page.rotation)
            // A4 portrait (595x842) rotated 90 is displayed as 842x595.
            // Resetting /Rotate without swapping the box stretched the image.
            assertEquals(842f, page.cropBox.width, 2f)
            assertEquals(595f, page.cropBox.height, 2f)
            assertTrue(page.cropBox.width > page.cropBox.height)

            val bitmap = PDFRenderer(document).renderImage(0, 1f)
            try {
                assertTrue(bitmap.width > bitmap.height)
                val pixel = bitmap.getPixel(
                    (0.85f * bitmap.width).toInt().coerceIn(0, bitmap.width - 1),
                    (0.20f * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                )
                assertTrue(
                    "expected black redaction box, got #${Integer.toHexString(pixel)}",
                    Color.red(pixel) < 16 && Color.green(pixel) < 16 && Color.blue(pixel) < 16
                )
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun surgicalRedactionRespectsTheCropBox() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-crop-source.pdf")
        createPdfWithLayout(
            source,
            listOf(
                Triple("SECRET", 150f, 400f),
                Triple("KEEP", 150f, 200f)
            ),
            cropBox = PDRectangle(100f, 100f, 300f, 400f)
        )

        val destination = output("surgical-crop.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.10f, 0.85f, 0.30f))),
            destination = destination,
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        val text = pageText(file, 1)
        assertTrue("expected KEEP to remain, got: $text", text.contains("KEEP"))
        assertTrue("SECRET should be removed, got: $text", !text.contains("SECRET"))
        assertTrue(
            "SECRET should not remain in the page stream",
            !pdfStreamStrings(file).contains("SECRET")
        )
    }

    @Test
    fun surgicalRedactionRemovesIntersectingAnnotationsAndKeepsOthers() = runBlocking {
        requireNativeOrSkip()
        val source = File(outputDir, "surgical-annotations-source.pdf")
        createPdfWithLayout(
            source,
            listOf(Triple("KEEP", 72f, 480f)),
            annotations = listOf(
                "SECRET-NOTE" to PDRectangle(100f, 620f, 250f, 40f),
                "KEEP-NOTE" to PDRectangle(100f, 280f, 250f, 40f)
            )
        )

        val destination = output("surgical-annotations.pdf")
        tools.redact(
            source = Uri.fromFile(source),
            regionsByPage = mapOf(0 to listOf(RectF(0.05f, 0.10f, 0.70f, 0.30f))),
            destination = destination,
            mode = RedactionMode.SURGICAL
        )

        val file = File(destination.path!!)
        assertTrue(pageText(file, 1).contains("KEEP"))
        PDDocument.load(file).use { document ->
            val annotations = document.pages[0].annotations
            assertEquals(1, annotations.size)
            assertEquals("KEEP-NOTE", annotations[0].contents)
        }
    }

    @Test
    fun editSessionAppliesOperationsAndCommitsTransactionally() = runBlocking {
        val destination = output("tx-rotate-remove-watermark.pdf")
        val result = tools.edit(Uri.fromFile(source), destination) {
            rotatePages(listOf(0), 90)
            removePages(listOf(2))
            addWatermark("BILANPDF")
            setMetadata(title = "Transactional", author = "BilanDesign")
        }

        assertEquals(2, result.pageCount)
        assertEquals(4, result.operations.size)
        val file = File(destination.path!!)
        PDDocument.load(file).use { document ->
            assertEquals(2, document.numberOfPages)
            assertEquals(90, document.pages[0].rotation)
            assertEquals("Transactional", document.documentInformation.title)
            assertEquals("BilanDesign", document.documentInformation.author)
            for (page in document.pages) {
                val content = StringBuilder()
                val streams = page.contentStreams
                while (streams.hasNext()) {
                    content.append(
                        streams.next().createInputStream().bufferedReader().readText()
                    )
                }
                val text = content.toString()
                assertTrue(
                    "watermark missing in transactional output",
                    text.contains("BILANPDF") || text.contains("42494C414E504446")
                )
            }
        }
        assertTrue(pageText(file, 2).contains("Page 2"))
    }

    @Test
    fun editSessionLeavesDestinationUntouchedWhenBlockFails() = runBlocking {
        val destination = output("tx-failed.pdf")
        val destinationFile = File(destination.path!!)
        val sentinel = "untouched-destination".toByteArray()
        destinationFile.writeBytes(sentinel)

        try {
            tools.edit(Uri.fromFile(source), destination) {
                rotatePages(listOf(0), 90)
                removePages(listOf(99))
            }
            fail("expected PageIndexOutOfBoundsException")
        } catch (_: PageIndexOutOfBoundsException) {
            // expected
        }

        assertEquals(
            String(sentinel),
            String(destinationFile.readBytes())
        )
    }

    @Test
    fun editSessionClosesAfterCommitAndRejectsFurtherOperations() = runBlocking {
        val session = tools.openEditSession(Uri.fromFile(source))
        val destination = output("tx-manual.pdf")
        session.rotatePages(listOf(0), 90)
        val result = session.commit(destination)
        assertEquals(1, result.operations.size)
        assertTrue(session.isClosed)

        val error = try {
            session.removePages(listOf(0))
            null
        } catch (e: BilanPdfException) {
            e
        }
        assertTrue(error is BilanPdfException)
        assertEquals(BilanPdfErrorCode.SESSION_CLOSED, error!!.errorCode)

        PDDocument.load(File(destination.path!!)).use { document ->
            assertEquals(3, document.numberOfPages)
            assertEquals(90, document.pages[0].rotation)
        }
    }

    @Test
    fun editSessionClosesWhenFinalCopyFails() = runBlocking {
        val session = tools.openEditSession(Uri.fromFile(source))
        session.rotatePages(listOf(0), 90)
        val missingParent = Uri.fromFile(File(outputDir, "missing-directory/result.pdf"))

        val error = try {
            session.commit(missingParent)
            null
        } catch (t: Throwable) {
            t
        }

        assertNotNull("a missing destination parent should fail the final copy", error)
        assertTrue(
            "failed commit must close the session/document, was open",
            session.isClosed
        )
    }

    @Test
    fun resourceLimitsRejectOversizedInputPagesAndOutput() = runBlocking {
        val tinyInput = PdfTools(context, PdfResourceLimits(maxInputBytes = 128L))
        val inputError = try {
            tinyInput.extractText(Uri.fromFile(source))
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertTrue("expected RESOURCE_LIMIT for input", inputError != null)
        assertEquals("inputBytes", inputError!!.limitName)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, inputError.errorCode)

        val onePage = PdfTools(context, PdfResourceLimits(maxPages = 1))
        val pagesError = try {
            onePage.extractText(Uri.fromFile(source))
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertTrue("expected RESOURCE_LIMIT for pages", pagesError != null)
        assertEquals("pages", pagesError!!.limitName)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, pagesError.errorCode)

        val smallOutput = PdfTools(context, PdfResourceLimits(maxOutputBytes = 100L))
        val outputError = try {
            smallOutput.rotatePages(
                Uri.fromFile(source),
                listOf(0),
                90,
                output("tx-output-limit.pdf")
            )
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertTrue("expected RESOURCE_LIMIT for output", outputError != null)
        assertEquals("outputBytes", outputError!!.limitName)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, outputError.errorCode)
    }

    @Test
    fun surgicalRedactionRespectsResourceLimits() = runBlocking {
        requireNativeOrSkip()
        val region = mapOf(0 to listOf(RectF(0.1f, 0.1f, 0.9f, 0.9f)))

        val tinyInput = PdfTools(context, PdfResourceLimits(maxInputBytes = 128L))
        val inputError = try {
            tinyInput.redact(
                Uri.fromFile(source),
                region,
                output("surgical-limit-input.pdf"),
                mode = RedactionMode.SURGICAL
            )
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertTrue("expected RESOURCE_LIMIT for surgical input", inputError != null)
        assertEquals("inputBytes", inputError!!.limitName)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, inputError.errorCode)

        val onePage = PdfTools(context, PdfResourceLimits(maxPages = 1))
        val pagesError = try {
            onePage.redact(
                Uri.fromFile(source),
                region,
                output("surgical-limit-pages.pdf"),
                mode = RedactionMode.SURGICAL
            )
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertTrue("expected RESOURCE_LIMIT for surgical pages", pagesError != null)
        assertEquals("pages", pagesError!!.limitName)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, pagesError.errorCode)

        val tinyOutput = PdfTools(context, PdfResourceLimits(maxOutputBytes = 100L))
        val outputError = try {
            tinyOutput.redact(
                Uri.fromFile(source),
                region,
                output("surgical-limit-output.pdf"),
                mode = RedactionMode.SURGICAL
            )
            null
        } catch (e: ResourceLimitExceededException) {
            e
        }
        assertTrue("expected RESOURCE_LIMIT for surgical output", outputError != null)
        assertEquals("outputBytes", outputError!!.limitName)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, outputError.errorCode)
    }

    @Test
    fun inspectReportsStructureLinksAndExports() = runBlocking {
        val linkFile = File(outputDir, "inspection-link.pdf")
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val link = PDAnnotationLink()
            link.rectangle = PDRectangle(10f, 10f, 100f, 30f)
            link.action = PDActionURI().apply { uri = "https://example.com/inspect" }
            page.annotations.add(link)

            val embedded = PDEmbeddedFile(
                document,
                "attachment from annotation".byteInputStream()
            ).apply { subtype = "text/plain" }
            val fileSpec = PDComplexFileSpecification().apply {
                setEmbeddedFile(embedded)
                setFile("annotation-note.txt")
            }
            val fileAnnotation = PDAnnotationFileAttachment().apply {
                file = fileSpec
                attachmentName = "annotation-note.txt"
                rectangle = PDRectangle(420f, 720f, 450f, 750f)
            }
            page.annotations.add(fileAnnotation)
            document.save(linkFile)
        }

        val inspection = tools.inspect(Uri.fromFile(linkFile))
        assertEquals(1, inspection.pageCount)
        assertEquals(1, inspection.pages.size)
        assertEquals(595f, inspection.pages[0].mediaBox.width, 1f)
        assertEquals(1, inspection.links.size)
        assertEquals("URI", inspection.links[0].actionType)
        assertEquals("https://example.com/inspect", inspection.links[0].uri)
        val annotationAttachment = inspection.attachments.firstOrNull {
            it.name == "annotation-note.txt"
        }
        assertTrue(
            "expected FileAttachment annotation in inspection attachments: ${inspection.attachments}",
            annotationAttachment != null
        )
        assertEquals(0, annotationAttachment!!.pageIndex)
        assertTrue(inspection.objects.totalObjects > 0)
        assertEquals(0, inspection.objects.unresolvedReferences)
        assertTrue(inspection.toJson().contains("\"pageCount\": 1"))
        assertTrue(inspection.toJson().contains("https://example.com/inspect"))
        assertTrue(inspection.toMarkdown().contains("# BilanPDF Document Inspection"))
        assertTrue(inspection.toMarkdown().contains("## Links (1)"))
    }

    @Test
    fun inspectReportsUnusedObjectsAndBrokenReferences() = runBlocking {
        val file = File(outputDir, "object-graph-issues.pdf")
        createPdfWithUnusedAndBrokenReference(file)

        val inspection = tools.inspect(Uri.fromFile(file))
        assertEquals(1, inspection.pageCount)
        assertTrue(
            "expected unused object 4 /Type /Unused, got ${inspection.objects.unusedObjects}",
            inspection.objects.unusedObjects.any {
                it.objectNumber == 4L &&
                    it.dictionaryType == "Unused" &&
                    it.kind == "dictionary"
            }
        )
        assertTrue(
            "expected broken reference to 99 0 R, got ${inspection.objects.brokenReferences}",
            inspection.objects.brokenReferences.any {
                it.targetObjectNumber == 99L &&
                    it.sourceObjectNumber == 1L &&
                    it.sourcePath.contains("/Broken")
            }
        )
        assertEquals(1, inspection.objects.unusedObjects.size)
        assertEquals(1, inspection.objects.brokenReferences.size)
        assertEquals(1, inspection.objects.unresolvedReferences)
        val json = inspection.toJson()
        assertTrue(json.contains("\"unusedObjects\""))
        assertTrue(json.contains("\"brokenReferences\""))
        assertTrue(json.contains("\"dictionaryType\":\"Unused\""))
        assertTrue(json.contains("\"targetObjectNumber\":99"))
        assertTrue(inspection.toMarkdown().contains("## Unused objects (1)"))
        assertTrue(inspection.toMarkdown().contains("## Broken references (1)"))
    }

    @Test
    fun exportAndImportFormDataSupportsFdfAndXfdf() = runBlocking {
        val formSource = File(outputDir, "form-source.pdf").also { createFormPdf(it) }
        val filled = output("form-filled.pdf")
        tools.fillForm(Uri.fromFile(formSource), mapOf("name" to "Bilan Design"), filled)

        val fdf = output("form-data.fdf")
        val xfdf = output("form-data.xfdf")
        assertEquals(1, tools.exportFormData(filled, fdf, PdfFormDataFormat.FDF))
        assertEquals(1, tools.exportFormData(filled, xfdf, PdfFormDataFormat.XFDF))
        val xfdfText = File(xfdf.path!!).readText(Charsets.UTF_8)
        assertTrue("XFDF should contain the value", xfdfText.contains("Bilan Design"))

        val fromFdf = output("from-fdf.pdf")
        tools.importFormData(Uri.fromFile(formSource), fdf, fromFdf, PdfFormDataFormat.FDF)
        assertEquals(
            "Bilan Design",
            tools.formFields(fromFdf).first { it.name == "name" }.value
        )

        val fromXfdf = output("from-xfdf.pdf")
        tools.importFormData(Uri.fromFile(formSource), xfdf, fromXfdf, PdfFormDataFormat.XFDF)
        assertEquals(
            "Bilan Design",
            tools.formFields(fromXfdf).first { it.name == "name" }.value
        )
    }

    @Test
    fun importFormDataIntoEncryptedSourceWritesAnUnprotectedCopy() = runBlocking {
        val formSource = File(outputDir, "encrypted-form-source.pdf").also { createFormPdf(it) }
        val protectedForm = output("encrypted-form-source-protected.pdf")
        tools.protectWithPassword(Uri.fromFile(formSource), protectedForm, "secret")

        val filled = output("encrypted-form-filled.pdf")
        tools.fillForm(Uri.fromFile(formSource), mapOf("name" to "Bilan Design"), filled)
        val xfdf = output("encrypted-form-data.xfdf")
        tools.exportFormData(filled, xfdf, PdfFormDataFormat.XFDF)

        val imported = output("encrypted-form-imported.pdf")
        tools.importFormData(
            source = protectedForm,
            formData = xfdf,
            destination = imported,
            format = PdfFormDataFormat.XFDF,
            password = "secret"
        )

        val importedFile = File(imported.path!!)
        PDDocument.load(importedFile).use { document ->
            assertFalse(
                "importFormData should remove source encryption like other producing operations",
                document.isEncrypted
            )
        }
        assertEquals(
            "Bilan Design",
            tools.formFields(imported).first { it.name == "name" }.value
        )
    }

    @Test
    fun numericOptionBoundsAreValidated() = runBlocking<Unit> {
        assertThrows(IllegalArgumentException::class.java) {
            PdfVisualDiffOptions(maxDimension = 32)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfVisualDiffOptions(colorTolerance = 300)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfVisualDiffOptions(changeThreshold = 2f)
        }

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                tools.nUp(
                    Uri.fromFile(source),
                    output("bad-nup-cells.pdf"),
                    PdfNupOptions(columns = 5, rows = 5)
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                tools.cropPages(
                    Uri.fromFile(source),
                    listOf(0),
                    PdfCropMargins(left = 0.6f, right = 0.6f, top = 0f, bottom = 0f),
                    output("bad-crop.pdf")
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                tools.addPageNumbers(
                    Uri.fromFile(source),
                    output("bad-page-numbers.pdf"),
                    startAt = -1
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                tools.addWatermark(
                    Uri.fromFile(source),
                    output("bad-watermark.pdf"),
                    text = " ",
                    fontSize = 24f
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                tools.addAttachments(
                    Uri.fromFile(source),
                    output("bad-attachments.pdf"),
                    listOf(
                        PdfAttachmentInput("same.txt", Uri.fromFile(source)),
                        PdfAttachmentInput("same.txt", Uri.fromFile(source))
                    )
                )
            }
        }
    }

    @Test
    fun formFieldsAndFillFormAcceptPasswordForEncryptedForms() = runBlocking {
        val formSource = File(outputDir, "password-form-source.pdf").also { createFormPdf(it) }
        val protectedForm = output("password-form-protected.pdf")
        tools.protectWithPassword(Uri.fromFile(formSource), protectedForm, "secret")

        val fields = tools.formFields(protectedForm, password = "secret")
        assertTrue(fields.any { it.name == "name" })

        val filled = output("password-form-filled.pdf")
        tools.fillForm(
            source = protectedForm,
            values = mapOf("name" to "Encrypted User"),
            destination = filled,
            password = "secret"
        )

        PDDocument.load(File(filled.path!!)).use { document ->
            assertFalse(
                "fillForm should remove encryption from the produced copy",
                document.isEncrypted
            )
        }
        assertEquals(
            "Encrypted User",
            tools.formFields(filled).first { it.name == "name" }.value
        )
    }

    @Test
    fun diffTextReportsAddedAndRemovedWordsAndExports() = runBlocking {
        val left = File(outputDir, "diff-left.pdf").also {
            createSimplePdf(it, "alpha beta gamma")
        }
        val right = File(outputDir, "diff-right.pdf").also {
            createSimplePdf(it, "alpha delta gamma")
        }

        val diff = tools.diffText(Uri.fromFile(left), Uri.fromFile(right))
        assertFalse(diff.identicalText)
        assertEquals(1, diff.leftPageCount)
        assertEquals(1, diff.rightPageCount)
        val page = diff.pages.single()
        assertTrue(page.changed)
        assertTrue(page.added.contains("delta"))
        assertTrue(page.removed.contains("beta"))
        assertTrue(page.segments.any { it.type == PdfTextChangeType.ADDED && it.text.contains("delta") })
        assertTrue(diff.toJson().contains("delta"))
        assertTrue(diff.toMarkdown().contains("Added:"))

        val same = tools.diffText(Uri.fromFile(left), Uri.fromFile(left))
        assertTrue(same.identicalText)
        assertTrue(same.pages.single().segments.all { it.type == PdfTextChangeType.EQUAL })
    }

    @Test
    fun invalidPageIndexThrows() = runBlocking {
        try {
            tools.extractPages(Uri.fromFile(source), listOf(99), output("invalid.pdf"))
            fail("expected PageIndexOutOfBoundsException")
        } catch (_: PageIndexOutOfBoundsException) {
            // expected
        }
    }
}

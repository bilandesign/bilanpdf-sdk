package com.bilandesign.bilanpdf.tools

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.provider.OpenableColumns
import com.bilandesign.bilanpdf.BilanPdfErrorCode
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.bilandesign.bilanpdf.PageIndexOutOfBoundsException
import com.bilandesign.bilanpdf.ResourceLimitExceededException
import com.bilandesign.bilanpdf.nativebridge.NativeRedaction
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSBoolean
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNull
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSObjectKey
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.io.RandomAccessRead
import com.tom_roush.pdfbox.io.ScratchFile
import com.tom_roush.pdfbox.pdfparser.PDFParser
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdmodel.fdf.FDFDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDTrueTypeFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDOutputIntent
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.pattern.PDTilingPattern
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDListBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.ArrayDeque
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Document processing operations built on PDFBox-Android.
 *
 * Every operation reads the source, writes a NEW document to [destination],
 * and never modifies the originals. Page indices are 0-based.
 */
class PdfTools @JvmOverloads constructor(
    context: Context,
    val limits: PdfResourceLimits = PdfResourceLimits()
) {

    internal val appContext: Context = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    /**
     * Opens a transactional editing session over [source].
     *
     * The returned [DocumentEditSession] must be committed or rolled back (or
     * closed) by the caller; [edit] handles this automatically.
     */
    suspend fun openEditSession(
        source: Uri,
        password: String? = null
    ): DocumentEditSession = operation {
        DocumentEditSession(this, load(source, password))
    }

    /**
     * Runs [block] as one transaction: edits are applied to a working copy and
     * written to [destination] only if the block completes and commit succeeds.
     * On any failure the working copy is discarded and [destination] is not
     * touched (unless the final SAF copy itself fails after the save).
     */
    suspend fun edit(
        source: Uri,
        destination: Uri,
        password: String? = null,
        block: DocumentEditSession.() -> Unit
    ): PdfEditResult = operation {
        val document = load(source, password)
        val session = DocumentEditSession(this, document)
        try {
            session.block()
            session.commitInternal(destination)
        } catch (t: Throwable) {
            session.rollback()
            throw t
        }
    }

    /**
     * Adds basic PDF/A-oriented metadata and removes high-risk active content.
     *
     * This is a preparation step, not a PDF/A conformance conversion: fonts,
     * transparency, tagged structure and external validators are profile-specific
     * requirements. Use veraPDF or an equivalent external validator afterward.
     *
     * The PDF/A XMP identifier (`pdfaid:part`/`pdfaid:conformance`) is written
     * only when [claimConformance] is true. Leave it false unless the caller has
     * independently validated or explicitly accepted responsibility for the
     * conformance claim; the SDK itself does not certify PDF/A.
     *
     * Remaining annotations without a normal appearance stream receive a
     * synthesized vector appearance (except links, popups and zero-area
     * annotations). Optional content is removed for PDF/A-1B (which forbids
     * it) and its configuration dictionaries receive a `/Name` entry for
     * PDF/A-2B/3B. DeviceCMYK paint in page content, Form XObjects, annotation
     * appearances, tiling patterns, inline images and image XObjects is
     * converted to DeviceRGB unless the source already declares a CMYK
     * OutputIntent; shadings and unsupported image encodings are left as-is.
     */
    suspend fun preparePdfA(
        source: Uri,
        destination: Uri,
        profile: PdfAProfile = PdfAProfile.PDF_A_2B,
        title: String? = null,
        password: String? = null,
        claimConformance: Boolean = false
    ): PdfAPreparationResult = operation {
        load(source, password).use { document ->
            if (document.isEncrypted) document.setAllSecurityToBeRemoved(true)
            val info = document.documentInformation
            title?.takeIf { it.isNotBlank() }?.let { info.title = it }

            document.documentCatalog.cosObject.removeItem(COSName.getPDFName("OpenAction"))
            document.documentCatalog.cosObject.removeItem(COSName.getPDFName("AA"))

            val escapedTitle = escapeXml(title ?: info.title ?: "BilanPDF")
            val pdfAPart = when (profile) {
                PdfAProfile.PDF_A_1B -> "1"
                PdfAProfile.PDF_A_2B -> "2"
                PdfAProfile.PDF_A_3B -> "3"
            }
            val pdfANamespace = if (claimConformance) {
                " xmlns:pdfaid='http://www.aiim.org/pdfa/ns/id/'"
            } else {
                ""
            }
            val pdfAIdentifier = if (claimConformance) {
                "<pdfaid:part>$pdfAPart</pdfaid:part>" +
                    "<pdfaid:conformance>B</pdfaid:conformance>"
            } else {
                ""
            }
            val xmp = "<x:xmpmeta xmlns:x='adobe:ns:meta/'><rdf:RDF " +
                "xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#' " +
                "xmlns:dc='http://purl.org/dc/elements/1.1/'$pdfANamespace>" +
                "<rdf:Description rdf:about=''><dc:title><rdf:Alt>" +
                "<rdf:li xml:lang='x-default'>$escapedTitle</rdf:li></rdf:Alt></dc:title>" +
                pdfAIdentifier +
                "</rdf:Description></rdf:RDF></x:xmpmeta>"
            val metadata = PDMetadata(
                document,
                xmp.byteInputStream(Charsets.UTF_8)
            )
            metadata.cosObject.isNeedToBeUpdated = true
            document.documentCatalog.metadata = metadata
            document.documentCatalog.cosObject.setItem(COSName.METADATA, metadata.cosObject)
            document.documentCatalog.cosObject.isNeedToBeUpdated = true

            sanitizeDocument(document)
            normalizeOptionalContent(document, profile)
            val hasCmykOutputIntent = hasCmykOutputIntent(document)
            addDefaultSrgbOutputIntent(document)
            embedNonEmbeddedType1Fonts(document)
            ensureAnnotationPrintFlags(document)
            ensureAnnotationAppearances(document)
            if (!hasCmykOutputIntent) convertDeviceCmykToRgb(document)
            document.documentCatalog.cosObject.setItem(COSName.METADATA, metadata.cosObject)
            document.documentCatalog.cosObject.isNeedToBeUpdated = true
            write(document, destination)
            PdfAPreparationResult(
                profile,
                xmpWritten = true,
                conformanceClaimed = claimConformance
            )
        }
    }

    /**
     * Adds the bundled sRGB IEC 61966-2.1 OutputIntent when the source does not
     * declare one. PDF/A validators reject uncalibrated DeviceGray/RGB content
     * without an OutputIntent; sRGB is the correct default for mobile-generated
     * documents. Existing OutputIntents (e.g. CMYK workflows) are preserved.
     * The ICC profile is the unmodified redistributable HP/ICC file shipped in
     * `assets/color`; see the adjacent license file and THIRD_PARTY_NOTICES.md.
     */
    private fun addDefaultSrgbOutputIntent(document: PDDocument) {
        if (document.documentCatalog.outputIntents.isNotEmpty()) return
        appContext.assets.open(SRGB_ICC_ASSET).use { iccStream ->
            val intent = PDOutputIntent(document, iccStream).apply {
                info = "sRGB IEC61966-2.1"
                outputCondition = "sRGB IEC61966-2.1"
                outputConditionIdentifier = "sRGB IEC61966-2.1"
                registryName = "http://www.color.org"
            }
            document.documentCatalog.addOutputIntent(intent)
        }
    }

    /**
     * PDF/A requires every font used for rendering to be embedded. Source PDFs
     * commonly reference the Standard-14 Type1 faces (Helvetica/Times/Courier)
     * without a FontFile because viewers supply them. Any non-embedded Type1
     * font is substituted in page and Form-XObject resources with a bundled
     * OFL Liberation TrueType program using WinAnsi encoding; already embedded
     * fonts (including Type0 Arabic subsets) are untouched. Liberation
     * Sans/Serif/Mono are metric-compatible with Arial/Helvetica,
     * Times New Roman/Times and Courier New/Courier respectively, and the
     * Regular/Bold/Italic/BoldItalic style is selected from the original font
     * name and descriptor. This is a best-effort archival substitution: glyph
     * designs can differ slightly, and Symbol/ZapfDingbats (non-WinAnsi) are
     * approximated by the sans face.
     */
    private fun embedNonEmbeddedType1Fonts(document: PDDocument) {
        val fallbacks = HashMap<String, PDTrueTypeFont>()
        fun fallbackFont(font: PDType1Font): PDTrueTypeFont {
            val asset = standard14FallbackAsset(font)
            return fallbacks.getOrPut(asset) {
                appContext.assets.open(asset).use { stream ->
                    PDTrueTypeFont.load(document, stream, WinAnsiEncoding.INSTANCE)
                }
            }
        }

        for (page in document.pages) {
            page.resources?.let { resources ->
                replaceNonEmbeddedType1Fonts(resources, ::fallbackFont)
            }
        }
    }

    private fun standard14FallbackAsset(font: PDType1Font): String {
        val descriptor = font.fontDescriptor
        val lookupName = listOfNotNull(font.name, descriptor?.fontName)
            .joinToString(" ")
            .lowercase(Locale.US)
        val family = when {
            "courier" in lookupName || "mono" in lookupName -> "LiberationMono"
            "times" in lookupName || "serif" in lookupName -> "LiberationSerif"
            else -> "LiberationSans"
        }
        val flags = descriptor?.flags ?: 0
        val bold = "bold" in lookupName ||
            (descriptor?.fontWeight ?: 0f) >= 600f ||
            descriptor?.isForceBold == true ||
            (flags and FONT_FLAG_FORCE_BOLD) != 0
        val italic = "italic" in lookupName ||
            "oblique" in lookupName ||
            (descriptor?.italicAngle ?: 0f) != 0f ||
            (flags and FONT_FLAG_ITALIC) != 0
        val style = when {
            bold && italic -> "BoldItalic"
            bold -> "Bold"
            italic -> "Italic"
            else -> "Regular"
        }
        return "$STANDARD14_FONT_DIR/$family-$style.ttf"
    }

    private fun replaceNonEmbeddedType1Fonts(
        resources: PDResources,
        fallback: (PDType1Font) -> PDTrueTypeFont
    ) {
        for (fontName in resources.fontNames) {
            val font = runCatching { resources.getFont(fontName) }.getOrNull() ?: continue
            if (font is PDType1Font && !font.isEmbedded) {
                resources.put(fontName, fallback(font))
            }
        }
        for (xObjectName in resources.xObjectNames) {
            val xObject = runCatching { resources.getXObject(xObjectName) }.getOrNull() ?: continue
            if (xObject is PDFormXObject) {
                xObject.resources?.let { replaceNonEmbeddedType1Fonts(it, fallback) }
            }
        }
    }

    /**
     * PDF/A requires every annotation dictionary to contain the `/F` flags
     * entry and expects rendered annotations to carry the Print flag so they
     * survive archival printing. We OR the Print bit into every remaining page
     * annotation (links and markup; widgets/file attachments were already
     * removed by [sanitizeDocument]) without clearing existing bits.
     */
    private fun ensureAnnotationPrintFlags(document: PDDocument) {
        for (page in document.pages) {
            for (annotation in page.annotations) {
                val flags = annotation.annotationFlags
                if (flags and ANNOTATION_FLAG_PRINT == 0) {
                    annotation.annotationFlags = flags or ANNOTATION_FLAG_PRINT
                }
            }
        }
    }

    /**
     * PDF/A-2/3 clause 6.3.3 requires a normal appearance stream on every
     * annotation except links, popups and zero-size annotations. PDFBox can
     * preserve annotations imported without `/AP`; we synthesize a simple
     * vector appearance for the common markup and geometric subtypes so the
     * annotation still renders and validates. Existing appearances are kept.
     * PDF/A-1B forbids optional content entirely, so `OCProperties` is removed
     * for that profile; for PDF/A-2B/3B each optional-content configuration
     * receives the `/Name` entry required by clause 6.9.
     */
    private fun ensureAnnotationAppearances(document: PDDocument) {
        for (page in document.pages) {
            val annotations = try {
                page.annotations
            } catch (_: Exception) {
                continue
            }
            for (annotation in annotations) {
                val rect = annotation.rectangle ?: continue
                val width = rect.width
                val height = rect.height
                if (width <= 0f || height <= 0f) continue
                val subtype = annotation.subtype.orEmpty()
                if (subtype == "Popup" || subtype == "Link") continue
                val dict = annotation.cosObject
                val existing = dict.getCOSDictionary(COSName.getPDFName("AP"))
                    ?.getDictionaryObject(COSName.getPDFName("N"))
                if (existing != null) continue
                val stream = runCatching {
                    buildAnnotationAppearance(document, dict, subtype, rect, width, height)
                }.getOrElse {
                    buildFallbackBoxAppearance(document, width, height)
                }
                val appearance = annotation.appearance ?: PDAppearanceDictionary()
                appearance.setNormalAppearance(stream)
                annotation.appearance = appearance
            }
        }
    }

    private fun buildFallbackBoxAppearance(
        document: PDDocument,
        width: Float,
        height: Float
    ): PDAppearanceStream {
        val stream = PDAppearanceStream(document)
        stream.bBox = PDRectangle(0f, 0f, width, height)
        stream.resources = PDResources()
        PDPageContentStream(document, stream).use { cs ->
            val lineWidth = 1f
            cs.setStrokingColor(0f, 0f, 0f)
            cs.setLineWidth(lineWidth)
            cs.addRect(0.5f, 0.5f, (width - 1f).coerceAtLeast(0f), (height - 1f).coerceAtLeast(0f))
            cs.stroke()
        }
        return stream
    }

    private fun buildAnnotationAppearance(
        document: PDDocument,
        dict: COSDictionary,
        subtype: String,
        rect: PDRectangle,
        width: Float,
        height: Float
    ): PDAppearanceStream {
        val stream = PDAppearanceStream(document)
        stream.bBox = PDRectangle(0f, 0f, width, height)
        stream.resources = PDResources()
        val originX = rect.lowerLeftX
        val originY = rect.lowerLeftY
        val color = annotationColor(dict, "C") ?: defaultAnnotationColor(subtype)
        val interior = annotationColor(dict, "IC")
        PDPageContentStream(document, stream).use { cs ->
            when (subtype) {
                "Highlight", "Underline", "Squiggly", "StrikeOut" ->
                    drawTextMarkupAppearance(cs, subtype, dict, color, originX, originY, width, height)
                "Square", "Circle" ->
                    drawSquareCircleAppearance(cs, subtype, dict, color, interior, width, height)
                "Line" ->
                    drawLineAppearance(cs, dict, color, originX, originY, width, height)
                "Ink" ->
                    drawInkAppearance(cs, dict, color, originX, originY, width, height)
                "Polygon", "PolyLine" ->
                    drawPolyAppearance(cs, subtype, dict, color, interior, originX, originY, width, height)
                "Text" ->
                    drawStickyNoteAppearance(cs, color, width, height)
                "FreeText" ->
                    drawBoxAppearance(cs, color, interior ?: floatArrayOf(1f, 1f, 1f), width, height, 1f)
                else ->
                    drawBoxAppearance(cs, color, interior, width, height, 1f)
            }
        }
        return stream
    }

    private fun annotationColor(dict: COSDictionary, key: String): FloatArray? {
        val values = cosNumbers(dict.getCOSArray(COSName.getPDFName(key))) ?: return null
        return when (values.size) {
            1 -> floatArrayOf(values[0], values[0], values[0])
            3 -> floatArrayOf(values[0], values[1], values[2])
            4 -> floatArrayOf(
                (1f - values[0]) * (1f - values[3]),
                (1f - values[1]) * (1f - values[3]),
                (1f - values[2]) * (1f - values[3])
            )
            else -> null
        }
    }

    private fun defaultAnnotationColor(subtype: String): FloatArray = when (subtype) {
        "Highlight" -> floatArrayOf(1f, 1f, 0f)
        "Underline", "Squiggly", "StrikeOut" -> floatArrayOf(1f, 0f, 0f)
        "Text" -> floatArrayOf(1f, 0.9f, 0.3f)
        else -> floatArrayOf(0f, 0f, 0f)
    }

    private fun cosNumbers(array: COSArray?): FloatArray? {
        if (array == null) return null
        val values = FloatArray(array.size())
        for (i in 0 until array.size()) {
            val item = array.getObject(i)
            if (item !is COSNumber) return null
            values[i] = item.floatValue()
        }
        return values
    }

    private fun annotationBorderWidth(dict: COSDictionary): Float {
        val borderStyle = dict.getCOSDictionary(COSName.getPDFName("BS"))
        val raw = borderStyle?.getFloat(COSName.getPDFName("W"), 1f) ?: 1f
        return raw.takeIf { it.isFinite() && it > 0f }?.coerceAtMost(12f) ?: 1f
    }

    private fun drawBoxAppearance(
        cs: PDPageContentStream,
        color: FloatArray,
        interior: FloatArray?,
        width: Float,
        height: Float,
        lineWidth: Float
    ) {
        if (interior != null) {
            cs.setNonStrokingColor(interior[0], interior[1], interior[2])
            cs.addRect(0f, 0f, width, height)
            cs.fill()
        }
        val inset = lineWidth / 2f
        cs.setStrokingColor(color[0], color[1], color[2])
        cs.setLineWidth(lineWidth)
        cs.addRect(
            inset,
            inset,
            (width - lineWidth).coerceAtLeast(0f),
            (height - lineWidth).coerceAtLeast(0f)
        )
        cs.stroke()
    }

    private fun drawSquareCircleAppearance(
        cs: PDPageContentStream,
        subtype: String,
        dict: COSDictionary,
        color: FloatArray,
        interior: FloatArray?,
        width: Float,
        height: Float
    ) {
        val lineWidth = annotationBorderWidth(dict)
        val inset = lineWidth / 2f
        val boxWidth = (width - lineWidth).coerceAtLeast(0f)
        val boxHeight = (height - lineWidth).coerceAtLeast(0f)
        if (interior != null) {
            cs.setNonStrokingColor(interior[0], interior[1], interior[2])
            if (subtype == "Circle") {
                val radius = minOf(boxWidth, boxHeight) / 2f
                circlePath(cs, width / 2f, height / 2f, radius)
            } else {
                cs.addRect(inset, inset, boxWidth, boxHeight)
            }
            cs.fill()
        }
        cs.setStrokingColor(color[0], color[1], color[2])
        cs.setLineWidth(lineWidth)
        if (subtype == "Circle") {
            val radius = minOf(boxWidth, boxHeight) / 2f
            circlePath(cs, width / 2f, height / 2f, radius)
        } else {
            cs.addRect(inset, inset, boxWidth, boxHeight)
        }
        cs.stroke()
    }

    private fun circlePath(cs: PDPageContentStream, cx: Float, cy: Float, radius: Float) {
        if (radius <= 0f) return
        val kappa = 0.5522848f * radius
        cs.moveTo(cx + radius, cy)
        cs.curveTo(cx + radius, cy + kappa, cx + kappa, cy + radius, cx, cy + radius)
        cs.curveTo(cx - kappa, cy + radius, cx - radius, cy + kappa, cx - radius, cy)
        cs.curveTo(cx - radius, cy - kappa, cx - kappa, cy - radius, cx, cy - radius)
        cs.curveTo(cx + kappa, cy - radius, cx + radius, cy - kappa, cx + radius, cy)
        cs.closePath()
    }

    private fun drawLineAppearance(
        cs: PDPageContentStream,
        dict: COSDictionary,
        color: FloatArray,
        originX: Float,
        originY: Float,
        width: Float,
        height: Float
    ) {
        val points = cosNumbers(dict.getCOSArray(COSName.getPDFName("L")))
        val x1: Float
        val y1: Float
        val x2: Float
        val y2: Float
        if (points != null && points.size >= 4) {
            x1 = points[0] - originX
            y1 = points[1] - originY
            x2 = points[2] - originX
            y2 = points[3] - originY
        } else {
            x1 = 0f
            y1 = 0f
            x2 = width
            y2 = height
        }
        cs.setStrokingColor(color[0], color[1], color[2])
        cs.setLineWidth(annotationBorderWidth(dict))
        cs.moveTo(x1, y1)
        cs.lineTo(x2, y2)
        cs.stroke()
    }

    private fun drawInkAppearance(
        cs: PDPageContentStream,
        dict: COSDictionary,
        color: FloatArray,
        originX: Float,
        originY: Float,
        width: Float,
        height: Float
    ) {
        val inkList = dict.getCOSArray(COSName.getPDFName("InkList"))
        val strokes = ArrayList<FloatArray>()
        if (inkList != null) {
            for (i in 0 until inkList.size()) {
                val stroke = cosNumbers(inkList.getObject(i) as? COSArray)
                if (stroke != null && stroke.size >= 4) strokes.add(stroke)
            }
        }
        if (strokes.isEmpty()) {
            drawLineAppearance(cs, dict, color, originX, originY, width, height)
            return
        }
        val lineWidth = annotationBorderWidth(dict)
        cs.setStrokingColor(color[0], color[1], color[2])
        cs.setLineWidth(lineWidth)
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)
        for (stroke in strokes) {
            cs.moveTo(stroke[0] - originX, stroke[1] - originY)
            var i = 2
            while (i + 1 < stroke.size) {
                cs.lineTo(stroke[i] - originX, stroke[i + 1] - originY)
                i += 2
            }
            cs.stroke()
        }
    }

    private fun drawPolyAppearance(
        cs: PDPageContentStream,
        subtype: String,
        dict: COSDictionary,
        color: FloatArray,
        interior: FloatArray?,
        originX: Float,
        originY: Float,
        width: Float,
        height: Float
    ) {
        val vertices = cosNumbers(dict.getCOSArray(COSName.getPDFName("Vertices")))
        if (vertices == null || vertices.size < 4) {
            drawBoxAppearance(cs, color, interior, width, height, 1f)
            return
        }
        val lineWidth = annotationBorderWidth(dict)
        fun trace() {
            cs.moveTo(vertices[0] - originX, vertices[1] - originY)
            var i = 2
            while (i + 1 < vertices.size) {
                cs.lineTo(vertices[i] - originX, vertices[i + 1] - originY)
                i += 2
            }
            cs.closePath()
        }
        if (subtype == "Polygon" && interior != null) {
            cs.setNonStrokingColor(interior[0], interior[1], interior[2])
            trace()
            cs.fill()
        }
        cs.setStrokingColor(color[0], color[1], color[2])
        cs.setLineWidth(lineWidth)
        if (subtype == "Polygon") {
            trace()
        } else {
            cs.moveTo(vertices[0] - originX, vertices[1] - originY)
            var i = 2
            while (i + 1 < vertices.size) {
                cs.lineTo(vertices[i] - originX, vertices[i + 1] - originY)
                i += 2
            }
        }
        cs.stroke()
    }

    private fun drawTextMarkupAppearance(
        cs: PDPageContentStream,
        subtype: String,
        dict: COSDictionary,
        color: FloatArray,
        originX: Float,
        originY: Float,
        width: Float,
        height: Float
    ) {
        val quadPoints = cosNumbers(dict.getCOSArray(COSName.getPDFName("QuadPoints")))
        val quads = ArrayList<FloatArray>()
        if (quadPoints != null && quadPoints.size >= 8) {
            var offset = 0
            while (offset + 7 < quadPoints.size) {
                quads.add(
                    floatArrayOf(
                        quadPoints[offset] - originX,
                        quadPoints[offset + 1] - originY,
                        quadPoints[offset + 2] - originX,
                        quadPoints[offset + 3] - originY,
                        quadPoints[offset + 4] - originX,
                        quadPoints[offset + 5] - originY,
                        quadPoints[offset + 6] - originX,
                        quadPoints[offset + 7] - originY
                    )
                )
                offset += 8
            }
        }
        if (quads.isEmpty()) {
            quads.add(floatArrayOf(0f, height, width, height, 0f, 0f, width, 0f))
        }
        cs.setNonStrokingColor(color[0], color[1], color[2])
        cs.setStrokingColor(color[0], color[1], color[2])
        cs.setLineWidth(1.5f)
        for (q in quads) {
            // QuadPoints order: upper-left, upper-right, lower-left, lower-right.
            val ulx = q[0]; val uly = q[1]
            val urx = q[2]; val ury = q[3]
            val llx = q[4]; val lly = q[5]
            val lrx = q[6]; val lry = q[7]
            when (subtype) {
                "Highlight" -> {
                    cs.moveTo(ulx, uly)
                    cs.lineTo(urx, ury)
                    cs.lineTo(lrx, lry)
                    cs.lineTo(llx, lly)
                    cs.closePath()
                    cs.fill()
                }
                "Underline" -> {
                    cs.moveTo(llx, lly)
                    cs.lineTo(lrx, lry)
                    cs.stroke()
                }
                "StrikeOut" -> {
                    cs.moveTo((ulx + llx) / 2f, (uly + lly) / 2f)
                    cs.lineTo((urx + lrx) / 2f, (ury + lry) / 2f)
                    cs.stroke()
                }
                "Squiggly" -> {
                    val steps = 8
                    val amplitude = ((uly + lly) / 2f - lly).let { abs(it) }.coerceIn(1f, 3f)
                    cs.moveTo(llx, lly)
                    for (step in 1..steps) {
                        val t = step.toFloat() / steps
                        val x = llx + (lrx - llx) * t
                        val y = lly + (lry - lly) * t + if (step % 2 == 0) amplitude else -amplitude
                        cs.lineTo(x, y)
                    }
                    cs.stroke()
                }
            }
        }
    }

    private fun drawStickyNoteAppearance(
        cs: PDPageContentStream,
        color: FloatArray,
        width: Float,
        height: Float
    ) {
        drawBoxAppearance(cs, floatArrayOf(0.35f, 0.35f, 0.35f), color, width, height, 1f)
        cs.setStrokingColor(0.35f, 0.35f, 0.35f)
        cs.setLineWidth(0.8f)
        val left = width * 0.2f
        val right = width * 0.8f
        for (line in 1..3) {
            val y = height * (0.25f + line * 0.16f)
            cs.moveTo(left, y)
            cs.lineTo(right, y)
            cs.stroke()
        }
    }

    private fun normalizeOptionalContent(document: PDDocument, profile: PdfAProfile) {
        val catalog = document.documentCatalog.cosObject
        val key = COSName.getPDFName("OCProperties")
        if (profile == PdfAProfile.PDF_A_1B) {
            catalog.removeItem(key)
            return
        }
        val properties = catalog.getCOSDictionary(key) ?: return
        ensureOptionalContentConfigName(properties.getCOSDictionary(COSName.getPDFName("D")))
        val configs = properties.getCOSArray(COSName.getPDFName("Configs"))
        if (configs != null) {
            for (i in 0 until configs.size()) {
                ensureOptionalContentConfigName(configs.getObject(i) as? COSDictionary)
            }
        }
    }

    private fun ensureOptionalContentConfigName(config: COSDictionary?) {
        if (config == null) return
        val nameKey = COSName.getPDFName("Name")
        if (config.getDictionaryObject(nameKey) is COSString) return
        config.setString(nameKey, "Default")
    }

    /**
     * Checks whether any existing OutputIntent carries a CMYK destination
     * profile (ICC header bytes 16..19 equal to `CMYK`). When true DeviceCMYK
     * content already satisfies PDF/A rule 6.2.4.3-3 and is left untouched.
     */
    private fun hasCmykOutputIntent(document: PDDocument): Boolean {
        for (intent in document.documentCatalog.outputIntents) {
            val profile = intent.destOutputIntent ?: continue
            val header = try {
                profile.createInputStream().use { input ->
                    val buffer = ByteArray(20)
                    var read = 0
                    while (read < buffer.size) {
                        val count = input.read(buffer, read, buffer.size - read)
                        if (count <= 0) break
                        read += count
                    }
                    buffer.copyOf(read)
                }
            } catch (_: Exception) {
                continue
            }
            if (header.size >= 20 &&
                String(header, 16, 4, Charsets.US_ASCII) == "CMYK"
            ) {
                return true
            }
        }
        return false
    }

    /**
     * veraPDF rule 6.2.4.3-3 rejects DeviceCMYK paint in page content, Form
     * XObjects, annotation appearance streams, tiling patterns, inline images
     * and image XObjects unless the file declares a CMYK OutputIntent or a
     * DefaultCMYK colour space. When the preparation keeps or adds the default
     * sRGB OutputIntent, remaining DeviceCMYK paint is converted to DeviceRGB
     * with the simple subtractive formula `rgb = (1 - cmyk) * (1 - k)` (the
     * same approximation used for 4-component annotation colours). Shadings
     * and images whose filter/bit depth is not supported by the conversion are
     * left untouched; content streams are only rewritten when they actually
     * contain DeviceCMYK.
     */
    private fun convertDeviceCmykToRgb(document: PDDocument) {
        val converter = DeviceCmykConverter(document)
        for (page in document.pages) {
            val resources = page.resources
            converter.convertPageContents(page, resources)
            converter.convertResources(resources)
            val annotations = try {
                page.annotations
            } catch (_: Exception) {
                emptyList()
            }
            for (annotation in annotations) {
                val appearance = annotation.cosObject.getCOSDictionary(COSName.AP) ?: continue
                for (key in APPEARANCE_ENTRY_NAMES) {
                    converter.convertAppearanceEntry(appearance.getDictionaryObject(key))
                }
            }
        }
    }

    private fun isDeviceCmykColorSpace(value: COSBase?): Boolean {
        if (value == null) return false
        if (value is COSName) return value.name == "DeviceCMYK"
        if (value is COSArray && value.size() > 0) {
            val first = value.getObject(0)
            return first is COSName && first.name == "DeviceCMYK"
        }
        return false
    }

    private fun resolvesToDeviceCmyk(name: COSName, resources: PDResources?): Boolean {
        if (name.name == "DeviceCMYK") return true
        val colorSpaces = resources?.cosObject
            ?.getDictionaryObject(COSName.COLORSPACE) as? COSDictionary ?: return false
        return isDeviceCmykColorSpace(colorSpaces.getDictionaryObject(name))
    }

    private inner class DeviceCmykConverter(private val document: PDDocument) {
        private val seenStreams: MutableSet<COSBase> =
            Collections.newSetFromMap(IdentityHashMap())
        private val seenResources: MutableSet<COSBase> =
            Collections.newSetFromMap(IdentityHashMap())
        private val seenImages: MutableSet<COSBase> =
            Collections.newSetFromMap(IdentityHashMap())

        fun convertPageContents(page: PDPage, resources: PDResources?) {
            val contents = page.cosObject.getDictionaryObject(COSName.CONTENTS) ?: return
            val firstStream = when (contents) {
                is COSStream -> contents
                is COSArray -> contents.getObject(0) as? COSStream
                else -> null
            } ?: return
            if (!seenStreams.add(firstStream)) return
            val parser = try {
                PDFStreamParser(page)
            } catch (_: Exception) {
                return
            }
            val bytes = rewriteContent(parser, resources) ?: return
            val replacement = document.document.createCOSStream()
            replacement.createOutputStream(COSName.FLATE_DECODE).use { it.write(bytes) }
            page.cosObject.setItem(COSName.CONTENTS, replacement)
        }

        fun convertForm(form: PDFormXObject) {
            val pdStream = form.contentStream ?: return
            if (!seenStreams.add(pdStream.cosObject)) return
            val parser = try {
                PDFStreamParser(form)
            } catch (_: Exception) {
                return
            }
            val bytes = rewriteContent(parser, form.resources) ?: return
            pdStream.cosObject.createOutputStream(COSName.FLATE_DECODE).use { it.write(bytes) }
            pdStream.cosObject.isNeedToBeUpdated = true
            convertResources(form.resources)
        }

        fun convertAppearanceEntry(entry: COSBase?) {
            when (entry) {
                is COSStream -> convertForm(PDAppearanceStream(entry))
                is COSDictionary -> {
                    for (key in entry.keySet()) {
                        convertAppearanceEntry(entry.getDictionaryObject(key))
                    }
                }
            }
        }

        fun convertResources(resources: PDResources?) {
            if (resources == null) return
            if (!seenResources.add(resources.cosObject)) return
            for (name in resources.xObjectNames) {
                val xObject = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
                when (xObject) {
                    is PDFormXObject -> convertForm(xObject)
                    is PDImageXObject -> convertImage(xObject, resources)
                }
            }
            for (name in resources.patternNames) {
                val pattern = runCatching { resources.getPattern(name) }.getOrNull() ?: continue
                if (pattern is PDTilingPattern) convertPattern(pattern)
            }
        }

        private fun convertPattern(pattern: PDTilingPattern) {
            val pdStream = pattern.contentStream ?: return
            if (!seenStreams.add(pdStream.cosObject)) return
            val parser = try {
                PDFStreamParser(pattern)
            } catch (_: Exception) {
                return
            }
            val bytes = rewriteContent(parser, pattern.resources) ?: return
            pdStream.cosObject.createOutputStream(COSName.FLATE_DECODE).use { it.write(bytes) }
            pdStream.cosObject.isNeedToBeUpdated = true
            convertResources(pattern.resources)
        }

        private fun convertImage(image: PDImageXObject, resources: PDResources?) {
            val dict = image.cosObject
            if (dict.getBoolean(COSName.IMAGE_MASK, false)) return
            val colorSpace = dict.getDictionaryObject(COSName.COLORSPACE) ?: return
            val isCmyk = if (colorSpace is COSName) {
                resolvesToDeviceCmyk(colorSpace, resources)
            } else {
                isDeviceCmykColorSpace(colorSpace)
            }
            if (!isCmyk) return
            if (!seenImages.add(dict)) return
            val width = dict.getInt(COSName.WIDTH, 0)
            val height = dict.getInt(COSName.HEIGHT, 0)
            val bits = dict.getInt(COSName.BITS_PER_COMPONENT, 8)
            if (width <= 0 || height <= 0 || bits != 8) return
            if (width.toLong() * height.toLong() > MAX_CMYK_IMAGE_PIXELS) return
            val filters = rawFilterNames(dict)
            val bitmap = when {
                filters.isEmpty() || filters == listOf("FlateDecode") ->
                    decodeFlateCmykImage(image, dict, width, height)
                filters == listOf("DCTDecode") -> decodeJpegImage(dict)
                else -> null
            } ?: return
            try {
                // The conversion output is always opaque; clearing the alpha
                // flag keeps LosslessFactory from adding an /SMask (forbidden in
                // PDF/A-1B, rule 6.4-2).
                bitmap.setHasAlpha(false)
                val replacement = runCatching {
                    LosslessFactory.createFromImage(document, bitmap)
                }.getOrNull() ?: return
                replaceStream(dict, replacement.cosObject)
            } finally {
                bitmap.recycle()
            }
        }

        private fun rawFilterNames(dict: COSStream): List<String> {
            val filters = dict.getDictionaryObject(COSName.FILTER) ?: return emptyList()
            return when (filters) {
                is COSName -> listOf(filters.name)
                is COSArray -> (0 until filters.size()).mapNotNull {
                    (filters.getObject(it) as? COSName)?.name
                }
                else -> emptyList()
            }
        }

        private fun decodeFlateCmykImage(
            image: PDImageXObject,
            dict: COSStream,
            width: Int,
            height: Int
        ): Bitmap? {
            val bytes = try {
                image.createInputStream().use { it.readBytes() }
            } catch (_: Exception) {
                return null
            }
            if (bytes.size < width * height * 4) return null
            val invert = isInvertedDecode(dict.getCOSArray(COSName.DECODE))
            val pixels = IntArray(width * height)
            var offset = 0
            for (index in pixels.indices) {
                val r = convertSamplePair(bytes[offset], bytes[offset + 1], bytes[offset + 2], bytes[offset + 3], invert)
                pixels[index] = r
                offset += 4
            }
            return try {
                Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            } catch (_: Exception) {
                null
            }
        }

        private fun decodeJpegImage(dict: COSStream): Bitmap? {
            val raw = try {
                dict.createRawInputStream().use { it.readBytes() }
            } catch (_: Exception) {
                return null
            }
            val decoded = try {
                BitmapFactory.decodeByteArray(raw, 0, raw.size)
            } catch (_: Exception) {
                null
            } ?: return null
            if (decoded.config == Bitmap.Config.ARGB_8888) return decoded
            val converted = decoded.copy(Bitmap.Config.ARGB_8888, false)
            if (converted !== decoded) decoded.recycle()
            return converted
        }

        private fun convertSamplePair(
            cByte: Byte,
            mByte: Byte,
            yByte: Byte,
            kByte: Byte,
            invert: Boolean
        ): Int {
            var c = (cByte.toInt() and 0xFF) / 255f
            var m = (mByte.toInt() and 0xFF) / 255f
            var y = (yByte.toInt() and 0xFF) / 255f
            var k = (kByte.toInt() and 0xFF) / 255f
            if (invert) {
                c = 1f - c
                m = 1f - m
                y = 1f - y
                k = 1f - k
            }
            val rgb = cmykToRgb(c, m, y, k)
            return Color.rgb(
                (rgb[0] * 255f).roundToInt().coerceIn(0, 255),
                (rgb[1] * 255f).roundToInt().coerceIn(0, 255),
                (rgb[2] * 255f).roundToInt().coerceIn(0, 255)
            )
        }

        private fun replaceStream(target: COSStream, replacement: COSStream) {
            val keys = target.keySet().toList()
            for (key in keys) target.removeItem(key)
            for (key in replacement.keySet()) {
                target.setItem(key, replacement.getItem(key))
            }
            target.isNeedToBeUpdated = true
            replacement.createRawInputStream().use { input ->
                target.createRawOutputStream().use { output -> input.copyTo(output) }
            }
        }

        /**
         * Parses a content stream and rewrites only DeviceCMYK paint into
         * DeviceRGB. Returns null when nothing had to change.
         */
        private fun rewriteContent(parser: PDFStreamParser, resources: PDResources?): ByteArray? {
            val tokens: List<Any> = try {
                parser.parse()
                parser.tokens ?: return null
            } catch (_: Exception) {
                return null
            }
            if (tokens.isEmpty()) return null
            val output = ByteArrayOutputStream()
            val operands = ArrayList<Any>()
            var nonStrokingCmyk = false
            var strokingCmyk = false
            val states = ArrayDeque<BooleanArray>()
            var changed = false
            for (token in tokens) {
                if (token !is Operator) {
                    operands.add(token)
                    continue
                }
                var operatorName = token.name
                var rewrittenOperands: List<Any>? = null
                when (operatorName) {
                    "q" -> states.addLast(booleanArrayOf(nonStrokingCmyk, strokingCmyk))
                    "Q" -> if (states.isNotEmpty()) {
                        val state = states.removeLast()
                        nonStrokingCmyk = state[0]
                        strokingCmyk = state[1]
                    }
                    "k", "K" -> {
                        val numbers = if (operands.size == 4) {
                            operands.map { it as? COSNumber }
                        } else {
                            emptyList()
                        }
                        if (numbers.size == 4 && numbers.all { it != null }) {
                            val rgb = cmykToRgb(
                                numbers[0]!!.floatValue(),
                                numbers[1]!!.floatValue(),
                                numbers[2]!!.floatValue(),
                                numbers[3]!!.floatValue()
                            )
                            rewrittenOperands = listOf(
                                COSFloat(rgb[0]),
                                COSFloat(rgb[1]),
                                COSFloat(rgb[2])
                            )
                            if (operatorName == "k") {
                                operatorName = "rg"
                                nonStrokingCmyk = false
                            } else {
                                operatorName = "RG"
                                strokingCmyk = false
                            }
                            changed = true
                        }
                    }
                    "g" -> nonStrokingCmyk = false
                    "G" -> strokingCmyk = false
                    "rg" -> nonStrokingCmyk = false
                    "RG" -> strokingCmyk = false
                    "cs", "CS" -> {
                        val name = operands.firstOrNull() as? COSName
                        val cmyk = name != null && resolvesToDeviceCmyk(name, resources)
                        if (cmyk && name != null) {
                            rewrittenOperands = listOf(COSName.DEVICERGB)
                            changed = true
                        }
                        if (operatorName == "cs") {
                            nonStrokingCmyk = cmyk
                        } else {
                            strokingCmyk = cmyk
                        }
                    }
                    "sc", "scn", "SC", "SCN" -> {
                        val cmyk = if (operatorName == "sc" || operatorName == "scn") {
                            nonStrokingCmyk
                        } else {
                            strokingCmyk
                        }
                        if (cmyk) {
                            val converted = convertColorOperands(operands)
                            if (converted != null) {
                                rewrittenOperands = converted
                                changed = true
                            }
                        }
                    }
                    "BI" -> {
                        if (convertInlineImage(token)) {
                            writeInlineImage(token, output)
                            operands.clear()
                            changed = true
                            continue
                        }
                    }
                }
                val toWrite = rewrittenOperands ?: operands
                for (operand in toWrite) writeToken(operand, output)
                writeOperator(operatorName, output)
                operands.clear()
            }
            return if (changed) output.toByteArray() else null
        }

        private fun convertColorOperands(operands: List<Any>): List<Any>? {
            if (operands.size != 4 && operands.size != 5) return null
            val numbers = operands.take(4).map { it as? COSNumber }
            if (numbers.any { it == null }) return null
            val trailing = operands.getOrNull(4)
            if (trailing != null && trailing !is COSName) return null
            val rgb = cmykToRgb(
                numbers[0]!!.floatValue(),
                numbers[1]!!.floatValue(),
                numbers[2]!!.floatValue(),
                numbers[3]!!.floatValue()
            )
            val result = ArrayList<Any>(4)
            result.add(COSFloat(rgb[0]))
            result.add(COSFloat(rgb[1]))
            result.add(COSFloat(rgb[2]))
            if (trailing != null) result.add(trailing)
            return result
        }

        private fun convertInlineImage(operator: Operator): Boolean {
            val params = operator.imageParameters ?: return false
            val data = operator.imageData ?: return false
            if (params.getBoolean(COSName.getPDFName("IM"), false) ||
                params.getBoolean(COSName.getPDFName("ImageMask"), false)
            ) {
                return false
            }
            val colorSpace = params.getDictionaryObject(COSName.getPDFName("CS"))
                ?: params.getDictionaryObject(COSName.COLORSPACE)
                ?: return false
            if (!isDeviceCmykColorSpace(colorSpace)) return false
            if (params.containsKey(COSName.getPDFName("F")) || params.containsKey(COSName.FILTER)) {
                return false
            }
            val width = params.getInt(COSName.getPDFName("W"), params.getInt(COSName.WIDTH, 0))
            val height = params.getInt(COSName.getPDFName("H"), params.getInt(COSName.HEIGHT, 0))
            val bits = params.getInt(
                COSName.getPDFName("BPC"),
                params.getInt(COSName.BITS_PER_COMPONENT, 8)
            )
            if (width <= 0 || height <= 0 || bits != 8) return false
            if (data.size < width * height * 4) return false
            val decode = params.getCOSArray(COSName.getPDFName("D"))
                ?: params.getCOSArray(COSName.DECODE)
            val invert = isInvertedDecode(decode)
            val rgb = ByteArray(width * height * 3)
            var source = 0
            var target = 0
            for (pixel in 0 until width * height) {
                var c = (data[source].toInt() and 0xFF) / 255f
                var m = (data[source + 1].toInt() and 0xFF) / 255f
                var y = (data[source + 2].toInt() and 0xFF) / 255f
                var k = (data[source + 3].toInt() and 0xFF) / 255f
                source += 4
                if (invert) {
                    c = 1f - c
                    m = 1f - m
                    y = 1f - y
                    k = 1f - k
                }
                val color = cmykToRgb(c, m, y, k)
                rgb[target++] = (color[0] * 255f).roundToInt().coerceIn(0, 255).toByte()
                rgb[target++] = (color[1] * 255f).roundToInt().coerceIn(0, 255).toByte()
                rgb[target++] = (color[2] * 255f).roundToInt().coerceIn(0, 255).toByte()
            }
            operator.setImageData(rgb)
            val abbreviation = COSName.getPDFName("CS")
            if (params.containsKey(abbreviation)) {
                params.setItem(abbreviation, COSName.DEVICERGB)
            } else {
                params.setItem(COSName.COLORSPACE, COSName.DEVICERGB)
            }
            return true
        }

        private fun writeInlineImage(operator: Operator, output: OutputStream) {
            output.write("BI\n".toByteArray(Charsets.ISO_8859_1))
            val params = operator.imageParameters
            if (params != null) {
                for (key in params.keySet()) {
                    writeToken(key, output)
                    writeToken(params.getItem(key), output)
                }
            }
            output.write("\nID\n".toByteArray(Charsets.ISO_8859_1))
            operator.imageData?.let { output.write(it) }
            output.write("\nEI\n".toByteArray(Charsets.ISO_8859_1))
        }

        private fun isInvertedDecode(decode: COSArray?): Boolean {
            if (decode == null || decode.size() != 8) return false
            for (i in 0 until 4) {
                val min = (decode.getObject(i * 2) as? COSNumber)?.floatValue() ?: return false
                val max = (decode.getObject(i * 2 + 1) as? COSNumber)?.floatValue() ?: return false
                if (min != 1f || max != 0f) return false
            }
            return true
        }

        private fun writeOperator(name: String, output: OutputStream) {
            output.write(name.toByteArray(Charsets.ISO_8859_1))
            output.write('\n'.code)
        }

        private fun writeToken(token: Any, output: OutputStream) {
            when (token) {
                is Operator -> writeOperator(token.name, output)
                is COSNumber -> {
                    when (token) {
                        is COSFloat -> token.writePDF(output)
                        is COSInteger -> token.writePDF(output)
                        else -> output.write(
                            String.format(Locale.US, "%.4f", token.floatValue())
                                .toByteArray(Charsets.ISO_8859_1)
                        )
                    }
                    output.write(' '.code)
                }
                is COSName -> {
                    token.writePDF(output)
                    output.write(' '.code)
                }
                is COSString -> {
                    writeHexString(token.bytes, output)
                    output.write(' '.code)
                }
                is COSArray -> {
                    output.write('['.code)
                    for (i in 0 until token.size()) {
                        writeToken(token.get(i), output)
                    }
                    output.write(']'.code)
                    output.write(' '.code)
                }
                is COSDictionary -> {
                    output.write("<< ".toByteArray(Charsets.ISO_8859_1))
                    for (key in token.keySet()) {
                        writeToken(key, output)
                        writeToken(token.getItem(key), output)
                    }
                    output.write(">> ".toByteArray(Charsets.ISO_8859_1))
                }
                is COSObject -> {
                    output.write(
                        "${token.objectNumber} ${token.generationNumber} R "
                            .toByteArray(Charsets.ISO_8859_1)
                    )
                }
                is COSBoolean -> {
                    token.writePDF(output)
                    output.write(' '.code)
                }
                is COSNull -> {
                    token.writePDF(output)
                    output.write(' '.code)
                }
                else -> {
                    output.write(token.toString().toByteArray(Charsets.ISO_8859_1))
                    output.write(' '.code)
                }
            }
        }
    }

    private fun cmykToRgb(c: Float, m: Float, y: Float, k: Float): FloatArray {
        val cc = c.coerceIn(0f, 1f)
        val mm = m.coerceIn(0f, 1f)
        val yy = y.coerceIn(0f, 1f)
        val kk = k.coerceIn(0f, 1f)
        return floatArrayOf(
            (1f - cc) * (1f - kk),
            (1f - mm) * (1f - kk),
            (1f - yy) * (1f - kk)
        )
    }

    private fun writeHexString(bytes: ByteArray, output: OutputStream) {
        val hex = "0123456789ABCDEF"
        output.write('<'.code)
        for (b in bytes) {
            val value = b.toInt() and 0xFF
            output.write(hex[value shr 4].code)
            output.write(hex[value and 0x0F].code)
        }
        output.write('>'.code)
    }

    /**
     * Structural preflight of [source]: page count, encryption, XMP/PDF-A
     * identification, fonts (embedded or not), image count and findings for
     * active content, transparency and page geometry.
     *
     * This is an object-graph inspection, not an ISO PDF/A or PDF/UA
     * conformance validator; use an external preflight tool for certification.
     */
    suspend fun preflight(
        source: Uri,
        password: String? = null
    ): PdfPreflightReport = operation {
        load(source, password).use { document ->
            PdfPreflightAnalyzer.analyze(document)
        }
    }

    /**
     * Full structural inspection: preflight findings plus metadata, page boxes,
     * link annotations, attachments, outline/form counts and object-graph
     * statistics. The result can be exported with [PdfDocumentInspection.toJson]
     * and [PdfDocumentInspection.toMarkdown].
     *
     * This is an object-graph inspection, not an ISO PDF/A or PDF/UA
     * conformance validator.
     */
    suspend fun inspect(
        source: Uri,
        password: String? = null
    ): PdfDocumentInspection = operation {
        val loaded = loadForInspection(source, password)
        loaded.document.use { document ->
            PdfDocumentInspector.inspect(document, loaded.objectLoadFailures)
        }
    }

    /**
     * Loss-aware optimization pass using the existing image recompression logic.
     * Returns the number of recompressed image resources.
     */
    suspend fun optimizePdf(
        source: Uri,
        destination: Uri,
        maxImageDimension: Int = 1600,
        jpegQuality: Int = 75,
        password: String? = null
    ): Int = operation {
        require(maxImageDimension in 1..4096) { "maxImageDimension must be in 1..4096" }
        require(jpegQuality in 1..100) { "jpegQuality must be in 1..100" }
        load(source, password).use { document ->
            if (document.isEncrypted) document.setAllSecurityToBeRemoved(true)
            var replaced = 0
            val seen: MutableSet<COSBase> = Collections.newSetFromMap(IdentityHashMap())
            for (page in document.pages) {
                replaced += compressResources(
                    document,
                    page.resources,
                    seen,
                    maxImageDimension,
                    jpegQuality
                )
            }
            write(document, destination)
            replaced
        }
    }

    private fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    /** Concatenates [sources] in order into one document. */
    suspend fun merge(sources: List<Uri>, destination: Uri) = operation {
        require(sources.isNotEmpty()) { "sources must not be empty" }

        PDDocument().use { output ->
            for (source in sources) {
                load(source).use { input ->
                    for (page in input.pages) {
                        output.importPage(page)
                    }
                }
            }
            write(output, destination)
        }
    }

    /**
     * Copies [pages] (in the given order) from [source] into a new document.
     * Duplicates and reordering are allowed.
     */
    suspend fun extractPages(source: Uri, pages: List<Int>, destination: Uri) = operation {
        require(pages.isNotEmpty()) { "pages must not be empty" }

        load(source).use { input ->
            PDDocument().use { output ->
                for (index in pages) {
                    input.requirePage(index)
                    output.importPage(input.pages[index])
                }
                write(output, destination)
            }
        }
    }

    /** Removes [pages] from [source] and writes the rest to [destination]. */
    suspend fun removePages(source: Uri, pages: List<Int>, destination: Uri) = operation {
        require(pages.isNotEmpty()) { "pages must not be empty" }

        load(source).use { document ->
            val unique = pages.distinct()
            unique.forEach { document.requirePage(it) }

            for (index in unique.sortedDescending()) {
                document.pages.remove(index)
            }

            write(document, destination)
        }
    }

    /**
     * Writes the pages of [source] following [order]. Every index must be valid;
     * [order] may drop pages by omitting them.
     */
    suspend fun reorderPages(source: Uri, order: List<Int>, destination: Uri) = operation {
        require(order.isNotEmpty()) { "order must not be empty" }

        load(source).use { input ->
            PDDocument().use { output ->
                for (index in order) {
                    input.requirePage(index)
                    output.importPage(input.pages[index])
                }
                write(output, destination)
            }
        }
    }

    /**
     * Inserts every page of [other] into [source] at [atIndex] (0..page count)
     * and writes the result to [destination].
     */
    suspend fun insertPages(
        source: Uri,
        other: Uri,
        atIndex: Int,
        destination: Uri
    ) = operation {
        load(source).use { input ->
            val count = input.numberOfPages
            require(atIndex in 0..count) { "atIndex must be in 0..$count" }

            load(other).use { inserted ->
                PDDocument().use { output ->
                    for (index in 0 until atIndex) {
                        output.importPage(input.pages[index])
                    }
                    for (page in inserted.pages) {
                        output.importPage(page)
                    }
                    for (index in atIndex until count) {
                        output.importPage(input.pages[index])
                    }
                    write(output, destination)
                }
            }
        }
    }

    /**
     * Composes several source pages onto fewer A4/Letter-style output pages.
     *
     * This implementation rasterizes source pages first; text and vectors are
     * not preserved as live PDF objects. It is suitable for print review/N-up
     * proofing, not lossless content editing.
     */
    suspend fun nUp(
        source: Uri,
        destination: Uri,
        options: PdfNupOptions = PdfNupOptions(),
        password: String? = null
    ) = operation {
        require(options.columns > 0 && options.rows > 0) {
            "N-up columns and rows must be positive"
        }
        require(options.columns * options.rows <= 16) {
            "N-up supports at most 16 cells per output page"
        }
        require(options.dpi in 72..600) { "N-up dpi must be in 72..600" }
        require(options.marginPoints >= 0f) { "marginPoints must not be negative" }
        require(options.gutterPoints >= 0f) { "gutterPoints must not be negative" }

        load(source, password).use { input ->
            if (input.isEncrypted) input.setAllSecurityToBeRemoved(true)
            val perPage = options.columns * options.rows
            val renderer = PDFRenderer(input)
            PDDocument().use { output ->
                val sourceCount = input.numberOfPages
                var pageSlot = 0
                var newPage: PDPage? = null

                for (sourceIndex in 0 until sourceCount) {
                    if (pageSlot == 0) {
                        newPage = PDPage(PDRectangle.A4)
                        output.addPage(newPage)
                    }
                    val page = newPage ?: throw BilanPdfException("N-up output page missing")
                    val slotIndex = pageSlot
                    val col = slotIndex % options.columns
                    val row = slotIndex / options.columns
                    val bitmap = renderer.renderImageWithDPI(
                        sourceIndex,
                        options.dpi.toFloat(),
                        com.tom_roush.pdfbox.rendering.ImageType.ARGB
                    )
                    val image = try {
                        PDImageXObject.createFromByteArray(
                            output,
                            bitmapToPng(bitmap),
                            "nup-$sourceIndex"
                        )
                    } finally {
                        bitmap.recycle()
                    }

                    val usableWidth = page.mediaBox.width - 2f * options.marginPoints -
                        (options.columns - 1) * options.gutterPoints
                    val usableHeight = page.mediaBox.height - 2f * options.marginPoints -
                        (options.rows - 1) * options.gutterPoints
                    val cellWidth = usableWidth / options.columns
                    val cellHeight = usableHeight / options.rows
                    val imageRatio = image.width.toFloat() / image.height.toFloat()
                    val cellRatio = cellWidth / cellHeight
                    val drawWidth: Float
                    val drawHeight: Float
                    if (imageRatio > cellRatio) {
                        drawWidth = cellWidth
                        drawHeight = cellWidth / imageRatio
                    } else {
                        drawHeight = cellHeight
                        drawWidth = cellHeight * imageRatio
                    }
                    val x = options.marginPoints + col * (cellWidth + options.gutterPoints) +
                        (cellWidth - drawWidth) / 2f
                    val y = page.mediaBox.height - options.marginPoints - (row + 1) * cellHeight -
                        (row + 1) * options.gutterPoints + options.gutterPoints +
                        (cellHeight - drawHeight) / 2f

                    PDPageContentStream(output, page, PDPageContentStream.AppendMode.APPEND, true, true).use { stream ->
                        stream.drawImage(image, x, y, drawWidth, drawHeight)
                    }

                    pageSlot++
                    if (pageSlot == perPage || sourceIndex == sourceCount - 1) pageSlot = 0
                }
                write(output, destination)
            }
        }
    }

    /** Compares extracted text on corresponding pages using a common-prefix/suffix similarity. */
    suspend fun compareText(
        left: Uri,
        right: Uri,
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfDocumentComparison = operation {
        load(left, leftPassword).use { leftDocument ->
            load(right, rightPassword).use { rightDocument ->
                val leftCount = leftDocument.numberOfPages
                val rightCount = rightDocument.numberOfPages
                val count = maxOf(leftCount, rightCount)
                val pages = mutableListOf<PdfPageTextDiff>()
                for (index in 0 until count) {
                    val leftText = if (index < leftCount) pageText(leftDocument, index) else ""
                    val rightText = if (index < rightCount) pageText(rightDocument, index) else ""
                    val similarity = textSimilarity(leftText, rightText)
                    pages += PdfPageTextDiff(index, leftText, rightText, similarity < 0.9999, similarity)
                }
                PdfDocumentComparison(
                    identicalText = pages.all { !it.changed },
                    pages = pages,
                    leftPageCount = leftCount,
                    rightPageCount = rightCount
                )
            }
        }
    }

    /**
     * Page-by-page word-level text diff of [left] and [right]. Each page
     * reports added/removed text and the ordered segments (EQUAL/ADDED/REMOVED).
     * [PdfTextDiffReport.toJson] and [PdfTextDiffReport.toMarkdown] produce
     * exportable reports.
     */
    suspend fun diffText(
        left: Uri,
        right: Uri,
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfTextDiffReport = operation {
        load(left, leftPassword).use { leftDocument ->
            load(right, rightPassword).use { rightDocument ->
                val leftCount = leftDocument.numberOfPages
                val rightCount = rightDocument.numberOfPages
                val count = maxOf(leftCount, rightCount)
                val pages = ArrayList<PdfPageTextDiffDetail>(count)
                for (index in 0 until count) {
                    val leftText = if (index < leftCount) pageText(leftDocument, index) else ""
                    val rightText = if (index < rightCount) pageText(rightDocument, index) else ""
                    val segments = PdfTextDiffEngine.diff(leftText, rightText)
                    val added = segments
                        .filter { it.type == PdfTextChangeType.ADDED }
                        .joinToString(" ") { it.text }
                    val removed = segments
                        .filter { it.type == PdfTextChangeType.REMOVED }
                        .joinToString(" ") { it.text }
                    pages.add(
                        PdfPageTextDiffDetail(
                            pageIndex = index,
                            added = added,
                            removed = removed,
                            segments = segments,
                            leftLength = leftText.length,
                            rightLength = rightText.length
                        )
                    )
                }
                PdfTextDiffReport(
                    identicalText = pages.all { !it.changed },
                    leftPageCount = leftCount,
                    rightPageCount = rightCount,
                    pages = pages
                )
            }
        }
    }

    /**
     * Compares corresponding pages of two PDFs visually: each page is rendered
     * up to [PdfVisualDiffOptions.maxDimension] pixels and compared pixel by
     * pixel. Pages present on only one side, and pages whose rendered size
     * differs, are reported as changed with ratio 1.0.
     */
    suspend fun visualDiff(
        left: Uri,
        right: Uri,
        options: PdfVisualDiffOptions = PdfVisualDiffOptions(),
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfDocumentVisualDiff = operation {
        load(left, leftPassword).use { leftDocument ->
            load(right, rightPassword).use { rightDocument ->
                val leftCount = leftDocument.numberOfPages
                val rightCount = rightDocument.numberOfPages
                val count = maxOf(leftCount, rightCount)
                val leftRenderer = PDFRenderer(leftDocument)
                val rightRenderer = PDFRenderer(rightDocument)
                val pages = ArrayList<PdfPageVisualDiff>(count)
                for (index in 0 until count) {
                    val inLeft = index < leftCount
                    val inRight = index < rightCount
                    if (!inLeft || !inRight) {
                        pages += PdfPageVisualDiff(
                            pageIndex = index,
                            presentInLeft = inLeft,
                            presentInRight = inRight,
                            leftWidth = 0,
                            leftHeight = 0,
                            rightWidth = 0,
                            rightHeight = 0,
                            differenceRatio = 1f,
                            changed = true
                        )
                        continue
                    }
                    val leftBitmap = renderForVisualDiff(
                        leftRenderer,
                        leftDocument,
                        index,
                        options.maxDimension
                    )
                    val rightBitmap = try {
                        renderForVisualDiff(
                            rightRenderer,
                            rightDocument,
                            index,
                            options.maxDimension
                        )
                    } catch (t: Throwable) {
                        leftBitmap.recycle()
                        throw t
                    }
                    try {
                        val ratio = compareBitmaps(
                            leftBitmap,
                            rightBitmap,
                            options.colorTolerance
                        )
                        pages += PdfPageVisualDiff(
                            pageIndex = index,
                            presentInLeft = true,
                            presentInRight = true,
                            leftWidth = leftBitmap.width,
                            leftHeight = leftBitmap.height,
                            rightWidth = rightBitmap.width,
                            rightHeight = rightBitmap.height,
                            differenceRatio = ratio,
                            changed = ratio > options.changeThreshold
                        )
                    } finally {
                        leftBitmap.recycle()
                        rightBitmap.recycle()
                    }
                }
                PdfDocumentVisualDiff(
                    identical = pages.all { !it.changed },
                    leftPageCount = leftCount,
                    rightPageCount = rightCount,
                    pages = pages
                )
            }
        }
    }

    private fun renderForVisualDiff(
        renderer: PDFRenderer,
        document: PDDocument,
        pageIndex: Int,
        maxDimension: Int
    ): Bitmap {
        val page = document.pages[pageIndex]
        val box = page.cropBox ?: page.mediaBox
        val rotated = page.rotation % 180 != 0
        val width = if (rotated) box.height else box.width
        val height = if (rotated) box.width else box.height
        val longest = maxOf(width, height).coerceAtLeast(1f)
        val scale = (maxDimension.toFloat() / longest).coerceAtMost(1f)
        return renderer.renderImage(
            pageIndex,
            scale,
            com.tom_roush.pdfbox.rendering.ImageType.RGB
        )
    }

    private fun compareBitmaps(left: Bitmap, right: Bitmap, colorTolerance: Int): Float {
        if (left.width != right.width || left.height != right.height) return 1f
        val width = left.width
        val height = left.height
        val total = width * height
        if (total <= 0) return 0f
        val leftPixels = IntArray(total)
        val rightPixels = IntArray(total)
        left.getPixels(leftPixels, 0, width, 0, 0, width, height)
        right.getPixels(rightPixels, 0, width, 0, 0, width, height)
        var differing = 0
        for (i in 0 until total) {
            val a = leftPixels[i]
            val b = rightPixels[i]
            val dr = kotlin.math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
            val dg = kotlin.math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
            val db = kotlin.math.abs((a and 0xFF) - (b and 0xFF))
            val da = kotlin.math.abs(((a ushr 24) and 0xFF) - ((b ushr 24) and 0xFF))
            if (dr > colorTolerance || dg > colorTolerance ||
                db > colorTolerance || da > colorTolerance
            ) {
                differing++
            }
        }
        return differing.toFloat() / total.toFloat()
    }

    /**
     * Shrinks the crop box of [pages] by margins expressed as fractions of the
     * page (0..1). A margin of 0.1 on the left removes 10% of the width.
     */
    suspend fun cropPages(
        source: Uri,
        pages: List<Int>,
        margins: PdfCropMargins,
        destination: Uri
    ) = operation {
        require(pages.isNotEmpty()) { "pages must not be empty" }
        require(
            margins.left + margins.right < 1f && margins.top + margins.bottom < 1f
        ) { "margins must leave a non-empty area" }
        require(
            margins.left >= 0f && margins.right >= 0f &&
                margins.top >= 0f && margins.bottom >= 0f
        ) { "margins must not be negative" }

        load(source).use { document ->
            for (index in pages.distinct()) {
                document.requirePage(index)
                val page = document.pages[index]
                val box = page.cropBox
                val left = box.lowerLeftX + margins.left * box.width
                val right = box.upperRightX - margins.right * box.width
                val bottom = box.lowerLeftY + margins.bottom * box.height
                val top = box.upperRightY - margins.top * box.height
                page.cropBox = PDRectangle(
                    left,
                    bottom,
                    (right - left).coerceAtLeast(1f),
                    (top - bottom).coerceAtLeast(1f)
                )
            }
            write(document, destination)
        }
    }

    /** Updates the document information dictionary; null values are left as-is. */
    suspend fun setMetadata(
        source: Uri,
        destination: Uri,
        title: String? = null,
        author: String? = null,
        subject: String? = null,
        keywords: String? = null,
        creator: String? = null,
        producer: String? = null
    ) = operation {
        load(source).use { document ->
            val info = document.documentInformation
            title?.let { info.title = it }
            author?.let { info.author = it }
            subject?.let { info.subject = it }
            keywords?.let { info.keywords = it }
            creator?.let { info.creator = it }
            producer?.let { info.producer = it }
            write(document, destination)
        }
    }

    /** Rotates [pages] by [rotation] degrees (a multiple of 90). */
    suspend fun rotatePages(
        source: Uri,
        pages: List<Int>,
        rotation: Int,
        destination: Uri
    ) = operation {
        require(rotation % 90 == 0) { "rotation must be a multiple of 90" }

        load(source).use { document ->
            for (index in pages) {
                document.requirePage(index)
                val page = document.pages[index]
                page.rotation = (((page.rotation + rotation) % 360) + 360) % 360
            }
            write(document, destination)
        }
    }

    /**
     * Dimensions and CTM mapping for authoring in the page's displayed
     * coordinate space. The authoring space is bottom-left origin, y-up, with
     * dimensions after applying `/Rotate`; [matrix] maps it to raw PDF user
     * space.
     */
    private data class RotatedPageSpace(
        val width: Float,
        val height: Float,
        val matrix: Matrix
    )

    private fun rotatedPageSpace(page: PDPage): RotatedPageSpace {
        val box = page.cropBox ?: page.mediaBox
        val x0 = box.lowerLeftX
        val y0 = box.lowerLeftY
        val x1 = box.upperRightX
        val y1 = box.upperRightY
        val rawWidth = box.width
        val rawHeight = box.height
        return when (val rotation = ((page.rotation % 360) + 360) % 360) {
            90 -> RotatedPageSpace(
                width = rawHeight,
                height = rawWidth,
                // rawX = x1 - yVisual; rawY = y0 + xVisual
                matrix = Matrix(0f, 1f, -1f, 0f, x1, y0)
            )
            180 -> RotatedPageSpace(
                width = rawWidth,
                height = rawHeight,
                // rawX = x1 - xVisual; rawY = y1 - yVisual
                matrix = Matrix(-1f, 0f, 0f, -1f, x1, y1)
            )
            270 -> RotatedPageSpace(
                width = rawHeight,
                height = rawWidth,
                // rawX = x0 + yVisual; rawY = y1 - xVisual
                matrix = Matrix(0f, -1f, 1f, 0f, x0, y1)
            )
            else -> RotatedPageSpace(
                width = rawWidth,
                height = rawHeight,
                matrix = Matrix(1f, 0f, 0f, 1f, x0, y0)
            )
        }
    }

    /**
     * Adds "n / total" at the bottom center of every page.
     *
     * @param startAt number used for the first page.
     */
    suspend fun addPageNumbers(
        source: Uri,
        destination: Uri,
        startAt: Int = 1,
        fontSize: Float = 10f
    ) = operation {
        require(startAt >= 0) { "startAt must be >= 0" }
        require(fontSize > 0f) { "fontSize must be positive" }

        load(source).use { document ->
            val total = document.numberOfPages
            for (index in 0 until total) {
                val page = document.pages[index]
                val space = rotatedPageSpace(page)
                val label = "${startAt + index} / $total"

                PDPageContentStream(
                    document, page, PDPageContentStream.AppendMode.APPEND, true, true
                ).use { stream ->
                    stream.saveGraphicsState()
                    stream.transform(space.matrix)
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, fontSize)
                    val textWidth = PDType1Font.HELVETICA.getStringWidth(label) / 1000f * fontSize
                    stream.newLineAtOffset(
                        (space.width - textWidth) / 2f,
                        12f
                    )
                    stream.showText(label)
                    stream.endText()
                    stream.restoreGraphicsState()
                }
            }
            write(document, destination)
        }
    }

    /**
     * Draws rotated gray [text] over every page.
     *
     * Latin-1 text uses the standard Helvetica font. Other scripts (Arabic in
     * particular) embed the bundled Amiri TrueType font as a subset, shape the
     * Arabic letters into presentation forms and place them in visual order.
     * Characters the embedded font does not contain are rejected.
     */
    suspend fun addWatermark(
        source: Uri,
        destination: Uri,
        text: String,
        fontSize: Float = 48f
    ) = operation {
        require(text.isNotBlank()) { "text must not be blank" }
        require(fontSize > 0f) { "fontSize must be positive" }

        val builtIn = text.all { it.code <= 0xFF }
        load(source).use { document ->
            val embeddedFont = if (builtIn) null else loadWatermarkFont(document)
            val rendered = if (embeddedFont == null) text else ArabicWatermark.visual(text)
            for (index in 0 until document.numberOfPages) {
                val page = document.pages[index]
                val box = page.cropBox ?: page.mediaBox

                PDPageContentStream(
                    document, page, PDPageContentStream.AppendMode.APPEND, true, true
                ).use { stream ->
                    stream.saveGraphicsState()
                    stream.setNonStrokingColor(0.72f, 0.72f, 0.72f)
                    stream.beginText()
                    val font: PDFont = embeddedFont ?: PDType1Font.HELVETICA_BOLD
                    stream.setFont(font, fontSize)
                    stream.setTextMatrix(
                        Matrix.getRotateInstance(
                            Math.toRadians(45.0),
                            box.width / 4f,
                            box.height / 3f
                        )
                    )
                    stream.showText(rendered)
                    stream.endText()
                    stream.restoreGraphicsState()
                }
            }
            write(document, destination)
        }
    }

    /**
     * Lists the files embedded as PDF attachments (the `/Names /EmbeddedFiles`
     * name tree).
     */
    suspend fun listAttachments(
        source: Uri,
        password: String? = null
    ): List<PdfAttachment> = operation {
        load(source, password).use { document ->
            attachmentEntries(document).map { (name, spec) ->
                val embedded = spec.embeddedFile
                PdfAttachment(
                    name = name,
                    sizeBytes = embedded?.size ?: 0,
                    description = spec.fileDescription,
                    mimeType = embedded?.subtype
                )
            }.sortedBy { it.name }
        }
    }

    /**
     * Copies [source] to [destination] with [attachments] embedded in the
     * document-level name tree. Names must be unique and non-blank.
     */
    suspend fun addAttachments(
        source: Uri,
        destination: Uri,
        attachments: List<PdfAttachmentInput>,
        password: String? = null
    ) = operation {
        require(attachments.isNotEmpty()) { "attachments must not be empty" }
        require(attachments.all { it.name.isNotBlank() }) { "attachment names must not be blank" }
        require(attachments.map { it.name }.distinct().size == attachments.size) {
            "attachment names must be unique"
        }

        load(source, password).use { document ->
            if (document.isEncrypted) document.setAllSecurityToBeRemoved(true)
            val catalog = document.documentCatalog
            val nameDictionary = catalog.names
                ?: PDDocumentNameDictionary(catalog).also { catalog.names = it }
            val nameTree = nameDictionary.embeddedFiles
                ?: PDEmbeddedFilesNameTreeNode().also { nameDictionary.embeddedFiles = it }
            val entries = LinkedHashMap(nameTree.names ?: emptyMap())
            for (input in attachments) {
                val bytes = contentResolver.openInputStream(input.content)?.use { it.readBytes() }
                    ?: throw BilanPdfException("Cannot open attachment ${input.content}")
                val embedded = ByteArrayInputStream(bytes).use { PDEmbeddedFile(document, it) }
                embedded.subtype = contentResolver.getType(input.content) ?: "application/octet-stream"
                embedded.size = bytes.size
                val spec = PDComplexFileSpecification()
                spec.file = input.name
                spec.fileUnicode = input.name
                spec.setEmbeddedFile(embedded)
                spec.setEmbeddedFileUnicode(embedded)
                if (input.description != null) spec.fileDescription = input.description
                entries[input.name] = spec
            }
            nameTree.names = entries
            write(document, destination)
        }
    }

    /** Writes one embedded attachment's bytes to [destination]. */
    suspend fun extractAttachment(
        source: Uri,
        name: String,
        destination: Uri,
        password: String? = null
    ) = operation {
        require(name.isNotBlank()) { "attachment name must not be blank" }
        load(source, password).use { document ->
            val spec = attachmentEntries(document)[name]
                ?: throw BilanPdfException("Attachment not found: $name")
            val embedded = spec.embeddedFile
                ?: throw BilanPdfException("Attachment has no embedded data: $name")
            val output = contentResolver.openOutputStream(destination, "wt")
                ?: throw BilanPdfException("Cannot open output $destination")
            embedded.createInputStream().use { input -> output.use { input.copyTo(it) } }
        }
    }

    /**
     * Saves an encrypted copy that requires [password] to open.
     *
     * Uses the same value for user and owner passwords and 128-bit encryption.
     */
    suspend fun protectWithPassword(
        source: Uri,
        destination: Uri,
        password: String
    ) = operation {
        require(password.isNotEmpty()) { "password must not be empty" }

        load(source).use { document ->
            val policy = StandardProtectionPolicy(
                password,
                password,
                AccessPermission()
            )
            policy.encryptionKeyLength = 128
            document.protect(policy)
            write(document, destination)
        }
    }

    /** Creates a PDF whose pages match the given images, in order. */
    suspend fun imagesToPdf(images: List<Uri>, destination: Uri) = operation {
        require(images.isNotEmpty()) { "images must not be empty" }

        PDDocument().use { document ->
            for (imageUri in images) {
                val bitmap = decodeImage(imageUri)

                val bytes = try {
                    ByteArrayOutputStream().use { output ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                            throw BilanPdfException("Cannot encode image: $imageUri")
                        }
                        output.toByteArray()
                    }
                } finally {
                    bitmap.recycle()
                }

                val image = PDImageXObject.createFromByteArray(document, bytes, "image")
                val page = PDPage(PDRectangle(image.width.toFloat(), image.height.toFloat()))
                document.addPage(page)

                PDPageContentStream(document, page).use { stream ->
                    stream.drawImage(
                        image,
                        0f,
                        0f,
                        image.width.toFloat(),
                        image.height.toFloat()
                    )
                }
            }
            write(document, destination)
        }
    }

    /**
     * Draws [image] over one page of [source] and writes a new document.
     *
     * [PdfStampPlacement] coordinates are normalized against the page as
     * displayed, including `/Rotate`; the implementation maps that visual
     * space back to raw PDF user space.
     */
    suspend fun stampImage(
        source: Uri,
        image: Uri,
        placement: PdfStampPlacement,
        destination: Uri
    ) = operation {
        load(source).use { document ->
            document.requirePage(placement.pageIndex)
            val page = document.pages[placement.pageIndex]
            val space = rotatedPageSpace(page)

            // Reuse the bounds/subsampling decoder so a huge stamp source cannot
            // allocate the full bitmap before it is scaled into the PDF.
            val bitmap = decodeImage(image)

            val bytes = try {
                ByteArrayOutputStream().use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw BilanPdfException("Cannot encode image: $image")
                    }
                    output.toByteArray()
                }
            } finally {
                bitmap.recycle()
            }

            val stamp = PDImageXObject.createFromByteArray(document, bytes, "stamp")
            val x = placement.left * space.width
            val width = placement.width * space.width
            val height = placement.height * space.height
            val y = (1f - placement.top - placement.height) * space.height

            PDPageContentStream(
                document,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true
            ).use { stream ->
                stream.saveGraphicsState()
                stream.transform(space.matrix)
                stream.drawImage(stamp, x, y, width, height)
                stream.restoreGraphicsState()
            }

            write(document, destination)
        }
    }

    /** Extracts the text layer of [source]. */
    suspend fun extractText(source: Uri): String = operation {
        load(source).use { document -> PDFTextStripper().getText(document) }
    }

    /**
     * Saves a decrypted copy of [source] using a valid user or owner [password].
     *
     * The API intentionally does not expose the password role: PDF decryption
     * only requires one valid password, and the resulting full rewrite removes
     * the encryption dictionary. The original file is not modified.
     */
    suspend fun removePassword(source: Uri, password: String, destination: Uri) = operation {
        require(password.isNotEmpty()) { "password must not be empty" }

        load(source, password).use { document ->
            document.setAllSecurityToBeRemoved(true)
            write(document, destination)
        }
    }

    /**
     * Lists the fillable AcroForm fields, in document order.
     *
     * Pass [password] for encrypted forms. Reading fields does not modify the
     * source document.
     */
    suspend fun formFields(source: Uri, password: String? = null): List<PdfFormField> = operation {
        load(source, password).use { document ->
            val form = document.documentCatalog.acroForm ?: return@use emptyList()

            form.fieldTree.mapNotNull { field ->
                val name = field.fullyQualifiedName ?: return@mapNotNull null
                when (field) {
                    is PDTextField -> PdfFormField(
                        name = name,
                        kind = PdfFormFieldKind.TEXT,
                        value = field.value
                    )
                    is PDCheckBox -> PdfFormField(
                        name = name,
                        kind = PdfFormFieldKind.CHECKBOX,
                        value = if (field.isChecked) field.onValue else "off",
                        options = listOf("off", field.onValue)
                    )
                    is PDRadioButton -> PdfFormField(
                        name = name,
                        kind = PdfFormFieldKind.RADIO,
                        value = field.value,
                        options = field.onValues.toList()
                    )
                    is PDChoice -> PdfFormField(
                        name = name,
                        kind = PdfFormFieldKind.CHOICE,
                        value = field.valueAsString,
                        options = field.options
                    )
                    else -> PdfFormField(
                        name = name,
                        kind = PdfFormFieldKind.OTHER,
                        value = field.valueAsString
                    )
                }
            }.toList()
        }
    }

    /**
     * Writes [values] into a copy of [source]. Field names must come from
     * [formFields]; unknown names are ignored.
     *
     * Pass [password] for an encrypted form. As with the other form-data write
     * paths, the produced copy has document security removed after the source
     * is opened successfully.
     */
    suspend fun fillForm(
        source: Uri,
        values: Map<String, String>,
        destination: Uri,
        password: String? = null
    ) = operation {
        load(source, password).use { document ->
            if (document.isEncrypted) document.setAllSecurityToBeRemoved(true)
            val form = document.documentCatalog.acroForm
                ?: throw BilanPdfException("The document has no form")

            for ((name, value) in values) {
                val field = form.getField(name) ?: continue
                if (field is PDCheckBox) {
                    if (value == "on" || value == field.onValue) field.check() else field.unCheck()
                } else {
                    field.setValue(value)
                }
            }

            try {
                form.refreshAppearances()
            } catch (_: Exception) {
                // The field values stay valid even if an appearance cannot be built.
            }
            write(document, destination)
        }
    }

    /**
     * Exports the AcroForm field values of [source] to [destination] as FDF or
     * XFDF. Returns the number of fields in the form.
     */
    suspend fun exportFormData(
        source: Uri,
        destination: Uri,
        format: PdfFormDataFormat = PdfFormDataFormat.XFDF,
        password: String? = null
    ): Int = operation {
        load(source, password).use { document ->
            val form = document.documentCatalog.acroForm
                ?: throw BilanPdfException("The document has no form")
            val fdf = form.exportFDF()
            try {
                val output = contentResolver.openOutputStream(destination, "wt")
                    ?: throw BilanPdfException(
                        "Cannot open output $destination",
                        null,
                        BilanPdfErrorCode.IO_ERROR
                    )
                output.use { stream ->
                    when (format) {
                        PdfFormDataFormat.FDF -> fdf.save(stream)
                        PdfFormDataFormat.XFDF -> OutputStreamWriter(
                            stream,
                            Charsets.UTF_8
                        ).use { writer -> fdf.saveXFDF(writer) }
                    }
                }
            } finally {
                try {
                    fdf.close()
                } catch (_: Exception) {
                }
            }
            form.fieldTree.count()
        }
    }

    /**
     * Imports FDF or XFDF field values from [formData] into a copy of [source]
     * and writes the result to [destination]. Returns the number of fields in
     * the resulting form.
     */
    suspend fun importFormData(
        source: Uri,
        formData: Uri,
        destination: Uri,
        format: PdfFormDataFormat = PdfFormDataFormat.XFDF,
        password: String? = null
    ): Int = operation {
        load(source, password).use { document ->
            // Match the other password-aware producing operations: once the
            // caller supplied a valid password, the resulting copy is not
            // re-encrypted by PDFBox's default save behavior.
            if (document.isEncrypted) document.setAllSecurityToBeRemoved(true)
            val form = document.documentCatalog.acroForm
                ?: throw BilanPdfException("The document has no form")
            val fdf = contentResolver.openInputStream(formData)?.use { input ->
                when (format) {
                    PdfFormDataFormat.FDF -> FDFDocument.load(input)
                    PdfFormDataFormat.XFDF -> PdfFormDataCodec.loadXfdf(input)
                }
            } ?: throw BilanPdfException(
                "Cannot open $formData",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
            try {
                form.importFDF(fdf)
            } finally {
                try {
                    fdf.close()
                } catch (_: Exception) {
                }
            }
            try {
                form.refreshAppearances()
            } catch (_: Exception) {
                // The imported values stay valid even if an appearance cannot be built.
            }
            write(document, destination)
            form.fieldTree.count()
        }
    }

    /**
     * Extracts every embedded image of [source].
     *
     * [destination] is called once per image with its [PdfImageSlot]; returning
     * `null` skips it. Images are re-encoded as JPEG (or PNG when they carry
     * transparency) and written to the returned URI.
     *
     * @return the images that were written.
     */
    suspend fun extractImages(
        source: Uri,
        destination: (PdfImageSlot) -> Uri?
    ): List<PdfExtractedImage> = operation {
        load(source).use { document ->
            val extracted = mutableListOf<PdfExtractedImage>()
            var imageIndex = 0
            val seen: MutableSet<COSBase> =
                Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())

            fun extractFrom(resources: PDResources?, pageIndex: Int) {
                if (resources == null) return
                for (name in resources.xObjectNames.toList()) {
                    val xobject = try {
                        resources.getXObject(name)
                    } catch (_: Exception) {
                        null
                    } ?: continue
                    if (!seen.add(xobject.cosObject)) continue

                    when (xobject) {
                        is PDImageXObject -> {
                            val format = if (xobject.suffix == "jpg" || xobject.suffix == "jpeg") {
                                PdfImageFormat.JPEG
                            } else {
                                PdfImageFormat.PNG
                            }
                            val slot = PdfImageSlot(
                                pageIndex = pageIndex,
                                imageIndex = imageIndex++,
                                name = name.name,
                                width = xobject.width,
                                height = xobject.height,
                                format = format
                            )
                            val target = destination(slot) ?: continue
                            val bitmap = xobject.image
                                ?: throw BilanPdfException(
                                    "Cannot decode image ${slot.name} on page $pageIndex"
                                )

                            val hasAlpha = bitmap.hasAlpha()
                            try {
                                val compressionFormat = if (hasAlpha) {
                                    Bitmap.CompressFormat.PNG
                                } else {
                                    Bitmap.CompressFormat.JPEG
                                }
                                contentResolver.openOutputStream(target, "wt")?.use { output ->
                                    if (!bitmap.compress(compressionFormat, JPEG_QUALITY, output)) {
                                        throw BilanPdfException(
                                            "Cannot encode image ${slot.name} to $target"
                                        )
                                    }
                                } ?: throw BilanPdfException("Cannot open output $target")
                            } finally {
                                bitmap.recycle()
                            }

                            extracted += PdfExtractedImage(
                                slot = slot.copy(
                                    format = if (hasAlpha) PdfImageFormat.PNG else format
                                ),
                                destination = target
                            )
                        }
                        is PDFormXObject -> extractFrom(xobject.resources, pageIndex)
                    }
                }
            }

            for (pageIndex in 0 until document.numberOfPages) {
                extractFrom(document.pages[pageIndex].resources, pageIndex)
            }
            extracted
        }
    }

    /**
     * Writes a smaller copy of [source] by re-encoding embedded images.
     *
     * Images larger than [maxImageDimension] are downsampled while decoding, so
     * memory stays bounded, and they are stored as JPEG (PNG when transparent)
     * only when the result is smaller than the original stream. Text and vector
     * content is untouched.
     *
     * @return the number of images that were replaced.
     */
    suspend fun compressPdf(
        source: Uri,
        destination: Uri,
        maxImageDimension: Int = 1600,
        jpegQuality: Int = 75
    ): Int = operation {
        require(maxImageDimension >= 64) { "maxImageDimension must be at least 64" }
        require(jpegQuality in 1..100) { "jpegQuality must be in 1..100" }

        load(source).use { document ->
            val seen = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
            var replaced = 0
            for (pageIndex in 0 until document.numberOfPages) {
                replaced += compressResources(
                    document,
                    document.pages[pageIndex].resources,
                    seen,
                    maxImageDimension,
                    jpegQuality
                )
            }
            write(document, destination)
            replaced
        }
    }

    /**
     * Adds a fillable text field (widget) to one page of [source] and writes
     * the result to [destination]. An AcroForm is created when missing.
     */
    suspend fun addTextField(
        source: Uri,
        field: PdfTextWidget,
        destination: Uri
    ) = operation {
        require(field.name.isNotBlank()) { "field name must not be blank" }
        require(field.width > 0f && field.height > 0f) { "field size must be positive" }
        require(field.fontSize > 0f) { "fontSize must be positive" }

        load(source).use { document ->
            document.requirePage(field.pageIndex)
            val page = document.pages[field.pageIndex]

            val form = document.documentCatalog.acroForm
                ?: PDAcroForm(document).also { document.documentCatalog.acroForm = it }

            val textField = PDTextField(form).apply {
                partialName = field.name
                defaultAppearance = "/Helv ${field.fontSize} Tf 0 g"
            }
            form.fields.add(textField)

            val widget = PDAnnotationWidget().apply {
                this.page = page
                rectangle = PDRectangle(field.left, field.bottom, field.width, field.height)
            }
            textField.setWidgets(listOf(widget))
            page.annotations.add(widget)

            if (form.defaultResources == null) {
                form.defaultResources = PDResources().apply {
                    put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
                }
            }
            write(document, destination)
        }
    }

    /**
     * Adds a checkbox widget to one page of [source] and writes the result to
     * [destination].
     */
    suspend fun addCheckBox(
        source: Uri,
        widget: PdfCheckBoxWidget,
        destination: Uri
    ) = operation {
        require(widget.name.isNotBlank()) { "field name must not be blank" }
        require(widget.width > 0f && widget.height > 0f) { "field size must be positive" }

        load(source).use { document ->
            document.requirePage(widget.pageIndex)
            val page = document.pages[widget.pageIndex]
            val form = document.ensureAcroForm()

            val field = PDCheckBox(form).apply { partialName = widget.name }
            val annotation = PDAnnotationWidget().apply {
                this.page = page
                rectangle = PDRectangle(widget.left, widget.bottom, widget.width, widget.height)
                appearance = checkBoxAppearance(document, widget.width, widget.height)
            }
            field.setWidgets(listOf(annotation))
            page.annotations.add(annotation)
            form.fields.add(field)
            if (widget.checked) field.check()
            form.ensureDefaultResources()
            form.needAppearances = true

            write(document, destination)
        }
    }

    /**
     * Adds a choice (combo box or list) widget to one page of [source] and
     * writes the result to [destination].
     */
    suspend fun addChoiceField(
        source: Uri,
        widget: PdfChoiceWidget,
        destination: Uri
    ) = operation {
        require(widget.name.isNotBlank()) { "field name must not be blank" }
        require(widget.options.isNotEmpty()) { "options must not be empty" }
        require(widget.width > 0f && widget.height > 0f) { "field size must be positive" }
        require(widget.fontSize > 0f) { "fontSize must be positive" }

        load(source).use { document ->
            document.requirePage(widget.pageIndex)
            val page = document.pages[widget.pageIndex]
            val form = document.ensureAcroForm()

            val field: PDChoice = if (widget.multiSelect) PDListBox(form) else PDComboBox(form)
            form.ensureDefaultResources()
            field.apply {
                partialName = widget.name
                defaultAppearance = "/Helv ${widget.fontSize} Tf 0 g"
                setOptions(widget.options)
                setMultiSelect(widget.multiSelect)
            }
            if (widget.selected.isNotEmpty()) {
                if (widget.multiSelect) {
                    field.setValue(widget.selected)
                } else {
                    field.setValue(widget.selected.first())
                }
            }

            val annotation = PDAnnotationWidget().apply {
                this.page = page
                rectangle = PDRectangle(widget.left, widget.bottom, widget.width, widget.height)
            }
            field.setWidgets(listOf(annotation))
            page.annotations.add(annotation)
            form.fields.add(field)
            form.needAppearances = true

            write(document, destination)
        }
    }

    /**
     * Adds a radio group (one widget per option) to one page of [source] and
     * writes the result to [destination].
     */
    suspend fun addRadioGroup(
        source: Uri,
        widget: PdfRadioGroupWidget,
        destination: Uri
    ) = operation {
        require(widget.name.isNotBlank()) { "field name must not be blank" }
        require(widget.options.isNotEmpty()) { "options must not be empty" }
        require(widget.options.distinct().size == widget.options.size) {
            "options must be unique"
        }
        require(widget.width > 0f && widget.height > 0f) { "field size must be positive" }
        require(widget.spacing >= 0f) { "spacing must be >= 0" }

        load(source).use { document ->
            document.requirePage(widget.pageIndex)
            val page = document.pages[widget.pageIndex]
            val form = document.ensureAcroForm()

            val field = PDRadioButton(form)
            field.partialName = widget.name
            field.setRadioButton(true)
            field.exportValues = widget.options
            form.fields.add(field)

            val widgets = mutableListOf<PDAnnotationWidget>()
            widget.options.forEachIndexed { index, option ->
                val annotation = PDAnnotationWidget().apply {
                    this.page = page
                    rectangle = PDRectangle(
                        widget.left + index * (widget.width + widget.spacing),
                        widget.bottom,
                        widget.width,
                        widget.height
                    )
                    appearance = radioAppearance(document, widget.width, widget.height, option)
                }
                page.annotations.add(annotation)
                widgets.add(annotation)
            }
            field.setWidgets(widgets)

            form.ensureDefaultResources()
            form.needAppearances = true
            val selected = widget.selected
            if (selected != null && widget.options.contains(selected)) {
                field.setValue(selected)
            }

            write(document, destination)
        }
    }

    /**
     * Bakes every form field into the page content and removes the AcroForm
     * from a copy of [source].
     *
     * @return the number of top-level fields that were flattened.
     */
    suspend fun flattenForm(source: Uri, destination: Uri): Int = operation {
        load(source).use { document ->
            val form = document.documentCatalog.acroForm ?: return@use 0
            val count = form.fieldTree.toList().size
            try {
                form.refreshAppearances()
            } catch (_: Exception) {
                // Flattening still works with the appearances that exist.
            }
            form.flatten()
            document.documentCatalog.acroForm = null
            write(document, destination)
            count
        }
    }

    /**
     * Securely redacts [regionsByPage] (normalized 0..1 rectangles per page) and
     * writes the result to [destination]. The original file is not modified.
     *
     * Equivalent to the [RedactionMode] overload with [RedactionMode.SECURE];
     * see that overload for the available modes.
     */
    suspend fun redact(
        source: Uri,
        regionsByPage: Map<Int, List<RectF>>,
        destination: Uri,
        password: String? = null,
        dpi: Int = 200
    ) = redact(
        source,
        regionsByPage,
        destination,
        RedactionMode.SECURE,
        password,
        dpi
    )

    /**
     * Redacts [regionsByPage] (normalized 0..1 rectangles per page) and writes
     * the result to [destination]. The original file is not modified.
     *
     * With [RedactionMode.SECURE], each affected page is re-rendered at [dpi],
     * the regions are painted black, and the page content is replaced by that
     * image: the text and images under the regions (and the rest of the vector
     * content of the page) cannot be recovered from the output. Other pages keep
     * their text.
     *
     * With [RedactionMode.SURGICAL] (experimental), PDFium page objects and
     * annotations that intersect the regions are removed and black rectangles
     * are painted over them, while the rest of the page keeps its text and
     * vector content. [dpi] is ignored in this mode.
     *
     * Both modes also scrub document-level data from the output: the `/Info`
     * dictionary, XMP metadata reachable from the catalog (catalog, pages,
     * resources and nested objects), `/Thumb` page thumbnails, `/PieceInfo`,
     * `/LastModified`, `/AcroForm` and widget annotations,
     * embedded files, JavaScript, `/OpenAction` and additional actions
     * (`/AA`), outlines, structure tree and mark info. Remaining annotations on
     * unaffected pages keep their content, but their JavaScript actions and
     * `/AA` are stripped. This is a structural scrub, not a proof that no
     * hidden construct remains; use an external validator (Adobe/veraPDF) for
     * high-assurance workflows.
     *
     * Both modes write an unencrypted output when the source is encrypted;
     * re-protect it with [protectWithPassword] if needed.
     */
    suspend fun redact(
        source: Uri,
        regionsByPage: Map<Int, List<RectF>>,
        destination: Uri,
        mode: RedactionMode,
        password: String? = null,
        dpi: Int = 200
    ) = operation {
        require(regionsByPage.isNotEmpty()) { "regions must not be empty" }
        if (mode == RedactionMode.SURGICAL) {
            redactSurgical(source, regionsByPage, destination, password)
            return@operation
        }
        require(dpi in 72..600) { "dpi must be in 72..600" }

        load(source, password).use { document ->
            val renderer = PDFRenderer(document)
            // The redacted copy is written unencrypted; re-protect it if needed.
            if (document.isEncrypted) document.setAllSecurityToBeRemoved(true)

            for ((pageIndex, regions) in regionsByPage) {
                document.requirePage(pageIndex)
                if (regions.isEmpty()) continue

                val page = document.pages[pageIndex]
                val sourceCrop = page.cropBox
                val sourceRotation = page.rotation
                val swapRotatedAxes = sourceRotation == 90 || sourceRotation == 270
                // PDFRenderer returns the bitmap in displayed (rotated)
                // orientation. When /Rotate is baked out below, the page box
                // must use those same axes; otherwise a 90/270 page is drawn
                // stretched into the old unrotated CropBox.
                val targetWidth = if (swapRotatedAxes) sourceCrop.height else sourceCrop.width
                val targetHeight = if (swapRotatedAxes) sourceCrop.width else sourceCrop.height
                val targetX = if (swapRotatedAxes) 0f else sourceCrop.lowerLeftX
                val targetY = if (swapRotatedAxes) 0f else sourceCrop.lowerLeftY
                val bitmap = renderer.renderImage(pageIndex, dpi / 72f)
                try {
                    val canvas = Canvas(bitmap)
                    val paint = Paint().apply {
                        color = Color.BLACK
                        style = Paint.Style.FILL
                    }
                    for (region in regions) {
                        val left = region.left.coerceIn(0f, 1f) * bitmap.width
                        val top = region.top.coerceIn(0f, 1f) * bitmap.height
                        val right = region.right.coerceIn(0f, 1f) * bitmap.width
                        val bottom = region.bottom.coerceIn(0f, 1f) * bitmap.height
                        if (right > left && bottom > top) {
                            canvas.drawRect(left, top, right, bottom, paint)
                        }
                    }

                    val png = ByteArrayOutputStream().use { output ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                            throw BilanPdfException("Cannot encode the redacted page")
                        }
                        output.toByteArray()
                    }

                    // The rendered image already includes the page rotation.
                    // Bake that orientation into the page box before clearing
                    // /Rotate so the replacement image keeps its aspect ratio.
                    page.rotation = 0
                    if (swapRotatedAxes) {
                        val displayedBox = PDRectangle(targetWidth, targetHeight)
                        page.mediaBox = displayedBox
                        page.cropBox = PDRectangle(targetWidth, targetHeight)
                    }
                    try {
                        page.annotations.clear()
                    } catch (_: Exception) {
                        // Broken annotation lists must not block redaction.
                    }
                    page.resources = PDResources()

                    val image = PDImageXObject.createFromByteArray(document, png, "redacted")
                    PDPageContentStream(
                        document,
                        page,
                        PDPageContentStream.AppendMode.OVERWRITE,
                        true,
                        true
                    ).use { stream ->
                        stream.drawImage(
                            image,
                            targetX,
                            targetY,
                            targetWidth,
                            targetHeight
                        )
                    }
                } finally {
                    bitmap.recycle()
                }
            }

            sanitizeDocument(document)
            write(document, destination)
        }
    }

    private fun redactSurgical(
        source: Uri,
        regionsByPage: Map<Int, List<RectF>>,
        destination: Uri,
        password: String?
    ) {
        if (!NativeRedaction.isAvailable()) {
            throw BilanPdfException(
                "Surgical redaction requires the BilanPDF native library (Rust/PDFium)"
            )
        }
        // The native path works on in-memory bytes, but it must enforce the
        // same declared input/page limits as the PDFBox operations.
        val knownSize = knownSizeOf(source)
        if (knownSize != null && knownSize > limits.maxInputBytes) {
            throw ResourceLimitExceededException(
                "inputBytes",
                limits.maxInputBytes,
                knownSize
            )
        }
        val rawInput = contentResolver.openInputStream(source)
            ?: throw BilanPdfException(
                "Cannot open $source",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
        val input = BoundedInputStream(rawInput, limits.maxInputBytes, "inputBytes").use { bounded ->
            bounded.readBytes()
        }

        // Validate page indices and password with the same PDFBox path as the
        // other tools, so callers get the familiar errors.
        try {
            PDDocument.load(input, password).use { document ->
                if (document.numberOfPages > limits.maxPages) {
                    throw ResourceLimitExceededException(
                        "pages",
                        limits.maxPages.toLong(),
                        document.numberOfPages.toLong()
                    )
                }
                for (pageIndex in regionsByPage.keys) {
                    document.requirePage(pageIndex)
                }
            }
        } catch (e: ResourceLimitExceededException) {
            throw e
        } catch (e: PageIndexOutOfBoundsException) {
            throw e
        } catch (e: InvalidPasswordException) {
            throw DocumentPasswordException(
                "The document requires a password or the password is incorrect",
                e
            )
        } catch (e: Exception) {
            throw BilanPdfException("Failed to load PDF from $source", e)
        }

        val regionCount = regionsByPage.values.sumOf { it.size }
        val pageIndices = IntArray(regionCount)
        val bounds = FloatArray(regionCount * 4)
        var count = 0
        for ((pageIndex, regions) in regionsByPage) {
            for (region in regions) {
                val left = minOf(region.left, region.right).coerceIn(0f, 1f)
                val right = maxOf(region.left, region.right).coerceIn(0f, 1f)
                val top = minOf(region.top, region.bottom).coerceIn(0f, 1f)
                val bottom = maxOf(region.top, region.bottom).coerceIn(0f, 1f)
                if (right <= left || bottom <= top) continue
                pageIndices[count] = pageIndex
                bounds[count * 4] = left
                bounds[count * 4 + 1] = top
                bounds[count * 4 + 2] = right
                bounds[count * 4 + 3] = bottom
                count++
            }
        }

        val output = if (count == 0) {
            input
        } else {
            val result = NativeRedaction.redact(
                context = appContext,
                input = input,
                pageIndices = pageIndices.copyOf(count),
                bounds = bounds.copyOf(count * 4),
                password = password
            )
            if (result.isSuccess) {
                result.bytes!!
            } else {
                when (result.errorCode) {
                    NativeRedaction.ERROR_PASSWORD -> throw DocumentPasswordException(
                        "The document requires a password or the password is incorrect"
                    )
                    NativeRedaction.ERROR_PAGE_RANGE ->
                        throw BilanPdfException("Page index out of range")
                    NativeRedaction.ERROR_UNAVAILABLE -> throw BilanPdfException(
                        "PDFium native redaction is unavailable"
                    )
                    NativeRedaction.ERROR_OPEN -> throw BilanPdfException(
                        "Surgical redaction could not open the document in PDFium"
                    )
                    NativeRedaction.ERROR_FAILED -> throw BilanPdfException(
                        "Surgical redaction could not modify the page content"
                    )
                    else -> throw BilanPdfException(
                        "Surgical redaction failed (native error ${result.errorCode})"
                    )
                }
            }
        }

        // PDFium only edits page content; both modes scrub document-level
        // sensitive data through the same PDFBox pass.
        val sanitized = sanitizePdfBytes(output, password)
        if (sanitized.size > limits.maxOutputBytes) {
            throw ResourceLimitExceededException(
                "outputBytes",
                limits.maxOutputBytes,
                sanitized.size.toLong()
            )
        }
        val outputStream = contentResolver.openOutputStream(destination, "wt")
            ?: throw BilanPdfException(
                "Cannot open output $destination",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
        outputStream.use { raw ->
            BoundedOutputStream(raw, limits.maxOutputBytes, "outputBytes").use { bounded ->
                bounded.write(sanitized)
            }
        }
    }

    /**
     * Loads a redacted PDF and scrubs document-level data, returning
     * unencrypted bytes when the input was encrypted.
     */
    private fun sanitizePdfBytes(input: ByteArray, password: String?): ByteArray {
        val document = try {
            ByteArrayInputStream(input).use {
                PDDocument.load(it, password, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
            }
        } catch (e: InvalidPasswordException) {
            throw DocumentPasswordException(
                "The document requires a password or the password is incorrect",
                e
            )
        } catch (e: Exception) {
            throw BilanPdfException("Failed to load the redacted PDF", e)
        }
        return document.use { doc ->
            if (doc.isEncrypted) doc.setAllSecurityToBeRemoved(true)
            sanitizeDocument(doc)
            ByteArrayOutputStream().use { output ->
                doc.save(output)
                output.toByteArray()
            }
        }
    }

    /**
     * Removes document-level sensitive data from [document] in place: `/Info`
     * entries, XMP metadata reachable from the catalog (catalog, pages,
     * resources, form XObjects, annotations...), embedded page thumbnails
     * (`/Thumb`), application private data (`/PieceInfo`), `/LastModified`,
     * `/AcroForm` and widget or file-attachment annotations, embedded files
     * (name tree and `/AF`), JavaScript (name tree, actions and additional
     * actions), `/OpenAction`, `/AA`, `/Outlines`, `/StructTreeRoot` and
     * `/MarkInfo`.
     *
     * This is a best-effort structural scrub of reachable objects, not a
     * guarantee against every hidden construct; pair it with an external
     * validator for high-assurance workflows.
     */
    private fun sanitizeDocument(document: PDDocument) {
        val catalog = document.documentCatalog.cosObject

        // Document info dictionary (/Title, /Author, /Subject, /Keywords,
        // /Creator, /Producer, custom keys and dates).
        val info = document.documentInformation.cosObject
        for (key in info.keySet().toList()) {
            info.removeItem(key)
        }

        // XMP metadata streams anywhere reachable from the catalog.
        val visited: MutableSet<COSBase> = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
        removeMetadataRecursively(catalog, visited)

        // Interactive form values and their widget appearances.
        catalog.removeItem(COSName.ACRO_FORM)

        // Embedded files, JavaScript name tree and associated files.
        catalog.removeItem(COSName.EMBEDDED_FILES)
        catalog.removeItem(COSName.getPDFName("AF"))
        catalog.removeItem(COSName.COLLECTION)
        val names = catalog.getCOSDictionary(COSName.NAMES)
        if (names != null) {
            names.removeItem(COSName.EMBEDDED_FILES)
            names.removeItem(COSName.JAVA_SCRIPT)
            if (names.size() == 0) catalog.removeItem(COSName.NAMES)
        }

        // Automatic actions, outlines and tagged-PDF structures.
        catalog.removeItem(COSName.OPEN_ACTION)
        catalog.removeItem(COSName.AA)
        catalog.removeItem(COSName.OUTLINES)
        catalog.removeItem(COSName.STRUCT_TREE_ROOT)
        catalog.removeItem(COSName.MARK_INFO)

        // Page-level metadata, additional actions, associated files and
        // annotations that carry forms, files or scripts.
        val subtypeKey = COSName.getPDFName("Subtype")
        val widgetSubtype = COSName.getPDFName("Widget")
        val fileAttachmentSubtype = COSName.getPDFName("FileAttachment")
        val annotsKey = COSName.getPDFName("Annots")
        val afKey = COSName.getPDFName("AF")
        for (page in document.pages) {
            val pageDict = page.cosObject
            pageDict.removeItem(COSName.METADATA)
            pageDict.removeItem(COSName.AA)
            pageDict.removeItem(afKey)
            try {
                val annotations = page.annotations
                val kept = ArrayList<PDAnnotation>(annotations.size)
                for (annotation in annotations) {
                    val dict = annotation.cosObject
                    val subtype = dict.getCOSName(subtypeKey)
                    if (subtype == widgetSubtype || subtype == fileAttachmentSubtype) {
                        continue
                    }
                    dict.removeItem(COSName.AA)
                    dict.removeItem(COSName.METADATA)
                    stripJavaScriptAction(dict)
                    kept.add(annotation)
                }
                if (kept.size != annotations.size) {
                    if (kept.isEmpty()) pageDict.removeItem(annotsKey)
                    else page.setAnnotations(kept)
                }
            } catch (_: Exception) {
                // A malformed annotation list must not leave widgets or file
                // attachments behind; drop the whole array in that case.
                pageDict.removeItem(annotsKey)
            }
        }
    }

    /**
     * Deletes `/Metadata`, embedded page thumbnails (`/Thumb`), `/PieceInfo`
     * and `/LastModified` from every dictionary reachable from [node].
     */
    private fun removeMetadataRecursively(node: COSBase?, visited: MutableSet<COSBase>) {
        if (node == null || !visited.add(node)) return
        when (node) {
            is COSObject -> removeMetadataRecursively(node.getObject(), visited)
            is COSDictionary -> {
                node.removeItem(COSName.METADATA)
                node.removeItem(COSName.THUMB)
                node.removeItem(COSName.PIECE_INFO)
                node.removeItem(COSName.LAST_MODIFIED)
                for (key in node.keySet().toList()) {
                    removeMetadataRecursively(node.getDictionaryObject(key), visited)
                }
            }
            is COSArray -> {
                for (i in 0 until node.size()) {
                    removeMetadataRecursively(node.get(i), visited)
                }
            }
        }
    }

    /** Removes a direct `/A` JavaScript action from an annotation or action holder. */
    private fun stripJavaScriptAction(dict: COSDictionary) {
        val action = dict.getCOSDictionary(COSName.getPDFName("A"))
        if (action != null &&
            action.getCOSName(COSName.getPDFName("S")) == COSName.JAVA_SCRIPT
        ) {
            dict.removeItem(COSName.getPDFName("A"))
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun PDDocument.ensureAcroForm(): PDAcroForm =
        documentCatalog.acroForm ?: PDAcroForm(this).also { documentCatalog.acroForm = it }

    /**
     * Normal appearance for one radio widget: an empty off state and a filled
     * circle for [onValue].
     */
    private fun radioAppearance(
        document: PDDocument,
        width: Float,
        height: Float,
        onValue: String
    ): PDAppearanceDictionary {
        val off = PDAppearanceStream(document).apply {
            bBox = PDRectangle(width, height)
            resources = PDResources()
        }
        val on = PDAppearanceStream(document).apply {
            bBox = PDRectangle(width, height)
            resources = PDResources()
        }
        PDPageContentStream(document, on).use { stream ->
            val centerX = width / 2f
            val centerY = height / 2f
            val radius = minOf(width, height) * 0.3f
            val k = radius * 0.5523f

            stream.setNonStrokingColor(0.1f, 0.1f, 0.1f)
            stream.moveTo(centerX + radius, centerY)
            stream.curveTo(centerX + radius, centerY + k, centerX + k, centerY + radius, centerX, centerY + radius)
            stream.curveTo(centerX - k, centerY + radius, centerX - radius, centerY + k, centerX - radius, centerY)
            stream.curveTo(centerX - radius, centerY - k, centerX - k, centerY - radius, centerX, centerY - radius)
            stream.curveTo(centerX + k, centerY - radius, centerX + radius, centerY - k, centerX + radius, centerY)
            stream.fill()
        }

        val normal = COSDictionary().apply {
            setItem(COSName.OFF, off.cosObject)
            setItem(COSName.getPDFName(onValue), on.cosObject)
        }
        return PDAppearanceDictionary().apply {
            normalAppearance = PDAppearanceEntry(normal)
        }
    }

    /** Minimal on/off appearances so checkbox widgets are visible and checkable. */
    private fun checkBoxAppearance(
        document: PDDocument,
        width: Float,
        height: Float
    ): PDAppearanceDictionary {
        val on = PDAppearanceStream(document).apply {
            bBox = PDRectangle(width, height)
            resources = PDResources()
        }
        PDPageContentStream(document, on).use { stream ->
            stream.setNonStrokingColor(0.1f, 0.1f, 0.1f)
            stream.addRect(2f, 2f, (width - 4f).coerceAtLeast(1f), (height - 4f).coerceAtLeast(1f))
            stream.fill()
        }
        val off = PDAppearanceStream(document).apply {
            bBox = PDRectangle(width, height)
            resources = PDResources()
        }
        val normal = COSDictionary().apply {
            setItem(COSName.getPDFName("Yes"), on.cosObject)
            setItem(COSName.OFF, off.cosObject)
        }
        return PDAppearanceDictionary().apply {
            normalAppearance = PDAppearanceEntry(normal)
        }
    }

    private fun PDAcroForm.ensureDefaultResources() {
        if (defaultResources == null) {
            defaultResources = PDResources().apply {
                put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
            }
        }
    }

    private fun compressResources(
        document: PDDocument,
        resources: com.tom_roush.pdfbox.pdmodel.PDResources?,
        seen: MutableSet<COSBase>,
        maxImageDimension: Int,
        jpegQuality: Int
    ): Int {
        if (resources == null) return 0
        var replaced = 0

        for (name in resources.xObjectNames.toList()) {
            val xobject = try {
                resources.getXObject(name)
            } catch (_: Exception) {
                null
            } ?: continue

            when (xobject) {
                is PDImageXObject -> {
                    if (!seen.add(xobject.cosObject)) continue
                    if (recompressImage(document, resources, name, xobject, maxImageDimension, jpegQuality)) {
                        replaced++
                    }
                }
                is PDFormXObject -> {
                    if (!seen.add(xobject.cosObject)) continue
                    replaced += compressResources(
                        document,
                        xobject.resources,
                        seen,
                        maxImageDimension,
                        jpegQuality
                    )
                }
            }
        }
        return replaced
    }

    private fun recompressImage(
        document: PDDocument,
        resources: com.tom_roush.pdfbox.pdmodel.PDResources,
        name: COSName,
        image: PDImageXObject,
        maxImageDimension: Int,
        jpegQuality: Int
    ): Boolean {
        val longestSide = maxOf(image.width, image.height)
        if (longestSide <= 0) return false
        var subsampling = 1
        while (longestSide / subsampling > maxImageDimension) {
            subsampling *= 2
        }

        val bitmap = try {
            image.getImage(null, subsampling)
        } catch (_: Exception) {
            null
        } ?: return false

        val originalLength = try {
            image.stream.cosObject.getInt(COSName.LENGTH, 0)
        } catch (_: Exception) {
            0
        }

        return try {
            val format = if (bitmap.hasAlpha()) {
                Bitmap.CompressFormat.PNG
            } else {
                Bitmap.CompressFormat.JPEG
            }
            val bytes = ByteArrayOutputStream().use { output ->
                if (!bitmap.compress(format, jpegQuality, output)) return@use null
                output.toByteArray()
            } ?: return false

            if (originalLength in 1 until bytes.size) return false

            resources.put(name, PDImageXObject.createFromByteArray(document, bytes, name.name))
            true
        } catch (_: Exception) {
            false
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun <T> operation(block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (e: Exception) {
            throw BilanPdfException(
                "PDF operation failed",
                e,
                BilanPdfErrorCode.OPERATION_FAILED
            )
        }
    }

    /**
     * Decodes an image with subsampling so a huge photo cannot exhaust the
     * heap before it is embedded.
     */
    private fun decodeImage(uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri).use { input ->
            if (input == null) throw BilanPdfException("Cannot open image: $uri")
            BitmapFactory.decodeStream(input, null, bounds)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw BilanPdfException("Cannot decode image: $uri")
        }

        var sample = 1
        while (bounds.outWidth / sample > MAX_IMAGE_DIMENSION ||
            bounds.outHeight / sample > MAX_IMAGE_DIMENSION
        ) {
            sample *= 2
        }

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return contentResolver.openInputStream(uri).use { input ->
            if (input == null) null else BitmapFactory.decodeStream(input, null, options)
        } ?: throw BilanPdfException("Cannot decode image: $uri")
    }

    private fun attachmentEntries(
        document: PDDocument
    ): Map<String, PDComplexFileSpecification> {
        val names = document.documentCatalog.names ?: return emptyMap()
        val embeddedFiles = names.embeddedFiles ?: return emptyMap()
        return embeddedFiles.names ?: emptyMap()
    }

    internal fun loadWatermarkFont(document: PDDocument): PDType0Font {
        val stream = try {
            appContext.assets.open(WATERMARK_FONT_ASSET)
        } catch (e: Exception) {
            throw BilanPdfException(
                "Bundled watermark font $WATERMARK_FONT_ASSET is missing from the app assets",
                e
            )
        }
        return try {
            stream.use { PDType0Font.load(document, it, true) }
        } catch (e: Exception) {
            throw BilanPdfException("Cannot load the embedded watermark font", e)
        }
    }

    private fun pageText(document: PDDocument, pageIndex: Int): String {
        document.requirePage(pageIndex)
        return PDFTextStripper().apply {
            startPage = pageIndex + 1
            endPage = pageIndex + 1
        }.getText(document).trim()
    }

    private fun textSimilarity(left: String, right: String): Double {
        if (left == right) return 1.0
        if (left.isEmpty() && right.isEmpty()) return 1.0
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val shorter = left.length.coerceAtMost(right.length)
        val longer = left.length.coerceAtLeast(right.length)
        if (longer == 0) return 1.0
        val prefix = (0 until shorter).takeWhile { index -> left[index] == right[index] }.count()
        val suffix = (1..shorter).takeWhile { offset ->
            left[left.length - offset] == right[right.length - offset]
        }.count()
        val matched = minOf(prefix + suffix, longer)
        return matched.toDouble() / longer.toDouble()
    }

    private fun bitmapToPng(bitmap: Bitmap): ByteArray {
        ByteArrayOutputStream().use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                throw BilanPdfException("Cannot encode N-up bitmap")
            }
            return output.toByteArray()
        }
    }

    private fun load(uri: Uri, password: String? = null): PDDocument {
        val knownSize = knownSizeOf(uri)
        if (knownSize != null && knownSize > limits.maxInputBytes) {
            throw ResourceLimitExceededException(
                "inputBytes",
                limits.maxInputBytes,
                knownSize
            )
        }
        val raw = contentResolver.openInputStream(uri)
            ?: throw BilanPdfException(
                "Cannot open $uri",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
        val input = BoundedInputStream(raw, limits.maxInputBytes, "inputBytes")
        val document = try {
            input.use {
                PDDocument.load(it, password, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
            }
        } catch (e: InvalidPasswordException) {
            throw DocumentPasswordException(
                "The document requires a password or the password is incorrect",
                e
            )
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: Exception) {
            if (input.limitExceeded) {
                throw ResourceLimitExceededException(
                    "inputBytes",
                    limits.maxInputBytes,
                    input.bytesRead
                )
            }
            throw BilanPdfException(
                "Failed to load PDF from $uri",
                e,
                BilanPdfErrorCode.IO_ERROR
            )
        }
        if (document.numberOfPages > limits.maxPages) {
            val pages = document.numberOfPages
            document.close()
            throw ResourceLimitExceededException(
                "pages",
                limits.maxPages.toLong(),
                pages.toLong()
            )
        }
        return document
    }

    /**
     * Loads through a parser that stays available after [PDFParser.parse] so
     * [inspect] can materialize every object present in the cross-reference
     * table, including objects unreachable from the document root (unused
     * objects). The source is still streamed through the configured input
     * limit into PDFBox's scratch storage.
     */
    private fun loadForInspection(
        uri: Uri,
        password: String?
    ): InspectionLoadResult {
        val knownSize = knownSizeOf(uri)
        if (knownSize != null && knownSize > limits.maxInputBytes) {
            throw ResourceLimitExceededException(
                "inputBytes",
                limits.maxInputBytes,
                knownSize
            )
        }
        val raw = contentResolver.openInputStream(uri)
            ?: throw BilanPdfException(
                "Cannot open $uri",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
        val input = BoundedInputStream(raw, limits.maxInputBytes, "inputBytes")
        val scratchFile = try {
            ScratchFile(MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
        } catch (e: Exception) {
            runCatching { input.close() }
            throw BilanPdfException(
                "Failed to create scratch storage",
                e,
                BilanPdfErrorCode.IO_ERROR
            )
        }
        var document: PDDocument? = null
        try {
            val source = input.use { scratchFile.createBuffer(it) }
            val parser = InspectionPdfParser(source, password, null, null, scratchFile)
            parser.parse()
            document = parser.getPDDocument()
            if (document.numberOfPages > limits.maxPages) {
                throw ResourceLimitExceededException(
                    "pages",
                    limits.maxPages.toLong(),
                    document.numberOfPages.toLong()
                )
            }
            val failures = LinkedHashMap<COSObjectKey, String>()
            val xrefKeys = try {
                document.document.xrefTable?.keys?.toList() ?: emptyList()
            } catch (_: Throwable) {
                emptyList()
            }
            for (key in xrefKeys) {
                try {
                    val parsed = parser.materializeObject(key.number, key.generation)
                    if (parsed == null) {
                        failures[key] = "Parser returned no object"
                    }
                } catch (t: Throwable) {
                    failures[key] =
                        t.message ?: t.javaClass.simpleName
                }
            }
            return InspectionLoadResult(document, failures)
        } catch (e: InvalidPasswordException) {
            runCatching { document?.close() }
            runCatching { scratchFile.close() }
            throw DocumentPasswordException(
                "The document requires a password or the password is incorrect",
                e
            )
        } catch (e: BilanPdfException) {
            runCatching { document?.close() }
            runCatching { scratchFile.close() }
            throw e
        } catch (e: Exception) {
            runCatching { document?.close() }
            runCatching { scratchFile.close() }
            if (input.limitExceeded) {
                throw ResourceLimitExceededException(
                    "inputBytes",
                    limits.maxInputBytes,
                    input.bytesRead
                )
            }
            throw BilanPdfException(
                "Failed to load PDF from $uri",
                e,
                BilanPdfErrorCode.IO_ERROR
            )
        }
    }

    private fun knownSizeOf(uri: Uri): Long? = try {
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> uri.path?.let(::File)?.length()
            ContentResolver.SCHEME_CONTENT -> contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    private fun write(document: PDDocument, destination: Uri) {
        if (document.numberOfPages > limits.maxPages) {
            throw ResourceLimitExceededException(
                "pages",
                limits.maxPages.toLong(),
                document.numberOfPages.toLong()
            )
        }
        val output = contentResolver.openOutputStream(destination, "wt")
            ?: throw BilanPdfException(
                "Cannot open output $destination",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
        BoundedOutputStream(output, limits.maxOutputBytes, "outputBytes").use {
            document.save(it)
        }
    }

    /**
     * Saves the working document into a private cache file, enforcing the
     * input page limit and the configured output byte limit before the
     * destination is opened.
     */
    internal fun saveToTempFile(document: PDDocument): File {
        if (document.numberOfPages > limits.maxPages) {
            throw ResourceLimitExceededException(
                "pages",
                limits.maxPages.toLong(),
                document.numberOfPages.toLong()
            )
        }
        val temp = File.createTempFile("bilanpdf-edit-", ".pdf", appContext.cacheDir)
        try {
            FileOutputStream(temp).use { output ->
                BoundedOutputStream(output, limits.maxOutputBytes, "outputBytes").use {
                    document.save(it)
                }
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
        return temp
    }

    /** Copies a saved temporary file to a destination URI with the output limit enforced. */
    internal fun copyFileToUri(file: File, destination: Uri) {
        val output = contentResolver.openOutputStream(destination, "wt")
            ?: throw BilanPdfException(
                "Cannot open output $destination",
                null,
                BilanPdfErrorCode.IO_ERROR
            )
        try {
            FileInputStream(file).use { input ->
                BoundedOutputStream(output, limits.maxOutputBytes, "outputBytes").use { out ->
                    input.copyTo(out)
                }
            }
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: Exception) {
            throw BilanPdfException(
                "Failed to write output $destination",
                e,
                BilanPdfErrorCode.IO_ERROR
            )
        }
    }

    private fun PDDocument.requirePage(index: Int) {
        if (index < 0 || index >= numberOfPages) {
            throw PageIndexOutOfBoundsException(index, numberOfPages)
        }
    }

    private companion object {
        /** PDFBox spills to a temp file beyond this, instead of holding the whole PDF in memory. */
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
        const val MAX_IMAGE_DIMENSION = 2048
        const val JPEG_QUALITY = 90
        const val WATERMARK_FONT_ASSET = "fonts/Amiri-Regular.ttf"
        const val SRGB_ICC_ASSET = "color/sRGB-IEC61966-2.1.icc"
        private const val STANDARD14_FONT_DIR = "fonts/liberation"
        private const val ANNOTATION_FLAG_PRINT = 4
        private const val FONT_FLAG_ITALIC = 1 shl 6
        private const val FONT_FLAG_FORCE_BOLD = 1 shl 18
        private const val MAX_CMYK_IMAGE_PIXELS = 16_000_000L
        private val APPEARANCE_ENTRY_NAMES = listOf(
            COSName.getPDFName("N"),
            COSName.getPDFName("R"),
            COSName.getPDFName("D")
        )
    }
}

/** Counts bytes read from a stream and fails with RESOURCE_LIMIT above [limit]. */
private class InspectionPdfParser(
    source: RandomAccessRead,
    password: String?,
    keyStore: InputStream?,
    alias: String?,
    scratchFile: ScratchFile
) : PDFParser(source, password, keyStore, alias, scratchFile) {

    fun materializeObject(objectNumber: Long, generationNumber: Int): COSBase? =
        parseObjectDynamically(objectNumber, generationNumber, false)
}

private class BoundedInputStream(
    input: InputStream,
    private val limit: Long,
    private val limitName: String
) : FilterInputStream(input) {

    var bytesRead: Long = 0L
        private set
    var limitExceeded: Boolean = false
        private set

    override fun markSupported(): Boolean = false

    override fun read(): Int {
        val value = super.read()
        if (value < 0) return value
        count(1)
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val read = super.read(b, off, len)
        if (read > 0) count(read.toLong())
        return read
    }

    override fun skip(n: Long): Long {
        val skipped = super.skip(n)
        if (skipped > 0) count(skipped)
        return skipped
    }

    private fun count(amount: Long) {
        val next = bytesRead + amount
        if (next > limit) {
            limitExceeded = true
            bytesRead = next
            throw ResourceLimitExceededException(limitName, limit, next)
        }
        bytesRead = next
    }
}

/** Counts bytes written to a stream and fails with RESOURCE_LIMIT above [limit]. */
private class BoundedOutputStream(
    output: OutputStream,
    private val limit: Long,
    private val limitName: String
) : FilterOutputStream(output) {

    private var bytesWritten: Long = 0L

    override fun write(b: Int) {
        checkLimit(1L)
        super.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        checkLimit(len.toLong())
        super.write(b, off, len)
    }

    private fun checkLimit(amount: Long) {
        val next = bytesWritten + amount
        if (next > limit) {
            throw ResourceLimitExceededException(limitName, limit, next)
        }
        bytesWritten = next
    }
}

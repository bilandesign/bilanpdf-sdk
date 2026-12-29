package com.bilandesign.bilanpdf.tools

import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.util.Collections
import java.util.IdentityHashMap

/** Severity of a preflight finding. */
enum class PdfPreflightSeverity {
    INFO,
    WARNING,
    ERROR
}

/** One structural preflight finding. */
data class PdfPreflightFinding @JvmOverloads constructor(
    val code: String,
    val severity: PdfPreflightSeverity,
    val message: String,
    val pageIndex: Int? = null
)

/** One font resource used by a document. */
data class PdfPreflightFont @JvmOverloads constructor(
    val name: String,
    val subtype: String? = null,
    val embedded: Boolean = false,
    val pageIndices: List<Int> = emptyList()
)

/**
 * Structural preflight report produced by [PdfTools.preflight].
 *
 * This inspects the PDF object graph (fonts, images, XMP/PDF-A identification,
 * active content, transparency and page boxes). It is **not** an ISO PDF/A or
 * PDF/UA conformance decision; use veraPDF or an equivalent validator for that.
 */
data class PdfPreflightReport @JvmOverloads constructor(
    val pageCount: Int,
    val encrypted: Boolean,
    val hasXmpMetadata: Boolean = false,
    val pdfAIdentification: String? = null,
    val fonts: List<PdfPreflightFont> = emptyList(),
    val imageCount: Int = 0,
    val findings: List<PdfPreflightFinding> = emptyList()
) {
    val hasErrors: Boolean get() = findings.any { it.severity == PdfPreflightSeverity.ERROR }
    val hasWarnings: Boolean get() = findings.any { it.severity == PdfPreflightSeverity.WARNING }
}

internal object PdfPreflightAnalyzer {

    private val CA_KEY = COSName.getPDFName("ca")
    private val CA_UPPER_KEY = COSName.getPDFName("CA")
    private val BM_KEY = COSName.getPDFName("BM")
    private val PDF_A_PART = Regex("""pdfaid:part[^>]*>\s*(\d+)""")
    private val PDF_A_CONFORMANCE = Regex("""pdfaid:conformance[^>]*>\s*([A-Za-z])""")

    private data class FontUsage(
        val name: String,
        val subtype: String?,
        val embedded: Boolean,
        val pages: MutableSet<Int> = linkedSetOf()
    )

    fun analyze(document: PDDocument): PdfPreflightReport {
        val findings = ArrayList<PdfPreflightFinding>()
        val pageCount = document.numberOfPages

        val xmp = (document.documentCatalog.cosObject
            .getDictionaryObject(COSName.METADATA) as? COSStream)?.let { stream ->
            runCatching {
                stream.createInputStream().use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()
        }
        val hasXmp = !xmp.isNullOrBlank()
        val pdfAIdentification = xmp?.let { text ->
            val part = PDF_A_PART.find(text)?.groupValues?.getOrNull(1)
            val conformance = PDF_A_CONFORMANCE.find(text)?.groupValues?.getOrNull(1)
            if (part != null) "PDF/A-$part${conformance?.uppercase() ?: ""}" else null
        }

        if (!hasXmp) {
            findings += PdfPreflightFinding(
                code = "MISSING_XMP_METADATA",
                severity = PdfPreflightSeverity.WARNING,
                message = "The document has no XMP metadata stream"
            )
        }
        if (document.isEncrypted) {
            findings += PdfPreflightFinding(
                code = "ENCRYPTED",
                severity = PdfPreflightSeverity.WARNING,
                message = "The document is encrypted"
            )
        }

        val catalog = document.documentCatalog
        if (catalog.cosObject.getDictionaryObject(COSName.OPEN_ACTION) != null) {
            findings += PdfPreflightFinding(
                code = "ACTIVE_CONTENT_OPEN_ACTION",
                severity = PdfPreflightSeverity.WARNING,
                message = "The catalog has an /OpenAction entry"
            )
        }
        if (catalog.cosObject.getDictionaryObject(COSName.AA) != null) {
            findings += PdfPreflightFinding(
                code = "ACTIVE_CONTENT_AA",
                severity = PdfPreflightSeverity.WARNING,
                message = "The catalog has additional actions (/AA)"
            )
        }
        val names = catalog.cosObject.getDictionaryObject(COSName.NAMES) as? COSDictionary
        if (names?.getDictionaryObject(COSName.JAVA_SCRIPT) != null) {
            findings += PdfPreflightFinding(
                code = "JAVASCRIPT_NAME_TREE",
                severity = PdfPreflightSeverity.WARNING,
                message = "The document has a JavaScript name tree"
            )
        }
        if (catalog.cosObject.getDictionaryObject(COSName.ACRO_FORM) != null) {
            findings += PdfPreflightFinding(
                code = "ACROFORM_PRESENT",
                severity = PdfPreflightSeverity.INFO,
                message = "The document has an AcroForm"
            )
        }
        if (catalog.cosObject.getDictionaryObject(COSName.EMBEDDED_FILES) != null ||
            catalog.cosObject.getDictionaryObject(COSName.getPDFName("AF")) != null ||
            catalog.cosObject.getDictionaryObject(COSName.COLLECTION) != null
        ) {
            findings += PdfPreflightFinding(
                code = "EMBEDDED_FILES",
                severity = PdfPreflightSeverity.INFO,
                message = "The document contains embedded files or associated files"
            )
        }

        val fonts = LinkedHashMap<String, FontUsage>()
        val seenImages: MutableSet<COSBase> =
            Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
        val seenForms: MutableSet<COSBase> =
            Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())

        fun walkResources(resources: PDResources?, pageIndex: Int) {
            if (resources == null) return

            for (fontName in resources.fontNames.toList()) {
                val font: PDFont = try {
                    resources.getFont(fontName)
                } catch (_: Exception) {
                    null
                } ?: continue
                val name = try {
                    font.name
                } catch (_: Exception) {
                    fontName.name
                }
                val subtype = font.cosObject.getNameAsString(COSName.SUBTYPE)
                val embedded = try {
                    font.isEmbedded
                } catch (_: Exception) {
                    false
                }
                val key = "$name|$subtype|$embedded"
                fonts.getOrPut(key) {
                    FontUsage(name, subtype, embedded)
                }.pages.add(pageIndex)
            }

            for (name in resources.xObjectNames.toList()) {
                val xobject = try {
                    resources.getXObject(name)
                } catch (_: Exception) {
                    null
                } ?: continue
                when (xobject) {
                    is PDImageXObject -> seenImages.add(xobject.cosObject)
                    is PDFormXObject -> {
                        if (seenForms.add(xobject.cosObject)) {
                            walkResources(xobject.resources, pageIndex)
                        }
                    }
                }
            }

            var hasTransparency = false
            for (name in resources.extGStateNames.toList()) {
                val gstate = try {
                    resources.getExtGState(name)?.cosObject
                } catch (_: Exception) {
                    null
                } ?: continue
                val ca = gstate.getFloat(CA_KEY, 1f)
                val caUpper = gstate.getFloat(CA_UPPER_KEY, 1f)
                val blendMode = gstate.getNameAsString(BM_KEY)
                if (ca < 0.999f || caUpper < 0.999f ||
                    (blendMode != null &&
                        blendMode !in setOf(
                            "Normal",
                            "Compatible",
                            "Saturation",
                            "Perceptual",
                            "Luminosity"
                        ))
                ) {
                    hasTransparency = true
                }
            }
            if (hasTransparency) {
                findings += PdfPreflightFinding(
                    code = "TRANSPARENCY",
                    severity = PdfPreflightSeverity.WARNING,
                    message = "The page uses transparency or a non-standard blend mode",
                    pageIndex = pageIndex
                )
            }
        }

        for (pageIndex in 0 until pageCount) {
            val page = document.pages[pageIndex]
            val box = page.cropBox ?: page.mediaBox
            if (box == null || box.width <= 0f || box.height <= 0f) {
                findings += PdfPreflightFinding(
                    code = "INVALID_PAGE_BOX",
                    severity = PdfPreflightSeverity.ERROR,
                    message = "The page has an invalid MediaBox/CropBox",
                    pageIndex = pageIndex
                )
            }
            if (page.rotation % 90 != 0) {
                findings += PdfPreflightFinding(
                    code = "INVALID_PAGE_ROTATION",
                    severity = PdfPreflightSeverity.ERROR,
                    message = "Page rotation is not a multiple of 90 degrees",
                    pageIndex = pageIndex
                )
            }
            if (page.cosObject.getDictionaryObject(COSName.AA) != null) {
                findings += PdfPreflightFinding(
                    code = "PAGE_ADDITIONAL_ACTIONS",
                    severity = PdfPreflightSeverity.WARNING,
                    message = "The page has additional actions (/AA)",
                    pageIndex = pageIndex
                )
            }
            walkResources(page.resources, pageIndex)
        }

        val fontList = fonts.values.map { usage ->
            PdfPreflightFont(
                name = usage.name,
                subtype = usage.subtype,
                embedded = usage.embedded,
                pageIndices = usage.pages.toList()
            )
        }
        for (font in fontList) {
            if (!font.embedded) {
                findings += PdfPreflightFinding(
                    code = "FONT_NOT_EMBEDDED",
                    severity = PdfPreflightSeverity.WARNING,
                    message = "Font '${font.name}' is not embedded " +
                        "(pages: ${font.pageIndices.joinToString()})"
                )
            }
        }

        return PdfPreflightReport(
            pageCount = pageCount,
            encrypted = document.isEncrypted,
            hasXmpMetadata = hasXmp,
            pdfAIdentification = pdfAIdentification,
            fonts = fontList,
            imageCount = seenImages.size,
            findings = findings
        )
    }
}

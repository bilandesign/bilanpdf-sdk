package com.bilandesign.bilanpdf.tools

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification
import java.util.Collections
import java.util.IdentityHashMap

/** Page box in PDF points (origin bottom-left as stored in the PDF). */
data class PdfPageBox(
    val left: Float,
    val bottom: Float,
    val right: Float,
    val top: Float
) {
    val width: Float get() = right - left
    val height: Float get() = top - bottom
}

/** Page geometry and rotation as stored in the document. */
data class PdfPageInspection @JvmOverloads constructor(
    val pageIndex: Int,
    val mediaBox: PdfPageBox,
    val cropBox: PdfPageBox,
    val trimBox: PdfPageBox? = null,
    val bleedBox: PdfPageBox? = null,
    val rotation: Int = 0
)

/** One link annotation found on a page. */
data class PdfInspectedLink @JvmOverloads constructor(
    val pageIndex: Int,
    val uri: String? = null,
    val actionType: String? = null,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f
)

/** Document information dictionary entries. */
data class PdfInspectionMetadata @JvmOverloads constructor(
    val title: String? = null,
    val author: String? = null,
    val subject: String? = null,
    val keywords: String? = null,
    val creator: String? = null,
    val producer: String? = null,
    val creationDate: String? = null,
    val modificationDate: String? = null
)

/** Indirect object graph statistics. */
data class PdfObjectStatistics @JvmOverloads constructor(
    val totalObjects: Int = 0,
    val reachableObjects: Int = 0,
    val unreachableObjects: Int = 0,
    val unresolvedReferences: Int = 0
)

/**
 * Structured document inspection report produced by [PdfTools.inspect].
 *
 * This is an object-graph inspection, not an ISO PDF/A or PDF/UA conformance
 * validator; see [PdfTools.preflight] for the finding codes.
 */
data class PdfDocumentInspection @JvmOverloads constructor(
    val pageCount: Int,
    val encrypted: Boolean,
    val metadata: PdfInspectionMetadata = PdfInspectionMetadata(),
    val pages: List<PdfPageInspection> = emptyList(),
    val links: List<PdfInspectedLink> = emptyList(),
    val attachments: List<PdfAttachment> = emptyList(),
    val outlineEntries: Int = 0,
    val formFieldCount: Int = 0,
    val objects: PdfObjectStatistics = PdfObjectStatistics(),
    val preflight: PdfPreflightReport = PdfPreflightReport(pageCount, encrypted)
) {
    val findings: List<PdfPreflightFinding> get() = preflight.findings
    val hasErrors: Boolean get() = preflight.hasErrors
    val hasWarnings: Boolean get() = preflight.hasWarnings

    /** Compact machine-readable JSON report (UTF-8 text). */
    fun toJson(): String {
        val out = StringBuilder()
        out.append("{\n")
        out.append("  \"pageCount\": ").append(pageCount).append(",\n")
        out.append("  \"encrypted\": ").append(encrypted).append(",\n")
        out.append("  \"metadata\": {")
        out.append("\"title\":").append(jsonQuoteOrNull(metadata.title)).append(',')
        out.append("\"author\":").append(jsonQuoteOrNull(metadata.author)).append(',')
        out.append("\"subject\":").append(jsonQuoteOrNull(metadata.subject)).append(',')
        out.append("\"keywords\":").append(jsonQuoteOrNull(metadata.keywords)).append(',')
        out.append("\"creator\":").append(jsonQuoteOrNull(metadata.creator)).append(',')
        out.append("\"producer\":").append(jsonQuoteOrNull(metadata.producer)).append(',')
        out.append("\"creationDate\":").append(jsonQuoteOrNull(metadata.creationDate)).append(',')
        out.append("\"modificationDate\":").append(jsonQuoteOrNull(metadata.modificationDate))
        out.append("},\n")
        out.append("  \"pages\": [")
        for ((i, page) in pages.withIndex()) {
            if (i > 0) out.append(',')
            out.append("\n    {\"pageIndex\":").append(page.pageIndex)
            out.append(",\"rotation\":").append(page.rotation)
            out.append(",\"mediaBox\":").append(page.mediaBox.toJson())
            out.append(",\"cropBox\":").append(page.cropBox.toJson())
            out.append(",\"trimBox\":").append(page.trimBox?.toJson() ?: "null")
            out.append(",\"bleedBox\":").append(page.bleedBox?.toJson() ?: "null")
            out.append('}')
        }
        if (pages.isNotEmpty()) out.append("\n  ")
        out.append("],\n")
        out.append("  \"links\": [")
        for ((i, link) in links.withIndex()) {
            if (i > 0) out.append(',')
            out.append("\n    {\"pageIndex\":").append(link.pageIndex)
            out.append(",\"uri\":").append(jsonQuoteOrNull(link.uri))
            out.append(",\"actionType\":").append(jsonQuoteOrNull(link.actionType))
            out.append(",\"left\":").append(link.left)
            out.append(",\"top\":").append(link.top)
            out.append(",\"right\":").append(link.right)
            out.append(",\"bottom\":").append(link.bottom).append('}')
        }
        if (links.isNotEmpty()) out.append("\n  ")
        out.append("],\n")
        out.append("  \"attachments\": [")
        for ((i, attachment) in attachments.withIndex()) {
            if (i > 0) out.append(',')
            out.append("\n    {\"name\":").append(jsonQuote(attachment.name))
            out.append(",\"sizeBytes\":").append(attachment.sizeBytes)
            out.append(",\"description\":").append(jsonQuoteOrNull(attachment.description))
            out.append(",\"mimeType\":").append(jsonQuoteOrNull(attachment.mimeType))
            out.append('}')
        }
        if (attachments.isNotEmpty()) out.append("\n  ")
        out.append("],\n")
        out.append("  \"outlineEntries\": ").append(outlineEntries).append(",\n")
        out.append("  \"formFieldCount\": ").append(formFieldCount).append(",\n")
        out.append("  \"objects\": {")
        out.append("\"total\":").append(objects.totalObjects).append(',')
        out.append("\"reachable\":").append(objects.reachableObjects).append(',')
        out.append("\"unreachable\":").append(objects.unreachableObjects).append(',')
        out.append("\"unresolved\":").append(objects.unresolvedReferences)
        out.append("},\n")
        out.append("  \"preflight\": ")
        out.append(preflight.toJson())
        out.append("\n}")
        return out.toString()
    }

    /** Human-readable Markdown report. */
    fun toMarkdown(): String = buildString {
        appendLine("# BilanPDF Document Inspection")
        appendLine()
        appendLine("- Pages: $pageCount")
        appendLine("- Encrypted: $encrypted")
        appendLine("- XMP metadata: ${preflight.hasXmpMetadata}")
        appendLine("- PDF/A identification: ${preflight.pdfAIdentification ?: "none"}")
        appendLine("- Image count: ${preflight.imageCount}")
        appendLine("- Outline entries: $outlineEntries")
        appendLine("- Form fields: $formFieldCount")
        appendLine("- Objects: total=${objects.totalObjects} reachable=${objects.reachableObjects} unreachable=${objects.unreachableObjects} unresolved=${objects.unresolvedReferences}")
        appendLine()
        appendLine("## Metadata")
        appendLine("- Title: ${metadata.title ?: ""}")
        appendLine("- Author: ${metadata.author ?: ""}")
        appendLine("- Subject: ${metadata.subject ?: ""}")
        appendLine("- Keywords: ${metadata.keywords ?: ""}")
        appendLine("- Creator: ${metadata.creator ?: ""}")
        appendLine("- Producer: ${metadata.producer ?: ""}")
        appendLine("- Created: ${metadata.creationDate ?: ""}")
        appendLine("- Modified: ${metadata.modificationDate ?: ""}")
        appendLine()
        appendLine("## Pages")
        appendLine("| Page | Rotation | MediaBox | CropBox | TrimBox | BleedBox |")
        appendLine("|---:|---:|---|---|---|---|")
        for (page in pages) {
            appendLine("| ${page.pageIndex + 1} | ${page.rotation} | ${page.mediaBox.short()} | ${page.cropBox.short()} | ${page.trimBox?.short() ?: "-"} | ${page.bleedBox?.short() ?: "-"} |")
        }
        appendLine()
        appendLine("## Findings (${findings.size})")
        if (findings.isEmpty()) {
            appendLine("- None")
        } else {
            for (finding in findings) {
                val page = finding.pageIndex?.let { " (page ${it + 1})" } ?: ""
                appendLine("- [${finding.severity}] ${finding.code}$page: ${finding.message}")
            }
        }
        appendLine()
        appendLine("## Links (${links.size})")
        if (links.isEmpty()) {
            appendLine("- None")
        } else {
            for (link in links) {
                appendLine("- Page ${link.pageIndex + 1}: ${link.uri ?: link.actionType ?: "link"} [${link.left}, ${link.top}, ${link.right}, ${link.bottom}]")
            }
        }
        appendLine()
        appendLine("## Attachments (${attachments.size})")
        if (attachments.isEmpty()) {
            appendLine("- None")
        } else {
            for (attachment in attachments) {
                appendLine("- ${attachment.name} (${attachment.sizeBytes} bytes, ${attachment.mimeType ?: "unknown"})")
            }
        }
    }.trimEnd()
}

private fun PdfPageBox.toJson(): String =
    "{\"left\":$left,\"bottom\":$bottom,\"right\":$right,\"top\":$top,\"width\":$width,\"height\":$height}"

private fun PdfPageBox.short(): String =
    "${width.toInt()}x${height.toInt()}"

private fun PdfPreflightReport.toJson(): String {
    val out = StringBuilder()
    out.append("{\"pageCount\":").append(pageCount)
    out.append(",\"encrypted\":").append(encrypted)
    out.append(",\"hasXmpMetadata\":").append(hasXmpMetadata)
    out.append(",\"pdfAIdentification\":").append(jsonQuoteOrNull(pdfAIdentification))
    out.append(",\"imageCount\":").append(imageCount)
    out.append(",\"fonts\":[")
    for ((i, font) in fonts.withIndex()) {
        if (i > 0) out.append(',')
        out.append("{\"name\":").append(jsonQuote(font.name))
        out.append(",\"subtype\":").append(jsonQuoteOrNull(font.subtype))
        out.append(",\"embedded\":").append(font.embedded)
        out.append(",\"pageIndices\":[").append(font.pageIndices.joinToString(",")).append("]}")
    }
    out.append("],\"findings\":[")
    for ((i, finding) in findings.withIndex()) {
        if (i > 0) out.append(',')
        out.append("{\"code\":").append(jsonQuote(finding.code))
        out.append(",\"severity\":").append(jsonQuote(finding.severity.name))
        out.append(",\"message\":").append(jsonQuote(finding.message))
        out.append(",\"pageIndex\":").append(finding.pageIndex?.toString() ?: "null").append('}')
    }
    out.append("]}")
    return out.toString()
}

internal object PdfDocumentInspector {

    fun inspect(document: PDDocument): PdfDocumentInspection {
        val preflight = PdfPreflightAnalyzer.analyze(document)
        val info = document.documentInformation
        val metadata = PdfInspectionMetadata(
            title = info?.title,
            author = info?.author,
            subject = info?.subject,
            keywords = info?.keywords,
            creator = info?.creator,
            producer = info?.producer,
            creationDate = info?.creationDate?.toInstant()?.toString(),
            modificationDate = info?.modificationDate?.toInstant()?.toString()
        )

        val pages = ArrayList<PdfPageInspection>(document.numberOfPages)
        val links = ArrayList<PdfInspectedLink>()
        for (pageIndex in 0 until document.numberOfPages) {
            val page = document.pages[pageIndex]
            val media = page.mediaBox
            val crop = page.cropBox
            val trim = try {
                page.trimBox?.toPdfPageBox()
            } catch (_: Throwable) {
                null
            }
            val bleed = try {
                page.bleedBox?.toPdfPageBox()
            } catch (_: Throwable) {
                null
            }
            pages.add(
                PdfPageInspection(
                    pageIndex = pageIndex,
                    mediaBox = media.toPdfPageBox(),
                    cropBox = crop.toPdfPageBox(),
                    trimBox = trim,
                    bleedBox = bleed,
                    rotation = page.rotation
                )
            )

            val annotations = try {
                page.annotations
            } catch (_: Throwable) {
                emptyList()
            }
            for (annotation in annotations) {
                if (annotation !is PDAnnotationLink) continue
                val rect = try {
                    annotation.rectangle
                } catch (_: Throwable) {
                    null
                }
                val action = try {
                    annotation.action
                } catch (_: Throwable) {
                    null
                }
                val uri = (action as? PDActionURI)?.uri
                val actionType = when {
                    uri != null -> "URI"
                    action != null -> action.subType ?: action.type
                    else -> try {
                        if (annotation.destination != null) "GoTo" else null
                    } catch (_: Throwable) {
                        null
                    }
                }
                links.add(
                    PdfInspectedLink(
                        pageIndex = pageIndex,
                        uri = uri,
                        actionType = actionType,
                        left = rect?.lowerLeftX ?: 0f,
                        top = rect?.upperRightY ?: 0f,
                        right = rect?.upperRightX ?: 0f,
                        bottom = rect?.lowerLeftY ?: 0f
                    )
                )
            }
        }

        val attachments = inspectAttachments(document)
        val outlineEntries = countOutlineEntries(document)
        val formFieldCount = try {
            document.documentCatalog.acroForm?.fieldTree?.count() ?: 0
        } catch (_: Throwable) {
            0
        }
        val objectStats = inspectObjects(document)

        return PdfDocumentInspection(
            pageCount = document.numberOfPages,
            encrypted = document.isEncrypted,
            metadata = metadata,
            pages = pages,
            links = links,
            attachments = attachments,
            outlineEntries = outlineEntries,
            formFieldCount = formFieldCount,
            objects = objectStats,
            preflight = preflight
        )
    }

    private fun PDRectangle.toPdfPageBox(): PdfPageBox =
        PdfPageBox(lowerLeftX, lowerLeftY, upperRightX, upperRightY)

    private fun inspectAttachments(document: PDDocument): List<PdfAttachment> {
        val spec = document.documentCatalog.names?.embeddedFiles?.names ?: return emptyList()
        return spec.mapNotNull { (name, fileSpec: PDComplexFileSpecification) ->
            val embedded = try {
                fileSpec.embeddedFile
            } catch (_: Throwable) {
                null
            }
            PdfAttachment(
                name = name,
                sizeBytes = embedded?.size ?: 0,
                description = fileSpec.fileDescription,
                mimeType = embedded?.subtype
            )
        }.sortedBy { it.name }
    }

    private fun countOutlineEntries(document: PDDocument): Int {
        val outline = try {
            document.documentCatalog.documentOutline
        } catch (_: Throwable) {
            null
        } ?: return 0
        var count = 0
        val stack = ArrayDeque<PDOutlineItem>()
        val seen: MutableSet<PDOutlineItem> =
            Collections.newSetFromMap(IdentityHashMap())
        outline.firstChild?.let { stack.add(it) }
        while (stack.isNotEmpty()) {
            val item = stack.removeLast()
            if (!seen.add(item)) continue
            count++
            item.nextSibling?.let { stack.add(it) }
            item.firstChild?.let { stack.add(it) }
        }
        return count
    }

    private fun inspectObjects(document: PDDocument): PdfObjectStatistics {
        val cos = document.document
        val allObjects = cos.objects ?: emptyList()
        val identityToNumber: MutableMap<COSBase, Long> = IdentityHashMap()
        for (obj in allObjects) {
            val resolved = try {
                obj.getObject()
            } catch (_: Throwable) {
                null
            }
            if (resolved != null) identityToNumber[resolved] = obj.objectNumber
        }

        val visited: MutableSet<COSBase> =
            Collections.newSetFromMap(IdentityHashMap())
        val reachableNumbers = HashSet<Long>()
        var unresolved = 0
        val stack = ArrayDeque<COSBase>()
        cos.trailer?.let { stack.add(it) }
        while (stack.isNotEmpty()) {
            val base = stack.removeLast()
            if (!visited.add(base)) continue
            identityToNumber[base]?.let { reachableNumbers.add(it) }
            when (base) {
                is COSObject -> {
                    val resolved = try {
                        base.getObject()
                    } catch (_: Throwable) {
                        null
                    }
                    if (resolved == null) {
                        unresolved++
                    } else {
                        reachableNumbers.add(base.objectNumber)
                        stack.add(resolved)
                    }
                }
                is COSDictionary -> {
                    for (key in base.keySet()) {
                        val item = try {
                            base.getItem(key)
                        } catch (_: Throwable) {
                            null
                        }
                        if (item != null) stack.add(item)
                    }
                }
                is COSArray -> {
                    for (index in 0 until base.size()) {
                        val item = try {
                            base.get(index)
                        } catch (_: Throwable) {
                            null
                        }
                        if (item != null) stack.add(item)
                    }
                }
            }
        }

        val total = allObjects.size
        val reachable = reachableNumbers.count { number ->
            allObjects.any { it.objectNumber == number }
        }
        val unreachable = (total - reachable).coerceAtLeast(0)
        return PdfObjectStatistics(
            totalObjects = total,
            reachableObjects = reachable,
            unreachableObjects = unreachable,
            unresolvedReferences = unresolved
        )
    }
}

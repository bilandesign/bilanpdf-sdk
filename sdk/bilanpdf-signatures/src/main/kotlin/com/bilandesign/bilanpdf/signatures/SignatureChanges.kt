package com.bilandesign.bilanpdf.signatures

import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import java.io.ByteArrayOutputStream

/** Category of a change made to a PDF after a signature was applied. */
enum class PdfSignatureChangeKind {
    /** A non-signature form field was added, removed or its value changed. */
    FORM_FILL,
    /** A signature was added, removed or a signature field changed. */
    SIGNATURE,
    /** A non-widget annotation was added, removed or modified. */
    ANNOTATION,
    /** Pages were added/removed or a page's content or geometry changed. */
    PAGE_CONTENT,
    /** Metadata, catalog settings, or non-PDF data appended after the signed revision. */
    OTHER
}

/**
 * One change detected between the bytes covered by a signature and the final PDF.
 *
 * [fieldName] is set for [PdfSignatureChangeKind.FORM_FILL] changes and for
 * signature changes tied to a named signature field. [pageIndex] is zero-based
 * and set for [PdfSignatureChangeKind.ANNOTATION] and
 * [PdfSignatureChangeKind.PAGE_CONTENT] changes.
 */
data class PdfSignatureChange(
    val kind: PdfSignatureChangeKind,
    val fieldName: String? = null,
    val pageIndex: Int? = null,
    val description: String? = null
)

/**
 * Compares the signed revision of a PDF with the final document and evaluates
 * DocMDP/FieldMDP restrictions.
 *
 * The classification is based on the semantic AcroForm/annotation/page state
 * of both revisions, not on a full ISO 32000 incremental-update validator.
 */
internal object SignatureChangeAnalysis {

    fun changesBetween(baseline: PDDocument, finalDocument: PDDocument): List<PdfSignatureChange> {
        val changes = LinkedHashMap<String, PdfSignatureChange>()

        fun add(change: PdfSignatureChange) {
            val key = listOf(
                change.kind.name,
                change.fieldName.orEmpty(),
                change.pageIndex?.toString().orEmpty(),
                change.description.orEmpty()
            ).joinToString("\u0000")
            changes.putIfAbsent(key, change)
        }

        val baseFields = fieldSnapshots(baseline)
        val finalFields = fieldSnapshots(finalDocument)

        val baseSignedFields = signedSignatureFieldNames(baseFields)
        val finalSignedFields = signedSignatureFieldNames(finalFields)
        for (name in finalSignedFields - baseSignedFields) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.SIGNATURE,
                    fieldName = name,
                    description = "signature field signed"
                )
            )
        }
        for (name in baseSignedFields - finalSignedFields) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.SIGNATURE,
                    fieldName = name,
                    description = "signature field unsigned or removed"
                )
            )
        }

        val baseSignatureCount = baseline.signatureDictionaries.size
        val finalSignatureCount = finalDocument.signatureDictionaries.size
        if (finalSignatureCount > baseSignatureCount &&
            (finalSignedFields - baseSignedFields).isEmpty()
        ) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.SIGNATURE,
                    description = "${finalSignatureCount - baseSignatureCount} signature(s) added"
                )
            )
        }
        if (finalSignatureCount < baseSignatureCount &&
            (baseSignedFields - finalSignedFields).isEmpty()
        ) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.SIGNATURE,
                    description = "${baseSignatureCount - finalSignatureCount} signature(s) removed"
                )
            )
        }

        for ((name, finalField) in finalFields) {
            val baseField = baseFields[name]
            if (finalField.isSignature) {
                if (baseField == null && !finalField.isSigned) {
                    add(
                        PdfSignatureChange(
                            PdfSignatureChangeKind.SIGNATURE,
                            fieldName = name,
                            description = "unsigned signature field added"
                        )
                    )
                }
                continue
            }
            if (baseField == null) {
                add(
                    PdfSignatureChange(
                        PdfSignatureChangeKind.FORM_FILL,
                        fieldName = name,
                        description = "form field added"
                    )
                )
            } else if (baseField.isSignature) {
                add(
                    PdfSignatureChange(
                        PdfSignatureChangeKind.FORM_FILL,
                        fieldName = name,
                        description = "signature field replaced by a non-signature field"
                    )
                )
            } else if (baseField.value != finalField.value) {
                add(
                    PdfSignatureChange(
                        PdfSignatureChangeKind.FORM_FILL,
                        fieldName = name,
                        description = "form field value changed"
                    )
                )
            }
        }
        for ((name, baseField) in baseFields) {
            if (baseField.isSignature) continue
            if (!finalFields.containsKey(name)) {
                add(
                    PdfSignatureChange(
                        PdfSignatureChangeKind.FORM_FILL,
                        fieldName = name,
                        description = "form field removed"
                    )
                )
            }
        }

        val baseAnnotations = annotationSnapshots(baseline)
        val finalAnnotations = annotationSnapshots(finalDocument)
        val annotationPages = (baseAnnotations.keys + finalAnnotations.keys).toSortedSet()
        for (pageIndex in annotationPages) {
            val before = baseAnnotations[pageIndex].orEmpty().toSet()
            val after = finalAnnotations[pageIndex].orEmpty().toSet()
            val added = after - before
            val removed = before - after
            if (added.isNotEmpty() || removed.isNotEmpty()) {
                add(
                    PdfSignatureChange(
                        PdfSignatureChangeKind.ANNOTATION,
                        pageIndex = pageIndex,
                        description = "annotations added=${added.size}, removed=${removed.size}"
                    )
                )
            }
        }

        val basePageCount = baseline.numberOfPages
        val finalPageCount = finalDocument.numberOfPages
        if (basePageCount != finalPageCount) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.PAGE_CONTENT,
                    description = "page count changed from $basePageCount to $finalPageCount"
                )
            )
        } else {
            for (pageIndex in 0 until basePageCount) {
                val before = baseline.getPage(pageIndex)
                val after = finalDocument.getPage(pageIndex)
                if (!pageContentBytes(before).contentEquals(pageContentBytes(after)) ||
                    before.rotation != after.rotation ||
                    before.mediaBox.toString() != after.mediaBox.toString() ||
                    before.cropBox.toString() != after.cropBox.toString()
                ) {
                    add(
                        PdfSignatureChange(
                            PdfSignatureChangeKind.PAGE_CONTENT,
                            pageIndex = pageIndex,
                            description = "page content or geometry changed"
                        )
                    )
                }
            }
        }

        val baseMeta = metadataSnapshot(baseline)
        val finalMeta = metadataSnapshot(finalDocument)
        if (baseMeta != finalMeta) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.OTHER,
                    description = "document metadata changed"
                )
            )
        }

        val baseCatalog = catalogSnapshot(baseline)
        val finalCatalog = catalogSnapshot(finalDocument)
        if (baseCatalog != finalCatalog) {
            add(
                PdfSignatureChange(
                    PdfSignatureChangeKind.OTHER,
                    description = "document catalog settings changed"
                )
            )
        }

        return changes.values.toList()
    }

    /**
     * Evaluates later changes against a DocMDP certification level:
     * 1 = no changes, 2 = form filling and signing, 3 = also annotations.
     */
    fun docMdpSatisfied(permission: Int?, changes: List<PdfSignatureChange>): Boolean? {
        if (permission == null) return null
        return when (permission) {
            1 -> changes.isEmpty()
            2 -> changes.all {
                it.kind == PdfSignatureChangeKind.FORM_FILL ||
                    it.kind == PdfSignatureChangeKind.SIGNATURE
            }
            3 -> changes.all {
                it.kind == PdfSignatureChangeKind.FORM_FILL ||
                    it.kind == PdfSignatureChangeKind.SIGNATURE ||
                    it.kind == PdfSignatureChangeKind.ANNOTATION
            }
            else -> null
        }
    }

    /**
     * Evaluates field changes against a FieldMDP action: `All` locks every
     * field, `Include` allows only the listed fields, `Exclude` locks them.
     */
    fun fieldMdpSatisfied(
        action: String?,
        fields: List<String>,
        changes: List<PdfSignatureChange>
    ): Boolean? {
        if (action == null) return null
        val fieldChanges = changes.filter {
            it.kind == PdfSignatureChangeKind.FORM_FILL ||
                (it.kind == PdfSignatureChangeKind.SIGNATURE && it.fieldName != null)
        }
        return when (action) {
            "All" -> fieldChanges.isEmpty()
            "Include" -> fieldChanges.all { change ->
                change.fieldName != null && change.fieldName in fields
            }
            "Exclude" -> fieldChanges.none { change ->
                change.fieldName != null && change.fieldName in fields
            }
            else -> null
        }
    }

    private data class FieldSnapshot(
        val value: String?,
        val isSignature: Boolean,
        val isSigned: Boolean
    )

    private fun fieldSnapshots(document: PDDocument): Map<String, FieldSnapshot> {
        val form = try {
            // getAcroForm(null) reads the form without AcroFormDefaultFixup,
            // which would inject default fonts/resources into a verifier.
            document.documentCatalog.getAcroForm(null)
        } catch (_: Throwable) {
            null
        } ?: return emptyMap()
        val result = LinkedHashMap<String, FieldSnapshot>()
        val fields = try {
            form.fieldTree
        } catch (_: Throwable) {
            return emptyMap()
        }
        for (field in fields) {
            val name = try {
                field.fullyQualifiedName
            } catch (_: Throwable) {
                null
            }
            if (name.isNullOrBlank()) continue
            val value = try {
                field.valueAsString
            } catch (_: Throwable) {
                null
            }
            val signatureField = field as? PDSignatureField
            val signed = try {
                signatureField?.signature != null
            } catch (_: Throwable) {
                false
            }
            result[name] = FieldSnapshot(
                value = value,
                isSignature = signatureField != null,
                isSigned = signed
            )
        }
        return result
    }

    private fun signedSignatureFieldNames(fields: Map<String, FieldSnapshot>): Set<String> =
        fields.filterValues { it.isSignature && it.isSigned }.keys

    private fun annotationSnapshots(document: PDDocument): Map<Int, List<String>> {
        val result = LinkedHashMap<Int, List<String>>()
        for (pageIndex in 0 until document.numberOfPages) {
            val page = document.getPage(pageIndex)
            val annotations = try {
                page.annotations
            } catch (_: Throwable) {
                emptyList()
            }
            result[pageIndex] = annotations
                .filterNot { it is PDAnnotationWidget }
                .map { annotation ->
                    val dict = annotation.cosObject
                    listOf(
                        annotation.subtype.orEmpty(),
                        annotation.contents.orEmpty(),
                        dict.getString(COSName.T).orEmpty(),
                        dict.getString(COSName.getPDFName("Subj")).orEmpty(),
                        dict.getString(COSName.getPDFName("NM")).orEmpty(),
                        annotation.rectangle?.toString().orEmpty()
                    ).joinToString("|")
                }
        }
        return result
    }

    private fun pageContentBytes(page: PDPage): ByteArray {
        return try {
            val out = ByteArrayOutputStream()
            val streams = page.contentStreams
            while (streams.hasNext()) {
                streams.next().createInputStream().use { it.copyTo(out) }
            }
            out.toByteArray()
        } catch (_: Throwable) {
            ByteArray(0)
        }
    }

    private fun metadataSnapshot(document: PDDocument): List<String?> {
        val info = try {
            document.documentInformation
        } catch (_: Throwable) {
            return emptyList()
        }
        return listOf(
            info.title,
            info.author,
            info.subject,
            info.keywords,
            info.creator,
            info.producer
        )
    }

    private fun catalogSnapshot(document: PDDocument): Map<String, String> {
        val catalog = document.documentCatalog.cosObject
        val keys = listOf("OpenAction", "AA", "PageMode", "PageLayout", "Lang")
        val result = LinkedHashMap<String, String>()
        for (key in keys) {
            val value = catalog.getDictionaryObject(COSName.getPDFName(key))
            if (value != null) result[key] = value.toString()
        }
        return result
    }
}

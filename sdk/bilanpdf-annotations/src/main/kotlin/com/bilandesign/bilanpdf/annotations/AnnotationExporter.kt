package com.bilandesign.bilanpdf.annotations

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.PageIndexOutOfBoundsException
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes app annotations into a NEW PDF file.
 *
 * The source document is never modified. Only unrotated pages are supported
 * for now; rotated pages are rejected instead of being misplaced silently.
 */
class AnnotationExporter(context: Context) {

    private val appContext = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    suspend fun export(
        source: Uri,
        annotations: List<PdfAnnotation>,
        destination: Uri
    ) = withContext(Dispatchers.IO) {
        try {
            contentResolver.openInputStream(source).use { input ->
                if (input == null) {
                    throw BilanPdfException("Cannot open $source")
                }

                PDDocument.load(input, null, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
                    .use { document ->
                    for ((pageIndex, pageAnnotations) in annotations.groupBy { it.pageIndex }) {
                        if (pageIndex < 0 || pageIndex >= document.numberOfPages) {
                            throw PageIndexOutOfBoundsException(pageIndex, document.numberOfPages)
                        }

                        val page = document.pages[pageIndex]
                        ensureSupportedRotation(page)

                        for (annotation in pageAnnotations) {
                            val created = createAnnotation(page, annotation)
                            page.annotations.add(created)

                            if (created is PDAnnotationTextMarkup) {
                                try {
                                    created.constructAppearances(document)
                                } catch (_: Exception) {
                                    // Appearance streams are optional; the annotation data stays valid.
                                }
                            }
                        }
                    }

                    val output = contentResolver.openOutputStream(destination, "wt")
                        ?: throw BilanPdfException("Cannot open output $destination")
                    output.use { document.save(it) }
                }
            }
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: Exception) {
            throw BilanPdfException("Failed to export annotations", e)
        }
    }

    private fun createAnnotation(page: PDPage, source: PdfAnnotation): PDAnnotation {
        val annotation: PDAnnotation = when (source.type) {
            AnnotationType.HIGHLIGHT ->
                PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT)
            AnnotationType.UNDERLINE ->
                PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE)
            AnnotationType.STRIKEOUT ->
                PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT)
            AnnotationType.NOTE -> PDAnnotationText()
            AnnotationType.SQUIGGLY ->
                PDAnnotationTextMarkup(PDAnnotationTextMarkup.SUB_TYPE_SQUIGGLY)
            AnnotationType.INK -> throw UnsupportedAnnotationTypeException(
                "Ink annotations require stroke points and are not exported yet"
            )
        }

        annotation.rectangle = toPdfRectangle(page, union(source.rects))
        annotation.color = toPdfColor(source.color)
        annotation.annotationName = source.id
        source.contents?.let { annotation.contents = it }

        if (annotation is PDAnnotationTextMarkup) {
            annotation.quadPoints = quadPoints(page, source.rects)
        }

        return annotation
    }

    private fun union(rects: List<NormalizedRect>): NormalizedRect = NormalizedRect(
        left = rects.minOf { it.left },
        top = rects.minOf { it.top },
        right = rects.maxOf { it.right },
        bottom = rects.maxOf { it.bottom }
    )

    private fun toPdfRectangle(page: PDPage, rect: NormalizedRect): PDRectangle {
        val box = page.cropBox ?: page.mediaBox
        return PDRectangle(
            box.lowerLeftX + rect.left * box.width,
            box.lowerLeftY + (1f - rect.bottom) * box.height,
            (rect.right - rect.left) * box.width,
            (rect.bottom - rect.top) * box.height
        )
    }

    private fun quadPoints(page: PDPage, rects: List<NormalizedRect>): FloatArray {
        val box = page.cropBox ?: page.mediaBox
        val values = ArrayList<Float>(rects.size * 8)

        for (rect in rects) {
            val x1 = box.lowerLeftX + rect.left * box.width
            val x2 = box.lowerLeftX + rect.right * box.width
            val upper = box.lowerLeftY + (1f - rect.top) * box.height
            val lower = box.lowerLeftY + (1f - rect.bottom) * box.height

            // upper-left, upper-right, lower-left, lower-right
            values.add(x1)
            values.add(upper)
            values.add(x2)
            values.add(upper)
            values.add(x1)
            values.add(lower)
            values.add(x2)
            values.add(lower)
        }

        return values.toFloatArray()
    }

    private fun toPdfColor(argb: Int): PDColor = PDColor(
        floatArrayOf(
            ((argb shr 16) and 0xFF) / 255f,
            ((argb shr 8) and 0xFF) / 255f,
            (argb and 0xFF) / 255f
        ),
        PDDeviceRGB.INSTANCE
    )

    private fun ensureSupportedRotation(page: PDPage) {
        if (page.rotation % 360 != 0) {
            throw BilanPdfException(
                "Rotated pages are not supported yet (rotation=${page.rotation})"
            )
        }
    }

    private companion object {
        /** PDFBox spills to a temp file beyond this, instead of holding the whole PDF in memory. */
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

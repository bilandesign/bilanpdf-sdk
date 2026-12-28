package com.bilandesign.bilanpdf.annotations

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Reads standard annotations from a PDF and maps them to [PdfAnnotation].
 *
 * Supported: Highlight, Underline, StrikeOut and Text notes on unrotated pages.
 * Everything else is ignored, so importing an arbitrary PDF never fails
 * because it contains an exotic annotation type.
 */
class AnnotationImporter(context: Context) {

    private val appContext = context.applicationContext
    private val contentResolver: ContentResolver = appContext.contentResolver

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    suspend fun import(source: Uri): List<PdfAnnotation> = withContext(Dispatchers.IO) {
        try {
            contentResolver.openInputStream(source).use { input ->
                if (input == null) {
                    throw BilanPdfException("Cannot open $source")
                }

                PDDocument.load(input, null, MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY))
                    .use { document ->
                    val result = mutableListOf<PdfAnnotation>()

                    for (pageIndex in 0 until document.numberOfPages) {
                        val page = document.pages[pageIndex]
                        if (page.rotation % 360 != 0) continue

                        val box = page.cropBox ?: page.mediaBox
                        page.annotations.forEachIndexed { annotationIndex, annotation ->
                            toPdfAnnotation(annotation, pageIndex, annotationIndex, box)
                                ?.let { result.add(it) }
                        }
                    }

                    result
                }
            }
        } catch (e: BilanPdfException) {
            throw e
        } catch (e: Exception) {
            throw BilanPdfException("Failed to import annotations", e)
        }
    }

    private fun toPdfAnnotation(
        annotation: PDAnnotation,
        pageIndex: Int,
        annotationIndex: Int,
        box: PDRectangle
    ): PdfAnnotation? {
        val id = annotation.annotationName?.takeIf { it.isNotBlank() }
            ?: "imported-$pageIndex-$annotationIndex"
        val contents = annotation.contents
        val color = annotation.color?.toArgb() ?: DEFAULT_COLOR

        return when {
            annotation is PDAnnotationTextMarkup -> {
                val type = when (annotation.subtype) {
                    PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT -> AnnotationType.HIGHLIGHT
                    PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE -> AnnotationType.UNDERLINE
                    PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT -> AnnotationType.STRIKEOUT
                    PDAnnotationTextMarkup.SUB_TYPE_SQUIGGLY -> AnnotationType.SQUIGGLY
                    else -> return null
                }

                val rects = annotation.quadPoints?.toNormalizedRects(box) ?: emptyList()
                if (rects.isEmpty()) {
                    null
                } else {
                    PdfAnnotation(id, pageIndex, type, color, rects, contents)
                }
            }

            annotation is PDAnnotationText -> {
                val rect = annotation.rectangle?.toNormalizedRect(box) ?: return null
                PdfAnnotation(id, pageIndex, AnnotationType.NOTE, color, listOf(rect), contents)
            }

            else -> null
        }
    }

    private fun PDColor.toArgb(): Int {
        val values = components
        if (values.isEmpty()) return DEFAULT_COLOR

        fun channel(value: Float): Int = (value.coerceIn(0f, 1f) * 255f).roundToInt()

        return when {
            // DeviceGray
            values.size == 1 -> {
                val gray = channel(values[0])
                (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
            }
            // DeviceCMYK: convert to RGB instead of reading C/M/Y as if they were RGB.
            values.size >= 4 -> {
                val key = values[3].coerceIn(0f, 1f)
                val red = (1f - values[0].coerceIn(0f, 1f)) * (1f - key)
                val green = (1f - values[1].coerceIn(0f, 1f)) * (1f - key)
                val blue = (1f - values[2].coerceIn(0f, 1f)) * (1f - key)
                (0xFF shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
            }
            else -> (0xFF shl 24) or
                (channel(values[0]) shl 16) or
                (channel(values[1]) shl 8) or
                channel(values[2])
        }
    }

    private fun FloatArray.toNormalizedRects(box: PDRectangle): List<NormalizedRect> {
        if (box.width <= 0f || box.height <= 0f) return emptyList()

        val rects = mutableListOf<NormalizedRect>()
        var index = 0

        while (index + 7 < size) {
            val points = floatArrayOf(
                this[index], this[index + 1],
                this[index + 2], this[index + 3],
                this[index + 4], this[index + 5],
                this[index + 6], this[index + 7]
            )

            val left = ((points.filterIndexed { i, _ -> i % 2 == 0 }.min() - box.lowerLeftX) / box.width)
                .coerceIn(0f, 1f)
            val right = ((points.filterIndexed { i, _ -> i % 2 == 0 }.max() - box.lowerLeftX) / box.width)
                .coerceIn(0f, 1f)
            val top = (1f - (points.filterIndexed { i, _ -> i % 2 == 1 }.max() - box.lowerLeftY) / box.height)
                .coerceIn(0f, 1f)
            val bottom = (1f - (points.filterIndexed { i, _ -> i % 2 == 1 }.min() - box.lowerLeftY) / box.height)
                .coerceIn(0f, 1f)

            if (right - left > EPSILON && bottom - top > EPSILON) {
                rects.add(NormalizedRect(left, top, right, bottom))
            }

            index += 8
        }

        return rects
    }

    private fun PDRectangle.toNormalizedRect(box: PDRectangle): NormalizedRect? {
        if (box.width <= 0f || box.height <= 0f) return null

        val left = ((lowerLeftX - box.lowerLeftX) / box.width).coerceIn(0f, 1f)
        val right = ((upperRightX - box.lowerLeftX) / box.width).coerceIn(0f, 1f)
        val top = (1f - (upperRightY - box.lowerLeftY) / box.height).coerceIn(0f, 1f)
        val bottom = (1f - (lowerLeftY - box.lowerLeftY) / box.height).coerceIn(0f, 1f)

        return if (right - left > EPSILON && bottom - top > EPSILON) {
            NormalizedRect(left, top, right, bottom)
        } else {
            null
        }
    }

    private companion object {
        const val DEFAULT_COLOR = 0xFFFFFF00.toInt()
        const val EPSILON = 1e-4f

        /** PDFBox spills to a temp file beyond this, instead of holding the whole PDF in memory. */
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

package com.bilandesign.bilanpdf.annotations

import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect

/**
 * An annotation ready to be written into a PDF.
 *
 * [id] becomes the PDF annotation name (/NM), so an exported annotation can be
 * matched with its app-side record later.
 */
data class PdfAnnotation(
    val id: String,
    val pageIndex: Int,
    val type: AnnotationType,
    val color: Int,
    val rects: List<NormalizedRect>,
    val contents: String? = null
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(rects.isNotEmpty()) { "rects must not be empty" }
    }
}

package com.bilandesgin.bilanpdf.tools

import android.net.Uri

/** Encoding chosen for an extracted image. */
enum class PdfImageFormat {
    JPEG,
    PNG
}

/**
 * Describes one embedded image found in a PDF page.
 *
 * [imageIndex] is unique across the whole document, in page order, while
 * [name] is the resource name local to that page (for example `Im0`).
 */
data class PdfImageSlot(
    val pageIndex: Int,
    val imageIndex: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val format: PdfImageFormat
)

/** An image written by [PdfTools.extractImages]. */
data class PdfExtractedImage(
    val slot: PdfImageSlot,
    val destination: Uri
)

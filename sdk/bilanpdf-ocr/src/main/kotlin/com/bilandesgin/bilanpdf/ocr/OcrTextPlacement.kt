package com.bilandesgin.bilanpdf.ocr

/** A word positioned on a PDF page in points, ready for an invisible text layer. */
data class PlacedWord(
    val text: String,
    val x: Float,
    val y: Float,
    val fontSize: Float
)

/**
 * Maps OCR word boxes (bitmap pixels, top-left origin) to PDF page coordinates
 * (points, bottom-left origin) for an invisible searchable layer.
 */
object OcrTextPlacement {

    fun place(
        words: List<OcrWord>,
        bitmapWidth: Int,
        bitmapHeight: Int,
        pageWidth: Float,
        pageHeight: Float
    ): List<PlacedWord> {
        require(bitmapWidth > 0 && bitmapHeight > 0) { "bitmap size must be positive" }
        require(pageWidth > 0f && pageHeight > 0f) { "page size must be positive" }

        val scaleX = pageWidth / bitmapWidth
        val scaleY = pageHeight / bitmapHeight

        return words.mapNotNull { word ->
            val text = word.text.trim()
            val box = word.boundingBox
            if (text.isEmpty() || box.width <= 0 || box.height <= 0) return@mapNotNull null

            PlacedWord(
                text = text,
                x = box.left * scaleX,
                // PDF y grows upwards while OCR boxes grow downwards.
                y = pageHeight - box.bottom * scaleY,
                fontSize = (box.height * scaleY).coerceAtLeast(1f)
            )
        }
    }
}

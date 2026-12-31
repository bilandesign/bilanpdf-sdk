package com.bilandesign.bilanpdf.ocr

/**
 * A word positioned on a PDF page in points, ready for an invisible text layer.
 *
 * [rotationDegrees] is the text rotation in PDF content space (counter-clockwise,
 * 0/90/180/270) needed so the text looks upright after the page `/Rotate` is applied.
 */
data class PlacedWord @JvmOverloads constructor(
    val text: String,
    val x: Float,
    val y: Float,
    val fontSize: Float,
    val rotationDegrees: Float = 0f
)

/**
 * Maps OCR word boxes (bitmap pixels, top-left origin) to PDF page coordinates
 * (points, bottom-left origin) for an invisible searchable layer.
 *
 * When a page has a `/Rotate` value, [PDFRenderer][com.tom_roush.pdfbox.rendering.PDFRenderer]
 * renders the bitmap in display orientation while content coordinates remain
 * unrotated. Passing that rotation to [place] maps the displayed word back into
 * page space and returns the text angle to draw, so rotated pages also receive
 * an aligned searchable layer.
 */
object OcrTextPlacement {

    /** Places words on an unrotated page (rotation 0). */
    fun place(
        words: List<OcrWord>,
        bitmapWidth: Int,
        bitmapHeight: Int,
        pageWidth: Float,
        pageHeight: Float
    ): List<PlacedWord> = place(
        words = words,
        bitmapWidth = bitmapWidth,
        bitmapHeight = bitmapHeight,
        pageWidth = pageWidth,
        pageHeight = pageHeight,
        rotation = 0
    )

    /**
     * Places words on a page whose displayed `/Rotate` is [rotation] degrees
     * clockwise. [pageWidth] and [pageHeight] are the unrotated crop-box size;
     * [bitmapWidth] and [bitmapHeight] are the rendered display bitmap size.
     */
    fun place(
        words: List<OcrWord>,
        bitmapWidth: Int,
        bitmapHeight: Int,
        pageWidth: Float,
        pageHeight: Float,
        rotation: Int
    ): List<PlacedWord> {
        require(bitmapWidth > 0 && bitmapHeight > 0) { "bitmap size must be positive" }
        require(pageWidth > 0f && pageHeight > 0f) { "page size must be positive" }
        val normalizedRotation = ((rotation % 360) + 360) % 360
        require(normalizedRotation % 90 == 0) {
            "rotation must be a multiple of 90 degrees"
        }

        val swapAxes = normalizedRotation == 90 || normalizedRotation == 270
        val displayWidth = if (swapAxes) pageHeight else pageWidth
        val displayHeight = if (swapAxes) pageWidth else pageHeight
        val scaleX = displayWidth / bitmapWidth
        val scaleY = displayHeight / bitmapHeight

        return words.mapNotNull { word ->
            val text = word.text.trim()
            val box = word.boundingBox
            if (text.isEmpty() || box.width <= 0 || box.height <= 0) return@mapNotNull null

            val left = box.left * scaleX
            val top = box.top * scaleY
            val bottom = box.bottom * scaleY
            val fontSize = (bottom - top).coerceAtLeast(1f)

            when (normalizedRotation) {
                90 -> PlacedWord(
                    text = text,
                    x = bottom,
                    y = left,
                    fontSize = fontSize,
                    rotationDegrees = 90f
                )
                180 -> PlacedWord(
                    text = text,
                    x = pageWidth - left,
                    y = bottom,
                    fontSize = fontSize,
                    rotationDegrees = 180f
                )
                270 -> PlacedWord(
                    text = text,
                    x = pageWidth - bottom,
                    y = pageHeight - left,
                    fontSize = fontSize,
                    rotationDegrees = 270f
                )
                else -> PlacedWord(
                    text = text,
                    x = left,
                    // PDF y grows upwards while OCR boxes grow downwards.
                    y = pageHeight - bottom,
                    fontSize = fontSize
                )
            }
        }
    }
}

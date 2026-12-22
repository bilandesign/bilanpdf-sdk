package com.bilandesgin.bilanpdf.ocr

import com.bilandesgin.bilanpdf.BilanPdfException

/** Base exception for all OCR operations. */
class OcrException @JvmOverloads constructor(
    message: String,
    cause: Throwable? = null
) : BilanPdfException(message, cause)

/** Bounding box in bitmap pixels. */
data class OcrRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)

    /** Smallest rectangle enclosing this one and [other]. */
    fun union(other: OcrRect): OcrRect = OcrRect(
        left = minOf(left, other.left),
        top = minOf(top, other.top),
        right = maxOf(right, other.right),
        bottom = maxOf(bottom, other.bottom)
    )

    companion object {
        val EMPTY = OcrRect(0, 0, 0, 0)
    }
}

/** One recognized word with its pixel box and confidence in `0.0..1.0`. */
data class OcrWord(
    val text: String,
    val boundingBox: OcrRect,
    val confidence: Float
)

/** One recognized text line assembled from words. */
data class OcrLine(val words: List<OcrWord>) {
    val text: String get() = words.joinToString(" ") { it.text }
    val boundingBox: OcrRect
        get() = words.map { it.boundingBox }.reduceOrNull { acc, box -> acc.union(box) } ?: OcrRect.EMPTY
    val confidence: Float
        get() = if (words.isEmpty()) 0f else words.map { it.confidence }.average().toFloat()

    companion object {
        /** Builds a line, dropping blank words. */
        fun fromWords(words: List<OcrWord>): OcrLine =
            OcrLine(words.filter { it.text.isNotBlank() })
    }
}

/** Full recognition result for one bitmap. */
data class OcrResult(
    val text: String,
    val lines: List<OcrLine>,
    val language: String,
    val meanConfidence: Float
) {
    val isEmpty: Boolean get() = text.isBlank() && lines.isEmpty()
}

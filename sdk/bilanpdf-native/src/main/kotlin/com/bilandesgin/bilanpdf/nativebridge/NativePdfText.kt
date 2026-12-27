package com.bilandesgin.bilanpdf.nativebridge

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * JNI bridge to the Rust/PDFium text layer (`FPDFText_*`).
 *
 * Extracts Unicode code points with their bounding boxes. Boxes are normalized
 * to the displayed page (`0..1`, top-left origin) with PDFium's page matrix
 * applied, so `/Rotate` and the crop box match what the viewer renders.
 *
 * PDFium lifecycle and synchronization are owned by `pdfium-android` through
 * [PdfiumSession]; when the Rust library is not packaged [isAvailable] is false
 * and callers keep using PDFBox. This layer returns raw PDFium text order and
 * geometry; it does not itself convert visual Arabic text to logical order
 * (use `ArabicText.toLogical` for that documented heuristic).
 */
object NativePdfText {

    const val ERROR_UNAVAILABLE = PdfiumSession.UNAVAILABLE
    const val ERROR_PANIC = PdfiumSession.PANIC
    const val ERROR_INVALID_ARGS = PdfiumSession.INVALID_ARGS
    const val ERROR_PAGE_RANGE = PdfiumSession.PAGE_RANGE
    const val ERROR_FAILED = PdfiumSession.FAILED
    const val ERROR_PASSWORD = PdfiumSession.PASSWORD
    const val ERROR_OPEN = PdfiumSession.OPEN

    /** One Unicode code point with its normalized top-left bounding box. */
    data class CharBox(
        val codePoint: Int,
        val text: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    /** Extracted characters of one page and the displayed page size in points. */
    data class Page(
        val widthPoints: Float,
        val heightPoints: Float,
        val chars: List<CharBox>
    ) {
        /** Text in PDFium extraction order (not reordered by bidi). */
        val text: String get() = chars.joinToString("") { it.text }
    }

    class Result internal constructor(
        val page: Page?,
        val errorCode: Int
    ) {
        val isSuccess: Boolean get() = page != null && errorCode == 0
    }

    /** True when the Rust library hosting the text entry point is loaded. */
    fun isAvailable(): Boolean = NativeText.isAvailable()

    /** Visible for tests: whether the shared `PdfiumCore.lock` was resolved. */
    internal fun isSharedPdfiumLockAvailable(): Boolean = PdfiumSession.isLockAvailable()

    /**
     * Extracts the text layer of [pageIndex] from [input].
     *
     * [password] is required for encrypted documents. The native call fails
     * closed with a negative [ERROR_*] code or a PDFium password error instead
     * of throwing on malformed input.
     */
    fun extractPage(
        context: Context,
        input: ByteArray,
        pageIndex: Int,
        password: String? = null
    ): Result {
        if (input.isEmpty()) return Result(null, ERROR_INVALID_ARGS)
        if (pageIndex < 0) return Result(null, ERROR_PAGE_RANGE)
        if (!isAvailable()) return Result(null, ERROR_UNAVAILABLE)

        PdfiumSession.rememberContext(context)
        val outcome = PdfiumSession.run(input, password) {
            extractPageNative(input, pageIndex, password)
        }
        if (outcome.errorCode != 0) return Result(null, outcome.errorCode)
        val bytes = outcome.value
            ?: return Result(null, lastError().let { if (it == 0) ERROR_FAILED else it })
        val page = decodePage(bytes) ?: return Result(null, ERROR_FAILED)
        return Result(page, 0)
    }

    private fun decodePage(bytes: ByteArray): Page? {
        if (bytes.size < HEADER_BYTES) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val width = buffer.float
        val height = buffer.float
        val count = buffer.int
        if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f || count < 0) {
            return null
        }
        if (bytes.size.toLong() != HEADER_BYTES.toLong() + count.toLong() * CHAR_BYTES) {
            return null
        }
        val chars = ArrayList<CharBox>(count)
        repeat(count) {
            val codePoint = buffer.int
            if (!Character.isValidCodePoint(codePoint) || codePoint == 0) return null
            val left = buffer.float
            val top = buffer.float
            val right = buffer.float
            val bottom = buffer.float
            if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
                return null
            }
            if (right < left || bottom < top) return null
            chars.add(
                CharBox(
                    codePoint = codePoint,
                    text = String(Character.toChars(codePoint)),
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom
                )
            )
        }
        return Page(width, height, chars)
    }

    @JvmStatic
    private external fun extractPageNative(
        input: ByteArray,
        pageIndex: Int,
        password: String?
    ): ByteArray?

    @JvmStatic
    private external fun lastError(): Int

    private const val HEADER_BYTES = 12
    private const val CHAR_BYTES = 20
}

package com.bilandesign.bilanpdf.search

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.PageIndexOutOfBoundsException
import com.bilandesign.bilanpdf.nativebridge.NativePdfText
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Extracts word rectangles with PDFBox text positions, optionally using the
 * native PDFium text layer as a coordinate source.
 *
 * Coordinates come from [TextPosition.getXDirAdj] / [TextPosition.getYDirAdj]
 * (top-left origin) and are normalized by the page crop box. The native layer
 * is only used when its normalized text matches PDFBox's text for the page;
 * PDFium can omit glyphs under `/ActualText`, so PDFBox remains the fallback.
 * The document is loaded per call; callers should cache per page.
 */
class PdfBoxTextPositionExtractor @JvmOverloads constructor(
    context: Context,
    private val preferNativeText: Boolean = true
) {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    suspend fun extractPage(uri: Uri, pageIndex: Int): PageTextLayer =
        withContext(Dispatchers.IO) {
            require(pageIndex >= 0) { "pageIndex must be >= 0" }
            val nativeBytes = readForNative(uri)
            val stream = nativeBytes?.let(::ByteArrayInputStream)
                ?: appContext.contentResolver.openInputStream(uri)
                ?: throw BilanPdfException("Cannot open $uri")

            stream.use { input ->
                PDDocument.load(
                    input,
                    null,
                    MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY)
                ).use { document ->
                    if (pageIndex >= document.numberOfPages) {
                        throw PageIndexOutOfBoundsException(pageIndex, document.numberOfPages)
                    }

                    val box = document.getPage(pageIndex).cropBox
                    val collector = PositionCollector().apply {
                        startPage = pageIndex + 1
                        endPage = pageIndex + 1
                    }
                    collector.getText(document)

                    val pdfBoxLayer = PageTextLayer(
                        widthPoints = box.width,
                        heightPoints = box.height,
                        runs = collector.toRuns(box.width, box.height)
                    )
                    val nativeLayer = nativeBytes?.let { bytes ->
                        extractNativeLayer(bytes, pageIndex)
                    }
                    NativeTextLayout.chooseLayer(nativeLayer, pdfBoxLayer)
                }
            }
        }

    private fun extractNativeLayer(bytes: ByteArray, pageIndex: Int): PageTextLayer? {
        return try {
            val native = NativePdfText.extractPage(appContext, bytes, pageIndex)
            if (native.isSuccess) {
                native.page?.let { NativeTextLayout.toPageTextLayer(it) }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readForNative(uri: Uri): ByteArray? {
        if (!preferNativeText || !NativePdfText.isAvailable()) return null
        val size = sizeOf(uri) ?: return null
        if (size <= 0L || size > MAX_NATIVE_TEXT_BYTES) return null
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sizeOf(uri: Uri): Long? = try {
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> uri.path?.let(::File)?.length()
            ContentResolver.SCHEME_CONTENT -> appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    private companion object {
        /** PDFBox spills to a temp file beyond this, instead of holding the whole PDF in memory. */
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024

        /** Upper bound for loading a document for the optional native text layer. */
        const val MAX_NATIVE_TEXT_BYTES = 32L * 1024 * 1024
    }
}

private class PositionCollector : PDFTextStripper() {

    private val positions = mutableListOf<TextPosition>()

    override fun writeString(text: String, textPositions: List<TextPosition>) {
        positions.addAll(textPositions)
    }

    fun toRuns(pageWidth: Float, pageHeight: Float): List<PageTextRun> {
        if (pageWidth <= 0f || pageHeight <= 0f) return emptyList()

        val result = mutableListOf<PageTextRun>()
        var word: MutableWord? = null

        fun flush() {
            word?.let { result.add(it.toRun(pageWidth, pageHeight)) }
            word = null
        }

        for (position in positions) {
            val text = position.unicode
            if (text.isBlank()) {
                flush()
                continue
            }

            val left = position.xDirAdj
            // yDirAdj is the baseline measured from the top, not the top edge.
            val bottom = position.yDirAdj
            val top = bottom - position.heightDir
            val right = left + position.widthDirAdj

            val current = word
            val referenceHeight = current?.height?.coerceAtLeast(1f) ?: 1f
            if (current == null ||
                kotlin.math.abs(top - current.top) > referenceHeight * 0.6f ||
                left - current.right > referenceHeight * 0.5f
            ) {
                flush()
                word = MutableWord(text, left, top, right, bottom)
            } else {
                current.append(text, left, top, right, bottom)
            }
        }
        flush()

        return result.mapNotNull { run ->
            // Runs are already normalized, so the threshold is in page units.
            run.takeIf { it.right - it.left > 1e-4f && it.bottom - it.top > 1e-4f }
        }
    }

    private class MutableWord(
        var text: String,
        var left: Float,
        var top: Float,
        var right: Float,
        var bottom: Float
    ) {
        val height: Float get() = bottom - top

        fun append(text: String, left: Float, top: Float, right: Float, bottom: Float) {
            this.text += text
            this.left = min(this.left, left)
            this.top = min(this.top, top)
            this.right = max(this.right, right)
            this.bottom = max(this.bottom, bottom)
        }

        fun toRun(pageWidth: Float, pageHeight: Float): PageTextRun = PageTextRun(
            text = ArabicText.toLogical(text),
            left = (left / pageWidth).coerceIn(0f, 1f),
            top = (top / pageHeight).coerceIn(0f, 1f),
            right = (right / pageWidth).coerceIn(0f, 1f),
            bottom = (bottom / pageHeight).coerceIn(0f, 1f)
        )
    }
}

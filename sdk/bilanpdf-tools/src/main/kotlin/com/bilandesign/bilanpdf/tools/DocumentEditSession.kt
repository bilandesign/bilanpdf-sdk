package com.bilandesign.bilanpdf.tools

import android.net.Uri
import com.bilandesign.bilanpdf.BilanPdfErrorCode
import com.bilandesign.bilanpdf.BilanPdfException
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One operation that can be applied to a [DocumentEditSession]. */
sealed class PdfEditOperation {
    data class RotatePages(val pages: List<Int>, val rotation: Int) : PdfEditOperation()
    data class RemovePages(val pages: List<Int>) : PdfEditOperation()
    data class CropPages(val pages: List<Int>, val margins: PdfCropMargins) : PdfEditOperation()
    data class SetMetadata(
        val title: String? = null,
        val author: String? = null,
        val subject: String? = null,
        val keywords: String? = null,
        val creator: String? = null,
        val producer: String? = null
    ) : PdfEditOperation()

    data class AddWatermark(val text: String, val fontSize: Float = 48f) : PdfEditOperation()
    data class FillForm(val values: Map<String, String>) : PdfEditOperation()
}

/** Result of committing a [DocumentEditSession]. */
data class PdfEditResult(
    val pageCount: Int,
    val operations: List<PdfEditOperation>
)

/**
 * A transactional editing session over one working copy of a PDF.
 *
 * The source document is never modified. Operations mutate an in-memory
 * working copy; nothing is written to a destination until [commit] succeeds.
 * If an operation or the caller's block fails, [rollback] (or [close])
 * discards the working copy and the destination remains untouched.
 *
 * This class is not thread-safe: use one session from one coroutine/thread.
 * Obtain one with [PdfTools.openEditSession] or [PdfTools.edit].
 */
class DocumentEditSession internal constructor(
    private val tools: PdfTools,
    private val document: PDDocument
) : AutoCloseable {

    private val applied = ArrayList<PdfEditOperation>()

    @Volatile
    private var closed = false

    val isClosed: Boolean
        get() = closed

    val pageCount: Int
        get() {
            ensureOpen()
            return document.numberOfPages
        }

    /** Operations applied successfully so far, in order. */
    val operations: List<PdfEditOperation>
        get() = applied.toList()

    /** Applies [operation] to the working copy. */
    fun apply(operation: PdfEditOperation) {
        ensureOpen()
        when (operation) {
            is PdfEditOperation.RotatePages ->
                rotatePages(operation.pages, operation.rotation)
            is PdfEditOperation.RemovePages ->
                removePages(operation.pages)
            is PdfEditOperation.CropPages ->
                cropPages(operation.pages, operation.margins)
            is PdfEditOperation.SetMetadata -> {
                setMetadata(
                    operation.title,
                    operation.author,
                    operation.subject,
                    operation.keywords,
                    operation.creator,
                    operation.producer
                )
                return
            }
            is PdfEditOperation.AddWatermark ->
                addWatermark(operation.text, operation.fontSize)
            is PdfEditOperation.FillForm ->
                fillForm(operation.values)
        }
    }

    fun rotatePages(pages: List<Int>, rotation: Int) {
        ensureOpen()
        require(pages.isNotEmpty()) { "pages must not be empty" }
        require(rotation % 90 == 0) { "rotation must be a multiple of 90" }
        val unique = pages.distinct()
        unique.forEach { requirePage(it) }
        for (index in unique) {
            val page = document.pages[index]
            page.rotation = (((page.rotation + rotation) % 360) + 360) % 360
        }
        applied.add(PdfEditOperation.RotatePages(pages.toList(), rotation))
    }

    fun removePages(pages: List<Int>) {
        ensureOpen()
        require(pages.isNotEmpty()) { "pages must not be empty" }
        val unique = pages.distinct()
        unique.forEach { requirePage(it) }
        for (index in unique.sortedDescending()) {
            document.pages.remove(index)
        }
        applied.add(PdfEditOperation.RemovePages(pages.toList()))
    }

    fun cropPages(pages: List<Int>, margins: PdfCropMargins) {
        ensureOpen()
        require(pages.isNotEmpty()) { "pages must not be empty" }
        require(
            margins.left + margins.right < 1f && margins.top + margins.bottom < 1f
        ) { "margins must leave a non-empty area" }
        require(
            margins.left >= 0f && margins.right >= 0f &&
                margins.top >= 0f && margins.bottom >= 0f
        ) { "margins must not be negative" }
        val unique = pages.distinct()
        unique.forEach { requirePage(it) }
        for (index in unique) {
            val page = document.pages[index]
            val box = page.cropBox
            val left = box.lowerLeftX + margins.left * box.width
            val right = box.upperRightX - margins.right * box.width
            val bottom = box.lowerLeftY + margins.bottom * box.height
            val top = box.upperRightY - margins.top * box.height
            page.cropBox = PDRectangle(
                left,
                bottom,
                (right - left).coerceAtLeast(1f),
                (top - bottom).coerceAtLeast(1f)
            )
        }
        applied.add(PdfEditOperation.CropPages(pages.toList(), margins))
    }

    fun setMetadata(
        title: String? = null,
        author: String? = null,
        subject: String? = null,
        keywords: String? = null,
        creator: String? = null,
        producer: String? = null
    ) {
        ensureOpen()
        val info = document.documentInformation
        title?.let { info.title = it }
        author?.let { info.author = it }
        subject?.let { info.subject = it }
        keywords?.let { info.keywords = it }
        creator?.let { info.creator = it }
        producer?.let { info.producer = it }
        applied.add(
            PdfEditOperation.SetMetadata(
                title,
                author,
                subject,
                keywords,
                creator,
                producer
            )
        )
    }

    fun addWatermark(text: String, fontSize: Float = 48f) {
        ensureOpen()
        require(text.isNotBlank()) { "text must not be blank" }
        require(fontSize > 0f) { "fontSize must be positive" }

        val builtIn = text.all { it.code <= 0xFF }
        val embeddedFont = if (builtIn) null else tools.loadWatermarkFont(document)
        val rendered = if (embeddedFont == null) text else ArabicWatermark.visual(text)
        for (index in 0 until document.numberOfPages) {
            val page = document.pages[index]
            val box = page.cropBox ?: page.mediaBox
            PDPageContentStream(
                document, page, PDPageContentStream.AppendMode.APPEND, true, true
            ).use { stream ->
                stream.saveGraphicsState()
                stream.setNonStrokingColor(0.72f, 0.72f, 0.72f)
                stream.beginText()
                val font: PDFont = embeddedFont ?: PDType1Font.HELVETICA_BOLD
                stream.setFont(font, fontSize)
                stream.setTextMatrix(
                    Matrix.getRotateInstance(
                        Math.toRadians(45.0),
                        box.width / 4f,
                        box.height / 3f
                    )
                )
                stream.showText(rendered)
                stream.endText()
                stream.restoreGraphicsState()
            }
        }
        applied.add(PdfEditOperation.AddWatermark(text, fontSize))
    }

    fun fillForm(values: Map<String, String>) {
        ensureOpen()
        val form = document.documentCatalog.acroForm
            ?: throw BilanPdfException(
                "The document has no form",
                null,
                BilanPdfErrorCode.OPERATION_FAILED
            )
        for ((name, value) in values) {
            val field = form.getField(name) ?: continue
            if (field is PDCheckBox) {
                if (value == "on" || value == field.onValue) field.check() else field.unCheck()
            } else {
                field.setValue(value)
            }
        }
        try {
            form.refreshAppearances()
        } catch (_: Exception) {
            // The field values stay valid even if an appearance cannot be built.
        }
        applied.add(PdfEditOperation.FillForm(values.toMap()))
    }

    /**
     * Writes the working copy to [destination] and closes the session.
     *
     * The save is completed on a temporary file first and only then copied to
     * [destination], so a rendering/limit failure cannot leave a partially
     * written destination. A failure during the final copy (a SAF provider
     * limitation) is reported as an I/O error.
     */
    suspend fun commit(destination: Uri): PdfEditResult =
        withContext(Dispatchers.IO) { commitInternal(destination) }

    internal fun commitInternal(destination: Uri): PdfEditResult {
        ensureOpen()
        try {
            checkPageLimit(document)
            val temp = tools.saveToTempFile(document)
            var copySucceeded = false
            try {
                tools.copyFileToUri(temp, destination)
                copySucceeded = true
            } finally {
                temp.delete()
                if (!copySucceeded) closeAfterFailedCommit()
            }
            val result = PdfEditResult(document.numberOfPages, applied.toList())
            closed = true
            document.close()
            return result
        } catch (t: Throwable) {
            // A failure before the successful document.close() must not leak
            // the in-memory PDFBox document; PdfTools.edit's rollback is
            // idempotent because rollback() checks [closed].
            closeAfterFailedCommit()
            throw t
        }
    }

    private fun closeAfterFailedCommit() {
        if (closed) return
        closed = true
        runCatching { document.close() }
    }

    /** Discards all edits and closes the working document. Idempotent. */
    fun rollback() {
        if (closed) return
        closed = true
        document.close()
    }

    override fun close() {
        rollback()
    }

    private fun ensureOpen() {
        if (closed) {
            throw BilanPdfException(
                "The edit session is closed",
                null,
                BilanPdfErrorCode.SESSION_CLOSED
            )
        }
    }

    private fun requirePage(index: Int) {
        if (index < 0 || index >= document.numberOfPages) {
            throw com.bilandesign.bilanpdf.PageIndexOutOfBoundsException(
                index,
                document.numberOfPages
            )
        }
    }

    private fun checkPageLimit(document: PDDocument) {
        val limit = tools.limits.maxPages
        val actual = document.numberOfPages
        if (actual > limit) {
            throw com.bilandesign.bilanpdf.ResourceLimitExceededException(
                "pages",
                limit.toLong(),
                actual.toLong()
            )
        }
    }
}

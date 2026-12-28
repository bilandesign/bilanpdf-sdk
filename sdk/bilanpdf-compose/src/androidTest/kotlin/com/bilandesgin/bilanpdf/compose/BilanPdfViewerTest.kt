package com.bilandesgin.bilanpdf.compose

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.RectF
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.bilandesgin.bilanpdf.viewer.PageAnnotationMark
import com.bilandesgin.bilanpdf.viewer.PageDisplayMode
import com.bilandesgin.bilanpdf.viewer.PageFitMode
import com.bilandesgin.bilanpdf.viewer.SelectionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BilanPdfViewerTest {

    @get:Rule
    val composeRule = createComposeRule()

    /**
     * Removes the viewer from the composition (which releases it) before the
     * caller-owned document is closed. Closing it while the view is laid out
     * would make RecyclerView query a closed document.
     */
    private fun disposeViewer(show: androidx.compose.runtime.MutableState<Boolean>) {
        composeRule.runOnUiThread { show.value = false }
        composeRule.waitForIdle()
    }

    @Test
    fun rendersDocumentAndReportsPage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext

        val file = File(context.filesDir, "compose-sample.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }

        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val show = mutableStateOf(true)

        var rendered = -1
        composeRule.setContent {
            if (show.value) {
                BilanPdfViewer(
                    document = document,
                    displayMode = PageDisplayMode.HORIZONTAL,
                    fitMode = PageFitMode.HEIGHT,
                    snapEnabled = true,
                    nightMode = true,
                    rotation = 90,
                    selectionMode = SelectionMode.OFF,
                    markerColor = 0xFFFF0000.toInt(),
                    annotations = mapOf(
                        0 to listOf(
                            PageAnnotationMark(
                                listOf(RectF(0.1f, 0.1f, 0.3f, 0.2f)),
                                0xFFFFEB3B.toInt()
                            )
                        )
                    ),
                    onPageRendered = { rendered = it },
                    onLinkTapped = { _, _ -> },
                    onTextSelected = { _, _ -> },
                    onHighlightAdded = { _, _ -> }
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { rendered == 0 }
        assertEquals(0, rendered)

        disposeViewer(show)
        document.close()
        file.delete()
    }

    @Test
    fun stateNavigatesAndTracksTheCurrentPage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext

        val file = File(context.filesDir, "compose-state-sample.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }

        val document = BilanPDF.open(PdfiumEngine(context), DocumentSource.LocalFile(file))
        val state = BilanPdfViewerState()
        val show = mutableStateOf(true)
        var rendered = -1

        composeRule.setContent {
            if (show.value) {
                BilanPdfViewer(
                    document = document,
                    state = state,
                    onPageRendered = { rendered = it }
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { rendered == 0 }
        composeRule.waitUntil(timeoutMillis = 15_000) { state.isAttached }
        assertEquals(3, state.pageCount)
        assertEquals(0, state.currentPage)

        composeRule.runOnUiThread { state.goToPage(2) }
        composeRule.waitUntil(timeoutMillis = 15_000) { rendered == 2 }
        composeRule.waitForIdle()
        assertEquals(2, state.currentPage)

        composeRule.runOnUiThread {
            state.setFitMode(PageFitMode.WIDTH)
            state.setSnapEnabled(false)
            state.setPageNightMode(false)
            state.setSelectionMode(false)
            state.setMarkerColor(0xFFFF0000.toInt())
            state.setAnnotations(emptyMap())
            state.undoLastHighlight()
        }
        composeRule.waitForIdle()
        assertEquals(2, state.currentPage)

        disposeViewer(show)
        document.close()
        file.delete()
    }

    @Test
    fun rememberedDocumentOpensAndClosesWithTheComposition() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext

        val file = File(context.filesDir, "compose-remembered.pdf").apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
        val engine = PdfiumEngine(context)
        val show = mutableStateOf(true)
        var captured: BilanPdfDocument? = null
        var rendered = -1

        composeRule.setContent {
            if (show.value) {
                val document = rememberBilanPdfDocument(engine, DocumentSource.LocalFile(file))
                captured = document
                if (document != null) {
                    BilanPdfViewer(document = document, onPageRendered = { rendered = it })
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { rendered == 0 }
        val document = captured!!
        assertFalse(document.isClosed)

        disposeViewer(show)
        assertTrue(document.isClosed)
        file.delete()
    }

    @Test
    fun rememberedDocumentClosesPreviousWhenSourceChanges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val bytes = instrumentation.context.assets.open("sample.pdf").use { it.readBytes() }
        val firstFile = File(context.filesDir, "compose-remembered-a.pdf").apply {
            writeBytes(bytes)
        }
        val secondFile = File(context.filesDir, "compose-remembered-b.pdf").apply {
            writeBytes(bytes)
        }
        val engine = PdfiumEngine(context)
        val show = mutableStateOf(true)
        val source = mutableStateOf<DocumentSource>(DocumentSource.LocalFile(firstFile))
        var first: BilanPdfDocument? = null
        var second: BilanPdfDocument? = null

        composeRule.setContent {
            if (show.value) {
                val document = rememberBilanPdfDocument(engine, source.value)
                if (document != null) {
                    if (first == null) {
                        first = document
                    } else if (document !== first) {
                        second = document
                    }
                    BilanPdfViewer(document = document)
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { first != null }
        val initial = first!!
        assertFalse(initial.isClosed)
        composeRule.runOnUiThread {
            source.value = DocumentSource.LocalFile(secondFile)
        }
        composeRule.waitUntil(timeoutMillis = 15_000) {
            second != null && initial.isClosed
        }
        val replacement = second!!
        assertTrue(initial.isClosed)
        assertFalse(replacement.isClosed)

        disposeViewer(show)
        assertTrue(replacement.isClosed)
        firstFile.delete()
        secondFile.delete()
    }
}

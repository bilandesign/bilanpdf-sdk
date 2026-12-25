package com.bilandesgin.bilanpdf.compose

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BilanPdfDocumentViewModelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun sampleFile(name: String): File {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        return File(context.filesDir, name).apply {
            writeBytes(instrumentation.context.assets.open("sample.pdf").use { it.readBytes() })
        }
    }

    private fun viewModel(store: androidx.lifecycle.ViewModelStore): BilanPdfDocumentViewModel {
        val factory = viewModelFactory {
            initializer { BilanPdfDocumentViewModel() }
        }
        return ViewModelProvider(store, factory)[BilanPdfDocumentViewModel::class.java]
    }

    @Test
    fun hostOpensDocumentAndClearingViewModelClosesIt() {
        val file = sampleFile("viewmodel-sample.pdf")
        val engine = PdfiumEngine(context)
        val store = androidx.lifecycle.ViewModelStore()
        val model = viewModel(store)
        val show = mutableStateOf(true)
        var captured: BilanPdfDocument? = null
        var rendered = -1

        composeRule.setContent {
            if (show.value) {
                BilanPdfDocumentHost(
                    engine = engine,
                    source = DocumentSource.LocalFile(file),
                    viewModel = model,
                    content = { document, viewerState ->
                        captured = document
                        BilanPdfViewer(
                            document = document,
                            state = viewerState,
                            onPageRendered = { rendered = it }
                        )
                    }
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { rendered == 0 }
        composeRule.waitUntil(timeoutMillis = 15_000) {
            model.state.value is BilanPdfDocumentState.Ready
        }
        composeRule.waitUntil(timeoutMillis = 15_000) { model.viewerState.isAttached }
        assertEquals(3, model.viewerState.pageCount)

        val document = captured
        assertNotNull(document)
        assertFalse(document!!.isClosed)

        composeRule.runOnUiThread { show.value = false }
        composeRule.waitForIdle()
        // The ViewModel keeps the document open after its viewer is disposed.
        assertFalse(document.isClosed)

        store.clear()
        assertTrue(document.isClosed)
        assertEquals(BilanPdfDocumentState.Closed, model.state.value)
        file.delete()
    }

    @Test
    fun hostSwitchesDocumentAndClosesTheRetiredOne() {
        val firstFile = sampleFile("viewmodel-first.pdf")
        val secondFile = sampleFile("viewmodel-second.pdf")
        val engine = PdfiumEngine(context)
        val store = androidx.lifecycle.ViewModelStore()
        val model = viewModel(store)
        val show = mutableStateOf(true)
        val source = mutableStateOf<DocumentSource>(DocumentSource.LocalFile(firstFile))
        var first: BilanPdfDocument? = null
        var current: BilanPdfDocument? = null
        var rendered = -1

        composeRule.setContent {
            if (show.value) {
                BilanPdfDocumentHost(
                    engine = engine,
                    source = source.value,
                    viewModel = model,
                    content = { document, viewerState ->
                        current = document
                        if (first == null) first = document
                        BilanPdfViewer(
                            document = document,
                            state = viewerState,
                            onPageRendered = { rendered = it }
                        )
                    }
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { rendered == 0 }
        val firstDocument = first!!
        assertFalse(firstDocument.isClosed)

        composeRule.runOnUiThread {
            rendered = -1
            source.value = DocumentSource.LocalFile(secondFile)
        }
        composeRule.waitUntil(timeoutMillis = 15_000) {
            val ready = model.state.value as? BilanPdfDocumentState.Ready
            ready != null && ready.document !== firstDocument
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 15_000) { firstDocument.isClosed }

        val secondDocument = current!!
        assertTrue(secondDocument !== firstDocument)
        assertFalse(secondDocument.isClosed)

        composeRule.runOnUiThread { show.value = false }
        composeRule.waitForIdle()
        store.clear()
        assertTrue(secondDocument.isClosed)
        firstFile.delete()
        secondFile.delete()
    }

    @Test
    fun hostReportsOpenFailure() {
        val missing = File(context.filesDir, "does-not-exist-${System.nanoTime()}.pdf")
        val engine = PdfiumEngine(context)
        val store = androidx.lifecycle.ViewModelStore()
        val model = viewModel(store)
        var failure: Throwable? = null

        composeRule.setContent {
            BilanPdfDocumentHost(
                engine = engine,
                source = DocumentSource.LocalFile(missing),
                viewModel = model,
                onError = { failure = it }
            )
        }

        composeRule.waitUntil(timeoutMillis = 15_000) { failure != null }
        assertNotNull(failure)
        assertTrue(model.state.value is BilanPdfDocumentState.Failed)
        store.clear()
    }
}

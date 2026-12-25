package com.bilandesgin.bilanpdf.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.BilanPdfDocument
import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lifecycle of the document owned by [BilanPdfDocumentViewModel]. */
sealed interface BilanPdfDocumentState {
    /** No document has been requested yet. */
    data object Idle : BilanPdfDocumentState

    /** The document is being opened on the IO dispatcher. */
    data object Loading : BilanPdfDocumentState

    /** The document is open and ready to be rendered. */
    data class Ready(val document: BilanPdfDocument) : BilanPdfDocumentState

    /** Opening the document failed; the previous document (if any) is gone. */
    data class Failed(val error: Throwable) : BilanPdfDocumentState

    /** The document was closed explicitly or through [ViewModel.onCleared]. */
    data object Closed : BilanPdfDocumentState
}

/**
 * ViewModel that owns an open [BilanPdfDocument] across configuration changes
 * and closes it when its scope is cleared.
 *
 * [load] opens the document on the IO dispatcher and exposes progress through
 * [state]. A replaced document is kept until [closeRetired] runs (the bundled
 * [BilanPdfDocumentHost] calls it after the old viewer has left composition),
 * so the viewer is never attached to a closed document. [viewerState] survives
 * recompositions and configuration changes as well.
 */
class BilanPdfDocumentViewModel : ViewModel() {

    private val _state = MutableStateFlow<BilanPdfDocumentState>(BilanPdfDocumentState.Idle)
    val state: StateFlow<BilanPdfDocumentState> = _state.asStateFlow()

    /** Navigation and display controller shared with [BilanPdfViewer]. */
    val viewerState = BilanPdfViewerState()

    private var loadJob: Job? = null
    private var loadGeneration = 0L
    private var retired: BilanPdfDocument? = null
    private var loadedSource: DocumentSource? = null
    private var loadedPassword: String? = null

    /**
     * Opens [source] if it is not already the current document.
     *
     * Call from the main thread (for example inside `LaunchedEffect`). When a
     * different document is currently open, it is retired and closed by the
     * next [closeRetired] call or by [close].
     */
    fun load(engine: PdfEngine, source: DocumentSource, password: String? = null) {
        val current = _state.value
        if (current is BilanPdfDocumentState.Ready &&
            loadedSource == source &&
            loadedPassword == password
        ) {
            return
        }

        loadJob?.cancel()
        val generation = ++loadGeneration
        (current as? BilanPdfDocumentState.Ready)?.document?.let { previous ->
            retired?.close()
            retired = previous
        }
        loadedSource = null
        loadedPassword = null
        _state.value = BilanPdfDocumentState.Loading

        loadJob = viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO + NonCancellable) {
                    BilanPDF.open(engine, source, password)
                }
            }
            if (generation != loadGeneration) {
                result.getOrNull()?.close()
                return@launch
            }
            result.fold(
                onSuccess = { document ->
                    loadedSource = source
                    loadedPassword = password
                    _state.value = BilanPdfDocumentState.Ready(document)
                },
                onFailure = { error ->
                    if (error is CancellationException) return@launch
                    _state.value = BilanPdfDocumentState.Failed(error)
                }
            )
        }
    }

    /**
     * Closes a document that was replaced by [load]. Call it after the old
     * viewer has left composition; [BilanPdfDocumentHost] does this in a
     * `LaunchedEffect` keyed on [state].
     */
    fun closeRetired() {
        retired?.close()
        retired = null
    }

    /** Closes the current document immediately and moves to [BilanPdfDocumentState.Closed]. */
    fun close() {
        loadJob?.cancel()
        loadJob = null
        loadGeneration++
        val current = (_state.value as? BilanPdfDocumentState.Ready)?.document
        loadedSource = null
        loadedPassword = null
        _state.value = BilanPdfDocumentState.Closed
        closeRetired()
        current?.close()
    }

    override fun onCleared() {
        close()
    }
}

/**
 * Lifecycle-aware host that opens [source] through [BilanPdfDocumentViewModel]
 * and renders it with [BilanPdfViewer] by default.
 *
 * The document is opened once per source and survives configuration changes;
 * it is released and closed when the ViewModel is cleared (or when the caller
 * closes it). [content] can replace the default viewer with custom UI, for
 * example a toolbar plus `BilanPdfViewer(document, state = viewerState)`.
 *
 * @param onLoading shown while the document opens; nothing by default.
 * @param onError shown when opening fails; nothing by default.
 * @param content receives the open document and the retained viewer state.
 */
@Composable
fun BilanPdfDocumentHost(
    engine: PdfEngine,
    source: DocumentSource,
    modifier: Modifier = Modifier,
    password: String? = null,
    viewModel: BilanPdfDocumentViewModel = viewModel(),
    onLoading: @Composable () -> Unit = {},
    onError: @Composable (Throwable) -> Unit = {},
    content: @Composable (BilanPdfDocument, BilanPdfViewerState) -> Unit = { document, viewerState ->
        BilanPdfViewer(
            document = document,
            modifier = modifier,
            state = viewerState
        )
    }
) {
    LaunchedEffect(viewModel, engine, source, password) {
        viewModel.load(engine, source, password)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        viewModel.closeRetired()
    }

    when (val current = state) {
        is BilanPdfDocumentState.Ready -> content(current.document, viewModel.viewerState)
        is BilanPdfDocumentState.Failed -> onError(current.error)
        BilanPdfDocumentState.Loading -> onLoading()
        BilanPdfDocumentState.Idle,
        BilanPdfDocumentState.Closed -> Unit
    }
}

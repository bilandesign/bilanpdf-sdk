package com.bilandesgin.bilanpdf.compose

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.bilandesgin.bilanpdf.storage.BilanPdfDatabase
import kotlinx.coroutines.CancellationException

/**
 * Compose state for one asynchronous SDK operation.
 *
 * Use [run] from a coroutine to run a suspend operation and automatically
 * track [isRunning], the last [result] and any [error]:
 *
 * ```kotlin
 * val extract = rememberBilanPdfOperationState<String>()
 * val scope = rememberCoroutineScope()
 * Button(onClick = { scope.launch { extract.run { kit.tools.extractText(uri) } } }) { ... }
 * ```
 */
@Stable
class BilanPdfOperationState<T> {

    var isRunning by mutableStateOf(false)
        private set

    var result: T? by mutableStateOf(null)
        private set

    var error: Throwable? by mutableStateOf(null)
        private set

    /**
     * Runs [block] and tracks its outcome. Cancellation is rethrown so
     * structured concurrency keeps working; other exceptions are stored in
     * [error] and the method returns null.
     */
    suspend fun run(block: suspend () -> T): T? {
        isRunning = true
        error = null
        return try {
            val value = block()
            result = value
            value
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            error = t
            null
        } finally {
            isRunning = false
        }
    }

    /** Clears [result] and [error] (for example before a new document). */
    fun reset() {
        result = null
        error = null
    }
}

/** Remembers a [BilanPdfOperationState] across recompositions. */
@Composable
fun <T> rememberBilanPdfOperationState(): BilanPdfOperationState<T> =
    remember { BilanPdfOperationState() }

/**
 * One entry point for all Compose-facing SDK operations.
 *
 * The individual facades ([tools], [storage], [ocr], [signing], [export]) can
 * also be created on their own; the kit only groups them with a shared
 * [BilanPdfDatabase]. The caller owns [database] and must close it.
 */
class BilanPdfComposeKit(
    context: Context,
    val database: BilanPdfDatabase
) {
    private val appContext = context.applicationContext

    val tools = BilanPdfComposeTools(appContext)
    val storage = BilanPdfComposeStorage(appContext, database)
    val ocr = BilanPdfComposeOcr(appContext)
    val signing = BilanPdfComposeSigning()
    val export = BilanPdfComposeExport(appContext)
}

/**
 * Remembers a [BilanPdfComposeKit] backed by the default Room database, and
 * closes that database when the composition leaves.
 */
@Composable
fun rememberBilanPdfComposeKit(
    databaseName: String = BilanPdfDatabase.DEFAULT_NAME
): BilanPdfComposeKit {
    val context = LocalContext.current.applicationContext
    val database = remember(databaseName) { BilanPdfDatabase.build(context, databaseName) }
    DisposableEffect(database) {
        onDispose { database.close() }
    }
    return remember(database) { BilanPdfComposeKit(context, database) }
}

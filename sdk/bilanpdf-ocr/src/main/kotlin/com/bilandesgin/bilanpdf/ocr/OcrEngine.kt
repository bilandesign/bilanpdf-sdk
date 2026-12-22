package com.bilandesgin.bilanpdf.ocr

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pluggable text-recognition engine. Implementations are not required to be thread-safe. */
interface OcrEngine : AutoCloseable {
    /** Active language string such as `ara+eng`. */
    val language: String

    /** Recognizes visible text in [bitmap]. The bitmap remains owned by the caller. */
    fun recognize(bitmap: Bitmap): OcrResult

    override fun close()
}

/** Runs [OcrEngine.recognize] off the main thread. */
suspend fun OcrEngine.recognizeSuspend(
    bitmap: Bitmap,
    dispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default
): OcrResult = withContext(dispatcher) { recognize(bitmap) }

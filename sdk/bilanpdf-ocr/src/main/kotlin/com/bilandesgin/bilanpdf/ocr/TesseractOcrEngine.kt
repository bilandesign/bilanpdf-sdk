package com.bilandesgin.bilanpdf.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * On-device OCR backed by Tesseract4Android 4.9 (Tesseract 5.5, 16 KB
 * compatible since 4.8).
 *
 * The engine is single-instance and synchronizes all calls because
 * TessBaseAPI is not thread-safe; use [recognizeSuspend] from coroutines.
 * Bundled trained data: Arabic and English. Other languages are supported by
 * passing a custom [tessdataDir] that already contains `<lang>.traineddata`.
 */
class TesseractOcrEngine @JvmOverloads constructor(
    context: Context,
    languages: List<String> = Tessdata.BUNDLED_LANGUAGES,
    private val tessdataDir: File = Tessdata.defaultDir(context)
) : OcrEngine {

    private val appContext = context.applicationContext
    private val normalizedLanguages = Tessdata.normalizeLanguages(languages)
    private val lock = Any()
    private var api: TessBaseAPI? = null
    private var closed = false

    override val language: String get() = normalizedLanguages.joinToString("+")

    /** Languages requested for this engine, in order. */
    val languages: List<String> get() = normalizedLanguages

    override fun recognize(bitmap: Bitmap): OcrResult = synchronized(lock) {
        if (closed) throw OcrException("OCR engine is closed")
        if (bitmap.isRecycled) throw OcrException("Bitmap is recycled")
        try {
            val engine = ensureApi()
            engine.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            engine.setImage(bitmap)
            val text = engine.getUTF8Text()?.trim().orEmpty()
            val lines = collectLines(engine)
            val mean = engine.meanConfidence().coerceIn(0, 100) / 100f
            OcrResult(
                text = text,
                lines = lines,
                language = language,
                meanConfidence = mean
            )
        } catch (e: OcrException) {
            throw e
        } catch (t: Throwable) {
            throw OcrException("OCR failed: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            api?.let { engine ->
                try {
                    engine.recycle()
                } catch (_: Throwable) {
                    // Native cleanup errors must not mask close().
                }
            }
            api = null
        }
    }

    private fun ensureApi(): TessBaseAPI {
        api?.let { return it }
        Tessdata.install(appContext, normalizedLanguages, tessdataDir)
        val datapath = tessdataDir.parentFile?.absolutePath
            ?: throw OcrException("OCR data directory has no parent: ${tessdataDir.absolutePath}")
        val engine = TessBaseAPI()
        val initialized = try {
            engine.init(datapath, language)
        } catch (t: Throwable) {
            engine.recycle()
            throw OcrException("Failed to load Tesseract for $language", t)
        }
        if (!initialized) {
            try {
                engine.recycle()
            } catch (_: Throwable) {
            }
            throw OcrException("Failed to initialize Tesseract for $language")
        }
        api = engine
        return engine
    }

    private fun collectLines(engine: TessBaseAPI): List<OcrLine> {
        val iterator = engine.resultIterator ?: return emptyList()
        val lines = mutableListOf<OcrLine>()
        var words = mutableListOf<OcrWord>()
        try {
            iterator.begin()
            do {
                val wordText = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim().orEmpty()
                if (wordText.isNotEmpty()) {
                    val rect = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    val box = if (rect == null) {
                        OcrRect.EMPTY
                    } else {
                        OcrRect(rect.left, rect.top, rect.right, rect.bottom)
                    }
                    val confidence = (iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD) / 100f)
                        .coerceIn(0f, 1f)
                    words.add(OcrWord(wordText, box, confidence))
                }
                val endsLine = iterator.isAtFinalElement(
                    TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE,
                    TessBaseAPI.PageIteratorLevel.RIL_WORD
                ) || iterator.isAtFinalElement(
                    TessBaseAPI.PageIteratorLevel.RIL_BLOCK,
                    TessBaseAPI.PageIteratorLevel.RIL_WORD
                )
                if (endsLine && words.isNotEmpty()) {
                    lines.add(OcrLine.fromWords(words))
                    words = mutableListOf()
                }
            } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            if (words.isNotEmpty()) lines.add(OcrLine.fromWords(words))
        } finally {
            try {
                iterator.delete()
            } catch (_: Throwable) {
            }
        }
        return lines
    }
}

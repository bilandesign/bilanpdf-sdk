package com.bilandesign.bilanpdf.engine.pdfium

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.CorruptPdfException
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.bilandesign.bilanpdf.engine.BitmapRenderResult
import com.bilandesign.bilanpdf.engine.PdfBookmark
import com.bilandesign.bilanpdf.engine.PdfDocumentHandle
import com.bilandesign.bilanpdf.engine.PdfEngine
import com.bilandesign.bilanpdf.engine.PdfLink
import com.bilandesign.bilanpdf.engine.PdfMetadata
import com.bilandesign.bilanpdf.engine.PdfPageInfo
import com.bilandesign.bilanpdf.engine.RenderOptions
import com.bilandesign.bilanpdf.engine.RenderResult
import com.bilandesign.bilanpdf.source.DocumentSource
import com.bilandesign.bilanpdf.source.PdfStructureValidator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * [PdfEngine] backed by Android's built-in [PdfRenderer] (the OS PDFium
 * build) with PDFBox for metadata, links, outline and decryption.
 *
 * This is an opt-in alternative to [PdfiumEngine] for documents where the
 * bundled `pdfium-android` binary misses fonts or fails: it avoids the bundled
 * `libmodpdfium`/`libmodpng`/`libmodft2` and uses the OS-maintained PDFium
 * (with Android's system fonts under `/system/fonts`). Rendering is limited by
 * `PdfRenderer`: annotations follow the platform renderer, region rendering is
 * done with a scale/translate matrix, and metadata/links/outline come from
 * PDFBox. The default SDK/compat engine remains [PdfiumEngine].
 */
class AndroidPdfRendererEngine(context: Context) : PdfEngine {

    private val appContext = context.applicationContext

    init {
        PDFBoxResourceLoader.init(appContext)
    }

    override fun open(source: DocumentSource, password: String?): PdfDocumentHandle {
        val (file, ownedFile) = materialize(source)
        var ownedRenderFile: File? = null
        var pdfDocument: PDDocument? = null
        try {
            checkStructure(file)
            pdfDocument = try {
                PDDocument.load(
                    file,
                    password ?: "",
                    MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY)
                )
            } catch (e: InvalidPasswordException) {
                throw DocumentPasswordException("The PDF requires a password", e)
            } catch (e: IOException) {
                throw BilanPdfException("Cannot open PDF: $file", e)
            }

            val renderFile = if (pdfDocument.isEncrypted) {
                val decrypted = newTempFile()
                ownedRenderFile = decrypted
                try {
                    pdfDocument.setAllSecurityToBeRemoved(true)
                    pdfDocument.save(decrypted)
                } catch (e: Exception) {
                    throw BilanPdfException("Cannot prepare encrypted PDF for PdfRenderer", e)
                }
                decrypted
            } else {
                file
            }

            val descriptor = try {
                ParcelFileDescriptor.open(renderFile, ParcelFileDescriptor.MODE_READ_ONLY)
            } catch (e: IOException) {
                throw BilanPdfException("Cannot open PDF descriptor: $renderFile", e)
            }
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (e: Exception) {
                runCatching { descriptor.close() }
                throw BilanPdfException("Android PdfRenderer cannot open document", e)
            }
            val ownedFiles = ArrayList<File>()
            if (ownedFile) ownedFiles.add(file)
            ownedRenderFile?.let { ownedFiles.add(it) }
            return AndroidPdfRendererHandle(
                renderer = renderer,
                descriptor = descriptor,
                pdfDocument = pdfDocument,
                ownedFiles = ownedFiles,
                engine = this
            )
        } catch (e: Throwable) {
            ownedRenderFile?.delete()
            if (ownedFile) file.delete()
            runCatching { pdfDocument?.close() }
            throw e
        }
    }

    private fun materialize(source: DocumentSource): Pair<File, Boolean> = when (source) {
        is DocumentSource.LocalFile -> {
            if (!source.file.isFile) {
                throw BilanPdfException("File does not exist: ${source.file}")
            }
            source.file to false
        }
        is DocumentSource.Bytes -> {
            val file = newTempFile()
            try {
                FileOutputStream(file).use { it.write(source.data) }
            } catch (e: IOException) {
                file.delete()
                throw BilanPdfException("Cannot write PDF bytes to cache", e)
            }
            file to true
        }
        is DocumentSource.Asset -> {
            val file = newTempFile()
            try {
                appContext.assets.open(source.path).use { input ->
                    FileOutputStream(file).use { input.copyTo(it) }
                }
            } catch (e: Exception) {
                file.delete()
                throw BilanPdfException("Cannot open asset: ${source.path}", e)
            }
            file to true
        }
        is DocumentSource.ContentUri -> {
            val file = newTempFile()
            try {
                val input = appContext.contentResolver.openInputStream(source.uri)
                    ?: throw BilanPdfException("Provider returned null stream for ${source.uri}")
                input.use { stream -> FileOutputStream(file).use { stream.copyTo(it) } }
            } catch (e: BilanPdfException) {
                file.delete()
                throw e
            } catch (e: Exception) {
                file.delete()
                throw BilanPdfException("Cannot copy URI to cache: ${source.uri}", e)
            }
            file to true
        }
        is DocumentSource.RemoteUrl -> {
            val existing = source.cacheFile?.takeIf { it.isFile && it.length() > 0 }
            if (existing != null) {
                existing to false
            } else {
                val cacheFile = source.cacheFile
                val target = cacheFile ?: newTempFile()
                try {
                    download(source, target)
                } catch (t: Throwable) {
                    if (cacheFile == null) target.delete()
                    throw t
                }
                target to (cacheFile == null)
            }
        }
    }

    private fun download(source: DocumentSource.RemoteUrl, target: File): File {
        target.parentFile?.mkdirs()
        val connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = source.connectTimeoutMs
            readTimeout = source.readTimeoutMs
            instanceFollowRedirects = true
            source.headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw BilanPdfException("Remote PDF request failed with HTTP $code for ${source.url}")
            }
            val declared = connection.contentLengthLong
            if (declared > source.maxBytes) {
                throw BilanPdfException(
                    "Remote PDF exceeds the ${source.maxBytes}-byte limit: $declared bytes"
                )
            }
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > source.maxBytes) {
                            throw BilanPdfException(
                                "Remote PDF exceeds the ${source.maxBytes}-byte limit"
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            return target
        } catch (e: BilanPdfException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            target.delete()
            throw BilanPdfException("Failed to download remote PDF: ${source.url}", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun checkStructure(file: File) {
        val report = try {
            PdfStructureValidator.validate(file)
        } catch (e: IOException) {
            throw BilanPdfException("Cannot read document: $file", e)
        }
        if (report.isFatal) {
            throw CorruptPdfException(
                "Input is not a readable PDF (${report.fatalIssues.joinToString()}): $file"
            )
        }
    }

    private fun newTempFile(): File =
        File.createTempFile("bilanpdf-pdfrenderer-", ".pdf", appContext.cacheDir)

    internal companion object {
        const val MAX_MAIN_MEMORY = 32L * 1024 * 1024
    }
}

private class AndroidPdfRendererHandle(
    private val renderer: PdfRenderer,
    private val descriptor: ParcelFileDescriptor,
    private val pdfDocument: PDDocument,
    private val ownedFiles: List<File>,
    private val engine: AndroidPdfRendererEngine
) : PdfDocumentHandle {

    private var closed = false

    /** Used only when the caller asks to hide annotations (`PdfRenderer` cannot toggle them). */
    private val noAnnotationsRenderer by lazy {
        PDFRenderer(pdfDocument).apply {
            setAnnotationsFilter { false }
        }
    }

    override val pageCount: Int
        get() = if (closed) 0 else renderer.pageCount

    override fun pageInfo(pageIndex: Int): PdfPageInfo {
        ensureOpen()
        return withPage(pageIndex) { page ->
            if (page.width <= 0 || page.height <= 0) {
                throw BilanPdfException(
                    "Invalid geometry for page $pageIndex: ${page.width}x${page.height}"
                )
            }
            val rotation = runCatching { pdfDocument.getPage(pageIndex).rotation }
                .getOrDefault(0)
            PdfPageInfo(
                index = pageIndex,
                widthPoints = page.width.toFloat(),
                heightPoints = page.height.toFloat(),
                rotation = rotation
            )
        }
    }

    override fun renderPage(pageIndex: Int, options: RenderOptions): RenderResult {
        ensureOpen()
        val region = options.region
        val bitmapWidth = region?.width ?: options.width
        val bitmapHeight = region?.height ?: options.height
        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(options.backgroundColor)
            val started = SystemClock.elapsedRealtime()
            if (options.renderAnnotations) {
                withPage(pageIndex) { page ->
                    if (page.width <= 0 || page.height <= 0) {
                        throw BilanPdfException(
                            "Invalid geometry for page $pageIndex: ${page.width}x${page.height}"
                        )
                    }
                    val matrix = Matrix()
                    matrix.setScale(
                        options.width.toFloat() / page.width.toFloat(),
                        options.height.toFloat() / page.height.toFloat()
                    )
                    matrix.postTranslate(
                        -(region?.left ?: 0).toFloat(),
                        -(region?.top ?: 0).toFloat()
                    )
                    page.render(
                        bitmap,
                        null,
                        matrix,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )
                }
            } else {
                renderWithoutAnnotations(pageIndex, options, bitmap)
            }
            return BitmapRenderResult(bitmap, SystemClock.elapsedRealtime() - started)
        } catch (t: Throwable) {
            bitmap.recycle()
            throw t
        }
    }

    /**
     * `PdfRenderer` always draws annotations, so `renderAnnotations=false` falls back
     * to PDFBox's renderer with an annotation filter that rejects every annotation.
     * CropBox, rotation and region offsets are mapped to the requested bitmap size.
     */
    private fun renderWithoutAnnotations(
        pageIndex: Int,
        options: RenderOptions,
        bitmap: Bitmap
    ) {
        val page = pdfDocument.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox
            ?: throw BilanPdfException("Page $pageIndex has no page box")
        if (box.width <= 0f || box.height <= 0f) {
            throw BilanPdfException(
                "Invalid geometry for page $pageIndex: ${box.width}x${box.height}"
            )
        }
        val rotation = ((page.rotation % 360) + 360) % 360
        val scaleX: Float
        val scaleY: Float
        if (rotation == 90 || rotation == 270) {
            scaleX = options.height.toFloat() / box.width
            scaleY = options.width.toFloat() / box.height
        } else {
            scaleX = options.width.toFloat() / box.width
            scaleY = options.height.toFloat() / box.height
        }
        val region = options.region
        val canvas = Canvas(bitmap)
        canvas.translate(
            -(region?.left ?: 0).toFloat(),
            -(region?.top ?: 0).toFloat()
        )
        val paint = Paint().apply {
            color = options.backgroundColor
            style = Paint.Style.FILL
            isFilterBitmap = true
            isAntiAlias = true
        }
        noAnnotationsRenderer.renderPageToGraphics(
            pageIndex,
            paint,
            canvas,
            scaleX,
            scaleY
        )
    }

    override fun metadata(): PdfMetadata {
        ensureOpen()
        val info = pdfDocument.documentInformation
        return PdfMetadata(
            title = info.title?.takeIf { it.isNotBlank() },
            author = info.author?.takeIf { it.isNotBlank() },
            subject = info.subject?.takeIf { it.isNotBlank() },
            keywords = info.keywords?.takeIf { it.isNotBlank() },
            creator = info.creator?.takeIf { it.isNotBlank() },
            producer = info.producer?.takeIf { it.isNotBlank() },
            creationDate = info.cosObject
                .getString(com.tom_roush.pdfbox.cos.COSName.CREATION_DATE)
                ?.takeIf { it.isNotBlank() },
            modificationDate = info.cosObject
                .getString(com.tom_roush.pdfbox.cos.COSName.MOD_DATE)
                ?.takeIf { it.isNotBlank() }
        )
    }

    override fun links(pageIndex: Int): List<PdfLink> {
        ensureOpen()
        val page = runCatching { pdfDocument.getPage(pageIndex) }.getOrNull() ?: return emptyList()
        val box = page.cropBox ?: page.mediaBox ?: return emptyList()
        if (box.width <= 0f || box.height <= 0f) return emptyList()
        val rotation = page.rotation
        val result = ArrayList<PdfLink>()
        try {
            for (annotation in page.annotations) {
                if (annotation !is PDAnnotationLink) continue
                val rect = annotation.rectangle ?: continue
                var uri: String? = null
                var destPage: Int? = null
                val action = annotation.action
                if (action is PDActionURI) {
                    uri = action.uri
                } else if (action is PDActionGoTo) {
                    destPage = pageIndexFor(pdfDocument, action.destination)
                } else {
                    destPage = pageIndexFor(pdfDocument, annotation.destination)
                }
                val normalized = normalizeLinkRect(rect, box, rotation) ?: continue
                result.add(
                    PdfLink(
                        left = normalized[0],
                        top = normalized[1],
                        right = normalized[2],
                        bottom = normalized[3],
                        pageIndex = destPage,
                        uri = uri
                    )
                )
            }
        } catch (_: Exception) {
            // A malformed annotation must not fail the whole page.
        }
        return result
    }

    override fun tableOfContents(): List<PdfBookmark> {
        ensureOpen()
        val outline = pdfDocument.documentCatalog.documentOutline ?: return emptyList()
        return childrenOf(outline.firstChild)
    }

    private fun childrenOf(first: PDOutlineItem?): List<PdfBookmark> {
        val result = ArrayList<PdfBookmark>()
        var child = first
        while (child != null) {
            val page = runCatching { child.findDestinationPage(pdfDocument) }.getOrNull()
            val pageIndex = if (page != null) pdfDocument.pages.indexOf(page) else -1
            result.add(
                PdfBookmark(
                    title = child.title ?: "",
                    pageIndex = pageIndex,
                    children = childrenOf(child.firstChild)
                )
            )
            child = child.nextSibling
        }
        return result
    }

    private fun pageIndexFor(document: PDDocument, destination: Any?): Int? {
        val dest = destination as? com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
            ?: return null
        val pageDestination: PDPageDestination = when (dest) {
            is PDNamedDestination -> document.documentCatalog.findNamedDestinationPage(dest)
            is PDPageDestination -> dest
            else -> null
        } ?: return null
        val page = pageDestination.page ?: return null
        return document.pages.indexOf(page).takeIf { it >= 0 }
    }

    private fun normalizeLinkRect(
        rect: PDRectangle,
        box: PDRectangle,
        rotation: Int
    ): FloatArray? {
        var left = ((rect.lowerLeftX - box.lowerLeftX) / box.width).coerceIn(0f, 1f)
        var right = ((rect.upperRightX - box.lowerLeftX) / box.width).coerceIn(0f, 1f)
        var top = (1f - (rect.upperRightY - box.lowerLeftY) / box.height).coerceIn(0f, 1f)
        var bottom = (1f - (rect.lowerLeftY - box.lowerLeftY) / box.height).coerceIn(0f, 1f)
        if (left > right) {
            val temp = left
            left = right
            right = temp
        }
        if (top > bottom) {
            val temp = top
            top = bottom
            bottom = temp
        }
        when (((rotation % 360) + 360) % 360) {
            90 -> {
                val newLeft = 1f - bottom
                val newRight = 1f - top
                val newTop = left
                val newBottom = right
                left = newLeft
                right = newRight
                top = newTop
                bottom = newBottom
            }
            180 -> {
                val newLeft = 1f - right
                val newRight = 1f - left
                val newTop = 1f - bottom
                val newBottom = 1f - top
                left = newLeft
                right = newRight
                top = newTop
                bottom = newBottom
            }
            270 -> {
                val newLeft = top
                val newRight = bottom
                val newTop = 1f - right
                val newBottom = 1f - left
                left = newLeft
                right = newRight
                top = newTop
                bottom = newBottom
            }
        }
        return if (right > left && bottom > top) {
            floatArrayOf(left, top, right, bottom)
        } else {
            null
        }
    }

    private fun <T> withPage(pageIndex: Int, block: (PdfRenderer.Page) -> T): T {
        val page = try {
            renderer.openPage(pageIndex)
        } catch (e: Exception) {
            throw BilanPdfException("Cannot open page $pageIndex", e)
        }
        try {
            return block(page)
        } finally {
            runCatching { page.close() }
        }
    }

    private fun ensureOpen() {
        if (closed) {
            throw com.bilandesign.bilanpdf.DocumentClosedException()
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
        runCatching { pdfDocument.close() }
        for (file in ownedFiles) {
            runCatching { file.delete() }
        }
    }
}

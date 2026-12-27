package com.github.barteksc.pdfviewer.source

import android.content.Context
import android.os.ParcelFileDescriptor
import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.source.DocumentSource as BilanSource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Additive (non-legacy) URL source: legacy AndroidPdfViewer has no URL
 * loading API, so this maps to BilanPDF's [BilanSource.RemoteUrl], which
 * downloads with timeouts/size limits on the engine's worker thread.
 * Preferred entry point is `PDFView.fromUrl(...)`.
 */
class UrlSource(private val url: String) : DocumentSource, BilanBackedSource {

    override fun toBilanSource(context: Context): BilanSource = BilanSource.RemoteUrl(url)

    @Throws(IOException::class)
    override fun createDocument(
        context: Context,
        core: PdfiumCore,
        password: String?
    ): PdfDocument {
        val target = File.createTempFile("bilanpdf-url-", ".pdf", context.cacheDir)
        try {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = BilanSource.RemoteUrl.DEFAULT_CONNECT_TIMEOUT_MS
                readTimeout = BilanSource.RemoteUrl.DEFAULT_READ_TIMEOUT_MS
                instanceFollowRedirects = true
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IOException("Remote PDF request failed with HTTP $code for $url")
                }
                connection.inputStream.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            } finally {
                connection.disconnect()
            }
            val descriptor = ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                return core.newDocument(descriptor, password)
            } finally {
                descriptor.close()
            }
        } catch (e: IOException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            target.delete()
            throw BilanPdfException("Failed to download remote PDF: $url", e)
        }
    }
}

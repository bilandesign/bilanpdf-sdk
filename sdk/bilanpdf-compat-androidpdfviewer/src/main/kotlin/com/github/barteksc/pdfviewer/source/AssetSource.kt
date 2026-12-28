package com.github.barteksc.pdfviewer.source

import android.content.Context
import com.bilandesign.bilanpdf.source.DocumentSource as BilanSource
import com.shockwave.pdfium.PdfDocument
import com.shockwave.pdfium.PdfiumCore
import java.io.File
import java.io.IOException

/** Legacy asset source, backed by [BilanSource.Asset] when used with `PDFView.fromSource`. */
open class AssetSource(private val assetName: String) : DocumentSource, BilanBackedSource {

    override fun toBilanSource(context: Context): BilanSource = BilanSource.Asset(assetName)

    @Throws(IOException::class)
    override fun createDocument(
        context: Context,
        core: PdfiumCore,
        password: String?
    ): PdfDocument {
        val file = copyAssetToCache(context, assetName)
        val descriptor = android.os.ParcelFileDescriptor.open(
            file,
            android.os.ParcelFileDescriptor.MODE_READ_ONLY
        )
        return try {
            core.newDocument(descriptor, password)
        } catch (t: Throwable) {
            runCatching { descriptor.close() }
            throw t
        }
    }

    private fun copyAssetToCache(context: Context, assetName: String): File {
        val target = File(context.cacheDir, "legacy-asset-${assetName.hashCode()}.pdf")
        context.assets.open(assetName).use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target
    }
}

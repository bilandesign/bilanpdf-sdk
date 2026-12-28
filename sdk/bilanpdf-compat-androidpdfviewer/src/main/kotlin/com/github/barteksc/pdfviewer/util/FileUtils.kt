package com.github.barteksc.pdfviewer.util

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** Legacy AndroidPdfViewer file helpers. */
class FileUtils private constructor() {
    companion object {
        @JvmStatic
        @Throws(IOException::class)
        fun fileFromAsset(context: Context, assetName: String): File {
            val outFile = File(context.cacheDir, "$assetName-pdfview.pdf")
            if (assetName.contains("/")) outFile.parentFile?.mkdirs()
            copy(context.assets.open(assetName), outFile)
            return outFile
        }

        @JvmStatic
        @Throws(IOException::class)
        fun copy(inputStream: InputStream, output: File) {
            try {
                FileOutputStream(output).use { outputStream ->
                    val bytes = ByteArray(1024)
                    while (true) {
                        val read = inputStream.read(bytes)
                        if (read == -1) break
                        outputStream.write(bytes, 0, read)
                    }
                }
            } finally {
                inputStream.close()
            }
        }
    }
}

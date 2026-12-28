package com.github.barteksc.pdfviewer.util

import android.content.Context
import android.util.TypedValue
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Legacy AndroidPdfViewer utility functions. */
class Util private constructor() {
    companion object {
        private const val DEFAULT_BUFFER_SIZE = 1024 * 4

        @JvmStatic
        fun getDP(context: Context, dp: Int): Int =
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp.toFloat(),
                context.resources.displayMetrics
            ).toInt()

        @JvmStatic
        @Throws(IOException::class)
        fun toByteArray(inputStream: InputStream): ByteArray {
            val os = ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val n = inputStream.read(buffer)
                if (n == -1) break
                os.write(buffer, 0, n)
            }
            return os.toByteArray()
        }
    }
}

package com.bilandesgin.bilanpdf.search

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfBoxTextPositionExtractorTest {

    @Test
    fun extractsNormalizedRunsFromTheArabicPdf() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File(context.filesDir, "positions.pdf").apply {
            writeBytes(
                instrumentation.context.assets.open("arabic-test.pdf")
                    .use { it.readBytes() }
            )
        }

        try {
            val layer = PdfBoxTextPositionExtractor(context)
                .extractPage(Uri.fromFile(file), 0)

            assertTrue(layer.widthPoints > 0f)
            assertTrue(layer.heightPoints > 0f)
            assertTrue(layer.runs.isNotEmpty())

            layer.runs.forEach {
                assertTrue(it.left in 0f..1f)
                assertTrue(it.top in 0f..1f)
                assertTrue(it.right in 0f..1f)
                assertTrue(it.bottom in 0f..1f)
                assertTrue(it.right > it.left)
                assertTrue(it.bottom > it.top)
            }
        } finally {
            file.delete()
        }
    }
}

package com.bilandesgin.bilanpdf.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrModelsTest {

    @Test
    fun `union encloses both boxes`() {
        val a = OcrRect(10, 20, 30, 40)
        val b = OcrRect(25, 5, 50, 22)
        assertEquals(OcrRect(10, 5, 50, 40), a.union(b))
        assertEquals(20, a.width)
        assertEquals(20, a.height)
    }

    @Test
    fun `line drops blank words and aggregates box and confidence`() {
        val line = OcrLine.fromWords(
            listOf(
                OcrWord("Hello", OcrRect(0, 0, 40, 20), 0.9f),
                OcrWord("   ", OcrRect(40, 0, 45, 20), 0.1f),
                OcrWord("World", OcrRect(45, 2, 100, 24), 0.7f)
            )
        )
        assertEquals("Hello World", line.text)
        assertEquals(OcrRect(0, 0, 100, 24), line.boundingBox)
        assertEquals(0.8f, line.confidence, 0.0001f)
    }

    @Test
    fun `normalizes bundled languages`() {
        assertEquals(listOf("ara", "eng"), Tessdata.normalizeLanguages(listOf(" ARA ", "eng", "ara")))
        assertEquals(listOf("ara", "eng"), Tessdata.BUNDLED_LANGUAGES)
    }

    @Test(expected = OcrException::class)
    fun `rejects path traversal in language codes`() {
        Tessdata.normalizeLanguages(listOf("../eng"))
    }

    @Test
    fun `empty engine result is reported as empty`() {
        assertTrue(OcrResult("", emptyList(), "ara+eng", 0f).isEmpty)
        assertFalse(OcrResult("hi", emptyList(), "ara+eng", 0.5f).isEmpty)
    }
}

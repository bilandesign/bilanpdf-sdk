package com.bilandesgin.bilanpdf.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSnippetTest {

    @Test
    fun `keeps a short text unchanged`() {
        assertEquals("نص قصير", SearchSnippet.around("نص قصير", "نص", 40))
    }

    @Test
    fun `centers the excerpt on the first match`() {
        val text = "أ".repeat(50) + " العلم نور " + "ب".repeat(50)

        val snippet = SearchSnippet.around(text, "العلم", 30)

        assertTrue(snippet.contains("العلم"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
    }

    @Test
    fun `collapses whitespace`() {
        assertEquals("a b c", SearchSnippet.around("  a \n\t b   c ", "b", 40))
    }

    @Test
    fun `falls back to the beginning when the query is not found`() {
        val text = "ب".repeat(100)

        val snippet = SearchSnippet.around(text, "غير موجود", 20)

        assertEquals("ب".repeat(20), snippet)
    }

    @Test
    fun `handles empty text`() {
        assertEquals("", SearchSnippet.around("", "query", 20))
    }
}

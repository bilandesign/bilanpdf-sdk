package com.bilandesign.bilanpdf.search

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

    @Test
    fun `finds Arabic words that carry diacritics and keeps them in the excerpt`() {
        val text = "ب".repeat(50) + " العِلْم نور " + "ب".repeat(50)

        val snippet = SearchSnippet.around(text, "العلم", 30)

        assertTrue("expected match in '$snippet'", snippet.contains("العِلْم"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
    }

    @Test
    fun `matches folded Latin accents and expansions`() {
        val accented = "x".repeat(50) + " École " + "y".repeat(50)
        val accentedSnippet = SearchSnippet.around(accented, "ecole", 30)
        assertTrue("expected École in '$accentedSnippet'", accentedSnippet.contains("École"))

        val expanded = "x".repeat(50) + " Straße " + "y".repeat(50)
        val expandedSnippet = SearchSnippet.around(expanded, "strasse", 30)
        assertTrue("expected Straße in '$expandedSnippet'", expandedSnippet.contains("Straße"))
    }

    @Test
    fun `matches alef and ta marbuta variants while preserving original text`() {
        val text = "ب".repeat(50) + " الإجابة " + "ب".repeat(50)

        val snippet = SearchSnippet.around(text, "الاجابه", 30)

        assertTrue("expected original الإجابة in '$snippet'", snippet.contains("الإجابة"))
    }
}

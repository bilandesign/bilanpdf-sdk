package com.bilandesign.bilanpdf.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextDiffTest {

    @Test
    fun `identical text has only equal segments`() {
        val segments = PdfTextDiffEngine.diff("alpha beta", "alpha beta")
        assertEquals(1, segments.size)
        assertEquals(PdfTextChangeType.EQUAL, segments.single().type)
        assertEquals("alpha beta", segments.single().text)
    }

    @Test
    fun `reports added and removed words`() {
        val segments = PdfTextDiffEngine.diff("alpha beta gamma", "alpha delta gamma")
        val added = segments.filter { it.type == PdfTextChangeType.ADDED }.joinToString(" ") { it.text }
        val removed = segments.filter { it.type == PdfTextChangeType.REMOVED }.joinToString(" ") { it.text }
        assertTrue(added.contains("delta"))
        assertTrue(removed.contains("beta"))
        assertFalse(added.contains("gamma"))
    }

    @Test
    fun `handles arabic words and page additions`() {
        val segments = PdfTextDiffEngine.diff("العلم نور", "العلم نور والجهل ظلام")
        val added = segments.filter { it.type == PdfTextChangeType.ADDED }.joinToString(" ") { it.text }
        assertTrue(added.contains("والجهل"))
        assertTrue(added.contains("ظلام"))
        assertEquals("", segments.filter { it.type == PdfTextChangeType.REMOVED }.joinToString(" ") { it.text })
    }

    @Test
    fun `falls back to prefix suffix diff above lcs matrix limit`() {
        val prefix = (0 until 1000).joinToString(" ") { "p$it" }
        val suffix = (0 until 1000).joinToString(" ") { "s$it" }
        val left = "$prefix old $suffix"
        val right = "$prefix new $suffix"

        val segments = PdfTextDiffEngine.diff(left, right)

        assertEquals(
            listOf(
                PdfTextChangeType.EQUAL to prefix,
                PdfTextChangeType.REMOVED to "old",
                PdfTextChangeType.ADDED to "new",
                PdfTextChangeType.EQUAL to suffix
            ),
            segments.map { it.type to it.text }
        )
    }

    @Test
    fun `large fallback diff is linear in token count`() {
        val text = (0 until 100_000).joinToString(" ") { "t$it" }

        val startedAt = System.nanoTime()
        val segments = PdfTextDiffEngine.diff(text, text)
        val elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000

        assertEquals(1, segments.size)
        assertEquals(PdfTextChangeType.EQUAL, segments.single().type)
        assertEquals(text, segments.single().text)
        assertTrue("fallback diff took ${elapsedMillis}ms", elapsedMillis < 5000)
    }

    @Test
    fun `report json escapes control characters and markdown lists changes`() {
        val report = PdfTextDiffReport(
            identicalText = false,
            leftPageCount = 1,
            rightPageCount = 1,
            pages = listOf(
                PdfPageTextDiffDetail(
                    pageIndex = 0,
                    added = "added \"quoted\"\nline",
                    removed = "removed",
                    segments = listOf(
                        PdfTextDiffSegment(PdfTextChangeType.REMOVED, "removed"),
                        PdfTextDiffSegment(PdfTextChangeType.ADDED, "added \"quoted\"\nline")
                    )
                )
            )
        )
        val json = report.toJson()
        assertTrue(json.contains("\\\"quoted\\\""))
        assertTrue(json.contains("\\n"))
        assertTrue(report.toMarkdown().contains("Added:"))
        assertTrue(report.toMarkdown().contains("Removed:"))
    }
}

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

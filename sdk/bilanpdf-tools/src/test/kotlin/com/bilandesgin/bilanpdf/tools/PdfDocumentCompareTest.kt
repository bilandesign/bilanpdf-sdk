package com.bilandesgin.bilanpdf.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfDocumentCompareTest {

    @Test
    fun nupOptionsDefaultsAreConventional() {
        val options = PdfNupOptions()
        assertEquals(2, options.columns)
        assertEquals(2, options.rows)
        assertEquals(150, options.dpi)
    }

    @Test
    fun pageDiffTracksPageIndexAndChange() {
        val diff = PdfPageTextDiff(2, "A", "B", true, 0.0)
        assertEquals(2, diff.pageIndex)
        assertTrue(diff.changed)
        assertEquals("A", diff.leftText)
        assertEquals("B", diff.rightText)
    }

    @Test
    fun documentComparisonTracksPageCounts() {
        val comparison = PdfDocumentComparison(false, emptyList(), 3, 4)
        assertEquals(3, comparison.leftPageCount)
        assertEquals(4, comparison.rightPageCount)
        assertTrue(!comparison.identicalText)
    }
}

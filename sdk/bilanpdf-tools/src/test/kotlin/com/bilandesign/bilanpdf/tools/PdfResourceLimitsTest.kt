package com.bilandesign.bilanpdf.tools

import com.bilandesign.bilanpdf.BilanPdfErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfResourceLimitsTest {

    @Test
    fun `defaults are generous and stable`() {
        val limits = PdfResourceLimits()
        assertEquals(PdfResourceLimits.DEFAULT_MAX_INPUT_BYTES, limits.maxInputBytes)
        assertEquals(PdfResourceLimits.DEFAULT_MAX_OUTPUT_BYTES, limits.maxOutputBytes)
        assertEquals(PdfResourceLimits.DEFAULT_MAX_PAGES, limits.maxPages)
    }

    @Test
    fun `custom limits are kept`() {
        val limits = PdfResourceLimits(
            maxInputBytes = 1_024L,
            maxOutputBytes = 2_048L,
            maxPages = 5
        )
        assertEquals(1_024L, limits.maxInputBytes)
        assertEquals(2_048L, limits.maxOutputBytes)
        assertEquals(5, limits.maxPages)
    }

    @Test
    fun `non positive values are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            PdfResourceLimits(maxInputBytes = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfResourceLimits(maxOutputBytes = -1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PdfResourceLimits(maxPages = 0)
        }
    }

    @Test
    fun `edit operations and results are immutable value types`() {
        val operation = PdfEditOperation.RotatePages(listOf(0, 1), 90)
        val result = PdfEditResult(3, listOf(operation))
        assertEquals(
            listOf<Int>(0, 1),
            (result.operations.single() as PdfEditOperation.RotatePages).pages
        )
        assertEquals(3, result.pageCount)
        assertEquals(
            BilanPdfErrorCode.OPERATION_FAILED,
            com.bilandesign.bilanpdf.BilanPdfException("x").errorCode
        )
    }
}

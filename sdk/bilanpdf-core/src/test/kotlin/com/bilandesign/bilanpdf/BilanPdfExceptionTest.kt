package com.bilandesign.bilanpdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BilanPdfExceptionTest {

    @Test
    fun `built-in exceptions expose stable error codes`() {
        assertEquals(
            BilanPdfErrorCode.DOCUMENT_CLOSED,
            DocumentClosedException().errorCode
        )
        assertEquals(
            BilanPdfErrorCode.PAGE_OUT_OF_BOUNDS,
            PageIndexOutOfBoundsException(4, 3).errorCode
        )
        assertEquals(
            BilanPdfErrorCode.UNSUPPORTED_SOURCE,
            UnsupportedDocumentSourceException("unsupported").errorCode
        )
        assertEquals(
            BilanPdfErrorCode.DOCUMENT_CORRUPT,
            CorruptPdfException().errorCode
        )
        assertEquals(
            BilanPdfErrorCode.DOCUMENT_PASSWORD,
            DocumentPasswordException().errorCode
        )
    }

    @Test
    fun `explicit diagnostic code is preserved`() {
        val error = BilanPdfException(
            "cannot write",
            null,
            BilanPdfErrorCode.IO_ERROR
        )
        assertEquals("cannot write", error.message)
        assertEquals(BilanPdfErrorCode.IO_ERROR, error.errorCode)
    }

    @Test
    fun `resource limit exposes limit and actual values`() {
        val error = ResourceLimitExceededException("pages", 10L, 25L)
        assertEquals(BilanPdfErrorCode.RESOURCE_LIMIT, error.errorCode)
        assertEquals("pages", error.limitName)
        assertEquals(10L, error.limitValue)
        assertEquals(25L, error.actualValue)
        assertTrue(error.message!!.contains("pages"))
        assertTrue(error.message!!.contains("25"))
    }
}

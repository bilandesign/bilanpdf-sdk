package com.bilandesgin.bilanpdf.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PdfStructureValidatorTest {

    private fun minimalPdf(): ByteArray =
        ("%PDF-1.7\n1 0 obj\n<<>>\nendobj\ntrailer\n%%EOF\n").toByteArray()

    @Test
    fun validPdfHasNoIssues() {
        val report = PdfStructureValidator.validate(minimalPdf())
        assertEquals(emptyList<PdfStructureValidator.Issue>(), report.issues)
        assertFalse(report.isFatal)
    }

    @Test
    fun emptyInputIsFatal() {
        val report = PdfStructureValidator.validate(ByteArray(0))
        assertEquals(listOf(PdfStructureValidator.Issue.EMPTY), report.issues)
        assertTrue(report.isFatal)
    }

    @Test
    fun nonPdfBytesAreFatal() {
        val report = PdfStructureValidator.validate("this is not a pdf".toByteArray())
        assertTrue(report.isFatal)
        assertTrue(PdfStructureValidator.Issue.MISSING_HEADER in report.fatalIssues)
    }

    @Test
    fun missingEofMarkerIsWarningOnly() {
        val bytes = "%PDF-1.7\nbody without the end marker\n".toByteArray()
        val report = PdfStructureValidator.validate(bytes)
        assertEquals(
            listOf(PdfStructureValidator.Issue.MISSING_EOF_MARKER),
            report.issues
        )
        assertFalse(report.isFatal)
    }

    @Test
    fun headerMayBeOffsetWithinSearchWindow() {
        val bytes = ByteArray(512) { 0x20 } + minimalPdf()
        val report = PdfStructureValidator.validate(bytes)
        assertFalse(report.isFatal)
    }

    @Test
    fun headerBeyondSearchWindowIsFatal() {
        val bytes = ByteArray(2048) { 0x20 } + minimalPdf()
        val report = PdfStructureValidator.validate(bytes)
        assertTrue(report.isFatal)
    }

    @Test
    fun fileVariantReadsOnlyHeadAndTail() {
        val file = File.createTempFile("validator-", ".pdf")
        try {
            file.writeBytes(minimalPdf())
            val report = PdfStructureValidator.validate(file)
            assertEquals(emptyList<PdfStructureValidator.Issue>(), report.issues)

            file.writeBytes("nope".toByteArray())
            assertTrue(PdfStructureValidator.validate(file).isFatal)

            file.writeBytes(ByteArray(0))
            assertEquals(
                listOf(PdfStructureValidator.Issue.EMPTY),
                PdfStructureValidator.validate(file).issues
            )
        } finally {
            file.delete()
        }
    }
}

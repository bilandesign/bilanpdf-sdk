package com.bilandesign.bilanpdf.tools

import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentInspectionReportTest {

    @Test
    fun `report serializes unused objects and broken references with detail`() {
        val report = PdfDocumentInspection(
            pageCount = 1,
            encrypted = false,
            objects = PdfObjectStatistics(
                totalObjects = 4,
                reachableObjects = 3,
                unreachableObjects = 1,
                unresolvedReferences = 1,
                structuralObjects = 0,
                unusedObjects = listOf(
                    PdfUnusedObject(
                        objectNumber = 4L,
                        generationNumber = 0,
                        kind = "dictionary",
                        dictionaryType = "Unused",
                        dictionarySubtype = null
                    )
                ),
                brokenReferences = listOf(
                    PdfBrokenReference(
                        targetObjectNumber = 99L,
                        targetGenerationNumber = 0,
                        sourceObjectNumber = 1L,
                        sourcePath = "object 1 0 obj/Broken",
                        reason = "Referenced object is not defined in the cross-reference table"
                    )
                )
            )
        )

        val json = report.toJson()
        assertTrue(json.contains("\"structural\":0"))
        assertTrue(json.contains("\"unusedObjects\":[{\"objectNumber\":4"))
        assertTrue(json.contains("\"dictionaryType\":\"Unused\""))
        assertTrue(json.contains("\"brokenReferences\":[{\"targetObjectNumber\":99"))
        assertTrue(json.contains("\"sourceObjectNumber\":1"))
        assertTrue(json.contains("\"sourcePath\":\"object 1 0 obj/Broken\""))
        assertTrue(json.contains("not defined in the cross-reference table"))

        val markdown = report.toMarkdown()
        assertTrue(markdown.contains("## Unused objects (1)"))
        assertTrue(markdown.contains("- Object 4 0: dictionary /Type=Unused"))
        assertTrue(markdown.contains("## Broken references (1)"))
        assertTrue(markdown.contains("99 0 R from object 1 at object 1 0 obj/Broken"))
    }
}

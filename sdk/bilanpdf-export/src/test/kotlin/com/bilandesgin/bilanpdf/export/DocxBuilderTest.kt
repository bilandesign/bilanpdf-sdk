package com.bilandesgin.bilanpdf.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class DocxBuilderTest {

    private fun entries(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        return result
    }

    @Test
    fun `writes the required OOXML parts`() {
        val files = entries(DocxBuilder.build(listOf(DocxParagraph("Hello"))))

        assertEquals(
            setOf(
                "[Content_Types].xml",
                "_rels/.rels",
                "word/document.xml",
                "word/styles.xml",
                "word/_rels/document.xml.rels"
            ),
            files.keys
        )
        assertTrue(files.getValue("word/document.xml").contains("Hello"))
    }

    @Test
    fun `marks Arabic paragraphs as right-to-left`() {
        val files = entries(
            DocxBuilder.build(
                listOf(
                    DocxParagraph("نص عربي"),
                    DocxParagraph("English text")
                )
            )
        )
        val document = files.getValue("word/document.xml")

        assertTrue(document.contains("<w:bidi/>"))
        assertTrue(document.contains("<w:rtl/>"))
        assertTrue(document.contains("""<w:jc w:val="right"/>"""))
        assertTrue(document.contains("""<w:jc w:val="left"/>"""))
    }

    @Test
    fun `escapes XML entities`() {
        val files = entries(DocxBuilder.build(listOf(DocxParagraph("a & b < c > d \"e\""))))
        assertTrue(
            files.getValue("word/document.xml")
                .contains("a &amp; b &lt; c &gt; d &quot;e&quot;")
        )
    }

    @Test
    fun `forces a page break between pages`() {
        val files = entries(
            DocxBuilder.build(
                listOf(
                    DocxParagraph("first"),
                    DocxParagraph("second", pageBreakBefore = true)
                )
            )
        )
        assertTrue(files.getValue("word/document.xml").contains("""<w:br w:type="page"/>"""))
    }

    @Test
    fun `detects right-to-left text`() {
        assertTrue(DocxBuilder.containsRtl("مرحبا"))
        assertTrue(DocxBuilder.containsRtl("hello مرحبا"))
        assertFalse(DocxBuilder.containsRtl("hello world 123"))
    }

    @Test
    fun `applies title and heading styles`() {
        val files = entries(
            DocxBuilder.build(
                listOf(
                    DocxParagraph("Title", DocxStyle.TITLE),
                    DocxParagraph("Heading", DocxStyle.HEADING)
                )
            )
        )
        val document = files.getValue("word/document.xml")
        assertTrue(document.contains("""<w:pStyle w:val="Title"/>"""))
        assertTrue(document.contains("""<w:pStyle w:val="Heading1"/>"""))
    }
}

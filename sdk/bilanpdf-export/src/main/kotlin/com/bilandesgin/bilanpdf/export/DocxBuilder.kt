package com.bilandesgin.bilanpdf.export

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Paragraph role in the generated Word document. */
enum class DocxStyle { TITLE, HEADING, BODY }

/**
 * One paragraph of a DOCX file.
 *
 * [rtl] is auto-detected from the text but can be forced; [pageBreakBefore]
 * inserts a Word page break before the paragraph.
 */
data class DocxParagraph(
    val text: String,
    val style: DocxStyle = DocxStyle.BODY,
    val rtl: Boolean = DocxBuilder.containsRtl(text),
    val pageBreakBefore: Boolean = false
)

/**
 * Builds a minimal Word document (OOXML = ZIP + XML) without third-party
 * libraries, which keeps it small enough for Android.
 *
 * The output opens in Word, LibreOffice and Google Docs; it contains plain
 * paragraphs with Arabic RTL support, not the original PDF layout.
 */
object DocxBuilder {

    /** True when [text] contains at least one strong right-to-left character. */
    fun containsRtl(text: String): Boolean = text.any { character ->
        character in '\u0590'..'\u08FF' ||
            character in '\uFB1D'..'\uFDFF' ||
            character in '\uFE70'..'\uFEFF'
    }

    fun build(paragraphs: List<DocxParagraph>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.put("[Content_Types].xml", CONTENT_TYPES)
            zip.put("_rels/.rels", ROOT_RELS)
            zip.put("word/document.xml", documentXml(paragraphs))
            zip.put("word/styles.xml", STYLES)
            zip.put("word/_rels/document.xml.rels", DOCUMENT_RELS)
        }
        return output.toByteArray()
    }

    private fun ZipOutputStream.put(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun documentXml(paragraphs: List<DocxParagraph>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
        append("<w:body>")

        for (paragraph in paragraphs) {
            if (paragraph.pageBreakBefore) {
                append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            }

            append("<w:p><w:pPr>")
            if (paragraph.rtl) append("<w:bidi/>")
            append("""<w:jc w:val="${if (paragraph.rtl) "right" else "left"}"/>""")
            when (paragraph.style) {
                DocxStyle.TITLE -> append("""<w:pStyle w:val="Title"/>""")
                DocxStyle.HEADING -> append("""<w:pStyle w:val="Heading1"/>""")
                DocxStyle.BODY -> Unit
            }
            append("</w:pPr><w:r><w:rPr>")
            if (paragraph.rtl) append("<w:rtl/>")
            when (paragraph.style) {
                DocxStyle.TITLE -> append("""<w:b/><w:sz w:val="36"/>""")
                DocxStyle.HEADING -> append("""<w:b/><w:sz w:val="28"/>""")
                DocxStyle.BODY -> append("""<w:sz w:val="24"/>""")
            }
            append("</w:rPr><w:t xml:space=\"preserve\">")
            append(escape(paragraph.text))
            append("</w:t></w:r></w:p>")
        }

        append(
            """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134"/>""" +
                """</w:sectPr>"""
        )
        append("</w:body></w:document>")
    }

    /** Escapes the five XML entities (ampersand first). */
    fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private val ROOT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private val DOCUMENT_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:docDefaults><w:rPrDefault><w:rPr>
<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>
<w:sz w:val="24"/><w:szCs w:val="24"/>
</w:rPr></w:rPrDefault></w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
<w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:basedOn w:val="Normal"/><w:rPr><w:b/><w:sz w:val="36"/></w:rPr></w:style>
<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:rPr><w:b/><w:sz w:val="28"/></w:rPr></w:style>
</w:styles>"""
}

package com.bilandesign.bilanpdf.signatures

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureByteRangeTest {

    private val contents = byteArrayOf(0x30, 0x82.toByte(), 0x01, 0x02, 0x00, 0x7F)

    private fun hexContents(): String =
        contents.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /** Builds a PDF-like byte array with the given gap token between segments. */
    private fun documentWithGap(gapToken: String): Pair<ByteArray, IntArray> {
        val prefix = "%PDF-1.7\n1 0 obj\n<< /Type /Sig /Contents ".toByteArray()
        val suffix = " >>\nendobj\n%%EOF\n".toByteArray()
        val gap = gapToken.toByteArray()
        val pdf = prefix + gap + suffix
        val range = intArrayOf(0, prefix.size, prefix.size + gap.size, suffix.size)
        return pdf to range
    }

    @Test
    fun acceptsAHexContentsGapThatMatchesContents() {
        val (pdf, range) = documentWithGap("<${hexContents()}>")

        assertTrue(
            SignatureByteRange.validateContentsGap(pdf, range, contents)
        )
    }

    @Test
    fun acceptsWhitespaceInsideTheHexString() {
        val hex = hexContents().chunked(4).joinToString("\n")
        val (pdf, range) = documentWithGap("<\n$hex\n>")

        assertTrue(
            SignatureByteRange.validateContentsGap(pdf, range, contents)
        )
    }

    @Test
    fun rejectsExtraTokensInsideTheGap() {
        val (pdf, range) = documentWithGap("<${hexContents()}> /Extra 1")

        assertFalse(
            SignatureByteRange.validateContentsGap(pdf, range, contents)
        )
    }

    @Test
    fun rejectsAGapThatDoesNotCloseTheHexString() {
        // Simulates an injected byte shifting the ByteRange window so the
        // closing bracket falls outside the excluded region.
        val (pdf, range) = documentWithGap("<${hexContents()}")

        assertFalse(
            SignatureByteRange.validateContentsGap(pdf, range, contents)
        )
    }

    @Test
    fun rejectsDecodedContentsMismatch() {
        val other = byteArrayOf(0x30, 0x00)
        val (pdf, range) = documentWithGap("<${hexContents()}>")

        assertFalse(
            SignatureByteRange.validateContentsGap(pdf, range, other)
        )
    }

    @Test
    fun acceptsBareHexWhenAngleBracketsAreCovered() {
        val hex = hexContents()
        val prefix = "%PDF-1.7\n<< /Contents <".toByteArray()
        val suffix = "> >>\n%%EOF".toByteArray()
        val pdf = prefix + hex.toByteArray() + suffix
        // First segment covers the opening '<', second starts at the closing '>'.
        val range = intArrayOf(0, prefix.size, prefix.size + hex.length, suffix.size)

        assertTrue(
            SignatureByteRange.validateContentsGap(pdf, range, contents)
        )
    }

    @Test
    fun acceptsABalancedLiteralContentsToken() {
        val literal = "(signature-bytes)".toByteArray()
        val prefix = "%PDF-1.7\n<< /Contents ".toByteArray()
        val suffix = " >>\n%%EOF".toByteArray()
        val pdf = prefix + literal + suffix
        val range = intArrayOf(0, prefix.size, prefix.size + literal.size, suffix.size)

        assertTrue(
            SignatureByteRange.validateContentsGap(pdf, range, contents)
        )
    }

    @Test
    fun rejectsMalformedRanges() {
        val (pdf, range) = documentWithGap("<${hexContents()}>")

        assertFalse(SignatureByteRange.validateContentsGap(pdf, null, contents))
        assertFalse(
            SignatureByteRange.validateContentsGap(pdf, intArrayOf(1, 0, 0, 0), contents)
        )
        assertFalse(
            SignatureByteRange.validateContentsGap(
                pdf,
                intArrayOf(0, range[2], range[1], range[3]),
                contents
            )
        )
        assertFalse(
            SignatureByteRange.validateContentsGap(
                pdf,
                intArrayOf(0, range[1], range[2], pdf.size + 1),
                contents
            )
        )
    }

    @Test
    fun rejectsAnInjectedByteInsideARealGapLayout() {
        val (original, range) = documentWithGap("<${hexContents()}>")
        // Insert a byte just after the opening bracket without updating the
        // ByteRange, as a malformed/tampered producer would leave it.
        val insertAt = range[1] + 1
        val tampered = original.copyOfRange(0, insertAt) +
            byteArrayOf('0'.code.toByte()) +
            original.copyOfRange(insertAt, original.size)

        assertFalse(
            SignatureByteRange.validateContentsGap(tampered, range, contents)
        )
    }
}

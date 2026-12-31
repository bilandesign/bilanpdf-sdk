package com.bilandesign.bilanpdf.signatures

/**
 * Structural validation of a signature `/ByteRange`.
 *
 * The ByteRange selects the signed bytes; the only bytes excluded inside the
 * range layout must be the `/Contents` value (the hex/literal signature
 * string). A gap that contains additional PDF tokens would leave unsigned
 * bytes between the two covered segments while a verifier could still report
 * a valid cryptographic signature.
 */
internal object SignatureByteRange {

    private const val HEX_OPEN: Byte = 0x3C // '<'
    private const val HEX_CLOSE: Byte = 0x3E // '>'
    private const val LITERAL_OPEN: Byte = 0x28 // '('
    private const val LITERAL_CLOSE: Byte = 0x29 // ')'
    private const val ESCAPE: Byte = 0x5C // '\\'

    /**
     * Returns true when the gap between the first and second ByteRange
     * segments contains a single Contents string whose decoded bytes equal
     * [contents], with no other non-whitespace bytes.
     */
    fun validateContentsGap(
        pdf: ByteArray,
        range: IntArray?,
        contents: ByteArray
    ): Boolean {
        if (range == null || range.size != 4 || range[0] != 0) return false
        val gapStart = range[1]
        val gapEnd = range[2]
        if (gapStart < 0 || gapEnd < gapStart || range[3] < 0) return false
        if (gapEnd > pdf.size) return false
        if (gapEnd.toLong() + range[3].toLong() > pdf.size.toLong()) return false

        val gap = pdf.copyOfRange(gapStart, gapEnd)
        var from = 0
        var to = gap.size
        while (from < to && isWhitespace(gap[from])) from++
        while (to > from && isWhitespace(gap[to - 1])) to--
        if (from >= to) return false

        // Standard signature encoding: the gap is the complete <hex> string.
        if (gap[from] == HEX_OPEN) {
            if (gap[to - 1] != HEX_CLOSE) return false
            val hex = StringBuilder(to - from - 2)
            for (i in from + 1 until to - 1) {
                val b = gap[i]
                if (isWhitespace(b)) continue
                if (!isHexDigit(b)) return false
                hex.append((b.toInt() and 0xFF).toChar())
            }
            val decoded = decodeHex(hex.toString()) ?: return false
            return decoded.contentEquals(contents)
        }

        // Some producers place the angle brackets inside the covered segments
        // and leave only the hex digits in the gap.
        if (isAllHexOrWhitespace(gap, from, to) &&
            gapStart > 0 && pdf[gapStart - 1] == HEX_OPEN &&
            gapEnd < pdf.size && pdf[gapEnd] == HEX_CLOSE
        ) {
            val hex = StringBuilder(to - from)
            for (i in from until to) {
                val b = gap[i]
                if (!isWhitespace(b)) hex.append((b.toInt() and 0xFF).toChar())
            }
            val decoded = decodeHex(hex.toString()) ?: return false
            return decoded.contentEquals(contents)
        }

        // Literal (...) Contents strings are uncommon for CMS signatures;
        // accept a balanced single literal token with no extra bytes.
        if (gap[from] == LITERAL_OPEN) {
            return isSingleLiteralToken(gap, from, to)
        }
        return false
    }

    private fun isSingleLiteralToken(gap: ByteArray, from: Int, to: Int): Boolean {
        var depth = 0
        var escaped = false
        var i = from
        while (i < to) {
            val b = gap[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            when (b) {
                ESCAPE -> escaped = true
                LITERAL_OPEN -> depth++
                LITERAL_CLOSE -> {
                    depth--
                    if (depth == 0) {
                        for (j in i + 1 until to) {
                            if (!isWhitespace(gap[j])) return false
                        }
                        return true
                    }
                }
            }
            i++
        }
        return false
    }

    private fun isAllHexOrWhitespace(gap: ByteArray, from: Int, to: Int): Boolean {
        for (i in from until to) {
            val b = gap[i]
            if (!isWhitespace(b) && !isHexDigit(b)) return false
        }
        return true
    }

    private fun isWhitespace(b: Byte): Boolean = when (b.toInt() and 0xFF) {
        0x00, 0x09, 0x0A, 0x0C, 0x0D, 0x20 -> true
        else -> false
    }

    private fun isHexDigit(b: Byte): Boolean {
        val v = b.toInt() and 0xFF
        return (v in 0x30..0x39) || (v in 0x41..0x46) || (v in 0x61..0x66)
    }

    private fun hexValue(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'A'..'F' -> c - 'A' + 10
        in 'a'..'f' -> c - 'a' + 10
        else -> -1
    }

    private fun decodeHex(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val high = hexValue(hex[i * 2])
            val low = hexValue(hex[i * 2 + 1])
            if (high < 0 || low < 0) return null
            out[i] = ((high shl 4) or low).toByte()
        }
        return out
    }
}

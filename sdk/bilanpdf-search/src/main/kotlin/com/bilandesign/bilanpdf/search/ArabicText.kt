package com.bilandesign.bilanpdf.search

import java.text.Bidi
import java.text.Normalizer

/**
 * Conversion of text extracted in visual order to logical order using the
 * Unicode Bidirectional Algorithm (UAX #9) through [java.text.Bidi].
 *
 * The implementation mirrors the Rust/WASM `to_logical` function in
 * `native/bilanpdf-text`:
 *
 * - Arabic diacritics and tatweel are removed and NFKC is applied.
 * - If the text has any strong RTL character, UAX #9 is run with paragraph
 *   level 1 (RTL). Extracted visual text has no paragraph context, so RTL is
 *   the document convention whenever RTL content is present; otherwise the
 *   normalized text is returned unchanged (preserving surrounding spaces).
 * - Characters are reordered with the resolved UAX #9 levels (including
 *   explicit embeddings/isolates, weak/neutral resolution and European
 *   numbers), paired characters on RTL levels are mirrored (rule L4), bidi
 *   control characters are removed from the result, and a percent sign stays
 *   attached to its digits.
 * - Search normalization is separate: use [TextNormalizer] for matching.
 */
object ArabicText {

    fun toLogical(input: String): String {
        if (input.isEmpty()) return input
        val normalized = normalize(input)
        if (!containsStrongRtl(normalized)) return normalized
        val reordered = reorderUax9(normalized)
        val cleaned = stripBidiControls(reordered)
        return keepPercentWithNumber(cleaned).trim()
    }

    private fun normalize(input: String): String {
        val stripped = buildString(input.length) {
            for (ch in input) {
                when {
                    ch == '\u0640' -> Unit
                    ch in '\u064B'..'\u065F' -> Unit
                    ch == '\u0670' -> Unit
                    else -> append(ch)
                }
            }
        }
        return Normalizer.normalize(stripped, Normalizer.Form.NFKC)
    }

    /**
     * Iterates Unicode code points (not UTF-16 chars) so supplementary RTL
     * scripts such as Adlam are classified exactly like the Rust core.
     */
    private fun containsStrongRtl(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            when (Character.getDirectionality(codePoint)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            }
            index += Character.charCount(codePoint)
        }
        return false
    }

    private fun isBidiControl(ch: Char): Boolean = when (ch) {
        '\u061C' -> true
        in '\u200B'..'\u200F' -> true
        '\uFEFF' -> true
        in '\u202A'..'\u202E' -> true
        in '\u2066'..'\u2069' -> true
        else -> false
    }

    private fun stripBidiControls(text: String): String =
        buildString(text.length) {
            for (ch in text) {
                if (!isBidiControl(ch)) append(ch)
            }
        }

    private data class BidiChar(val codePoint: Int, val level: Byte)

    /**
     * Applies UAX #9 with paragraph level 1 and returns the reordered text.
     * `Bidi.reorderVisually` reorders logical objects into visual order; since
     * the extracted input is already visual, applying it again resolves the
     * logical order.
     */
    private fun reorderUax9(text: String): String {
        val bidi = Bidi(text, Bidi.DIRECTION_RIGHT_TO_LEFT)
        val count = text.codePointCount(0, text.length)
        val levels = ByteArray(count)
        val items = arrayOfNulls<BidiChar>(count)
        var index = 0
        var offset = 0
        while (offset < text.length) {
            val codePoint = text.codePointAt(offset)
            val level = bidi.getLevelAt(offset).toByte()
            levels[index] = level
            items[index] = BidiChar(codePoint, level)
            index++
            offset += Character.charCount(codePoint)
        }
        Bidi.reorderVisually(levels, 0, items, 0, count)

        val out = StringBuilder(text.length)
        for (item in items) {
            val value = item ?: continue
            if ((value.level.toInt() and 1) == 1) {
                out.appendCodePoint(mirrorCodePoint(value.codePoint))
            } else {
                out.appendCodePoint(value.codePoint)
            }
        }
        return out.toString()
    }

    /**
     * Keeps a percent sign attached to its digits after reordering
     * (`%50` -> `50%`), matching the Rust implementation and the corpus.
     */
    private fun keepPercentWithNumber(text: String): String {
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if ((ch == '%' || ch == '٪') &&
                index + 1 < text.length &&
                isDecimalDigit(text[index + 1])
            ) {
                var end = index + 1
                while (end < text.length &&
                    (isDecimalDigit(text[end]) || text[end] == '.' || text[end] == ',')
                ) {
                    end++
                }
                out.append(text, index + 1, end)
                out.append(ch)
                index = end
            } else {
                out.append(ch)
                index++
            }
        }
        return out.toString()
    }

    private fun isDecimalDigit(ch: Char): Boolean =
        ch in '0'..'9' || ch in '٠'..'٩' || ch in '۰'..'۹'

    /** Unicode Bidi_Mirroring_Glyph for the common paired characters (rule L4). */
    private fun mirrorCodePoint(codePoint: Int): Int = when (codePoint) {
        '('.code -> ')'.code
        ')'.code -> '('.code
        '['.code -> ']'.code
        ']'.code -> '['.code
        '{'.code -> '}'.code
        '}'.code -> '{'.code
        '<'.code -> '>'.code
        '>'.code -> '<'.code
        0x00AB -> 0x00BB
        0x00BB -> 0x00AB
        0x2039 -> 0x203A
        0x203A -> 0x2039
        0x27E8 -> 0x27E9
        0x27E9 -> 0x27E8
        0x27EA -> 0x27EB
        0x27EB -> 0x27EA
        0xFF08 -> 0xFF09
        0xFF09 -> 0xFF08
        0xFF3B -> 0xFF3D
        0xFF3D -> 0xFF3B
        0xFF5B -> 0xFF5D
        0xFF5D -> 0xFF5B
        0x3008 -> 0x3009
        0x3009 -> 0x3008
        0x300A -> 0x300B
        0x300B -> 0x300A
        0x300C -> 0x300D
        0x300D -> 0x300C
        0x300E -> 0x300F
        0x300F -> 0x300E
        0x3010 -> 0x3011
        0x3011 -> 0x3010
        0x3014 -> 0x3015
        0x3015 -> 0x3014
        0x3016 -> 0x3017
        0x3017 -> 0x3016
        0x3018 -> 0x3019
        0x3019 -> 0x3018
        0x301A -> 0x301B
        0x301B -> 0x301A
        else -> codePoint
    }
}

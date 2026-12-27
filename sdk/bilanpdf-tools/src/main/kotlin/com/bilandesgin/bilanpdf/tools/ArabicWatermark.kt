package com.bilandesgin.bilanpdf.tools

import java.text.Bidi

/**
 * Shapes Arabic text for the embedded watermark font.
 *
 * PDFBox writes the characters it is given in order and does not apply
 * OpenType shaping, so Arabic letters are mapped to their Unicode presentation
 * forms (isolated/initial/medial/final) and reordered into visual order with
 * [Bidi] before drawing. Lam-alef ligatures and combining marks are left as
 * separate characters.
 */
internal object ArabicWatermark {

    private class Forms(
        val isolated: Char,
        val finalForm: Char = NO_FORM,
        val initialForm: Char = NO_FORM,
        val medialForm: Char = NO_FORM
    ) {
        val canJoinPrev: Boolean get() = finalForm != NO_FORM
        val canJoinNext: Boolean get() = initialForm != NO_FORM && medialForm != NO_FORM
    }

    private const val NO_FORM = '\u0000'

    private val forms: Map<Char, Forms> = mapOf(
        '\u0621' to Forms('\uFE80'),
        '\u0622' to Forms('\uFE81', '\uFE82'),
        '\u0623' to Forms('\uFE83', '\uFE84'),
        '\u0624' to Forms('\uFE85', '\uFE86'),
        '\u0625' to Forms('\uFE87', '\uFE88'),
        '\u0626' to Forms('\uFE89', '\uFE8A', '\uFE8B', '\uFE8C'),
        '\u0627' to Forms('\uFE8D', '\uFE8E'),
        '\u0628' to Forms('\uFE8F', '\uFE90', '\uFE91', '\uFE92'),
        '\u0629' to Forms('\uFE93', '\uFE94'),
        '\u062A' to Forms('\uFE95', '\uFE96', '\uFE97', '\uFE98'),
        '\u062B' to Forms('\uFE99', '\uFE9A', '\uFE9B', '\uFE9C'),
        '\u062C' to Forms('\uFE9D', '\uFE9E', '\uFE9F', '\uFEA0'),
        '\u062D' to Forms('\uFEA1', '\uFEA2', '\uFEA3', '\uFEA4'),
        '\u062E' to Forms('\uFEA5', '\uFEA6', '\uFEA7', '\uFEA8'),
        '\u062F' to Forms('\uFEA9', '\uFEAA'),
        '\u0630' to Forms('\uFEAB', '\uFEAC'),
        '\u0631' to Forms('\uFEAD', '\uFEAE'),
        '\u0632' to Forms('\uFEAF', '\uFEB0'),
        '\u0633' to Forms('\uFEB1', '\uFEB2', '\uFEB3', '\uFEB4'),
        '\u0634' to Forms('\uFEB5', '\uFEB6', '\uFEB7', '\uFEB8'),
        '\u0635' to Forms('\uFEB9', '\uFEBA', '\uFEBB', '\uFEBC'),
        '\u0636' to Forms('\uFEBD', '\uFEBE', '\uFEBF', '\uFEC0'),
        '\u0637' to Forms('\uFEC1', '\uFEC2', '\uFEC3', '\uFEC4'),
        '\u0638' to Forms('\uFEC5', '\uFEC6', '\uFEC7', '\uFEC8'),
        '\u0639' to Forms('\uFEC9', '\uFECA', '\uFECB', '\uFECC'),
        '\u063A' to Forms('\uFECD', '\uFECE', '\uFECF', '\uFED0'),
        '\u0641' to Forms('\uFED1', '\uFED2', '\uFED3', '\uFED4'),
        '\u0642' to Forms('\uFED5', '\uFED6', '\uFED7', '\uFED8'),
        '\u0643' to Forms('\uFED9', '\uFEDA', '\uFEDB', '\uFEDC'),
        '\u0644' to Forms('\uFEDD', '\uFEDE', '\uFEDF', '\uFEE0'),
        '\u0645' to Forms('\uFEE1', '\uFEE2', '\uFEE3', '\uFEE4'),
        '\u0646' to Forms('\uFEE5', '\uFEE6', '\uFEE7', '\uFEE8'),
        '\u0647' to Forms('\uFEE9', '\uFEEA', '\uFEEB', '\uFEEC'),
        '\u0648' to Forms('\uFEED', '\uFEEE'),
        '\u0649' to Forms('\uFEEF', '\uFEF0'),
        '\u064A' to Forms('\uFEF1', '\uFEF2', '\uFEF3', '\uFEF4')
    )

    /** Returns text in visual order ready for `PDPageContentStream.showText`. */
    fun visual(text: String): String {
        val shaped = shape(text)
        if (shaped.length < 2) return shaped
        val bidi = Bidi(shaped, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
        val levels = ByteArray(shaped.length) { bidi.getLevelAt(it).toByte() }
        val objects: Array<Any> = Array(shaped.length) { shaped[it] }
        Bidi.reorderVisually(levels, 0, objects, 0, objects.size)
        val chars = CharArray(objects.size)
        for (index in objects.indices) chars[index] = objects[index] as Char
        return String(chars)
    }

    /** Maps logical Arabic letters to their contextual presentation forms. */
    internal fun shape(text: String): String {
        val output = StringBuilder(text.length)
        for (index in text.indices) {
            val char = text[index]
            val charForms = forms[char]
            if (charForms == null) {
                output.append(char)
                continue
            }
            val prev = neighbour(text, index, forward = false)
            val next = neighbour(text, index, forward = true)
            val joinsPrev = prev != null && prev.second.canJoinNext && charForms.canJoinPrev
            val joinsNext = next != null && charForms.canJoinNext && next.second.canJoinPrev
            output.append(
                when {
                    joinsPrev && joinsNext -> charForms.medialForm
                    joinsPrev -> charForms.finalForm
                    joinsNext -> charForms.initialForm
                    else -> charForms.isolated
                }
            )
        }
        return output.toString()
    }

    private fun neighbour(text: String, index: Int, forward: Boolean): Pair<Char, Forms>? {
        var cursor = if (forward) index + 1 else index - 1
        while (cursor in text.indices) {
            val char = text[cursor]
            if (!isTransparent(char)) {
                val charForms = forms[char] ?: return null
                return char to charForms
            }
            cursor += if (forward) 1 else -1
        }
        return null
    }

    private fun isTransparent(char: Char): Boolean =
        char in '\u064B'..'\u065F' || char == '\u0670' || char in '\u06D6'..'\u06ED'
}

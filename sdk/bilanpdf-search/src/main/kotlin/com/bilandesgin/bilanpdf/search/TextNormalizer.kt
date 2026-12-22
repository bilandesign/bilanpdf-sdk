package com.bilandesgin.bilanpdf.search

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes Arabic (and Latin) text for matching.
 *
 * - removes Arabic diacritics, tatweel and bidi control characters
 * - unifies alef, ya and ta-marbuta forms
 * - applies NFKC so Arabic presentation forms map back to base letters
 * - lowercases Latin text and collapses whitespace
 */
object TextNormalizer {

    private val whitespace = Regex("\\s+")

    fun normalize(input: String): String {
        val stripped = buildString(input.length) {
            for (ch in input) {
                when {
                    ch == '\u0640' -> Unit                              // tatweel
                    ch in '\u064B'..'\u065F' -> Unit                    // tanween, harakat
                    ch == '\u0670' -> Unit                              // superscript alef
                    ch == '\u061C' -> Unit                              // Arabic letter mark
                    ch == '\u200B' || ch == '\u200C' || ch == '\u200D' -> Unit // zero-width/joiners
                    ch == '\uFEFF' -> Unit                              // byte order mark
                    ch == '\u200E' || ch == '\u200F' -> Unit            // LRM/RLM
                    ch in '\u202A'..'\u202E' -> Unit                    // bidi embedding
                    ch in '\u2066'..'\u2069' -> Unit                    // bidi isolates
                    else -> append(ch)
                }
            }
        }

        val unified = stripped
            .replace('\u0622', '\u0627') // آ
            .replace('\u0623', '\u0627') // أ
            .replace('\u0625', '\u0627') // إ
            .replace('\u0671', '\u0627') // ٱ
            .replace('\u0649', '\u064A') // ى → ي
            .replace('\u0629', '\u0647') // ة → ه

        val compatible = Normalizer.normalize(unified, Normalizer.Form.NFKC)

        return foldLatin(compatible.lowercase(Locale.ROOT))
            .replace(whitespace, " ")
            .trim()
    }

    /**
     * Folds the diacritics of the supported European languages so
     * "École" matches "ecole", "niño" matches "nino", "ação" matches "acao"
     * and "Größe" matches "grosse".
     *
     * Arabic letters are untouched: they are handled by the rules above.
     */
    private fun foldLatin(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                'à', 'á', 'â', 'ã', 'ä', 'å', 'ā', 'ă', 'ą' -> append('a')
                'ç', 'ć', 'č', 'ĉ', 'ċ' -> append('c')
                'ď', 'đ' -> append('d')
                'è', 'é', 'ê', 'ë', 'ē', 'ĕ', 'ė', 'ę', 'ě' -> append('e')
                'ğ', 'ĝ', 'ġ', 'ģ' -> append('g')
                'ì', 'í', 'î', 'ï', 'ī', 'ĭ', 'į', 'ı' -> append('i')
                'ł', 'ľ', 'ĺ', 'ļ' -> append('l')
                'ñ', 'ń', 'ň', 'ņ' -> append('n')
                'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'ō', 'ŏ', 'ő' -> append('o')
                'ŕ', 'ř', 'ŗ' -> append('r')
                'ś', 'š', 'ş', 'ŝ' -> append('s')
                'ţ', 'ť', 'ŧ', 'ț' -> append('t')
                'ù', 'ú', 'û', 'ü', 'ū', 'ŭ', 'ů', 'ű', 'ų' -> append('u')
                'ý', 'ÿ' -> append('y')
                'ź', 'ž', 'ż' -> append('z')
                'ß' -> append("ss")
                'æ' -> append("ae")
                'œ' -> append("oe")
                else -> append(ch)
            }
        }
    }
}

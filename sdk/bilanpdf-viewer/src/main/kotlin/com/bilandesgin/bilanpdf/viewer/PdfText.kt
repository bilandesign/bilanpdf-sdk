package com.bilandesgin.bilanpdf.viewer

/** Pure text helpers for selections, unit-testable on the JVM. */
object PdfText {

    /** Joins selected fragments in reading order, dropping blanks. */
    @JvmStatic
    fun join(fragments: List<String>): String =
        fragments.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

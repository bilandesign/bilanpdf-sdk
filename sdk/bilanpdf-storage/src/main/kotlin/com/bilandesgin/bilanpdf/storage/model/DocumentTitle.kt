package com.bilandesgin.bilanpdf.storage.model

/** Derives a human title from a document display name. */
object DocumentTitle {

    private val pdfExtension = Regex("\\.pdf$", RegexOption.IGNORE_CASE)

    fun from(displayName: String): String =
        displayName.replace(pdfExtension, "").ifBlank { displayName }
}

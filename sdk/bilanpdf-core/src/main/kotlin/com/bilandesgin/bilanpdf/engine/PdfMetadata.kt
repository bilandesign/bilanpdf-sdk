package com.bilandesgin.bilanpdf.engine

/** Document information dictionary. Absent values are null. */
data class PdfMetadata @JvmOverloads constructor(
    val title: String? = null,
    val author: String? = null,
    val subject: String? = null,
    val keywords: String? = null,
    val creator: String? = null,
    val producer: String? = null,
    val creationDate: String? = null,
    val modificationDate: String? = null
)

package com.bilandesign.bilanpdf.tools

import android.net.Uri

/** An embedded file attached to a PDF document. */
data class PdfAttachment(
    val name: String,
    val sizeBytes: Int,
    val description: String? = null,
    val mimeType: String? = null
)

/** A file to embed as a PDF attachment. */
data class PdfAttachmentInput(
    val name: String,
    val content: Uri,
    val description: String? = null
)

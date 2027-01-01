package com.bilandesign.bilanpdf.tools

import android.net.Uri

/**
 * An embedded file attached to a PDF document or to a FileAttachment annotation.
 *
 * [pageIndex] is zero-based for annotation attachments and null for files in
 * the document-level `/Names /EmbeddedFiles` tree.
 */
data class PdfAttachment(
    val name: String,
    val sizeBytes: Int,
    val description: String? = null,
    val mimeType: String? = null,
    val pageIndex: Int? = null
)

/** A file to embed as a PDF attachment. */
data class PdfAttachmentInput(
    val name: String,
    val content: Uri,
    val description: String? = null
)

package com.bilandesign.bilanpdf

/**
 * Base exception for all BilanPDF errors.
 */
open class BilanPdfException @JvmOverloads constructor(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Thrown when an operation is attempted on a document that has already been closed.
 */
class DocumentClosedException(
    message: String = "The document is closed"
) : BilanPdfException(message)

/**
 * Thrown when a page index is outside the document's page range.
 */
class PageIndexOutOfBoundsException(
    val pageIndex: Int,
    val pageCount: Int
) : BilanPdfException("Page index $pageIndex is out of bounds (page count: $pageCount)")

/**
 * Thrown when a document source cannot be handled by the selected engine.
 */
class UnsupportedDocumentSourceException(
    message: String
) : BilanPdfException(message)

/**
 * Thrown when the input is not a readable PDF at all (empty, truncated
 * without a PDF header, or otherwise structurally invalid), detected
 * before the native engine is invoked. This is deliberately distinct
 * from engine failures in PDFium itself, which remain upstream.
 */
class CorruptPdfException @JvmOverloads constructor(
    message: String = "The input is not a valid PDF document",
    cause: Throwable? = null
) : BilanPdfException(message, cause)

/**
 * Thrown when a document is encrypted and the supplied password is missing or wrong.
 */
class DocumentPasswordException @JvmOverloads constructor(
    message: String = "The document requires a password",
    cause: Throwable? = null
) : BilanPdfException(message, cause)

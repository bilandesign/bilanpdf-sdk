package com.bilandesign.bilanpdf

/**
 * Stable machine-readable error categories for BilanPDF exceptions.
 *
 * New categories may be added; existing names are part of the diagnostic
 * contract and should not be renamed.
 */
enum class BilanPdfErrorCode {
    UNKNOWN,
    INVALID_ARGUMENT,
    DOCUMENT_CORRUPT,
    DOCUMENT_PASSWORD,
    DOCUMENT_CLOSED,
    PAGE_OUT_OF_BOUNDS,
    UNSUPPORTED_SOURCE,
    RESOURCE_LIMIT,
    IO_ERROR,
    OPERATION_FAILED,
    SESSION_CLOSED
}

/**
 * Base exception for all BilanPDF errors.
 */
open class BilanPdfException @JvmOverloads constructor(
    message: String,
    cause: Throwable? = null,
    val errorCode: BilanPdfErrorCode = BilanPdfErrorCode.OPERATION_FAILED
) : Exception(message, cause)

/**
 * Thrown when an operation is attempted on a document that has already been closed.
 */
class DocumentClosedException(
    message: String = "The document is closed"
) : BilanPdfException(message, null, BilanPdfErrorCode.DOCUMENT_CLOSED)

/**
 * Thrown when a page index is outside the document's page range.
 */
class PageIndexOutOfBoundsException(
    val pageIndex: Int,
    val pageCount: Int
) : BilanPdfException(
    "Page index $pageIndex is out of bounds (page count: $pageCount)",
    null,
    BilanPdfErrorCode.PAGE_OUT_OF_BOUNDS
)

/**
 * Thrown when a document source cannot be handled by the selected engine.
 */
class UnsupportedDocumentSourceException(
    message: String
) : BilanPdfException(message, null, BilanPdfErrorCode.UNSUPPORTED_SOURCE)

/**
 * Thrown when the input is not a readable PDF at all (empty, truncated
 * without a PDF header, or otherwise structurally invalid), detected
 * before the native engine is invoked. This is deliberately distinct
 * from engine failures in PDFium itself, which remain upstream.
 */
class CorruptPdfException @JvmOverloads constructor(
    message: String = "The input is not a valid PDF document",
    cause: Throwable? = null
) : BilanPdfException(message, cause, BilanPdfErrorCode.DOCUMENT_CORRUPT)

/**
 * Thrown when a document is encrypted and the supplied password is missing or wrong.
 */
class DocumentPasswordException @JvmOverloads constructor(
    message: String = "The document requires a password",
    cause: Throwable? = null
) : BilanPdfException(message, cause, BilanPdfErrorCode.DOCUMENT_PASSWORD)

/**
 * Thrown when an input, output or document exceeds a configured resource
 * limit (for example [com.bilandesign.bilanpdf.tools.PdfResourceLimits]).
 */
class ResourceLimitExceededException(
    val limitName: String,
    val limitValue: Long,
    val actualValue: Long,
    message: String = "Resource limit '$limitName' exceeded: $actualValue > $limitValue"
) : BilanPdfException(message, null, BilanPdfErrorCode.RESOURCE_LIMIT)

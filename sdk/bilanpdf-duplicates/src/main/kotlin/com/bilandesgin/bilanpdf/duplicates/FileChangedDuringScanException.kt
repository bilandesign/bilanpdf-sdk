package com.bilandesgin.bilanpdf.duplicates

import com.bilandesgin.bilanpdf.BilanPdfException

/**
 * Thrown when the file size or modification time changes while it is being hashed,
 * so the fingerprint cannot be trusted.
 */
class FileChangedDuringScanException(message: String) : BilanPdfException(message)

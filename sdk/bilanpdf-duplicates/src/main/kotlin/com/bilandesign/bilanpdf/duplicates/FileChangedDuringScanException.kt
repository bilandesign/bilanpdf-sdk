package com.bilandesign.bilanpdf.duplicates

import com.bilandesign.bilanpdf.BilanPdfException

/**
 * Thrown when the file size or modification time changes while it is being hashed,
 * so the fingerprint cannot be trusted.
 */
class FileChangedDuringScanException(message: String) : BilanPdfException(message)

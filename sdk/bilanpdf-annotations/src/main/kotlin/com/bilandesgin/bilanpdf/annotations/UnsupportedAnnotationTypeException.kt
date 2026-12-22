package com.bilandesgin.bilanpdf.annotations

import com.bilandesgin.bilanpdf.BilanPdfException

/** Thrown for annotation kinds that cannot be exported yet. */
class UnsupportedAnnotationTypeException(message: String) : BilanPdfException(message)

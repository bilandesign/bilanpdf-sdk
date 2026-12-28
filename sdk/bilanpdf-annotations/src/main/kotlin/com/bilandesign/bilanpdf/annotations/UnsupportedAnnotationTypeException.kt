package com.bilandesign.bilanpdf.annotations

import com.bilandesign.bilanpdf.BilanPdfException

/** Thrown for annotation kinds that cannot be exported yet. */
class UnsupportedAnnotationTypeException(message: String) : BilanPdfException(message)

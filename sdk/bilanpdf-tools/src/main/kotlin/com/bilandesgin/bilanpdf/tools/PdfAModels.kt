package com.bilandesgin.bilanpdf.tools

/** Requested archival mode. This SDK does not claim external PDF/A conformance. */
enum class PdfAProfile(val code: String) {
    PDF_A_1B("PDF/A-1b"),
    PDF_A_2B("PDF/A-2b"),
    PDF_A_3B("PDF/A-3b")
}

data class PdfAPreparationResult(
    val profile: PdfAProfile,
    val xmpWritten: Boolean,
    val conformanceClaimed: Boolean = false
)

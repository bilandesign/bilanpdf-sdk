package com.bilandesgin.bilanpdf.tools

/** Kind of an AcroForm field, mapped from PDFBox. */
enum class PdfFormFieldKind {
    TEXT,
    CHECKBOX,
    RADIO,
    CHOICE,
    OTHER
}

/** Margins for [PdfTools.cropPages], as fractions of the page (0..1). */
data class PdfCropMargins(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f
)

/** One fillable field of a PDF form. */
data class PdfFormField(
    val name: String,
    val kind: PdfFormFieldKind,
    val value: String?,
    val options: List<String> = emptyList()
)

/**
 * Geometry and name for a text field created by
 * [PdfTools.addTextField]. [left] and [bottom] are PDF points from the page's
 * lower-left corner.
 */
data class PdfTextWidget(
    val pageIndex: Int,
    val name: String,
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float,
    val fontSize: Float = 12f
)

/** Geometry and name for a checkbox created by [PdfTools.addCheckBox]. */
data class PdfCheckBoxWidget(
    val pageIndex: Int,
    val name: String,
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float,
    val checked: Boolean = false
)

/**
 * Geometry and options for a choice (combo/list) field created by
 * [PdfTools.addChoiceField].
 */
data class PdfChoiceWidget(
    val pageIndex: Int,
    val name: String,
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float,
    val options: List<String>,
    val selected: List<String> = emptyList(),
    val multiSelect: Boolean = false,
    val fontSize: Float = 12f
)

/**
 * Geometry and options for a radio group created by
 * [PdfTools.addRadioGroup]. One widget of [width]×[height] is placed per
 * option, left to right with [spacing].
 */
data class PdfRadioGroupWidget(
    val pageIndex: Int,
    val name: String,
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float,
    val options: List<String>,
    val selected: String? = null,
    val spacing: Float = 6f
)

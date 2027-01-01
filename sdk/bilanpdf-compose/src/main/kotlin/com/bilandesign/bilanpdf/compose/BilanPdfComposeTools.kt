package com.bilandesign.bilanpdf.compose

import android.content.Context
import android.graphics.RectF
import android.net.Uri
import com.bilandesign.bilanpdf.tools.DocumentEditSession
import com.bilandesign.bilanpdf.tools.PdfAttachment
import com.bilandesign.bilanpdf.tools.PdfAttachmentInput
import com.bilandesign.bilanpdf.tools.PdfDocumentComparison
import com.bilandesign.bilanpdf.tools.PdfDocumentInspection
import com.bilandesign.bilanpdf.tools.PdfDocumentVisualDiff
import com.bilandesign.bilanpdf.tools.PdfEditResult
import com.bilandesign.bilanpdf.tools.PdfFormDataFormat
import com.bilandesign.bilanpdf.tools.PdfNupOptions
import com.bilandesign.bilanpdf.tools.PdfPreflightReport
import com.bilandesign.bilanpdf.tools.PdfResourceLimits
import com.bilandesign.bilanpdf.tools.PdfTextDiffReport
import com.bilandesign.bilanpdf.tools.PdfVisualDiffOptions
import com.bilandesign.bilanpdf.tools.PdfAProfile
import com.bilandesign.bilanpdf.tools.PdfAPreparationResult
import com.bilandesign.bilanpdf.tools.PdfCheckBoxWidget
import com.bilandesign.bilanpdf.tools.PdfChoiceWidget
import com.bilandesign.bilanpdf.tools.PdfCropMargins
import com.bilandesign.bilanpdf.tools.PdfExtractedImage
import com.bilandesign.bilanpdf.tools.PdfFormField
import com.bilandesign.bilanpdf.tools.PdfImageSlot
import com.bilandesign.bilanpdf.tools.PdfRadioGroupWidget
import com.bilandesign.bilanpdf.tools.PdfStampPlacement
import com.bilandesign.bilanpdf.tools.PdfTextWidget
import com.bilandesign.bilanpdf.tools.PdfTools
import com.bilandesign.bilanpdf.tools.RedactionMode

/**
 * Compose-friendly facade over every [PdfTools] operation.
 *
 * All methods are `suspend` and main-safe: call them from a coroutine
 * (`rememberCoroutineScope` or a ViewModel) and observe their state with
 * [BilanPdfOperationState]. PDF editing never modifies the source file.
 */
class BilanPdfComposeTools(
    context: Context,
    limits: PdfResourceLimits = PdfResourceLimits()
) {

    private val tools = PdfTools(context.applicationContext, limits)

    /**
     * Runs [block] on one working copy and commits only if the whole block
     * succeeds; on failure the destination is untouched.
     */
    suspend fun edit(
        source: Uri,
        destination: Uri,
        password: String? = null,
        block: DocumentEditSession.() -> Unit
    ): PdfEditResult = tools.edit(source, destination, password, block)

    suspend fun merge(sources: List<Uri>, destination: Uri) =
        tools.merge(sources, destination)

    suspend fun extractPages(source: Uri, pages: List<Int>, destination: Uri) =
        tools.extractPages(source, pages, destination)

    suspend fun removePages(source: Uri, pages: List<Int>, destination: Uri) =
        tools.removePages(source, pages, destination)

    suspend fun reorderPages(source: Uri, order: List<Int>, destination: Uri) =
        tools.reorderPages(source, order, destination)

    suspend fun insertPages(source: Uri, other: Uri, atIndex: Int, destination: Uri) =
        tools.insertPages(source, other, atIndex, destination)

    suspend fun cropPages(
        source: Uri,
        pages: List<Int>,
        margins: PdfCropMargins,
        destination: Uri
    ) = tools.cropPages(source, pages, margins, destination)

    suspend fun setMetadata(
        source: Uri,
        destination: Uri,
        title: String? = null,
        author: String? = null,
        subject: String? = null,
        keywords: String? = null,
        creator: String? = null,
        producer: String? = null
    ) = tools.setMetadata(
        source,
        destination,
        title,
        author,
        subject,
        keywords,
        creator,
        producer
    )

    suspend fun rotatePages(source: Uri, pages: List<Int>, rotation: Int, destination: Uri) =
        tools.rotatePages(source, pages, rotation, destination)

    suspend fun addPageNumbers(
        source: Uri,
        destination: Uri,
        startAt: Int = 1,
        fontSize: Float = 10f
    ) = tools.addPageNumbers(source, destination, startAt, fontSize)

    suspend fun addWatermark(
        source: Uri,
        destination: Uri,
        text: String,
        fontSize: Float = 48f
    ) = tools.addWatermark(source, destination, text, fontSize)

    suspend fun listAttachments(source: Uri, password: String? = null): List<PdfAttachment> =
        tools.listAttachments(source, password)

    suspend fun nUp(
        source: Uri,
        destination: Uri,
        options: PdfNupOptions = PdfNupOptions(),
        password: String? = null
    ) = tools.nUp(source, destination, options, password)

    suspend fun compareText(
        left: Uri,
        right: Uri,
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfDocumentComparison = tools.compareText(left, right, leftPassword, rightPassword)

    suspend fun preflight(source: Uri, password: String? = null): PdfPreflightReport =
        tools.preflight(source, password)

    suspend fun inspect(source: Uri, password: String? = null): PdfDocumentInspection =
        tools.inspect(source, password)

    suspend fun diffText(
        left: Uri,
        right: Uri,
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfTextDiffReport = tools.diffText(left, right, leftPassword, rightPassword)

    suspend fun exportFormData(
        source: Uri,
        destination: Uri,
        format: PdfFormDataFormat = PdfFormDataFormat.XFDF,
        password: String? = null
    ): Int = tools.exportFormData(source, destination, format, password)

    suspend fun importFormData(
        source: Uri,
        formData: Uri,
        destination: Uri,
        format: PdfFormDataFormat = PdfFormDataFormat.XFDF,
        password: String? = null
    ): Int = tools.importFormData(source, formData, destination, format, password)

    suspend fun visualDiff(
        left: Uri,
        right: Uri,
        options: PdfVisualDiffOptions = PdfVisualDiffOptions(),
        leftPassword: String? = null,
        rightPassword: String? = null
    ): PdfDocumentVisualDiff =
        tools.visualDiff(left, right, options, leftPassword, rightPassword)

    suspend fun addAttachments(
        source: Uri,
        destination: Uri,
        attachments: List<PdfAttachmentInput>,
        password: String? = null
    ) = tools.addAttachments(source, destination, attachments, password)

    suspend fun extractAttachment(
        source: Uri,
        name: String,
        destination: Uri,
        password: String? = null
    ) = tools.extractAttachment(source, name, destination, password)

    suspend fun preparePdfA(
        source: Uri,
        destination: Uri,
        profile: PdfAProfile = PdfAProfile.PDF_A_2B,
        title: String? = null,
        password: String? = null,
        claimConformance: Boolean = false
    ): PdfAPreparationResult =
        tools.preparePdfA(source, destination, profile, title, password, claimConformance)

    suspend fun optimizePdf(
        source: Uri,
        destination: Uri,
        maxImageDimension: Int = 1600,
        jpegQuality: Int = 75,
        password: String? = null
    ): Int = tools.optimizePdf(source, destination, maxImageDimension, jpegQuality, password)

    suspend fun protectWithPassword(source: Uri, destination: Uri, password: String) =
        tools.protectWithPassword(source, destination, password)

    suspend fun removePassword(source: Uri, password: String, destination: Uri) =
        tools.removePassword(source, password, destination)

    suspend fun imagesToPdf(images: List<Uri>, destination: Uri) =
        tools.imagesToPdf(images, destination)

    suspend fun stampImage(
        source: Uri,
        image: Uri,
        placement: PdfStampPlacement,
        destination: Uri
    ) = tools.stampImage(source, image, placement, destination)

    suspend fun extractText(source: Uri): String = tools.extractText(source)

    suspend fun formFields(source: Uri, password: String? = null): List<PdfFormField> =
        tools.formFields(source, password)

    suspend fun fillForm(
        source: Uri,
        values: Map<String, String>,
        destination: Uri,
        password: String? = null
    ) = tools.fillForm(source, values, destination, password)

    suspend fun extractImages(
        source: Uri,
        destination: (PdfImageSlot) -> Uri?
    ): List<PdfExtractedImage> = tools.extractImages(source, destination)

    suspend fun compressPdf(
        source: Uri,
        destination: Uri,
        maxImageDimension: Int = 1600,
        jpegQuality: Int = 75
    ): Int = tools.compressPdf(source, destination, maxImageDimension, jpegQuality)

    suspend fun addTextField(source: Uri, field: PdfTextWidget, destination: Uri) =
        tools.addTextField(source, field, destination)

    suspend fun addCheckBox(source: Uri, widget: PdfCheckBoxWidget, destination: Uri) =
        tools.addCheckBox(source, widget, destination)

    suspend fun addChoiceField(source: Uri, widget: PdfChoiceWidget, destination: Uri) =
        tools.addChoiceField(source, widget, destination)

    suspend fun addRadioGroup(source: Uri, widget: PdfRadioGroupWidget, destination: Uri) =
        tools.addRadioGroup(source, widget, destination)

    suspend fun flattenForm(source: Uri, destination: Uri): Int =
        tools.flattenForm(source, destination)

    /** Secure or surgical redaction; [RedactionMode.SECURE] is the default. */
    suspend fun redact(
        source: Uri,
        regionsByPage: Map<Int, List<RectF>>,
        destination: Uri,
        mode: RedactionMode = RedactionMode.SECURE,
        password: String? = null,
        dpi: Int = 200
    ) = tools.redact(source, regionsByPage, destination, mode, password, dpi)
}

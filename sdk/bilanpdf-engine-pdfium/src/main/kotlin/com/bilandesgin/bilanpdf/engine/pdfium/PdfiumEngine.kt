package com.bilandesgin.bilanpdf.engine.pdfium

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import com.bilandesgin.bilanpdf.BilanPdfException
import com.bilandesgin.bilanpdf.DocumentPasswordException
import com.bilandesgin.bilanpdf.engine.PdfDocumentHandle
import com.bilandesgin.bilanpdf.engine.PdfEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.shockwave.pdfium.PdfPasswordException
import com.shockwave.pdfium.PdfiumCore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * [PdfEngine] implementation backed by PDFium (pdfium-android).
 *
 * The engine holds the application context only, never an Activity.
 */
class PdfiumEngine(context: Context) : PdfEngine {

    private val appContext = context.applicationContext
    private val core = PdfiumCore(appContext)

    @Throws(BilanPdfException::class)
    override fun open(source: DocumentSource, password: String?): PdfDocumentHandle =
        when (source) {
            is DocumentSource.LocalFile -> openFile(source.file, password)
            is DocumentSource.ContentUri -> openUri(source.uri, password)
            is DocumentSource.Asset -> openAsset(source.path, password)
            is DocumentSource.Bytes -> openBytes(source.data, password)
        }

    private fun openFile(file: File, password: String?): PdfDocumentHandle {
        if (!file.isFile) {
            throw BilanPdfException("File does not exist: $file")
        }
        val descriptor = try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (e: IOException) {
            throw BilanPdfException("Cannot open file: $file", e)
        }
        return openDescriptor(descriptor, null, password)
    }

    private fun openUri(uri: Uri, password: String?): PdfDocumentHandle {
        val descriptor = try {
            appContext.contentResolver.openFileDescriptor(uri, "r")
        } catch (e: Exception) {
            throw BilanPdfException("Cannot open URI: $uri", e)
        } ?: throw BilanPdfException("Provider returned a null descriptor for $uri")

        if (isSeekable(descriptor)) {
            return openDescriptor(descriptor, null, password)
        }

        // Some providers return a pipe. PDFium needs a seekable descriptor,
        // so a temporary copy is the only option in that case.
        val tempFile = try {
            newTempFile()
        } catch (e: Exception) {
            closeQuietly(descriptor)
            throw BilanPdfException("Cannot create a temporary file for $uri", e)
        }

        try {
            // AutoCloseInputStream owns the descriptor and closes it on both
            // success and failure, so the pipe never leaks.
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            }
            val tempDescriptor =
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            return openDescriptor(tempDescriptor, tempFile, password)
        } catch (e: BilanPdfException) {
            tempFile.delete()
            closeQuietly(descriptor)
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            closeQuietly(descriptor)
            throw BilanPdfException("Failed to copy document to cache", e)
        }
    }

    private fun openAsset(path: String, password: String?): PdfDocumentHandle {
        val tempFile = try {
            newTempFile()
        } catch (e: Exception) {
            throw BilanPdfException("Cannot create a temporary file for asset: $path", e)
        }

        try {
            appContext.assets.open(path).use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
            }
            val descriptor =
                ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            return openDescriptor(descriptor, tempFile, password)
        } catch (e: BilanPdfException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            throw BilanPdfException("Cannot open asset: $path", e)
        }
    }

    private fun openBytes(data: ByteArray, password: String?): PdfDocumentHandle {
        return try {
            val document = core.newDocument(data, password)
            PdfiumDocumentHandle(core, document, null, null)
        } catch (e: Exception) {
            if (e.isPasswordFailure()) {
                throw DocumentPasswordException("The in-memory PDF requires a password", e)
            }
            throw BilanPdfException("Failed to open in-memory PDF", e)
        }
    }

    private fun openDescriptor(
        descriptor: ParcelFileDescriptor,
        tempFile: File?,
        password: String?
    ): PdfDocumentHandle {
        return try {
            val document = core.newDocument(descriptor, password)
            PdfiumDocumentHandle(core, document, descriptor, tempFile)
        } catch (e: Exception) {
            try {
                descriptor.close()
            } catch (_: IOException) {
            }
            tempFile?.delete()
            if (e.isPasswordFailure()) {
                throw DocumentPasswordException("The PDF requires a password", e)
            }
            throw BilanPdfException("Failed to open PDF document", e)
        }
    }

    private fun isSeekable(descriptor: ParcelFileDescriptor): Boolean =
        try {
            OsConstants.S_ISREG(Os.fstat(descriptor.fileDescriptor).st_mode)
        } catch (_: Exception) {
            false
        }

    private fun newTempFile(): File =
        File.createTempFile("bilanpdf-", ".pdf", appContext.cacheDir)

    private fun closeQuietly(descriptor: ParcelFileDescriptor) {
        try {
            descriptor.close()
        } catch (_: IOException) {
        }
    }

    private fun Throwable.isPasswordFailure(): Boolean =
        generateSequence(this) { it.cause }.any { it is PdfPasswordException }
}

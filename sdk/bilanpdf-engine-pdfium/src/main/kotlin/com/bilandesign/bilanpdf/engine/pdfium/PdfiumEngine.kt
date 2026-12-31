package com.bilandesign.bilanpdf.engine.pdfium

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.CorruptPdfException
import com.bilandesign.bilanpdf.DocumentPasswordException
import com.bilandesign.bilanpdf.engine.PdfDocumentHandle
import com.bilandesign.bilanpdf.engine.PdfEngine
import com.bilandesign.bilanpdf.source.DocumentSource
import com.bilandesign.bilanpdf.source.PdfStructureValidator
import com.shockwave.pdfium.PdfPasswordException
import com.shockwave.pdfium.PdfiumCore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * [PdfEngine] implementation backed by PDFium (pdfium-android).
 *
 * The engine holds the application context only, never an Activity.
 */
class PdfiumEngine(context: Context) : PdfEngine {

    private val appContext = context.applicationContext

    init {
        PdfiumNativeCompatibility.ensure(appContext)
    }

    private val core = PdfiumCore(appContext)

    @Throws(BilanPdfException::class)
    override fun open(source: DocumentSource, password: String?): PdfDocumentHandle =
        when (source) {
            is DocumentSource.LocalFile -> openFile(source.file, password)
            is DocumentSource.ContentUri -> openUri(source.uri, password)
            is DocumentSource.Asset -> openAsset(source.path, password)
            is DocumentSource.Bytes -> openBytes(source.data, password)
            is DocumentSource.RemoteUrl -> openRemoteUrl(source, password)
        }

    private fun openFile(file: File, password: String?): PdfDocumentHandle {
        if (!file.isFile) {
            throw BilanPdfException("File does not exist: $file")
        }
        checkStructure(file)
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
            try {
                checkStructureDescriptor(descriptor)
            } catch (t: Throwable) {
                closeQuietly(descriptor)
                throw t
            }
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
            checkStructure(tempFile)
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
            checkStructure(tempFile)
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

    /**
     * Downloads [source] (or reuses its cache file), validates the result
     * structurally, and opens it. A caller-supplied cache file is kept on
     * close; an engine-created temporary file is deleted with the handle.
     */
    private fun openRemoteUrl(source: DocumentSource.RemoteUrl, password: String?): PdfDocumentHandle {
        val downloadTarget = source.cacheFile?.takeIf { it.isFile && it.length() > 0 }
            ?: downloadRemoteUrl(source, source.cacheFile ?: newTempFile())
        val callerOwned = source.cacheFile != null && downloadTarget == source.cacheFile
        try {
            checkStructure(downloadTarget)
            val descriptor =
                ParcelFileDescriptor.open(downloadTarget, ParcelFileDescriptor.MODE_READ_ONLY)
            return openDescriptor(descriptor, if (callerOwned) null else downloadTarget, password)
        } catch (e: BilanPdfException) {
            if (!callerOwned) downloadTarget.delete()
            throw e
        } catch (e: Exception) {
            if (!callerOwned) downloadTarget.delete()
            throw BilanPdfException("Failed to open downloaded PDF: ${downloadTarget}", e)
        }
    }

    private fun downloadRemoteUrl(source: DocumentSource.RemoteUrl, target: File): File {
        target.parentFile?.mkdirs()
        val connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = source.connectTimeoutMs
            readTimeout = source.readTimeoutMs
            instanceFollowRedirects = true
            source.headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw BilanPdfException("Remote PDF request failed with HTTP $code for ${source.url}")
            }
            // URLConnection.getContentLengthLong() requires API 24. Remote
            // PDF limits are well below Int.MAX_VALUE, so the legacy header
            // value is sufficient on the minSdk 21 path.
            val declared = connection.contentLength.toLong()
            if (declared > source.maxBytes) {
                throw BilanPdfException(
                    "Remote PDF exceeds the ${source.maxBytes}-byte limit: $declared bytes"
                )
            }
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > source.maxBytes) {
                            throw BilanPdfException(
                                "Remote PDF exceeds the ${source.maxBytes}-byte limit"
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            return target
        } catch (e: BilanPdfException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            target.delete()
            throw BilanPdfException("Failed to download remote PDF: ${source.url}", e)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Rejects inputs that cannot be PDFs before PDFium parses them.
     * Warnings (missing EOF marker) do not block opening.
     */
    private fun checkStructure(file: File) {
        val report = try {
            PdfStructureValidator.validate(file)
        } catch (e: IOException) {
            throw BilanPdfException("Cannot read document: $file", e)
        }
        if (report.isFatal) {
            throw CorruptPdfException(
                "Input is not a readable PDF (${report.fatalIssues.joinToString()}): $file"
            )
        }
    }

    private fun openBytes(data: ByteArray, password: String?): PdfDocumentHandle {
        val report = PdfStructureValidator.validate(data)
        if (report.isFatal) {
            throw CorruptPdfException(
                "Input is not a readable PDF (${report.fatalIssues.joinToString()})"
            )
        }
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

    /**
     * Structural check over a seekable descriptor, restoring its offset
     * afterwards. Unreadable descriptors fall through to the engine,
     * which reports its own error.
     */
    private fun checkStructureDescriptor(descriptor: ParcelFileDescriptor) {
        val fd = descriptor.fileDescriptor
        val report = try {
            val size = Os.fstat(fd).st_size
            if (size <= 0L) {
                PdfStructureValidator.fromHeadTail(0, ByteArray(0), ByteArray(0))
            } else {
                val saved = Os.lseek(fd, 0, OsConstants.SEEK_CUR)
                try {
                    val headSize = minOf(size, PdfStructureValidator.HEADER_SEARCH_BYTES.toLong()).toInt()
                    val head = ByteArray(headSize)
                    Os.lseek(fd, 0, OsConstants.SEEK_SET)
                    readFully(fd, head)
                    val tailSize = minOf(size, PdfStructureValidator.EOF_SEARCH_BYTES.toLong()).toInt()
                    val tail = ByteArray(tailSize)
                    Os.lseek(fd, size - tailSize, OsConstants.SEEK_SET)
                    readFully(fd, tail)
                    PdfStructureValidator.fromHeadTail(size, head, tail)
                } finally {
                    Os.lseek(fd, saved, OsConstants.SEEK_SET)
                }
            }
        } catch (_: Exception) {
            return
        }
        if (report.isFatal) {
            throw CorruptPdfException(
                "Input is not a readable PDF (${report.fatalIssues.joinToString()})"
            )
        }
    }

    private fun readFully(fd: java.io.FileDescriptor, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = Os.read(fd, buffer, offset, buffer.size - offset)
            if (read <= 0) break
            offset += read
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

package com.bilandesgin.bilanpdf.duplicates

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.bilandesgin.bilanpdf.BilanPdfException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Streams a document through SHA-256 with constant memory.
 *
 * Size and modification time are read before and after hashing; if they change,
 * [FileChangedDuringScanException] is thrown instead of storing a stale hash.
 */
class ContentResolverDocumentHasher @JvmOverloads constructor(
    private val contentResolver: ContentResolver,
    private val bufferSize: Int = DEFAULT_BUFFER_SIZE
) : DocumentHasher {

    override suspend fun metadata(uri: Uri): DocumentMetadata? = withContext(Dispatchers.IO) {
        readMetadata(uri)?.let { DocumentMetadata(it.sizeBytes, it.lastModified) }
    }

    override suspend fun hash(uri: Uri): FileFingerprint = withContext(Dispatchers.IO) {
        val before = readMetadata(uri)
            ?: throw BilanPdfException("Cannot read metadata for $uri")

        val digest = MessageDigest.getInstance(SHA_256)
        var total = 0L

        contentResolver.openInputStream(uri).use { input ->
            if (input == null) {
                throw BilanPdfException("Cannot open $uri")
            }

            val buffer = ByteArray(bufferSize)
            var zeroReads = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) {
                    // A broken stream must not spin forever.
                    if (++zeroReads > MAX_ZERO_READS) {
                        throw BilanPdfException("Stream stalled while hashing $uri")
                    }
                    continue
                }
                zeroReads = 0
                digest.update(buffer, 0, read)
                total += read
            }
        }

        val after = readMetadata(uri)
            ?: throw BilanPdfException("Cannot re-read metadata for $uri")

        val sizeMismatch = after.sizeBytes >= 0 && (before.sizeBytes != after.sizeBytes || total != after.sizeBytes)
        if (before != after || sizeMismatch) {
            throw FileChangedDuringScanException("File changed while hashing: $uri")
        }

        FileFingerprint(
            sizeBytes = total,
            sha256 = digest.digest().toHex(),
            lastModified = after.lastModified
        )
    }

    override fun openStream(uri: Uri): java.io.InputStream? =
        contentResolver.openInputStream(uri)

    private data class SourceMetadata(
        val sizeBytes: Long,
        val lastModified: Long
    )

    private fun readMetadata(uri: Uri): SourceMetadata? =
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> uri.path?.let(::File)
                ?.takeIf { it.isFile }
                ?.let { SourceMetadata(it.length(), it.lastModified()) }

            ContentResolver.SCHEME_CONTENT -> readContentMetadata(uri)

            else -> null
        }

    private fun readContentMetadata(uri: Uri): SourceMetadata? {
        val projection = arrayOf(
            OpenableColumns.SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        return try {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null

                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else -1L

                val modifiedIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val modified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) cursor.getLong(modifiedIndex) else 0L

                SourceMetadata(size, modified)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun ByteArray.toHex(): String {
        val hex = "0123456789abcdef"
        val chars = CharArray(size * 2)
        for (i in indices) {
            val value = this[i].toInt() and 0xFF
            chars[i * 2] = hex[value ushr 4]
            chars[i * 2 + 1] = hex[value and 0x0F]
        }
        return String(chars)
    }

    private companion object {
        const val SHA_256 = "SHA-256"
        const val DEFAULT_BUFFER_SIZE = 64 * 1024
        const val MAX_ZERO_READS = 16
    }
}

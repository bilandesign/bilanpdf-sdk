package com.bilandesgin.bilanpdf.storage.repository

import android.content.ContentResolver
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.bilandesgin.bilanpdf.storage.db.DocumentWithLocations
import com.bilandesgin.bilanpdf.storage.db.LibraryDao
import com.bilandesgin.bilanpdf.storage.db.RecentDocument
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentLocationEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentTagEntity
import com.bilandesgin.bilanpdf.storage.db.entity.FolderEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingSessionEntity
import com.bilandesgin.bilanpdf.storage.db.entity.TagEntity
import com.bilandesgin.bilanpdf.storage.model.AccessState
import com.bilandesgin.bilanpdf.storage.model.DocumentTitle
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local document library backed by Room and the Storage Access Framework.
 *
 * The original files are never copied, moved or deleted. Removing a document
 * from the library only removes our database record.
 */
class LibraryRepository(
    private val dao: LibraryDao,
    private val contentResolver: ContentResolver,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Registers [uri] in the library, or refreshes its metadata if already known.
     *
     * @return null when the URI is unreadable or is not a PDF.
     */
    suspend fun addDocument(uri: Uri, folderId: Long? = null): AddDocumentResult? =
        withContext(ioDispatcher) {
            val metadata = readMetadata(uri) ?: return@withContext null
            if (!hasPdfHeader(uri)) return@withContext null
            persistPermission(uri)

            val now = clock()
            val existing = dao.findLocation(uri.toString())

            if (existing != null) {
                dao.updateLocation(
                    existing.copy(
                        displayName = metadata.displayName,
                        sizeBytes = metadata.sizeBytes,
                        lastModified = metadata.lastModified,
                        folderId = folderId ?: existing.folderId,
                        accessState = AccessState.OK,
                        lastSeenAt = now
                    )
                )
                return@withContext AddDocumentResult(existing.documentId, existing.id, isNew = false)
            }

            // The DAO runs both inserts in one transaction: a failure cannot
            // leave a document row without a location.
            val ids = dao.insertDocumentWithLocation(
                document = DocumentEntity(
                    title = titleFrom(metadata.displayName),
                    createdAt = now,
                    updatedAt = now
                ),
                location = DocumentLocationEntity(
                    documentId = 0,
                    uri = uri.toString(),
                    displayName = metadata.displayName,
                    sizeBytes = metadata.sizeBytes,
                    lastModified = metadata.lastModified,
                    folderId = folderId,
                    accessState = AccessState.OK,
                    addedAt = now,
                    lastSeenAt = now
                )
            )

            AddDocumentResult(ids[0], ids[1], isNew = true)
        }

    /**
     * Registers [treeUri] as a folder and indexes every PDF below it.
     * Re-scanning the same tree updates existing locations instead of duplicating them.
     */
    suspend fun addFolder(
        treeUri: Uri,
        onProgress: ((discovered: Int) -> Unit)? = null
    ): FolderScanResult = withContext(ioDispatcher) {
        persistPermission(treeUri)

        val now = clock()
        dao.insertFolder(
            FolderEntity(
                treeUri = treeUri.toString(),
                displayName = folderDisplayName(treeUri),
                addedAt = now
            )
        )
        val folder = dao.findFolder(treeUri.toString())
            ?: error("Folder was not persisted: $treeUri")

        var discovered = 0
        var added = 0
        var skipped = 0
        var failed = 0

        for (child in listPdfDocuments(treeUri)) {
            discovered++
            onProgress?.invoke(discovered)
            val result = try {
                addDocument(child, folder.id)
            } catch (_: Exception) {
                null
            }
            when {
                result == null -> failed++
                result.isNew -> added++
                else -> skipped++
            }
        }

        FolderScanResult(
            folderId = folder.id,
            discovered = discovered,
            added = added,
            skipped = skipped,
            failed = failed
        )
    }

    suspend fun listDocuments(): List<DocumentWithLocations> = dao.documentsWithLocations()

    suspend fun listFavorites(): List<DocumentWithLocations> =
        dao.favoriteDocumentsWithLocations()

    /** Matches document titles or tag names. */
    suspend fun searchDocuments(query: String, limit: Int = 20): List<DocumentWithLocations> {
        require(limit > 0) { "limit must be positive" }
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        return dao.searchDocuments(clean, limit)
    }

    suspend fun setFavorite(documentId: Long, favorite: Boolean) {
        dao.setFavorite(documentId, favorite, clock())
    }

    /** Starts a reading session and returns its id. */
    suspend fun recordSessionStart(documentId: Long): Long =
        dao.insertSession(ReadingSessionEntity(documentId = documentId, startedAt = clock()))

    suspend fun updateSessionPage(sessionId: Long, page: Int) {
        if (page >= 0) dao.updateSessionPage(sessionId, page)
    }

    suspend fun recentDocuments(limit: Int = 20): List<RecentDocument> {
        require(limit > 0) { "limit must be positive" }
        return dao.recentDocuments(limit)
    }

    /** Last open time per document, for sorting the library. */
    suspend fun lastOpenedTimes(): Map<Long, Long> =
        dao.lastOpenedTimes().associate { it.documentId to it.lastOpenedAt }

    suspend fun statistics(): LibraryStatistics = LibraryStatistics(
        documentCount = dao.documentCount(),
        locationCount = dao.locationCount(),
        totalSizeBytes = dao.totalSizeBytes(),
        favoriteCount = dao.favoriteCount(),
        tagCount = dao.tagCount(),
        sessionCount = dao.sessionCount()
    )

    /** Creates the tag if needed, then attaches it to [documentId]. */
    suspend fun addTag(documentId: Long, name: String): TagEntity {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "tag name must not be empty" }

        val tag = dao.findTag(clean) ?: run {
            dao.insertTag(TagEntity(name = clean, createdAt = clock()))
            dao.findTag(clean) ?: error("Tag was not persisted: $clean")
        }
        dao.insertDocumentTag(DocumentTagEntity(documentId = documentId, tagId = tag.id))
        return tag
    }

    suspend fun removeTag(documentId: Long, tagId: Long) =
        dao.deleteDocumentTag(documentId, tagId)

    suspend fun tags(documentId: Long): List<TagEntity> = dao.tagsForDocument(documentId)

    suspend fun allTags(): List<TagEntity> = dao.allTags()

    suspend fun documentsWithTag(tagId: Long): List<DocumentWithLocations> =
        dao.documentsWithTag(tagId)

    suspend fun document(documentId: Long): DocumentWithLocations? =
        dao.documentWithLocations(documentId)

    suspend fun updatePageCount(documentId: Long, pageCount: Int) {
        dao.updatePageCount(documentId, pageCount, clock())
    }

    suspend fun renameDocument(documentId: Long, title: String) {
        val clean = title.trim()
        require(clean.isNotEmpty()) { "title must not be empty" }
        dao.updateDocumentTitle(documentId, clean, clock())
    }

    suspend fun documentCount(): Int = dao.documentCount()

    /**
     * Removes one location from the library. If it was the last location of a
     * document, the document record and its reading data (bookmarks, notes,
     * annotations, progress, text index) are removed too, in one transaction.
     * The underlying file is untouched.
     */
    suspend fun removeLocation(locationId: Long): Boolean = withContext(ioDispatcher) {
        dao.deleteLocationAndDocumentIfEmpty(locationId)
    }

    /**
     * Deletes the file behind [locationId] from its original storage, then
     * removes the location from the library (dropping the document record and
     * its reading data when it was the last location).
     *
     * The caller must have confirmed with the user and hold delete permission
     * on the URI. Returns false when the file cannot be deleted (missing,
     * read-only provider, ...) and leaves the library untouched.
     */
    suspend fun deleteOriginal(locationId: Long): Boolean = withContext(ioDispatcher) {
        val location = dao.locationById(locationId) ?: return@withContext false
        if (!deleteFile(Uri.parse(location.uri))) return@withContext false
        dao.deleteLocationAndDocumentIfEmpty(locationId)
    }

    private fun deleteFile(uri: Uri): Boolean = try {
        when (uri.scheme) {
            ContentResolver.SCHEME_CONTENT -> DocumentsContract.deleteDocument(contentResolver, uri)
            ContentResolver.SCHEME_FILE -> uri.path?.let { File(it).delete() } ?: false
            null -> uri.path?.let { File(it).delete() } ?: false
            else -> false
        }
    } catch (_: Exception) {
        false
    }

    suspend fun markAccessState(uri: Uri, state: AccessState) {
        val location = dao.findLocation(uri.toString()) ?: return
        dao.updateLocation(location.copy(accessState = state, lastSeenAt = clock()))
    }

    suspend fun folders(): List<FolderEntity> = dao.allFolders()

    suspend fun folderLocationCount(folderId: Long): Int = dao.locationCountInFolder(folderId)

    /** Removes the folder record; documents and original files stay. */
    suspend fun removeFolder(folderId: Long) {
        dao.removeFolder(folderId)
    }

    /**
     * Points an existing location at a moved or renamed file and invalidates
     * its fingerprint, so the next duplicate scan verifies the new content.
     *
     * @return false when [uri] is unreadable or already used by another location.
     */
    suspend fun relinkLocation(locationId: Long, uri: Uri): Boolean =
        withContext(ioDispatcher) {
            val location = dao.locationById(locationId) ?: return@withContext false
            val metadata = readMetadata(uri) ?: return@withContext false

            val existing = dao.findLocation(uri.toString())
            if (existing != null && existing.id != locationId) return@withContext false

            persistPermission(uri)
            val now = clock()
            dao.updateLocation(
                location.copy(
                    uri = uri.toString(),
                    displayName = metadata.displayName,
                    sizeBytes = metadata.sizeBytes,
                    lastModified = metadata.lastModified,
                    accessState = AccessState.OK,
                    lastSeenAt = now
                )
            )
            dao.deleteFingerprint(locationId)
            dao.clearContentKey(location.documentId, now)
            true
        }

    // ---------------------------------------------------------------------
    // Metadata and tree access
    // ---------------------------------------------------------------------

    private data class Metadata(
        val displayName: String,
        val sizeBytes: Long,
        val lastModified: Long
    )

    private fun readMetadata(uri: Uri): Metadata? =
        when (uri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> readFileMetadata(uri)
            ContentResolver.SCHEME_CONTENT -> readContentMetadata(uri)
            else -> null
        }

    /**
     * PDF readers accept a header anywhere in the first 1 KB, so check that
     * window instead of requiring the file to start with `%PDF-`.
     */
    private fun hasPdfHeader(uri: Uri): Boolean = try {
        contentResolver.openInputStream(uri)?.use { input ->
            val header = ByteArray(PDF_HEADER_WINDOW)
            var total = 0
            while (total < header.size) {
                val read = input.read(header, total, header.size - total)
                if (read <= 0) break
                total += read
            }
            String(header, 0, total, Charsets.ISO_8859_1).contains("%PDF-")
        } ?: false
    } catch (_: Exception) {
        false
    }

    private fun readFileMetadata(uri: Uri): Metadata? {
        val file = uri.path?.let(::File) ?: return null
        if (!file.isFile) return null
        return Metadata(file.name, file.length(), file.lastModified())
    }

    private fun readContentMetadata(uri: Uri): Metadata? {
        val projection = arrayOf(
            OpenableColumns.DISPLAY_NAME,
            OpenableColumns.SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        return try {
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null

                val name = cursor.stringOrNull(OpenableColumns.DISPLAY_NAME)
                    ?: uri.lastPathSegment
                    ?: "document.pdf"
                val mime = cursor.stringOrNull(DocumentsContract.Document.COLUMN_MIME_TYPE)

                if (mime != null && mime != MIME_PDF && !name.endsWith(".pdf", ignoreCase = true)) {
                    return@use null
                }

                Metadata(
                    displayName = name,
                    sizeBytes = cursor.longOrNull(OpenableColumns.SIZE) ?: -1L,
                    lastModified = cursor.longOrNull(DocumentsContract.Document.COLUMN_LAST_MODIFIED) ?: 0L
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun listPdfDocuments(treeUri: Uri): List<Uri> =
        when (treeUri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> listFilePdfs(treeUri)
            ContentResolver.SCHEME_CONTENT -> listDocumentTreePdfs(treeUri)
            else -> emptyList()
        }

    private fun listFilePdfs(treeUri: Uri): List<Uri> {
        val root = treeUri.path?.let(::File) ?: return emptyList()
        if (!root.isDirectory) return emptyList()

        return root.walkTopDown()
            .onEnter { it.name != ".git" }
            .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            .map { Uri.fromFile(it) }
            .toList()
    }

    private fun listDocumentTreePdfs(treeUri: Uri): List<Uri> {
        val rootId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return emptyList()
        }

        val result = mutableListOf<Uri>()
        collectChildren(treeUri, rootId, result, depth = 0)
        return result
    }

    private fun collectChildren(
        treeUri: Uri,
        parentDocumentId: String,
        out: MutableList<Uri>,
        depth: Int
    ) {
        if (depth > MAX_TREE_DEPTH) return

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        try {
            contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val documentId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: ""
                    val mime = cursor.getString(2) ?: ""

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        collectChildren(treeUri, documentId, out, depth + 1)
                    } else if (mime == MIME_PDF || name.endsWith(".pdf", ignoreCase = true)) {
                        out.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId))
                    }
                }
            }
        } catch (_: Exception) {
            // Unreadable subtree: skip it. The root failure surfaces as zero results.
        }
    }

    private fun persistPermission(uri: Uri) {
        if (uri.scheme?.lowercase() != ContentResolver.SCHEME_CONTENT) return
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Not persistable (for example a child of a tree grant); the
            // inherited grant still applies while the tree permission exists.
        }
    }

    private fun folderDisplayName(treeUri: Uri): String =
        when (treeUri.scheme?.lowercase()) {
            ContentResolver.SCHEME_FILE -> treeUri.path?.let(::File)?.name ?: treeUri.toString()
            else -> treeUri.lastPathSegment ?: treeUri.toString()
        }

    private fun titleFrom(displayName: String): String = DocumentTitle.from(displayName)

    private fun Cursor.stringOrNull(column: String): String? {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getString(index) else null
    }

    private fun Cursor.longOrNull(column: String): Long? {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getLong(index) else null
    }

    private companion object {
        const val MIME_PDF = "application/pdf"
        const val MAX_TREE_DEPTH = 32
        const val PDF_HEADER_WINDOW = 1024
    }
}

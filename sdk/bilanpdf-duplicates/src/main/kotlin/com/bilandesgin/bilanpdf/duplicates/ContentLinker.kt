package com.bilandesgin.bilanpdf.duplicates

import com.bilandesgin.bilanpdf.storage.db.LibraryDao
import com.bilandesgin.bilanpdf.storage.model.DocumentTitle

/**
 * Attaches a fingerprinted location to the logical document that owns its
 * content.
 *
 * - Identical content in another document merges both documents (reading data
 *   included) in one transaction.
 * - A location whose content no longer matches its document is detached, so
 *   the old document keeps its reading data.
 *
 * The location is re-read from the database because an earlier merge in the
 * same scan may have moved it.
 */
class ContentLinker(
    private val dao: LibraryDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun link(locationId: Long, contentKey: String) {
        val location = dao.locationById(locationId) ?: return
        val current = dao.documentById(location.documentId) ?: return
        val other = dao.documentByContentKey(contentKey, excludeId = current.id)
        val now = clock()

        // The file changed: split it from the old content instead of re-keying
        // the whole document and mixing two different PDFs.
        if (current.contentKey != null && current.contentKey != contentKey) {
            if (other != null) {
                dao.moveLocation(location.id, other.id)
            } else {
                dao.createDocumentForLocation(
                    locationId = location.id,
                    title = DocumentTitle.from(location.displayName),
                    contentKey = contentKey,
                    now = now
                )
            }
            return
        }

        if (other == null) {
            if (current.contentKey != contentKey) {
                dao.setContentKey(current.id, contentKey, now)
            }
            return
        }

        // Keep the older row as the survivor so the result is deterministic.
        val survivor = if (current.id < other.id) current else other
        val duplicate = if (survivor.id == current.id) other else current
        dao.mergeDocuments(survivor.id, duplicate.id, contentKey, now)
    }
}

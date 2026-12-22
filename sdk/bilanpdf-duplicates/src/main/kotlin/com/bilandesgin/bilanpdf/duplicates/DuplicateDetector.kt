package com.bilandesgin.bilanpdf.duplicates

import android.net.Uri
import com.bilandesgin.bilanpdf.storage.db.LibraryDao
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentLocationEntity
import com.bilandesgin.bilanpdf.storage.db.entity.LocationFingerprintEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Fingerprints document locations and groups byte-identical files.
 *
 * Fingerprints are cached per location and reused while size and modification
 * time are unchanged. Files are never deleted or modified.
 */
class DuplicateDetector(
    private val dao: LibraryDao,
    private val hasher: DocumentHasher,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val linker: ContentLinker = ContentLinker(dao, clock)
) {

    /** Hashes new or changed locations and returns a summary. */
    suspend fun scan(
        onProgress: ((processed: Int, total: Int) -> Unit)? = null
    ): ScanSummary = withContext(Dispatchers.IO) {
        var scanned = 0
        var cached = 0
        var failed = 0

        val locations = dao.documentsWithLocations().flatMap { it.locations }
        var processed = 0

        for (location in locations) {
            ensureActive()
            processed++
            onProgress?.invoke(processed, locations.size)

            val uri = Uri.parse(location.uri)
            val current = try {
                hasher.metadata(uri)
            } catch (_: Exception) {
                null
            }

            val existing = dao.fingerprint(location.id)
            if (existing != null &&
                current != null &&
                existing.algorithmVersion == ALGORITHM_VERSION &&
                existing.sizeBytes == current.sizeBytes &&
                existing.fileModifiedAt == current.lastModified
            ) {
                try {
                    linker.link(
                        location.id,
                        ContentKey.of(existing.sizeBytes, existing.sha256, existing.algorithmVersion)
                    )
                    cached++
                } catch (_: Exception) {
                    failed++
                }
                continue
            }

            try {
                val fingerprint = hasher.hash(uri)
                dao.upsertFingerprint(
                    LocationFingerprintEntity(
                        locationId = location.id,
                        sizeBytes = fingerprint.sizeBytes,
                        sha256 = fingerprint.sha256,
                        algorithmVersion = ALGORITHM_VERSION,
                        fileModifiedAt = fingerprint.lastModified,
                        verifiedAt = clock()
                    )
                )
                if (location.sizeBytes != fingerprint.sizeBytes ||
                    location.lastModified != fingerprint.lastModified
                ) {
                    dao.updateLocation(
                        location.copy(
                            sizeBytes = fingerprint.sizeBytes,
                            lastModified = fingerprint.lastModified,
                            lastSeenAt = clock()
                        )
                    )
                }
                linker.link(
                    location.id,
                    ContentKey.of(fingerprint.sizeBytes, fingerprint.sha256)
                )
                scanned++
            } catch (_: Exception) {
                failed++
            }
        }

        ScanSummary(
            scanned = scanned,
            cached = cached,
            failed = failed,
            duplicateGroups = findDuplicateGroups().size
        )
    }

    /**
     * Groups locations that share the same size and SHA-256, then confirms each
     * group byte by byte. A hash collision or a stale fingerprint therefore
     * cannot present two different files as duplicates.
     */
    suspend fun findDuplicateGroups(): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        val locationsById = dao.documentsWithLocations()
            .flatMap { it.locations }
            .associateBy { it.id }

        dao.allFingerprints()
            .groupBy { it.sizeBytes to it.sha256 }
            .filter { (_, group) -> group.size > 1 }
            .mapNotNull { (key, group) ->
                val locations = group.mapNotNull { locationsById[it.locationId] }
                    .sortedBy { it.displayName }
                if (locations.size < 2) return@mapNotNull null

                val verified = verifyByteIdentical(locations)
                if (verified.size < 2) {
                    null
                } else {
                    DuplicateGroup(
                        sizeBytes = key.first,
                        sha256 = key.second,
                        locations = verified
                    )
                }
            }
            .sortedWith(compareByDescending<DuplicateGroup> { it.locations.size }.thenBy { it.sha256 })
    }

    /**
     * Keeps the locations whose bytes equal the first location's. Unreadable
     * candidates are dropped from the confirmed group.
     */
    private suspend fun verifyByteIdentical(
        locations: List<DocumentLocationEntity>
    ): List<DocumentLocationEntity> {
        val reference = locations.first()
        return locations.filter { candidate ->
            if (candidate.id == reference.id) {
                true
            } else {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                sameContents(reference.uri, candidate.uri)
            }
        }
    }

    private fun sameContents(first: String, second: String): Boolean {
        val firstStream = hasher.openStream(Uri.parse(first)) ?: return false
        val secondStream = hasher.openStream(Uri.parse(second)) ?: run {
            firstStream.close()
            return false
        }

        return try {
            firstStream.use { a -> secondStream.use { b -> streamsEqual(a, b) } }
        } catch (_: Exception) {
            false
        }
    }

    private fun streamsEqual(first: InputStream, second: InputStream): Boolean {
        val bufferA = ByteArray(BUFFER_SIZE)
        val bufferB = ByteArray(BUFFER_SIZE)
        while (true) {
            val readA = readFully(first, bufferA)
            val readB = readFully(second, bufferB)
            if (readA != readB) return false
            if (readA <= 0) return true
            for (index in 0 until readA) {
                if (bufferA[index] != bufferB[index]) return false
            }
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read < 0) break
            if (read == 0) continue
            total += read
        }
        return total
    }

    companion object {
        const val ALGORITHM_VERSION: Int = 1
        private const val BUFFER_SIZE = 64 * 1024
    }
}

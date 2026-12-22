package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * SHA-256 fingerprint of one document location.
 *
 * [fileModifiedAt] and [sizeBytes] are captured at verification time so a
 * stale fingerprint can be detected when the underlying file changes.
 */
@Entity(
    tableName = "location_fingerprints",
    foreignKeys = [
        ForeignKey(
            entity = DocumentLocationEntity::class,
            parentColumns = ["id"],
            childColumns = ["locationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("sha256"),
        Index("sizeBytes")
    ]
)
data class LocationFingerprintEntity(
    @PrimaryKey val locationId: Long,
    val sizeBytes: Long,
    val sha256: String,
    val algorithmVersion: Int,
    val fileModifiedAt: Long,
    val verifiedAt: Long
)

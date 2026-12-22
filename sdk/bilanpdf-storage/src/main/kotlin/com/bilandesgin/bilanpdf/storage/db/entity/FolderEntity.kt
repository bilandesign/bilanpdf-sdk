package com.bilandesgin.bilanpdf.storage.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A directory tree granted by the user through the Storage Access Framework. */
@Entity(
    tableName = "folders",
    indices = [Index(value = ["treeUri"], unique = true)]
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val treeUri: String,
    val displayName: String,
    val addedAt: Long
)

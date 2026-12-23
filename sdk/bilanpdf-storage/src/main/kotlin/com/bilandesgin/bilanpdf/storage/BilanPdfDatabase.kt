package com.bilandesgin.bilanpdf.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.bilandesgin.bilanpdf.storage.db.Converters
import com.bilandesgin.bilanpdf.storage.db.DocumentTextDao
import com.bilandesgin.bilanpdf.storage.db.LibraryDao
import com.bilandesgin.bilanpdf.storage.db.ReadingDao
import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationEntity
import com.bilandesgin.bilanpdf.storage.db.executeStatement
import com.bilandesgin.bilanpdf.storage.db.entity.AnnotationRectEntity
import com.bilandesgin.bilanpdf.storage.db.entity.BookmarkEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentLocationEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentTagEntity
import com.bilandesgin.bilanpdf.storage.db.entity.DocumentTextEntity
import com.bilandesgin.bilanpdf.storage.db.entity.FolderEntity
import com.bilandesgin.bilanpdf.storage.db.entity.LocationFingerprintEntity
import com.bilandesgin.bilanpdf.storage.db.entity.PrivateNoteEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingProgressEntity
import com.bilandesgin.bilanpdf.storage.db.entity.ReadingSessionEntity
import com.bilandesgin.bilanpdf.storage.db.entity.TagEntity

@Database(
    entities = [
        DocumentEntity::class,
        DocumentLocationEntity::class,
        FolderEntity::class,
        LocationFingerprintEntity::class,
        BookmarkEntity::class,
        AnnotationEntity::class,
        AnnotationRectEntity::class,
        PrivateNoteEntity::class,
        ReadingProgressEntity::class,
        DocumentTextEntity::class,
        ReadingSessionEntity::class,
        TagEntity::class,
        DocumentTagEntity::class
    ],
    version = 9,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class BilanPdfDatabase : RoomDatabase() {

    abstract fun libraryDao(): LibraryDao

    abstract fun readingDao(): ReadingDao

    abstract fun textDao(): DocumentTextDao

    companion object {
        const val DEFAULT_NAME = "bilanpdf.db"

        /**
         * Adds the fingerprint table introduced by duplicate detection.
         * No existing user data is touched.
         */
        @JvmField
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `location_fingerprints` (" +
                        "`locationId` INTEGER NOT NULL, " +
                        "`sizeBytes` INTEGER NOT NULL, " +
                        "`sha256` TEXT NOT NULL, " +
                        "`algorithmVersion` INTEGER NOT NULL, " +
                        "`fileModifiedAt` INTEGER NOT NULL, " +
                        "`verifiedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`locationId`), " +
                        "FOREIGN KEY(`locationId`) REFERENCES `document_locations`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_location_fingerprints_sha256` " +
                        "ON `location_fingerprints` (`sha256`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_location_fingerprints_sizeBytes` " +
                        "ON `location_fingerprints` (`sizeBytes`)"
                )
            }
        }

        /** Adds bookmarks, annotations, private notes and reading progress. */
        @JvmField
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`documentId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`label` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bookmarks_documentId` ON `bookmarks` (`documentId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `annotations` (" +
                        "`id` TEXT NOT NULL, " +
                        "`documentId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`color` INTEGER NOT NULL, " +
                        "`contents` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_annotations_documentId` ON `annotations` (`documentId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_annotations_documentId_pageIndex` " +
                        "ON `annotations` (`documentId`, `pageIndex`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `annotation_rects` (" +
                        "`annotationId` TEXT NOT NULL, " +
                        "`rectIndex` INTEGER NOT NULL, " +
                        "`left` REAL NOT NULL, " +
                        "`top` REAL NOT NULL, " +
                        "`right` REAL NOT NULL, " +
                        "`bottom` REAL NOT NULL, " +
                        "PRIMARY KEY(`annotationId`, `rectIndex`), " +
                        "FOREIGN KEY(`annotationId`) REFERENCES `annotations`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_annotation_rects_annotationId` " +
                        "ON `annotation_rects` (`annotationId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `private_notes` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`documentId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`quote` TEXT, " +
                        "`note` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_private_notes_documentId` ON `private_notes` (`documentId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_private_notes_documentId_pageIndex` " +
                        "ON `private_notes` (`documentId`, `pageIndex`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_progress` (" +
                        "`documentId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`scrollY` INTEGER NOT NULL, " +
                        "`zoom` REAL NOT NULL, " +
                        "`displayMode` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`documentId`), " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
            }
        }

        /** Adds the extracted page-text table used by search indexing. */
        @JvmField
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `document_text` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`documentId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`normalizedText` TEXT NOT NULL, " +
                        "`extractedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_document_text_documentId` " +
                        "ON `document_text` (`documentId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_document_text_documentId_pageIndex` " +
                        "ON `document_text` (`documentId`, `pageIndex`)"
                )
            }
        }

        /**
         * Adds the FTS4 index over extracted page text, its sync triggers, and
         * rebuilds the index from existing rows.
         */
        @JvmField
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `document_text_fts` " +
                        "USING FTS4(`normalizedText` TEXT NOT NULL, tokenize=unicode61, content=`document_text`)"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_document_text_fts_BEFORE_UPDATE " +
                        "BEFORE UPDATE ON `document_text` BEGIN " +
                        "DELETE FROM `document_text_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_document_text_fts_BEFORE_DELETE " +
                        "BEFORE DELETE ON `document_text` BEGIN " +
                        "DELETE FROM `document_text_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_document_text_fts_AFTER_UPDATE " +
                        "AFTER UPDATE ON `document_text` BEGIN " +
                        "INSERT INTO `document_text_fts`(`docid`, `normalizedText`) " +
                        "VALUES (NEW.`rowid`, NEW.`normalizedText`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_document_text_fts_AFTER_INSERT " +
                        "AFTER INSERT ON `document_text` BEGIN " +
                        "INSERT INTO `document_text_fts`(`docid`, `normalizedText`) " +
                        "VALUES (NEW.`rowid`, NEW.`normalizedText`); END"
                )
                db.execSQL("INSERT INTO document_text_fts(document_text_fts) VALUES('rebuild')")
            }
        }

        /**
         * Adds the content identity used to merge identical files into one
         * logical document. Existing rows get a null key and are linked by the
         * next duplicate scan.
         */
        @JvmField
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `documents` ADD COLUMN `contentKey` TEXT")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_documents_contentKey` " +
                        "ON `documents` (`contentKey`)"
                )
            }
        }

        /** Adds the favorite flag and the reading-session history. */
        @JvmField
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `documents` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`documentId` INTEGER NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`lastPage` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_sessions_documentId` " +
                        "ON `reading_sessions` (`documentId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reading_sessions_startedAt` " +
                        "ON `reading_sessions` (`startedAt`)"
                )
            }
        }

        /** Adds user tags and their many-to-many link with documents. */
        @JvmField
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tags` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `document_tags` (" +
                        "`documentId` INTEGER NOT NULL, " +
                        "`tagId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`documentId`, `tagId`), " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_document_tags_documentId` " +
                        "ON `document_tags` (`documentId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_document_tags_tagId` " +
                        "ON `document_tags` (`tagId`)"
                )
            }
        }

        /**
         * Moves the search index from Room's FTS4 to FTS5 (native bm25) and
         * rebuilds it from document_text. Runs on the bundled SQLite driver,
         * which provides FTS5 on every API level.
         */
        @JvmField
        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                com.bilandesgin.bilanpdf.storage.db.SearchIndex.migrate { sql ->
                    db.execSQL(sql)
                }
            }

            override fun migrate(connection: androidx.sqlite.SQLiteConnection) {
                com.bilandesgin.bilanpdf.storage.db.SearchIndex.migrate { sql ->
                    connection.executeStatement(sql)
                }
            }
        }

        @JvmStatic
        @JvmOverloads
        fun build(context: Context, name: String = DEFAULT_NAME): BilanPdfDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                BilanPdfDatabase::class.java,
                name
            )
                .setDriver(androidx.sqlite.driver.bundled.BundledSQLiteDriver())
                .addCallback(com.bilandesgin.bilanpdf.storage.db.SearchIndexCallback)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9
                )
                .build()
    }
}

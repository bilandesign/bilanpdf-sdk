package com.bilandesgin.bilanpdf.storage.db

import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * FTS5 search index over `document_text.normalizedText`.
 *
 * It is not a Room entity: the table and its triggers are created here (for
 * new databases and by the 8→9 migration), so Room's schema validation ignores
 * them while the DAO queries them with raw SQL.
 */
internal object SearchIndex {

    private val legacyTriggers = listOf(
        "BEFORE_UPDATE",
        "BEFORE_DELETE",
        "AFTER_UPDATE",
        "AFTER_INSERT"
    )

    private val createStatements = listOf(
        "CREATE VIRTUAL TABLE IF NOT EXISTS document_text_fts USING fts5(" +
            "normalizedText, content='document_text', content_rowid='id', " +
            "tokenize='unicode61')",
        "CREATE TRIGGER IF NOT EXISTS document_text_fts_ai AFTER INSERT ON document_text BEGIN " +
            "INSERT INTO document_text_fts(rowid, normalizedText) " +
            "VALUES (new.id, new.normalizedText); END",
        "CREATE TRIGGER IF NOT EXISTS document_text_fts_ad AFTER DELETE ON document_text BEGIN " +
            "INSERT INTO document_text_fts(document_text_fts, rowid, normalizedText) " +
            "VALUES ('delete', old.id, old.normalizedText); END",
        "CREATE TRIGGER IF NOT EXISTS document_text_fts_au AFTER UPDATE ON document_text BEGIN " +
            "INSERT INTO document_text_fts(document_text_fts, rowid, normalizedText) " +
            "VALUES ('delete', old.id, old.normalizedText); " +
            "INSERT INTO document_text_fts(rowid, normalizedText) " +
            "VALUES (new.id, new.normalizedText); END"
    )

    private const val REBUILD =
        "INSERT INTO document_text_fts(document_text_fts) VALUES('rebuild')"

    /** Drops the Room-managed FTS4 table and its content-sync triggers, then builds FTS5. */
    fun migrate(exec: (String) -> Unit) {
        legacyTriggers.forEach {
            exec("DROP TRIGGER IF EXISTS room_fts_content_sync_document_text_fts_$it")
        }
        exec("DROP TABLE IF EXISTS document_text_fts")
        create(exec)
        exec(REBUILD)
    }

    fun create(exec: (String) -> Unit) {
        createStatements.forEach(exec)
    }
}

/** Runs one statement on a driver connection. */
internal fun SQLiteConnection.executeStatement(sql: String) {
    val statement = prepare(sql)
    try {
        statement.step()
    } finally {
        statement.close()
    }
}

/**`n * Creates the FTS5 index when Room creates a fresh database.`n *`n * ``BilanPdfDatabase.build`` adds it automatically; add it manually when you`n * build the database yourself (for example an in-memory test database).`n */
object SearchIndexCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        SearchIndex.create { sql -> db.execSQL(sql) }
    }

    override fun onCreate(connection: SQLiteConnection) {
        SearchIndex.create { sql -> connection.executeStatement(sql) }
    }
}

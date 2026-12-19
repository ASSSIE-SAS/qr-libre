package co.asssie.qrlibre.data.persistence

import android.database.sqlite.SQLiteDatabase

/**
 * SQLite schema and upgrade statements for [CapturesDb]. Kept separate from
 * the data access methods so the migration rules are easy to read and test.
 */
internal object CapturesSchema {
    internal const val DB_NAME = "qr_libre.db"
    internal const val DB_VERSION = 7
    private const val DEFAULT_LIMIT = 500

    internal val CREATE_CAPTURES_TABLE_SQL =
        """
        CREATE TABLE captures(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            `package` TEXT NOT NULL,
            app TEXT NOT NULL,
            title TEXT NOT NULL,
            body TEXT NOT NULL,
            epoch_ms INTEGER NOT NULL,
            verdict TEXT,
            source TEXT NOT NULL DEFAULT 'notification',
            verified INTEGER NOT NULL DEFAULT 0,
            observation_seq INTEGER
        )
        """.trimIndent()

    internal const val CREATE_OBSERVATION_SEQ_INDEX_SQL =
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_captures_observation_seq " +
            "ON captures(observation_seq) WHERE observation_seq IS NOT NULL"

    internal const val CREATE_RADAR_ACCOUNTS_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS radar_accounts(" +
            "entity_key TEXT PRIMARY KEY, " +
            "display_name TEXT NOT NULL, " +
            "product TEXT NOT NULL, " +
            "marked INTEGER NOT NULL DEFAULT 0, " +
            "updated_at INTEGER NOT NULL)"

    internal const val CREATE_RADAR_MOVEMENTS_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS radar_movements(" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "entity_key TEXT NOT NULL, " +
            "amount_minor INTEGER NOT NULL, " +
            "occurred_at_ms INTEGER NOT NULL, " +
            "source TEXT NOT NULL, " +
            "counterparty TEXT, " +
            "created_at INTEGER NOT NULL)"

    internal const val ADD_OBSERVATION_SEQ_COLUMN_SQL =
        "ALTER TABLE captures ADD COLUMN observation_seq INTEGER"

    internal const val ADD_RADAR_COUNTERPARTY_COLUMN_SQL =
        "ALTER TABLE radar_movements ADD COLUMN counterparty TEXT"

    /**
     * Statements that bring an upgraded table to the version 5 schema,
     * given the column names it has now. The column is added only when
     * missing (a version 4 table may already have it); the index statement
     * is idempotent, so it always runs.
     */
    internal fun observationSeqUpgradeStatements(existingColumns: Set<String>): List<String> =
        buildList {
            if ("observation_seq" !in existingColumns) add(ADD_OBSERVATION_SEQ_COLUMN_SQL)
            add(CREATE_OBSERVATION_SEQ_INDEX_SQL)
        }

    /** Column names of the captures table as SQLite reports them. */
    internal fun captureColumnNames(db: SQLiteDatabase): Set<String> =
        db.rawQuery("PRAGMA table_info(captures)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(nameIndex))
            }
        }

    internal val CAPTURE_COLUMNS =
        arrayOf(
            "id",
            "`package`",
            "app",
            "title",
            "body",
            "epoch_ms",
            "verdict",
            "source",
            "verified",
            "observation_seq",
        )
}

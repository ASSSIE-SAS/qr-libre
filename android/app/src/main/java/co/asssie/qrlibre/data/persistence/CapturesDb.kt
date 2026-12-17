package co.asssie.qrlibre.data.persistence
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import co.asssie.qrlibre.data.transfer.ImportSummary
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.CaptureSource
import co.asssie.qrlibre.domain.Verdict
import co.asssie.qrlibre.domain.blocksDuplicateNotification

class CapturesDb private constructor(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_CAPTURES_TABLE_SQL)
        db.execSQL("CREATE INDEX idx_captures_epoch_ms ON captures(epoch_ms DESC)")
        db.execSQL(CREATE_OBSERVATION_SEQ_INDEX_SQL)
        db.execSQL(CREATE_RADAR_ACCOUNTS_TABLE_SQL)
        db.execSQL(CREATE_RADAR_MOVEMENTS_TABLE_SQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 2 adds the owner's classification. Existing rows keep their
        // data and get a null verdict; the table is never dropped.
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE captures ADD COLUMN verdict TEXT")
        }
        // Version 3 records where each capture came from and whether its
        // provider was verified. Existing rows become unverified notifications.
        if (oldVersion < 3) {
            db.execSQL(
                "ALTER TABLE captures ADD COLUMN source TEXT NOT NULL DEFAULT 'notification'",
            )
            db.execSQL("ALTER TABLE captures ADD COLUMN verified INTEGER NOT NULL DEFAULT 0")
        }
        // Version 5 adds the email observation sequence and its unique index.
        // Version 4 declared them only for fresh installs, so a phone may be at
        // 4 without the column; the step checks the live schema instead of
        // trusting the version number, and is safe to run on either state.
        if (oldVersion < 5) {
            for (sql in observationSeqUpgradeStatements(captureColumnNames(db))) {
                db.execSQL(sql)
            }
        }
        // Version 6 adds the radar tables. The captures table is left untouched.
        if (oldVersion < 6) {
            db.execSQL(CREATE_RADAR_ACCOUNTS_TABLE_SQL)
            db.execSQL(CREATE_RADAR_MOVEMENTS_TABLE_SQL)
        }
        // Version 7 adds the outgoing recipient for email-generated debits.
        if (oldVersion < 7) {
            val hasCounterparty = db.rawQuery("PRAGMA table_info(radar_movements)", null)
                .use { cursor ->
                    var found = false
                    while (!found && cursor.moveToNext()) {
                        found = cursor.getString(1) == "counterparty"
                    }
                    found
                }
            if (!hasCounterparty) {
                db.execSQL(ADD_RADAR_COUNTERPARTY_COLUMN_SQL)
            }
        }
    }

    /** Returns the new row id, or -1 when the insert failed. */
    fun insertCapture(
        packageName: String,
        app: String,
        title: String,
        body: String,
        epochMs: Long,
        source: CaptureSource = CaptureSource.NOTIFICATION,
        verified: Boolean = false,
        observationSeq: Long? = null,
    ): Long {
        val values = ContentValues().apply {
            put("`package`", packageName)
            put("app", app)
            put("title", title)
            put("body", body)
            put("epoch_ms", epochMs)
            put("source", source.wire)
            put("verified", if (verified) 1 else 0)
            if (observationSeq != null) put("observation_seq", observationSeq)
        }
        return writableDatabase.insert("captures", null, values)
    }

    /**
     * True when an identical capture was stored within [windowMs] of
     * [epochMs]. The listener gets `onNotificationPosted` more than once for a
     * single post; this guard keeps the second callback from inserting a row.
     * An unverified email mirror is skipped, see [blocksDuplicateNotification].
     */
    fun hasRecentDuplicate(
        packageName: String,
        title: String,
        body: String,
        epochMs: Long,
        windowMs: Long = 3_000,
    ): Boolean = readableDatabase.rawQuery(
        "SELECT source, verified FROM captures " +
            "WHERE `package` = ? AND title = ? AND body = ? " +
            "AND epoch_ms BETWEEN ? AND ?",
        arrayOf(
            packageName,
            title,
            body,
            (epochMs - windowMs).toString(),
            (epochMs + windowMs).toString(),
        ),
    ).use { cursor ->
        var duplicate = false
        while (!duplicate && cursor.moveToNext()) {
            duplicate = blocksDuplicateNotification(
                existingSource = CaptureSource.fromWire(if (cursor.isNull(0)) null else cursor.getString(0)),
                existingVerified = cursor.getInt(1) != 0,
            )
        }
        duplicate
    }

    /** Newest first. The history screen keeps a bounded list. */
    fun recentCaptures(limit: Int = DEFAULT_LIMIT): List<Capture> {
        val captures = mutableListOf<Capture>()
        readableDatabase.query(
            "captures",
            CAPTURE_COLUMNS,
            null,
            null,
            null,
            null,
            "epoch_ms DESC, id DESC",
            limit.toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                captures += cursor.toCapture()
            }
        }
        return captures
    }

    /**
     * Every row in [startMsInclusive, endMsExclusive), newest first, without
     * the display limit. The history counts today's visible notices from these
     * rows, so a truncated list can never shrink the counter.
     */
    fun capturesBetween(startMsInclusive: Long, endMsExclusive: Long): List<Capture> {
        val captures = mutableListOf<Capture>()
        readableDatabase.query(
            "captures",
            CAPTURE_COLUMNS,
            "epoch_ms >= ? AND epoch_ms < ?",
            arrayOf(startMsInclusive.toString(), endMsExclusive.toString()),
            null,
            null,
            "epoch_ms DESC, id DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                captures += cursor.toCapture()
            }
        }
        return captures
    }

    /** Stores the owner's classification, or clears it when [verdict] is null. */
    fun setVerdict(id: Long, verdict: Verdict?) {
        val values = ContentValues().apply {
            if (verdict == null) putNull("verdict") else put("verdict", verdict.wire)
        }
        writableDatabase.update("captures", values, "id = ?", arrayOf(id.toString()))
    }

    /**
     * True when the email observation with this merchant sequence is already in
     * the list. Its time is not a key: an observation without its own timestamp
     * falls back to "now", so two runs would otherwise look different.
     */
    fun hasObservation(sequence: Long): Boolean = readableDatabase.rawQuery(
        "SELECT 1 FROM captures WHERE observation_seq = ? LIMIT 1",
        arrayOf(sequence.toString()),
    ).use { cursor -> cursor.moveToFirst() }

    /**
     * Marks as unverified the email rows that mirror the observations in
     * [demotions]. It only ever clears the verified flag, never sets it, so a
     * wrong match can hide a payment from the verified total but never add
     * one. A row with an `observation_seq` is matched by that sequence; a row
     * written before the link existed is matched by its exact shape and time,
     * which is only possible when the observation carried a readable time.
     * Returns how many rows changed.
     */
    internal fun demoteEmailRows(demotions: List<EmailHistoryDemotion>): Int {
        if (demotions.isEmpty()) return 0
        var changed = 0
        val db = writableDatabase
        val unverified = ContentValues().apply { put("verified", 0) }
        db.beginTransaction()
        try {
            for (demotion in demotions) {
                changed += db.update(
                    "captures",
                    unverified,
                    "source = ? AND verified = 1 AND observation_seq = ?",
                    arrayOf(CaptureSource.EMAIL.wire, demotion.seq.toString()),
                )
                for (legacy in demotion.legacy) {
                    changed += db.update(
                        "captures",
                        unverified,
                        "source = ? AND verified = 1 AND observation_seq IS NULL " +
                            "AND `package` = ? AND title = ? AND body = ? AND epoch_ms = ?",
                        arrayOf(
                            CaptureSource.EMAIL.wire,
                            legacy.packageName,
                            legacy.title,
                            legacy.body,
                            legacy.epochMs.toString(),
                        ),
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return changed
    }

    /**
     * Gives the observation identity to an email row written before the column
     * existed (0.8.4 mirrored Nequi). Exact on purpose — same package, title,
     * body and instant — so a different payment with the same amount is never
     * adopted, and the backfill cannot duplicate what 0.8.4 already showed.
     */
    fun adoptExactObservation(
        packageName: String,
        title: String,
        body: String,
        epochMs: Long,
        sequence: Long,
    ): Boolean {
        val values = ContentValues().apply { put("observation_seq", sequence) }
        val rows = writableDatabase.update(
            "captures",
            values,
            "observation_seq IS NULL AND source = ? AND `package` = ? AND title = ? " +
                "AND body = ? AND epoch_ms = ?",
            arrayOf(CaptureSource.EMAIL.wire, packageName, title, body, epochMs.toString()),
        )
        return rows > 0    }

    /** True when an identical capture is already stored, with no time window. */
    fun hasExact(packageName: String, title: String, body: String, epochMs: Long): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM captures WHERE `package` = ? AND title = ? AND body = ? AND epoch_ms = ? LIMIT 1",
            arrayOf(packageName, title, body, epochMs.toString()),
        ).use { cursor -> cursor.moveToFirst() }

    /**
     * Merges a parsed backup into the table. Identical rows already present are
     * skipped, never overwritten; the verdict travels with the row.
     */
    fun importCaptures(captures: List<Capture>): ImportSummary {
        var imported = 0
        var skipped = 0
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (capture in captures) {
                if (hasExact(capture.packageName, capture.title, capture.body, capture.epochMs)) {
                    skipped++
                    continue
                }
                val id = insertCapture(
                    capture.packageName,
                    capture.app,
                    capture.title,
                    capture.body,
                    capture.epochMs,
                    source = capture.source,
                    verified = capture.verified,
                )
                if (id < 0) {
                    skipped++
                } else {
                    imported++
                    capture.verdict?.let { setVerdict(id, it) }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return ImportSummary(imported, skipped, 0)
    }

    fun clear() {
        writableDatabase.delete("captures", null, null)
    }

    companion object {
        private const val DB_NAME = "qr_libre.db"
        internal const val DB_VERSION = 7
        private const val DEFAULT_LIMIT = 500

        internal val CREATE_CAPTURES_TABLE_SQL = """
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
        private fun captureColumnNames(db: SQLiteDatabase): Set<String> =
            db.rawQuery("PRAGMA table_info(captures)", null).use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(nameIndex))
                }
            }

        internal val CAPTURE_COLUMNS = arrayOf(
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

        @Volatile
        private var instance: CapturesDb? = null

        fun get(context: Context): CapturesDb =
            instance ?: synchronized(this) {
                instance ?: CapturesDb(context.applicationContext).also { instance = it }
            }
    }
}

/** Maps one row selected with the capture columns to its [Capture]. */
private fun Cursor.toCapture(): Capture = Capture(
    id = getLong(0),
    packageName = getString(1),
    app = getString(2),
    title = getString(3),
    body = getString(4),
    epochMs = getLong(5),
    verdict = if (isNull(6)) null else Verdict.fromWire(getString(6)),
    source = CaptureSource.fromWire(if (isNull(7)) null else getString(7)),
    verified = getInt(8) != 0,
    observationSeq = if (isNull(9)) null else getLong(9),
)

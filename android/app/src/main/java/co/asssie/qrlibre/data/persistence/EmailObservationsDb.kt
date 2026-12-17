package co.asssie.qrlibre.data.persistence
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import co.asssie.qrlibre.data.network.EmailObservation
import co.asssie.qrlibre.data.network.ObservationStatus

/**
 * Local copy of the observations read from the backend. It is deliberately a
 * separate database from the notification history: the email list is a second
 * source, never merged with the phone's captures. Everything is cleared when
 * the device is disconnected.
 */
internal class EmailObservationsDb private constructor(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_TABLE_SQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 2 adds the movement direction and the account's last four
        // digits. Existing rows keep their data and default to a credit.
        if (oldVersion < 2) {
            db.execSQL(ADD_DIRECTION_COLUMN_SQL)
            db.execSQL(ADD_ACCOUNT_LAST4_COLUMN_SQL)
        }
        // Version 3 adds the outgoing recipient name when the bank email
        // carried it.
        if (oldVersion < 3) {
            db.execSQL(ADD_COUNTERPARTY_COLUMN_SQL)
        }
    }

    fun upsert(observations: List<EmailObservation>) {
        if (observations.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val fetchedAt = System.currentTimeMillis()
            observations.forEach { observation ->
                val values = ContentValues().apply {
                    put("seq", observation.seq)
                    put("provider", observation.provider)
                    put("amount_minor", observation.amountMinor)
                    put("currency", observation.currency)
                    if (observation.occurredAt == null) {
                        putNull("occurred_at")
                    } else {
                        put("occurred_at", observation.occurredAt)
                    }
                    put("status", observation.status.wire)
                    put("direction", observation.direction)
                    if (observation.accountLast4 == null) {
                        putNull("account_last4")
                    } else {
                        put("account_last4", observation.accountLast4)
                    }
                    if (observation.counterparty == null) {
                        putNull("counterparty")
                    } else {
                        put("counterparty", observation.counterparty)
                    }
                    put("fetched_at", fetchedAt)
                }
                db.insertWithOnConflict(
                    "email_observations",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun recent(limit: Int = 50): List<EmailObservation> {
        val observations = mutableListOf<EmailObservation>()
        readableDatabase.query(
            "email_observations",
            COLUMNS,
            null,
            null,
            null,
            null,
            "seq DESC",
            limit.coerceIn(1, 500).toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                observations += cursor.toEmailObservation()
            }
        }
        return observations
    }

    fun clear() {
        writableDatabase.delete("email_observations", null, null)
    }

    companion object {
        private const val DB_NAME = "email_observations.db"
        internal const val DB_VERSION = 3

        internal val CREATE_TABLE_SQL = """
            CREATE TABLE email_observations(
                seq INTEGER PRIMARY KEY,
                provider TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                currency TEXT NOT NULL,
                occurred_at TEXT,
                status TEXT NOT NULL,
                direction TEXT NOT NULL DEFAULT 'credit',
                account_last4 TEXT,
                counterparty TEXT,
                fetched_at INTEGER NOT NULL
            )
            """.trimIndent()

        internal const val ADD_DIRECTION_COLUMN_SQL =
            "ALTER TABLE email_observations ADD COLUMN direction TEXT NOT NULL DEFAULT 'credit'"
        internal const val ADD_ACCOUNT_LAST4_COLUMN_SQL =
            "ALTER TABLE email_observations ADD COLUMN account_last4 TEXT"
        internal const val ADD_COUNTERPARTY_COLUMN_SQL =
            "ALTER TABLE email_observations ADD COLUMN counterparty TEXT"

        internal val COLUMNS = arrayOf(
            "seq",
            "provider",
            "amount_minor",
            "currency",
            "occurred_at",
            "status",
            "direction",
            "account_last4",
            "counterparty",
        )

        @Volatile
        private var instance: EmailObservationsDb? = null

        fun get(context: Context): EmailObservationsDb =
            instance ?: synchronized(this) {
                instance ?: EmailObservationsDb(context.applicationContext).also { instance = it }
            }
    }
}

private fun Cursor.toEmailObservation(): EmailObservation = EmailObservation(
    seq = getLong(0),
    provider = getString(1),
    amountMinor = getLong(2),
    currency = getString(3),
    occurredAt = if (isNull(4)) null else getString(4),
    status = ObservationStatus.parse(getString(5)),
    direction = getString(6),
    accountLast4 = if (isNull(7)) null else getString(7),
    counterparty = if (isNull(8)) null else getString(8),
)

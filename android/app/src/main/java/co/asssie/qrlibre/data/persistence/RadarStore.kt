package co.asssie.qrlibre.data.persistence

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import co.asssie.qrlibre.appContainer
import co.asssie.qrlibre.data.events.CaptureEvents
import co.asssie.qrlibre.data.events.ConfigEvents
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.EmailObservation
import co.asssie.qrlibre.domain.gmf.AccountProduct
import co.asssie.qrlibre.domain.gmf.DEBIT_DEDUPE_WINDOW_MS
import co.asssie.qrlibre.domain.gmf.RadarAccount
import co.asssie.qrlibre.domain.gmf.RadarDebit
import co.asssie.qrlibre.domain.gmf.isDuplicateDebit
import co.asssie.qrlibre.domain.radarAccountForObservation
import co.asssie.qrlibre.domain.radarAccountForPaymentNotice
import co.asssie.qrlibre.domain.radarRecordForNotification
import co.asssie.qrlibre.domain.radarRecordForObservation

/**
 * Persists the radar accounts the owner tracks and the outgoing debits
 * detected from notifications and email observations.
 */
internal class RadarStore(context: Context) {

    private val db: SQLiteDatabase = context.appContainer.captures.writableDatabase

    /** Creates the account with default configuration if it does not exist. */
    fun ensureAccount(entityKey: String, displayName: String): Boolean {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("entity_key", entityKey)
            put("display_name", displayName)
            put("product", AccountProduct.DESCONOCIDO.name)
            put("marked", 0)
            put("updated_at", now)
        }
        return db.insertWithOnConflict(
            "radar_accounts",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE,
        ) != -1L
    }

    /** Backfills accounts seen in credits already saved in the history. */
    fun ensureAccountsFromCaptures(captures: List<Capture>) {
        captures.forEach { capture ->
            radarAccountForPaymentNotice(
                packageName = capture.packageName,
                title = capture.title,
                body = capture.body,
                providerVerified = capture.verified,
            )?.let { ensureAccount(it.entityKey, it.displayName) }
        }
    }

    /**
     * Backfills outgoing notification debits already saved in the history:
     * older builds captured the row before the radar store existed.
     */
    fun backfillDebitsFromCaptures(captures: List<Capture>) {
        captures.forEach { capture ->
            val record = radarRecordForNotification(
                packageName = capture.packageName,
                title = capture.title,
                body = capture.body,
                occurredAtMs = capture.epochMs,
                providerVerified = capture.verified,
            ) ?: return@forEach
            ensureAccount(record.entityKey, record.displayName)
            insertDebitIfNew(
                record.entityKey,
                record.amountMinor,
                record.occurredAtMs,
                record.source,
            )
        }
    }

    /** Backfills accounts seen in verified email observations already saved. */
    fun ensureAccountsFromObservations(observations: List<EmailObservation>) {
        observations.forEach { observation ->
            radarAccountForObservation(observation)?.let {
                ensureAccount(it.entityKey, it.displayName)
            }
        }
    }

    fun accounts(): List<RadarAccount> {
        val accounts = mutableListOf<RadarAccount>()
        db.rawQuery(
            "SELECT entity_key, display_name, product, marked FROM radar_accounts " +
                "ORDER BY entity_key ASC",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                accounts += RadarAccount(
                    entityKey = cursor.getString(0),
                    displayName = cursor.getString(1),
                    product = parseProduct(cursor.getString(2)),
                    marked = cursor.getInt(3) != 0,
                )
            }
        }
        return accounts
    }

    fun setAccountConfig(entityKey: String, product: AccountProduct, marked: Boolean) {
        val now = System.currentTimeMillis()
        val effectiveMarked = marked && product == AccountProduct.AHORRO
        // The 4x1000 exemption marks one account at a time: marking this one
        // clears the previous marked account in the same transaction.
        db.beginTransaction()
        try {
            if (effectiveMarked) {
                val clear = ContentValues().apply {
                    put("marked", 0)
                    put("updated_at", now)
                }
                db.update(
                    "radar_accounts",
                    clear,
                    "entity_key != ? AND marked != 0",
                    arrayOf(entityKey),
                )
            }
            val values = ContentValues().apply {
                put("product", product.name)
                put("marked", if (effectiveMarked) 1 else 0)
                put("updated_at", now)
            }
            db.update("radar_accounts", values, "entity_key = ?", arrayOf(entityKey))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        ConfigEvents.notifyChanged()
    }

    /**
     * Older data could keep several marked accounts or a marked non-savings
     * account. Keeps only the most recently marked savings account.
     */
    fun keepOnlyLatestMarked() {
        db.execSQL(
            "UPDATE radar_accounts SET marked = 0 " +
                "WHERE marked != 0 AND product != 'AHORRO'",
        )
        db.execSQL(
            "UPDATE radar_accounts SET marked = 0 " +
                "WHERE marked != 0 AND entity_key != (" +
                "SELECT entity_key FROM radar_accounts WHERE marked != 0 " +
                "ORDER BY updated_at DESC, entity_key ASC LIMIT 1)",
        )
    }

    /**
     * Stores a debit unless an equivalent one already exists within the dedupe
     * window. Returns true when a new row was inserted.
     */
    fun recordDebit(
        entityKey: String,
        amountMinor: Long,
        occurredAtMs: Long,
        source: String = "notification",
        counterparty: String? = null,
    ): Boolean {
        val inserted = insertDebitIfNew(
            entityKey,
            amountMinor,
            occurredAtMs,
            source,
            counterparty,
        )
        if (inserted) CaptureEvents.notifyChanged()
        return inserted
    }

    private fun insertDebitIfNew(
        entityKey: String,
        amountMinor: Long,
        occurredAtMs: Long,
        source: String,
        counterparty: String? = null,
    ): Boolean {
        val existing = mutableListOf<RadarDebit>()
        db.rawQuery(
            "SELECT entity_key, amount_minor, occurred_at_ms, source, counterparty " +
                "FROM radar_movements " +
                "WHERE entity_key = ? AND amount_minor = ? " +
                "AND occurred_at_ms BETWEEN ? AND ?",
            arrayOf(
                entityKey,
                amountMinor.toString(),
                (occurredAtMs - DEBIT_DEDUPE_WINDOW_MS).toString(),
                (occurredAtMs + DEBIT_DEDUPE_WINDOW_MS).toString(),
            ),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                existing += cursor.toRadarDebit()
            }
        }
        val candidate = RadarDebit(
            entityKey = entityKey,
            amountMinor = amountMinor,
            occurredAtMs = occurredAtMs,
            source = source,
            counterparty = counterparty,
        )
        if (isDuplicateDebit(existing, candidate)) return false
        val values = ContentValues().apply {
            put("entity_key", entityKey)
            put("amount_minor", amountMinor)
            put("occurred_at_ms", occurredAtMs)
            put("source", source)
            if (counterparty == null) putNull("counterparty") else put("counterparty", counterparty)
            put("created_at", System.currentTimeMillis())
        }
        db.insert("radar_movements", null, values)
        return true
    }

    /**
     * Stores the verified outgoing debits among [observations] as email-sourced
     * radar movements. Returns the number of new rows inserted.
     */
    internal fun recordEmailObservations(observations: List<EmailObservation>): Int {
        var inserted = 0
        var accountsChanged = false
        observations.forEach { observation ->
            val occurredAtMs = parseOccurredAtMs(
                observation.occurredAt,
                System.currentTimeMillis(),
            )
            // A verified credit creates the account entry even though it never
            // counts as an outgoing debit for the 4x1000.
            radarAccountForObservation(observation)?.let {
                if (ensureAccount(it.entityKey, it.displayName)) accountsChanged = true
            }
            val record = radarRecordForObservation(observation, occurredAtMs)
            if (record != null) {
                if (ensureAccount(record.entityKey, record.displayName)) accountsChanged = true
                if (insertDebitIfNew(
                        record.entityKey,
                        record.amountMinor,
                        record.occurredAtMs,
                        record.source,
                        record.counterparty,
                    )
                ) {
                    inserted += 1
                    accountsChanged = true
                }
            }
        }
        if (accountsChanged) CaptureEvents.notifyChanged()
        return inserted
    }

    fun debitsBetween(fromMs: Long, toMsExclusive: Long): List<RadarDebit> {
        val debits = mutableListOf<RadarDebit>()
        db.rawQuery(
            "SELECT entity_key, amount_minor, occurred_at_ms, source, counterparty " +
                "FROM radar_movements " +
                "WHERE occurred_at_ms >= ? AND occurred_at_ms < ? " +
                "ORDER BY occurred_at_ms ASC",
            arrayOf(fromMs.toString(), toMsExclusive.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                debits += cursor.toRadarDebit()
            }
        }
        return debits
    }
}

private fun parseOccurredAtMs(occurredAt: String?, fallbackNow: Long): Long {
    val raw = occurredAt?.trim().orEmpty()
    if (raw.isEmpty()) return fallbackNow
    val normalized = raw
        .replace(' ', 'T')
        .replace(Regex("""([+-]\d{2})$"""), "$1:00")
    return runCatching { java.time.OffsetDateTime.parse(normalized).toInstant().toEpochMilli() }
        .recoverCatching { java.time.Instant.parse(raw).toEpochMilli() }
        .getOrDefault(fallbackNow)
}

private fun parseProduct(raw: String?): AccountProduct =
    runCatching { AccountProduct.valueOf(raw.orEmpty()) }
        .getOrDefault(AccountProduct.DESCONOCIDO)

private fun Cursor.toRadarDebit(): RadarDebit = RadarDebit(
    entityKey = getString(0),
    amountMinor = getLong(1),
    occurredAtMs = getLong(2),
    source = getString(3),
    counterparty = if (isNull(4)) null else getString(4),
)

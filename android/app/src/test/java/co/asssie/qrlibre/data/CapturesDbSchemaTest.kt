package co.asssie.qrlibre.data

import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.persistence.CapturesDb

/**
 * Keeps fresh installs aligned with v3 upgrades: every column queried by
 * [CapturesDb.recentCaptures] and [CapturesDb.capturesBetween] must exist in
 * [CapturesDb.CREATE_CAPTURES_TABLE_SQL].
 */
class CapturesDbSchemaTest {

    @Test
    fun freshSchemaDeclaresEveryQueriedColumnAndUpgradeDefault() {
        val sql = CapturesDb.CREATE_CAPTURES_TABLE_SQL
        for (column in CapturesDb.CAPTURE_COLUMNS) {
            assertTrue("Missing column $column in fresh schema", sql.contains(column))
        }
        assertTrue(sql.contains("source TEXT NOT NULL DEFAULT 'notification'"))
        assertTrue(sql.contains("verified INTEGER NOT NULL DEFAULT 0"))
    }
}

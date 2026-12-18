package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.persistence.CapturesDb

class RadarSchemaTest {
    @Test fun freshAndUpgradeSchemasDeclareRadarTables() {
        assertEquals(7, CapturesDb.DB_VERSION)
        val accounts = CapturesDb.CREATE_RADAR_ACCOUNTS_TABLE_SQL
        for (c in listOf("entity_key TEXT PRIMARY KEY", "display_name", "product", "marked", "updated_at")) {
            assertTrue("missing $c", accounts.contains(c))
        }
        val moves = CapturesDb.CREATE_RADAR_MOVEMENTS_TABLE_SQL
        for (c in listOf("entity_key", "amount_minor", "occurred_at_ms", "source", "counterparty", "created_at")) {
            assertTrue("missing $c", moves.contains(c))
        }
        assertTrue(CapturesDb.CREATE_RADAR_ACCOUNTS_TABLE_SQL.contains("IF NOT EXISTS"))
        assertTrue(CapturesDb.CREATE_RADAR_MOVEMENTS_TABLE_SQL.contains("IF NOT EXISTS"))
        assertTrue(
            CapturesDb.ADD_RADAR_COUNTERPARTY_COLUMN_SQL.contains(
                "ALTER TABLE radar_movements ADD COLUMN counterparty TEXT",
            ),
        )
    }
}

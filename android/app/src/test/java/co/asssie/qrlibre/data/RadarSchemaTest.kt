package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.persistence.CapturesSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarSchemaTest {
    @Test fun freshAndUpgradeSchemasDeclareRadarTables() {
        assertEquals(7, CapturesSchema.DB_VERSION)
        val accounts = CapturesSchema.CREATE_RADAR_ACCOUNTS_TABLE_SQL
        for (c in listOf("entity_key TEXT PRIMARY KEY", "display_name", "product", "marked", "updated_at")) {
            assertTrue("missing $c", accounts.contains(c))
        }
        val moves = CapturesSchema.CREATE_RADAR_MOVEMENTS_TABLE_SQL
        for (c in listOf("entity_key", "amount_minor", "occurred_at_ms", "source", "counterparty", "created_at")) {
            assertTrue("missing $c", moves.contains(c))
        }
        assertTrue(CapturesSchema.CREATE_RADAR_ACCOUNTS_TABLE_SQL.contains("IF NOT EXISTS"))
        assertTrue(CapturesSchema.CREATE_RADAR_MOVEMENTS_TABLE_SQL.contains("IF NOT EXISTS"))
        assertTrue(
            CapturesSchema.ADD_RADAR_COUNTERPARTY_COLUMN_SQL.contains(
                "ALTER TABLE radar_movements ADD COLUMN counterparty TEXT",
            ),
        )
    }
}

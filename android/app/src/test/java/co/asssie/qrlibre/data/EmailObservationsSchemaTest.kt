package co.asssie.qrlibre.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import co.asssie.qrlibre.data.persistence.EmailObservationsDb

class EmailObservationsSchemaTest {

    @Test
    fun freshSchemaDeclaresDirectionAndAccountLast4() {
        assertEquals(2, EmailObservationsDb.DB_VERSION)
        val sql = EmailObservationsDb.CREATE_TABLE_SQL
        assertTrue(sql.contains("direction TEXT NOT NULL DEFAULT 'credit'"))
        assertTrue(sql.contains("account_last4 TEXT"))
        assertTrue(EmailObservationsDb.COLUMNS.contains("direction"))
        assertTrue(EmailObservationsDb.COLUMNS.contains("account_last4"))
    }

    @Test
    fun upgradeAddsBothColumns() {
        assertTrue(
            EmailObservationsDb.ADD_DIRECTION_COLUMN_SQL.contains(
                "ALTER TABLE email_observations ADD COLUMN direction TEXT NOT NULL DEFAULT 'credit'",
            ),
        )
        assertTrue(
            EmailObservationsDb.ADD_ACCOUNT_LAST4_COLUMN_SQL.contains(
                "ALTER TABLE email_observations ADD COLUMN account_last4 TEXT",
            ),
        )
    }
}

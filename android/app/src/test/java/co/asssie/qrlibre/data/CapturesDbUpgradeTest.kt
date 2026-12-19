package co.asssie.qrlibre.data

import co.asssie.qrlibre.data.persistence.CapturesSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the version 5 upgrade step: phones coming from version 3 lack the
 * observation column, and phones that ran version 4 may lack it too because
 * that version only declared it for fresh installs.
 */
class CapturesDbUpgradeTest {
    private val v3Columns =
        setOf(
            "id",
            "package",
            "app",
            "title",
            "body",
            "epoch_ms",
            "verdict",
            "source",
            "verified",
        )

    @Test
    fun upgradeFromV3AddsColumnBeforeIndex() {
        val statements = CapturesSchema.observationSeqUpgradeStatements(v3Columns)
        assertEquals(
            listOf(
                CapturesSchema.ADD_OBSERVATION_SEQ_COLUMN_SQL,
                CapturesSchema.CREATE_OBSERVATION_SEQ_INDEX_SQL,
            ),
            statements,
        )
    }

    @Test
    fun brokenV4WithoutColumnGetsColumnAndIndex() {
        // Same live schema as v3: the version number alone must not skip the column.
        val statements = CapturesSchema.observationSeqUpgradeStatements(v3Columns)
        assertTrue(statements.contains(CapturesSchema.ADD_OBSERVATION_SEQ_COLUMN_SQL))
        assertTrue(statements.contains(CapturesSchema.CREATE_OBSERVATION_SEQ_INDEX_SQL))
    }

    @Test
    fun tableThatAlreadyHasColumnOnlyEnsuresIndex() {
        val statements = CapturesSchema.observationSeqUpgradeStatements(v3Columns + "observation_seq")
        assertEquals(listOf(CapturesSchema.CREATE_OBSERVATION_SEQ_INDEX_SQL), statements)
    }

    @Test
    fun indexStatementIsIdempotentUniqueAndPartial() {
        val sql = CapturesSchema.CREATE_OBSERVATION_SEQ_INDEX_SQL
        assertTrue(sql.startsWith("CREATE UNIQUE INDEX IF NOT EXISTS idx_captures_observation_seq"))
        assertTrue(sql.contains("ON captures(observation_seq)"))
        assertTrue(sql.endsWith("WHERE observation_seq IS NOT NULL"))
    }

    @Test
    fun upgradedColumnMatchesFreshSchema() {
        assertTrue(CapturesSchema.ADD_OBSERVATION_SEQ_COLUMN_SQL.endsWith("observation_seq INTEGER"))
        assertTrue(CapturesSchema.CREATE_CAPTURES_TABLE_SQL.contains("observation_seq INTEGER"))
    }
}

package co.asssie.qrlibre.data.persistence
/**
 * One email observation the server does not consider verified, as the history
 * table can find it: by [seq] for rows that keep the link, and by [legacy]
 * (the exact row shape and each time it may have been written with) for rows
 * mirrored before the link existed.
 */
internal data class EmailHistoryDemotion(
    val seq: Long,
    val legacy: List<LegacyEmailRow>,
)

/** The exact columns a mirrored email row was written with. */
internal data class LegacyEmailRow(
    val packageName: String,
    val title: String,
    val body: String,
    val epochMs: Long,
)

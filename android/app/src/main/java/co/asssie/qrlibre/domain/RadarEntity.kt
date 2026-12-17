package co.asssie.qrlibre.domain

internal const val DAVIPLATA_PACKAGE = "com.davivienda.daviplataapp"

/** Maps a verified notification package to its stable entity key, or null. */
internal fun entityKeyForPackage(packageName: String): String? = when (packageName) {
    NEQUI_PACKAGE -> "nequi"
    DAVIPLATA_PACKAGE -> "daviplata"
    else -> null
}

/** Maps a bank name from an email observation to its stable entity key, or null. */
internal fun entityKeyForBank(bank: String): String? = when (bank.trim().lowercase()) {
    "nequi" -> "nequi"
    "daviplata" -> "daviplata"
    "bancolombia" -> "bancolombia"
    else -> null
}

/** Human-readable name for an entity key; unknown keys pass through unchanged. */
internal fun entityDisplayName(entityKey: String): String = when (entityKey) {
    "nequi" -> "Nequi"
    "daviplata" -> "Daviplata"
    "bancolombia" -> "Bancolombia"
    else -> entityKey
}

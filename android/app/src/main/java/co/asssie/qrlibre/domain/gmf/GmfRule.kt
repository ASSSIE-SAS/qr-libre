package co.asssie.qrlibre.domain.gmf

/**
 * Versioned parameters of the 4x1000 tax (GMF, gravamen a los movimientos
 * financieros) for one calendar year. All money values are expressed the way
 * the rule declares them: UVT and rates in whole units, limits in pesos.
 */
internal data class GmfRule(
    val year: Int,
    val uvtPesos: Long,
    val generalLimitUvt: Int,
    val lowAmountLimitUvt: Int,
    val ratePerThousand: Int,
    val source: String,
)

internal object GmfRules {
    val Y2025 = GmfRule(
        year = 2025,
        uvtPesos = 49_799L,
        generalLimitUvt = 350,
        lowAmountLimitUvt = 65,
        ratePerThousand = 4,
        source = "Art. 872 y 879 E.T.; Resolución DIAN 000193/2024 (UVT 2025)",
    )

    val Y2026 = GmfRule(
        year = 2026,
        uvtPesos = 52_374L,
        generalLimitUvt = 350,
        lowAmountLimitUvt = 65,
        ratePerThousand = 4,
        source = "Art. 872 y 879 E.T.; Resolución DIAN 000238/2025 (UVT 2026)",
    )

    fun forYear(year: Int): GmfRule? = when (year) {
        2025 -> Y2025
        2026 -> Y2026
        else -> null
    }
}

/**
 * Converts a UVT amount to pesos applying the art. 868 E.T. rounding rule:
 * the result is rounded to the nearest thousand pesos (half up).
 */
internal fun limitPesos(uvt: Int, rule: GmfRule): Long =
    ((uvt.toLong() * rule.uvtPesos + 500) / 1000) * 1000

internal enum class AccountProduct { AHORRO, CORRIENTE, BAJO_MONTO, DESCONOCIDO }

internal data class RadarAccount(
    val entityKey: String,
    val displayName: String,
    val product: AccountProduct,
    val marked: Boolean = false,
)

internal data class RadarDebit(
    val entityKey: String,
    val amountMinor: Long,
    val occurredAtMs: Long,
    val source: String = "notification",
    val counterparty: String? = null,
)

internal data class AccountUsage(
    val entityKey: String,
    val spentMinor: Long,
    val limitMinor: Long?,
    val remainingMinor: Long?,
    val gmfMinor: Long,
    val configured: Boolean,
)

internal data class RadarSummary(
    val usages: List<AccountUsage>,
    val totalGmfMinor: Long,
)

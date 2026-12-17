package co.asssie.qrlibre.domain.gmf

import java.time.Instant
import java.time.ZoneId

/** Half-open local month window: [startMs, endExclusiveMs). */
internal data class MonthWindow(
    val startMs: Long,
    val endExclusiveMs: Long,
)

internal fun monthWindow(
    nowMs: Long,
    zone: ZoneId = ZoneId.of("America/Bogota"),
): MonthWindow {
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val firstDay = now.toLocalDate().withDayOfMonth(1)
    val start = firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = firstDay.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return MonthWindow(startMs = start, endExclusiveMs = end)
}

/**
 * Estimates the monthly GMF per account from the debits observed in the
 * current Bogotá month. Rules:
 * - CORRIENTE and unmarked AHORRO pay 4x1000 from the first peso.
 * - Marked AHORRO accounts share one 350 UVT cap across the group; only the
 *   portion above the cap is taxed, consumed chronologically.
 * - BAJO_MONTO has its own 65 UVT cap per account.
 * - DESCONOCIDO shows spending without tax because its exemption is unknown.
 */
internal fun summarize(
    accounts: List<RadarAccount>,
    debits: List<RadarDebit>,
    nowMs: Long,
    rule: GmfRule,
): RadarSummary {
    val window = monthWindow(nowMs)
    val inWindow = debits.filter {
        it.occurredAtMs >= window.startMs && it.occurredAtMs < window.endExclusiveMs
    }

    val debitsByAccount = inWindow.groupBy { it.entityKey }
    val spentByAccount = accounts.associate { account ->
        account.entityKey to debitsByAccount[account.entityKey].orEmpty().sumOf { it.amountMinor }
    }

    val generalLimitMinor = limitPesos(rule.generalLimitUvt, rule) * 100
    val lowAmountLimitMinor = limitPesos(rule.lowAmountLimitUvt, rule) * 100

    val markedKeys = accounts
        .filter { it.product == AccountProduct.AHORRO && it.marked }
        .map { it.entityKey }
        .toSet()

    val markedTaxable = mutableMapOf<String, Long>()
    var markedRemaining = generalLimitMinor
    if (markedKeys.isNotEmpty()) {
        val markedDebits = inWindow
            .filter { it.entityKey in markedKeys }
            .sortedBy { it.occurredAtMs }
        for (debit in markedDebits) {
            val taxable = maxOf(0L, debit.amountMinor - markedRemaining)
            markedRemaining = maxOf(0L, markedRemaining - debit.amountMinor)
            markedTaxable[debit.entityKey] =
                markedTaxable.getOrDefault(debit.entityKey, 0L) + taxable
        }
    }
    val markedGroupSpent = markedKeys.sumOf { spentByAccount[it] ?: 0L }
    val markedGroupRemaining = maxOf(0L, generalLimitMinor - markedGroupSpent)

    val usages = accounts.map { account ->
        val spent = spentByAccount[account.entityKey] ?: 0L
        when {
            account.product == AccountProduct.DESCONOCIDO -> AccountUsage(
                entityKey = account.entityKey,
                spentMinor = spent,
                limitMinor = null,
                remainingMinor = null,
                gmfMinor = 0L,
                configured = false,
            )

            account.product == AccountProduct.AHORRO && account.marked -> {
                val taxed = markedTaxable[account.entityKey] ?: 0L
                AccountUsage(
                    entityKey = account.entityKey,
                    spentMinor = spent,
                    limitMinor = generalLimitMinor,
                    remainingMinor = markedGroupRemaining,
                    gmfMinor = taxed * rule.ratePerThousand / 1000,
                    configured = true,
                )
            }

            account.product == AccountProduct.BAJO_MONTO -> {
                var remaining = lowAmountLimitMinor
                var taxed = 0L
                val accountDebits = debitsByAccount[account.entityKey].orEmpty()
                    .sortedBy { it.occurredAtMs }
                for (debit in accountDebits) {
                    taxed += maxOf(0L, debit.amountMinor - remaining)
                    remaining = maxOf(0L, remaining - debit.amountMinor)
                }
                AccountUsage(
                    entityKey = account.entityKey,
                    spentMinor = spent,
                    limitMinor = lowAmountLimitMinor,
                    remainingMinor = maxOf(0L, lowAmountLimitMinor - spent),
                    gmfMinor = taxed * rule.ratePerThousand / 1000,
                    configured = true,
                )
            }

            else -> AccountUsage(
                entityKey = account.entityKey,
                spentMinor = spent,
                limitMinor = null,
                remainingMinor = null,
                gmfMinor = spent * rule.ratePerThousand / 1000,
                configured = true,
            )
        }
    }

    return RadarSummary(
        usages = usages,
        totalGmfMinor = usages.sumOf { it.gmfMinor },
    )
}

package co.asssie.qrlibre.ui

import android.content.Context
import co.asssie.qrlibre.data.persistence.CapturesDb
import co.asssie.qrlibre.data.preferences.DeviceRole
import co.asssie.qrlibre.data.preferences.SpeakerCreditStore
import co.asssie.qrlibre.data.preferences.SpeakerTotalStore
import co.asssie.qrlibre.domain.Capture
import co.asssie.qrlibre.domain.LocalDayRange
import co.asssie.qrlibre.domain.localDayRange
import co.asssie.qrlibre.domain.localWeekRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the stored history and the day/week totals for the current role on
 * the IO dispatcher. A failed read stays null (unknown), never a false zero.
 */
internal suspend fun loadHistory(
    context: Context,
    db: CapturesDb,
    role: DeviceRole,
    dayStartHour: Int,
    dayEndHour: Int,
): LoadedHistory =
    withContext(Dispatchers.IO) {
        val rows = if (role == DeviceRole.SPEAKER) emptyList() else db.recentCaptures()
        val now = System.currentTimeMillis()
        val credits =
            if (role == DeviceRole.SPEAKER) {
                SpeakerCreditStore(context).entries(now)
            } else {
                null
            }
        val range = localDayRange(now, startHour = dayStartHour, endHour = dayEndHour)
        val weekRange = localWeekRange(now, startHour = dayStartHour)
        val daily: TodayVerifiedTotals?
        val weekly: TodayVerifiedTotals?
        if (role == DeviceRole.SPEAKER) {
            // The speaker phone only knows the verified amounts that reached it
            // over the encrypted link; its own ledger keeps those totals local,
            // just like the capture phone's history.
            val entries = SpeakerTotalStore(context).entries(now)
            daily = historyWindowTotals(role, emptyList(), entries, range)
            weekly = historyWindowTotals(role, emptyList(), entries, weekRange)
        } else {
            val today =
                try {
                    db.capturesBetween(range.startMs, range.endMs)
                } catch (_: Exception) {
                    // A failed read is unknown, not an empty day.
                    null
                }
            val week =
                try {
                    db.capturesBetween(weekRange.startMs, weekRange.endMs)
                } catch (_: Exception) {
                    null
                }

            // The total and the counter both come from the same verified credit
            // list, so a lookalike or an unverified import can never inflate one
            // figure without the other.
            fun totals(
                rowsInWindow: List<Capture>?,
                window: LocalDayRange,
            ): TodayVerifiedTotals? = rowsInWindow?.let { day -> historyWindowTotals(role, day, emptyList(), window) }
            daily = totals(today, range)
            weekly = totals(week, weekRange)
        }
        LoadedHistory(
            recent = rows,
            total = daily?.totalMinor,
            count = daily?.count,
            weekTotal = weekly?.totalMinor,
            weekCount = weekly?.count,
            dayRange = range,
            weekRange = weekRange,
            speakerCredits = credits,
        )
    }

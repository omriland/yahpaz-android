package com.yahpz.responder

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.ProfileKmBreakdown
import com.yahpz.domain.buildProfileKmBreakdown
import com.yahpz.domain.quarterLocalDateRange
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/** A calendar quarter, with the key and the name that the kilometre lists use. */
internal data class Quarter(val year: Int, val number: Int) {
    val key: String get() = "$year-Q$number"
    val label: String get() = "רבעון $number, $year"

    fun holds(date: String): Boolean {
        val (first, last) = quarterLocalDateRange(year, number)
        return date.take(ISO_DAY_LENGTH) in first..last
    }
}

private const val ISO_DAY_LENGTH = 10
private const val MONTHS_IN_QUARTER = 3

internal fun currentQuarter(today: LocalDate) = Quarter(today.year, (today.monthValue - 1) / MONTHS_IN_QUARTER + 1)

/** How many of the person's events of a quarter are finished, with kilometres, and so count for the fuel refund. */
internal data class QuarterDocumentation(val done: Int, val total: Int) {
    val label: String
        get() {
            val open = total - done
            val head = "תועדו $done מתוך $total אירועים."
            return when (open) {
                0 -> head
                1 -> "$head אירוע אחד עוד לא נכלל בהחזר הדלק."
                else -> "$head $open אירועים עוד לא נכללים בהחזר הדלק."
            }
        }
}

internal fun quarterDocumentation(events: List<EventListItem>, userId: String?, quarter: Quarter): QuarterDocumentation {
    if (userId == null) return QuarterDocumentation(0, 0)
    val own = events.filter { !it.isShiftBorn && !it.isCancelled && it.releasedToResponders() && quarter.holds(it.eventDate) }
    val done = own.count { event ->
        event.ownParticipation(userId) == ParticipationStatus.DONE && event.ownTotalKm(userId) != null && !event.freeze.isFrozen
    }
    return QuarterDocumentation(done, own.size)
}

internal class OwnKm {
    var breakdown by mutableStateOf<ProfileKmBreakdown?>(null)
    var failed by mutableStateOf(false)

    suspend fun load(userId: String) {
        failed = false
        try {
            breakdown = buildProfileKmBreakdown(YahpazAPI.fetchOwnKmByMonth(userId))
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
}

@Composable
internal fun rememberOwnKm(userId: String?, enabled: Boolean = true): OwnKm {
    val km = remember(userId) { OwnKm() }
    LaunchedEffect(userId, enabled) { if (userId != null && enabled) km.load(userId) }
    return km
}

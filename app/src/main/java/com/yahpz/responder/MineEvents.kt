package com.yahpz.responder

import com.yahpz.domain.OVERDUE_FILL_CARD_TIP
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.cancelledEventStamp
import com.yahpz.domain.eventMissingLeadDoneDetails
import com.yahpz.domain.isMineFillOverdue
import com.yahpz.domain.israelToday
import com.yahpz.domain.leadKmPendingNote
import com.yahpz.domain.mineInboxIsOpen
import com.yahpz.domain.mineParticipationStamp
import com.yahpz.domain.mineShiftBornIsPending

/** What the signed-in person still owes a report, and how each of their events reads to them. */

private fun EventListItem.missesLeadDetails(): Boolean = !isShiftBorn && eventMissingLeadDoneDetails(endedAt)

/** Events that are not finished for this person, newest first. */
internal fun pendingMineEvents(events: List<EventListItem>, userId: String?, today: String): List<EventListItem> {
    if (userId == null) return emptyList()
    return events.filter { event ->
        when {
            !event.releasedToResponders() -> false
            // One report for the crew: open until the treatment is written and the event is done, from the shift's day on.
            event.isShiftBorn ->
                mineShiftBornIsPending(event.status, event.treatmentDetail, event.shiftBornDate, today, event.isCancelled)
            else -> mineInboxIsOpen(event.ownParticipation(userId), event.ownTotalKm(userId))
        }
    }.sortedWith(compareByDescending<EventListItem> { it.eventDate }.thenByDescending { it.startedAt.orEmpty() })
}

/** The person finished; the shift lead still owes the kilometres or the end time. */
internal fun EventListItem.waitsForLead(userId: String?): Boolean =
    !isShiftBorn && userId != null && ownParticipation(userId) == ParticipationStatus.DONE

internal fun mineEventStamp(event: EventListItem, userId: String?): StampDescriptor {
    val documentation = if (event.isShiftBorn) {
        event.shiftBornStamp
    } else {
        mineParticipationStamp(
            userId?.let(event::ownParticipation),
            userId?.let(event::ownTotalKm),
            event.missesLeadDetails(),
        )
    }
    return cancelledEventStamp(documentation, event.isCancelled)
}

internal fun mineEventNote(event: EventListItem, userId: String?): RowNote? {
    if (userId == null) return null
    event.freeze.tooltipHe?.let { return RowNote(it, NoteTone.INFO, YzIcons.Frozen) }
    val participation = event.ownParticipation(userId)
    // The overdue clock does not run for shift-born events; the server skips them too.
    val overdue = !event.isShiftBorn && isMineFillOverdue(
        isCancelled = event.isCancelled,
        participationStatus = participation ?: ParticipationStatus.PENDING,
        fillCompletableAt = event.ownFillCompletableAt(userId),
    )
    if (overdue) return RowNote(OVERDUE_FILL_CARD_TIP, NoteTone.BAD, YzIcons.Clock)
    return leadKmPendingNote(
        participation,
        event.ownTotalKm(userId),
        origin = event.origin,
        missingLeadDetails = event.missesLeadDetails(),
    )?.let { RowNote(it, NoteTone.WARN, YzIcons.Clock) }
}

/** The reports this person still has to write: one for each event, and one for each shift whatever its number of events. */
internal class WaitingReports(val events: List<EventListItem>, val shiftEvents: Map<String, List<EventListItem>>) {
    val size: Int get() = events.size + shiftEvents.size
}

internal fun waitingReports(ui: AppUiState): WaitingReports {
    val open = pendingMineEvents(ui.events, ui.userId, israelToday()).filterNot { it.waitsForLead(ui.userId) }
    val (ofShifts, single) = open.partition { it.isShiftBorn && it.shiftId != null }
    return WaitingReports(single, ofShifts.groupBy { it.shiftId.orEmpty() })
}

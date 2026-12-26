package com.yahpz.responder

import com.yahpz.domain.parseServerInstant
import androidx.compose.foundation.layout.size
import com.yahpz.domain.EventStatus
import com.yahpz.domain.HELD_FROM_RESPONDERS_LABEL
import com.yahpz.domain.INCOMPLETE_NOTICE_MARK
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.canRemoveFromMyActive
import com.yahpz.domain.cancelledEventStamp
import com.yahpz.domain.eventHasMissingResponderKm
import com.yahpz.domain.fieldsMatchQuery
import com.yahpz.domain.filterShiftEvents
import com.yahpz.domain.keepShiftLeadRecentEvent
import com.yahpz.domain.leadCardGapLabels
import com.yahpz.domain.leadEnteredAwaitingStamp
import com.yahpz.domain.partitionIncompleteEvents
import com.yahpz.domain.reportingDocumentationStamp
import com.yahpz.domain.shouldApplyShiftLeadRecentWindow
import com.yahpz.domain.visibleMyActiveIds
import java.time.Duration
import java.time.Instant

/** The unit's events as the screen splits them: the lead's own board, and everything else in view. */
internal data class UnitEventLists(
    val active: List<EventListItem>,
    val catalog: List<EventListItem>,
    /** The list keeps to the last hours and to this lead's open gaps, so older events exist that are not on show. */
    val recentOnly: Boolean,
    val hidesOlder: Boolean,
)

internal fun unitEventLists(ui: AppUiState, now: Instant = Instant.now()): UnitEventLists {
    val query = ui.unitEventsQuery.trim()
    val viewerId = ui.userId
    val hiddenIds = ui.myActiveEventPrefs.filter { it.kind == "hide" }.map { it.eventId }.toSet()
    val lockedIds = ui.myActiveUnitEvents.filterNot { canLeaveMyActive(it, viewerId) }.map { it.id }
    val known = (ui.unitEvents + ui.myActiveUnitEvents + ui.myActivePinnedEvents).associateBy { it.id }
    val active = visibleMyActiveIds(
        lockedIds = lockedIds,
        autoIds = ui.myActiveUnitEvents.map { it.id },
        pinnedIds = ui.myActiveEventPrefs.filter { it.kind == "pin" }.map { it.eventId }.toSet(),
        hiddenIds = hiddenIds,
    ).mapNotNull { known[it] }.filter { query.isEmpty() || fieldsMatchQuery(it.unitSearchFields, query) }

    val activeIds = active.map { it.id }.toSet()
    val takenOff = ui.myActiveUnitEvents.filter { it.id in hiddenIds && it.id !in lockedIds }
    val all = (ui.unitEvents + takenOff)
        .distinctBy { it.id }
        .filter { it.id !in activeIds && (query.isEmpty() || fieldsMatchQuery(it.unitSearchFields, query)) }
        .let { rows -> filterShiftEvents(rows, ui.showShiftEvents) { it.origin } }
        .sortedByDescending { it.eventDate }
    val recentOnly = shouldApplyShiftLeadRecentWindow(ui.roles) && !ui.showOlderUnitEvents && query.isEmpty()
    val inView = if (recentOnly) all.filter { isRecentForLead(it, viewerId, now) } else all
    val (incomplete, rest) = partitionIncompleteEvents(inView) { it.asIncompleteSnapshot() }
    return UnitEventLists(active, incomplete + rest, recentOnly, hidesOlder = recentOnly && inView.size < all.size)
}

private fun isRecentForLead(event: EventListItem, viewerId: String?, now: Instant): Boolean = keepShiftLeadRecentEvent(
    createdAt = event.createdAt,
    now = now,
    viewerId = viewerId,
    shiftLeadId = event.shiftLeadId,
    secondaryLeadIds = event.secondaryLeads.map { it.userId },
    incomplete = event.asIncompleteSnapshot(),
)

/** An event this lead still answers for stays on the board. */
internal fun canLeaveMyActive(event: EventListItem, viewerId: String?): Boolean =
    viewerId == null || canRemoveFromMyActive(viewerId, event.shiftLeadId, event.status, event.isCancelled)

/** The event's stamp as this viewer sees it: a lead whose part is done reads הוזן בהצלחה. */
internal fun unitEventStamp(event: EventListItem, viewerId: String?): StampDescriptor {
    val documentation = if (event.isShiftBorn) {
        event.shiftBornStamp
    } else {
        val snapshot = event.asIncompleteSnapshot()
        leadEnteredAwaitingStamp(snapshot, viewerId)
            ?: reportingDocumentationStamp(event.status, eventHasMissingResponderKm(snapshot))
    }
    return cancelledEventStamp(documentation, event.isCancelled)
}

/** The volunteers this event's report still waits for, or null when it waits for none. */
internal fun waitingVolunteersLabel(event: EventListItem): String? {
    if (event.isCancelled || event.isShiftBorn || !event.releasedToResponders()) return null
    return when (val waiting = event.responders.count { it.status != ParticipationStatus.DONE }) {
        0 -> null
        1 -> "ממתין למתנדב אחד"
        else -> "ממתין ל־$waiting מתנדבים"
    }
}

/** What the lead must act on: a freeze first, then the details only the lead can add. */
internal fun unitEventNote(event: EventListItem): RowNote? {
    if (event.isCancelled) return null
    event.freeze.tooltipHe?.let { return RowNote(it, NoteTone.INFO, YzIcons.Frozen) }
    val gaps = leadCardGapLabels(event.asIncompleteSnapshot())
    if (gaps.isEmpty()) return null
    val held = if (event.releasedToResponders()) "" else "$HELD_FROM_RESPONDERS_LABEL. "
    return RowNote("$held$INCOMPLETE_NOTICE_MARK ${gaps.joinToString(", ")}", NoteTone.WARN, YzIcons.Alert)
}

/** Events opened in the last day that still have no volunteer, the longest wait first. */
internal fun eventsWaitingForCrew(ui: AppUiState, now: Instant): List<EventListItem> =
    (ui.unitEvents + ui.myActiveUnitEvents)
        .distinctBy { it.id }
        .filter { event ->
            !event.isCancelled && !event.isShiftBorn && event.responders.isEmpty() && event.status != EventStatus.DONE &&
                waitSince(event, now)?.let { it < Duration.ofDays(1) } == true
        }
        .sortedBy { it.createdAt }

internal fun waitSince(event: EventListItem, now: Instant): Duration? =
    event.createdAt?.let(::parseServerInstant)?.let { Duration.between(it, now) }?.takeIf { !it.isNegative }

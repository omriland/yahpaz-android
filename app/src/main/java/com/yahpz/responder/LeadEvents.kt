package com.yahpz.responder

import com.yahpz.domain.COCKPIT_DONE_WINDOW
import com.yahpz.domain.canRemoveFromMyActive
import com.yahpz.domain.isRecentlyFilled
import com.yahpz.domain.EventStatus
import com.yahpz.domain.HELD_FROM_RESPONDERS_LABEL
import com.yahpz.domain.LEAD_ENTERED_LABEL
import com.yahpz.domain.LeadGap
import com.yahpz.domain.LeadGapPerson
import com.yahpz.domain.LeadGapSource
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.fieldsMatchQuery
import com.yahpz.domain.fillableLeadGaps
import com.yahpz.domain.filterShiftEvents
import com.yahpz.domain.isEventEditAgeLocked
import com.yahpz.domain.isInCockpitWindow
import com.yahpz.domain.isInUnitFrontWindow
import com.yahpz.domain.leadGaps
import com.yahpz.domain.leadGapsLine
import com.yahpz.domain.parseServerInstant
import com.yahpz.domain.resolvePatrolCallsign
import java.time.Instant
import java.time.LocalDate

/** The filters over the shift lead's front page. */
enum class LeadListFilter(val label: String) {
    OPEN("פתוחים"),
    DETAILS("ממתין למילוי פרטים"),
    MINE("האירועים שלי"),
    ALL("כל האירועים"),
}

/** An event as its shift lead reads it: what is missing, and what of it this viewer may fill. */
internal class LeadEvent(
    val event: EventListItem,
    val isMine: Boolean,
    val gaps: List<LeadGap>,
    val fillable: List<LeadGap>,
    /** This viewer leads the event but also went out to it, so another lead has to fill it. */
    val isBlockedAsVolunteer: Boolean,
) {
    val waitingFor: List<ResponderSummary> = event.responders.filter { it.status != ParticipationStatus.DONE }

    val isClosed: Boolean
        get() = event.isCancelled ||
            (gaps.isEmpty() && (event.status == EventStatus.DONE || (event.responders.isNotEmpty() && waitingFor.isEmpty())))

    /** A detail that a shift lead fills in is missing. Without one, the event waits only for its volunteers, or for nobody. */
    val waitsForLead: Boolean get() = gaps.isNotEmpty()

    /** Open work of this viewer. A locked event with nothing left to fill is nobody's work any more. */
    val isOpenForMe: Boolean
        get() = isMine && waitsForLead && (fillable.isNotEmpty() || isBlockedAsVolunteer)
}

internal fun EventListItem.leadGapSource(): LeadGapSource {
    val eventHasTimes = startedAt != null || endedAt != null
    // Older events kept their hours on the volunteers only.
    fun hours(own: String?, ofResponder: (ResponderSummary) -> String?): String? =
        own ?: responders.takeIf { !eventHasTimes }?.map(ofResponder)?.takeIf { all -> all.all { !it.isNullOrBlank() } }?.firstOrNull()
    return LeadGapSource(
        hasEventType = eventType != null,
        hasRoad = road != null,
        policeEventId = policeEventId,
        patrolCallsignNumber = resolvePatrolCallsign(null, patrolCallsignNumber, patrolCallsign).number,
        hasDistrict = district != null,
        location = location,
        startTime = hours(startedAt) { it.startedAt },
        endTime = hours(endedAt) { it.endedAt },
        people = responders.map { LeadGapPerson(it.responderId, it.profile?.fullName, owesKm = it.totalKm == null && it.kmApplicable) },
        isCancelled = isCancelled,
        isShiftBorn = isShiftBorn,
    )
}

internal fun EventListItem.isLedBy(userId: String?): Boolean =
    userId != null && !isShiftBorn && (shiftLeadId == userId || secondaryLeads.any { it.userId == userId })

internal fun leadEvent(event: EventListItem, ui: AppUiState, now: Instant = Instant.now()): LeadEvent {
    val isMine = event.isLedBy(ui.userId)
    val gaps = leadGaps(event.leadGapSource())
    val blocked = event.blocksAssignedVolunteerEdit(ui.userId)
    val fillable = if (!isMine || blocked) {
        emptyList()
    } else {
        fillableLeadGaps(gaps, isEventEditAgeLocked(event.createdAt, ui.roles, now.toEpochMilli()))
    }
    return LeadEvent(event, isMine, gaps, fillable, isBlockedAsVolunteer = isMine && blocked)
}

/** What the front page shows under one filter. [LeadListFilter.OPEN] and [LeadListFilter.DETAILS] split [own] from [unit]. */
internal class LeadEventLists(val own: List<LeadEvent>, val unit: List<LeadEvent>, val hidesOlder: Boolean = false) {
    val isEmpty: Boolean get() = own.isEmpty() && unit.isEmpty()
}

private val newestFirst = compareByDescending<LeadEvent> { it.event.eventDate }.thenByDescending { it.event.startedAt.orEmpty() }

internal fun leadEventLists(ui: AppUiState, filter: LeadListFilter, today: LocalDate, now: Instant): LeadEventLists {
    val query = ui.unitEventsQuery.trim()
    val pinned = ui.myActiveEventPrefs.filter { it.kind == "pin" }.map { it.eventId }.toSet()
    val hidden = ui.myActiveEventPrefs.filter { it.kind == "hide" }.map { it.eventId }.toSet()
    val events = (ui.unitEvents + ui.myActiveUnitEvents + ui.myActivePinnedEvents)
        .distinctBy { it.id }
        .filter { query.isEmpty() || fieldsMatchQuery(it.leadSearchFields, query) }
        .let { rows -> filterShiftEvents(rows, ui.showShiftEvents && filter == LeadListFilter.ALL) { it.origin } }
        .map { leadEvent(it, ui, now) }
        .sortedWith(newestFirst)
    return when (filter) {
        LeadListFilter.OPEN -> {
            val own = events.filter { row ->
                val id = row.event.id
                // Taking an event off the list never hides details that wait for this lead.
                (row.isOpenForMe && (id !in hidden || row.fillable.isNotEmpty())) || (id in pinned && row.waitsForLead)
            }.sortedBy { it.fillable.isEmpty() }
            val ownIds = own.map { it.event.id }.toSet()
            val unit = events.filter {
                it.event.id !in ownIds && !it.isMine && it.waitsForLead && isInUnitFrontWindow(it.event.createdAt, now)
            }
            LeadEventLists(own, unit)
        }
        // The rules the drawer asks by, so every event here has something to fill in.
        LeadListFilter.DETAILS -> events.filter { it.waitsForLead }.partition { it.isMine }.let { (own, unit) -> LeadEventLists(own, unit) }
        LeadListFilter.MINE -> LeadEventLists(events.filter { it.isMine }, emptyList())
        LeadListFilter.ALL -> {
            val shown = if (ui.showOlderUnitEvents || query.isNotEmpty()) events else events.filter { it.event.eventDate.take(10) == today.toString() }
            LeadEventLists(shown, emptyList(), hidesOlder = shown.size < events.size)
        }
    }
}

/** What the cockpit shows: [open] waits for a shift lead, and in [done] the last detail came in within the hour. */
internal class CockpitEvents(val open: List<LeadEvent>, val done: List<LeadEvent>)

/** The unit's events of the last hours, the newest first. */
internal fun cockpitEvents(ui: AppUiState, query: String, now: Instant): CockpitEvents {
    val events = (ui.unitEvents + ui.myActiveUnitEvents)
        .distinctBy { it.id }
        .filter { query.isBlank() || fieldsMatchQuery(it.leadSearchFields, query.trim()) }
        .map { leadEvent(it, ui, now) }
        .sortedByDescending { it.event.createdAt?.let(::parseServerInstant) }
    return CockpitEvents(
        open = events.filter { it.waitsForLead && isInCockpitWindow(it.event.createdAt, now) },
        done = events.filter { it.wasJustFilled(now) },
    )
}

/** Nothing is missing any more, and the last change is from this hour. An event that ended in its fifth hour gets its hour too. */
private fun LeadEvent.wasJustFilled(now: Instant): Boolean {
    if (waitsForLead || event.isCancelled || event.isShiftBorn) return false
    if (!isInCockpitWindow(event.createdAt, now.minus(COCKPIT_DONE_WINDOW)) && !isInCockpitWindow(event.createdAt, now)) return false
    return isRecentlyFilled(event.responders.map { it.fillCompletableAt } + event.updatedAt, now)
}

/** A lead looks for an event by its road, place, number, type, shift lead or volunteer. */
internal val EventListItem.leadSearchFields: List<String?>
    get() = unitSearchFields + responders.flatMap { listOf(it.profile?.fullName, it.profile?.callsign) }

/** Who went out to the event, each with their number, so nobody has to look it up elsewhere. */
internal fun EventListItem.crewLine(): String = responders.mapNotNull { row ->
    val name = row.profile?.fullName?.trim()?.ifEmpty { null } ?: return@mapNotNull null
    listOfNotNull(name, row.profile.callsign?.trim()?.ifEmpty { null }).joinToString(" ")
}.joinToString(", ")

/** Who leads the event, or nothing when it has no name yet. */
internal fun LeadEvent.leadsLine(): String {
    val caption = event.leadsCaption()
    return if (caption.isBlank() || caption.startsWith("אחמ״ש")) caption else "אחמ״ש $caption"
}

/** Small lines under the title: when and where, and who is on it. */
internal fun LeadEvent.lines(today: LocalDate, query: String): List<String> = listOfNotNull(
    eventRowMeta(event, today, query),
    when {
        !isMine -> leadsLine().takeIf { it.isNotEmpty() }
        event.responders.size > 1 || gaps.isNotEmpty() -> event.crewLine()
        else -> null
    },
)

internal fun LeadEvent.statuses(): List<WorkStatus> = buildList {
    if (event.isCancelled) {
        add(WorkStatus("בוטל"))
        return@buildList
    }
    if (event.freeze.isFrozen) add(WorkStatus("ממתין לאישור מנהל", icon = YzIcons.Frozen))
    if (event.isShiftBorn) {
        add(WorkStatus(event.shiftBornStamp.label))
        return@buildList
    }
    if (gaps.isNotEmpty()) {
        add(if (isMine) WorkStatus(leadGapsLine(gaps), StatusTone.DUE, YzIcons.Alert) else WorkStatus(leadGapsLine(gaps)))
        if (isMine && event.responders.isNotEmpty() && !event.releasedToResponders()) {
            add(WorkStatus(HELD_FROM_RESPONDERS_LABEL, icon = YzIcons.Lock))
        }
        if (isBlockedAsVolunteer) {
            add(WorkStatus("שובצת לאירוע כמתנדב. רק אחמ״ש אחר או מנהל יכולים להשלים את הפרטים", icon = YzIcons.Lock))
        } else if (isMine && fillable.isEmpty()) {
            add(WorkStatus("האירוע נעול לעריכה. יש לפנות למנהל", icon = YzIcons.Lock))
        }
        return@buildList
    }
    if (isClosed) {
        add(WorkStatus("הושלם", StatusTone.DONE, YzIcons.Check))
    } else {
        add(WorkStatus(LEAD_ENTERED_LABEL, StatusTone.DONE, YzIcons.Check))
        waitingLabel(waitingFor)?.let { add(WorkStatus(it)) }
    }
}

private fun waitingLabel(people: List<ResponderSummary>): String? = when (people.size) {
    0 -> null
    1 -> "ממתין ל${people.first().profile?.fullName?.substringBefore(' ')?.takeIf { it.isNotBlank() } ?: "מתנדב אחד"}"
    else -> "ממתין ל־${people.size} מתנדבים"
}

/** An event this lead still answers for stays on the board. */
internal fun canLeaveMyActive(event: EventListItem, viewerId: String?): Boolean =
    viewerId == null || canRemoveFromMyActive(viewerId, event.shiftLeadId, event.status, event.isCancelled)

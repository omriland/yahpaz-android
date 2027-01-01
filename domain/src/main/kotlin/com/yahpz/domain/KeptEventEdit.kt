package com.yahpz.domain

/** The form saves by itself this long after the last change. Mirrors web `COCKPIT_AUTOSAVE_MS`. */
const val EVENT_AUTOSAVE_MS = 800L

const val EVENT_AUTOSAVE_IDLE = "הפרטים נשמרים אוטומטית"
const val EVENT_AUTOSAVE_BUSY = "שומר…"
const val EVENT_AUTOSAVE_DONE = "נשמר"
const val EVENT_AUTOSAVE_KEPT = "עוד לא נשלח. הפרטים שמורים בטלפון ויישלחו שוב לבד."
const val EVENT_AUTOSAVE_LOCKED = "באירוע נעול הפרטים נשמרים רק בלחיצה על שמירה"

/** How long to wait before trying again to send what did not get through. */
fun eventAutosaveDelayMs(failures: Int): Long = when (failures) {
    0 -> EVENT_AUTOSAVE_MS
    1 -> 5_000
    2 -> 15_000
    else -> 30_000
}

private val CLOCK_TIME = Regex("""([01]\d|2[0-3]):[0-5]\d""")

private fun isWholeTime(value: String): Boolean = value.isBlank() || CLOCK_TIME.matches(value.trim())

/** What may already go to the server while the lead is typing: a half-typed hour, date or number waits for its end. */
fun EventDraft.readyToSend(stored: EventDraft): EventDraft = copy(
    eventDate = if (normalizeReturnDate(eventDate) == null) stored.eventDate else eventDate,
    startTime = if (isWholeTime(startTime)) startTime else stored.startTime,
    endTime = if (isWholeTime(endTime)) endTime else stored.endTime,
    responders = responders.map { row ->
        val isNumber = row.totalKm.isBlank() || row.totalKm.trim().toDoubleOrNull() != null
        if (isNumber) row else row.copy(totalKm = stored.responders.of(row.responderId)?.totalKm.orEmpty())
    },
)

private fun List<EventResponderDraft>.of(responderId: String): EventResponderDraft? = firstOrNull { it.responderId == responderId }

/**
 * What the lead typed and the server never got, laid over the event as the server has it now. Only details that
 * differ between [base] and [typed] move over, so newer work of someone else stays. A volunteer taken off the event
 * is not taken off again: meanwhile they may have written their report.
 */
fun EventDraft.withTyped(base: EventDraft, typed: EventDraft): EventDraft {
    fun <T> pick(value: (EventDraft) -> T): T = value(if (value(base) != value(typed)) typed else this)
    val prefix = pick { it.patrolCallsignPrefix }
    val number = pick { it.patrolCallsignNumber }
    return copy(
        eventDate = pick { it.eventDate },
        policeEventId = pick { it.policeEventId },
        patrolCallsign = if (prefix == patrolCallsignPrefix && number == patrolCallsignNumber) patrolCallsign else formatPatrolCallsign(prefix, number),
        patrolCallsignPrefix = prefix,
        patrolCallsignNumber = number,
        startTime = pick { it.startTime },
        endTime = pick { it.endTime },
        eventTypeId = pick { it.eventTypeId },
        eventTypeDetail = pick { it.eventTypeDetail },
        roadId = pick { it.roadId },
        districtId = pick { it.districtId },
        station = pick { it.station },
        notes = pick { it.notes },
        isCancelled = pick { it.isCancelled },
        busLane = pick { it.busLane },
        busLaneLocation = pick { it.busLaneLocation },
        shiftLeadId = pick { it.shiftLeadId },
        secondaryLeads = if (base.forPersistCompare().secondaryLeads != typed.forPersistCompare().secondaryLeads) typed.secondaryLeads else secondaryLeads,
        responders = crewWithTyped(responders, base.responders, typed.responders),
    ).withLocationPin(pick { it.locationPin })
}

private fun crewWithTyped(
    now: List<EventResponderDraft>,
    base: List<EventResponderDraft>,
    typed: List<EventResponderDraft>,
): List<EventResponderDraft> {
    val kept = now.map { row ->
        val before = base.of(row.responderId) ?: EventResponderDraft(row.responderId, emergencyMeans = row.emergencyMeans)
        val after = typed.of(row.responderId) ?: return@map row
        row.copy(
            totalKm = if (before.totalKm != after.totalKm) after.totalKm else row.totalKm,
            emergencyMeans = if (before.emergencyMeans != after.emergencyMeans) after.emergencyMeans else row.emergencyMeans,
            treated = if (before.treated != after.treated) after.treated else row.treated,
        )
    }
    val added = typed.filter { base.of(it.responderId) == null && now.of(it.responderId) == null }
    return kept + added.map { it.copy(assignmentId = "") }
}

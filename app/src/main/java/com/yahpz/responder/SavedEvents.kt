package com.yahpz.responder

import com.yahpz.domain.isAutoOnMyActive

/**
 * Keeps a slow answer from covering a newer one. Each read takes a ticket when it leaves, and an answer is shown only
 * if nothing that left after it is on screen already.
 */
internal class ReadOrder {
    private var lastTaken = 0
    private var lastShown = 0

    fun take(): Int = ++lastTaken

    fun mayShow(ticket: Int): Boolean {
        if (ticket < lastShown) return false
        lastShown = ticket
        return true
    }
}

/** The lists with one event as the server has it after a save, so nobody waits for all of them to load again. */
internal fun AppUiState.withSavedEvent(saved: EventListItem): AppUiState {
    val known = (unitEvents + myActiveUnitEvents + myActivePinnedEvents + events).filter { it.id == saved.id }
    // A single event is read without its photos' mark.
    val event = if (known.any { it.hasImage }) saved.copy(hasImage = true) else saved
    fun List<EventListItem>.replaced() = map { if (it.id == event.id) event else it }
    fun List<EventListItem>.with() = if (any { it.id == event.id }) replaced() else listOf(event) + this
    val isActive = event.shiftLeadId == userId && isAutoOnMyActive(event.isCancelled, event.status)
    return copy(
        unitEvents = unitEvents.with(),
        myActiveUnitEvents = if (isActive) myActiveUnitEvents.with() else myActiveUnitEvents.filterNot { it.id == event.id },
        myActivePinnedEvents = myActivePinnedEvents.replaced(),
        events = events.replaced(),
    )
}

/** The lists after the server deleted an event. Its page closes with it. */
internal fun AppUiState.withoutEvent(eventId: String): AppUiState {
    fun List<EventListItem>.without() = filterNot { it.id == eventId }
    return copy(
        unitEvents = unitEvents.without(),
        myActiveUnitEvents = myActiveUnitEvents.without(),
        myActivePinnedEvents = myActivePinnedEvents.without(),
        events = events.without(),
        openEventId = openEventId.takeIf { it != eventId },
    )
}

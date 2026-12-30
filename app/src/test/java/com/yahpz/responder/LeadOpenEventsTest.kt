package com.yahpz.responder

import com.yahpz.domain.EventStatus
import com.yahpz.domain.ParticipationStatus
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Test

/** What counts as open for a shift lead: only an event in which a lead still has a detail to fill in. */
class LeadOpenEventsTest {
    private val now: Instant = Instant.parse("2026-11-16T10:00:00Z")

    /** Every detail of the lead is in; the volunteer has not reported yet. */
    private val waitsForVolunteer = EventListItem(
        id = "waits",
        eventDate = "2026-11-16",
        policeEventId = "4417",
        patrolCallsign = "12",
        startedAt = "2026-11-16T09:00:00+00:00",
        endedAt = "2026-11-16T09:30:00+00:00",
        createdAt = hoursAgo(1),
        location = "מחלף שורק",
        status = EventStatus.IN_PROGRESS,
        shiftLeadId = LEAD,
        district = Named("מרכז"),
        eventType = Named("תאונה"),
        road = Named("כביש 1"),
        responders = listOf(ResponderSummary(id = "p1", responderId = "yael", status = ParticipationStatus.PENDING, totalKm = 12.0)),
    )
    private val noEndTime = waitsForVolunteer.copy(id = "no-end", endedAt = null)
    private val unassigned = waitsForVolunteer.copy(id = "unassigned", status = EventStatus.DRAFT, responders = emptyList())

    private fun hoursAgo(hours: Long) = now.minus(hours, ChronoUnit.HOURS).toString()
    private fun lead(vararg events: EventListItem) = AppUiState(userId = LEAD, roles = listOf("shift_lead"), unitEvents = events.toList())
    private fun lists(ui: AppUiState, filter: LeadListFilter = LeadListFilter.OPEN) =
        leadEventLists(ui, filter, UnitEventsFixtures.TODAY, now)
    private fun List<LeadEvent>.ids() = map { it.event.id }

    @Test
    fun anEventThatWaitsOnlyForItsVolunteerIsNotOpenForItsLead() {
        assertEquals(listOf("no-end", "unassigned"), lists(lead(waitsForVolunteer, noEndTime, unassigned)).own.ids())
    }

    @Test
    fun missingKilometresKeepTheEventOpen() {
        val owesKm = waitsForVolunteer.copy(responders = waitsForVolunteer.responders.map { it.copy(totalKm = null) })
        assertEquals(listOf("waits"), lists(lead(owesKm)).own.ids())
    }

    @Test
    fun itIsStillFoundInTheWiderLists() {
        val ui = lead(waitsForVolunteer)
        assertEquals(listOf("waits"), lists(ui, LeadListFilter.MINE).own.ids())
        assertEquals(listOf("waits"), lists(ui, LeadListFilter.ALL).own.ids())
    }

    @Test
    fun anotherLeadsEventFollowsTheSameRule() {
        val ui = lead(waitsForVolunteer.copy(shiftLeadId = "dana"), noEndTime.copy(shiftLeadId = "dana"))
        assertEquals(listOf("no-end"), lists(ui).unit.ids())
    }

    @Test
    fun addingAnEventToTheListDoesNotKeepItOnceOnlyTheVolunteerIsLeft() {
        val pins = listOf("waits", "no-end").map { MyActiveEventPrefRow(userId = LEAD, eventId = it, kind = "pin") }
        val ui = lead(waitsForVolunteer.copy(shiftLeadId = "dana"), noEndTime.copy(shiftLeadId = "dana", createdAt = hoursAgo(9)))
        assertEquals(listOf("no-end"), lists(ui.copy(myActiveEventPrefs = pins)).own.ids())
    }

    @Test
    fun theCockpitShowsOpenEventsOfTheLastFiveHoursNewestFirst() {
        val ui = lead(
            waitsForVolunteer,
            noEndTime.copy(id = "older", createdAt = hoursAgo(4)),
            noEndTime.copy(id = "too-old", createdAt = hoursAgo(6)),
            noEndTime.copy(id = "cancelled", isCancelled = true),
            noEndTime.copy(id = "of-a-shift", origin = "shift"),
            unassigned.copy(shiftLeadId = "dana", createdAt = hoursAgo(2)),
            noEndTime,
        )
        assertEquals(listOf("no-end", "unassigned", "older"), cockpitEvents(ui, "", now).open.ids())
        assertEquals("search", listOf("older"), cockpitEvents(ui.copy(unitEvents = ui.unitEvents.map { if (it.id == "older") it.copy(location = "לטרון") else it }), "לטרון", now).open.ids())
    }

    @Test
    fun anEventStaysInTheCockpitForAnHourAfterItsLastDetail() {
        fun filled(id: String, minutesAgo: Long, openedHoursAgo: Long = 2) = waitsForVolunteer.copy(
            id = id,
            createdAt = hoursAgo(openedHoursAgo),
            updatedAt = now.minus(minutesAgo, ChronoUnit.MINUTES).toString(),
        )
        val kmJustIn = filled("km-just-in", minutesAgo = 90).let { event ->
            event.copy(responders = event.responders.map { it.copy(fillCompletableAt = now.minusSeconds(60).toString()) })
        }
        val ui = lead(
            noEndTime,
            filled("just-now", minutesAgo = 5),
            filled("over-an-hour", minutesAgo = 61),
            kmJustIn,
            filled("ended-in-its-fifth-hour", minutesAgo = 50, openedHoursAgo = 5),
            filled("opened-long-ago", minutesAgo = 5, openedHoursAgo = 9),
            filled("cancelled", minutesAgo = 5).copy(isCancelled = true),
            filled("of-a-shift", minutesAgo = 5).copy(origin = "shift"),
        )
        val cockpit = cockpitEvents(ui, "", now)
        assertEquals(listOf("no-end"), cockpit.open.ids())
        assertEquals(listOf("just-now", "km-just-in", "ended-in-its-fifth-hour"), cockpit.done.ids())
    }

    private companion object {
        const val LEAD = "lead"
    }
}

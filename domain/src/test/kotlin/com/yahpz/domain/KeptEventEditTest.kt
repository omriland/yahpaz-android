package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class KeptEventEditTest {
    private val yael = EventResponderDraft("yael", assignmentId = "a1", hasVehicle = true)
    private val base = EventDraft(eventDate = "30/12/2026", startTime = "22:10", roadId = "r1", responders = listOf(yael))

    @Test
    fun onlyWhatWasTypedGoesOverTheEventAsItIsNow() {
        val typed = base.copy(policeEventId = "4417", patrolCallsignPrefix = "אביב", patrolCallsignNumber = "12")
        val now = base.copy(endTime = "23:00", roadId = "r2", notes = "של אחמ״ש אחר")
        val merged = now.withTyped(base, typed)
        assertEquals(
            now.copy(
                policeEventId = "4417",
                patrolCallsignPrefix = "אביב",
                patrolCallsignNumber = "12",
                patrolCallsign = formatPatrolCallsign("אביב", "12"),
            ),
            merged,
        )
    }

    @Test
    fun aDetailThatWasClearedStaysCleared() {
        assertEquals("", base.withTyped(base, base.copy(startTime = "")).startTime)
    }

    @Test
    fun aTypedBusLaneLocationGoesOverWithItsMark() {
        val merged = base.copy(notes = "חדש").withTyped(base, base.copy(busLane = true, busLaneLocation = "נתיב ימני"))
        assertEquals(base.copy(notes = "חדש", busLane = true, busLaneLocation = "נתיב ימני"), merged)
    }

    @Test
    fun aPlaceMovesWithItsPin() {
        val old = LocationPinFields(location = "ישן", locationLat = 1.0, locationLng = 1.0)
        val new = LocationPinFields(location = "מחלף שורק", locationLat = 31.9, locationLng = 34.8)
        val merged = base.withLocationPin(old).withTyped(base, base.withLocationPin(new))
        assertEquals(new, merged.locationPin)
    }

    @Test
    fun volunteersAreAddedAndFilledButNeverRemovedAgain() {
        val dan = EventResponderDraft("dan", assignmentId = "a2")
        val opened = base.copy(responders = listOf(yael, dan))
        val typed = opened.copy(responders = listOf(yael.copy(totalKm = "14"), EventResponderDraft("noa")))
        val now = opened.copy(responders = listOf(yael.copy(status = ParticipationStatus.DONE), dan))
        assertEquals(
            listOf(yael.copy(status = ParticipationStatus.DONE, totalKm = "14"), dan, EventResponderDraft("noa")),
            now.withTyped(opened, typed).responders,
        )
    }

    @Test
    fun aVolunteerTakenOffMeanwhileDoesNotComeBack() {
        val typed = base.copy(responders = listOf(yael.copy(totalKm = "14")))
        assertEquals(emptyList<EventResponderDraft>(), base.copy(responders = emptyList()).withTyped(base, typed).responders)
    }

    @Test
    fun aHalfTypedHourWaitsAndTheRestGoes() {
        val typed = base.copy(startTime = "21:4", endTime = "23:15", policeEventId = "4417", responders = listOf(yael.copy(totalKm = "1.")))
        val sent = typed.readyToSend(base)
        assertEquals("22:10", sent.startTime)
        assertEquals("23:15", sent.endTime)
        assertEquals("4417", sent.policeEventId)
        assertEquals("22:10", base.copy(startTime = "29:00").readyToSend(base).startTime)
        assertEquals("", base.copy(startTime = "").readyToSend(base).startTime)
    }
}

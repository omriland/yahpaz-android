package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LeadGapsTest {
    private val yossi = LeadGapPerson("yossi", "יוסי לוי", owesKm = false)
    private val full = LeadGapSource(
        hasEventType = true,
        hasRoad = true,
        policeEventId = "4471702",
        patrolCallsignNumber = "12",
        hasDistrict = true,
        location = "מחלף שורק",
        startTime = "17:00",
        endTime = "18:00",
        people = listOf(yossi),
    )

    private fun labels(source: LeadGapSource) = leadGaps(source).map { it.label }

    @Test
    fun `a full event misses nothing`() = assertEquals(emptyList<LeadGap>(), leadGaps(full))

    @Test
    fun `each missing detail is the only one listed`() {
        assertEquals(listOf("סוג אירוע"), labels(full.copy(hasEventType = false)))
        assertEquals(listOf("כביש"), labels(full.copy(hasRoad = false)))
        assertEquals(listOf("מספר אירוע"), labels(full.copy(policeEventId = " ")))
        assertEquals(listOf("או״ק"), labels(full.copy(patrolCallsignNumber = null)))
        assertEquals(listOf("מתנדב"), labels(full.copy(people = emptyList())))
        assertEquals(listOf("שלוחה"), labels(full.copy(hasDistrict = false)))
        assertEquals(listOf("מיקום"), labels(full.copy(location = "")))
        assertEquals(listOf("שעת התחלה"), labels(full.copy(startTime = null)))
        assertEquals(listOf("שעת סיום"), labels(full.copy(endTime = null)))
    }

    @Test
    fun `an empty event lists everything in the order of the form`() {
        val empty = LeadGapSource(false, false, null, null, false, null, null, null, emptyList())
        assertEquals(LeadGapField.entries - LeadGapField.KM, leadGaps(empty).map { it.field })
    }

    @Test
    fun `kilometres are missing per volunteer by first name`() {
        val people = listOf(yossi.copy(owesKm = true), LeadGapPerson("dana", "דנה כהן", owesKm = true), LeadGapPerson("tal", "טל", false))
        assertEquals("חסר: ק״מ של יוסי · ק״מ של דנה", leadGapsLine(leadGaps(full.copy(people = people))))
    }

    @Test
    fun `cancelled events and shift events owe the lead nothing`() {
        assertTrue(leadGaps(full.copy(endTime = null, isCancelled = true)).isEmpty())
        assertTrue(leadGaps(full.copy(endTime = null, isShiftBorn = true)).isEmpty())
    }

    @Test
    fun `after the lock only kilometres stay open`() {
        val gaps = leadGaps(full.copy(endTime = null, people = listOf(yossi.copy(owesKm = true))))
        assertEquals(listOf(LeadGapField.KM), fillableLeadGaps(gaps, isLocked = true).map { it.field })
        assertEquals(gaps, fillableLeadGaps(gaps, isLocked = false))
    }

    @Test
    fun `the button says what it opens`() {
        val noCrew = leadGaps(full.copy(people = emptyList()))
        val noEnd = leadGaps(full.copy(endTime = null))
        assertEquals("שיבוץ", leadFillActionLabel(noCrew))
        assertEquals("שיבוץ מתנדב", leadFillActionName(noCrew))
        assertEquals("השלמה", leadFillActionLabel(noEnd))
        assertEquals("השלמת שעת סיום", leadFillActionName(noEnd))
        assertEquals("השלמת פרטים", leadFillActionName(noCrew + noEnd))
    }

    @Test
    fun `one asked detail must be filled`() {
        val end = LeadGap(LeadGapField.END_TIME)
        val km = LeadGap(LeadGapField.KM, "yossi", "יוסי לוי")
        assertEquals(mapOf(end to "חסר"), leadFillErrors(listOf(end), listOf(end)))
        assertEquals(mapOf(km to "צריך להזין מספר"), leadFillErrors(listOf(km), listOf(km)))
        assertTrue(leadFillErrors(listOf(end), emptyList()).isEmpty())
    }

    @Test
    fun `out of several details one is enough`() {
        val end = LeadGap(LeadGapField.END_TIME)
        val road = LeadGap(LeadGapField.ROAD)
        assertEquals(setOf(end, road), leadFillErrors(listOf(road, end), listOf(road, end)).keys)
        assertTrue(leadFillErrors(listOf(road, end), listOf(road)).isEmpty())
    }

    @Test
    fun `assigning alone never blocks the save`() {
        val crew = LeadGap(LeadGapField.RESPONDERS)
        assertTrue(leadFillErrors(listOf(crew), listOf(crew)).isEmpty())
    }

    @Test
    fun `80 kilometres wait for a manager and 79 do not`() {
        assertFalse(kmWaitsForManager("79"))
        assertTrue(kmWaitsForManager("80"))
        assertTrue(kmWaitsForManager("250"))
        assertFalse(kmWaitsForManager("0"))
        assertFalse(kmWaitsForManager(""))
    }

    @Test
    fun `the message after saving says what is left`() {
        val road = listOf(LeadGap(LeadGapField.ROAD))
        assertEquals("נשמר, ממתין לאישור מנהל", leadFillSavedMessage(road, savedKmWaits = true, volunteersStillReporting = true))
        assertEquals("נשמר. חסר: כביש", leadFillSavedMessage(road, savedKmWaits = false, volunteersStillReporting = true))
        assertEquals("כל הפרטים שלך הושלמו", leadFillSavedMessage(emptyList(), false, volunteersStillReporting = true))
        assertEquals("האירוע הושלם", leadFillSavedMessage(emptyList(), false, volunteersStillReporting = false))
    }

    @Test
    fun `the unit part looks back exactly two hours`() {
        val now = Instant.parse("2026-12-27T16:54:00Z")
        assertTrue(isInUnitFrontWindow("2026-12-27T14:54:00Z", now))
        assertFalse(isInUnitFrontWindow("2026-12-27T14:53:00Z", now))
        assertFalse(isInUnitFrontWindow("2026-12-26T16:54:00Z", now))
        assertFalse(isInUnitFrontWindow(null, now))
    }

    private val draft = EventDraft(
        eventDate = "2026-12-20",
        eventTypeId = "crash",
        roadId = "443",
        policeEventId = "4471702",
        patrolCallsignNumber = "12",
        districtId = "center",
        location = "מחלף שורק",
        startTime = "17:00",
        endTime = "18:00",
        responders = listOf(
            EventResponderDraft("yossi", assignmentId = "a1", totalKm = ""),
            EventResponderDraft("dana", assignmentId = "a2", totalKm = "", hasVehicle = false),
            EventResponderDraft("tal", assignmentId = "a3", totalKm = "30"),
        ),
    )

    @Test
    fun `a volunteer without a car owes no kilometres`() {
        val gaps = leadGaps(draft.leadGapSource { "יוסי לוי" })
        assertEquals(listOf(LeadGap(LeadGapField.KM, "yossi", "יוסי לוי")), gaps)
    }

    @Test
    fun `a locked event writes only kilometres that were missing`() {
        val next = draft.copy(
            endTime = "19:00",
            responders = draft.responders.map { it.copy(totalKm = "41") },
        )
        assertEquals(mapOf("a1" to 41.0), lockedKmWrites(draft, next))
        assertEquals(emptyMap<String, Double>(), lockedKmWrites(draft, draft))
    }

    @Test
    fun `zero kilometres is a number`() {
        val next = draft.copy(responders = draft.responders.map { it.copy(totalKm = "0") })
        assertEquals(mapOf("a1" to 0.0), lockedKmWrites(draft, next))
        assertTrue(leadGaps(next.leadGapSource { null }).isEmpty())
    }

    @Test
    fun `ending now is offered today and past midnight`() {
        assertTrue(offersEndNow("2026-12-27", "17:00", today = "2026-12-27", now = "18:54"))
        assertTrue(offersEndNow("2026-12-26", "23:10", today = "2026-12-27", now = "00:30"))
        assertFalse(offersEndNow("2026-12-26", "10:00", today = "2026-12-27", now = "11:00"))
        assertFalse(offersEndNow("2026-12-20", "23:10", today = "2026-12-27", now = "00:30"))
    }

    @Test
    fun `quick end times count back over midnight`() {
        assertEquals("18:39", minutesBefore("18:54", 15))
        assertEquals("23:50", minutesBefore("00:20", 30))
    }
}

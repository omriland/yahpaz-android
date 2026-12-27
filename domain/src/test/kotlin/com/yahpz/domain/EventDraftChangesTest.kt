package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDraftChangesTest {
    private val saved = EventDraft(
        eventDate = "2026-12-27",
        policeEventId = "9001",
        startTime = "10:00",
        responders = listOf(EventResponderDraft(responderId = "noa", totalKm = "12")),
    )

    @Test
    fun `the event number is checked again only when it, its day or a cancellation changes`() {
        assertTrue(keepsPoliceEventId(saved, saved.copy(endTime = "11:00", location = "צומת")))
        val changed = listOf(saved.copy(policeEventId = "9002"), saved.copy(eventDate = "2026-12-26"), saved.copy(isCancelled = true))
        assertTrue(changed.none { keepsPoliceEventId(saved, it) })
    }

    @Test
    fun `volunteers are written again when they or the hours they carry change`() {
        assertTrue(keepsCrewRows(saved, saved.copy(location = "צומת", policeEventId = "9002")))
        val changed = listOf(
            saved.copy(responders = emptyList()),
            saved.copy(responders = saved.responders.map { it.copy(totalKm = "13") }),
            saved.copy(eventDate = "2026-12-26"),
            saved.copy(startTime = "10:05"),
            saved.copy(endTime = "11:00"),
            saved.copy(isCancelled = true),
        )
        changed.forEach { assertFalse("$it", keepsCrewRows(saved, it)) }
    }

    @Test
    fun `leaving the board hides an event that would come back by itself`() {
        val prefs = listOf(ActivePref("a", "pin"), ActivePref("b", "pin"))
        assertEquals(listOf(ActivePref("b", "pin")), prefsAfterRemoveFromMyActive(prefs, "a", isAuto = false))
        assertEquals(listOf(ActivePref("b", "pin"), ActivePref("a", "hide")), prefsAfterRemoveFromMyActive(prefs, "a", isAuto = true))
    }
}

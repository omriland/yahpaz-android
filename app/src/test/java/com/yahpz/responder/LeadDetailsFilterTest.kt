package com.yahpz.responder

import com.yahpz.domain.LeadGapField
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeadDetailsFilterTest {
    private val ui = UnitEventsFixtures.leadState()
    private fun lists(state: AppUiState = ui) = leadEventLists(state, LeadListFilter.DETAILS, UnitEventsFixtures.TODAY, Instant.now())

    @Test
    fun showsEventsWhoseKmIsInAndAnotherDetailIsMissing() {
        val noKmOwed = ui.copy(
            unitEvents = ui.unitEvents.map { event -> event.copy(responders = event.responders.map { it.copy(totalKm = 12.0) }) },
            myActiveUnitEvents = emptyList(),
        )
        val own = lists(noKmOwed).own
        assertTrue("e3 lacks its number and road", own.any { it.event.id == "e3" })
        assertTrue(own.none { row -> row.gaps.any { it.field == LeadGapField.KM } })
    }

    @Test
    fun ownEventsStandApartFromOtherLeads() {
        val shown = lists()
        assertTrue(shown.own.isNotEmpty() && shown.own.all { it.isMine })
        assertTrue(shown.unit.isNotEmpty() && shown.unit.none { it.isMine })
    }

    @Test
    fun anEventWithNothingMissingIsLeftOut() {
        val shown = lists().run { own + unit }
        assertTrue(shown.all { it.gaps.isNotEmpty() })
        assertFalse("cancelled", shown.any { it.event.id == "e6" })
        assertEquals(shown.size, shown.distinctBy { it.event.id }.size)
    }
}

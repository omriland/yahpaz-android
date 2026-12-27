package com.yahpz.responder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class WayBackTest {
    private val lead = UnitEventsFixtures.leadState()

    @Test
    fun shiftsGoBackToTheTabTheyWereOpenedFrom() {
        val shifts = lead.withTab(AppTab.INBOX).withTab(AppTab.SHIFTS)
        assertEquals(AppTab.INBOX, shifts.withShiftsClosed().tab)
        assertEquals("through the unit's shifts", AppTab.INBOX, shifts.withTab(AppTab.UNIT_SHIFTS).withShiftsClosed().tab)
        assertEquals("nothing behind them", frontTab(lead.roles), lead.copy(tab = AppTab.SHIFTS).withShiftsClosed().tab)
    }

    @Test
    fun aScreenGoesBackToTheOneUnderIt() {
        val form = lead.withTool(ToolsDestination.REPORT_CATALOG).withTool(ToolsDestination.MAP).withTool(ToolsDestination.NEW_EVENT)
        val steps = generateSequence(form) { it.withToolClosed() }.map { it.toolsDestination }.take(4).toList()
        assertEquals(listOf(ToolsDestination.NEW_EVENT, ToolsDestination.MAP, ToolsDestination.REPORT_CATALOG, ToolsDestination.HUB), steps)
    }

    @Test
    fun aReportRestoredAloneGoesBackToItsList() {
        val report = lead.copy(toolsDestination = ToolsDestination.REPORT)
        assertEquals(ToolsDestination.REPORT_CATALOG, report.withToolClosed().toolsDestination)
    }

    @Test
    fun editingAnEventComesBackToItsPageOnTheSameTab() {
        val page = lead.withTab(AppTab.INBOX).copy(documentedOpen = true, openEventId = "e1")
        val back = page.withTool(ToolsDestination.EDIT_EVENT).copy(editingEventId = "e1").withToolClosed()
        assertEquals(listOf(AppTab.INBOX, "e1", true), listOf(back.tab, back.openEventId, back.documentedOpen))
        assertNull(back.editingEventId)
    }

    @Test
    fun aShiftLeadLandsOnTheCockpitAndAVolunteerAtHome() {
        assertEquals(AppTab.COCKPIT, frontTab(listOf("shift_lead", "responder")))
        assertEquals(AppTab.TODAY, frontTab(listOf("responder")))
    }

    @Test
    fun choosingATabShowsItsFirstPage() = assertFalse(lead.copy(documentedOpen = true).withTab(AppTab.INBOX).documentedOpen)
}

package com.yahpz.responder

import com.yahpz.domain.EventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedEventsTest {
    private val base = UnitEventsFixtures.leadState()
    private val mine = base.myActiveUnitEvents.first { it.id == "e1" }.copy(shiftLeadId = base.userId, status = EventStatus.IN_PROGRESS, isCancelled = false)
    private val ui = base.copy(unitEvents = listOf(mine.copy(hasImage = true)), myActiveUnitEvents = listOf(mine), events = emptyList())

    @Test
    fun aSavedEventReplacesTheOldOneAndKeepsItsPhotoMark() {
        val after = ui.withSavedEvent(mine.copy(location = "צומת חדש"))
        assertEquals(listOf("צומת חדש"), after.unitEvents.map { it.location })
        assertEquals(listOf("צומת חדש"), after.myActiveUnitEvents.map { it.location })
        assertTrue(after.unitEvents.single().hasImage)
    }

    @Test
    fun aNewEventJoinsTheListsAndACancelledOneLeavesTheActive() {
        assertEquals(setOf("new", "e1"), ui.withSavedEvent(mine.copy(id = "new")).myActiveUnitEvents.map { it.id }.toSet())
        val cancelled = ui.withSavedEvent(mine.copy(isCancelled = true))
        assertTrue(cancelled.myActiveUnitEvents.isEmpty() && cancelled.unitEvents.single().isCancelled)
    }

    @Test
    fun aDeletedEventLeavesEveryListAndClosesItsPage() {
        val after = ui.copy(openEventId = "e1").withoutEvent("e1")
        assertTrue((after.unitEvents + after.myActiveUnitEvents).isEmpty())
        assertNull(after.openEventId)
        assertEquals("e2", ui.copy(openEventId = "e2").withoutEvent("e1").openEventId)
    }

    @Test
    fun anAnswerThatLeftEarlierNeverCoversANewerOne() {
        val reads = ReadOrder()
        val slowList = reads.take()
        val savedEvent = reads.take()
        assertTrue(reads.mayShow(savedEvent))
        assertFalse(reads.mayShow(slowList))
        assertTrue(reads.mayShow(reads.take()))
    }
}

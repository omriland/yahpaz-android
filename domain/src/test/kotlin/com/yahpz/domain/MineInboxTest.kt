package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MineInboxTest {
    @Test
    fun openMineSummary() {
        assertEquals("אין אירועים שממתינים לתיעוד.", openMineSummary(0, true))
        assertEquals("יש לך אירוע אחד לתעד.", openMineSummary(1, true))
        assertEquals("יש לך שני אירועים לתעד.", openMineSummary(2, true))
        assertEquals("יש לך 3 אירועים לתעד.", openMineSummary(3, true))
        assertEquals("טוען את הדיווחים שלך…", openMineSummary(0, false))
    }

    @Test
    fun pendingTabLabelIncludesCountOnlyWhenThereIsWork() {
        assertEquals("ממתינים לתיעוד", minePendingTabLabel(0))
        assertEquals("ממתינים לתיעוד 3", minePendingTabLabel(3))
    }

    @Test
    fun loggedTabLabel() {
        assertEquals("תועדו", MINE_LOGGED_TAB_LABEL)
    }

    @Test
    fun pendingEmptyCopy() {
        assertEquals("אין אירועים שממתינים לתיעוד.", MINE_PENDING_EMPTY_TITLE)
        assertEquals("אירוע חדש יופיע כאן כשישויך אליך.", MINE_PENDING_EMPTY_CAPTION)
        assertEquals("לצפייה באירועים שתועדו", MINE_PENDING_EMPTY_VIEW_LOGGED)
    }

    @Test
    fun mineEventMatchesQuery() {
        val event = MineSearchFields("12-34", "כביש 1", "צומת גזר")
        assertTrue(mineEventMatchesQuery(event, "גזר"))
        assertTrue(mineEventMatchesQuery(event, "12"))
        assertFalse(mineEventMatchesQuery(event, "איילון"))
    }

    @Test
    fun partitionPutsOpenParticipationsInPending() {
        val sections = partitionMineList(
            listOf(
                MineListEvent("a", "2026-08-17", ParticipationStatus.PENDING),
                MineListEvent("b", "2026-08-16", ParticipationStatus.DONE, 12.0),
                MineListEvent("c", "2026-08-10", ParticipationStatus.IN_PROGRESS),
            ),
            "2026-08-17",
            1,
        )
        assertEquals(listOf("a", "c"), sections.pending.map { it.id })
        assertEquals(listOf("b"), sections.logged.map { it.id })
    }

    @Test
    fun partitionKeepsDoneWithoutKmInPending() {
        val sections = partitionMineList(
            listOf(
                MineListEvent("done-km", "2026-08-17", ParticipationStatus.DONE, 12.0),
                MineListEvent("done-no-km", "2026-08-16", ParticipationStatus.DONE, null),
            ),
            "2026-08-17",
            1,
        )
        assertEquals(listOf("done-no-km"), sections.pending.map { it.id })
        assertEquals(listOf("done-km"), sections.logged.map { it.id })
    }

    @Test
    fun fillCtaLabels() {
        assertEquals("השלמת התיעוד שלי", mineFillCtaLabel(ParticipationStatus.PENDING))
        assertEquals("המשך התיעוד", mineFillCtaLabel(ParticipationStatus.IN_PROGRESS))
        assertNull(mineFillCtaLabel(ParticipationStatus.DONE))
        assertEquals("עריכת הדיווח", mineFillCtaLabel(ParticipationStatus.DONE, finishedEditable = true))
    }

    @Test
    fun participationStampsForViewer() {
        assertEquals("הושלם", participationStamp(ParticipationStatus.DONE, true).label)
        assertEquals("טיוטה נשמרה", participationStamp(ParticipationStatus.IN_PROGRESS, true).label)
        assertEquals("ממתין לתיעוד", participationStamp(ParticipationStatus.PENDING, true).label)
    }

    @Test
    fun searchHighlightRangesMarksMatchingSubstring() {
        assertEquals(
            listOf(TextHighlightRange(5, 8)),
            searchHighlightRanges("צומת גזר", "גזר"),
        )
    }

    @Test
    fun searchHighlightRangesFindsEnglishKeyboardMappedHebrew() {
        val ranges = searchHighlightRanges("צומת גזר", "dzr")
        assertEquals(listOf(TextHighlightRange(5, 8)), ranges)
    }

    @Test
    fun searchHighlightRangesEmptyWhenQueryBlank() {
        assertTrue(searchHighlightRanges("צומת גזר", "   ").isEmpty())
    }

    @Test
    fun groupByShiftKeepsOneBlockPerShiftEvenWhenRowsAreNotConsecutive() {
        val rows = listOf("a" to "s1", "m" to null, "b" to "s2", "c" to "s1")
        val blocks = groupByShift(rows) { it.second }
        assertEquals(3, blocks.size)
        val first = blocks[0] as ShiftGroupBlock.Group
        assertEquals("s1", first.shiftId)
        assertEquals(listOf("a", "c"), first.items.map { it.first })
        assertEquals("m", (blocks[1] as ShiftGroupBlock.Single).item.first)
        assertEquals(listOf("b"), (blocks[2] as ShiftGroupBlock.Group).items.map { it.first })
    }

    @Test
    fun partitionUsesTheShiftBornRuleWhenGiven() {
        val sections = partitionMineList(
            listOf(
                // Done participation with no KM is open for a manual event...
                MineListEvent("manual", "2026-11-01", ParticipationStatus.DONE, totalKm = null),
                // ...but a shift-born event never has KM; its own rule closes it.
                MineListEvent("shift-done", "2026-11-01", ParticipationStatus.DONE, totalKm = null, shiftBornOpen = false),
                MineListEvent("shift-open", "2026-11-01", ParticipationStatus.DONE, totalKm = null, shiftBornOpen = true),
            ),
            "2026-11-03",
            1,
        )
        assertEquals(listOf("manual", "shift-open"), sections.pending.map { it.id })
        assertEquals(listOf("shift-done"), sections.logged.map { it.id })
    }
}


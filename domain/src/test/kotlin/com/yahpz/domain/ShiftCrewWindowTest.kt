package com.yahpz.domain

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors web `shiftWindow.test.ts`, `shiftCrewEditLimit.test.ts` and `shiftBornEvents.test.ts`. */
class ShiftCrewWindowTest {
    private val startsAt = Instant.parse("2026-11-22T05:00:00Z")
    private val endsAt = Instant.parse("2026-11-22T13:00:00Z")
    private val live = ShiftCrewWindow("2026-11-22", startsAt, endsAt)
    private val old = ShiftCrewWindow("2026-11-22", null, null)
    private val halfHourBefore = startsAt.minus(Duration.ofMinutes(30))
    private val thirtyDaysAfter = endsAt.plus(Duration.ofDays(30))
    private val second = Duration.ofSeconds(1)

    @Test
    fun eventWindowOpensHalfAnHourBeforeTheStart() {
        assertFalse(live.isEventWindowOpen(halfHourBefore.minus(second)))
        assertTrue(live.isEventWindowOpen(halfHourBefore))
    }

    @Test
    fun eventWindowClosesThirtyDaysAfterTheEnd() {
        assertTrue(live.isEventWindowOpen(thirtyDaysAfter.minus(second)))
        assertFalse(live.isEventWindowOpen(thirtyDaysAfter))
    }

    @Test
    fun aReopenKeepsTheWindowOpenUntilItEnds() {
        val reopened = live.copy(reopenedUntil = thirtyDaysAfter.plus(Duration.ofDays(7)))
        val lateMoment = thirtyDaysAfter.plus(Duration.ofDays(6))
        assertTrue(reopened.isEventWindowOpen(lateMoment))
        assertFalse(reopened.isCrewEditExpired(lateMoment))
        assertFalse(reopened.isEventWindowOpen(thirtyDaysAfter.plus(Duration.ofDays(7))))
        assertTrue(reopened.isCrewEditExpired(thirtyDaysAfter.plus(Duration.ofDays(7))))
    }

    @Test
    fun aShiftWithoutHoursNeverOpensEventsAndExpiresByDate() {
        assertFalse(old.isEventWindowOpen(startsAt))
        assertFalse(old.isCrewEditExpired(Instant.parse("2026-12-22T21:59:00Z")))
        assertTrue(old.isCrewEditExpired(Instant.parse("2026-12-22T22:01:00Z")))
    }

    @Test
    fun crewOpensEventsWellAfterFortyEightHours() {
        assertTrue(canCreateShiftEvent(live, endsAt.plus(Duration.ofDays(3))))
        assertFalse(canCreateShiftEvent(live, thirtyDaysAfter))
    }

    @Test
    fun onlyAnEmptyEventIsDeleted() {
        assertFalse(canDeleteShiftEvent(canManage = true, window = live, empty = false, done = false, now = endsAt))
        assertTrue(canDeleteShiftEvent(canManage = true, window = live, empty = true, done = true, now = thirtyDaysAfter))
        assertTrue(canDeleteShiftEvent(canManage = false, window = live, empty = true, done = false, now = endsAt))
        assertFalse(canDeleteShiftEvent(canManage = false, window = live, empty = true, done = true, now = endsAt))
        assertFalse(canDeleteShiftEvent(canManage = false, window = live, empty = true, done = false, now = thirtyDaysAfter))
    }

    private fun access(window: ShiftCrewWindow, now: Instant, done: Boolean = false, canManage: Boolean = false, onCrew: Boolean = true) =
        shiftBornFillAccess(canManage, onCrew, done, window, now)

    @Test
    fun crewEditsALiveShiftReportForThirtyDaysEvenWhenDone() {
        assertFalse(access(live, halfHourBefore).readOnly)
        assertFalse(access(live, endsAt.plus(Duration.ofDays(10)), done = true).readOnly)
        assertEquals(
            ShiftBornFillAccess(true, SHIFT_CREW_EDIT_EXPIRED_MESSAGE),
            access(live, thirtyDaysAfter),
        )
        assertEquals(ShiftBornFillAccess(true, SHIFT_NOT_STARTED), access(live, halfHourBefore.minus(second)))
    }

    @Test
    fun oldShiftFollowsTheDateAndLocksWhenDone() {
        val dayBefore = Instant.parse("2026-11-21T10:00:00Z")
        assertEquals(ShiftBornFillAccess(true, SHIFT_BORN_TOO_EARLY), access(old, dayBefore))
        assertFalse(access(old, startsAt).readOnly)
        assertEquals(ShiftBornFillAccess(true, SHIFT_BORN_DONE_LOCKED), access(old, startsAt, done = true))
        assertFalse(access(old.copy(reopenedUntil = endsAt), startsAt, done = true).readOnly)
    }

    @Test
    fun leadsAlwaysEditAndOutsidersNever() {
        assertFalse(access(live, thirtyDaysAfter, done = true, canManage = true).readOnly)
        assertEquals(ShiftBornFillAccess(true, null), access(live, endsAt, onCrew = false))
    }

    @Test
    fun reopeningADoneEvent() {
        fun may(
            window: ShiftCrewWindow = live,
            now: Instant = endsAt,
            canManage: Boolean = false,
            done: Boolean = true,
            cancelled: Boolean = false,
        ) = canReopenShiftBornEvent(canManage, onCrew = true, done, cancelled, window, now)
        assertTrue(may())
        assertTrue(may(canManage = true, now = thirtyDaysAfter))
        assertFalse(may(now = thirtyDaysAfter))
        assertFalse(may(done = false))
        assertFalse(may(cancelled = true, canManage = true))
        assertFalse(may(window = old, canManage = true))
        assertTrue(may(window = old.copy(reopenedUntil = endsAt.plus(second))))
    }

    @Test
    fun photosFollowTheWindow() {
        fun may(now: Instant, canManage: Boolean = false, cancelled: Boolean = false) =
            shiftBornMediaWritable(canManage, onCrew = true, cancelled, live, now)
        assertTrue(may(halfHourBefore))
        assertFalse(may(halfHourBefore.minus(second)))
        assertFalse(may(thirtyDaysAfter))
        assertTrue(may(thirtyDaysAfter, canManage = true))
        assertFalse(may(endsAt, cancelled = true))
        assertFalse(shiftBornMediaWritable(canManage = true, onCrew = false, cancelled = false, live, endsAt))
    }

    @Test
    fun editingTheShiftItself() {
        assertTrue(canEditShift(canManage = true, onCrew = false, live, thirtyDaysAfter))
        assertTrue(canEditShift(canManage = false, onCrew = true, live, endsAt.plus(Duration.ofDays(5))))
        assertFalse(canEditShift(canManage = false, onCrew = true, live, thirtyDaysAfter))
        assertFalse(canEditShift(canManage = false, onCrew = false, live, endsAt))
    }

    @Test
    fun fillButtonGoesAwayForTheCrewOnceExpired() {
        assertEquals(
            ShiftFillButton.HIDDEN,
            shiftFillButton("2026-11-22", ShiftStatus.DRAFT, canManage = false, today = "2026-12-26", crewEditExpired = true),
        )
        assertEquals(
            ShiftFillButton.ENABLED,
            shiftFillButton("2026-11-22", ShiftStatus.DRAFT, canManage = true, today = "2026-12-26", crewEditExpired = true),
        )
    }

    private val serverDraft = ShiftBornFillDraft(location = "צומת", shiftLeadId = "lead-1")

    @Test
    fun deviceCopyIsRestoredAndWarnsWhenATeammateSavedLater() {
        val typed = serverDraft.copy(treatmentDetail = "חילוץ")
        val sameVersion = resolveShiftBornStash(serverDraft, "v1", ShiftBornStash(typed, "v1", "lead-1"))
        assertEquals(RestoredShiftBornDraft(typed, restored = true, serverMovedOn = false), sameVersion)
        assertTrue(resolveShiftBornStash(serverDraft, "v2", ShiftBornStash(typed, "v1", "lead-1")).serverMovedOn)
        assertFalse(resolveShiftBornStash(serverDraft, "v2", ShiftBornStash(serverDraft, "v1", "lead-1")).restored)
        assertFalse(resolveShiftBornStash(serverDraft, "v2", null).restored)
    }

    @Test
    fun anUntouchedLeadPickerFollowsTheServer() {
        val typed = serverDraft.copy(treatmentDetail = "חילוץ")
        val moved = serverDraft.copy(shiftLeadId = "lead-2")
        assertEquals("lead-2", resolveShiftBornStash(moved, "v2", ShiftBornStash(typed, "v1", "lead-1")).draft.shiftLeadId)
        val picked = typed.copy(shiftLeadId = "lead-3")
        assertEquals("lead-3", resolveShiftBornStash(moved, "v2", ShiftBornStash(picked, "v1", "lead-1")).draft.shiftLeadId)
    }

    @Test
    fun leadIsSentOnlyWhenChanged() {
        assertNull(shiftLeadIdToSave("lead-1", "lead-1"))
        assertNull(shiftLeadIdToSave(" ", "lead-1"))
        assertEquals("lead-2", shiftLeadIdToSave("lead-2", "lead-1"))
    }

    @Test
    fun leadPickerAlwaysHoldsTheCurrentLead() {
        val candidates = listOf(ShiftLeadOption("lead-2", "דנה · 12"))
        assertEquals("lead-1", shiftBornLeadOptions(candidates, "lead-1", "עמרי · 7").first().id)
        assertEquals(candidates, shiftBornLeadOptions(candidates, "lead-2", "דנה · 12"))
    }

    @Test
    fun aCancelledShiftEventNeedsNoReport() {
        val cancelled = ShiftBornEventSnapshot(status = EventStatus.IN_PROGRESS, cancelled = true)
        assertEquals("בוטל", shiftBornFillStamp(cancelled).label)
        assertFalse(mineShiftBornIsOpen(EventStatus.IN_PROGRESS, null, cancelled = true))
        assertNull(shiftBornFillCtaLabel(cancelled))
    }

    @Test
    fun onSitePatrolAloneMakesAnEventNotEmpty() {
        assertFalse(isShiftBornEventEmpty(ShiftBornEventSnapshot(EventStatus.IN_PROGRESS, onSitePatrol = "ניידת 12")))
    }

    @Test
    fun serverRefusalsReadAsActions() {
        assertEquals(SHIFT_CREW_EDIT_EXPIRED_MESSAGE, mapShiftBornFillError("חלון התיעוד של המשמרת נסגר."))
        assertEquals(SHIFT_BORN_CANCELLED_LOCKED, mapShiftBornFillError("event_cancelled"))
        assertEquals(SHIFT_LEAD_INVALID_ERROR, mapShiftBornFillError("x $SHIFT_LEAD_INVALID_ERROR"))
    }

    @Test
    fun cancelControl() {
        assertEquals(ShiftEventCancelControl.ENABLED, shiftEventCancelControl(false, 0, windowOpen = true))
        assertEquals(ShiftEventCancelControl.BLOCKED_TREATED, shiftEventCancelControl(false, 2, windowOpen = true))
        assertEquals(ShiftEventCancelControl.HIDDEN, shiftEventCancelControl(true, 0, windowOpen = true))
        assertEquals(ShiftEventCancelControl.HIDDEN, shiftEventCancelControl(false, 0, windowOpen = false))
        assertEquals(SHIFT_EVENT_CANCEL_BLOCKED, shiftEventCancelError("treated_vehicles_exist"))
    }

    @Test
    fun onSitePatrolIsCappedAndTrimmedOnSave() {
        assertEquals("1234567890123456", onSitePatrolForInput("12345678901234567890"))
        assertEquals("ניידת", onSitePatrolForSave("  ניידת  "))
        assertEquals("", onSitePatrolForSave(null))
    }

    private fun facts(vehicle: String, start: Double? = null, end: Double? = null, vararg events: EventStatus) =
        ShiftLogFacts(vehicle, start, end, endsAt, events.map { ShiftBornEventSnapshot(it) })

    @Test
    fun patrolShiftClosesWithoutKilometresOnlyAfterItEndsWithEveryEventDone() {
        val patrol = facts("patrol_north", null, null, EventStatus.DONE)
        assertEquals(ShiftStatus.DRAFT, deriveShiftLogStatus(patrol, startsAt))
        assertEquals(ShiftStatus.CLOSED, deriveShiftLogStatus(patrol, endsAt))
        assertEquals(ShiftStatus.IN_PROGRESS, deriveShiftLogStatus(facts("patrol_north"), endsAt))
        assertEquals(ShiftStatus.DRAFT, deriveShiftLogStatus(facts("personal", null, null, EventStatus.DONE), endsAt))
        assertEquals(ShiftStatus.CLOSED, deriveShiftLogStatus(facts("personal", 1.0, 2.0), endsAt))
    }

    @Test
    fun privateCarKilometresNeedShiftManagerPowers() {
        assertFalse(canEditShiftOdometer(listOf("responder", "shift_lead"), "personal"))
        assertTrue(canEditShiftOdometer(listOf("responder"), "patrol_center"))
        assertTrue(canEditShiftOdometer(listOf("shift_manager"), "personal"))
        assertTrue(canEditShiftOdometer(listOf("admin"), "personal"))
    }
}

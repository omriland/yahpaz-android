package com.yahpz.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrentShiftTest {
    private fun currentShift(
        kind: String = "morning",
        endsAt: String = "2026-11-22T13:00:00Z",
    ) = CurrentShift(
        id = "shift-1",
        shiftKind = kind,
        shiftDate = "2026-11-22",
        startsAt = Instant.parse("2026-11-22T05:00:00Z"),
        endsAt = Instant.parse(endsAt),
        vehicleType = "patrol_north",
    )

    private val noon = Instant.parse("2026-11-22T10:00:00Z")

    @Test
    fun activeBarNamesTheShiftAndItsEndOnTheJerusalemClock() {
        val shift = currentShift(kind = "midday", endsAt = "2026-11-22T21:00:00Z")
        assertEquals("במשמרת צהריים · ניידת צפון", onShiftBarTitle(shift, ShiftPhase.ACTIVE))
        assertEquals("עד 23:00", onShiftBarNote(shift, ShiftPhase.ACTIVE, noon))
    }

    @Test
    fun finishingBarCountsHoursLeftToDocumentRoundedUp() {
        val shift = currentShift(endsAt = "2026-11-22T10:00:00Z")
        fun note(now: String) = onShiftBarNote(shift, ShiftPhase.FINISHING, Instant.parse(now))
        assertEquals("המשמרת הסתיימה, אפשר להשלים תיעוד", onShiftBarTitle(shift, ShiftPhase.FINISHING))
        assertEquals("עוד 46 שעות", note("2026-11-22T12:00:00Z"))
        assertEquals("עוד 46 שעות", note("2026-11-22T12:10:00Z"))
        assertEquals("עוד 48 שעות", note("2026-11-22T10:00:01Z"))
    }

    @Test
    fun timeLeftReadsAsAClockAndTheLastHourInMinutes() {
        val end = Instant.parse("2026-11-22T13:00:00Z")
        assertEquals("נותרו 5:12 שעות", shiftClockLeftLabel(end, Instant.parse("2026-11-22T07:48:00Z")))
        assertEquals("נותרו 3:00 שעות", shiftClockLeftLabel(end, noon))
        assertEquals("נותרו 59 דקות", shiftClockLeftLabel(end, Instant.parse("2026-11-22T12:01:00Z")))
        assertEquals("נותרו 0 דקות", shiftClockLeftLabel(end, Instant.parse("2026-11-22T14:00:00Z")))
    }

    @Test
    fun progressStaysBetweenTheShiftsEnds() {
        val start = Instant.parse("2026-11-22T05:00:00Z")
        val end = Instant.parse("2026-11-22T13:00:00Z")
        assertEquals(0f, shiftProgress(start, end, Instant.parse("2026-11-22T04:00:00Z")))
        assertEquals(0.5f, shiftProgress(start, end, Instant.parse("2026-11-22T09:00:00Z")))
        assertEquals(1f, shiftProgress(start, end, Instant.parse("2026-11-22T15:00:00Z")))
        assertEquals(1f, shiftProgress(end, end, end))
    }

    @Test
    fun screenOpensOnlyOnAppStartWhileActive() {
        assertTrue(shouldOpenShiftScreen(ShiftPhase.ACTIVE, alreadyOpened = false))
        assertFalse(shouldOpenShiftScreen(ShiftPhase.ACTIVE, alreadyOpened = true))
    }

    @Test
    fun screenNeverOpensOutsideActive() {
        for (phase in listOf(ShiftPhase.LEGACY, ShiftPhase.PLANNED, ShiftPhase.FINISHING, ShiftPhase.CLOSED)) {
            assertFalse(shouldOpenShiftScreen(phase, alreadyOpened = false))
        }
    }

    @Test
    fun barShowsForActiveAndFinishingOnOtherScreens() {
        assertTrue(showBar(ShiftPhase.ACTIVE, onShiftScreenOfThisShift = false))
        assertTrue(showBar(ShiftPhase.FINISHING, onShiftScreenOfThisShift = false))
    }

    @Test
    fun barHidesOnTheScreenOfThatShift() {
        assertFalse(showBar(ShiftPhase.ACTIVE, onShiftScreenOfThisShift = true))
        assertFalse(showBar(ShiftPhase.FINISHING, onShiftScreenOfThisShift = true))
    }

    @Test
    fun barHidesForPlannedClosedAndLegacy() {
        for (phase in listOf(ShiftPhase.PLANNED, ShiftPhase.CLOSED, ShiftPhase.LEGACY)) {
            assertFalse(showBar(phase, onShiftScreenOfThisShift = false))
        }
    }

    private val shiftEnd = Instant.parse("2026-11-22T13:00:00Z")

    @Test
    fun activeTimeLeftCountsTheHoursUntilTheShiftEnds() {
        val now = Instant.parse("2026-11-22T10:00:00Z")
        assertEquals("עוד 3 שעות", shiftTimeLeftLabel(ShiftPhase.ACTIVE, shiftEnd, now))
    }

    @Test
    fun activeTimeLeftRoundsUpAndSaysOneHourInTheLastHour() {
        val fiftyMinutesLeft = Instant.parse("2026-11-22T12:10:00Z")
        assertEquals("עוד שעה", shiftTimeLeftLabel(ShiftPhase.ACTIVE, shiftEnd, fiftyMinutesLeft))
        val threeHoursTenLeft = Instant.parse("2026-11-22T09:50:00Z")
        assertEquals("עוד 4 שעות", shiftTimeLeftLabel(ShiftPhase.ACTIVE, shiftEnd, threeHoursTenLeft))
    }

    @Test
    fun finishingTimeLeftCountsTheHoursToDocumentUntilFortyEightHoursAfterTheEnd() {
        val twoHoursAfterEnd = Instant.parse("2026-11-22T15:00:00Z")
        assertEquals("עוד 46 שעות", shiftTimeLeftLabel(ShiftPhase.FINISHING, shiftEnd, twoHoursAfterEnd))
    }

    @Test
    fun noTimeLeftOutsideActiveAndFinishing() {
        val now = Instant.parse("2026-11-22T10:00:00Z")
        for (phase in listOf(ShiftPhase.LEGACY, ShiftPhase.PLANNED, ShiftPhase.CLOSED)) {
            assertNull(shiftTimeLeftLabel(phase, shiftEnd, now))
        }
    }

    @Test
    fun liveStampSaysOnShiftWhileActive() {
        assertEquals(LIVE_SHIFT_ACTIVE_STAMP, liveShiftStamp(ShiftPhase.ACTIVE, ShiftStatus.IN_PROGRESS).label)
        assertEquals("במשמרת", LIVE_SHIFT_ACTIVE_STAMP)
    }

    @Test
    fun liveStampSaysPlannedBeforeTheShift() {
        assertEquals(LIVE_SHIFT_PLANNED_STAMP, liveShiftStamp(ShiftPhase.PLANNED, ShiftStatus.DRAFT).label)
        assertEquals("מתוכננת", LIVE_SHIFT_PLANNED_STAMP)
    }

    @Test
    fun liveStampAfterTheShiftIsTheOrdinaryShiftStamp() {
        for (phase in listOf(ShiftPhase.FINISHING, ShiftPhase.CLOSED)) {
            for (status in ShiftStatus.values()) {
                assertEquals(shiftStamp(status), liveShiftStamp(phase, status))
            }
        }
    }

    @Test
    fun eventsTitleCarriesTheCount() {
        assertEquals("אירועי המשמרת (0)", liveShiftEventsTitle(0))
        assertEquals("אירועי המשמרת (3)", liveShiftEventsTitle(3))
    }

    @Test
    fun eventTypeLabelMarksAShiftEventAndHandlesAMissingName() {
        assertEquals("תאונה (משמרת)", liveShiftEventTypeLabel("תאונה"))
        assertEquals("(משמרת)", liveShiftEventTypeLabel(""))
    }

    @Test
    fun liveShiftTextsAreExact() {
        assertEquals("אירוע חדש", LIVE_SHIFT_NEW_EVENT_ACTION)
        assertEquals("קילומטרים", LIVE_SHIFT_ODOMETER_ACTION)
        assertEquals("למשמרת", ON_SHIFT_BAR_ACTION)
    }

    @Test
    fun primaryTypesKeepTheirFixedOrder() {
        assertEquals(listOf("תאונה", "תקוע", "נטוש", "הפוך"), NEW_EVENT_PRIMARY_TYPES)
    }

    private val types = listOf("שריפה", "הפוך", "תקוע", "אחר", "תאונה", "נטוש")

    @Test
    fun primaryTypesComeFirstInFixedOrder() {
        val ordered = orderEventTypesForNewEvent(types) { it }
        assertEquals(listOf("תאונה", "תקוע", "נטוש", "הפוך"), ordered.primary)
    }

    @Test
    fun otherTypesKeepListOrder() {
        val ordered = orderEventTypesForNewEvent(types) { it }
        assertEquals(listOf("שריפה", "אחר"), ordered.more)
    }

    @Test
    fun aMissingPrimaryTypeIsSkipped() {
        val ordered = orderEventTypesForNewEvent(types.filter { it != "נטוש" }) { it }
        assertEquals(listOf("תאונה", "תקוע", "הפוך"), ordered.primary)
    }
}

package com.yahpz.domain

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Starting car, correcting a finished report, kilometres and העשרות. Mirrors the web tests of each. */
class ReportRulesTest {
    private val first = FillVehicleRow("12-345-67", "מאזדה")
    private val starred = FillVehicleRow("76-543-21", "טויוטה", isDefault = true)

    @Test
    fun aReportStartsWithTheSavedCarThenTheStarredThenTheOnlyOne() {
        assertEquals("1234567", fillVehicleChoices(listOf(first, starred), "12-345-67").selectedPlate)
        assertEquals("7654321", fillVehicleChoices(listOf(first, starred), null).selectedPlate)
        assertEquals("1234567", fillVehicleChoices(listOf(first), "").selectedPlate)
        assertEquals("", fillVehicleChoices(listOf(first, starred.copy(isDefault = false)), null).selectedPlate)
    }

    @Test
    fun anArchivedCarIsOfferedOnlyWhenItIsTheSavedOne() {
        val archived = starred.copy(archived = true)
        assertEquals(1, fillVehicleChoices(listOf(first, archived), null).options.size)
        assertEquals("7654321", fillVehicleChoices(listOf(first, archived), "7654321").selectedPlate)
    }

    private val finalizedAt = "2026-12-01T10:00:00.123+00:00"
    private val finalizedInstant = Instant.parse("2026-12-01T10:00:00.123Z")

    private fun editable(hours: Long, cancelled: Boolean = false) = canEditOwnFinalLog(
        ParticipationStatus.DONE, finalizedAt, cancelled, finalizedInstant.plus(Duration.ofHours(hours)),
    )

    @Test
    fun aFinishedReportIsEditableForTwelveHours() {
        assertTrue(editable(11))
        assertFalse(editable(12))
        assertFalse(editable(1, cancelled = true))
        assertFalse(canEditOwnFinalLog(ParticipationStatus.DONE, null, false, finalizedInstant))
        assertTrue(canEditOwnFinalLog(ParticipationStatus.IN_PROGRESS, null, false, finalizedInstant))
    }

    @Test
    fun aClosedEventLocksOnlyAReportThatWasNotFinished() {
        assertTrue(isFillReadOnly(ParticipationStatus.IN_PROGRESS, EventStatus.DONE, null, false, finalizedInstant))
        assertFalse(isFillReadOnly(ParticipationStatus.DONE, EventStatus.DONE, finalizedAt, false, finalizedInstant))
    }

    @Test
    fun theWriteGateLetsAFinishedReportBeCorrectedAsFinishedOnly() {
        fun gate(complete: Boolean, editable: Boolean) =
            gateResponderFillWrite(complete, ParticipationStatus.DONE, EventStatus.DONE, finishedLogEditable = editable)
        assertEquals(FillWriteGate.PROCEED, gate(complete = true, editable = true))
        assertEquals(FillWriteGate.LOCKED, gate(complete = false, editable = true))
        assertEquals(FillWriteGate.ALREADY_COMPLETE, gate(complete = true, editable = false))
    }

    @Test
    fun eventKilometres() {
        assertEquals(12.5, documentedEventKmTotal(listOf(10.0, null, 2.5))!!, 0.0)
        assertNull(documentedEventKmTotal(listOf(null)))
        assertTrue(viewerSeesDocumentedEventKm(true, false, null, null, 5.0))
        assertFalse(viewerSeesDocumentedEventKm(true, true, null, null, 5.0))
        assertFalse(viewerSeesDocumentedEventKm(false, false, ParticipationStatus.DONE, null, 5.0))
        assertTrue(viewerSeesDocumentedEventKm(false, false, ParticipationStatus.DONE, 5.0, 5.0))
        assertFalse(viewerSeesDocumentedEventKm(false, false, null, null, 5.0))
    }

    @Test
    fun ownKilometresByMonthAndQuarterNewestFirst() {
        val breakdown = buildProfileKmBreakdown(
            listOf(
                ProfileKmMonth("2025-12-01", 7.0),
                ProfileKmMonth("2026-01-01", 10.0),
                ProfileKmMonth("2026-03-01", 5.5),
                ProfileKmMonth("bad", 99.0),
            ),
        )
        assertEquals(listOf("מרץ 2026", "ינואר 2026", "דצמבר 2025"), breakdown.months.map { it.label })
        assertEquals(listOf("רבעון 1, 2026", "רבעון 4, 2025"), breakdown.quarters.map { it.label })
        assertEquals(15.5, breakdown.quarters.first().km, 0.0)
    }

    private fun enrichment(id: String, createdAt: String, name: String? = "דנה", callsign: String? = null) =
        EventEnrichment(id, name, callsign, "טקסט", emptyList(), false, createdAt)

    @Test
    fun enrichmentsReadOldestFirstWithTheirAuthor() {
        val late = enrichment("b", "2026-12-01T10:00:00+00:00")
        val early = enrichment("a", "2026-12-01T09:59:59.5+00:00")
        assertEquals(listOf("a", "b"), sortEnrichmentsOldestFirst(listOf(late, early)).map { it.id })
        assertEquals("דנה (12)", enrichmentAuthorLabel(enrichment("a", "", callsign = "12")))
        assertEquals("משתמש שנמחק", enrichmentAuthorLabel(enrichment("a", "", name = null)))
        assertEquals("העשרות (2)", enrichmentsHeading(2))
    }

    @Test
    fun anEnrichmentNeedsTextOrAnImage() {
        assertFalse(canSubmitEnrichment("  ", 0, busy = false))
        assertTrue(canSubmitEnrichment("  ", 1, busy = false))
        assertTrue(canSubmitEnrichment("טקסט", 0, busy = false))
        assertFalse(canSubmitEnrichment("טקסט", 0, busy = true))
        assertEquals("שורה\nשנייה", enrichmentBodyForSave(" שורה\r\nשנייה\n"))
        assertEquals(ENRICHMENT_IMAGES_CAP_ERROR, enrichmentSaveError("too_many_images"))
    }

    @Test
    fun rolesTheAppDoesNotKnowAreNeverRemoved() {
        val diff = syncUserRolesDiff(current = listOf("admin", "future_role"), next = listOf("responder"))
        assertEquals(listOf("admin"), diff.toRemove)
        val kept = syncUserRolesDiff(
            current = listOf("shift_manager", "shift_lead", "responder"),
            next = listOf("shift_manager", "shift_lead", "responder"),
        )
        assertTrue(kept.toAdd.isEmpty() && kept.toRemove.isEmpty())
    }

    @Test
    fun aSyncedVolunteerStatusSurvivesAnUnrelatedEdit() {
        assertEquals(VolunteerStatus.TEMPORARILY_INACTIVE, VolunteerStatus.fromRaw("temporarily_inactive"))
        assertNull(volunteerStatusToWrite("temporarily_inactive", VolunteerStatus.TEMPORARILY_INACTIVE))
        assertEquals("shifts_only", volunteerStatusToWrite("temporarily_inactive", VolunteerStatus.SHIFTS_ONLY))
        assertFalse(VolunteerStatus.TEMPORARILY_INACTIVE in volunteerStatusOptionsFor(VolunteerStatus.ACTIVE_VOLUNTEER))
        assertTrue(VolunteerStatus.TEMPORARILY_INACTIVE in volunteerStatusOptionsFor(VolunteerStatus.TEMPORARILY_INACTIVE))
    }
}

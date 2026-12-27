package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OdometerUnitTest {
    @Test
    fun `miles become the whole kilometres the server stores`() {
        val expected = mapOf(0.0 to 0.0, 30.0 to 48.0, 50.0 to 81.0, 55.0 to 89.0, 100.0 to 161.0)
        assertEquals(expected, expected.mapValues { (miles, _) -> odometerDistanceKm(miles, OdometerUnit.MILES) })
    }

    @Test
    fun `half a kilometre always rounds up`() {
        // 1.61 as a decimal fraction falls just under the half for some of these.
        (0..1_000).map { 50.0 + 100 * it }.forEach { miles ->
            assertEquals("$miles", (miles * 161 + 50) / 100, odometerDistanceKm(miles, OdometerUnit.MILES), 0.0)
        }
    }

    @Test
    fun `kilometres are left as read`() {
        assertEquals(12.4, odometerDistanceKm(12.4, OdometerUnit.KM), 0.0)
        assertEquals("6 ק״מ", odometerTripLabel("48204", "48210", OdometerUnit.KM))
        assertEquals("מד אוץ סיום", odometerFieldLabel("מד אוץ סיום", OdometerUnit.KM))
    }

    @Test
    fun `someone typing miles sees both`() {
        assertEquals("48 ק״מ (30 מייל)", odometerTripLabel("1000", "1030", OdometerUnit.MILES))
        assertNull(odometerTripLabel("1030", "1000", OdometerUnit.MILES))
        assertEquals("מד אוץ סיום (מייל)", odometerFieldLabel("מד אוץ סיום", OdometerUnit.MILES))
    }

    @Test
    fun `an unknown unit is kilometres`() {
        assertEquals(OdometerUnit.MILES, OdometerUnit.of("mi"))
        assertEquals(listOf(OdometerUnit.KM, OdometerUnit.KM), listOf(OdometerUnit.of(null), OdometerUnit.of("furlong")))
    }

    @Test
    fun `a finished report keeps its unit after the car's unit changes`() {
        fun unit(status: ParticipationStatus, chosen: String) =
            reportOdometerUnit(status, "12-345-67", OdometerUnit.MILES, chosen, OdometerUnit.KM)
        assertEquals(OdometerUnit.MILES, unit(ParticipationStatus.DONE, "1234567"))
        assertEquals(OdometerUnit.KM, unit(ParticipationStatus.DONE, "7654321"))
        assertEquals(OdometerUnit.KM, unit(ParticipationStatus.IN_PROGRESS, "1234567"))
    }

    @Test
    fun `a shift with both readings keeps its unit`() {
        assertEquals(OdometerUnit.KM, shiftOdometerUnit(true, OdometerUnit.KM, OdometerUnit.MILES))
        assertEquals(OdometerUnit.MILES, shiftOdometerUnit(false, OdometerUnit.KM, OdometerUnit.MILES))
        assertEquals("the car was deleted", OdometerUnit.MILES, shiftOdometerUnit(false, OdometerUnit.MILES, null))
    }

    @Test
    fun `the gap report compares and replaces in kilometres`() {
        fun replacement(leadKm: Double) = resolveLeadKmReplacement(leadKm, 1_000.0, 1_030.0, OdometerUnit.MILES)
        assertEquals(LeadKmReplacement.AlreadyAligned, replacement(48.0))
        assertEquals(LeadKmReplacement.Replace(48.0), replacement(30.0))
        val report = KmDiscrepancyResponderInput("a", ParticipationStatus.DONE, 48.0, 1_000.0, 1_030.0, OdometerUnit.MILES)
        assertTrue(buildKmDiscrepancyRows(listOf(KmDiscrepancyEventInput("e", "2026-12-27", responders = listOf(report)))).isEmpty())
    }
}

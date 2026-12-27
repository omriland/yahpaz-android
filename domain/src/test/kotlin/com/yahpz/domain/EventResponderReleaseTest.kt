package com.yahpz.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventResponderReleaseTest {
    @Test
    fun holdsManualEventUntilTypeCallsignRoadAndPoliceId() {
        assertFalse(eventReleasedToResponders("manual", null, "411", hasRoad = true, hasEventType = true))
        assertFalse(eventReleasedToResponders("manual", "   ", "411", hasRoad = true, hasEventType = true))
        assertFalse(eventReleasedToResponders(null, "", "411", hasRoad = true, hasEventType = true))
        assertFalse(eventReleasedToResponders("manual", "12345", null, hasRoad = true, hasEventType = true))
        assertFalse(eventReleasedToResponders("manual", "12345", "411", hasRoad = false, hasEventType = true))
        assertFalse(eventReleasedToResponders("manual", "12345", "   ", hasRoad = true, hasEventType = true, patrolCallsignLegacy = "אביב"))
        assertTrue(
            eventReleasedToResponders(
                "manual",
                "12345",
                patrolCallsignNumber = null,
                hasRoad = true,
                hasEventType = true,
                patrolCallsignLegacy = "ניידת 1",
            ),
        )
        assertTrue(eventReleasedToResponders("manual", "12345", "411", hasRoad = true, hasEventType = true))
    }

    @Test
    fun holdsManualEventWithoutType() {
        assertFalse(eventReleasedToResponders("manual", "12345", "411", hasRoad = true, hasEventType = false))
    }

    @Test
    fun neverHoldsShiftBorn() {
        assertTrue(eventReleasedToResponders("shift", null, null, false))
        assertTrue(eventReleasedToResponders("shift", "", hasRoad = false))
    }
}

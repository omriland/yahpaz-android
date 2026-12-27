package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CockpitTest {
    private val now = Instant.parse("2026-08-16T12:00:00.000Z")

    @Test
    fun windowKeepsTheLastFiveHours() {
        assertTrue(isInCockpitWindow("2026-08-16T07:00:00.000Z", now))
        assertFalse(isInCockpitWindow("2026-08-16T06:59:59.000Z", now))
        assertFalse(isInCockpitWindow(null, now))
    }

    @Test
    fun anEventJustSavedByAFasterClockIsInTheWindow() {
        assertTrue(isInCockpitWindow("2026-08-16T12:01:00.000Z", now))
        assertFalse(isInCockpitWindow("2026-08-16T12:03:00.000Z", now))
    }

    @Test
    fun ageReadsLikeTheWebCockpit() {
        fun age(createdAt: String) = formatCockpitAge("2026-08-16T$createdAt.000Z", now)
        assertEquals("עכשיו", age("11:59:30"))
        assertEquals("לפני דקה", age("11:59:00"))
        assertEquals("לפני 15 דק׳", age("11:45:00"))
        assertEquals("לפני שעה", age("11:00:00"))
        assertEquals("לפני שעה", age("10:59:30"))
        assertEquals("לפני 2 שע׳", age("10:00:00"))
        assertEquals("לפני 1 שע׳ 20 דק׳", age("10:40:00"))
    }

    @Test
    fun geocodeQueryPutsRoadNumberFirst() {
        assertEquals("כביש 20 מחלף השלום", eventGeocodeQuery("כביש 20", "מחלף השלום"))
        assertEquals("כביש 101 דיזנגוף", eventGeocodeQuery("עירוני (101)", "דיזנגוף"))
        assertEquals("כביש החוף נתניה", eventGeocodeQuery("כביש החוף", "נתניה"))
        assertEquals("הרצל 1 תל אביב", eventGeocodeQuery(null, "הרצל 1 תל אביב"))
        assertEquals("כביש 4", eventGeocodeQuery("כביש 4", null))
        assertNull(eventGeocodeQuery(null, null))
    }
}

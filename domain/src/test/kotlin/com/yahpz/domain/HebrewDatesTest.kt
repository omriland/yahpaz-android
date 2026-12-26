package com.yahpz.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HebrewDatesTest {
    @Test
    fun namesTheDayAndTheMonth() {
        assertEquals("שבת, 26 בדצמבר", hebrewLongDate(LocalDate.of(2026, 12, 26)))
        assertEquals("יום ראשון, 3 בינואר", hebrewLongDate(LocalDate.of(2027, 1, 3)))
        assertEquals("יום שני, 4 בינואר", hebrewLongDate(LocalDate.of(2027, 1, 4)))
    }
}

package com.yahpz.responder

import org.junit.Assert.assertEquals
import org.junit.Test

class RoadSignTest {
    private fun colorOf(road: String) = roadSignColor((roadSignMark(road) as RoadSignMark.Number).text)

    /** The four roads the Ministry of Transport's sign table shows. */
    @Test
    fun theColourGoesByTheNumberOfDigits() {
        assertEquals(RoadSignColor.BLUE, colorOf("כביש 1"))
        assertEquals(RoadSignColor.RED, colorOf("75"))
        assertEquals(RoadSignColor.GREEN, colorOf("כביש 553"))
        assertEquals(RoadSignColor.BLACK, colorOf("כביש 7155"))
    }

    @Test
    fun aRoadWithoutANumberIsNotDrawnAsANumber() {
        assertEquals(RoadSignMark.Named, roadSignMark("נתיבי איילון"))
        assertEquals(RoadSignMark.Missing, roadSignMark(" "))
    }
}

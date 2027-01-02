package com.yahpz.responder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.yahpz.domain.CurrentShift
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShiftBarRefreshTest {
    @get:Rule val compose = createComposeRule()

    private val start = Instant.parse("2026-11-22T05:00:00Z")
    private val end = Instant.parse("2026-11-22T13:00:00Z")
    private val during = end.minusSeconds(60)
    private val after = end.plusSeconds(60)
    private val shift = CurrentShift("shift-1", "morning", "2026-11-22", start, end, "patrol_north")
    private val reading = UnitEventsFixtures.leadState().copy(currentShift = shift, liveShiftScreenId = shift.id)

    @Test
    fun aDocumentedShiftLeavesTheBarButStaysOpenForReading() {
        val documented = reading.withCurrentShift(null, after)
        assertNull(onShiftNotice(documented.currentShift, after, onShiftScreen = false, onOpen = {}))
        assertEquals(shift.id, documented.liveShiftScreenId)
    }

    @Test
    fun aShiftTakenAwayDuringItsHoursCloses() {
        assertNull(reading.withCurrentShift(null, during).liveShiftScreenId)
    }

    @Test
    fun anotherShiftOnTheScreenIsLeftAlone() {
        assertEquals("other", reading.copy(liveShiftScreenId = "other").withCurrentShift(null, during).liveShiftScreenId)
    }

    @Test
    fun theServerIsAskedOnceWhenTheHoursEnd() {
        var now by mutableStateOf(during)
        var asked = 0
        compose.setContent { OnShiftEnded(shift, now, onEnded = { asked++ }) }
        compose.runOnIdle { assertEquals(0, asked) }
        now = after
        compose.runOnIdle { assertEquals(1, asked) }
        now = after.plusSeconds(60)
        compose.runOnIdle { assertEquals(1, asked) }
    }
}

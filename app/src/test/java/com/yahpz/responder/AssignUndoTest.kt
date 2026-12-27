package com.yahpz.responder

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.EVENT_ASSIGN_REMOVE
import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventResponderDraft
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "he-w411dp-h914dp-420dpi")
class AssignUndoTest {
    @get:Rule
    val compose = createComposeRule()

    private val roster = listOf("א", "ב", "ג", "ד").map { AssignableProfile(it, "מתנדב $it", "10$it", hasVehicle = true, volunteerStatus = "active_volunteer") }
    private val first = EventResponderDraft(responderId = "ג", hasVehicle = true)
    private val second = EventResponderDraft(responderId = "ב", totalKm = "34", hasVehicle = true)
    private val start = EventDraft(eventDate = "2026-12-27").copy(responders = listOf(second, first))
    private var draft by mutableStateOf(start)

    private fun show() = compose.setContent {
        YahpazTheme(night = false) {
            Column {
                AssignPanel("אירוע", draft, setOf("ב", "ג"), AppUiState(assignableProfiles = roster), { emptySet() }, false, null, { draft = it }, {})
            }
        }
    }

    @Test
    fun thoseAlreadyChosenComeFirstAndStayAfterARemoval() {
        val chosen = setOf("ב", "ג")
        assertEquals(listOf("ב", "ג"), assignCandidates(start, roster, emptySet(), "", chosen).chosen.map { it.id })
        val after = start.copy(responders = listOf(second))
        assertEquals(listOf("ב", "ג"), assignCandidates(after, roster, emptySet(), "", chosen).chosen.map { it.id })
        assertEquals(listOf("א", "ד"), assignCandidates(after, roster, emptySet(), "", chosen).others.map { it.id })
    }

    @Test
    fun takingBackARemovalRestoresWhatWasWrittenAndThePlace() {
        show()
        compose.onNodeWithText(CHOSEN_TITLE).assertIsDisplayed()
        compose.onAllNodesWithText("הסרה").onFirst().performClick()
        // Kilometres were written for them, so the removal asks first.
        assertEquals(start, draft)
        compose.onNode(hasText(EVENT_ASSIGN_REMOVE) and hasClickAction()).performClick()
        assertEquals(listOf(first), draft.responders)
        compose.onNodeWithText(UNDO_LABEL).performClick()
        assertEquals(start, draft)
        compose.onNodeWithText(UNDO_LABEL).assertDoesNotExist()
    }

    @Test
    fun theOfferEndsByItself() {
        show()
        compose.onAllNodesWithText("הסרה")[1].performClick()
        compose.onNodeWithText(UNDO_LABEL).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(7_000)
        compose.onNodeWithText(UNDO_LABEL).assertDoesNotExist()
        assertEquals(listOf(second), draft.responders)
    }

    @Test
    fun someoneAddedAgainIsNotRestoredTwice() {
        val removed = checkNotNull(start.responders.removalOf("ב"))
        assertEquals(start.responders, start.responders.withRestored(removed))
    }
}

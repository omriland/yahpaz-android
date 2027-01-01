package com.yahpz.responder

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.yahpz.domain.BUS_LANE_LOCATION_LABEL
import com.yahpz.domain.EVENT_AUTOSAVE_DONE
import com.yahpz.domain.EVENT_AUTOSAVE_KEPT
import com.yahpz.domain.EVENT_DRAFT_SAVE_FAILED
import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventResponderDraft
import com.yahpz.domain.LeadGap
import com.yahpz.domain.LeadGapField
import com.yahpz.domain.POLICE_EVENT_ID_DUPLICATE_ERROR
import com.yahpz.domain.returnDateToInput
import com.yahpz.domain.israelToday
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What a shift lead types in the drawer must never be lost: not without a press on שמירה, and not without a connection. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "he-w411dp-h914dp")
class LeadAutosaveTest {
    @get:Rule
    val compose = createComposeRule()

    private val stored = EventDraft(
        eventDate = returnDateToInput(israelToday()),
        startTime = "09:12",
        responders = listOf(EventResponderDraft("yael", assignmentId = "a1")),
    )
    private val sent = mutableListOf<EventDraft>()
    private var kept: Pair<EventDraft, EventDraft>? = null
    private var left: LeadEventDraft? = null
    private var isShown by mutableStateOf(true)
    private var answer: (EventDraft) -> EventSave = { EventSave(it) }

    @Before
    fun debugOnly() = assumeTrue("the test activity exists only in debug", BuildConfig.DEBUG)

    private fun open(field: LeadGapField, opened: LeadEventDraft = LeadEventDraft(stored, stored)) =
        open(LeadFillRequest("e1", listOf(LeadGap(field))), opened)

    private fun open(request: LeadFillRequest, opened: LeadEventDraft = LeadEventDraft(stored, stored)) {
        val actions = LeadFillActions(
            load = { opened },
            save = { _, _, next -> sent += next; answer(next) },
            loadLists = {},
            unavailableIds = { emptySet() },
            showToast = { _, _ -> },
            keep = { _, base, typed -> kept = base to typed },
            leave = { _, now -> left = now },
        )
        compose.setContent {
            YahpazTheme { if (isShown) LeadFillSheet(request, GalleryFixtures.lead(), actions) {} }
        }
        compose.waitForIdle()
    }

    private fun type(text: String) = compose.onNode(hasSetTextAction()).performTextInput(text)
    private fun pass(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test
    fun aDetailIsSavedByItselfAMomentAfterItWasTyped() {
        open(LeadGapField.POLICE_EVENT_ID)
        type("4417")
        assertEquals("on the phone at once", "4417", kept?.second?.policeEventId)
        pass(1_000)
        assertEquals(listOf("4417"), sent.map { it.policeEventId })
        compose.onNodeWithText(EVENT_AUTOSAVE_DONE).assertExists()
        assertEquals("nothing is left to send", kept?.first, kept?.second)
        pass(60_000)
        assertEquals("saved once", 1, sent.size)
    }

    @Test
    fun typingWhereTheBusLaneIsMarksItAndSavesBoth() {
        open(LeadFillRequest("e1", volunteerId = "yael"))
        compose.onNode(hasText("נת״צ") and isToggleable()).assertIsOff()
        compose.onNode(hasSetTextAction() and hasContentDescription(BUS_LANE_LOCATION_LABEL)).performScrollTo().performTextInput("נתיב ימני")
        compose.onNode(hasText("נת״צ") and isToggleable()).assertIsOn()
        pass(1_000)
        assertEquals(listOf(true to "נתיב ימני"), sent.map { it.busLane to it.busLaneLocation })
    }

    @Test
    fun closingTheDrawerRightAfterTypingHandsOverWhatWasTyped() {
        compose.mainClock.autoAdvance = false
        open(LeadGapField.POLICE_EVENT_ID)
        compose.mainClock.advanceTimeBy(500)
        type("4417")
        compose.mainClock.advanceTimeByFrame()
        isShown = false
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertEquals("4417", left?.typed?.policeEventId)
        assertEquals("", left?.draft?.policeEventId)
    }

    @Test
    fun withoutAConnectionTheDetailWaitsAndIsSentAgain() {
        answer = { EventSave(null, EVENT_DRAFT_SAVE_FAILED) }
        open(LeadGapField.POLICE_EVENT_ID)
        type("4417")
        pass(1_000)
        compose.onNodeWithText(EVENT_AUTOSAVE_KEPT).assertExists()
        assertEquals("4417", kept?.second?.policeEventId)
        answer = { EventSave(it) }
        pass(31_000)
        assertEquals("4417", sent.last().policeEventId)
        compose.onNodeWithText(EVENT_AUTOSAVE_DONE).assertExists()
    }

    @Test
    fun aNumberOfAnotherEventIsRefusedNextToItsField() {
        answer = { EventSave(it.copy(policeEventId = ""), POLICE_EVENT_ID_DUPLICATE_ERROR) }
        open(LeadGapField.POLICE_EVENT_ID)
        type("4417")
        pass(60_000)
        assertEquals("not sent again and again", 1, sent.size)
        assertEquals(1, compose.onAllNodesWithText(POLICE_EVENT_ID_DUPLICATE_ERROR).fetchSemanticsNodes().size)
    }

    @Test
    fun whatWasKeptOnThePhoneIsShownAndSentWhenTheDrawerOpensAgain() {
        open(LeadGapField.POLICE_EVENT_ID, LeadEventDraft(stored, stored, typed = stored.copy(policeEventId = "4417")))
        compose.onNodeWithText("4417").assertExists()
        pass(1_000)
        assertEquals(listOf("4417"), sent.map { it.policeEventId })
    }

    @Test
    fun thePhoneKeepsAnEditPerPersonAndEvent() {
        EventDraftStore.init(RuntimeEnvironment.getApplication() as Context)
        val typed = stored.copy(policeEventId = "4417", busLane = true, busLaneLocation = "נתיב ימני", responders = stored.responders.map { it.copy(totalKm = "14") })
        EventDraftStore.keepEdit("me", "e1", KeptEventEdit(stored, typed))
        assertEquals(KeptEventEdit(stored, typed), EventDraftStore.keptEdit("me", "e1"))
        assertEquals(listOf("e1"), EventDraftStore.keptEditIds("me"))
        assertNull(EventDraftStore.keptEdit("someone-else", "e1"))
        EventDraftStore.clearEdit("me", "e1")
        assertNull(EventDraftStore.keptEdit("me", "e1"))
        val dayOld = System.currentTimeMillis() - 25 * 60 * 60 * 1000L
        EventDraftStore.keepEdit("me", "e2", KeptEventEdit(stored, typed), now = dayOld)
        assertEquals(emptyList<String>(), EventDraftStore.keptEditIds("me"))
    }
}

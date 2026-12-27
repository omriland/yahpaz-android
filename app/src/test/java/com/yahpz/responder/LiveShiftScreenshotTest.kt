package com.yahpz.responder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yahpz.domain.CurrentShift
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EventStatus
import com.yahpz.domain.LIVE_SHIFT_ACTIVE_STAMP
import com.yahpz.domain.LIVE_SHIFT_NEW_EVENT_ACTION
import com.yahpz.domain.LookupOption
import com.yahpz.domain.NEW_EVENT_HINT
import com.yahpz.domain.NEW_EVENT_MORE_TYPES_TITLE
import com.yahpz.domain.NEW_EVENT_PRIMARY_TYPES
import com.yahpz.domain.NEW_EVENT_SHEET_CLOSE
import com.yahpz.domain.NEW_EVENT_SHEET_TITLE
import com.yahpz.domain.SHIFT_EVENT_CANCEL_ACTION
import com.yahpz.domain.SHIFT_EVENT_CANCEL_BLOCKED
import com.yahpz.domain.SHIFT_EVENT_CANCEL_BODY
import com.yahpz.domain.SHIFT_EVENT_DELETE_ACTION
import com.yahpz.domain.SHIFT_EVENT_DELETE_BODY
import com.yahpz.domain.SHIFT_EVENT_DELETE_CANCEL
import com.yahpz.domain.SHIFT_EVENT_DELETE_TITLE
import com.yahpz.domain.SHIFT_EVENT_MENU_LABEL
import com.yahpz.domain.ShiftBornEventSnapshot
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.ShiftStatus
import com.yahpz.domain.liveShiftStamp
import com.yahpz.domain.onShiftBarNote
import com.yahpz.domain.onShiftBarTitle
import com.yahpz.domain.shiftBornFillStamp
import com.yahpz.domain.shiftClockLeftLabel
import com.yahpz.domain.shiftTimeLeftLabel
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the live shift screen, the new-event sheet and the on-shift bar from fixtures, no backend.
 * Pixel 8 size, Hebrew, RTL. PNGs land in app/build/outputs/roborazzi/.
 *
 * Run: ./gradlew :app:testDebugUnitTest --tests '*LiveShiftScreenshotTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w411dp-h914dp-420dpi")
class LiveShiftScreenshotTest {
    @get:Rule(order = 0)
    val debugOnly = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    init {
        System.setProperty("roborazzi.test.record", "true")
    }

    @Test
    fun screenActive() {
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE))
        assertHeaderShown(ShiftPhase.ACTIVE)
        compose.onNodeWithText(LIVE_SHIFT_NEW_EVENT_ACTION).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$OUT/live-shift-active.png")
    }

    @Test
    fun screenFinishing() {
        renderScreen(LiveShiftFixtures.state(ShiftPhase.FINISHING))
        assertHeaderShown(ShiftPhase.FINISHING)
        compose.onNodeWithText(LIVE_SHIFT_NEW_EVENT_ACTION).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$OUT/live-shift-finishing.png")
    }

    @Test
    fun screenReadOnlyHidesNewEventButton() {
        renderScreen(LiveShiftFixtures.state(ShiftPhase.CLOSED))
        assertHeaderShown(ShiftPhase.CLOSED)
        compose.onNodeWithText("אירועי המשמרת").assertIsDisplayed()
        compose.onNodeWithText(LIVE_SHIFT_NEW_EVENT_ACTION).assertDoesNotExist()
        compose.onNodeWithText(EVENT_DELETE_ACTION).assertDoesNotExist()
        compose.onRoot().captureRoboImage("$OUT/live-shift-read-only.png")
    }

    @Test
    fun screenListsEventsWithCount() {
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE))
        compose.onNodeWithText("אירועי המשמרת").assertIsDisplayed()
        compose.onNodeWithText("תאונה").assertIsDisplayed()
        compose.onNodeWithText("גרירה").assertIsDisplayed()
        compose.onNodeWithText("מחלף שורק", substring = true).assertIsDisplayed()
    }

    @Test
    fun screenOpensTappedEvent() {
        val opened = mutableListOf<String>()
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions(onOpenEvent = { opened += it }))
        compose.onNodeWithText("תאונה").performClick()
        assertEquals(listOf("ev-empty"), opened)
    }

    @Test
    fun screenOffersDeleteOnEmptyEventOnly() {
        val deleted = mutableListOf<String>()
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions(onDelete = { deleted += it }))
        openEventMenu(1)
        compose.onNodeWithText(SHIFT_EVENT_DELETE_ACTION).assertDoesNotExist()
        compose.onNodeWithText(SHIFT_EVENT_CANCEL_BLOCKED).assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        askToDelete()
        confirmDelete()
        assertEquals(listOf("ev-empty"), deleted)
    }

    @Test
    fun screenOffersManagerDeleteOnEmptyEventOnlyOnClosedShift() {
        val deleted = mutableListOf<String>()
        renderScreen(
            LiveShiftFixtures.state(ShiftPhase.CLOSED, canManage = true),
            LiveShiftFixtures.actions(onDelete = { deleted += it }),
        )
        assertEquals(1, compose.onAllNodesWithContentDescription(SHIFT_EVENT_MENU_LABEL).fetchSemanticsNodes().size)
        askToDelete()
        confirmDelete()
        assertEquals(listOf("ev-empty"), deleted)
    }

    @Test
    fun screenOffersNoDeleteOnClosedShift() {
        renderScreen(LiveShiftFixtures.state(ShiftPhase.CLOSED))
        compose.onNodeWithText(EVENT_DELETE_ACTION).assertDoesNotExist()
    }

    @Test
    fun screenAsksBeforeDeleting() {
        val deleted = mutableListOf<String>()
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions(onDelete = { deleted += it }))
        askToDelete()
        compose.onNodeWithText(SHIFT_EVENT_DELETE_TITLE).assertIsDisplayed()
        compose.onNodeWithText(SHIFT_EVENT_DELETE_BODY).assertIsDisplayed()
        assertEquals(emptyList<String>(), deleted)
        compose.onRoot().captureRoboImage("$OUT/live-shift-delete-confirm.png")
        confirmDelete()
        assertEquals(listOf("ev-empty"), deleted)
    }

    @Test
    fun screenCancelledDeleteDeletesNothing() {
        val deleted = mutableListOf<String>()
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions(onDelete = { deleted += it }))
        askToDelete()
        compose.onNodeWithText(SHIFT_EVENT_DELETE_CANCEL).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(SHIFT_EVENT_DELETE_TITLE).assertDoesNotExist()
        assertEquals(emptyList<String>(), deleted)
    }

    @Test
    fun screenAsksBeforeCancelling() {
        val cancelled = mutableListOf<String>()
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions(onCancel = { cancelled += it }))
        openEventMenu(0)
        captureScreenRoboImage("$OUT/live-shift-event-menu.png")
        compose.onNodeWithText(SHIFT_EVENT_CANCEL_ACTION).performClick()
        compose.onNodeWithText(SHIFT_EVENT_CANCEL_BODY).assertIsDisplayed()
        assertEquals(emptyList<String>(), cancelled)
        compose.onNode(hasText(SHIFT_EVENT_CANCEL_ACTION) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals(listOf("ev-empty"), cancelled)
    }

    @Test
    fun screenOpensOdometerSheetButton() {
        var odometerOpened = false
        renderScreen(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions(onOpenOdometer = { odometerOpened = true }))
        compose.onNodeWithText("הזנה").performClick()
        assertEquals(true, odometerOpened)
    }

    @Test
    fun sheet() {
        renderSheet()
        compose.onNodeWithText(NEW_EVENT_SHEET_TITLE).assertIsDisplayed()
        compose.onNodeWithText(NEW_EVENT_SHEET_CLOSE).assertIsDisplayed()
        compose.onNodeWithText(NEW_EVENT_MORE_TYPES_TITLE).assertIsDisplayed()
        compose.onNodeWithText(NEW_EVENT_HINT).assertIsDisplayed()
        compose.onNodeWithText("תאונה").assertIsDisplayed()
        compose.onNodeWithText("גרירה").assertIsDisplayed()
        val moreTitleTop = compose.onNodeWithText(NEW_EVENT_MORE_TYPES_TITLE).getBoundsInRoot().top
        for (primaryType in NEW_EVENT_PRIMARY_TYPES) {
            val primaryBottom = compose.onNodeWithText(primaryType).getBoundsInRoot().bottom
            assertTrue("'$primaryType' sits above the more-types title", primaryBottom <= moreTitleTop)
        }
        val moreTitleBottom = compose.onNodeWithText(NEW_EVENT_MORE_TYPES_TITLE).getBoundsInRoot().bottom
        val moreTypes = LiveShiftFixtures.eventTypes.map { it.name }.filterNot { it in NEW_EVENT_PRIMARY_TYPES }
        assertTrue("the fixture has more-types to check", moreTypes.isNotEmpty())
        for (moreType in moreTypes) {
            compose.onNodeWithText(moreType).assertIsDisplayed()
            val moreTypeTop = compose.onNodeWithText(moreType).getBoundsInRoot().top
            assertTrue("'$moreType' sits below the more-types title", moreTypeTop >= moreTitleBottom)
        }
        captureScreenRoboImage("$OUT/new-event-sheet.png")
    }

    @Test
    fun sheetPickCallsBackWithTappedType() {
        val picked = mutableListOf<String>()
        renderSheet(onPick = { picked += it.id })
        compose.onNodeWithText("תקוע").performClick()
        assertEquals(listOf("t-stuck"), picked)
    }

    @Test
    fun sheetShowsServerError() {
        renderSheet(error = "המשמרת אינה פתוחה לתיעוד")
        compose.onNodeWithText("המשמרת אינה פתוחה לתיעוד").assertIsDisplayed()
        captureScreenRoboImage("$OUT/new-event-sheet-error.png")
    }

    @Test
    fun barActive() {
        renderBar(ShiftPhase.ACTIVE)
        assertBarSays(ShiftPhase.ACTIVE)
        compose.onRoot().captureRoboImage("$OUT/on-shift-bar-active.png")
    }

    @Test
    fun barFinishing() {
        renderBar(ShiftPhase.FINISHING)
        assertBarSays(ShiftPhase.FINISHING)
        compose.onRoot().captureRoboImage("$OUT/on-shift-bar-finishing.png")
    }

    @Test
    fun barActionOpensShift() {
        var opened = false
        renderBar(ShiftPhase.ACTIVE, onOpen = { opened = true })
        compose.onNode(hasClickAction()).performClick()
        assertEquals(true, opened)
    }

    /** A running shift shows its clock; any other shows its name, its stamp and the time left to finish. */
    private fun assertHeaderShown(phase: ShiftPhase) {
        val shift = LiveShiftFixtures.shiftFor(phase)
        val now = LiveShiftFixtures.nowFor(phase)
        val endsAt = Instant.parse(LiveShiftFixtures.ENDS_AT)
        if (phase == ShiftPhase.ACTIVE) {
            compose.onNodeWithText(LIVE_SHIFT_ACTIVE_STAMP).assertIsDisplayed()
            compose.onNodeWithText(shiftClockLeftLabel(endsAt, now)).assertIsDisplayed()
            return
        }
        // The stamp can share its words with an event's stamp, so match the first.
        compose.onAllNodesWithText(liveShiftStamp(phase, shift.logStatus(now)).label)[0].assertIsDisplayed()
        val timeLeft = shiftTimeLeftLabel(phase, endsAt, now) ?: return assertNoStaleTimeLeft(phase)
        compose.onNodeWithText(timeLeft, substring = true).assertIsDisplayed()
    }

    /** A closed shift shows no time left: no label a phase-blind screen could build at that instant. */
    private fun assertNoStaleTimeLeft(phase: ShiftPhase) {
        if (phase != ShiftPhase.CLOSED) return
        val endsAt = Instant.parse(LiveShiftFixtures.ENDS_AT)
        val closedNow = LiveShiftFixtures.nowFor(ShiftPhase.CLOSED)
        val wrongLabels = listOfNotNull(
            shiftTimeLeftLabel(ShiftPhase.ACTIVE, endsAt, closedNow),
            shiftTimeLeftLabel(ShiftPhase.FINISHING, endsAt, closedNow),
        )
        for (label in wrongLabels) compose.onNodeWithText(label).assertDoesNotExist()
        if (wrongLabels.isEmpty()) {
            compose.onNodeWithText("עוד ", substring = true).assertDoesNotExist()
        }
    }

    private fun assertBarSays(phase: ShiftPhase) {
        val shift = LiveShiftFixtures.currentShift
        compose.onNodeWithText(onShiftBarTitle(shift, phase)).assertIsDisplayed()
        compose.onNodeWithText(onShiftBarNote(shift, phase, LiveShiftFixtures.nowFor(phase))).assertIsDisplayed()
    }

    private fun openEventMenu(index: Int) {
        compose.onAllNodesWithContentDescription(SHIFT_EVENT_MENU_LABEL)[index].performClick()
        compose.waitForIdle()
    }

    private fun askToDelete() {
        openEventMenu(0)
        compose.onNodeWithText(SHIFT_EVENT_DELETE_ACTION).performClick()
        compose.waitForIdle()
    }

    private fun confirmDelete() {
        compose.onNode(hasText(EVENT_DELETE_ACTION) and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
    }

    private fun renderScreen(state: LiveShiftState, actions: LiveShiftActions = LiveShiftFixtures.actions()) {
        compose.setContent { YahpazTheme { Box(Modifier.fillMaxSize()) { LiveShiftContent(state, actions) } } }
        compose.waitForIdle()
    }

    private fun renderSheet(error: String? = null, onPick: (LookupOption) -> Unit = {}) {
        compose.setContent {
            YahpazTheme {
                NewShiftEventSheet(types = LiveShiftFixtures.eventTypes, errorMessage = error, onPick = onPick, onDismiss = {})
            }
        }
        compose.waitForIdle()
    }

    private fun renderBar(phase: ShiftPhase, onOpen: () -> Unit = {}) {
        compose.setContent {
            YahpazTheme {
                val notice = onShiftNotice(LiveShiftFixtures.currentShift, LiveShiftFixtures.nowFor(phase), onShiftScreen = false, onOpen)
                Column { OnShiftBar(checkNotNull(notice)) }
            }
        }
        compose.waitForIdle()
    }

    companion object {
        const val OUT = "build/outputs/roborazzi"
    }
}

object LiveShiftFixtures {
    const val STARTS_AT = "2026-11-16T05:00:00Z"
    const val ENDS_AT = "2026-11-16T13:00:00Z"
    val NOW: Instant = Instant.parse("2026-11-16T08:00:00Z")
    val NOW_AFTER_END: Instant = Instant.parse("2026-11-16T15:00:00Z")
    val NOW_AFTER_CLOSE: Instant = Instant.parse("2026-12-17T13:00:00Z")

    /** A finishing shift is past its end, a closed one is past its 30 days, every other phase is mid-shift. */
    fun nowFor(phase: ShiftPhase): Instant = when (phase) {
        ShiftPhase.FINISHING -> NOW_AFTER_END
        ShiftPhase.CLOSED -> NOW_AFTER_CLOSE
        else -> NOW
    }

    fun shiftFor(phase: ShiftPhase): ShiftListItem =
        if (phase == ShiftPhase.CLOSED) shift.copy(status = ShiftStatus.CLOSED) else shift

    val eventTypes = listOf(
        LookupOption(id = "t-accident", name = "תאונה"),
        LookupOption(id = "t-stuck", name = "תקוע"),
        LookupOption(id = "t-abandoned", name = "נטוש"),
        LookupOption(id = "t-flipped", name = "הפוך"),
        LookupOption(id = "t-tow", name = "גרירה"),
        LookupOption(id = "t-hazard", name = "פינוי מפגע"),
        LookupOption(id = "t-assist", name = "סיוע לנהג"),
    )

    val shift = ShiftListItem(
        id = "shift-1",
        shiftDate = "2026-11-16",
        shiftKind = "morning",
        vehicleType = "patrol_north",
        status = ShiftStatus.IN_PROGRESS,
        startsAt = STARTS_AT,
        endsAt = ENDS_AT,
    )

    /** One empty event the viewer may delete, and one filled and done. */
    private val events = listOf(
        LiveShiftEvent(
            id = "ev-empty",
            typeName = "תאונה",
            location = null,
            openedAt = Instant.parse("2026-11-16T07:30:00Z"),
            empty = true,
            done = false,
            stamp = shiftBornFillStamp(ShiftBornEventSnapshot(EventStatus.IN_PROGRESS)),
        ),
        LiveShiftEvent(
            id = "ev-done",
            typeName = "גרירה",
            location = "מחלף שורק",
            openedAt = Instant.parse("2026-11-16T06:10:00Z"),
            empty = false,
            done = true,
            stamp = shiftBornFillStamp(ShiftBornEventSnapshot(EventStatus.DONE, treatmentDetail = "הרכב נגרר")),
            treatedCount = 1,
        ),
    )

    fun state(phase: ShiftPhase, canManage: Boolean = false) = LiveShiftState(
        shift = shiftFor(phase),
        phase = phase,
        now = nowFor(phase),
        events = events,
        crew = listOf(LiveShiftPerson(null, "יוסי לוי", "41", "0501234567"), LiveShiftPerson(null, "מיכל אברהם", "52", "0507654321", isViewer = true)),
        canManage = canManage,
    )

    val currentShift = CurrentShift(
        id = shift.id,
        shiftKind = shift.shiftKind,
        shiftDate = shift.shiftDate,
        startsAt = Instant.parse(STARTS_AT),
        endsAt = Instant.parse(ENDS_AT),
        vehicleType = shift.vehicleType,
    )

    fun actions(
        onOpenEvent: (String) -> Unit = {},
        onDelete: (String) -> Unit = {},
        onOpenOdometer: () -> Unit = {},
        onCancel: (String) -> Unit = {},
    ) = LiveShiftActions(
        refresh = {},
        openNewEvent = {},
        openEvent = onOpenEvent,
        deleteEvent = { eventId -> onDelete(eventId); null },
        cancelEvent = { eventId -> onCancel(eventId); null },
        openOdometer = onOpenOdometer,
    )
}

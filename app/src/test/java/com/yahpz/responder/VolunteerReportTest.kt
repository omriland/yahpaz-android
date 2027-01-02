package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yahpz.domain.PlateLookupHit
import com.yahpz.domain.PlateType
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.setTreatedPlateLeftWhere
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a shift lead reported after filling in a volunteer report (2027-01-02). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w411dp-h891dp-xhdpi")
class VolunteerReportTest {
    @get:Rule
    val compose = createComposeRule()

    private val mazda = TreatedPlate("12-345-67", "3", "לבן", manufacturer = "מאזדה יפן", logoSlug = "mazda")

    private fun show(content: @Composable () -> Unit) {
        assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
        System.setProperty("roborazzi.test.record", "true")
        compose.setContent { YahpazTheme { content() } }
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/report-$name.png")
    }

    /** The plates of a report, holding what is typed, with a registry that knows one vehicle. */
    @Composable
    private fun Plates(start: List<TreatedPlate>, typed: String = "", onPlates: (List<TreatedPlate>) -> Unit = {}) {
        var plates by remember { mutableStateOf(start) }
        var pending by remember { mutableStateOf(typed) }
        CompositionLocalProvider(
            LocalPlateLookup provides { number -> PlateLookupHit("3", "לבן", "מאזדה יפן").takeIf { number == "1234567" } },
        ) {
            Column(Modifier.fillMaxSize().background(FieldTheme.page).padding(16.dp)) {
                TreatedPlatesSection(
                    plates = plates,
                    pending = pending,
                    pendingType = PlateType.YELLOW,
                    error = null,
                    readOnly = false,
                    onPendingChange = { pending = it },
                    onPendingTypeChange = {},
                    onCommit = {},
                    onScanClick = {},
                    onRemove = {},
                    onLeftWhereChange = { number, where ->
                        plates = setTreatedPlateLeftWhere(plates, number, where)
                        onPlates(plates)
                    },
                )
            }
        }
    }

    @Test fun whereTheVehicleWasLeftIsWrittenUnderTheVehicle() {
        var saved = emptyList<TreatedPlate>()
        show { Plates(listOf(mazda), onPlates = { saved = it }) }
        compose.onNodeWithText("מאזדה 3 · לבן").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("חניון גרר")
        shoot("1-left-where")
        assertEquals("חניון גרר", saved.single().leftWhere)
    }

    @Test fun manufacturerShowsWhileTheNumberIsTyped() {
        show { Plates(emptyList(), typed = "123456") }
        compose.onNodeWithText("הוספת רכב שטופל").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("מאזדה 3 · לבן").assertDoesNotExist()
        compose.onNodeWithText("לא מצאנו", substring = true).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement("1234567")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("מאזדה 3 · לבן").assertIsDisplayed()
        shoot("2-manufacturer")
        compose.onNode(hasSetTextAction()).performTextReplacement("1234568")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("לא מצאנו", substring = true).assertIsDisplayed()
    }

    private val reported = GalleryFixtures.volunteer().events.first { it.id == "mine-open" }

    private fun showEvent(event: EventListItem) {
        val ui = GalleryFixtures.volunteer().copy(events = listOf(event))
        show { EventDetailScreen(event.id, ui, GalleryFixtures.eventActions) }
    }

    private fun saved(complete: Boolean, at: Instant = Instant.now()) =
        reported.withOwnReportSaved("p-PENDING", complete, at.toString())

    @Test fun sentReportSaysSoAndCanBeEdited() {
        showEvent(saved(complete = true))
        compose.onNodeWithText(REPORT_SAVED_AND_SENT).assertIsDisplayed()
        compose.onNodeWithText("עריכת הדיווח").assertIsDisplayed()
        compose.onNodeWithText("השלמת התיעוד שלי").assertDoesNotExist()
        shoot("4-saved")
    }

    @Test fun sentReportIsNotOfferedForEditingAfterTwelveHours() {
        showEvent(saved(complete = true, at = Instant.now().minus(13, ChronoUnit.HOURS)))
        compose.onNodeWithText("עריכת הדיווח").assertDoesNotExist()
        compose.onNodeWithText("השלמת התיעוד שלי").assertDoesNotExist()
    }

    @Test fun draftSaysItWasNotSent() {
        showEvent(saved(complete = false))
        compose.onNodeWithText("הדיווח עוד לא נשלח", substring = true).assertIsDisplayed()
        shoot("5-draft")
    }

    @Test fun lateDraftSaveDoesNotReopenASentReport() {
        val sent = saved(complete = true)
        assertEquals(sent, sent.withOwnReportSaved("p-PENDING", complete = false, savedAt = Instant.now().toString()))
    }
}

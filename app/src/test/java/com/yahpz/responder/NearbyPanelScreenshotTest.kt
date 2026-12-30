package com.yahpz.responder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.yahpz.domain.AddressKind
import com.yahpz.domain.NearbyResponder
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The map's nearby list from fixtures, no backend. Writes PNGs to app/build/outputs/roborazzi/nearby/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w411dp-h500dp-420dpi")
class NearbyPanelScreenshotTest {
    /** The test activity is registered only in debug (ui-test-manifest), so release skips. */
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
    fun roadDistances() {
        render(RoadKmStatus.READY, listOf(row("נועם ברקת", "42", "מודיעין", 14.0, true), row("תמר אלון", "17", "בית שמש", 20.8, true)))
        compose.onNodeWithText("נועם ברקת").assertIsDisplayed()
        compose.onNodeWithText("14 ק״מ · או״ק 42", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$OUT/road.png")
    }

    @Test
    fun straightLinesWhenTheServerDoesNotAnswer() {
        render(RoadKmStatus.FAILED, listOf(row("תמר אלון", "17", "בית שמש", 8.3, false), row("נועם ברקת", "42", "מודיעין", 9.4, false)))
        compose.onNodeWithText("8.3 ק״מ אווירי", substring = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("$OUT/straight-line.png")
    }

    @Test
    fun theClosestByRoadIsOnTopWhenTheDistancesArrive() {
        val people = (1..8).map { row("מתנדב $it", "$it", "עיר", it.toDouble(), false) }
        var status by mutableStateOf(RoadKmStatus.LOADING)
        var rows by mutableStateOf(people)
        compose.setContent {
            YahpazTheme { NearbyPanel(nearby = rows, searchNumber = 1, roadKmStatus = status, onFocus = {}, onClear = {}) }
        }
        compose.onNodeWithText("מתנדב 1").assertIsDisplayed()
        compose.onNodeWithText("מחשב מרחקי נסיעה…").assertIsDisplayed()
        compose.onRoot().captureRoboImage("$OUT/loading.png")
        rows = people.reversed().map { it.copy(isRoadKm = true) }
        status = RoadKmStatus.READY
        compose.waitForIdle()
        compose.onNodeWithText("מחשב מרחקי נסיעה…").assertDoesNotExist()
        compose.onNodeWithText("מתנדב 8").assertIsDisplayed()
    }

    private fun row(fullName: String, callsign: String, city: String, km: Double, isRoadKm: Boolean) = NearbyResponder(
        userId = callsign,
        fullName = fullName,
        callsign = callsign,
        kind = AddressKind.HOME,
        name = "בית",
        formattedAddress = city,
        lat = 31.8,
        lng = 35.0,
        km = km,
        isRoadKm = isRoadKm,
    )

    private fun render(status: RoadKmStatus, rows: List<NearbyResponder>) {
        compose.setContent {
            YahpazTheme {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    NearbyPanel(nearby = rows, searchNumber = 1, roadKmStatus = status, onFocus = {}, onClear = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val OUT = "build/outputs/roborazzi/nearby"
    }
}

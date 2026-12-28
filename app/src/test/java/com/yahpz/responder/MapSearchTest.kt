package com.yahpz.responder

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "he-w412dp-h892dp-xhdpi")
class MapSearchTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun debugOnly() = assumeTrue("the test activity exists only in debug", BuildConfig.DEBUG)

    @Test
    fun pickingAnAddressLeavesTheFieldSoTheKeyboardCloses() {
        val yokneam = PlacePredictionUi("id", "יקנעם עילית", "יקנעם עילית, ישראל")
        var picked: PlacePredictionUi? = null
        compose.setContent {
            YahpazTheme {
                MapSearch(
                    query = "יקנ",
                    onQuery = {},
                    predictions = listOf(yokneam),
                    onPrediction = { picked = it },
                    error = null,
                    showLegend = false,
                    showsLive = false,
                    onLayers = {},
                    onBack = {},
                )
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performClick()
        field.assertIsFocused()

        compose.onNodeWithText("יקנעם עילית").performClick()

        field.assertIsNotFocused()
        assertEquals(yokneam, picked)
    }
}

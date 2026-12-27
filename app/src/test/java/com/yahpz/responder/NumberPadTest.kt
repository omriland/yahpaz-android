package com.yahpz.responder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NumberPadTest {
    @get:Rule
    val compose = createComposeRule()

    private var value by mutableStateOf("")

    private fun show() = compose.setContent {
        YahpazTheme(night = false) { KmPad(value, error = null, onChange = { value = it }, onEnter = {}) }
    }

    /** Presses the keys before the screen has a chance to redraw between them. */
    private fun pressFast(vararg keys: String) {
        val presses = keys.map { key ->
            val label = if (key == "erase") hasContentDescription("מחיקת ספרה") else hasText(key)
            compose.onNode(label and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        }
        compose.runOnUiThread { presses.forEach { it() } }
        compose.waitForIdle()
    }

    @Test
    fun fastPressesKeepEveryDigit() {
        show()
        pressFast("2", "5", "1")
        assertEquals("251", value)
    }

    @Test
    fun aFastEraseTakesOffOnlyTheLastDigit() {
        show()
        pressFast("9", "3", "erase", "0")
        assertEquals("90", value)
    }

    @Test
    fun aNumberSetFromOutsideIsTheOneThatGrows() {
        show()
        pressFast("7")
        compose.runOnUiThread { value = "4" }
        compose.waitForIdle()
        pressFast("2")
        assertEquals("42", value)
    }
}

package com.yahpz.responder

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yahpz.domain.MAP_LEGEND_LIVE
import com.yahpz.domain.MapUserPinTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Google's map cannot be drawn here, so this checks and draws what the app puts on it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w412dp-h892dp-xhdpi")
class MapPinsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun recordPictures() {
        assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
        System.setProperty("roborazzi.test.record", "true")
    }

    private fun shoot(name: String, night: Boolean) {
        compose.setContent {
            YahpazTheme(night = night) {
                val context = LocalContext.current
                Column(
                    Modifier.fillMaxSize().background(Color(0xFFE8EAED)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MapLegendCard(showsLive = true, Modifier.align(Alignment.End))
                    val drawings = MapUserPinTone.entries.map {
                        MapPinBitmaps.drawVolunteer(context, mapPinLook(it, unavailable = false), "336 · דנה כהן")
                    } + listOf(
                        MapPinBitmaps.drawVolunteer(context, mapPinLook(MapUserPinTone.PHONE_TRAINING, unavailable = true), "412 · יואב לוי"),
                        MapPinBitmaps.drawLive(context, "336 · בדרך"),
                        MapPinBitmaps.drawCluster(context, 14),
                        MapPinBitmaps.drawSearch(context, "מחלף גלילות, כביש החוף, רמת השרון"),
                        MapPinBitmaps.drawKmPost(context, 102),
                    )
                    drawings.forEach { Image(it.bitmap.asImageBitmap(), contentDescription = null) }
                    MapPinTip("336 · בית", "מתנדב פעיל", MapPinLook.VOLUNTEER.ink)
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/map/$name.png")
    }

    @Test fun pinsByDay() = shoot("pins-day", night = false)

    @Test fun pinsByNight() = shoot("pins-night", night = true)

    @Test
    fun legendLeavesOutTheLiveRowForAVolunteer() {
        compose.setContent { YahpazTheme(night = false) { MapLegendCard(showsLive = false) } }
        compose.onNodeWithText("חניכה ברכב פרטי").assertIsDisplayed()
        compose.onNodeWithText(MAP_LEGEND_LIVE).assertDoesNotExist()
    }

    @Test
    fun theDotAndNotTheLabelSitsOnTheAddress() {
        val context = RuntimeEnvironment.getApplication()
        val pin = MapPinBitmaps.drawVolunteer(context, MapPinLook.VOLUNTEER, "336 · דנה כהן")
        val x = (pin.anchor.x * pin.bitmap.width).toInt()
        val y = (pin.anchor.y * pin.bitmap.height).toInt()
        assertEquals(0xFF2E7D5B.toInt(), pin.bitmap.getPixel(x, y))
        assertTrue(pin.anchor.y < 0.5f)
    }
}

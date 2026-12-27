package com.yahpz.responder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.yahpz.domain.EVENT_MEDIA_EMPTY
import com.yahpz.domain.EVENT_MEDIA_LOAD_FAILED
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The photos of an event that was already documented, for its volunteer and for its lead. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "he-w411dp-h914dp")
class EventPhotosTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun debugOnly() = assumeTrue("the test activity exists only in debug", BuildConfig.DEBUG)

    private fun open(eventId: String, ui: AppUiState, load: suspend (String) -> EventPhotoSet) {
        val base = GalleryFixtures.eventActions
        val actions = EventDetailActions(
            close = {}, edit = {}, fill = {}, delete = { null }, addToMyActive = {}, removeFromMyActive = {},
            showToast = { _, _ -> }, loadResponders = base.loadResponders, loadPhotos = load,
            enrichments = base.enrichments, lead = base.lead, report = base.report,
        )
        compose.setContent { YahpazTheme { EventDetailScreen(eventId, ui, actions) } }
        compose.waitForIdle()
    }

    @Test
    fun aVolunteerSeesThePhotosOfADocumentedEvent() {
        open("mine-done", GalleryFixtures.volunteer()) { GalleryFixtures.photos }
        compose.onNodeWithContentDescription("הרכב לפני הפינוי").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("הרכב לפני הפינוי").assertExists()
    }

    @Test
    fun aLeadSeesThePhotosOfAClosedEvent() {
        open("e4", GalleryFixtures.lead()) { GalleryFixtures.photos }
        compose.onNodeWithContentDescription("הרכב לפני הפינוי").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anEventWithoutPhotosSaysSo() {
        open("e4", GalleryFixtures.lead()) { EventPhotoSet(emptyList(), emptyList()) }
        compose.onNodeWithText(EVENT_MEDIA_EMPTY).assertExists()
    }

    @Test
    fun aFailedReadIsNotAnEventWithoutPhotosAndCanBeTriedAgain() {
        var reads = 0
        open("e4", GalleryFixtures.lead()) { if (reads++ == 0) error("offline") else GalleryFixtures.photos }
        compose.onNodeWithText(EVENT_MEDIA_EMPTY).assertDoesNotExist()
        compose.onNodeWithText(EVENT_MEDIA_LOAD_FAILED).assertExists()
        compose.onNodeWithText("ניסיון נוסף").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("הרכב לפני הפינוי").assertExists()
    }
}

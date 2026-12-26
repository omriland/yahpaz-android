package com.yahpz.responder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.github.takahirom.roborazzi.captureRoboImage
import com.yahpz.domain.MOBILE_MORE_LABEL
import com.yahpz.domain.MainDestination
import com.yahpz.domain.NavigationStyle
import com.yahpz.domain.adaptiveLayoutFor
import com.yahpz.domain.mainDestinations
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
 * Phone versus Fold inner screen. Phone must keep the bottom bar and single pane;
 * the wide layout must swap in the rail, list-detail and a capped, centred form.
 * Qualifiers are set per test class run through the helpers below.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w411dp-h914dp-420dpi")
class PhoneLayoutScreenshotTest {
    @get:Rule(order = 0)
    val debugOnly = debugOnlyRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun mainTabsKeepTheBottomBarOnAPhone() {
        compose.setContent { YahpazTheme { NavigationFixture() } }
        compose.waitForIdle()
        compose.onNodeWithTag(BOTTOM_BAR_TAG).assertIsDisplayed()
        compose.onNodeWithTag(NAVIGATION_RAIL_TAG).assertDoesNotExist()
        compose.assertMainTabLabelsDisplayed()
        compose.onRoot().captureRoboImage("$LAYOUT_OUT/phone-main-tabs.png")
    }

    @Test
    fun aPhoneDrawsTheListAlone() {
        compose.setContent { YahpazTheme { EventsFixture() } }
        compose.waitForIdle()
        compose.onNodeWithText("מחלף לטרון", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(DETAIL_PANE_TAG).assertDoesNotExist()
    }

    @Test
    fun formFillsTheWidthOnAPhone() {
        compose.setContent { YahpazTheme { FormFixture() } }
        compose.waitForIdle()
        val width = compose.onNodeWithTag(CAPPED_CONTENT_TAG).getUnclippedBoundsInRoot().width
        assertEquals(411f, width.value, 1f)
        compose.onRoot().captureRoboImage("$LAYOUT_OUT/phone-form.png")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w841dp-h900dp-420dpi")
class FoldLayoutScreenshotTest {
    @get:Rule(order = 0)
    val debugOnly = debugOnlyRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun mainTabsUseTheRailInsteadOfTheBottomBar() {
        compose.setContent { YahpazTheme { NavigationFixture() } }
        compose.waitForIdle()
        compose.onNodeWithTag(NAVIGATION_RAIL_TAG).assertIsDisplayed()
        compose.onNodeWithTag(BOTTOM_BAR_TAG).assertDoesNotExist()
        compose.assertMainTabLabelsDisplayed()
        compose.onRoot().captureRoboImage("$LAYOUT_OUT/fold-main-tabs.png")
    }

    @Test
    fun eventsListShowsTheOpenedEventBesideIt() {
        compose.setContent { YahpazTheme { EventsFixture() } }
        compose.waitForIdle()
        compose.onNodeWithTag(DETAIL_PANE_TAG).assertDoesNotExist()
        compose.onNodeWithText("מחלף לטרון", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(DETAIL_PANE_TAG).assertIsDisplayed()
        compose.onNodeWithTag(LIST_PANE_TAG).assertIsDisplayed()
        compose.onNodeWithTag(EVENT_DETAIL_TAG).assertIsDisplayed()
        val list = compose.onNodeWithTag(LIST_PANE_TAG).getUnclippedBoundsInRoot()
        val detail = compose.onNodeWithTag(DETAIL_PANE_TAG).getUnclippedBoundsInRoot()
        assertEquals(360f, list.width.value, 8f)
        assertPanesSideBySide(list.left.value, list.right.value, detail.left.value, detail.right.value)
        compose.onRoot().captureRoboImage("$LAYOUT_OUT/fold-events-detail.png")
    }

    @Test
    fun formIsCappedNearSixHundredAndCentred() {
        compose.setContent { YahpazTheme { FormFixture() } }
        compose.waitForIdle()
        val bounds = compose.onNodeWithTag(CAPPED_CONTENT_TAG).getUnclippedBoundsInRoot()
        assertTrue("capped near 600dp, was ${bounds.width}", bounds.width.value in 560f..640f)
        val startGap = bounds.left.value
        val endGap = 841f - bounds.right.value
        assertEquals(startGap, endGap, 1f)
        compose.onRoot().captureRoboImage("$LAYOUT_OUT/fold-form.png")
    }
}

private const val LAYOUT_OUT = "build/outputs/roborazzi"
private const val CAPPED_CONTENT_TAG = "capped-content"
private val MAIN_TAB_LABELS = listOf("היום", "אירועים", "משמרות", "אנשי קשר", MOBILE_MORE_LABEL)

private fun assertPanesSideBySide(listLeft: Float, listRight: Float, detailLeft: Float, detailRight: Float) {
    val detailBeforeList = detailRight <= listLeft + 1f
    val detailAfterList = detailLeft >= listRight - 1f
    assertTrue(
        "panes overlap: list $listLeft..$listRight, detail $detailLeft..$detailRight",
        detailBeforeList || detailAfterList,
    )
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.assertMainTabLabelsDisplayed() {
    MAIN_TAB_LABELS.forEach { label -> onNodeWithText(label).assertIsDisplayed() }
}

private fun debugOnlyRule() = TestRule { base, _ ->
    object : Statement() {
        override fun evaluate() {
            assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
            System.setProperty("roborazzi.test.record", "true")
            base.evaluate()
        }
    }
}

@Composable
private fun currentLayout() = adaptiveLayoutFor(LocalConfiguration.current.screenWidthDp)

@Composable
private fun NavigationFixture() {
    val layout = currentLayout()
    MainNavigation(
        layout = layout,
        destinations = mainDestinations(listOf("responder"), onRail = layout.navigation == NavigationStyle.RAIL),
        selected = MainDestination.EVENTS,
        onSelect = {},
        profile = ProfileEntry("עמרי לנדמן", onOpen = {}),
        onShift = null,
        create = null,
    ) {
        Box(Modifier.fillMaxSize().background(FieldTheme.page)) { Text("תוכן") }
    }
}

@Composable
private fun EventsFixture() {
    var openId by remember { mutableStateOf<String?>(null) }
    val ui = UnitEventsFixtures.leadState()
    ListDetailLayout(
        layout = currentLayout(),
        detailPane = openId?.let { id -> { EventDetailScreen(id, ui, UnitEventsFixtures.detailActions, besideList = true) } },
        onCloseDetail = { openId = null },
        list = { UnitEventsContent(ui, UnitEventsFixtures.actions(onOpen = { openId = it }), today = UnitEventsFixtures.TODAY) },
    )
}

@Composable
private fun FormFixture() {
    AdaptiveContentFrame(layout = currentLayout()) {
        Box(Modifier.fillMaxWidth().height(200.dp).background(FieldTheme.raised).testTag(CAPPED_CONTENT_TAG))
    }
}

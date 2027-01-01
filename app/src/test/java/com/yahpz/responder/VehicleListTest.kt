package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.yahpz.domain.ADD_VEHICLE
import com.yahpz.domain.ProfileVehicle
import com.yahpz.domain.SET_DEFAULT_VEHICLE_LABEL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Only an admin changes cars in the profile; everyone else sees them and picks the main one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "he-w411dp-h891dp-xhdpi")
class VehicleListTest {
    @get:Rule
    val compose = createComposeRule()

    private val starred = mutableListOf<String>()
    private val cars = listOf(
        ProfileVehicle("1234567", "TOYOTA COROLLA", "v1", isDefault = true),
        ProfileVehicle("12345678", "HYUNDAI TUCSON", "v2"),
        ProfileVehicle("7654321", "KIA PICANTO", "v3", archived = true),
    )

    @Before
    fun debugOnly() {
        assumeTrue("compose tests run on the debug variant", BuildConfig.DEBUG)
        System.setProperty("roborazzi.test.record", "true")
    }

    private fun show(canManage: Boolean, name: String) {
        compose.setContent {
            YahpazTheme {
                Box(Modifier.background(FieldTheme.page).padding(16.dp)) {
                    VehicleList(cars, canManage, onStar = { starred += it }, onRestore = {}, onEdit = {}, onAdd = {})
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/vehicles-$name.png")
    }

    private fun assertEditControls(edit: Int, restore: Int, add: Int) {
        compose.onAllNodesWithContentDescription("עריכת רכב").assertCountEquals(edit)
        compose.onAllNodesWithContentDescription("שחזור מהארכיון").assertCountEquals(restore)
        compose.onAllNodesWithText(ADD_VEHICLE).assertCountEquals(add)
    }

    @Test
    fun nonAdminSeesCarsWithoutEditControlsAndStillPicksTheMainOne() {
        show(canManage = false, name = "member")
        assertEditControls(edit = 0, restore = 0, add = 0)
        compose.onNodeWithContentDescription(SET_DEFAULT_VEHICLE_LABEL).performClick()
        assertEquals(listOf("v2"), starred)
    }

    @Test
    fun adminEditsRestoresAndAddsCars() {
        show(canManage = true, name = "admin")
        assertEditControls(edit = 2, restore = 1, add = 1)
    }

    @Test
    fun onlyAdminsManageCars() {
        assertTrue(AppUiState(roles = listOf("admin")).canAdmin)
        assertFalse(AppUiState(roles = listOf("shift_lead")).canAdmin)
        assertFalse(AppUiState(roles = listOf("responder")).canAdmin)
    }
}

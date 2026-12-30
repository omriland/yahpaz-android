package com.yahpz.responder

import com.yahpz.domain.LeadGap
import com.yahpz.domain.LeadGapField
import com.yahpz.domain.ReportField
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.SuccessResult
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yahpz.domain.REPORT_SPECS
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.israelToday
import com.yahpz.domain.israelTodayDate
import java.time.Instant
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every screen, drawn from made-up people and events, in the shapes a phone can take and at night.
 * A screen that crashes in one of them fails here; the pictures are for the eye, in build/outputs/roborazzi/gallery/.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenGalleryTest(private val shape: String, private val qualifiers: String, private val night: Boolean) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shapes() = listOf(
            arrayOf("phone", "he-w412dp-h892dp-xhdpi", false),
            arrayOf("night", "he-w412dp-h892dp-xhdpi", true),
            arrayOf("small", "he-w320dp-h640dp-xhdpi", false),
            arrayOf("sideways", "he-w891dp-h411dp-land-xhdpi", false),
            arrayOf("unfolded", "he-w673dp-h841dp-xhdpi", false),
            arrayOf("fold", "he-w852dp-h883dp-xhdpi", false),
            arrayOf("fold-night", "he-w852dp-h883dp-xhdpi", true),
            arrayOf("tablet", "he-w1280dp-h800dp-land-xhdpi", false),
        )
    }

    @get:Rule(order = 0)
    val screenShape = object : ExternalResource() {
        override fun before() {
            assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
            System.setProperty("roborazzi.test.record", "true")
            RuntimeEnvironment.setQualifiers(qualifiers)
            YahpazAPI.fakeSignedInSession = FakeSignedInSession(GalleryFixtures.ME, GalleryFixtures.profile, listOf("admin"))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @After
    fun signOut() {
        Coil.reset()
        YahpazAPI.fakeSignedInSession = null
    }

    private val app = AppModel()
    private val volunteer = GalleryFixtures.volunteer()
    private val lead = GalleryFixtures.lead()
    private val volunteerAsLead = volunteer.copy(roles = listOf("shift_lead", "responder"), actualRoles = listOf("shift_lead", "responder"))

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            YahpazTheme(night = night) { Box(Modifier.fillMaxSize().background(FieldTheme.page)) { content() } }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/gallery/$name-$shape.png")
    }

    private fun shootMain(name: String, ui: AppUiState) = shoot(name) { MainScreens(app, ui) }

    private fun shootPage(name: String, title: String, content: @Composable () -> Unit) = shoot(name) {
        Column {
            ScreenBar(title, onBack = {})
            content()
        }
    }

    // ---------- tabs ----------

    @Test fun today() = shootMain("01-today", volunteer)

    @Test fun todayOnShift() = shootMain("02-today-on-shift", volunteer.copy(currentShift = GalleryFixtures.currentShift()))

    @Test fun myEvents() = shootMain("03-my-events", volunteer.copy(tab = AppTab.INBOX))

    @Test fun unitEvents() = shootMain("04-unit-events", lead.copy(tab = AppTab.UNIT_EVENTS))

    @Test fun myShifts() = shootMain("05-my-shifts", volunteer.copy(tab = AppTab.SHIFTS))

    @Test fun unitShifts() = shootMain("06-unit-shifts", lead.copy(tab = AppTab.UNIT_SHIFTS))

    @Test fun contacts() = shootMain("07-contacts", volunteer.copy(tab = AppTab.CONTACTS))

    @Test fun accountMenu() = shoot("08-account-menu") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            AccountRows(lead, AccountActions({}, {}, {}, {}, {}, {}, {}))
        }
    }

    @Test fun profile() =
        shootMain("09-profile", volunteer.copy(toolsDestination = ToolsDestination.PROFILE))

    // ---------- records ----------

    @Test fun eventForVolunteer() = shoot("10-event-volunteer") {
        EventDetailScreen("mine-open", volunteer, GalleryFixtures.eventActions)
    }

    @Test fun eventForLead() = shoot("11-event-lead") { EventDetailScreen("e1", lead, GalleryFixtures.eventActions) }

    @Test fun eventBesideTheList() = shootMain("12-event-beside-list", lead.copy(tab = AppTab.UNIT_EVENTS, openEventId = "e1"))

    @Test fun viewingAsSomeoneElse() = shoot("16-view-as-other") { RootScreen(app, volunteer.copy(impersonating = true, impersonationName = "דנה כהן")) }

    @Test fun reconnecting() = shoot("17-reconnecting") { RootScreen(app, volunteer.copy(sessionOffline = true)) }

    @Test fun liveShift() = shootPage("13-live-shift", "משמרת בוקר") {
        LiveShiftContent(LiveShiftFixtures.state(ShiftPhase.ACTIVE), LiveShiftFixtures.actions())
    }

    @Test fun eventPhotos() = shootPage("19-event-photos", "רכב תקוע") {
        Coil.setImageLoader(plainPhotos())
        Box(Modifier.padding(16.dp)) { EventPhotos("e1", GalleryFixtures.ME) { GalleryFixtures.photos } }
    }

    /** Every link answers with the same grey picture, at once. */
    private fun plainPhotos(): ImageLoader = ImageLoader.Builder(RuntimeEnvironment.getApplication())
        .components {
            add(Interceptor { chain -> SuccessResult(ColorDrawable(android.graphics.Color.rgb(120, 140, 150)), chain.request, DataSource.MEMORY) })
        }
        .build()

    @Test fun leadDocumented() = shootMain("18-lead-documented", volunteerAsLead.copy(tab = AppTab.INBOX, documentedOpen = true))

    @Test fun leadDocumentation() = shootMain("14-lead-documentation", volunteerAsLead.copy(tab = AppTab.INBOX))

    @Test fun allDocumented() = shootMain("15-all-documented", volunteer.copy(events = volunteer.events.filter { it.id.startsWith("mine-o").not() && it.id != "mine-draft" }))

    // ---------- drawers ----------

    @Test fun fillKm() = shoot("50-fill-km") {
        LeadFillSheet(LeadFillRequest("e1", listOf(LeadGap(LeadGapField.KM, "yael", "יעל מזרחי"))), lead, GalleryFixtures.leadFill, {})
    }

    @Test fun fillEndTime() = shoot("51-fill-end-time") {
        LeadFillSheet(LeadFillRequest("e1", listOf(LeadGap(LeadGapField.END_TIME))), lead, GalleryFixtures.leadFill, {})
    }

    @Test fun fillSeveral() = shoot("52-fill-several") {
        val asked = listOf(LeadGapField.POLICE_EVENT_ID, LeadGapField.PATROL_CALLSIGN, LeadGapField.DISTRICT, LeadGapField.EVENT_TYPE, LeadGapField.RESPONDERS).map { LeadGap(it) }
        LeadFillSheet(LeadFillRequest("e1", asked), lead, GalleryFixtures.leadFill, {})
    }

    @Test fun assign() = shoot("53-assign") { LeadFillSheet(LeadFillRequest("e1"), lead, GalleryFixtures.leadFill, {}) }

    @Test fun editVolunteer() = shoot("56-edit-volunteer") {
        LeadFillSheet(LeadFillRequest("e1", volunteerId = "yael"), lead, GalleryFixtures.leadFill, {})
    }

    @Test fun editStart() = shoot("57-edit-start") {
        LeadFillSheet(LeadFillRequest("e1", listOf(LeadGap(LeadGapField.START_TIME))), lead, GalleryFixtures.leadFill, {})
    }

    @Test fun finishReport() = shoot("54-finish-report") {
        ReportFillSheet(ReportFillRequest("mine-draft", false, listOf(ReportField.ODOMETER_END)), volunteer, GalleryFixtures.reportActions, {})
    }

    @Test fun contactCard() = shoot("55-contact-card") {
        ContactCard(volunteer.contacts.first(), isViewer = false, { _, _ -> }, {}) {
            listOf(ContactAddress("כתובת, בית", "הרצל 10, תל אביב"))
        }
    }

    // ---------- forms ----------

    @Test fun opening() = shoot("00-opening") { OpeningArt(progress = { 1f }, moving = false) }

    @Test fun newEvent() = shootMain("20-new-event", lead.copy(toolsDestination = ToolsDestination.NEW_EVENT))

    @Test fun newShift() = shootMain("21-new-shift", lead.copy(toolsDestination = ToolsDestination.NEW_SHIFT))

    @Test fun broadcast() = shootMain("22-broadcast", lead.copy(toolsDestination = ToolsDestination.BROADCAST))

    // ---------- management ----------

    @Test fun cockpit() = shootMain("30-cockpit", lead.copy(tab = AppTab.COCKPIT, unitEvents = lead.unitEvents + justFilled))

    /** Its last detail came in ten minutes ago. */
    private val justFilled = volunteer.events.first().let { event ->
        event.copy(
            id = "just-filled",
            shiftLeadId = lead.userId,
            district = Named("מרכז"),
            createdAt = java.time.Instant.now().minusSeconds(7_200).toString(),
            updatedAt = java.time.Instant.now().minusSeconds(600).toString(),
        )
    }

    @Test fun cockpitEmpty() = shootMain("38-cockpit-empty", lead.copy(tab = AppTab.COCKPIT, unitEvents = emptyList(), myActiveUnitEvents = emptyList()))

    @Test fun reportCatalog() = shootMain("31-reports", lead.copy(toolsDestination = ToolsDestination.REPORT_CATALOG))

    @Test fun report() = shootPage("32-report", REPORT_SPECS.first().title) {
        ReportContent(
            ui = lead.copy(reportRows = GalleryFixtures.reportRows),
            spec = REPORT_SPECS.first(),
            range = ReportRange(israelToday(), israelToday(), error = null),
            onRange = { _, _ -> },
            query = "",
            onQuery = {},
            onLoad = {},
            openRow = { {} },
        )
    }

    @Test fun fuelQuarter() = shootPage("33-fuel", "החזר דלק") {
        FuelQuarterContent(lead.copy(fuelQuarter = GalleryFixtures.fuel), 2026, 4, { _, _ -> }, "", {}, {})
    }

    @Test fun users() = shootMain("34-users", lead.copy(toolsDestination = ToolsDestination.ADMIN_USERS))

    @Test fun closedLists() = shootMain("35-lists", lead.copy(toolsDestination = ToolsDestination.CLOSED_LISTS))

    @Test fun closedList() = shootPage("36-list", "סוגי אירוע") {
        ClosedListContent(null, GalleryFixtures.listItems, GalleryFixtures.listItems, false, null, "", {}, { false }, {}, {}, {})
    }

    @Test fun plateScan() = shoot("37-plate-scan") {
        Box(Modifier.fillMaxSize().background(Color.DarkGray)) {
            PlateScanFrame("מחפש לוחית", plate = null, cameraAction = null, onCamera = {}, onClose = {})
        }
    }

    // ---------- outside the tabs ----------

    @Test fun signIn() = shoot("40-sign-in") {
        LoginScreen(false, null, "", "", LoginMode.SIGNIN, {}, {}, {}, {}, {})
    }

    @Test fun signInRefused() = shoot("41-sign-in-refused") {
        LoginScreen(false, "המייל או הסיסמה שגויים.", "noam@example.com", "secret", LoginMode.SIGNIN, {}, {}, {}, {}, {})
    }

    @Test fun forcedUpdate() = shoot("42-forced-update") {
        ForceUpdateScreen(ForceUpdateRequired("יש גרסה חדשה של אבן דרך. צריך לעדכן כדי להמשיך.", "https://example.com/a.apk"), false) {}
    }

    @Test fun optionalUpdate() = shoot("43-optional-update") {
        OptionalUpdateSheet(OptionalUpdateAvailable("יש גרסה חדשה של אבן דרך.", "https://example.com/a.apk", 82, "0.3.68")) {}
    }

    @Test fun newPassword() = shoot("44-new-password") { NewPasswordScreen(app) }

    @Test fun feedback() = shoot("45-feedback") { FeedbackSheet({}, { _, _, _, _, _ -> null }) }

    @Test fun viewAsRole() = shoot("46-view-as-role") { RolePreviewSheet({}, {}) }
}

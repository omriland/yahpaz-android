package com.yahpz.responder

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import com.github.takahirom.roborazzi.captureRoboImage
import com.yahpz.domain.EVENT_MEDIA_TAB_LABEL
import com.yahpz.domain.EventEnrichment
import com.yahpz.domain.EventMediaTakenWhen
import com.yahpz.domain.EventStatus
import com.yahpz.domain.LookupOption
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.PROFILE_KM_MONTHS_TAB
import com.yahpz.domain.PlateType
import com.yahpz.domain.ProfileKmMonth
import com.yahpz.domain.QueuedPhoto
import com.yahpz.domain.QueuedPhotoState
import com.yahpz.domain.ResponderFillDraft
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftCrewWindow
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.buildProfileKmBreakdown
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The report, העשרות and ק״מ screens in every shape a phone can take. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ChangedScreensScreenshotTest(private val shape: String, private val qualifiers: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shapes() = listOf(
            arrayOf("small-phone", "he-w320dp-h640dp-xhdpi"),
            arrayOf("phone", "he-w411dp-h891dp-xhdpi"),
            arrayOf("sideways", "he-w891dp-h411dp-land-xhdpi"),
            arrayOf("unfolded", "he-w673dp-h841dp-xhdpi"),
            arrayOf("tablet", "he-w1280dp-h800dp-land-xhdpi"),
        )
    }

    @get:Rule(order = 0)
    val screenShape = object : ExternalResource() {
        override fun before() {
            assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
            System.setProperty("roborazzi.test.record", "true")
            RuntimeEnvironment.setQualifiers(qualifiers)
            // Pictures load at once, so they are never missing from a screenshot.
            val loader = ImageLoader.Builder(RuntimeEnvironment.getApplication()).dispatcher(Dispatchers.Unconfined)
            Coil.setImageLoader(loader.build())
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val sideBySide = shape == "unfolded" || shape == "tablet"

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name-$shape.png")
    }

    @Test
    fun ownReportShowsPhotosBesideTheTextOnlyWhereThereIsRoom() {
        compose.setContent { YahpazTheme { OwnReport() } }
        capture("own-report")
        if (sideBySide) {
            compose.onNodeWithText("לא הועלתה").assertIsDisplayed()
        } else {
            compose.onNodeWithText(EVENT_MEDIA_TAB_LABEL).performClick()
            // One of the two is under the hidden text, the other under the photos.
            val saveButtons = compose.onAllNodesWithText("סיום דיווח")
            assertEquals(1, saveButtons.fetchSemanticsNodes().indices.count { saveButtons[it].isDisplayed() })
            compose.onNodeWithText("לא הועלתה").assertExists()
            capture("own-report-photos")
        }
    }

    @Test
    fun sharedShiftReport() {
        compose.setContent { YahpazTheme { SharedReport() } }
        capture("shift-report")
        compose.onNodeWithText("סיום דיווח").assertIsDisplayed()
    }

    @Test
    fun enrichments() {
        compose.setContent { YahpazTheme { Enrichments() } }
        compose.waitForIdle()
        compose.onNodeWithText("העשרות (2)").assertIsDisplayed()
        capture("enrichments")
    }

    @Test
    fun ownKilometres() {
        compose.setContent {
            YahpazTheme {
                Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
                    ScreenBar("הק״מ שלי", onBack = {})
                    val months = listOf(
                        ProfileKmMonth("2026-12-01", 184.0),
                        ProfileKmMonth("2026-11-01", 1312.5),
                        ProfileKmMonth("2026-09-01", 96.0),
                    )
                    MyKmContent(buildProfileKmBreakdown(months), failed = false, onRetry = {})
                }
            }
        }
        compose.onNodeWithText("רבעון 4, 2026").assertIsDisplayed()
        compose.onNodeWithText(PROFILE_KM_MONTHS_TAB).performClick()
        compose.onNodeWithText("דצמבר 2026").assertIsDisplayed()
        capture("own-km")
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(FieldTheme.page)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) { content() }
}

private val plates = listOf(
    TreatedPlate("1234567", "TOYOTA COROLLA", "לבן", plateType = PlateType.YELLOW),
    TreatedPlate("654321", plateType = PlateType.MILITARY),
)

@Composable
private fun OwnReport() {
    var pane by remember { mutableStateOf(ReportPane.DOCS) }
    val draft = ResponderFillDraft(
        vehiclePlate = "1234567",
        odometerStart = "120400",
        odometerEnd = "120431",
        route = "כביש 1, מחלף לטרון לשער הגיא",
        treatmentDetail = "פינוי רכב מהשול",
        treatedPlates = plates,
    )
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar("השלמת התיעוד שלי", sub = "רכב תקוע · כביש 1", onBack = {})
        ReportPanes(
            sideBySide = currentAdaptiveLayout().reportSideBySide,
            pane = pane,
            onPaneChange = { pane = it },
            docs = {
                FillDocs(
                    state = FillDocsState(fill = fillContext(draft), draft = draft),
                    onDraftChange = {},
                    onAddPlate = {},
                    onScanPlate = {},
                    onSave = {},
                    footer = { EnrichmentsButton("event", "me", onToast = { _, _ -> }) },
                )
            },
            media = { QueuedPhotos() },
            mediaDock = { FillDock(FillDocsState(fill = fillContext(draft), draft = draft), onSave = {}) },
        )
    }
}

private fun fillContext(draft: ResponderFillDraft) = FillContext(
    eventId = "event",
    assignmentId = "assignment",
    eventStatus = EventStatus.IN_PROGRESS,
    eventDate = "2026-12-26",
    policeEventId = "4471822",
    eventTypeName = "רכב תקוע",
    isCancelled = false,
    roadName = "כביש 1",
    location = "מחלף לטרון",
    shiftLeadName = "דנה לוי (יפ״צ 12)",
    totalKm = 31.0,
    participationStatus = ParticipationStatus.IN_PROGRESS,
    updatedAt = null,
    draft = draft,
    vehicles = listOf(ResponderVehicle("1234567", "TOYOTA COROLLA")),
    endedAt = "2026-12-26T14:00:00",
)

@Composable
private fun QueuedPhotos() {
    val photo = remember { samplePhoto() }
    Page {
        MediaBand(
            heading = "לפני הטיפול",
            items = emptyList(),
            queued = listOf(QueuedPhotoState.WAITING, QueuedPhotoState.UPLOADING, QueuedPhotoState.FAILED).map { state ->
                queuedPhoto(photo, state)
            },
            hasMenu = { true },
            canAssign = true,
            onOpen = {},
            onAssign = {},
            onRemove = {},
        )
    }
}

private fun samplePhoto(): File {
    val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(120, 140, 150)) }
    return File.createTempFile("photo", ".jpg").apply {
        outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }
}

private fun queuedPhoto(file: File, state: QueuedPhotoState) = QueuedPhoto(
    id = state.name,
    userId = "me",
    eventId = "event",
    filePath = file.absolutePath,
    mimeType = "image/jpeg",
    width = 400,
    height = 400,
    takenWhen = EventMediaTakenWhen.BEFORE_TREATMENT,
    caption = null,
    vehicleDigits = emptyList(),
    owner = null,
    queuedAt = 0,
    state = state,
)

@Composable
private fun SharedReport() {
    val draft = ShiftBornFillDraft(
        policeEventId = "4471830",
        treatmentDetail = "חילוץ רכב שנתקע במסלול הימני",
        roadId = "r1",
        location = "מחלף חולות",
        treatedPlates = plates,
        onSitePatrol = "ניידת 204",
        shiftLeadId = "lead",
    )
    val now = Instant.parse("2026-12-26T12:00:00Z")
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar("תיעוד אירוע משמרת", onBack = {})
        ReportPanes(
            sideBySide = currentAdaptiveLayout().reportSideBySide,
            pane = ReportPane.DOCS,
            onPaneChange = {},
            docs = {
                ShiftBornDocs(
                    ShiftBornDocsState(context = shiftBornContext(draft), draft = draft, now = now),
                    ShiftBornDocsActions({ _, _ -> }, {}, {}, {}, {}, {}, {}, {}),
                )
            },
            media = { QueuedPhotos() },
        )
    }
}

private fun shiftBornContext(draft: ShiftBornFillDraft) = ShiftBornFillContext(
    eventId = "event",
    status = EventStatus.IN_PROGRESS,
    eventDate = "2026-12-26",
    crewWindow = ShiftCrewWindow("2026-12-26", null, null),
    eventTypeName = "רכב תקוע",
    isCancelled = false,
    lastSavedName = "דנה לוי",
    responderIds = listOf("me"),
    roads = listOf(LookupOption("r1", "כביש 4")),
    vehicleKinds = listOf(LookupOption("k1", "פרטי"), LookupOption("k2", "משאית")),
    expectedUpdatedAt = "2026-12-26T11:00:00Z",
    draft = draft,
    shiftLeadLabel = "דנה לוי (יפ״צ 12)",
)

@Composable
private fun Enrichments() {
    val saved = listOf(
        EventEnrichment("1", "דנה לוי", "יפ״צ 12", "בשול הדרום יש מפרץ רחב. נוח לעצור שם את הגרר.", emptyList(), true, "2026-12-26T11:05:00+00:00"),
        EventEnrichment("2", "נועם כהן", "יפ״צ 31", "", listOf("a.jpg", "b.jpg"), false, "2026-12-26T11:40:00+00:00"),
    )
    val actions = EnrichmentActions(
        load = { saved },
        add = { _, _, _ -> null },
        setGold = { _, _ -> },
        imageUrl = { null },
    )
    Page { EventEnrichments("event", "me", actions, onToast = { _, _ -> }) }
}

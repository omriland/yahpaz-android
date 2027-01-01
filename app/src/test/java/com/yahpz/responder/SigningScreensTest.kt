package com.yahpz.responder

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.yahpz.domain.DOCUMENT_KIND
import com.yahpz.domain.DRAWN_SIGNATURE
import com.yahpz.domain.DocumentSigner
import com.yahpz.domain.MESSAGE_KIND
import com.yahpz.domain.OwnSignature
import com.yahpz.domain.POSTPONEMENT_MS
import com.yahpz.domain.SIGNATURE_SAVE_FAILED
import com.yahpz.domain.SigningDocument
import com.yahpz.domain.SigningRequestSummary
import com.yahpz.domain.SigningState
import java.time.Instant
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Made-up documents. */
internal object SigningFixtures {
    val now: Long = Instant.parse("2027-01-01T15:50:00Z").toEpochMilli()
    val pdf = SigningDocument("doc", "נוהל בטיחות בצד הדרך 2027", DOCUMENT_KIND, "doc.pdf", dueDate = "2099-01-05")
    val message = SigningDocument(
        "msg",
        "שמירה על פרטיות באירועים",
        MESSAGE_KIND,
        bodyText = List(12) { "תמונות מאירוע מעלים רק לתיעוד באפליקציה. לא שולחים אותן לקבוצות, לחברים או לרשתות חברתיות." }.joinToString("\n\n"),
        dueDate = "2099-01-10",
    )
    val optional = SigningDocument("opt", "הנחיות לבדיקת ציוד חורף", DOCUMENT_KIND, "opt.pdf", mandatory = false)
    val late = pdf.copy(id = "late", name = "רענון נהלים", dueDate = "2026-12-20")
    val signed = pdf.copy(id = "old", name = "הצהרת מתנדב", signature = OwnSignature("2026-12-14T17:42:00Z", DRAWN_SIGNATURE, storagePath = "old.png"))
    val gate = SigningState(nowMs = now).loaded(listOf(pdf, message)).opened()

    class Pages : PageSource {
        override val shapes = listOf(0.7f, 0.7f)
        override suspend fun draw(page: Int, widthPx: Int): ImageBitmap {
            val bitmap = Bitmap.createBitmap(widthPx, (widthPx / 0.7f).roundToInt(), Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(AndroidColor.WHITE)
            val ink = Paint().apply {
                color = AndroidColor.DKGRAY
                textSize = widthPx / 16f
                textAlign = Paint.Align.RIGHT
            }
            listOf("נוהל בטיחות בצד הדרך", "1. הגעה ועצירה", "עוצרים בשול הימני עם אורות מהבהבים", "2. ציוד חובה", "אפוד זוהר, פנס ומשולש אזהרה")
                .forEachIndexed { line, text -> Canvas(bitmap).drawText(text, widthPx * 0.92f, widthPx * (0.14f + line * 0.12f), ink) }
            return bitmap.asImageBitmap()
        }

        override fun close() = Unit
    }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SigningScreensTest(private val shape: String, private val qualifiers: String, private val night: Boolean) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shapes() = listOf(
            arrayOf("phone", "he-w412dp-h892dp-xhdpi", false),
            arrayOf("night", "he-w412dp-h892dp-xhdpi", true),
            arrayOf("small", "he-w320dp-h640dp-xhdpi", false),
            arrayOf("sideways", "he-w891dp-h411dp-land-xhdpi", false),
            arrayOf("fold", "he-w852dp-h883dp-xhdpi", false),
        )
    }

    @get:Rule(order = 0)
    val screenShape = object : ExternalResource() {
        override fun before() {
            assumeTrue("screenshot tests run on the debug variant", BuildConfig.DEBUG)
            System.setProperty("roborazzi.test.record", "true")
            RuntimeEnvironment.setQualifiers(qualifiers)
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var signing by mutableStateOf(SigningFixtures.gate)
    private var opened: OpenedPdf = OpenedPdf.Ready(SigningFixtures.Pages())
    private var saveError: String? = null
    private val sent = mutableListOf<SignatureInput>()

    private val actions = SigningActions(
        openPdf = { opened },
        sign = { document, input ->
            sent += input
            if (saveError == null) signing = signing.signed(document.id)
            saveError
        },
        signatureImage = { BitmapFactory.decodeByteArray(drawnPng, 0, drawnPng.size) },
    )
    private val drawnPng by lazy {
        SignatureInk(listOf(floatArrayOf(0.8f, 0.3f, 0.6f, 0.5f, 0.5f, 0.3f, 0.3f, 0.5f, 0.15f, 0.35f))).toPng()
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        YahpazTheme(night = night) { Box(Modifier.fillMaxSize().background(FieldTheme.page)) { content() } }
    }

    private fun showGate() = show {
        SigningGateScreen(
            signing,
            actions,
            SigningExits(
                postpone = { signing = signing.postponed(SigningFixtures.now) },
                skip = { signing = signing.skipped(it.id) },
                leave = { signing = signing.left() },
                signOut = {},
            ),
        )
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/signing/$name-$shape.png")
    }

    /** On a low screen some of the buttons scroll with the page; elsewhere they are always in view. */
    private fun tap(text: String) {
        val node = compose.onNodeWithText(text)
        runCatching { node.performScrollTo() }.onFailure { if (it !is AssertionError) throw it }
        node.performClick()
    }

    private fun draw() = compose.onNodeWithContentDescription("משטח חתימה").performTouchInput {
        swipe(centerRight.copy(x = width * 0.8f), centerLeft.copy(x = width * 0.2f, y = height * 0.3f))
        swipe(center.copy(y = height * 0.7f), center.copy(x = width * 0.3f, y = height * 0.6f))
    }

    @Test
    fun aDocumentIsReadAndThenSigned() {
        showGate()
        compose.onAllNodesWithText("חתימה על המסמך").assertCountEquals(0)
        shoot("01-gate")
        tap("קריאת המסמך")
        shoot("02-reading")
        tap("המשך לחתימה")
        compose.onNodeWithText("אישור וחתימה").assertIsNotEnabled()
        shoot("03-pad-empty")
        draw()
        shoot("04-pad")
        compose.onNodeWithText("אישור וחתימה").performClick()
        compose.waitForIdle()
        val png = (sent.single() as SignatureInput.Drawn).png
        assertTrue(png.size < 1_000_000)
        assertEquals(AndroidColor.WHITE, BitmapFactory.decodeByteArray(png, 0, png.size).getPixel(0, 0))
        compose.onNodeWithText("שמירה על פרטיות באירועים").assertExists()
    }

    @Test
    fun clearingWhileAFingerStillDrawsIsSafe() {
        val ink = SignatureInk()
        ink.startLine(0.1f, 0.1f)
        ink.clear()
        ink.extendLine(0.2f, 0.2f)
        assertTrue(!ink.hasInk)
    }

    @Test
    fun aFailedSaveKeepsTheDrawingAndOffersAWayOut() {
        saveError = SIGNATURE_SAVE_FAILED
        showGate()
        tap("קריאת המסמך")
        tap("המשך לחתימה")
        draw()
        tap("אישור וחתימה")
        shoot("05-save-failed")
        tap("ניסיון נוסף")
        compose.waitForIdle()
        assertEquals(2, sent.size)
        tap("המשך בלי לחתום כרגע")
        compose.onNodeWithText("שמירה על פרטיות באירועים").assertExists()
    }

    @Test
    fun aDocumentThatDoesNotLoadCanBePutAside() {
        opened = OpenedPdf.Failed
        showGate()
        tap("קריאת המסמך")
        shoot("06-load-failed")
        compose.onAllNodesWithText("המשך לחתימה").assertCountEquals(0)
        opened = OpenedPdf.Ready(SigningFixtures.Pages())
        tap("ניסיון נוסף")
        compose.onNodeWithText("המשך לחתימה").assertExists()
    }

    @Test
    fun aMessageIsReadToItsEndAndSignedWithAName() {
        signing = signing.signed("doc")
        showGate()
        compose.onAllNodesWithText("שם מלא לחתימה").assertCountEquals(0)
        shoot("07-message")
        compose.onNodeWithText("תמונות מאירוע", substring = true).performTouchInput { repeat(12) { swipe(bottomCenter, topCenter) } }
        compose.waitForIdle()
        compose.onNodeWithText("אישור וחתימה").performClick()
        compose.onNodeWithText("כתבו את שמכם המלא.").assertExists()
        assertTrue(sent.isEmpty())
        shoot("08-message-name")
        compose.onNode(hasSetTextAction()).performTextInput("נועה כהן")
        compose.onNodeWithText("אישור וחתימה").performClick()
        compose.waitForIdle()
        assertEquals(SignatureInput.Typed("נועה כהן"), sent.single())
    }

    @Test
    fun thePostponementIsAskedOnceAndThenIsGone() {
        showGate()
        tap("פעם אחת בלבד")
        compose.onNodeWithText("זו דחייה חד־פעמית.", substring = true).assertExists()
        shoot("09-postpone")
        compose.onNodeWithText("דחייה עד", substring = true).performClick()
        compose.waitForIdle()
        assertTrue(!signing.isOpen)
        signing = signing.copy(nowMs = SigningFixtures.now + POSTPONEMENT_MS).opened()
        compose.waitForIdle()
        compose.onAllNodesWithText("פעם אחת בלבד").assertCountEquals(0)
        compose.onNodeWithText("הדחייה החד־פעמית נוצלה", substring = true).assertExists()
        shoot("10-postpone-used")
    }

    @Test
    fun signingByChoiceCanBeLeft() {
        signing = SigningFixtures.gate.postponed(SigningFixtures.now).resumed()
        showGate()
        shoot("11-by-choice")
        tap("חזרה לאפליקציה")
        assertTrue(!signing.isOpen)
    }

    @Test
    fun aDocumentThatArrivesWaitsForTheOneBeingSigned() {
        signing = SigningState(nowMs = SigningFixtures.now).loaded(listOf(SigningFixtures.pdf)).opened()
        showGate()
        tap("קריאת המסמך")
        tap("המשך לחתימה")
        draw()
        signing = signing.loaded(listOf(SigningFixtures.message, SigningFixtures.pdf))
        compose.onNodeWithText("אישור וחתימה").performClick()
        compose.waitForIdle()
        assertEquals(1, sent.size)
        assertEquals(setOf("doc"), signing.signedIds)
    }

    private val mine = listOf(SigningFixtures.late, SigningFixtures.message, SigningFixtures.optional, SigningFixtures.signed)
    private var ui by mutableStateOf(GalleryFixtures.volunteer().copy(myDocuments = mine))

    private fun showMine() = show { MyDocumentsScreen(ui, actions, onReload = {}, onBack = {}) }

    @Test
    fun myDocumentsShowWhatWaitsAndWhatWasSigned() {
        showMine()
        shoot("12-my-documents")
        tap("הצהרת מתנדב")
        compose.onNodeWithText("החתימה שלך").assertExists()
        shoot("13-signed")
        compose.onAllNodesWithText("המשך לחתימה").assertCountEquals(0)
    }

    @Test
    fun afterSigningTheListComesBack() {
        showMine()
        tap("הנחיות לבדיקת ציוד חורף")
        compose.onNodeWithText("המשך לחתימה").assertExists()
        ui = ui.copy(myDocuments = mine.map { if (it.id == "opt") it.copy(signature = SigningFixtures.signed.signature) else it })
        compose.onNodeWithText("נחתמו").assertExists()
    }

    @Test
    fun viewingAsSomeoneElseCannotSign() {
        ui = ui.copy(impersonating = true)
        showMine()
        tap("הנחיות לבדיקת ציוד חורף")
        compose.onNodeWithText("בצפייה כמשתמש אחר אי אפשר לחתום.").assertExists()
        tap("פתיחת המסמך")
        compose.onAllNodesWithText("המשך לחתימה").assertCountEquals(0)
    }

    private val reports = SigningReports(
        requests = {
            listOf(
                SigningRequestSummary("doc", SigningFixtures.pdf.name, DOCUMENT_KIND, true, true, "2026-12-31", 42, 39, 3),
                SigningRequestSummary("msg", SigningFixtures.message.name, MESSAGE_KIND, true, true, "2099-01-10", 28, 20, 0),
            )
        },
        signers = {
            listOf("דנה לוי" to null, "איתי פרץ" to null, "מאיה שחר" to null, "נועם כהן" to "2026-12-30T06:15:00Z")
                .mapIndexed { index, (name, at) -> DocumentSigner("$index", name, "${200 + index}", at) }
        },
    )

    @Test
    fun managersSeeWhoDidNotSign() {
        show { AdminDocumentsScreen(onBack = {}, reports = reports) }
        shoot("14-requests")
        tap(SigningFixtures.pdf.name)
        compose.onNodeWithText("דנה לוי").assertExists()
        compose.onAllNodesWithText("נועם כהן").assertCountEquals(0)
        shoot("15-signers")
        tap("חתמו 1")
        compose.onNodeWithText("נועם כהן").assertExists()
    }

    @Test
    fun homeWhileTheSigningIsPostponed() {
        val postponed = SigningFixtures.gate.postponed(SigningFixtures.now)
        val app = AppModel()
        show { MainScreens(app, ui.copy(signing = postponed)) }
        compose.onNodeWithText("החתימה נדחתה עד 19:50").assertExists()
        shoot("16-home-postponed")
    }

    @Test
    fun theAccountMenu() {
        show { Column { AccountRows(GalleryFixtures.lead().copy(myDocuments = mine), AccountActions({}, {}, {}, {}, {}, {}, {})) } }
        shoot("17-menu")
    }
}

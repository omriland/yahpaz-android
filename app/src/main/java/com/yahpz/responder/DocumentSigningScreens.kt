package com.yahpz.responder

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yahpz.domain.POSTPONEMENT_MS
import com.yahpz.domain.POSTPONE_ONCE
import com.yahpz.domain.POSTPONE_TITLE
import com.yahpz.domain.POSTPONE_USED
import com.yahpz.domain.SIGNATURE_SAVE_FAILED
import com.yahpz.domain.SigningDocument
import com.yahpz.domain.SigningState
import com.yahpz.domain.TYPED_SIGNATURE_MAX
import com.yahpz.domain.TYPED_SIGNATURE_MISSING
import com.yahpz.domain.hasVisibleText
import com.yahpz.domain.postponedUntilClock
import com.yahpz.domain.signingMeta
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the signing screens ask of the app. */
class SigningActions(
    val openPdf: suspend (SigningDocument) -> OpenedPdf,
    /** What went wrong, or null. */
    val sign: suspend (SigningDocument, SignatureInput) -> String?,
    val signatureImage: suspend (path: String) -> Bitmap?,
) {
    companion object {
        fun of(controller: SigningController) = SigningActions(
            openPdf = { openPdf(DocumentsApi.pdfFile(it)) },
            sign = controller::sign,
            signatureImage = DocumentsApi::signatureImage,
        )
    }
}

/** The ways out of the screen that holds the app. */
class SigningExits(
    val postpone: () -> Unit,
    /** After a failure only. */
    val skip: (SigningDocument) -> Unit,
    val leave: () -> Unit,
    val signOut: () -> Unit,
)

private val READING_WIDTH = 640.dp
private val LOW_SCREEN = 480.dp
private const val CONFIRM_SIGNATURE = "אישור וחתימה"
private const val SKIP_FOR_NOW = "המשך בלי לחתום כרגע"
private const val TRY_AGAIN = "ניסיון נוסף"

// ---------- the screen that holds the app ----------

/** Over everything until the mandatory documents are signed or postponed. */
@Composable
fun SigningGateScreen(signing: SigningState, actions: SigningActions, exits: SigningExits) {
    val queue = signing.queue
    if (queue.isEmpty()) return
    // A document that arrives now waits its turn; it must not wipe a signature that is being drawn.
    var currentId by rememberSaveable { mutableStateOf("") }
    val document = queue.firstOrNull { it.id == currentId } ?: queue.first()
    SideEffect { currentId = document.id }
    BackHandler(enabled = signing.canLeave, onBack = exits.leave)
    BelowStatusBar(FieldTheme.navy) {
        key(document.id) {
            val head: @Composable () -> Unit = { GateHead(signing, queue.size) }
            val ways: @Composable () -> Unit = { GateExits(signing, exits) }
            if (document.isMessage) {
                MessageSigning(document, actions, onSkip = { exits.skip(document) }, head = head, exits = ways)
            } else {
                PdfSigning(document, actions, onClose = null, onSkip = { exits.skip(document) }) { step ->
                    GateDocument(document, step, head, ways)
                }
            }
        }
    }
}

@Composable
private fun GateHead(signing: SigningState, left: Int) {
    val total = signing.settledInRound + left
    val until = signing.postponedUntilMs
    val note = when {
        signing.canLeave && until != null -> "הדחייה נגמרת בשעה ${postponedUntilClock(until)}."
        signing.canLeave || signing.canPostpone -> "אחרי החתימה ממשיכים כרגיל."
        else -> POSTPONE_USED
    }
    Column(Modifier.fillMaxWidth().background(FieldTheme.navy)) {
        Readable(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
            Text(
                if (total > 1) "יש מסמכים שמחכים לחתימה שלך" else "יש מסמך שמחכה לחתימה שלך",
                style = TypeScale.display,
                color = FieldTheme.onNavy,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                if (total > 1) "${signing.settledInRound + 1} מתוך $total. $note" else note,
                style = TypeScale.body,
                color = FieldTheme.onNavy,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (total > 1) Steps(total, signing.settledInRound)
        }
        SheetEdge(Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun Steps(total: Int, done: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { step ->
            val fill = when {
                step < done -> FieldTheme.onNavy
                step == done -> FieldTheme.go
                else -> FieldTheme.navyRaised
            }
            Box(Modifier.weight(1f).height(6.dp).background(fill, CircleShape))
        }
    }
}

@Composable
private fun GateExits(signing: SigningState, exits: SigningExits) {
    var asksPostpone by rememberSaveable { mutableStateOf(false) }
    var asksSignOut by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (signing.canPostpone) PostponeButton(Modifier.weight(1f)) { asksPostpone = true }
        if (signing.canLeave) YzButton("חזרה לאפליקציה", exits.leave, Modifier.weight(1f), look = ButtonLook.OUTLINE)
        YzButton("יציאה מהחשבון", { asksSignOut = true }, Modifier.weight(1f), look = ButtonLook.TEXT)
    }
    if (asksPostpone && signing.canPostpone) PostponeSheet(onPostpone = exits.postpone, onDismiss = { asksPostpone = false })
    if (asksSignOut) SignOutDialog(onSignOut = exits.signOut, onDismiss = { asksSignOut = false })
}

/** Says on the button itself that there is only one. */
@Composable
private fun PostponeButton(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier
            .clip(shape)
            .border(1.5.dp, FieldTheme.strong, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(POSTPONE_TITLE, style = TypeScale.button, color = FieldTheme.accent, textAlign = TextAlign.Center)
        Text(POSTPONE_ONCE, style = TypeScale.micro, color = FieldTheme.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PostponeSheet(onPostpone: () -> Unit, onDismiss: () -> Unit) {
    AdaptiveBottomSheet(onDismissRequest = onDismiss) { PostponeQuestion(onPostpone, onDismiss) }
}

@Composable
internal fun PostponeQuestion(onPostpone: () -> Unit, onDismiss: () -> Unit) {
    val until = postponedUntilClock(rememberMinuteClock().toEpochMilli() + POSTPONEMENT_MS)
    SheetBody(title = "לדחות את החתימה בשעתיים?") {
        Row(
            Modifier.fillMaxWidth().background(FieldTheme.partialTint, RoundedCornerShape(16.dp)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(44.dp).background(FieldTheme.partialOnTint, CircleShape), contentAlignment = Alignment.Center) {
                Text("1", style = TypeScale.title, color = FieldTheme.partialTint)
            }
            Text("זו דחייה חד־פעמית.\nאי אפשר לדחות שוב.", style = TypeScale.bodyStrong, color = FieldTheme.partialOnTint)
        }
        Text(
            "בשעה $until המסך הזה יחזור, ואז צריך לחתום כדי להמשיך להשתמש באפליקציה.",
            style = TypeScale.body,
            color = FieldTheme.textSecondary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("לחתום עכשיו", onDismiss)
            GhostButton("דחייה עד $until", onPostpone)
        }
    }
}

@Composable
private fun GateDocument(document: SigningDocument, step: PdfStep, head: @Composable () -> Unit, exits: @Composable () -> Unit) {
    SigningPage(
        head = head,
        exits = exits,
        dock = {
            if (step.wasRead) {
                PrimaryButton("חתימה על המסמך", step.sign, icon = YzIcons.Edit)
            } else {
                PrimaryButton("קריאת המסמך", step.read, icon = YzIcons.Document)
            }
        },
    ) {
        DocumentTitle(document)
        FirstPage(step.pdf, step.read)
    }
}

@Composable
private fun DocumentTitle(document: SigningDocument) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(document.name, style = TypeScale.title, color = FieldTheme.textPrimary, modifier = Modifier.semantics { heading() })
        Text(signingMeta(document), style = TypeScale.meta, color = FieldTheme.textSecondary)
    }
}

/** The top of the first page, as a way in. */
@Composable
private fun FirstPage(pdf: OpenedPdf?, onRead: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(shape)
            .background(FieldTheme.sunken)
            .border(1.dp, FieldTheme.hairline, shape)
            .clickable(role = Role.Button, onClick = onRead)
            .semantics { contentDescription = "פתיחת המסמך" },
        contentAlignment = Alignment.Center,
    ) {
        when (pdf) {
            null -> CircularProgressIndicator(Modifier.size(28.dp), color = FieldTheme.accent, strokeWidth = 3.dp)
            is OpenedPdf.Ready -> PdfPage(pdf.pages, 0, constraints.maxWidth, "העמוד הראשון", Modifier.fillMaxSize(), crop = true)
            else -> Icon(YzIcons.Document, null, tint = FieldTheme.textMuted, modifier = Modifier.size(48.dp))
        }
    }
}

// ---------- a document: read, then sign ----------

private enum class PdfScreen { SUMMARY, READ, SIGN }

/** Where the person is with a document, for the page that comes before reading it. */
internal class PdfStep(val pdf: OpenedPdf?, val wasRead: Boolean, val read: () -> Unit, val sign: () -> Unit)

/**
 * Reading and signing a PDF. With a [summary] the way back leads to it; without one the document opens at once and
 * the way back is [onClose].
 */
@Composable
internal fun PdfSigning(
    document: SigningDocument,
    actions: SigningActions,
    onClose: (() -> Unit)?,
    onSkip: (() -> Unit)?,
    summary: (@Composable (PdfStep) -> Unit)? = null,
) {
    val first = if (summary == null) PdfScreen.READ else PdfScreen.SUMMARY
    var screen by rememberSaveable { mutableStateOf(first) }
    var wasRead by rememberSaveable { mutableStateOf(false) }
    val ink = rememberSaveable(saver = SignatureInk.Saver) { SignatureInk() }
    val load = rememberPdf(document, actions)
    fun back() = if (screen == first) onClose?.invoke() ?: Unit else screen = first
    BackHandler(enabled = screen != first || onClose != null, onBack = ::back)
    when (screen) {
        PdfScreen.SUMMARY -> summary?.invoke(PdfStep(load.pdf, wasRead, { screen = PdfScreen.READ }, { screen = PdfScreen.SIGN }))
        PdfScreen.READ -> {
            if (load.pdf is OpenedPdf.Ready) LaunchedEffect(Unit) { wasRead = true }
            PdfReading(document, load, onClose = ::back, onOpenedElsewhere = { wasRead = true }, onSkip = onSkip) {
                if (wasRead) ActionDock { Readable { PrimaryButton("המשך לחתימה", { screen = PdfScreen.SIGN }) } }
            }
        }
        PdfScreen.SIGN -> SignatureScreen(document, ink, actions, onBack = ::back, onSkip = onSkip)
    }
}

/** A document's file while it loads, and after. */
internal class PdfLoad(val pdf: OpenedPdf?, val retry: () -> Unit)

@Composable
internal fun rememberPdf(document: SigningDocument, actions: SigningActions): PdfLoad {
    var tries by remember { mutableIntStateOf(0) }
    var pdf by remember { mutableStateOf<OpenedPdf?>(null) }
    LaunchedEffect(tries) {
        pdf = null
        pdf = actions.openPdf(document)
    }
    DisposableEffect(pdf) {
        val shown = pdf
        onDispose { (shown as? OpenedPdf.Ready)?.pages?.close() }
    }
    return PdfLoad(pdf) { tries++ }
}

@Composable
internal fun PdfReading(
    document: SigningDocument,
    load: PdfLoad,
    onClose: () -> Unit,
    onOpenedElsewhere: () -> Unit = {},
    onSkip: (() -> Unit)? = null,
    dock: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    var noOtherApp by remember { mutableStateOf(false) }
    val pdf = load.pdf
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(
            document.name,
            sub = (pdf as? OpenedPdf.Ready)?.let { "${pagesLabel(it.pages.shapes.size)} · אפשר להגדיל בשתי אצבעות" },
            onBack = onClose,
            backLabel = "סגירה",
            backIcon = YzIcons.Close,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (pdf) {
                null -> Readable(Modifier.padding(horizontal = 16.dp)) { LoadingBlock("טוענים את המסמך…") }
                is OpenedPdf.Ready -> PdfReader(pdf.pages)
                is OpenedPdf.Unreadable -> Readable(Modifier.padding(horizontal = 16.dp)) {
                    EmptyState(
                        title = "אי אפשר להציג את המסמך כאן",
                        caption = if (noOtherApp) "לא נמצאה בטלפון אפליקציה שפותחת קובצי PDF." else "אפשר לפתוח אותו באפליקציה אחרת ואז לחזור לכאן.",
                        actionTitle = "פתיחה באפליקציה אחרת",
                        onAction = { if (openPdfElsewhere(context, pdf.file)) onOpenedElsewhere() else noOtherApp = true },
                    )
                }
                OpenedPdf.Failed -> Readable(Modifier.padding(horizontal = 16.dp)) {
                    EmptyState("טעינת המסמך נכשלה", caption = "בדקו את החיבור ונסו שוב.", actionTitle = TRY_AGAIN, onAction = load.retry)
                }
            }
        }
        val stuck = pdf == OpenedPdf.Failed || noOtherApp
        if (stuck && onSkip != null) {
            ActionDock { Readable { YzButton(SKIP_FOR_NOW, onSkip, Modifier.fillMaxWidth(), look = ButtonLook.TEXT) } }
        } else {
            dock()
        }
    }
}

private fun pagesLabel(pages: Int): String = if (pages == 1) "עמוד אחד" else "$pages עמודים"

@Composable
private fun SignatureScreen(document: SigningDocument, ink: SignatureInk, actions: SigningActions, onBack: () -> Unit, onSkip: (() -> Unit)?) {
    val save = rememberSignatureSave(document, actions)
    val confirm = { save.run(SignatureInput.Drawn(ink.toPng())) }
    val clear: @Composable () -> Unit = {
        YzButton("ניקוי החתימה", ink::clear, look = ButtonLook.TEXT, icon = YzIcons.Refresh, enabled = ink.hasInk && !save.busy)
    }
    val note: @Composable () -> Unit = {
        if (save.error != null) {
            NoteBox("${save.error} החתימה שציירתם עדיין כאן.", tone = NoteTone.BAD)
        } else {
            NoteBox("החתימה נשמרת עם השם, האו״ק והשעה. אי אפשר לשנות אותה אחר כך.")
        }
    }
    val buttons: @Composable () -> Unit = {
        PrimaryButton(if (save.error == null) CONFIRM_SIGNATURE else TRY_AGAIN, confirm, busy = save.busy, enabled = ink.hasInk)
        if (save.error != null && onSkip != null) YzButton(SKIP_FOR_NOW, onSkip, Modifier.fillMaxWidth(), look = ButtonLook.TEXT)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(FieldTheme.page)) {
        val low = maxHeight < LOW_SCREEN
        Column(Modifier.fillMaxSize()) {
            ScreenBar("חתימה", sub = document.name, onBack = onBack)
            if (low) {
                Row(Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SignaturePad(ink, enabled = !save.busy, Modifier.fillMaxHeight())
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        note()
                        clear()
                        buttons()
                    }
                }
            } else {
                Readable(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SignaturePad(ink, enabled = !save.busy, Modifier.fillMaxWidth())
                    clear()
                    note()
                }
                ActionDock { Readable { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() } } }
            }
        }
    }
}

// ---------- a message: read to its end, then sign with a name ----------

@Composable
internal fun MessageSigning(
    document: SigningDocument,
    actions: SigningActions,
    onSkip: (() -> Unit)?,
    head: @Composable () -> Unit,
    exits: (@Composable () -> Unit)? = null,
) {
    val scroll = rememberScrollState()
    var wasRead by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    val save = rememberSignatureSave(document, actions)
    LaunchedEffect(Unit) {
        snapshotFlow { scroll.maxValue != Int.MAX_VALUE && scroll.value >= scroll.maxValue - 1 }.first { it }
        wasRead = true
    }
    fun confirm() {
        nameError = TYPED_SIGNATURE_MISSING.takeUnless { hasVisibleText(name) }
        if (nameError == null) save.run(SignatureInput.Typed(name))
    }
    SigningPage(
        head = head,
        exits = exits,
        scroll = scroll,
        dock = {
            if (wasRead) {
                FormField(
                    label = "שם מלא לחתימה",
                    value = name,
                    onValueChange = {
                        name = it.take(TYPED_SIGNATURE_MAX)
                        nameError = null
                    },
                    error = nameError,
                    enabled = !save.busy,
                )
                save.error?.let { NoteBox(it, tone = NoteTone.BAD) }
                PrimaryButton(if (save.error == null) CONFIRM_SIGNATURE else TRY_AGAIN, ::confirm, busy = save.busy)
                if (save.error != null && onSkip != null) YzButton(SKIP_FOR_NOW, onSkip, Modifier.fillMaxWidth(), look = ButtonLook.TEXT)
            } else {
                ScrollCue()
            }
        },
    ) {
        DocumentTitle(document)
        MessageText(document.bodyText.orEmpty())
    }
}

@Composable
private fun ScrollCue() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(YzIcons.Down, null, tint = FieldTheme.accent, modifier = Modifier.size(20.dp))
        Text("גללו עד סוף ההודעה כדי לחתום", style = TypeScale.bodyStrong, color = FieldTheme.textPrimary)
    }
}

@Composable
internal fun MessageText(text: String) {
    Text(
        text,
        style = TypeScale.body,
        color = FieldTheme.textPrimary,
        modifier = Modifier.fillMaxWidth().background(FieldTheme.sunken, RoundedCornerShape(16.dp)).padding(16.dp),
    )
}

// ---------- shared ----------

/** What scrolls, and under it what can be done. On a low screen the ways out scroll too, so the text keeps its room. */
@Composable
private fun SigningPage(
    head: @Composable () -> Unit,
    dock: @Composable ColumnScope.() -> Unit,
    exits: (@Composable () -> Unit)?,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(FieldTheme.page)) {
        val low = maxHeight < LOW_SCREEN
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                head()
                Readable(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        content()
                        if (low) exits?.invoke()
                    }
                }
            }
            ActionDock {
                Readable {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        dock()
                        if (!low) exits?.invoke()
                    }
                }
            }
        }
    }
}

/** Keeps text and buttons at a comfortable width in the middle of a wide screen. */
@Composable
internal fun Readable(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth(), content = content)
    }
}

/** Saving one signature: whether it runs now, and what went wrong last. */
internal class SignatureSaving(val busy: Boolean, val error: String?, val run: (SignatureInput) -> Unit)

@Composable
private fun rememberSignatureSave(document: SigningDocument, actions: SigningActions): SignatureSaving {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    return SignatureSaving(busy, error) { input ->
        if (busy) return@SignatureSaving
        busy = true
        scope.launch {
            error = attemptSign { actions.sign(document, input) }
            busy = false
        }
    }
}

private suspend fun attemptSign(sign: suspend () -> String?): String? = try {
    sign()
} catch (error: kotlinx.coroutines.CancellationException) {
    throw error
} catch (_: Exception) {
    SIGNATURE_SAVE_FAILED
}

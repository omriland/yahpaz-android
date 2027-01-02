package com.yahpz.domain

import java.time.Instant
import java.time.ZoneId

/** The rules of signing documents, the same as the website's. Only the postponement is the app's own. */

const val MY_DOCUMENTS_TITLE = "המסמכים שלי"
const val ADMIN_DOCUMENTS_TITLE = "מסמכים לחתימה"
const val SIGNATURE_SAVED = "החתימה נשמרה"
const val SIGNATURE_ALREADY_THERE = "כבר קיימת חתימה שלכם"
const val SIGNATURE_SAVE_FAILED = "שמירת החתימה נכשלה. נסו שוב."
const val TYPED_SIGNATURE_MISSING = "כתבו את שמכם המלא."
const val VIEW_AS_CANNOT_SIGN = "בצפייה כמשתמש אחר אי אפשר לחתום."
const val TYPED_SIGNATURE_MAX = 200

const val DOCUMENT_KIND = "document"
const val MESSAGE_KIND = "message"
const val DRAWN_SIGNATURE = "drawn"
const val TYPED_SIGNATURE = "typed"
const val EVERYONE_AUDIENCE = "everyone"

/** A published request the person is asked to sign, with their own signature once there is one. */
data class SigningDocument(
    val id: String,
    val name: String,
    val kind: String,
    val storagePath: String? = null,
    val bodyText: String? = null,
    val mandatory: Boolean = true,
    val dueDate: String? = null,
    val audienceKind: String = EVERYONE_AUDIENCE,
    val signature: OwnSignature? = null,
) {
    val isMessage: Boolean get() = kind == MESSAGE_KIND
    val isSigned: Boolean get() = signature != null
}

data class OwnSignature(val signedAt: String, val kind: String, val text: String? = null, val storagePath: String? = null)

private fun Char.isInvisible(): Boolean = isWhitespace() || this in "\u180E\u200B\u200C\u200D\u2060\uFEFF"

/** A name made only of spaces and characters nobody can see is no signature; the server refuses it too. */
fun hasVisibleText(text: String): Boolean = text.any { !it.isInvisible() }

/** The whole last day, by Israel's calendar, is still on time. */
fun isSigningOverdue(dueDate: String?, now: Instant): Boolean =
    dueDate != null && israelToday(now.atZone(ZoneId.of("Asia/Jerusalem"))) > dueDate

/** "מסמך · חובה · תאריך אחרון: 05.01.2027" */
fun signingMeta(document: SigningDocument): String = listOfNotNull(
    if (document.isMessage) "הודעה" else "מסמך",
    if (document.mandatory) "חובה" else "רשות",
    document.dueDate?.let { "תאריך אחרון: ${formatDate(it)}" },
).joinToString(" · ")

/** Admins can read everybody's documents, so the list is narrowed here to the person's own. Unsigned ones come first. */
fun myDocuments(published: List<SigningDocument>, chosenIds: Set<String>, signatures: Map<String, OwnSignature>): List<SigningDocument> =
    published
        .filter { it.audienceKind == EVERYONE_AUDIENCE || it.id in chosenIds }
        .map { it.copy(signature = signatures[it.id]) }
        .sortedBy { it.isSigned }

fun waitingDocumentsLabel(waiting: Int): String = when (waiting) {
    0 -> "הכול נחתם"
    1 -> "מסמך אחד ממתין לחתימה"
    else -> "$waiting ממתינים לחתימה"
}

// ---------- the one postponement ----------

const val POSTPONE_TITLE = "דחייה בשעתיים"
const val POSTPONE_ONCE = "פעם אחת בלבד"
const val POSTPONE_USED = "הדחייה החד־פעמית נוצלה, וצריך לחתום כדי להמשיך."
const val POSTPONEMENT_MS = 2 * 60 * 60 * 1000L

/** When each document's single postponement ends, by document id. An entry that ended stays: it was used. */
typealias Postponements = Map<String, Long>

/** A clock that was set back must not stretch the two hours. */
private fun Postponements.isHolding(documentId: String, nowMs: Long): Boolean {
    val until = this[documentId] ?: return false
    return until - nowMs in 1..POSTPONEMENT_MS
}

fun Postponements.withPostponed(documents: List<SigningDocument>, nowMs: Long): Postponements =
    documents.filter { it.id !in this }.associate { it.id to nowMs + POSTPONEMENT_MS } + this

// ---------- what holds the app ----------

enum class SigningScreen {
    CLOSED,

    /** The app waits behind it. */
    REQUIRED,

    /** The person came back to it while a postponement still runs, and may leave. */
    BY_CHOICE,
}

/** What the phone knows about the person's mandatory documents. [pending] is null until the server answered once. */
data class SigningState(
    val pending: List<SigningDocument>? = null,
    val signedIds: Set<String> = emptySet(),
    /** Put off after a failure, until the next answer from the server. */
    val skippedIds: Set<String> = emptySet(),
    val postponements: Postponements = emptyMap(),
    val screen: SigningScreen = SigningScreen.CLOSED,
    /** How many were settled since the screen opened, for "1 מתוך 2". */
    val settledInRound: Int = 0,
    val nowMs: Long = 0,
) {
    private val unsettled: List<SigningDocument>
        get() = pending.orEmpty().filter { it.id !in signedIds && it.id !in skippedIds }

    /** What must be signed now. Those whose postponement was used come first. A list that never loaded locks nobody out. */
    val due: List<SigningDocument>
        get() = unsettled.filterNot { postponements.isHolding(it.id, nowMs) }.sortedBy { it.id !in postponements }

    private val postponed: List<SigningDocument> get() = unsettled.filter { postponements.isHolding(it.id, nowMs) }

    val postponedUntilMs: Long? get() = postponed.minOfOrNull { postponements.getValue(it.id) }

    val queue: List<SigningDocument>
        get() = when (screen) {
            SigningScreen.CLOSED -> emptyList()
            SigningScreen.REQUIRED -> due
            SigningScreen.BY_CHOICE -> due + postponed
        }

    val isOpen: Boolean get() = queue.isNotEmpty()

    /** One postponement covers everything that waits now, so it is offered only while none of it was used. */
    val canPostpone: Boolean get() = due.isNotEmpty() && due.none { it.id in postponements }

    val canLeave: Boolean get() = screen == SigningScreen.BY_CHOICE && due.isEmpty()

    /** A check that failed never drops what is known to be unsigned. */
    fun loaded(fetched: List<SigningDocument>?): SigningState =
        if (fetched == null) this else copy(pending = fetched, skippedIds = emptySet()).closedWhenEmpty()

    fun signed(documentId: String): SigningState = copy(signedIds = signedIds + documentId).settledOne()

    fun skipped(documentId: String): SigningState = copy(skippedIds = skippedIds + documentId).settledOne()

    fun postponed(nowMs: Long): SigningState =
        if (!canPostpone) this else copy(postponements = postponements.withPostponed(due, nowMs), nowMs = nowMs).closed()

    fun opened(): SigningState = if (due.isEmpty() || isOpen) this else copy(screen = SigningScreen.REQUIRED, settledInRound = 0)

    fun resumed(): SigningState = copy(screen = SigningScreen.BY_CHOICE, settledInRound = 0).closedWhenEmpty()

    fun left(): SigningState = if (canLeave) closed() else this

    private fun closed(): SigningState = copy(screen = SigningScreen.CLOSED, settledInRound = 0)

    private fun closedWhenEmpty(): SigningState = if (isOpen) this else closed()

    private fun settledOne(): SigningState = copy(settledInRound = settledInRound + 1).closedWhenEmpty()
}

/** "19:50" in Israel. */
fun postponedUntilClock(untilMs: Long): String = israelNowTime(Instant.ofEpochMilli(untilMs).atZone(ZoneId.of("Asia/Jerusalem")))

// ---------- managers ----------

data class SigningRequestSummary(
    val id: String,
    val name: String,
    val kind: String,
    val mandatory: Boolean,
    val published: Boolean,
    val dueDate: String?,
    val asked: Int,
    val signed: Int,
    val overdue: Int,
)

data class SigningTotals(val signed: Int, val missing: Int, val overdue: Int)

/** A draft asks nobody yet, so it isn't counted. */
fun signingTotals(requests: List<SigningRequestSummary>): SigningTotals {
    val published = requests.filter { it.published }
    return SigningTotals(
        signed = published.sumOf { it.signed },
        missing = published.sumOf { it.asked - it.signed },
        overdue = published.sumOf { it.overdue },
    )
}

data class DocumentSigner(val userId: String, val name: String, val callsign: String, val signedAt: String?)

enum class SignerFilter(val label: String) {
    MISSING("לא חתמו"),
    SIGNED("חתמו"),
    ALL("כולם"),
}

fun signersFor(signers: List<DocumentSigner>, filter: SignerFilter): List<DocumentSigner> = when (filter) {
    SignerFilter.MISSING -> signers.filter { it.signedAt == null }
    SignerFilter.SIGNED -> signers.filter { it.signedAt != null }
    SignerFilter.ALL -> signers
}

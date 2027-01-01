package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ADMIN_DOCUMENTS_TITLE
import com.yahpz.domain.DocumentSigner
import com.yahpz.domain.MESSAGE_KIND
import com.yahpz.domain.SignerFilter
import com.yahpz.domain.SigningRequestSummary
import com.yahpz.domain.StampTone
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.formatNumber
import com.yahpz.domain.isSigningOverdue
import com.yahpz.domain.signersFor
import com.yahpz.domain.signingTotals
import java.time.Instant

/** What managers see of the signing requests. Each call throws when it fails. */
class SigningReports(
    val requests: suspend () -> List<SigningRequestSummary> = DocumentsApi::requests,
    val signers: suspend (documentId: String) -> List<DocumentSigner> = DocumentsApi::signers,
)

/** Who signed and who did not. New requests are published on the website. */
@Composable
fun AdminDocumentsScreen(onBack: () -> Unit, reports: SigningReports = remember { SigningReports() }) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val load = rememberLoad(Unit) { reports.requests() }
    val open = load.value?.firstOrNull { it.id == openId }
    if (open != null) {
        BackHandler { openId = null }
        SignersScreen(open, reports, onBack = { openId = null })
        return
    }
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(ADMIN_DOCUMENTS_TITLE, sub = "מי חתם ומי עוד לא", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val requests = load.value
            when {
                requests == null -> LoadOrRetry(load)
                requests.isEmpty() -> EmptyState("עוד אין בקשות חתימה", caption = PUBLISHED_ON_WEBSITE)
                else -> {
                    Totals(requests)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHead("בקשות", count = requests.size)
                        RecordGroup { requests.forEach { request -> RequestRow(request) { openId = request.id } } }
                    }
                    NoteBox(PUBLISHED_ON_WEBSITE)
                }
            }
        }
    }
}

private const val PUBLISHED_ON_WEBSITE = "בקשה חדשה מפרסמים באתר."

@Composable
private fun Totals(requests: List<SigningRequestSummary>) {
    val totals = signingTotals(requests)
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("חתימות שהתקבלו" to totals.signed, "חתימות חסרות" to totals.missing, "באיחור" to totals.overdue).forEach { (label, count) ->
            Column(
                Modifier.weight(1f).fillMaxHeight().background(FieldTheme.sunken, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(formatNumber(count), style = TypeScale.title, color = if (label == "באיחור" && count > 0) FieldTheme.alert else FieldTheme.textPrimary)
                Text(label, style = TypeScale.meta, color = FieldTheme.textSecondary)
            }
        }
    }
}

@Composable
private fun RequestRow(request: SigningRequestSummary, onOpen: () -> Unit) {
    val meta = listOfNotNull(
        if (request.mandatory) "חובה" else "רשות",
        request.dueDate?.let { "עד ${formatDate(it)}" },
        signedOf(request.signed, request.asked),
    ).joinToString(" · ")
    RecordRow(
        title = request.name,
        meta = meta,
        onClick = onOpen,
        leading = { LeadIcon(kindIcon(request.kind == MESSAGE_KIND)) },
        below = {
            if (request.asked > 0) Meter(request.signed.toFloat() / request.asked, Modifier.padding(top = 6.dp))
        },
        trailing = {
            when {
                !request.published -> Stamp("טיוטה", StampTone.PENDING.ink)
                request.overdue > 0 -> Stamp("${request.overdue} באיחור", StampTone.ALERT.ink)
            }
        },
    )
}

private fun signedOf(signed: Int, asked: Int): String = "חתמו ${formatNumber(signed)} מתוך ${formatNumber(asked)}"

@Composable
private fun SignersScreen(request: SigningRequestSummary, reports: SigningReports, onBack: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(SignerFilter.MISSING) }
    val load = rememberLoad(request.id) { reports.signers(request.id) }
    val signers = load.value
    val late = request.published && isSigningOverdue(request.dueDate, Instant.now())
    val sub = listOfNotNull(
        signedOf(signers?.count { it.signedAt != null } ?: request.signed, signers?.size ?: request.asked),
        request.overdue.takeIf { it > 0 }?.let { "$it באיחור" },
    ).joinToString(" · ")
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(request.name, sub = sub, onBack = onBack)
        if (signers == null) {
            Column(Modifier.padding(horizontal = 16.dp)) { LoadOrRetry(load) }
            return@Column
        }
        ChipRow(edge = 16) {
            SignerFilter.entries.forEach { YzChip("${it.label} ${signersFor(signers, it).size}", filter == it, { filter = it }) }
        }
        val shown = signersFor(signers, filter)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)) {
            if (shown.isEmpty()) item { EmptyState(if (filter == SignerFilter.MISSING) "כולם חתמו" else "עוד אין חתימות") }
            items(shown, key = { it.userId }) { signer -> SignerRow(signer, late) }
        }
    }
}

@Composable
private fun SignerRow(signer: DocumentSigner, late: Boolean) {
    val signedAt = signer.signedAt
    RecordRow(
        title = signer.name,
        meta = listOfNotNull(
            "או״ק ${signer.callsign}".takeIf { signer.callsign.isNotBlank() },
            signedAt?.let { "נחתם ${formatDateTime(it)}" },
        ).joinToString(" · "),
        modifier = Modifier.fillMaxWidth(),
        leading = { Avatar(signer.name) },
        trailing = {
            when {
                signedAt != null -> Stamp("חתם", StampTone.DONE.ink)
                late -> Stamp("באיחור", StampTone.ALERT.ink)
                else -> Stamp("ממתין", StampTone.PENDING.ink)
            }
        },
    )
}

/** Something read from the server once, with another try after a failure. */
private class Load<T>(val value: T?, val failed: Boolean, val retry: () -> Unit)

@Composable
private fun <T : Any> rememberLoad(key: Any, read: suspend () -> T): Load<T> {
    var tries by remember(key) { mutableIntStateOf(0) }
    var value by remember(key) { mutableStateOf<T?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, tries) {
        failed = false
        value = attempt { read() }
        failed = value == null
    }
    return Load(value, failed) { tries++ }
}

@Composable
private fun LoadOrRetry(load: Load<*>) {
    if (load.failed) {
        EmptyState("טעינת הנתונים נכשלה", caption = "בדקו את החיבור ונסו שוב.", actionTitle = "ניסיון נוסף", onAction = load.retry)
    } else {
        LoadingBlock("טוענים…")
    }
}

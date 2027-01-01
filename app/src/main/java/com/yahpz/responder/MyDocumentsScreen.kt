package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.yahpz.domain.MY_DOCUMENTS_TITLE
import com.yahpz.domain.OwnSignature
import com.yahpz.domain.SigningDocument
import com.yahpz.domain.StampTone
import com.yahpz.domain.VIEW_AS_CANNOT_SIGN
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.isSigningOverdue
import com.yahpz.domain.signingMeta
import java.time.Instant

/** Everything the person was asked to sign: what still waits, and what they signed. */
@Composable
fun MyDocumentsScreen(ui: AppUiState, actions: SigningActions, onReload: () -> Unit, onBack: () -> Unit) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var opensToSign by rememberSaveable { mutableStateOf(false) }
    // Once signed, a document that was opened for signing gives way to the list.
    val open = ui.myDocuments?.firstOrNull { it.id == openId }?.takeUnless { opensToSign && it.isSigned }
    val close = { openId = null }
    if (open == null) {
        DocumentList(
            ui,
            onReload,
            onBack,
            onOpen = {
                openId = it.id
                opensToSign = !it.isSigned
            },
        )
        return
    }
    // Before the screens below, so their own way back comes first.
    BackHandler(onBack = close)
    when {
        open.signature != null || ui.impersonating -> ReadOnlyDocument(open, actions, close)
        open.isMessage -> MessageSigning(open, actions, onSkip = null, head = { ScreenBar(MY_DOCUMENTS_TITLE, onBack = close) })
        else -> PdfSigning(open, actions, onClose = close, onSkip = null)
    }
}

@Composable
private fun DocumentList(ui: AppUiState, onReload: () -> Unit, onBack: () -> Unit, onOpen: (SigningDocument) -> Unit) {
    val documents = ui.myDocuments
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(MY_DOCUMENTS_TITLE, onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            when {
                documents == null && ui.myDocumentsFailed ->
                    EmptyState("טעינת המסמכים נכשלה", caption = "בדקו את החיבור ונסו שוב.", actionTitle = "ניסיון נוסף", onAction = onReload)
                documents == null -> LoadingBlock("טוענים את המסמכים…")
                documents.isEmpty() -> EmptyState("אין מסמכים", caption = "כשתתבקשו לחתום, הבקשה תופיע כאן.")
                else -> {
                    val (signed, waiting) = documents.partition { it.isSigned }
                    DocumentGroup("ממתינים לחתימה", waiting, onOpen)
                    DocumentGroup("נחתמו", signed, onOpen)
                }
            }
        }
    }
}

@Composable
private fun DocumentGroup(title: String, documents: List<SigningDocument>, onOpen: (SigningDocument) -> Unit) {
    if (documents.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title, count = documents.size)
        RecordGroup {
            documents.forEach { document ->
                val signature = document.signature
                RecordRow(
                    title = document.name,
                    meta = signature?.let { "נחתם ${formatDateTime(it.signedAt)}" } ?: signingMeta(document),
                    onClick = { onOpen(document) },
                    leading = { LeadIcon(kindIcon(document.isMessage), tone = if (signature == null) IconTone.ACCENT else IconTone.QUIET) },
                    trailing = { DocumentStamp(document) },
                )
            }
        }
    }
}

internal fun kindIcon(isMessage: Boolean) = if (isMessage) YzIcons.Chat else YzIcons.Document

@Composable
private fun DocumentStamp(document: SigningDocument) = when {
    document.isSigned -> Stamp("נחתם", StampTone.DONE.ink)
    document.mandatory && isSigningOverdue(document.dueDate, Instant.now()) -> Stamp("באיחור", StampTone.ALERT.ink)
    else -> Stamp("לחתימה", StampTone.PENDING.ink)
}

/** A signed document with the person's own signature, or one that can't be signed while viewing as somebody else. */
@Composable
private fun ReadOnlyDocument(document: SigningDocument, actions: SigningActions, onBack: () -> Unit) {
    var reading by rememberSaveable { mutableStateOf(false) }
    if (reading) {
        BackHandler { reading = false }
        PdfReading(document, rememberPdf(document, actions), onClose = { reading = false })
        return
    }
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(document.name, sub = signingMeta(document), onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val signature = document.signature
            if (signature == null) NoteBox(VIEW_AS_CANNOT_SIGN) else SignedWith(signature, actions)
            if (document.isMessage) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHead("ההודעה")
                    MessageText(document.bodyText.orEmpty())
                }
            }
        }
        if (!document.isMessage) ActionDock { GhostButton("פתיחת המסמך", { reading = true }, icon = YzIcons.Document) }
    }
}

@Composable
private fun SignedWith(signature: OwnSignature, actions: SigningActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Stamp("נחתם", StampTone.DONE.ink)
        Text(formatDateTime(signature.signedAt), style = TypeScale.body, color = FieldTheme.textPrimary)
    }
    val typedName = signature.text
    val imagePath = signature.storagePath
    if (typedName != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHead("השם שנחתם")
            Text(typedName, style = TypeScale.rowTitle, color = FieldTheme.textPrimary, modifier = Modifier.padding(horizontal = 4.dp))
        }
    } else if (imagePath != null) {
        val image by produceState<ImageBitmap?>(null, imagePath) { value = actions.signatureImage(imagePath)?.asImageBitmap() }
        // The date above stands on its own when the picture can't be fetched.
        image?.let { SignaturePicture(it) }
    }
}

@Composable
private fun SignaturePicture(image: ImageBitmap) {
    val shape = RoundedCornerShape(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("החתימה שלך")
        Box(Modifier.fillMaxWidth().clip(shape).background(Color.White).border(1.dp, FieldTheme.hairline, shape), contentAlignment = Alignment.Center) {
            Image(image, contentDescription = "החתימה שלך", modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp))
        }
    }
}

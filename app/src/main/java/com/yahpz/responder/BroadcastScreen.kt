package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yahpz.domain.BROADCAST_LOADING_RECIPIENTS
import com.yahpz.domain.BROADCAST_LOAD_FAILED
import com.yahpz.domain.BROADCAST_LOG_EMPTY
import com.yahpz.domain.BROADCAST_TITLE
import com.yahpz.domain.BroadcastAudience
import com.yahpz.domain.BroadcastChannel
import com.yahpz.domain.BroadcastDraft
import com.yahpz.domain.BroadcastDraftErrors
import com.yahpz.domain.BroadcastLogEntry
import com.yahpz.domain.broadcastAudienceLabel
import com.yahpz.domain.broadcastChannelLabel
import com.yahpz.domain.broadcastPreviewCaption
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.needsBroadcastSubject
import com.yahpz.domain.previewUnitBroadcast
import com.yahpz.domain.validateBroadcastDraft
import kotlinx.coroutines.launch

/**
 * תפוצה: pick a channel and an audience, see how many are reachable, send through the
 * `unit-broadcast` edge function. Push is added server-side for anyone with the app.
 */
@Composable
fun BroadcastScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var channel by remember { mutableStateOf(BroadcastChannel.BOTH) }
    var audience by remember { mutableStateOf(BroadcastAudience.ALL) }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(BroadcastDraftErrors()) }
    var formError by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.broadcastCandidates.isEmpty()) app.reloadBroadcast()
    }

    val preview = remember(ui.broadcastCandidates, channel, audience) {
        previewUnitBroadcast(ui.broadcastCandidates, channel, audience)
    }

    val send = send@{
            val draft = BroadcastDraft(
                channel = channel,
                audience = audience,
                subject = subject,
                body = body,
            )
            val next = validateBroadcastDraft(draft)
            errors = next
            if (!next.isEmpty) {
                formError = next.firstMessage
                return@send
            }
            formError = null
            scope.launch {
                sending = true
                val error = app.sendBroadcast(draft)
                sending = false
                formError = error
                if (error == null) {
                    subject = ""
                    body = ""
                }
            }
    }
    val ready = ui.broadcastCandidates.isNotEmpty()

    Column(Modifier.fillMaxSize().background(FieldTheme.page).imePadding()) {
        ScreenBar(BROADCAST_TITLE, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when {
                ui.broadcastFailed && !ready -> EmptyState(
                    title = BROADCAST_LOAD_FAILED,
                    actionTitle = "ניסיון נוסף",
                    onAction = { scope.launch { app.reloadBroadcast() } },
                )
                !ready -> LoadingBlock(BROADCAST_LOADING_RECIPIENTS)
                else -> {
                    ChipChoice(
                        "קהל",
                        BroadcastAudience.entries,
                        audience,
                        ::broadcastAudienceLabel,
                    ) { audience = it }
                    ChipChoice("ערוץ", BroadcastChannel.entries, channel, ::broadcastChannelLabel) { channel = it }
                    if (needsBroadcastSubject(channel)) {
                        FormField("נושא", subject, { subject = it }, placeholder = "נושא ההודעה", error = errors.subject)
                    }
                    FormArea("תוכן ההודעה", body, { body = it }, minHeight = 140, error = errors.body)
                    BroadcastLog(ui.broadcastLog)
                }
            }
        }
        if (ready) {
            ActionDock(summary = broadcastPreviewCaption(preview, channel, audience)) {
                formError?.let { NoteBox(it, tone = NoteTone.BAD) }
                PrimaryButton(
                    title = "שליחת התפוצה",
                    busy = sending,
                    enabled = preview.canSend && !sending,
                    icon = YzIcons.Send,
                    large = true,
                    onClick = send,
                )
            }
        }
    }
}

@Composable
private fun <T> ChipChoice(label: String, options: List<T>, selected: T, labelOf: (T) -> String, onSelect: (T) -> Unit) {
    FieldFrame(label) {
        ChipRow {
            options.forEach { YzChip(labelOf(it), selected = it == selected, onClick = { onSelect(it) }, role = Role.RadioButton) }
        }
    }
}

@Composable
private fun BroadcastLog(entries: List<BroadcastLogEntry>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("תפוצות אחרונות")
        RecordGroup {
            if (entries.isEmpty()) EmptyLine(BROADCAST_LOG_EMPTY)
            entries.forEach { entry ->
                RecordRow(
                    title = entry.subject.ifEmpty { entry.body.take(60) },
                    meta = entry.summary,
                    topAligned = true,
                    leading = { LeadIcon(YzIcons.Megaphone) },
                    below = {
                        Text(
                            listOf(formatDateTime(entry.createdAt), entry.senderDisplay).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = TypeScale.meta,
                            color = FieldTheme.textMuted,
                        )
                    },
                )
            }
        }
    }
}

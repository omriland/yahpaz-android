package com.yahpz.responder

import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.yahpz.domain.AppRole
import com.yahpz.domain.IMPERSONATION_EMPTY
import com.yahpz.domain.IMPERSONATION_HINT
import com.yahpz.domain.IMPERSONATION_LOAD_FAILED
import com.yahpz.domain.PREVIEWABLE_ROLES
import com.yahpz.domain.ROLE_PREVIEW_HINT
import com.yahpz.domain.STOP_IMPERSONATION_LABEL
import com.yahpz.domain.STOP_ROLE_PREVIEW_LABEL
import com.yahpz.domain.USERS_SEARCH_PLACEHOLDER
import com.yahpz.domain.VIEW_AS_ROLE_LABEL
import com.yahpz.domain.VIEW_AS_USER_LABEL
import com.yahpz.domain.fieldsMatchQuery
import com.yahpz.domain.impersonationBannerText
import com.yahpz.domain.parseRolePreviewRole
import com.yahpz.domain.rolePreviewBannerText
import com.yahpz.domain.rolePreviewLabel
import kotlinx.coroutines.launch

/** What the line over the app says while someone looks through another person's eyes, and how to stop. */
class ViewAsBanner(val text: String, val stopLabel: String, val onStop: () -> Unit)

/** Whether [viewAsBanner] has something to say. */
internal val AppUiState.showsViewAsBanner: Boolean
    get() = (impersonating && impersonationName != null) || parseRolePreviewRole(previewRole) != null

fun viewAsBanner(app: AppModel, ui: AppUiState): ViewAsBanner? {
    val preview = parseRolePreviewRole(ui.previewRole)
    return when {
        ui.impersonating && ui.impersonationName != null -> ViewAsBanner(
            impersonationBannerText(ui.impersonationName, ui.impersonationCallsign.orEmpty()),
            STOP_IMPERSONATION_LABEL,
            app::stopImpersonation,
        )
        preview != null -> ViewAsBanner(rolePreviewBannerText(preview), STOP_ROLE_PREVIEW_LABEL, app::stopRolePreview)
        else -> null
    }
}

@Composable
fun RolePreviewSheet(onClose: () -> Unit, onPick: (AppRole) -> Unit) {
    var selected by remember { mutableStateOf(AppRole.RESPONDER) }
    AdaptiveBottomSheet(onDismissRequest = onClose) {
        SheetBody(VIEW_AS_ROLE_LABEL, sub = ROLE_PREVIEW_HINT) {
            RecordGroup {
                PREVIEWABLE_ROLES.forEach { role ->
                    ChoiceRow(rolePreviewLabel(role), selected = selected == role, onClick = { selected = role })
                }
            }
            PrimaryButton("המשך כ־${rolePreviewLabel(selected)}", { onPick(selected) }, large = true)
            YzButton("ביטול", onClose, Modifier.fillMaxWidth(), look = ButtonLook.TEXT)
        }
    }
}

@Composable
fun ImpersonationSheet(
    actorUserId: String,
    onClose: () -> Unit,
    onConfirm: suspend (String) -> String?,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<AdminUserListItem>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(actorUserId) {
        loadError = null
        candidates = null
        runCatching { YahpazAPI.fetchImpersonationCandidates(actorUserId) }
            .onSuccess { candidates = it }
            .onFailure { loadError = IMPERSONATION_LOAD_FAILED }
    }

    val filtered = remember(candidates, query) {
        val rows = candidates.orEmpty()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) rows
        else rows.filter { fieldsMatchQuery(listOf(it.fullName, it.callsign, it.email), trimmed) }
    }
    val selected = filtered.firstOrNull { it.id == selectedId }

    fun confirm(id: String) {
        scope.launch {
            busy = true
            actionError = onConfirm(id)
            busy = false
            if (actionError == null) onClose()
        }
    }
    AdaptiveBottomSheet(onDismissRequest = { if (!busy) onClose() }) {
        SheetBody(VIEW_AS_USER_LABEL, sub = IMPERSONATION_HINT) {
            SearchField(query, { query = it }, USERS_SEARCH_PLACEHOLDER)
            loadError?.let { NoteBox(it, tone = NoteTone.BAD) }
            if (candidates == null && loadError == null) LoadingBlock("טוען…")
            if (candidates != null) {
                RecordGroup {
                    if (filtered.isEmpty()) EmptyLine(IMPERSONATION_EMPTY)
                    filtered.forEach { row ->
                        ChoiceRow(
                            title = row.fullName,
                            caption = "או״ק ${row.callsign} · ${row.email}",
                            selected = row.id == selectedId,
                            onClick = { selectedId = row.id },
                        )
                    }
                }
            }
            actionError?.let { NoteBox(it, tone = NoteTone.BAD) }
            PrimaryButton(
                title = if (selected != null) "המשך כ־${selected.fullName}" else "המשך",
                onClick = { selected?.let { confirm(it.id) } },
                busy = busy,
                enabled = selected != null && !busy,
                large = true,
            )
            YzButton("ביטול", onClose, Modifier.fillMaxWidth(), look = ButtonLook.TEXT, enabled = !busy)
        }
    }
}

@Composable
private fun ChoiceRow(title: String, selected: Boolean, onClick: () -> Unit, caption: String? = null) = RecordRow(
    title = title,
    modifier = Modifier.semantics {
        this.selected = selected
        role = Role.RadioButton
    },
    meta = caption,
    onClick = onClick,
    leading = { RadioMark(selected) },
)

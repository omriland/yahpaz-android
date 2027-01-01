package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ADMIN_DOCUMENTS_TITLE
import com.yahpz.domain.MY_DOCUMENTS_TITLE
import com.yahpz.domain.PROFILE_KM_TITLE
import com.yahpz.domain.SUPPORT_WHATSAPP_DISPLAY
import com.yahpz.domain.SUPPORT_WHATSAPP_FOOTER
import com.yahpz.domain.VIEW_AS_ROLE_LABEL
import com.yahpz.domain.VIEW_AS_USER_LABEL
import com.yahpz.domain.canStartImpersonation
import com.yahpz.domain.canStartRolePreview
import com.yahpz.domain.mobileNavEntries
import com.yahpz.domain.parseRolePreviewRole
import com.yahpz.domain.waitingDocumentsLabel

class AccountActions(
    val openTool: (ToolsDestination) -> Unit,
    val openShifts: () -> Unit,
    val feedback: () -> Unit,
    val support: () -> Unit,
    val viewAsUser: () -> Unit,
    val viewAsRole: () -> Unit,
    val privacy: () -> Unit,
)

/** Behind the person's initials: their own things first, then help, then management. */
@Composable
fun AccountSheet(ui: AppUiState, actions: AccountActions, onDismiss: () -> Unit) {
    val callsign = ui.profile?.callsign.orEmpty()
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title = ui.profile?.fullName.orEmpty(), sub = "או״ק $callsign".takeIf { callsign.isNotBlank() }) {
            AccountRows(ui, actions)
        }
    }
}

@Composable
internal fun AccountRows(ui: AppUiState, actions: AccountActions) {
    val views = remember(ui.roles) { mobileNavEntries(ui.roles).map { it.view }.toSet() }
    val canViewAsUser = canStartImpersonation(ui.actualRoles, ui.impersonating)
    val canViewAsRole = canStartRolePreview(
        actualRoles = ui.actualRoles,
        impersonating = ui.impersonating,
        previewing = parseRolePreviewRole(ui.previewRole) != null,
    )
    RecordGroup {
        RecordRow(
            title = MY_DOCUMENTS_TITLE,
            meta = ui.myDocuments?.let { if (it.isEmpty()) null else waitingDocumentsLabel(ui.documentsToSign) },
            onClick = { actions.openTool(ToolsDestination.MY_DOCUMENTS) },
            leading = { LeadIcon(YzIcons.Document) },
            trailing = if (ui.documentsToSign > 0) {
                { WaitingDot(ui.documentsToSign, Modifier) }
            } else {
                null
            },
        )
        if (ui.canRespond) MoreRow(PROFILE_KM_TITLE, YzIcons.Gauge) { actions.openTool(ToolsDestination.MY_KM) }
        if ("my_shifts" in views) {
            MoreRow(if ("shifts" in views) "משמרות" else "המשמרות שלי", YzIcons.Shifts, onClick = actions.openShifts)
        }
        if ("reports" in views) MoreRow("דוחות וסטטיסטיקות", YzIcons.Chart) { actions.openTool(ToolsDestination.REPORT_CATALOG) }
        MoreRow("מפה", YzIcons.Map) { actions.openTool(ToolsDestination.MAP) }
        MoreRow("פרופיל ורכבים", YzIcons.Car) { actions.openTool(ToolsDestination.PROFILE) }
    }
    MoreSection("עזרה ומשוב") {
        MoreRow(SUPPORT_WHATSAPP_FOOTER, YzIcons.WhatsApp, SUPPORT_WHATSAPP_DISPLAY, onClick = actions.support)
        MoreRow("משוב או הודעה על תקלה", YzIcons.Chat, onClick = actions.feedback)
        MoreRow("מדיניות פרטיות", YzIcons.Shield, onClick = actions.privacy)
    }
    if ("users" in views || canViewAsUser || canViewAsRole) {
        MoreSection("ניהול") {
            if ("users" in views) MoreRow("משתמשים", YzIcons.People) { actions.openTool(ToolsDestination.ADMIN_USERS) }
            if ("users" in views) MoreRow(ADMIN_DOCUMENTS_TITLE, YzIcons.Document, "מי חתם ומי עוד לא") { actions.openTool(ToolsDestination.ADMIN_DOCUMENTS) }
            if ("lists" in views) MoreRow("רשימות", YzIcons.Lists, "כבישים, סוגי אירוע, שלוחות") { actions.openTool(ToolsDestination.CLOSED_LISTS) }
            if ("fuel" in views) MoreRow("ניהול דלק", YzIcons.Fuel) { actions.openTool(ToolsDestination.FUEL_QUARTER) }
            if ("broadcast" in views) MoreRow("תפוצה", YzIcons.Megaphone) { actions.openTool(ToolsDestination.BROADCAST) }
            if (canViewAsUser) MoreRow(VIEW_AS_USER_LABEL, YzIcons.Eye, "לבדיקה ולתמיכה", onClick = actions.viewAsUser)
            if (canViewAsRole) MoreRow(VIEW_AS_ROLE_LABEL, YzIcons.Swap, onClick = actions.viewAsRole)
        }
    }
    VersionLine()
}

@Composable
private fun MoreSection(title: String, rows: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title)
        RecordGroup { rows() }
    }
}

@Composable
private fun MoreRow(title: String, icon: ImageVector, meta: String? = null, onClick: () -> Unit) = RecordRow(
    title = title,
    meta = meta,
    onClick = onClick,
    leading = { LeadIcon(icon) },
)

@Composable
fun VersionLine(color: Color = FieldTheme.textMuted) {
    Text(
        "אבן דרך · גרסה ${BuildConfig.VERSION_NAME}",
        style = TypeScale.micro,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

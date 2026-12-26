package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yahpz.domain.COCKPIT_CAPTION
import com.yahpz.domain.COCKPIT_TITLE
import com.yahpz.domain.PROFILE_KM_TITLE
import com.yahpz.domain.SUPPORT_WHATSAPP_DISPLAY
import com.yahpz.domain.SUPPORT_WHATSAPP_FOOTER
import com.yahpz.domain.VIEW_AS_ROLE_LABEL
import com.yahpz.domain.VIEW_AS_USER_LABEL
import com.yahpz.domain.canStartImpersonation
import com.yahpz.domain.canStartRolePreview
import com.yahpz.domain.mobileNavEntries
import com.yahpz.domain.parseRolePreviewRole

class MoreActions(
    val open: (ToolsDestination) -> Unit,
    val feedback: () -> Unit,
    val support: () -> Unit,
    val viewAsUser: () -> Unit,
    val viewAsRole: () -> Unit,
    val privacy: () -> Unit,
)

/** Everything that is not on the bar, by what it is for. */
@Composable
fun MoreScreen(ui: AppUiState, actions: MoreActions, header: @Composable () -> Unit) {
    val views = remember(ui.roles) { mobileNavEntries(ui.roles).map { it.view }.toSet() }
    val canViewAsUser = canStartImpersonation(ui.actualRoles, ui.impersonating)
    val canViewAsRole = canStartRolePreview(
        actualRoles = ui.actualRoles,
        impersonating = ui.impersonating,
        previewing = parseRolePreviewRole(ui.previewRole) != null,
    )
    AdaptiveContentFrame(currentAdaptiveLayout()) {
        Column(Modifier.fillMaxSize().background(FieldTheme.page).verticalScroll(rememberScrollState())) {
            header()
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                MoreSection("כלים") {
                    if ("cockpit" in views) MoreRow(COCKPIT_TITLE, YzIcons.Cockpit, COCKPIT_CAPTION) { actions.open(ToolsDestination.COCKPIT) }
                    MoreRow("מפה", YzIcons.Map) { actions.open(ToolsDestination.MAP) }
                    if ("reports" in views) MoreRow("דוחות וסטטיסטיקות", YzIcons.Chart) { actions.open(ToolsDestination.REPORT_CATALOG) }
                    if (ui.canRespond) MoreRow(PROFILE_KM_TITLE, YzIcons.Gauge, "לפי רבעון ולפי חודש") { actions.open(ToolsDestination.MY_KM) }
                }
                MoreSection("עזרה") {
                    MoreRow(SUPPORT_WHATSAPP_FOOTER, YzIcons.WhatsApp, SUPPORT_WHATSAPP_DISPLAY, onClick = actions.support)
                    MoreRow("משוב או הודעה על תקלה", YzIcons.Chat, onClick = actions.feedback)
                    MoreRow("מדיניות פרטיות", YzIcons.Shield, onClick = actions.privacy)
                }
                if ("users" in views || canViewAsUser || canViewAsRole) {
                    MoreSection("ניהול") {
                        if ("users" in views) MoreRow("משתמשים", YzIcons.People) { actions.open(ToolsDestination.ADMIN_USERS) }
                        if ("lists" in views) MoreRow("רשימות", YzIcons.Lists, "כבישים, סוגי אירוע, שלוחות") { actions.open(ToolsDestination.CLOSED_LISTS) }
                        if ("fuel" in views) MoreRow("ניהול דלק", YzIcons.Fuel) { actions.open(ToolsDestination.FUEL_QUARTER) }
                        if ("broadcast" in views) MoreRow("תפוצה", YzIcons.Megaphone) { actions.open(ToolsDestination.BROADCAST) }
                        if (canViewAsUser) MoreRow(VIEW_AS_USER_LABEL, YzIcons.Eye, "לבדיקה ולתמיכה", onClick = actions.viewAsUser)
                        if (canViewAsRole) MoreRow(VIEW_AS_ROLE_LABEL, YzIcons.Swap, onClick = actions.viewAsRole)
                    }
                }
                VersionLine()
            }
        }
    }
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

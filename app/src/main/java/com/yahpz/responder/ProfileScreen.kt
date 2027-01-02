package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yahpz.domain.PROFILE_KM_TITLE
import com.yahpz.domain.formatNumber
import com.yahpz.domain.formatPhone
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.managesUnit
import com.yahpz.domain.responderCardShowsLeadKm
import com.yahpz.domain.roleLabels

private const val SIGN_OUT_LABEL = "יציאה מהחשבון"

/** The person's own page: who they are, availability, kilometres, cars, and how the app looks. */
@Composable
fun ProfileScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    var asksSignOut by remember { mutableStateOf(false) }
    val km = rememberOwnKm(ui.userId, enabled = ui.canRespond)

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar("פרופיל", onBack = onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ui.profile?.let { profile ->
                ProfileHead(profile, ui.roles)
                AvailabilityBlock(profile, locked = ui.impersonating, save = app::saveAvailability)
            }
            if (ui.canRespond) MyKmRow(km) { app.setToolsDestination(ToolsDestination.MY_KM) }
            VehiclesSection(app, ui)
            ui.profile?.let { profile -> ProfileFacts(profile, showsKm = responderCardShowsLeadKm(managesUnit(ui.roles))) }
            AppearanceSection()
            RecordGroup {
                RecordRow(
                    title = "מדיניות פרטיות",
                    onClick = app::openPrivacy,
                    leading = { LeadIcon(YzIcons.Shield) },
                )
            }
            GhostButton(SIGN_OUT_LABEL, { asksSignOut = true }, icon = YzIcons.Logout)
            VersionLine()
        }
    }
    if (asksSignOut) {
        SignOutDialog(
            onSignOut = {
                asksSignOut = false
                app.signOut()
            },
            onDismiss = { asksSignOut = false },
        )
    }
}

@Composable
internal fun SignOutDialog(onSignOut: () -> Unit, onDismiss: () -> Unit) = ConfirmDialog(
    title = "לצאת מהחשבון?",
    text = "כדי לחזור תצטרכו להזין שוב דוא״ל וסיסמה.",
    confirmTitle = "יציאה",
    onConfirm = onSignOut,
    onDismiss = onDismiss,
)

@Composable
private fun ProfileHead(profile: ProfileRecord, roles: List<String>) {
    Row(
        Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Avatar(profile.fullName, large = true, navy = true)
        Column {
            Text(profile.fullName, style = TypeScale.title, color = FieldTheme.textPrimary, modifier = Modifier.semantics { heading() })
            Text(
                listOfNotNull(
                    profile.callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" },
                    roleLabels(roles).joinToString(", ").takeIf { it.isNotEmpty() },
                ).joinToString(" · "),
                style = TypeScale.meta,
                color = FieldTheme.textSecondary,
            )
        }
    }
}

@Composable
private fun MyKmRow(km: OwnKm, onOpen: () -> Unit) {
    val quarter = currentQuarter(israelTodayDate())
    val thisQuarter = km.breakdown?.quarters?.firstOrNull { it.label == quarter.label }?.km ?: 0.0
    RecordGroup {
        RecordRow(
            title = PROFILE_KM_TITLE,
            meta = when {
                km.failed -> "לפי רבעון ולפי חודש"
                km.breakdown == null -> "טוען ק״מ…"
                else -> "${formatNumber(thisQuarter)} ק״מ ברבעון הזה"
            },
            onClick = onOpen,
            leading = { LeadIcon(YzIcons.Route) },
        )
    }
}

@Composable
private fun ProfileFacts(profile: ProfileRecord, showsKm: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("פרטים")
        RecordGroup {
            Column(Modifier.padding(horizontal = 4.dp)) {
                LedgerRow("דוא״ל", profile.email)
                LedgerRow("טלפון", profile.phone?.let(::formatPhone).orEmpty())
                LedgerRow("אירועים", profile.eventCount.toString())
                if (showsKm) LedgerRow("קילומטרים", formatNumber(profile.km))
            }
        }
    }
}

@Composable
private fun AppearanceSection() {
    val context = LocalContext.current
    val choices = listOf(AppearanceChoice.DEVICE to "לפי המכשיר", AppearanceChoice.DAY to "יום", AppearanceChoice.NIGHT to "לילה")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHead("מראה")
        Segmented(
            choices.map { it.second },
            selected = choices.indexOfFirst { it.first == AppearancePrefs.choice },
            onSelect = { AppearancePrefs.save(context, choices[it].first) },
        )
    }
}

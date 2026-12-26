package com.yahpz.responder

import com.yahpz.domain.formatPhone
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.yahpz.domain.CONTACTS_EMPTY_TITLE
import com.yahpz.domain.CONTACTS_FAILED_TITLE
import com.yahpz.domain.CONTACTS_NO_RESULTS_TITLE
import com.yahpz.domain.CONTACTS_SEARCH_PLACEHOLDER
import com.yahpz.domain.StampTone
import com.yahpz.domain.filterContacts
import com.yahpz.domain.telHref
import com.yahpz.domain.whatsAppHref
import kotlinx.coroutines.launch

private const val ON_MY_SHIFT_TITLE = "במשמרת שלי"
private const val WHOLE_UNIT_TITLE = "כל היחידה"

@Composable
fun ContactsScreen(app: AppModel, ui: AppUiState, header: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.contacts.isEmpty()) app.reloadContacts()
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                app.reloadContacts()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().background(FieldTheme.page),
    ) {
        AdaptiveContentFrame(currentAdaptiveLayout()) {
            ContactsContent(
                ui = ui,
                header = header,
                onReload = { scope.launch { app.reloadContacts() } },
                showToast = app::showToast,
            )
        }
    }
}

@Composable
internal fun ContactsContent(
    ui: AppUiState,
    header: @Composable () -> Unit,
    onReload: () -> Unit,
    showToast: (String, StampTone) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var opened by remember { mutableStateOf<UnitContact?>(null) }
    val shown = filterContacts(ui.contacts, query) { it.searchFields }
    val shiftMates = remember(ui.contacts, ui.shifts, ui.currentShift) { contactsOnCurrentShift(ui) }
    val onError: (String) -> Unit = { showToast(it, StampTone.PENDING) }

    // A lazy list: the unit has dozens of people.
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item { header() }
        item {
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = CONTACTS_SEARCH_PLACEHOLDER,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            )
        }
        when {
            ui.contactsFailed -> item {
                EmptyState(CONTACTS_FAILED_TITLE, SCREEN_SIDES, actionTitle = "ניסיון נוסף", onAction = onReload)
            }
            ui.contactsLoading && ui.contacts.isEmpty() -> item { LoadingBlock("טוען אנשי קשר…", SCREEN_SIDES) }
            shown.isEmpty() -> item {
                EmptyState(
                    title = if (query.isBlank()) CONTACTS_EMPTY_TITLE else CONTACTS_NO_RESULTS_TITLE,
                    modifier = SCREEN_SIDES,
                    actionTitle = "ניקוי חיפוש".takeIf { query.isNotBlank() },
                    onAction = if (query.isBlank()) null else ({ query = "" }),
                )
            }
            else -> {
                if (query.isBlank() && shiftMates.isNotEmpty()) {
                    contactSection(ON_MY_SHIFT_TITLE, shiftMates, "", onError) { opened = it }
                    item { Spacer(Modifier.height(20.dp)) }
                }
                contactSection(WHOLE_UNIT_TITLE, shown, query, onError) { opened = it }
            }
        }
    }
    opened?.let { contact ->
        AdaptiveBottomSheet(onDismissRequest = { opened = null }) { ContactDetails(contact, showToast) }
    }
}

private val SCREEN_SIDES = Modifier.padding(horizontal = 16.dp)

/** The crew of the running shift, without the viewer. */
private fun contactsOnCurrentShift(ui: AppUiState): List<UnitContact> {
    val crew = ui.shifts.firstOrNull { it.id == ui.currentShift?.id }?.responders.orEmpty().map { it.responderId }.toSet()
    return ui.contacts.filter { it.id in crew && it.id != ui.userId }
}

private fun LazyListScope.contactSection(
    title: String,
    contacts: List<UnitContact>,
    query: String,
    onError: (String) -> Unit,
    onOpen: (UnitContact) -> Unit,
) {
    item(key = title) { SectionHead(title, SCREEN_SIDES.padding(bottom = 8.dp), count = contacts.size) }
    itemsIndexed(contacts, key = { _, contact -> "$title/${contact.id}" }) { index, contact ->
        val name = contact.shownName
        RecordRow(
            title = name,
            modifier = SCREEN_SIDES.recordRules(first = index == 0, last = index == contacts.lastIndex),
            meta = contact.callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" },
            onClick = { onOpen(contact) },
            highlight = query,
            leading = { Avatar(name) },
            trailing = { CallButton(name, contact.phone, onError) },
        )
    }
}

private val UnitContact.shownName: String get() = fullName.ifBlank { "מתנדב" }

@Composable
private fun ContactDetails(contact: UnitContact, showToast: (String, StampTone) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val onError: (String) -> Unit = { showToast(it, StampTone.PENDING) }
    val tel = telHref(contact.phone)
    val whatsApp = whatsAppHref(contact.phone)
    SheetBody(title = null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(contact.shownName, large = true)
            Column {
                Text(contact.shownName, style = TypeScale.title, color = FieldTheme.textPrimary, modifier = Modifier.semantics { heading() })
                if (contact.callsign.isNotBlank()) {
                    Text("או״ק ${contact.callsign}", style = TypeScale.meta, color = FieldTheme.textSecondary)
                }
            }
        }
        if (tel != null || whatsApp != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YzButton("התקשרות", { openContactLink(context, tel, onError) }, Modifier.weight(1f), icon = YzIcons.Phone, large = true)
                YzButton(
                    "וואטסאפ",
                    { openContactLink(context, whatsApp, onError) },
                    Modifier.weight(1f),
                    look = ButtonLook.TONAL,
                    icon = YzIcons.WhatsApp,
                    large = true,
                    enabled = whatsApp != null,
                )
            }
        }
        RecordGroup {
            val phone = contact.phone?.let(::formatPhone)?.takeIf { it.isNotBlank() }
            RecordRow(
                title = phone ?: "אין מספר טלפון",
                meta = "נייד",
                leading = { LeadIcon(YzIcons.Phone) },
                trailing = if (phone == null) null else ({
                    YzIconButton(YzIcons.Copy, "העתקת המספר", onClick = {
                        clipboard.setText(AnnotatedString(phone))
                        showToast("המספר הועתק", StampTone.DONE)
                    })
                }),
            )
            if (contact.email.isNotBlank()) {
                RecordRow(
                    title = contact.email,
                    meta = "דוא״ל",
                    onClick = { openContactLink(context, "mailto:${contact.email}", onError) },
                    leading = { LeadIcon(YzIcons.Mail) },
                )
            }
        }
    }
}

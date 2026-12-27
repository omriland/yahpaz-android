package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.CONTACTS_EMPTY_TITLE
import com.yahpz.domain.CONTACTS_FAILED_TITLE
import com.yahpz.domain.CONTACTS_NO_RESULTS_TITLE
import com.yahpz.domain.CONTACTS_SEARCH_PLACEHOLDER
import com.yahpz.domain.StampTone
import com.yahpz.domain.filterContacts
import kotlinx.coroutines.launch

private const val ON_MY_SHIFT_TITLE = "מי במשמרת"
private const val WHOLE_UNIT_TITLE = "כל היחידה"
private const val CONTACT_HINT = "בחרו איש קשר כדי לראות את הפרטים"

@Composable
fun ContactsScreen(app: AppModel, ui: AppUiState, head: PageHead) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.contacts.isEmpty()) app.reloadContacts()
    }
    val refresh: () -> Unit = {
        scope.launch {
            refreshing = true
            app.reloadContacts()
            refreshing = false
        }
    }
    ContactsContent(ui, head, refreshing, refresh, onReload = { scope.launch { app.reloadContacts() } }, showToast = app::showToast)
}

@Composable
internal fun ContactsContent(
    ui: AppUiState,
    head: PageHead = { it() },
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onReload: () -> Unit,
    showToast: (String, StampTone) -> Unit,
    loadAddresses: suspend (userId: String) -> List<ContactAddress> = ::loadContactAddresses,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Kept while the phone folds and unfolds, where the card moves between a drawer and the second pane.
    var openedId by rememberSaveable { mutableStateOf<String?>(null) }
    val opened = ui.contacts.firstOrNull { it.id == openedId }
    val wide = currentAdaptiveLayout().listDetail
    val shown = filterContacts(ui.contacts, query) { it.searchFields }
    val shiftMates = remember(ui.contacts, ui.shifts, ui.currentShift) { contactsOnCurrentShift(ui) }
    val onError: (String) -> Unit = { showToast(it, StampTone.PENDING) }

    val pageHead: @Composable () -> Unit = {
        head {
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = CONTACTS_SEARCH_PLACEHOLDER,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                onSign = true,
            )
        }
    }
    val card: (@Composable () -> Unit)? = opened?.let { contact ->
        { ContactPane(contact, contact.id == ui.userId, showToast, onClose = { openedId = null }, loadAddresses) }
    }
    BackHandler(enabled = wide && opened != null) { openedId = null }
    HeadedList(pageHead, beside = if (wide) BesideList(card, CONTACT_HINT, YzIcons.People) else null) { headInList ->
        PullToRefreshBox(refreshing, onRefresh, Modifier.fillMaxSize().background(FieldTheme.page)) {
            // A lazy list: the unit has dozens of people.
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item { headInList() }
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
                        val rows = ContactRows(query, ui.userId, openedId.takeIf { wide }, onError, onOpen = { openedId = it.id })
                        if (query.isBlank() && shiftMates.isNotEmpty()) {
                            contactSection(ON_MY_SHIFT_TITLE, shiftMates, rows)
                            item { Spacer(Modifier.height(20.dp)) }
                        }
                        contactSection(WHOLE_UNIT_TITLE, shown, rows)
                    }
                }
            }
        }
    }
    if (!wide && opened != null) {
        ContactCard(opened, opened.id == ui.userId, showToast, onDismiss = { openedId = null }, loadAddresses)
    }
}

/** What all the rows of the list share. */
private class ContactRows(
    val query: String,
    val viewerId: String?,
    val openId: String?,
    val onError: (String) -> Unit,
    val onOpen: (UnitContact) -> Unit,
)

private val SCREEN_SIDES = Modifier.padding(horizontal = 16.dp)

/** The crew of the running shift, without the viewer. */
private fun contactsOnCurrentShift(ui: AppUiState): List<UnitContact> {
    val crew = ui.shifts.firstOrNull { it.id == ui.currentShift?.id }?.responders.orEmpty().map { it.responderId }.toSet()
    return ui.contacts.filter { it.id in crew && it.id != ui.userId }
}

private fun LazyListScope.contactSection(title: String, contacts: List<UnitContact>, rows: ContactRows) {
    item(key = title) { SectionHead(title, SCREEN_SIDES.padding(bottom = 8.dp), count = contacts.size) }
    items(contacts, key = { "$title/${it.id}" }) { contact ->
        val name = contact.shownName
        val isViewer = contact.id == rows.viewerId
        RecordRow(
            title = if (isViewer) "$name (אני)" else name,
            modifier = SCREEN_SIDES,
            meta = contact.callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" },
            onClick = { rows.onOpen(contact) },
            selected = contact.id == rows.openId,
            highlight = rows.query,
            leading = { Avatar(name) },
            trailing = if (isViewer) null else ({ CallButton(name, contact.phone, rows.onError) }),
        )
    }
}

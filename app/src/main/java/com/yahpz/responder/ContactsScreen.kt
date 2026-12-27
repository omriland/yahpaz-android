package com.yahpz.responder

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

private const val ON_MY_SHIFT_TITLE = "במשמרת שלי"
private const val WHOLE_UNIT_TITLE = "כל היחידה"

@Composable
fun ContactsScreen(app: AppModel, ui: AppUiState, head: PageHead) {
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
                head = head,
                onReload = { scope.launch { app.reloadContacts() } },
                showToast = app::showToast,
            )
        }
    }
}

@Composable
internal fun ContactsContent(
    ui: AppUiState,
    head: PageHead = { it() },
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
        item {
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
                    contactSection(ON_MY_SHIFT_TITLE, shiftMates, "", ui.userId, onError) { opened = it }
                    item { Spacer(Modifier.height(20.dp)) }
                }
                contactSection(WHOLE_UNIT_TITLE, shown, query, ui.userId, onError) { opened = it }
            }
        }
    }
    opened?.let { contact ->
        ContactCard(
            contact = contact,
            isViewer = contact.id == ui.userId,
            showsAddress = ui.canManageUnit,
            showToast = showToast,
            onDismiss = { opened = null },
        )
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
    viewerId: String?,
    onError: (String) -> Unit,
    onOpen: (UnitContact) -> Unit,
) {
    item(key = title) { SectionHead(title, SCREEN_SIDES.padding(bottom = 8.dp), count = contacts.size) }
    items(contacts, key = { "$title/${it.id}" }) { contact ->
        val name = contact.shownName
        val isViewer = contact.id == viewerId
        RecordRow(
            title = if (isViewer) "$name (אני)" else name,
            modifier = SCREEN_SIDES,
            meta = contact.callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" },
            onClick = { onOpen(contact) },
            highlight = query,
            leading = { Avatar(name) },
            trailing = if (isViewer) null else ({ CallButton(name, contact.phone, onError) }),
        )
    }
}

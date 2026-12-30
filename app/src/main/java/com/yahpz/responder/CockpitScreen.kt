package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yahpz.domain.COCKPIT_DONE_TITLE
import com.yahpz.domain.COCKPIT_EMPTY
import com.yahpz.domain.COCKPIT_EMPTY_CAPTION
import com.yahpz.domain.COCKPIT_LIST_TITLE
import com.yahpz.domain.UNIT_EVENTS_LOAD_FAILED
import com.yahpz.domain.formatCockpitAge
import java.time.Instant
import kotlinx.coroutines.launch

@Composable
fun CockpitScreen(app: AppModel, ui: AppUiState, now: Instant, head: PageHead) {
    val actions = remember(app) { UnitEventsActions.of(app) }
    val scope = rememberCoroutineScope()
    // The first screen of the day must not show the events of an hour ago.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { actions.reload() } }
    CockpitContent(ui, actions, now, head)
}

/** Where a shift lead lands: what is open in the unit now, how long ago it was opened, and what is missing in it. */
@Composable
internal fun CockpitContent(ui: AppUiState, actions: UnitEventsActions, now: Instant, head: PageHead = { it() }) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filling by remember { mutableStateOf<LeadFillRequest?>(null) }
    val events = remember(ui, query, now) { cockpitEvents(ui, query, now) }
    val refresh: () -> Unit = {
        scope.launch {
            refreshing = true
            actions.reload()
            refreshing = false
        }
    }

    val row: @Composable (LeadEvent) -> Unit = { item ->
        LeadEventRow(
            item = item,
            lines = item.cockpitLines(now),
            query = query,
            selected = ui.openEventId == item.event.id,
            onOpen = { actions.openEvent(item.event.id) },
            onFill = { filling = LeadFillRequest(item.event.id, item.fillable) },
        )
    }

    HeadedList(head = { head { SearchWithMap(query, { query = it }, actions.openMap) } }) { headInList ->
        PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize().background(FieldTheme.page)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "head") { headInList() }
                when {
                    ui.unitEventsFailed -> item(key = "failed") {
                        EmptyState(
                            title = UNIT_EVENTS_LOAD_FAILED,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            actionTitle = "ניסיון נוסף",
                            onAction = refresh,
                        )
                    }
                    ui.unitEventsLoading && ui.unitEvents.isEmpty() -> item(key = "loading") {
                        LoadingBlock("טוען את הקוקפיט…", Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
                    }
                    else -> {
                        if (events.open.isEmpty()) {
                            item(key = "none") { NoOpenEvents(searching = query.isNotBlank() && events.done.isEmpty()) }
                        } else {
                            item(key = "title") { WorkHeading(COCKPIT_LIST_TITLE, events.open.size) }
                            items(events.open, key = { it.event.id }) { row(it) }
                        }
                        if (events.done.isNotEmpty()) {
                            item(key = "done-title") { WorkHeading(COCKPIT_DONE_TITLE, events.done.size) }
                            items(events.done, key = { it.event.id }) { row(it) }
                        }
                    }
                }
            }
        }
    }
    filling?.let { LeadFillSheet(it, ui, actions.fill, onDismiss = { filling = null }) }
}

@Composable
private fun NoOpenEvents(searching: Boolean) = EmptyState(
    title = if (searching) "לא נמצאו אירועים העונים לחיפוש" else COCKPIT_EMPTY,
    caption = if (searching) "נסו חיפוש אחר." else COCKPIT_EMPTY_CAPTION,
    modifier = Modifier.padding(horizontal = 16.dp),
)

/** How long ago and where, whose event it is, and who went out to it. */
private fun LeadEvent.cockpitLines(now: Instant): List<String> = listOf(
    listOf(formatCockpitAge(event.createdAt, now), eventPlace(event))
        .filter { it.isNotEmpty() }
        .joinToString(" · "),
    if (isMine) "" else leadsLine(),
    event.crewLine(),
)

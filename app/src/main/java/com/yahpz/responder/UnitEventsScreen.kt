package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.unit.dp
import com.yahpz.domain.SHOW_OLDER_UNIT_EVENTS_LABEL
import com.yahpz.domain.SHOW_SHIFT_EVENTS_LABEL
import com.yahpz.domain.UNIT_EVENTS_LOAD_FAILED
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.leadFillActionLabel
import com.yahpz.domain.leadFillActionName
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.launch

internal const val UNIT_EVENTS_SEARCH_HINT = "כביש, מיקום, מספר או מתנדב"
internal const val OWN_OPEN_TITLE = "האירועים הפתוחים שלי"
internal const val OWN_OPEN_EMPTY = "אין אירועים שלך שמחכים לפרטים."
internal const val UNIT_RECENT_TITLE = "אירועים מהשעתיים האחרונות"
private const val OTHER_LEADS_TITLE = "אירועים של אחמ״שים אחרים"
private const val NOTHING_FOUND = "לא נמצאו אירועים העונים לסינון"

/** Everything the shift lead's front page does to the app, so the UI can run on plain state (and in tests). */
class UnitEventsActions(
    val reload: suspend () -> Unit,
    val setShowShiftEvents: (Boolean) -> Unit,
    val setShowOlderUnitEvents: (Boolean) -> Unit,
    val openEvent: (eventId: String) -> Unit,
    val openMap: () -> Unit,
    val setQuery: (query: String) -> Unit,
    val fill: LeadFillActions,
) {
    companion object {
        fun of(app: AppModel) = UnitEventsActions(
            reload = app::reloadUnitEvents,
            setShowShiftEvents = app::setShowShiftEvents,
            setShowOlderUnitEvents = app::setShowOlderUnitEvents,
            openEvent = app::openEvent,
            openMap = { app.setToolsDestination(ToolsDestination.MAP) },
            setQuery = app::setUnitEventsQuery,
            fill = LeadFillActions.of(app),
        )
    }
}

/** The blue head of a page, with room under its title. */
typealias PageHead = @Composable (below: @Composable () -> Unit) -> Unit

@Composable
fun UnitEventsScreen(app: AppModel, ui: AppUiState, now: Instant, head: PageHead) {
    val actions = remember(app) { UnitEventsActions.of(app) }
    UnitEventsContent(ui = ui, actions = actions, now = now, head = head)
}

/** The shift lead's front page: the events that wait for them first, then the unit's events of the last two hours. */
@Composable
internal fun UnitEventsContent(
    ui: AppUiState,
    actions: UnitEventsActions,
    today: LocalDate = israelTodayDate(),
    now: Instant = Instant.now(),
    head: PageHead = { it() },
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var refreshing by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(LeadListFilter.OPEN) }
    var filling by remember { mutableStateOf<LeadFillRequest?>(null) }
    val lists = remember(ui, filter, today, now) { leadEventLists(ui, filter, today, now) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.unitEvents.isEmpty()) actions.reload()
    }
    val row: @Composable (LeadEvent) -> Unit = { item ->
        LeadEventRow(
            item = item,
            lines = item.lines(today, ui.unitEventsQuery),
            query = ui.unitEventsQuery,
            selected = ui.openEventId == item.event.id,
            onOpen = { actions.openEvent(item.event.id) },
            onFill = { filling = LeadFillRequest(item.event.id, item.fillable) },
        )
    }

    HeadedList(head = { head { SearchWithMap(ui.unitEventsQuery, actions.setQuery, actions.openMap) } }) { headInList ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    actions.reload()
                    refreshing = false
                }
            },
            modifier = Modifier.fillMaxSize().background(FieldTheme.page),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 80.dp)) {
                item(key = "head") {
                    headInList()
                    ChipRow(edge = 20) {
                        LeadListFilter.entries.forEach { YzChip(it.label, filter == it, { filter = it }) }
                    }
                }
                when {
                    ui.unitEventsFailed -> item(key = "failed") {
                        EmptyState(
                            title = UNIT_EVENTS_LOAD_FAILED,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            actionTitle = "ניסיון נוסף",
                            onAction = { scope.launch { actions.reload() } },
                        )
                    }
                    ui.unitEventsLoading && ui.unitEvents.isEmpty() && ui.myActiveUnitEvents.isEmpty() -> item(key = "loading") {
                        LoadingBlock("טוען אירועים…", Modifier.padding(horizontal = 16.dp))
                    }
                    filter == LeadListFilter.OPEN -> openEvents(lists, searching = ui.unitEventsQuery.isNotBlank(), row)
                    filter == LeadListFilter.DETAILS -> eventsToComplete(lists, row)
                    else -> allEvents(lists, filter, ui, actions, row)
                }
            }
            BackToTopButton(listState, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
        }
    }
    filling?.let { LeadFillSheet(it, ui, actions.fill, onDismiss = { filling = null }) }
}

private fun LazyListScope.openEvents(lists: LeadEventLists, searching: Boolean, row: @Composable (LeadEvent) -> Unit) {
    if (searching && lists.isEmpty) {
        nothingFound()
        return
    }
    if (lists.own.isNotEmpty() || !searching) {
        item(key = "own-title") { WorkHeading(OWN_OPEN_TITLE, lists.own.size) }
    }
    if (lists.own.isEmpty() && !searching) {
        item(key = "own-empty") {
            StatusLine(WorkStatus(OWN_OPEN_EMPTY, StatusTone.DONE, YzIcons.Check), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }
    items(lists.own, key = { it.event.id }) { row(it) }
    if (lists.unit.isNotEmpty()) {
        item(key = "unit-title") { WorkHeading(UNIT_RECENT_TITLE, lists.unit.size) }
        items(lists.unit, key = { it.event.id }) { row(it) }
    }
}

/** Every event with a detail missing: this lead's own first, then the ones other leads have to complete. */
private fun LazyListScope.eventsToComplete(lists: LeadEventLists, row: @Composable (LeadEvent) -> Unit) {
    if (lists.isEmpty) nothingFound()
    listOf(LeadListFilter.MINE.label to lists.own, OTHER_LEADS_TITLE to lists.unit).filter { it.second.isNotEmpty() }.forEach { (title, events) ->
        item(key = title) { WorkHeading(title, events.size) }
        items(events, key = { it.event.id }) { row(it) }
    }
}

private fun LazyListScope.allEvents(
    lists: LeadEventLists,
    filter: LeadListFilter,
    ui: AppUiState,
    actions: UnitEventsActions,
    row: @Composable (LeadEvent) -> Unit,
) {
    if (lists.isEmpty && !lists.hidesOlder) nothingFound()
    if (lists.isEmpty && lists.hidesOlder) {
        item(key = "none-today") {
            Column(Modifier.padding(horizontal = 16.dp)) { EmptyLine("אין אירועים מהיום") }
        }
    }
    items(lists.own, key = { it.event.id }) { row(it) }
    if (filter != LeadListFilter.ALL) return
    item(key = "more") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (lists.hidesOlder) {
                YzButton(SHOW_OLDER_UNIT_EVENTS_LABEL, { actions.setShowOlderUnitEvents(true) }, look = ButtonLook.TONAL, small = true)
            }
            SwitchRow(SHOW_SHIFT_EVENTS_LABEL, ui.showShiftEvents, actions.setShowShiftEvents)
        }
    }
}

private fun LazyListScope.nothingFound() = item(key = "none") {
    EmptyState(title = NOTHING_FOUND, caption = "נסו סינון או חיפוש אחר.", modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
internal fun SearchWithMap(query: String, onQuery: (String) -> Unit, onMap: () -> Unit) {
    Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(query, onQuery, UNIT_EVENTS_SEARCH_HINT, Modifier.weight(1f), onSign = true)
        YzIconButton(YzIcons.Map, "תצוגת מפה", onMap, Modifier.padding(start = 4.dp), tint = FieldTheme.onNavy)
    }
}

@Composable
internal fun LeadEventRow(
    item: LeadEvent,
    lines: List<String>,
    query: String,
    selected: Boolean,
    onOpen: () -> Unit,
    onFill: () -> Unit,
) = WorkItem(
    title = item.event.typeLabel.ifEmpty { "אירוע" },
    lines = lines,
    statuses = item.statuses(),
    onOpen = onOpen,
    leading = { RoadSign(item.event.road?.name) },
    action = item.fillable.takeIf { it.isNotEmpty() }
        ?.let { WorkAction(leadFillActionLabel(it), leadFillActionName(it), onFill) },
    selected = selected,
    highlight = query,
)

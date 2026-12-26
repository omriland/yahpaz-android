package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.FUEL_NOTE
import com.yahpz.domain.MINE_LOGGED_EMPTY_TITLE
import com.yahpz.domain.MINE_LOGGED_TAB_LABEL
import com.yahpz.domain.MINE_LOGGED_WINDOW_DAYS
import com.yahpz.domain.MINE_PENDING_EMPTY_CAPTION
import com.yahpz.domain.MINE_PENDING_EMPTY_TITLE
import com.yahpz.domain.MINE_PENDING_EMPTY_VIEW_LOGGED
import com.yahpz.domain.MineListEvent
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.ShiftGroupBlock
import com.yahpz.domain.addCalendarDays
import com.yahpz.domain.groupByShift
import com.yahpz.domain.israelToday
import com.yahpz.domain.mineEventMatchesQuery
import com.yahpz.domain.mineLoggedNoResultsTitle
import com.yahpz.domain.minePendingTabLabel
import com.yahpz.domain.mineShiftBornIsOpen
import com.yahpz.domain.partitionMineList
import kotlinx.coroutines.launch

private enum class MineInboxTab { PENDING, LOGGED }

private const val WAITING_FOR_OTHERS_TITLE = "ממתינים לאחרים"

/** The person's own events: what waits for a report, and what is already written. */
@Composable
fun InboxScreen(app: AppModel, ui: AppUiState, header: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.events.isEmpty()) app.reloadEvents()
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                app.reloadEvents()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().background(FieldTheme.page),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            header()
            MineEventsContent(ui, onOpen = app::openEvent, onReload = app::reloadEventsSoon)
        }
    }
}

@Composable
internal fun MineEventsContent(ui: AppUiState, onOpen: (String) -> Unit, onReload: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(MineInboxTab.PENDING) }
    var query by rememberSaveable { mutableStateOf("") }
    var windowsLoaded by rememberSaveable { mutableIntStateOf(1) }
    val today = israelToday()
    val pending = pendingMineEvents(ui.events, ui.userId, today)
    val logged = loggedMineEvents(ui.events, ui.userId, today, windowsLoaded)
    val loading = ui.eventsLoading && ui.events.isEmpty()
    // With nothing to write and nothing to look back on, the chips would only filter an empty list.
    val hasNoEvents = pending.isEmpty() && logged.events.isEmpty() && !logged.hasMore

    if (!ui.eventsFailed && !loading && !hasNoEvents) {
        ChipRow(Modifier.padding(top = 8.dp), edge = 16) {
            YzChip(minePendingTabLabel(pending.size), tab == MineInboxTab.PENDING, { tab = MineInboxTab.PENDING })
            YzChip(MINE_LOGGED_TAB_LABEL, tab == MineInboxTab.LOGGED, { tab = MineInboxTab.LOGGED })
        }
    }
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        when {
            ui.eventsFailed -> EmptyState(
                title = "טעינת האירועים נכשלה",
                caption = "בדקו את החיבור ונסו שוב.",
                actionTitle = "ניסיון נוסף",
                onAction = onReload,
            )
            loading -> LoadingBlock("טוען את הדיווחים שלך…")
            hasNoEvents || tab == MineInboxTab.PENDING -> PendingEvents(
                pending = pending,
                ui = ui,
                onOpen = onOpen,
                onViewLogged = if (hasNoEvents) null else ({ tab = MineInboxTab.LOGGED }),
            )
            else -> LoggedEvents(
                logged = logged,
                query = query,
                onQuery = { query = it },
                ui = ui,
                onOpen = onOpen,
                onMore = { windowsLoaded += 1 },
            )
        }
    }
}

@Composable
private fun PendingEvents(pending: List<EventListItem>, ui: AppUiState, onOpen: (String) -> Unit, onViewLogged: (() -> Unit)?) {
    if (pending.isEmpty()) {
        EmptyState(
            title = MINE_PENDING_EMPTY_TITLE,
            caption = MINE_PENDING_EMPTY_CAPTION,
            actionTitle = MINE_PENDING_EMPTY_VIEW_LOGGED.takeIf { onViewLogged != null },
            onAction = onViewLogged,
        )
        return
    }
    val (others, mine) = pending.partition { it.waitsForLead(ui.userId) }
    val blocks = groupByShift(mine) { if (it.isShiftBorn) it.shiftId else null }
    val singles = blocks.filterIsInstance<ShiftGroupBlock.Single<EventListItem>>().map { it.item }
    if (singles.isNotEmpty()) MineRows(singles, ui, onOpen)
    blocks.filterIsInstance<ShiftGroupBlock.Group<EventListItem>>().forEach { group ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHead(group.items.first().shiftGroupTitle, count = group.items.size)
            MineRows(group.items, ui, onOpen)
        }
    }
    if (ui.canRespond) FieldNote(note = FUEL_NOTE)
    if (others.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHead(WAITING_FOR_OTHERS_TITLE, count = others.size)
            MineRows(others, ui, onOpen)
        }
    }
}

@Composable
private fun MineRows(events: List<EventListItem>, ui: AppUiState, onOpen: (String) -> Unit, query: String = "") {
    RecordGroup {
        events.forEach { event ->
            EventRecordRow(
                event = event,
                stamp = mineEventStamp(event, ui.userId),
                onClick = { onOpen(event.id) },
                note = mineEventNote(event, ui.userId),
                selected = ui.openEventId == event.id,
                highlight = query,
            )
        }
    }
}

private class LoggedMineEvents(val events: List<EventListItem>, val hasMore: Boolean)

private fun loggedMineEvents(events: List<EventListItem>, userId: String?, today: String, windowsLoaded: Int): LoggedMineEvents {
    if (userId == null) return LoggedMineEvents(emptyList(), false)
    val sections = partitionMineList(
        events.map { event ->
            MineListEvent(
                event.id,
                event.eventDate,
                event.ownParticipation(userId) ?: ParticipationStatus.PENDING,
                event.ownTotalKm(userId),
                shiftBornOpen = if (event.isShiftBorn) {
                    mineShiftBornIsOpen(event.status, event.treatmentDetail, event.isCancelled)
                } else {
                    null
                },
            )
        },
        today,
        windowsLoaded,
    )
    val ids = sections.logged.map { it.id }.toSet()
    val logged = events.filter { it.id in ids && it.releasedToResponders() }.sortedByDescending { it.eventDate }
    return LoggedMineEvents(logged, sections.hasMoreLogged)
}

@Composable
private fun LoggedEvents(
    logged: LoggedMineEvents,
    query: String,
    onQuery: (String) -> Unit,
    ui: AppUiState,
    onOpen: (String) -> Unit,
    onMore: () -> Unit,
) {
    val wanted = query.trim()
    val shown = if (wanted.isEmpty()) logged.events else logged.events.filter { mineEventMatchesQuery(it.searchFields, wanted) }
    SearchField(query, onQuery, "אירוע, כביש או מיקום")
    if (shown.isEmpty()) {
        EmptyState(
            title = if (wanted.isEmpty()) MINE_LOGGED_EMPTY_TITLE else mineLoggedNoResultsTitle(wanted),
            actionTitle = "ניקוי חיפוש".takeIf { wanted.isNotEmpty() },
            onAction = if (wanted.isEmpty()) null else ({ onQuery("") }),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHead("30 הימים האחרונים".takeIf { shown.all(::isInLastWindow) } ?: MINE_LOGGED_TAB_LABEL, count = shown.size)
            MineRows(shown, ui, onOpen, query = wanted)
        }
    }
    if (logged.hasMore) GhostButton(title = "הצגת 30 יום נוספים", onClick = onMore)
}

private fun isInLastWindow(event: EventListItem): Boolean =
    event.eventDate.take(10) >= addCalendarDays(israelToday(), -MINE_LOGGED_WINDOW_DAYS)

package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import com.yahpz.domain.MineListEvent
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.israelToday
import com.yahpz.domain.mineEventMatchesQuery
import com.yahpz.domain.mineShiftBornIsOpen
import com.yahpz.domain.partitionMineList
import kotlinx.coroutines.launch

internal enum class OwnListFilter(val label: String) { WAITING("ממתינים לתיעוד"), DOCUMENTED("תועדו") }

private const val OWN_SEARCH_HINT = "אירוע, כביש או מיקום"

/** A volunteer's own events: what waits for a report, and what is already written. */
@Composable
fun OwnEventsScreen(app: AppModel, ui: AppUiState, head: PageHead) {
    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.events.isEmpty()) app.reloadEvents()
    }
    OwnEventsContent(ui, remember(app) { HomeActions.of(app) }, head)
}

/** What a shift lead already documented, opened from under the reports that wait. */
@Composable
fun DocumentedEventsScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    // An event open beside the list closes first.
    BackHandler(enabled = LocalBesideList.current?.open == null, onBack = onBack)
    OwnEventsContent(
        ui = ui,
        actions = remember(app) { HomeActions.of(app) },
        head = { below -> PushedSignHead(DOCUMENTED_LINK, onBack) { below() } },
        only = OwnListFilter.DOCUMENTED,
    )
}

@Composable
internal fun OwnEventsContent(ui: AppUiState, actions: HomeActions, head: PageHead = { it() }, only: OwnListFilter? = null) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf(OwnListFilter.WAITING) }
    val filter = only ?: chosen
    var query by rememberSaveable { mutableStateOf("") }
    var windowsLoaded by rememberSaveable { mutableIntStateOf(1) }
    var filling by remember { mutableStateOf<ReportFillRequest?>(null) }
    val wanted = query.trim()
    val waiting = remember(ui.events, ui.userId) { waitingReports(ui) }
    val documented = remember(ui.events, ui.userId, windowsLoaded) { documentedEvents(ui, windowsLoaded) }
    val progress = rememberReportProgress(waiting.events, ui.userId, actions.report)
    val refresh: () -> Unit = {
        scope.launch {
            refreshing = true
            actions.refresh()
            refreshing = false
        }
    }
    fun found(events: List<EventListItem>) =
        if (wanted.isEmpty()) events else events.filter { mineEventMatchesQuery(it.searchFields, wanted) }

    val pageHead: @Composable () -> Unit = {
        head {
            SearchField(
                query,
                { query = it },
                OWN_SEARCH_HINT,
                Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
                onSign = true,
            )
        }
    }
    HeadedList(pageHead) { headInList ->
        PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize().background(FieldTheme.page)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "head") {
                    headInList()
                    if (only == null) {
                        ChipRow(edge = 20) { OwnListFilter.entries.forEach { YzChip(it.label, filter == it, { chosen = it }) } }
                    }
                }
                when {
                    ui.eventsFailed -> item(key = "failed") {
                        EmptyState(
                            title = "טעינת האירועים נכשלה",
                            caption = "בדקו את החיבור ונסו שוב.",
                            modifier = Modifier.padding(horizontal = 16.dp),
                            actionTitle = "ניסיון נוסף",
                            onAction = refresh,
                        )
                    }
                    ui.eventsLoading && ui.events.isEmpty() ->
                        item(key = "loading") { LoadingBlock("טוען את הדיווחים שלך…", Modifier.padding(horizontal = 16.dp)) }
                    filter == OwnListFilter.WAITING -> {
                        val events = found(waiting.events)
                        val shifts = waiting.shiftEvents.filterValues { found(it).isNotEmpty() }
                        if (events.isEmpty() && shifts.isEmpty()) nothing(wanted, "אין אירועים שממתינים לתיעוד.", "אירוע חדש יופיע כאן כשישויך אליך.")
                        items(events, key = { it.id }) { event ->
                            WaitingReportRow(
                                event = event,
                                userId = ui.userId,
                                known = progress,
                                onOpen = { actions.openEvent(event.id) },
                                onFill = { filling = it },
                                onReport = { actions.report.openWhole(event.id, false) },
                                selected = ui.openEventId == event.id,
                                query = wanted,
                            )
                        }
                        items(shifts.entries.toList(), key = { "shift-${it.key}" }) { (shiftId, open) ->
                            WaitingShiftRow(shiftId, open, ui) { actions.openShift(shiftId) }
                        }
                    }
                    else -> {
                        val events = found(documented.events)
                        if (events.isEmpty()) nothing(wanted, "עוד לא תיעדת אירועים.", null)
                        items(events, key = { it.id }) { event ->
                            DocumentedRow(event, ui.userId, { actions.openEvent(event.id) }, ui.openEventId == event.id, wanted)
                        }
                        if (documented.hasMore) {
                            item(key = "more") {
                                YzButton(
                                    "הצגת 30 יום נוספים",
                                    { windowsLoaded += 1 },
                                    Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    look = ButtonLook.TONAL,
                                    small = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    filling?.let { ReportFillSheet(it, ui, actions.report, onDismiss = { filling = null }) }
}

private fun LazyListScope.nothing(query: String, title: String, caption: String?) = item(key = "none") {
    EmptyState(
        title = if (query.isEmpty()) title else "לא נמצאו אירועים העונים לחיפוש",
        caption = if (query.isEmpty()) caption else "נסו חיפוש אחר.",
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

internal class DocumentedEvents(val events: List<EventListItem>, val hasMore: Boolean)

/** The reports this person finished, the ones that still wait for the lead among them, newest first. */
internal fun documentedEvents(ui: AppUiState, windowsLoaded: Int): DocumentedEvents {
    val userId = ui.userId ?: return DocumentedEvents(emptyList(), false)
    val today = israelToday()
    val sections = partitionMineList(
        ui.events.map { event ->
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
    val logged = sections.logged.map { it.id }.toSet()
    val events = ui.events.filter { it.releasedToResponders() && (it.id in logged || it.waitsForLead(userId)) }
    return DocumentedEvents(
        events.sortedWith(compareByDescending<EventListItem> { it.eventDate }.thenByDescending { it.startedAt.orEmpty() }),
        sections.hasMoreLogged,
    )
}

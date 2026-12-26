package com.yahpz.responder

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.yahpz.domain.MY_ACTIVE_DRAG_TO_ADD
import com.yahpz.domain.MY_ACTIVE_DROP_TO_ADD
import com.yahpz.domain.MY_ACTIVE_EVENTS_EMPTY
import com.yahpz.domain.MY_ACTIVE_EVENTS_TITLE
import com.yahpz.domain.MY_ACTIVE_REMOVE_LOCKED
import com.yahpz.domain.SHIFT_LEAD_EVENTS_RECENT_CAPTION
import com.yahpz.domain.SHIFT_LEAD_EVENTS_RECENT_EMPTY
import com.yahpz.domain.SHOW_OLDER_UNIT_EVENTS_LABEL
import com.yahpz.domain.SHOW_OTHERS_CREATED_EVENTS_LABEL
import com.yahpz.domain.SHOW_SHIFT_EVENTS_LABEL
import com.yahpz.domain.StampTone
import com.yahpz.domain.UNIT_EVENTS_LOAD_FAILED
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.shouldApplyShiftLeadRecentWindow
import com.yahpz.domain.shouldFilterUnitEventsToOwnCreated
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val FILTER_TITLE = "סינון"
private const val FILTER_RESET = "איפוס"
private const val UNIT_EVENTS_SECTION_TITLE = "אירועי היחידה"
private const val UNIT_EVENTS_CAPTION = "מוצגים 80 האירועים האחרונים. אפשר לחפש גם אירועים ישנים יותר."
internal const val UNIT_EVENTS_SEARCH_HINT = "אירוע, כביש, מיקום או אחמ״ש"

private enum class ActiveDragSource { ACTIVE, CATALOG }

/** Everything the unit's list does to the app, so the UI can run on plain state (and in tests). */
class UnitEventsActions(
    val reload: suspend () -> Unit,
    val setShowShiftEvents: (Boolean) -> Unit,
    val setShowOlderUnitEvents: (Boolean) -> Unit,
    val setShowOthersCreatedEvents: (Boolean) -> Unit,
    val addToMyActive: suspend (eventId: String) -> Unit,
    val removeFromMyActive: suspend (eventId: String) -> Unit,
    val openEvent: (eventId: String) -> Unit,
    val showToast: (text: String, tone: StampTone) -> Unit,
    val setQuery: (query: String) -> Unit,
) {
    companion object {
        fun of(app: AppModel) = UnitEventsActions(
            reload = app::reloadUnitEvents,
            setShowShiftEvents = app::setShowShiftEvents,
            setShowOlderUnitEvents = app::setShowOlderUnitEvents,
            setShowOthersCreatedEvents = app::setShowOthersCreatedEvents,
            addToMyActive = app::addEventToMyActiveBoard,
            removeFromMyActive = app::removeEventFromMyActiveBoard,
            openEvent = app::openEvent,
            showToast = app::showToast,
            setQuery = app::setUnitEventsQuery,
        )
    }
}

@Composable
fun UnitEventsScreen(app: AppModel, ui: AppUiState, header: @Composable () -> Unit) {
    val actions = remember(app) { UnitEventsActions.of(app) }
    UnitEventsContent(ui = ui, actions = actions, header = header)
}

/** The unit's events: this lead's own board on top, then the rest. Long press and drag moves an event between them. */
@Composable
internal fun UnitEventsContent(
    ui: AppUiState,
    actions: UnitEventsActions,
    today: LocalDate = israelTodayDate(),
    header: @Composable () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var filtersOpen by remember { mutableStateOf(false) }
    val filters = scopeFilters(ui, actions)
    val drag = remember { BoardDrag() }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.unitEvents.isEmpty()) actions.reload()
    }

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
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = !drag.active)) {
            header()
            SearchAndFilter(
                query = ui.unitEventsQuery,
                onQuery = actions.setQuery,
                activeFilters = filters.count { it.selected },
                onOpenFilters = { filtersOpen = true },
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp),
            )
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = LIST_END_ROOM),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when {
                    ui.unitEventsFailed -> EmptyState(
                        title = UNIT_EVENTS_LOAD_FAILED,
                        actionTitle = "ניסיון נוסף",
                        onAction = { scope.launch { actions.reload() } },
                    )
                    ui.unitEventsLoading && ui.unitEvents.isEmpty() && ui.myActiveUnitEvents.isEmpty() ->
                        LoadingBlock("טוען אירועים…")
                    else -> EventBoards(ui, actions, drag, today)
                }
            }
        }
    }
    if (filtersOpen) UnitEventsFilterSheet(filters, onDismiss = { filtersOpen = false })
}

/** Room at the end of a list for the button that floats over it. */
internal val LIST_END_ROOM = 96.dp

@Composable
private fun EventBoards(ui: AppUiState, actions: UnitEventsActions, drag: BoardDrag, today: LocalDate) {
    val scope = rememberCoroutineScope()
    val lists = unitEventLists(ui)
    var moving by remember { mutableStateOf(setOf<String>()) }

    fun move(event: EventListItem, change: suspend (String) -> Unit) {
        if (event.id in moving) return
        moving = moving + event.id
        scope.launch {
            try {
                change(event.id)
            } finally {
                moving = moving - event.id
            }
        }
    }
    fun drop(event: EventListItem) {
        when {
            drag.overActive -> move(event, actions.addToMyActive)
            drag.overCatalog && canLeaveMyActive(event, ui.userId) -> move(event, actions.removeFromMyActive)
            drag.overCatalog -> actions.showToast(MY_ACTIVE_REMOVE_LOCKED, StampTone.PENDING)
        }
    }
    val rows: @Composable (List<EventListItem>, ActiveDragSource) -> Unit = { events, source ->
        events.forEach { event ->
            DraggableRow(event.id, source, drag, onDrop = { drop(event) }) {
                EventRecordRow(
                    event = event,
                    stamp = unitEventStamp(event, ui.userId),
                    onClick = { actions.openEvent(event.id) },
                    today = today,
                    waiting = waitingVolunteersLabel(event),
                    note = unitEventNote(event),
                    selected = ui.openEventId == event.id,
                    highlight = ui.unitEventsQuery,
                )
            }
        }
    }
    Column(
        Modifier.onGloballyPositioned { drag.activeZone = it.boundsInRoot() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHead(MY_ACTIVE_EVENTS_TITLE, count = lists.active.size.takeIf { it > 0 })
        if (drag.source == ActiveDragSource.CATALOG) {
            DropHint(if (drag.overActive) MY_ACTIVE_DROP_TO_ADD else MY_ACTIVE_DRAG_TO_ADD, drag.overActive)
        }
        RecordGroup {
            if (lists.active.isEmpty()) EmptyLine(MY_ACTIVE_EVENTS_EMPTY)
            rows(lists.active, ActiveDragSource.ACTIVE)
        }
    }
    Column(
        Modifier.onGloballyPositioned { drag.catalogZone = it.boundsInRoot() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHead(UNIT_EVENTS_SECTION_TITLE, count = lists.catalog.size.takeIf { it > 0 })
        if (drag.source == ActiveDragSource.ACTIVE) {
            DropHint(if (drag.overCatalog) "שחררו כאן להסרה מהפעילים" else "גררו לכאן להסרה מהפעילים", drag.overCatalog)
        }
        if (lists.catalog.isEmpty()) {
            NoEvents(ui, lists, actions)
        } else {
            RecordGroup { rows(lists.catalog, ActiveDragSource.CATALOG) }
            FieldNote(note = if (lists.recentOnly) SHIFT_LEAD_EVENTS_RECENT_CAPTION else UNIT_EVENTS_CAPTION)
        }
    }
}

@Composable
private fun NoEvents(ui: AppUiState, lists: UnitEventLists, actions: UnitEventsActions) {
    val searching = ui.unitEventsQuery.isNotBlank()
    EmptyState(
        title = when {
            searching -> "לא נמצאו אירועים תואמים"
            lists.hidesOlder -> SHIFT_LEAD_EVENTS_RECENT_EMPTY
            else -> "אין אירועים להצגה"
        },
        modifier = Modifier.offset(y = (-28).dp),
        // Says what the list covers, so an empty list does not read as broken.
        caption = if (searching) null else if (lists.recentOnly) SHIFT_LEAD_EVENTS_RECENT_CAPTION else UNIT_EVENTS_CAPTION,
        actionTitle = when {
            searching -> "ניקוי חיפוש"
            lists.hidesOlder -> SHOW_OLDER_UNIT_EVENTS_LABEL
            else -> null
        },
        onAction = when {
            searching -> ({ actions.setQuery("") })
            lists.hidesOlder -> ({ actions.setShowOlderUnitEvents(true) })
            else -> null
        },
    )
}

// ---------- drag between the two boards ----------

private class BoardDrag {
    var eventId by mutableStateOf<String?>(null)
    var source by mutableStateOf<ActiveDragSource?>(null)
    var offset by mutableStateOf(Offset.Zero)
    var finger by mutableStateOf(Offset.Zero)
    var activeZone by mutableStateOf(Rect.Zero)
    var catalogZone by mutableStateOf(Rect.Zero)

    val active: Boolean get() = eventId != null
    val overActive: Boolean get() = source == ActiveDragSource.CATALOG && activeZone.contains(finger)
    val overCatalog: Boolean get() = source == ActiveDragSource.ACTIVE && catalogZone.contains(finger)

    fun start(id: String, from: ActiveDragSource, at: Offset) {
        eventId = id
        source = from
        offset = Offset.Zero
        finger = at
    }

    fun moveBy(amount: Offset) {
        offset += amount
        finger += amount
    }

    fun end() {
        eventId = null
        source = null
        offset = Offset.Zero
    }
}

@Composable
private fun DropHint(text: String, over: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(if (over) FieldTheme.accentSubtle else FieldTheme.page, RoundedCornerShape(12.dp))
            .dashedOutline(if (over) FieldTheme.accent else FieldTheme.strong, 12.dp, 1.5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = TypeScale.metaStrong, color = if (over) FieldTheme.accentOnSubtle else FieldTheme.textSecondary) }
}

@Composable
private fun DraggableRow(
    eventId: String,
    source: ActiveDragSource,
    drag: BoardDrag,
    onDrop: () -> Unit,
    content: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val latestDrop by rememberUpdatedState(onDrop)
    val dragged = drag.eventId == eventId
    Box(
        Modifier
            .fillMaxWidth()
            .zIndex(if (dragged) 2f else 0f)
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .graphicsLayer {
                if (dragged) {
                    translationX = drag.offset.x
                    translationY = drag.offset.y
                    shadowElevation = 12f
                }
            }
            .background(if (dragged) FieldTheme.raised else Color.Transparent)
            .pointerInput(eventId, source) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { drag.start(eventId, source, origin + it) },
                    onDrag = { change, amount ->
                        change.consume()
                        drag.moveBy(amount)
                    },
                    onDragEnd = {
                        latestDrop()
                        drag.end()
                    },
                    onDragCancel = drag::end,
                )
            },
    ) { content() }
}

// ---------- search and filters ----------

/** One scope toggle in the סינון sheet. Each one widens the list. */
private class ScopeFilter(val label: String, val selected: Boolean, val onChange: (Boolean) -> Unit)

/** The scope toggles this viewer's roles allow, in sheet order. */
private fun scopeFilters(ui: AppUiState, actions: UnitEventsActions): List<ScopeFilter> = buildList {
    add(ScopeFilter(SHOW_SHIFT_EVENTS_LABEL, ui.showShiftEvents, actions.setShowShiftEvents))
    if (shouldApplyShiftLeadRecentWindow(ui.roles)) {
        add(ScopeFilter(SHOW_OLDER_UNIT_EVENTS_LABEL, ui.showOlderUnitEvents, actions.setShowOlderUnitEvents))
    }
    if (shouldFilterUnitEventsToOwnCreated(ui.roles)) {
        add(ScopeFilter(SHOW_OTHERS_CREATED_EVENTS_LABEL, ui.showOthersCreatedEvents, actions.setShowOthersCreatedEvents))
    }
}

@Composable
private fun SearchAndFilter(
    query: String,
    onQuery: (String) -> Unit,
    activeFilters: Int,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(query, onQuery, UNIT_EVENTS_SEARCH_HINT, Modifier.weight(1f))
        val spoken = if (activeFilters > 0) "$FILTER_TITLE, $activeFilters פעילים" else FILTER_TITLE
        Box {
            YzIconButton(
                YzIcons.Filter,
                spoken,
                onOpenFilters,
                Modifier.background(if (activeFilters > 0) FieldTheme.accentSubtle else Color.Transparent, CircleShape),
                tint = if (activeFilters > 0) FieldTheme.accentOnSubtle else FieldTheme.textPrimary,
            )
            if (activeFilters > 0) CountDot(activeFilters, Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun CountDot(count: Int, modifier: Modifier) {
    Box(
        modifier.size(20.dp).background(FieldTheme.accent, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) { Text("$count", style = TypeScale.micro, color = FieldTheme.textOnAccent) }
}

@Composable
private fun UnitEventsFilterSheet(filters: List<ScopeFilter>, onDismiss: () -> Unit) {
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title = null) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(FILTER_TITLE, style = TypeScale.title, color = FieldTheme.textPrimary, modifier = Modifier.weight(1f))
                if (filters.any { it.selected }) {
                    YzButton(
                        FILTER_RESET,
                        onClick = { filters.filter { it.selected }.forEach { it.onChange(false) } },
                        look = ButtonLook.TEXT,
                    )
                }
            }
            RecordGroup {
                filters.forEach { SwitchRow(it.label, it.selected, it.onChange) }
            }
            PrimaryButton(title = "הצגת האירועים", onClick = onDismiss, large = true)
        }
    }
}

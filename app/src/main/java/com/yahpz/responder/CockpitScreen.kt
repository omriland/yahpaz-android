package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yahpz.domain.COCKPIT_CAPTION
import com.yahpz.domain.COCKPIT_EMPTY
import com.yahpz.domain.COCKPIT_LOAD_FAILED
import com.yahpz.domain.COCKPIT_LOAD_FAILED_CAPTION
import com.yahpz.domain.COCKPIT_MAPS_FAILED
import com.yahpz.domain.COCKPIT_NEW_EVENT_TITLE
import com.yahpz.domain.COCKPIT_NO_LOCATION
import com.yahpz.domain.COCKPIT_NO_RESULTS
import com.yahpz.domain.COCKPIT_OPEN_MAPS
import com.yahpz.domain.COCKPIT_SEARCH_PLACEHOLDER
import com.yahpz.domain.COCKPIT_TITLE
import com.yahpz.domain.CockpitDeleteClick
import com.yahpz.domain.CockpitDeleteViewer
import com.yahpz.domain.StampTone
import com.yahpz.domain.blocksAssignedVolunteerEdit
import com.yahpz.domain.cockpitDeleteBlock
import com.yahpz.domain.cockpitDeleteClick
import com.yahpz.domain.cockpitDeleteHint
import com.yahpz.domain.cockpitMapsOpenUris
import com.yahpz.domain.cockpitOwnParticipation
import com.yahpz.domain.cockpitReelPlace
import com.yahpz.domain.cockpitResponderSummary
import com.yahpz.domain.eventStamp
import com.yahpz.domain.filterCockpitEventsByQuery
import com.yahpz.domain.formatCockpitAge
import com.yahpz.domain.formatCockpitClock
import com.yahpz.domain.mineFillCtaLabel
import com.yahpz.domain.shouldShowCockpitDelete
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CockpitScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var events by remember { mutableStateOf<List<CockpitEventListItem>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<CockpitEventListItem?>(null) }
    var assignedEditBlocked by remember { mutableStateOf(false) }
    var mapsError by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }

    BackHandler(onBack = onBack)

    LaunchedEffect(reloadKey) {
        failed = false
        runCatching { YahpazAPI.fetchCockpitEvents() }
            .onSuccess {
                events = it
                now = Instant.now()
                failed = false
            }
            .onFailure {
                failed = true
                if (events == null) events = emptyList()
            }
        refreshing = false
    }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000)
            now = Instant.now()
        }
    }

    val inputs = events.orEmpty().map { it.asInput }
    val filteredInputs = filterCockpitEventsByQuery(inputs, query)
    val byId = events.orEmpty().associateBy { it.id }
    val filtered = filteredInputs.mapNotNull { byId[it.id] }

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(COCKPIT_TITLE, sub = COCKPIT_CAPTION, onBack = onBack) {
            if (ui.canManageUnit) {
                YzIconButton(YzIcons.Map, "למפה", onClick = { app.setToolsDestination(ToolsDestination.MAP) })
            }
        }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                reloadKey += 1
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            CockpitContent(
                events = filtered.takeIf { events != null },
                failed = failed,
                query = query,
                onQuery = { query = it },
                now = now,
                onOpen = { detail = it },
                onReload = { reloadKey += 1 },
            )
            if (ui.canManageUnit) {
                PrimaryCreateFab(
                    label = COCKPIT_NEW_EVENT_TITLE,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    onClick = { app.setToolsDestination(ToolsDestination.NEW_EVENT) },
                )
            }
        }
    }

    detail?.let { opened ->
        val current = events.orEmpty().firstOrNull { it.id == opened.id } ?: opened
        val input = current.asInput
        val stamp = eventStamp(current.status)
        val mine = cockpitOwnParticipation(input.responders, ui.userId)
        val mapUris = cockpitMapsOpenUris(
            current.locationLat,
            current.locationLng,
            current.road?.name,
            current.location,
        )
        val deleteViewer = CockpitDeleteViewer(userId = ui.userId, isAdmin = ui.canAdmin)
        val deleteBlock = cockpitDeleteBlock(
            current.responders.size,
            current.shiftLeadId,
            deleteViewer,
        )
        var confirmDelete by remember(current.id) { mutableStateOf(false) }
        var deleting by remember(current.id) { mutableStateOf(false) }
        var deleteHint by remember(current.id) { mutableStateOf<String?>(null) }
        AdaptiveBottomSheet(onDismissRequest = {
            detail = null
            mapsError = null
        }) {
            SheetBody(title = null) {
                RecordHead(
                    title = current.eventType?.name ?: COCKPIT_NEW_EVENT_TITLE,
                    meta = cockpitReelPlace(current.road?.name, current.location).orEmpty(),
                    stamp = stamp,
                )
                if (current.freeze.isFrozen) FrozenEventMark(current.freeze)
                RecordGroup {
                    Column(Modifier.padding(horizontal = 4.dp)) {
                        LedgerRow("מספר אירוע", current.policeEventId.orEmpty())
                        LedgerRow("שעה", formatCockpitClock(current.createdAt))
                        LedgerRow("גיל", formatCockpitAge(current.createdAt, now))
                        EventLeadLedgerRows(current.shiftLead, current.secondaryLeads)
                        LedgerRow("מתנדבים", cockpitResponderSummary(input.responders))
                        if (current.locationLat != null && current.locationLng != null) {
                            LedgerRow(
                                "קואורדינטות",
                                "${current.locationLat}, ${current.locationLng}",
                            )
                        }
                    }
                }
                mapsError?.let {
                    NoteBox(it, tone = NoteTone.WARN)
                }
                GhostButton(
                    title = COCKPIT_OPEN_MAPS,
                    icon = YzIcons.Navigate,
                    onClick = {
                        mapsError = null
                        if (mapUris.isEmpty()) {
                            mapsError = COCKPIT_NO_LOCATION
                        } else {
                            if (!openFirstMap(context, mapUris)) mapsError = COCKPIT_MAPS_FAILED
                        }
                    },
                )
                mine?.let { status ->
                    mineFillCtaLabel(status)?.let { label ->
                        PrimaryButton(title = label, onClick = {
                            val id = current.id
                            detail = null
                            app.openFill(id)
                        })
                    }
                }
                if (ui.canManageUnit) {
                    PrimaryButton(
                        title = if (current.responders.isEmpty()) "שיבוץ ועריכה" else "עריכה",
                        icon = YzIcons.Edit,
                        onClick = {
                            if (current.blocksAssignedVolunteerEdit(ui.userId)) {
                                assignedEditBlocked = true
                            } else {
                                val id = current.id
                                detail = null
                                app.openEditEvent(id)
                            }
                        },
                    )
                }
                EventDeleteControls(
                    visible = ui.canManageUnit && shouldShowCockpitDelete(deleteBlock),
                    confirmArmed = confirmDelete,
                    hint = deleteHint,
                    deleting = deleting,
                    onClick = {
                        when (
                            val result = cockpitDeleteClick(
                                armed = confirmDelete,
                                responderCount = current.responders.size,
                                shiftLeadId = current.shiftLeadId,
                                viewer = deleteViewer,
                            )
                        ) {
                            is CockpitDeleteClick.Blocked -> {
                                confirmDelete = false
                                deleteHint = cockpitDeleteHint(result.block)
                            }
                            CockpitDeleteClick.Arm -> {
                                confirmDelete = true
                                deleteHint = cockpitDeleteHint(null)
                            }
                            CockpitDeleteClick.Delete -> {
                                val id = current.id
                                scope.launch {
                                    deleting = true
                                    val error = app.deleteUnitEvent(id)
                                    deleting = false
                                    if (error != null) {
                                        deleteHint = error
                                        confirmDelete = false
                                        app.showToast(error, StampTone.PENDING)
                                    } else {
                                        detail = null
                                        reloadKey += 1
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }

    if (assignedEditBlocked) {
        AssignedVolunteerEditBlockedSheet(onDismiss = { assignedEditBlocked = false })
    }
}

/** The open events. [events] is null until the first answer. */
@Composable
internal fun CockpitContent(
    events: List<CockpitEventListItem>?,
    failed: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    now: Instant,
    onOpen: (CockpitEventListItem) -> Unit,
    onReload: () -> Unit,
) {
    val searching = query.isNotBlank()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = LIST_END_ROOM),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SearchField(query, onQuery, COCKPIT_SEARCH_PLACEHOLDER)
        if (failed && !events.isNullOrEmpty()) {
            NoteBox(COCKPIT_LOAD_FAILED, tone = NoteTone.WARN, actionTitle = "ניסיון נוסף", onAction = onReload)
        }
        when {
            events == null && !failed -> LoadingBlock("טוען את הקוקפיט…")
            events.isNullOrEmpty() && failed -> EmptyState(
                title = COCKPIT_LOAD_FAILED,
                caption = COCKPIT_LOAD_FAILED_CAPTION,
                actionTitle = "ניסיון נוסף",
                onAction = onReload,
            )
            events.isNullOrEmpty() -> EmptyState(
                title = if (searching) COCKPIT_NO_RESULTS else COCKPIT_EMPTY,
                actionTitle = "ניקוי חיפוש".takeIf { searching },
                onAction = { onQuery("") }.takeIf { searching },
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHead("פתוחים עכשיו", count = events.size)
                RecordGroup { events.forEach { event -> CockpitEventRow(event, now, query) { onOpen(event) } } }
            }
        }
    }
}

@Composable
private fun CockpitEventRow(event: CockpitEventListItem, now: Instant, query: String, onOpen: () -> Unit) {
    val unassigned = event.responders.isEmpty()
    val lead = event.secondaryLeads.leadsCaptionWith(event.shiftLead).takeIf { it.isNotBlank() }
    RecordRow(
        title = event.eventType?.name ?: COCKPIT_NEW_EVENT_TITLE,
        meta = listOfNotNull(event.location?.takeIf { it.isNotBlank() }, event.policeEventId?.takeIf { it.isNotBlank() })
            .joinToString(" · ").ifEmpty { null },
        onClick = onOpen,
        topAligned = true,
        highlight = query,
        leading = { RoadSign(event.road?.name) },
        titleEnd = {
            Text(
                formatCockpitAge(event.createdAt, now),
                style = TypeScale.meta,
                color = if (unassigned) FieldTheme.alert else FieldTheme.textSecondary,
            )
        },
        below = {
            lead?.let { Text("אחמ״ש $it", style = TypeScale.meta, color = FieldTheme.textSecondary) }
            Text(
                cockpitResponderSummary(event.responders.map { it.asInput }),
                style = TypeScale.meta,
                color = if (unassigned) FieldTheme.alert else FieldTheme.textSecondary,
            )
            if (event.freeze.isFrozen) FrozenEventMark(event.freeze)
        },
    )
}

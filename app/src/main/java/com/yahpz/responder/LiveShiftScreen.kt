package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EventStatus
import com.yahpz.domain.LIVE_SHIFT_ACTIVE_STAMP
import com.yahpz.domain.LIVE_SHIFT_LOADING
import com.yahpz.domain.LIVE_SHIFT_LOAD_FAILED
import com.yahpz.domain.LIVE_SHIFT_NEW_EVENT_ACTION
import com.yahpz.domain.LIVE_SHIFT_NOT_AVAILABLE
import com.yahpz.domain.LIVE_SHIFT_NO_EVENTS
import com.yahpz.domain.LIVE_SHIFT_ODOMETER_ACTION
import com.yahpz.domain.LIVE_SHIFT_RETRY
import com.yahpz.domain.LIVE_SHIFT_UNNAMED_CREW_MEMBER
import com.yahpz.domain.LookupOption
import com.yahpz.domain.OdometerUnit
import com.yahpz.domain.ReportField
import com.yahpz.domain.SHIFT_EVENT_CANCELLED_TOAST
import com.yahpz.domain.SHIFT_EVENT_CANCEL_ACTION
import com.yahpz.domain.SHIFT_EVENT_CANCEL_BLOCKED
import com.yahpz.domain.SHIFT_EVENT_CANCEL_BODY
import com.yahpz.domain.SHIFT_EVENT_CANCEL_KEEP
import com.yahpz.domain.SHIFT_EVENT_CANCEL_TITLE
import com.yahpz.domain.SHIFT_EVENT_DELETE_ACTION
import com.yahpz.domain.SHIFT_EVENT_DELETE_BODY
import com.yahpz.domain.SHIFT_EVENT_DELETE_CANCEL
import com.yahpz.domain.SHIFT_EVENT_DELETE_TITLE
import com.yahpz.domain.SHIFT_EVENT_MENU_LABEL
import com.yahpz.domain.SHIFT_KIND_LABELS
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftEventCancelControl
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.StampTone
import com.yahpz.domain.canCreateShiftEvent
import com.yahpz.domain.canDeleteShiftEvent
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatDayHeading
import com.yahpz.domain.formatJerusalemTimeOfDay
import com.yahpz.domain.formatNumber
import com.yahpz.domain.isShiftBornEventEmpty
import com.yahpz.domain.liveShiftStamp
import com.yahpz.domain.shiftClockLeftLabel
import com.yahpz.domain.shiftEventCancelControl
import com.yahpz.domain.shiftProgress
import com.yahpz.domain.shiftReportGaps
import com.yahpz.domain.shiftReportProgress
import com.yahpz.domain.shiftTimeLeftLabel
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal const val CLOCK_TICK_MS = 60_000L

data class LiveShiftEvent(
    val id: String,
    val typeName: String,
    val location: String?,
    val roadName: String? = null,
    val openedAt: Instant?,
    val empty: Boolean,
    val done: Boolean,
    val stamp: StampDescriptor,
    val cancelled: Boolean = false,
    val treatedCount: Int = 0,
    /** What the shared report still misses, in form order. */
    val gaps: List<ReportField> = emptyList(),
)

data class LiveShiftPerson(val id: String?, val name: String, val callsign: String?, val phone: String?, val isViewer: Boolean = false)

data class LiveShiftState(
    val shift: ShiftListItem,
    val phase: ShiftPhase,
    val now: Instant,
    val events: List<LiveShiftEvent>,
    val crew: List<LiveShiftPerson>,
    val canManage: Boolean,
)

class LiveShiftActions(
    val refresh: suspend () -> Unit,
    val openNewEvent: () -> Unit,
    val openEvent: (String) -> Unit,
    /** Deletes the event; the answer is the refusal to show, or null when it is gone. */
    val deleteEvent: suspend (String) -> String?,
    /** Marks the event as cancelled; the answer is the refusal to show, or null when it is done. */
    val cancelEvent: suspend (String) -> String?,
    val openOdometer: () -> Unit,
    val showError: (String) -> Unit = {},
    /** Asks only for what one event's report still misses. */
    val fillEvent: (ReportFillRequest) -> Unit = {},
    val openPerson: (userId: String) -> Unit = {},
)

private sealed interface LiveShiftLoad {
    data object Loading : LiveShiftLoad
    data object Failed : LiveShiftLoad
    data object Missing : LiveShiftLoad
    data class Ready(val shift: ShiftListItem) : LiveShiftLoad
}

private fun parseCreatedAt(value: String?): Instant? =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

private fun ShiftBornEvent.toLiveShiftEvent(roadNames: Map<String, String>) = LiveShiftEvent(
    id = id,
    typeName = eventType?.name.orEmpty(),
    location = location?.takeIf { it.isNotBlank() },
    roadName = roadId?.let(roadNames::get),
    openedAt = parseCreatedAt(createdAt),
    empty = isShiftBornEventEmpty(snapshot),
    done = status == EventStatus.DONE,
    stamp = stamp,
    cancelled = isCancelled,
    treatedCount = treated.size,
    gaps = shiftReportGaps(
        ShiftBornFillDraft(roadId = roadId.orEmpty(), location = location.orEmpty(), treatmentDetail = treatmentDetail.orEmpty()),
        isCancelled,
    ).keys.toList(),
)

private fun ShiftListItem.liveShiftState(now: Instant, ui: AppUiState): LiveShiftState {
    val roadNames = ui.lookups.roads.associate { it.id to it.name }
    val phones = ui.contacts.associate { it.id to it.phone }
    return LiveShiftState(
        shift = this,
        phase = phase(now),
        now = now,
        events = bornEvents.map { it.toLiveShiftEvent(roadNames) }.sortedByDescending { it.openedAt },
        crew = responders.map { person ->
            LiveShiftPerson(
                id = person.responderId,
                name = person.profile?.fullName?.takeIf { it.isNotBlank() } ?: LIVE_SHIFT_UNNAMED_CREW_MEMBER,
                callsign = person.profile?.callsign?.takeIf { it.isNotBlank() },
                phone = phones[person.responderId],
                isViewer = person.responderId == ui.userId,
            )
        },
        canManage = ui.canManageUnit,
    )
}

/** A shift with hours, opened from the shift lists or the on-shift bar. */
@Composable
fun LiveShiftScreen(shiftId: String, app: AppModel, ui: AppUiState, onBack: () -> Unit, besideList: Boolean = false) {
    val scope = rememberCoroutineScope()
    var load by remember(shiftId) { mutableStateOf<LiveShiftLoad>(LiveShiftLoad.Loading) }
    val now = rememberMinuteClock()
    var newEventOpen by remember(shiftId) { mutableStateOf(false) }
    var odometerOpen by remember(shiftId) { mutableStateOf(false) }
    var filling by remember(shiftId) { mutableStateOf<ReportFillRequest?>(null) }
    var person by remember(shiftId) { mutableStateOf<UnitContact?>(null) }

    suspend fun reload() {
        load = try {
            YahpazAPI.fetchLiveShift(shiftId)?.let { LiveShiftLoad.Ready(it) } ?: LiveShiftLoad.Missing
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            load as? LiveShiftLoad.Ready ?: LiveShiftLoad.Failed
        }
        app.refreshShiftBar()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { reload() } }
    LaunchedEffect(shiftId) { reload() }
    LaunchedEffect(Unit) {
        if (ui.lookups.isEmpty && !ui.lookupsLoading) app.reloadLookups()
    }

    val ready = (load as? LiveShiftLoad.Ready)?.shift
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(
            title = ready?.title.orEmpty(),
            sub = ready?.let(::shiftSubtitle),
            onBack = onBack,
            backLabel = if (besideList) "סגירה" else BACK_LABEL,
            backIcon = if (besideList) YzIcons.Close else YzIcons.Back,
            actions = {
                if (ready != null && ui.canManageUnit) YzIconButton(YzIcons.Edit, SHIFT_EDIT_LABEL, onClick = { app.openEditShift(shiftId) })
            },
        )
        when (load) {
            LiveShiftLoad.Loading -> LoadingBlock(LIVE_SHIFT_LOADING, Modifier.padding(16.dp))
            LiveShiftLoad.Failed -> EmptyState(
                title = LIVE_SHIFT_LOAD_FAILED,
                modifier = Modifier.padding(16.dp),
                actionTitle = LIVE_SHIFT_RETRY,
                onAction = { scope.launch { reload() } },
            )
            LiveShiftLoad.Missing -> EmptyState(LIVE_SHIFT_NOT_AVAILABLE, Modifier.padding(16.dp))
            is LiveShiftLoad.Ready -> LiveShiftContent(
                state = checkNotNull(ready).liveShiftState(now, ui),
                actions = LiveShiftActions(
                    refresh = { reload() },
                    openNewEvent = { newEventOpen = true },
                    openEvent = app::openShiftBornFill,
                    deleteEvent = { eventId -> deleteLiveShiftEvent(eventId) { reload() } },
                    cancelEvent = { eventId -> cancelLiveShiftEvent(eventId, app) { reload() } },
                    openOdometer = { odometerOpen = true },
                    showError = { app.showToast(it, StampTone.PENDING) },
                    fillEvent = { filling = it },
                    openPerson = { id -> person = ui.contacts.firstOrNull { it.id == id } },
                ),
            )
        }
    }
    if (newEventOpen) {
        NewShiftEventFlow(
            shiftId = shiftId,
            types = ui.lookups.eventTypes,
            onOpened = { eventId ->
                newEventOpen = false
                app.openShiftBornFill(eventId)
            },
            onDismiss = { newEventOpen = false },
        )
    }
    filling?.let { request ->
        ReportFillSheet(
            request = request,
            ui = ui,
            actions = remember(app) { ReportFillActions.of(app) },
            onDismiss = {
                filling = null
                scope.launch { reload() }
            },
        )
    }
    person?.let { ContactCard(it, it.id == ui.userId, app::showToast, onDismiss = { person = null }) }
    if (odometerOpen && ready != null) {
        ShiftOdometerSheet(
            shift = ready,
            app = app,
            roles = ui.roles,
            onDismiss = {
                odometerOpen = false
                scope.launch { reload() }
            },
        )
    }
}

private fun shiftSubtitle(shift: ShiftListItem): String = listOfNotNull(
    "${shiftDayName(shift.shiftDate)} ${formatDate(shift.shiftDate).take(5)}",
    shift.shiftLead?.fullName?.takeIf { it.isNotBlank() }?.let { "אחמ״ש $it" },
).joinToString(" · ")

private suspend fun deleteLiveShiftEvent(eventId: String, reload: suspend () -> Unit): String? {
    val result = YahpazAPI.deleteEmptyShiftEvent(eventId)
    if (result.isFailure) return result.exceptionOrNull()?.message
    reload()
    return null
}

private suspend fun cancelLiveShiftEvent(eventId: String, app: AppModel, reload: suspend () -> Unit): String? {
    val result = YahpazAPI.cancelShiftEvent(eventId)
    if (result.isFailure) return result.exceptionOrNull()?.message
    app.showToast(SHIFT_EVENT_CANCELLED_TOAST)
    reload()
    return null
}

/** One tap on a type creates the event; the sheet stays open with the refusal when the server says no. */
@Composable
fun NewShiftEventFlow(
    shiftId: String,
    types: List<LookupOption>,
    onOpened: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    NewShiftEventSheet(
        types = types,
        errorMessage = errorMessage,
        onPick = { type ->
            if (!creating) {
                scope.launch {
                    creating = true
                    errorMessage = null
                    YahpazAPI.createShiftEvent(shiftId, type.id).fold(
                        onSuccess = onOpened,
                        onFailure = { errorMessage = it.message },
                    )
                    creating = false
                }
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun LiveShiftContent(state: LiveShiftState, actions: LiveShiftActions) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var pendingChange by remember { mutableStateOf<ShiftEventChange?>(null) }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                actions.refresh()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().background(FieldTheme.page),
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (state.phase == ShiftPhase.ACTIVE) RunningShiftBoard(state, actions.openOdometer) else ShiftRecordBoard(state, actions.openOdometer)
                ShiftEvents(state, actions, onAsk = { pendingChange = it })
                ShiftCrew(state, actions)
            }
            if (canCreateShiftEvent(state.shift.crewWindow, state.now)) {
                ActionDock { PrimaryButton(LIVE_SHIFT_NEW_EVENT_ACTION, actions.openNewEvent, icon = YzIcons.Plus, large = true) }
            }
        }
    }

    pendingChange?.let { change ->
        ConfirmEventChangeDialog(
            kind = change.kind,
            onConfirm = {
                when (change.kind) {
                    ShiftEventChangeKind.DELETE -> actions.deleteEvent(change.eventId)
                    ShiftEventChangeKind.CANCEL -> actions.cancelEvent(change.eventId)
                }
            },
            onClose = { pendingChange = null },
        )
    }
}

private enum class ShiftEventChangeKind(val title: String, val body: String, val action: String, val keep: String) {
    DELETE(SHIFT_EVENT_DELETE_TITLE, SHIFT_EVENT_DELETE_BODY, EVENT_DELETE_ACTION, SHIFT_EVENT_DELETE_CANCEL),
    CANCEL(SHIFT_EVENT_CANCEL_TITLE, SHIFT_EVENT_CANCEL_BODY, SHIFT_EVENT_CANCEL_ACTION, SHIFT_EVENT_CANCEL_KEEP),
}

/** A change the person asked for and has not confirmed yet. */
private data class ShiftEventChange(val eventId: String, val kind: ShiftEventChangeKind)

/** How much of the shift is left, and the readings of its vehicle. */
@Composable
private fun RunningShiftBoard(state: LiveShiftState, onOdometer: () -> Unit) {
    val shift = state.shift
    val window = shift.toShiftWindow() ?: return
    NavyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Beacon()
            Text(LIVE_SHIFT_ACTIVE_STAMP, style = TypeScale.bodyStrong, color = FieldTheme.onNavy, modifier = Modifier.weight(1f))
            Text(shift.hoursLabel().orEmpty(), style = TypeScale.meta, color = FieldTheme.onNavyMuted)
        }
        Meter(
            shiftProgress(window.startsAt, window.endsAt, state.now),
            track = FieldTheme.onNavy.copy(alpha = 0.2f),
            fill = FieldTheme.go,
        )
        Text(shiftClockLeftLabel(window.endsAt, state.now), style = TypeScale.meta, color = FieldTheme.onNavyMuted)
        HorizontalDivider(color = FieldTheme.onNavy.copy(alpha = 0.2f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(LIVE_SHIFT_ODOMETER_ACTION, style = TypeScale.bodyStrong, color = FieldTheme.onNavy)
                Text(odometerLine(shift), style = TypeScale.meta, color = FieldTheme.onNavyMuted)
            }
            YzButton("הזנה", onOdometer, look = ButtonLook.ON_NAVY_OUTLINE, small = true)
        }
    }
}

private fun odometerLine(shift: ShiftListItem): String {
    val start = shift.odometerStart?.let { "התחלה ${formatNumber(it)}" } ?: "התחלה עוד לא הוזנה"
    val end = shift.odometerEnd?.let { "סיום ${formatNumber(it)}" } ?: "סיום עוד לא הוזן"
    if (shift.odometerStart == null && shift.odometerEnd == null) return "עוד לא הוזנו"
    return if (shift.readingsUnit == OdometerUnit.KM) "$start · $end" else "$start · $end (${shift.readingsUnit.label})"
}

/** A shift that is not running now: planned, waiting for its last documents, or closed. */
@Composable
private fun ShiftRecordBoard(state: LiveShiftState, onOdometer: () -> Unit) {
    val shift = state.shift
    RecordHead(
        // The bar above already names the shift.
        title = shift.hoursLabel() ?: "בלי שעות",
        meta = formatDayHeading(shift.shiftDate),
        stamp = liveShiftStamp(state.phase, shift.logStatus(state.now)),
    )
    if (shift.crewWindow.isReopened(state.now)) {
        ReopenedNote(shift)
    } else if (state.phase == ShiftPhase.FINISHING) {
        shift.toShiftWindow()?.let { window ->
            NoteBox("אפשר להשלים תיעוד, ${shiftTimeLeftLabel(state.phase, window.endsAt, state.now)}.", icon = YzIcons.Clock)
        }
    }
    FieldCard { ShiftFacts(shift) }
    GhostButton(LIVE_SHIFT_ODOMETER_ACTION, onOdometer, icon = YzIcons.Gauge)
}

@Composable
private fun ShiftEvents(state: LiveShiftState, actions: LiveShiftActions, onAsk: (ShiftEventChange) -> Unit) {
    val window = state.shift.crewWindow
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("אירועי המשמרת", count = state.events.size)
        RecordGroup {
            if (state.events.isEmpty()) EmptyLine(LIVE_SHIFT_NO_EVENTS)
            state.events.forEach { event ->
                ShiftEventRow(
                    event = event,
                    mayDelete = canDeleteShiftEvent(state.canManage, window, event.empty, event.done, state.now),
                    cancelControl = shiftEventCancelControl(event.cancelled, event.treatedCount, window.isEventWindowOpen(state.now)),
                    mayWrite = state.canManage || window.isEventWindowOpen(state.now) || !window.hasHours,
                    onOpen = { actions.openEvent(event.id) },
                    onFill = { actions.fillEvent(ReportFillRequest(event.id, shiftBorn = true, asked = it)) },
                    onAsk = { kind -> onAsk(ShiftEventChange(event.id, kind)) },
                )
            }
        }
    }
}

@Composable
private fun ShiftEventRow(
    event: LiveShiftEvent,
    mayDelete: Boolean,
    cancelControl: ShiftEventCancelControl,
    mayWrite: Boolean,
    onOpen: () -> Unit,
    onFill: (List<ReportField>) -> Unit,
    onAsk: (ShiftEventChangeKind) -> Unit,
) {
    val hasMenu = mayDelete || cancelControl != ShiftEventCancelControl.HIDDEN
    val progress = shiftReportProgress(event.gaps)
    val closed = event.cancelled || (event.done && event.gaps.isEmpty())
    WorkItem(
        title = event.typeName.ifEmpty { "אירוע" },
        lines = listOf(listOfNotNull(event.openedAt?.let(::formatJerusalemTimeOfDay), event.location ?: "בלי מיקום").joinToString(" · ")),
        statuses = listOf(
            when {
                event.cancelled -> WorkStatus("בוטל")
                closed -> WorkStatus("הושלם", StatusTone.DONE, YzIcons.Check)
                else -> WorkStatus(progress.line, StatusTone.DUE, YzIcons.Alert)
            },
        ),
        onOpen = onOpen,
        leading = { RoadSign(event.roadName) },
        action = WorkAction(progress.actionLabel, progress.actionName) {
            if (progress.asked.isEmpty()) onOpen() else onFill(progress.asked)
        }.takeIf { !closed && mayWrite },
        menu = if (hasMenu) ({ ShiftEventMenu(mayDelete, cancelControl, onAsk) }) else null,
        inset = false,
    )
}

/** Delete and cancel sit behind a small menu, away from the tap that opens the report. */
@Composable
private fun ShiftEventMenu(mayDelete: Boolean, cancelControl: ShiftEventCancelControl, onAsk: (ShiftEventChangeKind) -> Unit) {
    OverflowMenu(SHIFT_EVENT_MENU_LABEL) { close ->
        fun choose(kind: ShiftEventChangeKind) {
            close()
            onAsk(kind)
        }
        if (cancelControl != ShiftEventCancelControl.HIDDEN) {
            val blocked = cancelControl == ShiftEventCancelControl.BLOCKED_TREATED
            MenuItem(
                SHIFT_EVENT_CANCEL_ACTION,
                YzIcons.Close,
                enabled = !blocked,
                note = SHIFT_EVENT_CANCEL_BLOCKED.takeIf { blocked },
            ) { choose(ShiftEventChangeKind.CANCEL) }
        }
        if (mayDelete) MenuItem(SHIFT_EVENT_DELETE_ACTION, YzIcons.Trash, danger = true) { choose(ShiftEventChangeKind.DELETE) }
    }
}

@Composable
private fun ShiftCrew(state: LiveShiftState, actions: LiveShiftActions) {
    val lead = state.shift.shiftLead
    val crew = state.crew.filterNot { it.callsign != null && it.callsign == lead?.callsign }
    val leadInCrew = state.crew.firstOrNull { it.callsign != null && it.callsign == lead?.callsign }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("הצוות", count = crew.size + if (lead?.display != null) 1 else 0)
        RecordGroup {
            lead?.takeIf { it.display != null }?.let {
                val person = leadInCrew ?: LiveShiftPerson(id = null, it.fullName.orEmpty(), it.callsign, phone = null)
                CrewRow(person, role = "אחמ״ש המשמרת", actions)
            }
            crew.forEach { CrewRow(it, role = null, actions) }
        }
    }
}

@Composable
private fun CrewRow(person: LiveShiftPerson, role: String?, actions: LiveShiftActions) = RecordRow(
    title = if (person.isViewer) "${person.name} (הפרופיל שלי)" else person.name,
    meta = listOfNotNull(role, person.callsign?.let { "או״ק $it" }).joinToString(" · "),
    onClick = person.id?.let { { actions.openPerson(it) } },
    leading = { Avatar(person.name) },
    trailing = if (person.isViewer) null else ({ CallButton(person.name, person.phone, actions.showError) }),
)

@Composable
private fun ConfirmEventChangeDialog(
    kind: ShiftEventChangeKind,
    onConfirm: suspend () -> String?,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    ConfirmDialog(
        title = kind.title,
        text = kind.body,
        confirmTitle = kind.action,
        dismissTitle = kind.keep,
        onConfirm = {
            scope.launch {
                working = true
                error = onConfirm()
                working = false
                if (error == null) onClose()
            }
        },
        onDismiss = onClose,
        danger = true,
        busy = working,
        error = error,
    )
}

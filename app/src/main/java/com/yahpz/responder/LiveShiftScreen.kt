package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EventStatus
import com.yahpz.domain.LIVE_SHIFT_BACK
import com.yahpz.domain.LIVE_SHIFT_LOADING
import com.yahpz.domain.LIVE_SHIFT_LOAD_FAILED
import com.yahpz.domain.LIVE_SHIFT_NEW_EVENT_ACTION
import com.yahpz.domain.LIVE_SHIFT_NOT_AVAILABLE
import com.yahpz.domain.LIVE_SHIFT_NO_EVENTS
import com.yahpz.domain.LIVE_SHIFT_ODOMETER_ACTION
import com.yahpz.domain.LIVE_SHIFT_RETRY
import com.yahpz.domain.LIVE_SHIFT_UNNAMED_CREW_MEMBER
import com.yahpz.domain.LookupOption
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
import com.yahpz.domain.ShiftEventCancelControl
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.canCreateShiftEvent
import com.yahpz.domain.canDeleteShiftEvent
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatJerusalemTimeOfDay
import com.yahpz.domain.hebrewWeekdayLetter
import com.yahpz.domain.isShiftBornEventEmpty
import com.yahpz.domain.liveShiftCrewTitle
import com.yahpz.domain.liveShiftEventTypeLabel
import com.yahpz.domain.liveShiftEventsTitle
import com.yahpz.domain.liveShiftOpenedAtLabel
import com.yahpz.domain.liveShiftStamp
import com.yahpz.domain.shiftEventCancelControl
import com.yahpz.domain.shiftReopenLine
import com.yahpz.domain.shiftTimeLeftLabel
import com.yahpz.domain.shiftWindowPhase
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MinTouchTarget = 48.dp
internal const val CLOCK_TICK_MS = 60_000L

data class LiveShiftEvent(
    val id: String,
    val typeName: String,
    val location: String?,
    val openedAt: Instant?,
    val empty: Boolean,
    val done: Boolean,
    val stamp: StampDescriptor,
    val cancelled: Boolean = false,
    val treatedCount: Int = 0,
)

data class LiveShiftState(
    val shift: ShiftListItem,
    val phase: ShiftPhase,
    val now: Instant,
    val events: List<LiveShiftEvent>,
    val crewNames: List<String>,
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
)

private sealed interface LiveShiftLoad {
    data object Loading : LiveShiftLoad
    data object Failed : LiveShiftLoad
    data object Missing : LiveShiftLoad
    data class Ready(val shift: ShiftListItem) : LiveShiftLoad
}

private fun parseCreatedAt(value: String?): Instant? =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

private fun ShiftBornEvent.toLiveShiftEvent() = LiveShiftEvent(
    id = id,
    typeName = eventType?.name.orEmpty(),
    location = location?.takeIf { it.isNotBlank() },
    openedAt = parseCreatedAt(createdAt),
    empty = isShiftBornEventEmpty(snapshot),
    done = status == EventStatus.DONE,
    stamp = stamp,
    cancelled = isCancelled,
    treatedCount = treated.size,
)

private fun ShiftListItem.liveShiftState(now: Instant, canManage: Boolean) = LiveShiftState(
    shift = this,
    phase = toShiftWindow().let { shiftWindowPhase(it?.startsAt, it?.endsAt, now) },
    now = now,
    events = bornEvents.map { it.toLiveShiftEvent() }.sortedByDescending { it.openedAt },
    crewNames = responders.map { it.profile?.display ?: LIVE_SHIFT_UNNAMED_CREW_MEMBER },
    canManage = canManage,
)

private fun ShiftListItem.hoursLabel(): String? {
    val window = toShiftWindow() ?: return null
    return "${formatJerusalemTimeOfDay(window.startsAt)}–${formatJerusalemTimeOfDay(window.endsAt)}"
}

/** A shift with hours, opened from the shift lists or the on-shift bar. */
@Composable
fun LiveShiftScreen(shiftId: String, app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var load by remember(shiftId) { mutableStateOf<LiveShiftLoad>(LiveShiftLoad.Loading) }
    var now by remember { mutableStateOf(Instant.now()) }
    var newEventOpen by remember(shiftId) { mutableStateOf(false) }
    var odometerOpen by remember(shiftId) { mutableStateOf(false) }

    suspend fun reload() {
        now = Instant.now()
        load = try {
            YahpazAPI.fetchLiveShift(shiftId)?.let { LiveShiftLoad.Ready(it) } ?: LiveShiftLoad.Missing
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            load as? LiveShiftLoad.Ready ?: LiveShiftLoad.Failed
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { reload() } }
    LaunchedEffect(shiftId) { reload() }
    LaunchedEffect(Unit) {
        if (ui.lookups.isEmpty && !ui.lookupsLoading) app.reloadLookups()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MS)
            now = Instant.now()
        }
    }
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = MinTouchTarget).padding(horizontal = 8.dp)) {
            Text(LIVE_SHIFT_BACK, color = FieldTheme.accent, style = TypeScale.body)
        }
        when (val current = load) {
            LiveShiftLoad.Loading -> LoadingBlock(LIVE_SHIFT_LOADING)
            LiveShiftLoad.Failed -> EmptyState(
                title = LIVE_SHIFT_LOAD_FAILED,
                actionTitle = LIVE_SHIFT_RETRY,
                onAction = { scope.launch { reload() } },
            )
            LiveShiftLoad.Missing -> EmptyState(title = LIVE_SHIFT_NOT_AVAILABLE)
            is LiveShiftLoad.Ready -> {
                val actions = LiveShiftActions(
                    refresh = { reload() },
                    openNewEvent = { newEventOpen = true },
                    openEvent = app::openShiftBornFill,
                    deleteEvent = { eventId -> deleteLiveShiftEvent(eventId) { reload() } },
                    cancelEvent = { eventId -> cancelLiveShiftEvent(eventId, app) { reload() } },
                    openOdometer = { odometerOpen = true },
                )
                LiveShiftContent(current.shift.liveShiftState(now, ui.canManageUnit), actions)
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
                if (odometerOpen) {
                    ShiftOdometerSheet(
                        shift = current.shift,
                        app = app,
                        roles = ui.roles,
                        onDismiss = {
                            odometerOpen = false
                            scope.launch { reload() }
                        },
                    )
                }
            }
        }
    }
}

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
private fun NewShiftEventFlow(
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

@OptIn(ExperimentalMaterial3Api::class)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ShiftHeader(state)
            if (canCreateShiftEvent(state.shift.crewWindow, state.now)) {
                PrimaryButton(
                    title = LIVE_SHIFT_NEW_EVENT_ACTION,
                    onClick = actions.openNewEvent,
                    modifier = Modifier.heightIn(min = MinTouchTarget),
                )
            }
            EventsCard(state, actions.openEvent, onAsk = { pendingChange = it })
            CrewCard(state.crewNames)
            GhostButton(
                title = LIVE_SHIFT_ODOMETER_ACTION,
                onClick = actions.openOdometer,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            )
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

@Composable
private fun ShiftHeader(state: LiveShiftState) {
    val shift = state.shift
    val timeLeft = shift.toShiftWindow()?.let { shiftTimeLeftLabel(state.phase, it.endsAt, state.now) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(shift.title, style = TypeScale.title, color = FieldTheme.textPrimary)
            Text(
                "${formatDate(shift.shiftDate)} (${hebrewWeekdayLetter(shift.shiftDate)})",
                style = TypeScale.caption,
                color = FieldTheme.textMuted,
            )
            shift.hoursLabel()?.let { Text(it, style = TypeScale.caption, color = FieldTheme.textMuted) }
            timeLeft?.let { Text(it, style = TypeScale.caption, color = FieldTheme.textSecondary) }
            shift.crewWindow.reopenedUntil?.takeIf { shift.crewWindow.isReopened(state.now) }?.let {
                Text(shiftReopenLine(it), style = TypeScale.caption, color = FieldTheme.textSecondary)
            }
        }
        StampChip(liveShiftStamp(state.phase, shift.logStatus(state.now)))
    }
}

@Composable
private fun EventsCard(state: LiveShiftState, onOpenEvent: (String) -> Unit, onAsk: (ShiftEventChange) -> Unit) {
    val window = state.shift.crewWindow
    FieldCard {
        Text(liveShiftEventsTitle(state.events.size), style = TypeScale.section, color = FieldTheme.textPrimary)
        if (state.events.isEmpty()) {
            Text(LIVE_SHIFT_NO_EVENTS, style = TypeScale.body, color = FieldTheme.textSecondary, modifier = Modifier.padding(top = 8.dp))
        }
        state.events.forEach { event ->
            EventRow(
                event = event,
                mayDelete = canDeleteShiftEvent(state.canManage, window, event.empty, event.done, state.now),
                cancelControl = shiftEventCancelControl(event.cancelled, event.treatedCount, window.isEventWindowOpen(state.now)),
                onOpen = { onOpenEvent(event.id) },
                onAsk = { kind -> onAsk(ShiftEventChange(event.id, kind)) },
            )
        }
    }
}

@Composable
private fun EventRow(
    event: LiveShiftEvent,
    mayDelete: Boolean,
    cancelControl: ShiftEventCancelControl,
    onOpen: () -> Unit,
    onAsk: (ShiftEventChangeKind) -> Unit,
) {
    val hasMenu = mayDelete || cancelControl != ShiftEventCancelControl.HIDDEN
    Row(
        modifier = Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .background(FieldTheme.sunken),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = MinTouchTarget)
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    liveShiftEventTypeLabel(event.typeName),
                    style = TypeScale.bodyStrong,
                    color = FieldTheme.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                StampChip(event.stamp)
            }
            event.location?.let { Text(it, style = TypeScale.caption, color = FieldTheme.textMuted) }
            event.openedAt?.let {
                Text(liveShiftOpenedAtLabel(it), style = TypeScale.caption, color = FieldTheme.textMuted)
            }
        }
        if (hasMenu) EventMenu(mayDelete, cancelControl, onAsk)
    }
}

/** Delete and cancel sit behind a small menu, away from the tap that opens the report. */
@Composable
private fun EventMenu(
    mayDelete: Boolean,
    cancelControl: ShiftEventCancelControl,
    onAsk: (ShiftEventChangeKind) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    fun choose(kind: ShiftEventChangeKind) {
        open = false
        onAsk(kind)
    }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(MinTouchTarget)) {
            Icon(Icons.Outlined.MoreVert, contentDescription = SHIFT_EVENT_MENU_LABEL, tint = FieldTheme.textSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = FieldTheme.raised) {
            if (cancelControl == ShiftEventCancelControl.ENABLED) {
                DropdownMenuItem(
                    text = { Text(SHIFT_EVENT_CANCEL_ACTION, style = TypeScale.body, color = FieldTheme.textPrimary) },
                    onClick = { choose(ShiftEventChangeKind.CANCEL) },
                )
            }
            if (cancelControl == ShiftEventCancelControl.BLOCKED_TREATED) {
                DropdownMenuItem(
                    enabled = false,
                    text = { Text(SHIFT_EVENT_CANCEL_BLOCKED, style = TypeScale.body, color = FieldTheme.textMuted) },
                    onClick = {},
                )
            }
            if (mayDelete) {
                DropdownMenuItem(
                    text = { Text(SHIFT_EVENT_DELETE_ACTION, style = TypeScale.body, color = FieldTheme.alert) },
                    onClick = { choose(ShiftEventChangeKind.DELETE) },
                )
            }
        }
    }
}

@Composable
private fun CrewCard(names: List<String>) {
    FieldCard {
        Text(liveShiftCrewTitle(names.size), style = TypeScale.section, color = FieldTheme.textPrimary)
        names.forEach { name ->
            Text(name, style = TypeScale.body, color = FieldTheme.textPrimary, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun ConfirmEventChangeDialog(
    kind: ShiftEventChangeKind,
    onConfirm: suspend () -> String?,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!working) onClose() },
        title = { Text(kind.title, style = TypeScale.section, color = FieldTheme.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(kind.body, style = TypeScale.body, color = FieldTheme.textSecondary)
                errorMessage?.let { Text(it, style = TypeScale.body, color = FieldTheme.alert) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working,
                modifier = Modifier.heightIn(min = MinTouchTarget),
                onClick = {
                    scope.launch {
                        working = true
                        errorMessage = onConfirm()
                        working = false
                        if (errorMessage == null) onClose()
                    }
                },
            ) {
                Text(kind.action, color = FieldTheme.alert)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !working,
                modifier = Modifier.heightIn(min = MinTouchTarget),
                onClick = onClose,
            ) {
                Text(kind.keep, color = FieldTheme.accent)
            }
        },
    )
}

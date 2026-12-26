package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AvailabilityStatus
import com.yahpz.domain.COCKPIT_CAPTION
import com.yahpz.domain.COCKPIT_TITLE
import com.yahpz.domain.CurrentShift
import com.yahpz.domain.FUEL_NOTE
import com.yahpz.domain.LIVE_SHIFT_NEW_EVENT_ACTION
import com.yahpz.domain.MINE_PENDING_EMPTY_TITLE
import com.yahpz.domain.ON_SHIFT_BAR_ACTION
import com.yahpz.domain.PROFILE_KM_TITLE
import com.yahpz.domain.ProfileKmBreakdown
import com.yahpz.domain.SHIFT_FILL_TITLE
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.canCreateShiftEvent
import com.yahpz.domain.currentShiftTitle
import com.yahpz.domain.formatNumber
import com.yahpz.domain.isShiftBarPhase
import com.yahpz.domain.isShiftFuture
import com.yahpz.domain.israelToday
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.leadCardGapLabels
import com.yahpz.domain.onShiftBarNote
import com.yahpz.domain.parseServerInstant
import com.yahpz.domain.shiftClockLeftLabel
import com.yahpz.domain.shiftProgress
import com.yahpz.domain.shiftWindowPhase
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.launch

private const val WAITING_FOR_CREW_TITLE = "מחכה לשיבוץ"
private const val MINE_WAITING_TITLE = "ממתינים לתיעוד שלך"
private const val UNIT_STATE_TITLE = "המצב ביחידה"
private const val NEXT_SHIFT_TITLE = "המשמרת הבאה"
private const val QUARTER_TITLE = "הרבעון שלי"

/** Each section shows a few rows; its own screen has the rest. */
private const val ROWS_PER_SECTION = 3

/** What today asks of this person, whatever their role: the running shift, what waits for them, and what comes next. */
@Composable
fun TodayScreen(app: AppModel, ui: AppUiState, now: Instant, header: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val km = rememberOwnKm(ui.userId, enabled = ui.canRespond)

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                app.refreshToday()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().background(FieldTheme.page),
    ) {
        AdaptiveContentFrame(currentAdaptiveLayout()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                header()
                TodayContent(
                    ui = ui,
                    now = now,
                    km = km.breakdown,
                    actions = remember(app) { TodayActions.of(app) },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
                )
            }
        }
    }
}

class TodayActions(
    val openShift: () -> Unit,
    val openEvent: (String) -> Unit,
    val assignCrew: (String) -> Unit,
    val openTab: (AppTab) -> Unit,
    val openTool: (ToolsDestination) -> Unit,
    val openListedShift: (String) -> Unit,
    val reloadEvents: () -> Unit,
    val loadEventTypes: () -> Unit,
    val openShiftReport: (String) -> Unit,
    val saveAvailability: suspend (AvailabilityStatus, String?) -> String?,
) {
    companion object {
        fun of(app: AppModel) = TodayActions(
            openShift = { app.openLiveShift() },
            openEvent = app::openEvent,
            assignCrew = app::openEditEvent,
            openTab = app::setTab,
            openTool = app::setToolsDestination,
            openListedShift = app::openListedLiveShift,
            reloadEvents = app::reloadEventsSoon,
            loadEventTypes = app::reloadLookupsSoon,
            openShiftReport = app::openShiftBornFill,
            saveAvailability = app::saveAvailability,
        )
    }
}

@Composable
internal fun TodayContent(
    ui: AppUiState,
    now: Instant,
    km: ProfileKmBreakdown?,
    actions: TodayActions,
    modifier: Modifier = Modifier,
) {
    val today = israelToday()
    val running = ui.currentShift?.takeIf { isShiftBarPhase(shiftWindowPhase(it.startsAt, it.endsAt, now)) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (running != null) {
            RunningShiftCard(running, ui, now, actions)
        } else if (ui.canRespond) {
            AvailabilityBlock(ui.profile, locked = ui.impersonating, save = actions.saveAvailability)
        }
        if (ui.canManageUnit) WaitingForCrew(eventsWaitingForCrew(ui, now), now, actions)
        if (AppTab.INBOX in allowedTabs(ui.roles)) MineWaiting(ui, today, actions)
        if (ui.canManageUnit) UnitState(ui, now, actions)
        nextShift(ui.shifts, now, today, runningId = running?.id)?.let { NextShift(it, actions) }
        if (ui.canRespond && km != null) QuarterKm(ui, km) { actions.openTool(ToolsDestination.MY_KM) }
    }
}

/** The running shift, first thing on the screen, with the way into it. */
@Composable
private fun RunningShiftCard(shift: CurrentShift, ui: AppUiState, now: Instant, actions: TodayActions) {
    val listed = ui.shifts.firstOrNull { it.id == shift.id }
    var pickingEvent by remember(shift.id) { mutableStateOf(false) }
    val phase = shiftWindowPhase(shift.startsAt, shift.endsAt, now)
    val live = phase == ShiftPhase.ACTIVE
    NavyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (live) Beacon()
            Text(
                if (live) "במשמרת עכשיו" else "המשמרת הסתיימה",
                style = TypeScale.label,
                color = FieldTheme.onNavy,
                modifier = Modifier.weight(1f),
            )
            Text(hoursRange(shift.startsAt, shift.endsAt), style = TypeScale.label, color = FieldTheme.onNavyMuted)
        }
        Text(currentShiftTitle(shift), style = TypeScale.title, color = FieldTheme.onNavy)
        if (live) {
            Meter(
                shiftProgress(shift.startsAt, shift.endsAt, now),
                track = FieldTheme.onNavy.copy(alpha = 0.2f),
                fill = FieldTheme.beacon,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                if (live) shiftClockLeftLabel(shift.endsAt, now) else "אפשר להשלים תיעוד, ${onShiftBarNote(shift, phase, now)}",
                style = TypeScale.meta,
                color = FieldTheme.onNavyMuted,
            )
            if (listed != null) {
                Text(
                    "${eventCountLabel(listed.bornEvents.size)} · ${listed.responders.size} בצוות",
                    style = TypeScale.meta,
                    color = FieldTheme.onNavyMuted,
                )
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (listed != null && canCreateShiftEvent(listed.crewWindow, now)) {
                YzButton(
                    LIVE_SHIFT_NEW_EVENT_ACTION,
                    onClick = {
                        if (ui.lookups.isEmpty) actions.loadEventTypes()
                        pickingEvent = true
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    look = ButtonLook.ON_NAVY,
                    icon = YzIcons.Plus,
                )
            }
            YzButton(
                if (live) ON_SHIFT_BAR_ACTION else SHIFT_FILL_TITLE,
                actions.openShift,
                Modifier.weight(1f).fillMaxHeight(),
                look = ButtonLook.ON_NAVY_OUTLINE,
            )
        }
    }
    if (pickingEvent) {
        NewShiftEventFlow(
            shiftId = shift.id,
            types = ui.lookups.eventTypes,
            onOpened = { eventId ->
                pickingEvent = false
                actions.openShiftReport(eventId)
            },
            onDismiss = { pickingEvent = false },
        )
    }
}

@Composable
private fun WaitingForCrew(events: List<EventListItem>, now: Instant, actions: TodayActions) {
    if (events.isEmpty()) return
    TodaySection(WAITING_FOR_CREW_TITLE, events.size, onAll = actions.openTab.toUnitEvents().takeIf { events.size > ROWS_PER_SECTION }) {
        events.take(ROWS_PER_SECTION).forEach { event ->
            RecordRow(
                title = event.typeLabel.ifEmpty { "אירוע" },
                meta = listOfNotNull(event.road?.name, event.location?.takeIf { it.isNotBlank() }).joinToString(" · "),
                onClick = { actions.openEvent(event.id) },
                topAligned = true,
                leading = { RoadSign(event.road?.name) },
                trailing = {
                    YzButton("שיבוץ", { actions.assignCrew(event.id) }, look = ButtonLook.TONAL, icon = YzIcons.Assign)
                },
                below = {
                    waitSince(event, now)?.let { waited ->
                        Row(
                            Modifier.padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(YzIcons.Alert, null, tint = FieldTheme.alert, modifier = Modifier.size(16.dp))
                            Text("בלי שיבוץ כבר ${waitedLabel(waited)}", style = TypeScale.metaStrong, color = FieldTheme.alert)
                        }
                    }
                },
            )
        }
    }
}

private fun ((AppTab) -> Unit).toUnitEvents(): () -> Unit = { this(AppTab.UNIT_EVENTS) }

internal fun waitedLabel(waited: Duration): String {
    val minutes = waited.toMinutes()
    if (minutes < 1) return "רגע"
    if (minutes < 60) return if (minutes == 1L) "דקה" else "$minutes דקות"
    return "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')} שעות"
}

@Composable
private fun MineWaiting(ui: AppUiState, today: String, actions: TodayActions) {
    val waiting = pendingMineEvents(ui.events, ui.userId, today).filterNot { it.waitsForLead(ui.userId) }
    val openMine = { actions.openTab(AppTab.INBOX) }
    if (ui.eventsFailed) {
        TodaySection(MINE_WAITING_TITLE) {
            EmptyLine("טעינת האירועים נכשלה. בדקו את החיבור ונסו שוב.", "ניסיון נוסף", actions.reloadEvents)
        }
        return
    }
    if (ui.eventsLoading && ui.events.isEmpty()) {
        LoadingBlock("טוען את הדיווחים שלך…")
        return
    }
    TodaySection(MINE_WAITING_TITLE, waiting.size.takeIf { it > 0 }, onAll = openMine) {
        if (waiting.isEmpty()) EmptyLine(MINE_PENDING_EMPTY_TITLE)
        waiting.take(ROWS_PER_SECTION).forEach { event ->
            EventRecordRow(
                event,
                mineEventStamp(event, ui.userId),
                onClick = { actions.openEvent(event.id) },
                note = mineEventNote(event, ui.userId),
            )
        }
    }
    if (ui.canRespond && waiting.isNotEmpty()) FieldNote(note = FUEL_NOTE)
}

@Composable
private fun UnitState(ui: AppUiState, now: Instant, actions: TodayActions) {
    val lists = remember(ui, now) { unitEventLists(ui.copy(unitEventsQuery = ""), now) }
    val missing = (lists.active + lists.catalog).count { !it.isCancelled && leadCardGapLabels(it.asIncompleteSnapshot()).isNotEmpty() }
    TodaySection(UNIT_STATE_TITLE) {
        RecordRow(
            title = COCKPIT_TITLE,
            meta = COCKPIT_CAPTION,
            onClick = { actions.openTool(ToolsDestination.COCKPIT) },
            leading = { LeadIcon(YzIcons.Cockpit, tone = IconTone.ACCENT) },
        )
        if (missing > 0) {
            RecordRow(
                title = if (missing == 1) "אירוע אחד דורש השלמת פרטים" else "$missing אירועים דורשים השלמת פרטים",
                meta = "חסרים פרטים שרק אחמ״ש יכול להשלים",
                onClick = { actions.openTab(AppTab.UNIT_EVENTS) },
                leading = { LeadIcon(YzIcons.Alert) },
            )
        }
    }
}

internal fun nextShift(shifts: List<ShiftListItem>, now: Instant, today: String, runningId: String?): ShiftListItem? =
    shifts.filter { shift ->
        val starts = parseServerInstant(shift.startsAt)
        shift.id != runningId && if (starts != null) starts.isAfter(now) else isShiftFuture(shift.shiftDate, today)
    }.minByOrNull { it.startsAt ?: it.shiftDate }

@Composable
private fun NextShift(shift: ShiftListItem, actions: TodayActions) {
    TodaySection(NEXT_SHIFT_TITLE) {
        ShiftRecordRow(
            shift,
            onClick = { if (shift.isLive) actions.openListedShift(shift.id) else actions.openTab(AppTab.SHIFTS) },
        )
    }
}

@Composable
private fun QuarterKm(ui: AppUiState, km: ProfileKmBreakdown, onOpen: () -> Unit) {
    val quarter = currentQuarter(israelTodayDate())
    val recorded = km.quarters.firstOrNull { it.key == quarter.key }
    val documented = quarterDocumentation(ui.events, ui.userId, quarter)
    TodaySection(QUARTER_TITLE) {
        Column(
            Modifier.clickable(role = Role.Button, onClickLabel = PROFILE_KM_TITLE, onClick = onOpen).padding(horizontal = 4.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(quarter.label, style = TypeScale.meta, color = FieldTheme.textSecondary, modifier = Modifier.weight(1f))
                Text("${formatNumber(recorded?.km ?: 0.0)} ק״מ", style = TypeScale.rowTitle, color = FieldTheme.textPrimary)
            }
            if (documented.total > 0) {
                Meter(documented.done.toFloat() / documented.total)
                Text(documented.label, style = TypeScale.meta, color = FieldTheme.textSecondary)
            }
        }
    }
}

@Composable
private fun TodaySection(title: String, count: Int? = null, onAll: (() -> Unit)? = null, rows: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title, count = count, actionTitle = "כל האירועים".takeIf { onAll != null }, onAction = onAll)
        RecordGroup { rows() }
    }
}

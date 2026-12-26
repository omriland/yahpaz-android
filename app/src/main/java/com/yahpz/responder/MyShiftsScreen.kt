package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.yahpz.domain.MINE_SHIFTS_LOGGED_EMPTY
import com.yahpz.domain.MINE_SHIFTS_NONE
import com.yahpz.domain.MINE_SHIFTS_PENDING_EMPTY
import com.yahpz.domain.MineShiftItem
import com.yahpz.domain.israelToday
import com.yahpz.domain.partitionMineShifts
import com.yahpz.domain.shiftReopenLine
import java.time.Instant
import kotlinx.coroutines.launch

/** The person's own shifts: the one running, what waits for documentation, what comes next, and what is done. */
@Composable
fun MyShiftsScreen(app: AppModel, ui: AppUiState, now: Instant, header: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<ShiftListItem?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.shifts.isEmpty()) app.reloadShifts()
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                app.reloadShifts()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().background(FieldTheme.page),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            header()
            MyShiftsContent(
                ui = ui,
                now = now,
                onOpen = { shift -> if (shift.isLive) app.openListedLiveShift(shift.id) else details = shift },
                onReload = { scope.launch { app.reloadShifts() } },
            )
        }
    }
    details?.let { ShiftDetailsSheet(it, app, ui, now, onDismiss = { details = null }) }
}

@Composable
internal fun MyShiftsContent(ui: AppUiState, now: Instant, onOpen: (ShiftListItem) -> Unit, onReload: () -> Unit) {
    var windowsLoaded by rememberSaveable { mutableIntStateOf(1) }
    val sections = partitionMineShifts(ui.shifts.map { it.mineItem }, israelToday(), windowsLoaded)
    val byId = ui.shifts.associateBy { it.id }
    val running = ui.shifts.filter { it.isRunning(now) }
    fun shiftsOf(items: List<MineShiftItem>) = items.mapNotNull { byId[it.id] }.filterNot { it in running }

    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        when {
            ui.shiftsFailed -> EmptyState(ui.shiftsFailedMessage, actionTitle = "ניסיון נוסף", onAction = onReload)
            ui.shiftsLoading && ui.shifts.isEmpty() -> LoadingBlock("טוען משמרות…")
            ui.shifts.isEmpty() -> EmptyState(MINE_SHIFTS_NONE)
            else -> {
                val pending = shiftsOf(sections.pending)
                val future = shiftsOf(sections.future)
                val logged = shiftsOf(sections.logged)
                if (running.isNotEmpty()) {
                    ShiftSection("עכשיו", running, showsCount = false) { OwnShiftRow(it, ui, now, onOpen) }
                }
                ShiftSection("ממתינות לתיעוד", pending, empty = MINE_SHIFTS_PENDING_EMPTY) { OwnShiftRow(it, ui, now, onOpen) }
                if (future.isNotEmpty()) ShiftSection("עתידיות", future) { OwnShiftRow(it, ui, now, onOpen, future = true) }
                ShiftSection("משמרות שתועדו", logged, empty = MINE_SHIFTS_LOGGED_EMPTY) { OwnShiftRow(it, ui, now, onOpen) }
                if (sections.hasMoreLogged) GhostButton("הצגת 30 יום נוספים", { windowsLoaded += 1 })
            }
        }
    }
}

@Composable
private fun ShiftSection(
    title: String,
    shifts: List<ShiftListItem>,
    showsCount: Boolean = true,
    empty: String = "",
    row: @Composable (ShiftListItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title, count = shifts.size.takeIf { showsCount && it > 0 })
        RecordGroup {
            if (shifts.isEmpty()) EmptyLine(empty)
            shifts.forEach { row(it) }
        }
    }
}

@Composable
private fun OwnShiftRow(shift: ShiftListItem, ui: AppUiState, now: Instant, onOpen: (ShiftListItem) -> Unit, future: Boolean = false) {
    val events = eventCountLabel(shift.bornEvents.size)
    val lead = shift.shiftLead?.fullName?.takeIf { it.isNotBlank() }?.let { "אחמ״ש $it" }
    ShiftRecordRow(
        shift = shift,
        onClick = { onOpen(shift) },
        meta = listOfNotNull(shift.hoursLabel(), if (future) lead else events).joinToString(" · "),
        stamp = if (future) null else ({ ShiftStateStamp(shift, now) }),
        selected = ui.liveShiftScreenId == shift.id,
        below = if (shift.crewWindow.isReopened(now)) ({ ReopenedNote(shift) }) else null,
    )
}

@Composable
internal fun ReopenedNote(shift: ShiftListItem) {
    shift.crewWindow.reopenedUntil?.let { InlineNote(shiftReopenLine(it), icon = YzIcons.Clock) }
}

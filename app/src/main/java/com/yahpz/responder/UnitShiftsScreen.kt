package com.yahpz.responder

import com.yahpz.domain.formatPlate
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.SHIFT_KIND_LABELS
import com.yahpz.domain.UNIT_SHIFTS_LOAD_FAILED
import com.yahpz.domain.VEHICLE_TYPE_LABELS
import com.yahpz.domain.fieldsMatchQuery
import com.yahpz.domain.israelTodayDate
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Every shift of the unit, by day, newest first. */
@Composable
fun UnitShiftsScreen(app: AppModel, ui: AppUiState, now: Instant, header: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var details by remember { mutableStateOf<ShiftListItem?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.unitShifts.isEmpty()) app.reloadUnitShifts()
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                app.reloadUnitShifts()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize().background(FieldTheme.page),
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            header()
            UnitShiftsContent(
                ui = ui,
                now = now,
                onOpen = { shift -> if (shift.isLive) app.openListedLiveShift(shift.id) else details = shift },
                onReload = { scope.launch { app.reloadUnitShifts() } },
            )
        }
    }
    details?.let { ShiftDetailsSheet(it, app, ui, now, onDismiss = { details = null }) }
}

@Composable
internal fun UnitShiftsContent(ui: AppUiState, now: Instant, onOpen: (ShiftListItem) -> Unit, onReload: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val wanted = query.trim()
    val shifts = ui.unitShifts
        .filter { wanted.isEmpty() || fieldsMatchQuery(it.unitSearchFields, wanted) }
        .sortedByDescending { it.shiftDate }

    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = LIST_END_ROOM),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        SearchField(query, { query = it }, "תאריך, משמרת או אחמ״ש")
        when {
            ui.unitShiftsFailed -> EmptyState(UNIT_SHIFTS_LOAD_FAILED, actionTitle = "ניסיון נוסף", onAction = onReload)
            ui.unitShiftsLoading && ui.unitShifts.isEmpty() -> LoadingBlock("טוען משמרות…")
            shifts.isEmpty() -> EmptyState(
                title = if (wanted.isEmpty()) "אין משמרות להצגה" else "לא נמצאו משמרות תואמות",
                actionTitle = "ניקוי חיפוש".takeIf { wanted.isNotEmpty() },
                onAction = if (wanted.isEmpty()) null else ({ query = "" }),
            )
            else -> shifts.groupBy { shiftPeriod(it.shiftDate, israelTodayDate()) }.toSortedMap().forEach { (period, inPeriod) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHead(period.title, count = inPeriod.size)
                    RecordGroup { inPeriod.forEach { UnitShiftRow(it, ui, now, wanted, onOpen) } }
                }
            }
        }
    }
}

/** In the order the list shows them. */
internal enum class ShiftPeriod(val title: String) {
    TODAY("היום"),
    FUTURE("עתידיות"),
    LAST_WEEK("7 הימים האחרונים"),
    EARLIER("קודם לכן"),
}

private const val DAYS_IN_WEEK = 7L

internal fun shiftPeriod(shiftDate: String, today: LocalDate): ShiftPeriod {
    val date = runCatching { LocalDate.parse(shiftDate.take(10)) }.getOrNull() ?: return ShiftPeriod.EARLIER
    return when {
        date > today -> ShiftPeriod.FUTURE
        date == today -> ShiftPeriod.TODAY
        date >= today.minusDays(DAYS_IN_WEEK) -> ShiftPeriod.LAST_WEEK
        else -> ShiftPeriod.EARLIER
    }
}

@Composable
private fun UnitShiftRow(shift: ShiftListItem, ui: AppUiState, now: Instant, query: String, onOpen: (ShiftListItem) -> Unit) {
    val vehicle = VEHICLE_TYPE_LABELS[shift.vehicleType] ?: shift.vehicleType
    val plate = shift.personalVehicle?.plateNumber?.takeIf { shift.vehicleType == "personal" && it.isNotEmpty() }
    ShiftRecordRow(
        shift = shift,
        onClick = { onOpen(shift) },
        title = listOfNotNull(vehicle, plate?.let(::formatPlate)).joinToString(" · "),
        meta = listOfNotNull(
            shift.shiftLead?.fullName?.takeIf { it.isNotBlank() }?.let { "אחמ״ש $it" },
            "${shift.responders.size} בצוות",
            shift.bornEvents.size.takeIf { it > 0 }?.let(::eventCountLabel),
        ).joinToString(" · "),
        dateBelow = SHIFT_KIND_LABELS[shift.shiftKind] ?: shift.shiftKind,
        stamp = { ShiftStateStamp(shift, now) },
        selected = ui.liveShiftScreenId == shift.id,
        highlight = query,
    )
}

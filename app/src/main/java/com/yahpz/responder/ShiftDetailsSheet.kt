package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ADD_OPTIONAL_ODOMETER_LABEL
import com.yahpz.domain.SHIFT_FILL_TITLE
import com.yahpz.domain.SHIFT_KIND_LABELS
import com.yahpz.domain.SHIFT_TOO_EARLY_MESSAGE
import com.yahpz.domain.ShiftFillButton
import com.yahpz.domain.VEHICLE_TYPE_LABELS
import com.yahpz.domain.canEditShift
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatDayHeading
import com.yahpz.domain.formatNumber
import com.yahpz.domain.hebrewWeekdayLetter
import com.yahpz.domain.israelToday
import com.yahpz.domain.shiftFillButton
import com.yahpz.domain.shiftStamp
import java.time.Instant

/** A shift from before shifts had hours. It has no screen of its own, so its details open in a sheet. */
@Composable
internal fun ShiftDetailsSheet(shift: ShiftListItem, app: AppModel, ui: AppUiState, now: Instant, onDismiss: () -> Unit) {
    var odometerOpen by remember(shift.id) { mutableStateOf(false) }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title = null) {
            RecordHead(
                title = shift.title,
                meta = listOfNotNull(formatDayHeading(shift.shiftDate), shift.hoursLabel()).joinToString(" · "),
                stamp = shiftStamp(shift.logStatus(now)),
            )
            FieldCard { ShiftFacts(shift) }
            if (shift.bornEvents.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHead("אירועי המשמרת", count = shift.bornEvents.size)
                    RecordGroup {
                        shift.bornEvents.forEach { event ->
                            RecordRow(
                                title = event.eventType?.name ?: "אירוע",
                                meta = event.policeEventId ?: formatDate(event.eventDate),
                                onClick = {
                                    onDismiss()
                                    app.openFill(event.id)
                                },
                                titleEnd = { StampChip(event.stamp) },
                            )
                        }
                    }
                }
            }
            DocumentShiftButton(shift, ui, now, onOpen = { odometerOpen = true })
            if (ui.canManageUnit) {
                GhostButton(
                    SHIFT_EDIT_LABEL,
                    onClick = {
                        onDismiss()
                        app.openEditShift(shift.id)
                    },
                    icon = YzIcons.Edit,
                )
            }
        }
    }
    if (odometerOpen) ShiftOdometerSheet(shift = shift, app = app, roles = ui.roles, onDismiss = { odometerOpen = false })
}

internal const val SHIFT_EDIT_LABEL = "עריכת המשמרת"

@Composable
private fun DocumentShiftButton(shift: ShiftListItem, ui: AppUiState, now: Instant, onOpen: () -> Unit) {
    val state = shiftFillButton(
        shiftDate = shift.shiftDate,
        status = shift.logStatus(now),
        canManage = ui.canManageUnit,
        today = israelToday(),
        crewEditExpired = shift.crewWindow.isCrewEditExpired(now),
    )
    val onCrew = shift.responders.any { it.responderId == ui.userId }
    when {
        state == ShiftFillButton.ENABLED -> PrimaryButton(SHIFT_FILL_TITLE, onOpen, icon = YzIcons.Edit, large = true)
        state == ShiftFillButton.TOO_EARLY -> {
            PrimaryButton(SHIFT_FILL_TITLE, onClick = {}, enabled = false, large = true)
            FieldNote(note = SHIFT_TOO_EARLY_MESSAGE)
        }
        shift.offersOptionalOdometer(now) -> GhostButton(ADD_OPTIONAL_ODOMETER_LABEL, onOpen, icon = YzIcons.Gauge)
        // A documented shift can still be corrected: by its crew for 30 days, by a manager always.
        canEditShift(ui.canManageUnit, onCrew, shift.crewWindow, now) -> GhostButton(SHIFT_FILL_TITLE, onOpen, icon = YzIcons.Edit)
    }
}

/** The shift's own details, without what its head already says. */
@Composable
internal fun ShiftFacts(shift: ShiftListItem) {
    LedgerRow("תאריך", "${formatDate(shift.shiftDate)} (${hebrewWeekdayLetter(shift.shiftDate)})")
    LedgerRow("שם משמרת", SHIFT_KIND_LABELS[shift.shiftKind] ?: shift.shiftKind)
    LedgerRow("רכב", VEHICLE_TYPE_LABELS[shift.vehicleType] ?: shift.vehicleType)
    val plate = shift.personalVehicle?.plateNumber.orEmpty()
    if (shift.vehicleType == "personal" && plate.isNotEmpty()) LedgerLine("לוחית") { LicensePlate(plate) }
    LedgerRow("אחמ״ש", shift.shiftLead?.display.orEmpty())
    LedgerRow("מתנדבים", "${shift.responders.size}")
    val km = odometerDelta(shift.odometerStart, shift.odometerEnd)
    if (km != null) LedgerRow("קילומטרים", "${formatNumber(km)} ק״מ")
}

private fun odometerDelta(start: Double?, end: Double?): Double? =
    if (start == null || end == null || end < start) null else end - start

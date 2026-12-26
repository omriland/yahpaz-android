package com.yahpz.domain

import java.time.Instant

/** The shift chip follows documentation. Mirrors web `shiftLogStatus.ts`. */
const val SHIFT_ODOMETER_OPTIONAL_HINT = "לא חובה בניידת"
const val ADD_OPTIONAL_ODOMETER_LABEL = "הוספת ק״מ"

data class ShiftLogFacts(
    val vehicleType: String,
    val odometerStart: Double?,
    val odometerEnd: Double?,
    val endsAt: Instant?,
    val events: List<ShiftBornEventSnapshot>,
) {
    val hasBothReadings: Boolean get() = odometerStart != null && odometerEnd != null
}

fun isShiftOdometerOptional(vehicleType: String): Boolean = vehicleType in SHIFT_VEHICLE_TYPE_ORDER

/** A ניידת shift that lacks a reading is not closed while its hours run: more events may still come. */
private fun isWaitingForShiftEnd(shift: ShiftLogFacts, now: Instant): Boolean =
    !shift.hasBothReadings && isShiftOdometerOptional(shift.vehicleType) &&
        shift.endsAt != null && now.isBefore(shift.endsAt)

private fun closesWithoutOdometer(shift: ShiftLogFacts, now: Instant): Boolean =
    isShiftOdometerOptional(shift.vehicleType) && shift.events.isNotEmpty() && !isWaitingForShiftEnd(shift, now)

fun deriveShiftLogStatus(shift: ShiftLogFacts, now: Instant): ShiftStatus {
    val eventsDone = shift.events.all { it.status == EventStatus.DONE }
    if (eventsDone && (shift.hasBothReadings || closesWithoutOdometer(shift, now))) return ShiftStatus.CLOSED
    val anyReading = shift.odometerStart != null || shift.odometerEnd != null
    val anyEventStarted = shift.events.any { it.status == EventStatus.DONE || !isShiftBornEventEmpty(it) }
    return if (anyReading || anyEventStarted) ShiftStatus.DRAFT else ShiftStatus.IN_PROGRESS
}

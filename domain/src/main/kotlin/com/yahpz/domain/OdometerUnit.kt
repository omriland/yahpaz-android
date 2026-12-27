package com.yahpz.domain

import kotlin.math.floor

/** What a vehicle's odometer counts. Readings are kept as the odometer shows them, and distances are in kilometres. */
enum class OdometerUnit(val raw: String, val label: String) {
    KM("km", "ק״מ"),
    MILES("mi", "מייל"),
    ;

    companion object {
        /** Kilometres for a missing or unknown value, which is what every vehicle had before the unit existed. */
        fun of(raw: String?): OdometerUnit = entries.firstOrNull { it.raw == raw } ?: KM
    }
}

/**
 * A distance read off an odometer, in kilometres. Miles become whole kilometres, times 1.61, exactly as on the server:
 * 30 miles are 48 and 50 are 81. The factor is applied as 161/100 because 1.61 itself would round some halves down.
 */
fun odometerDistanceKm(distance: Double, unit: OdometerUnit): Double = when (unit) {
    OdometerUnit.KM -> distance
    OdometerUnit.MILES -> floor(distance * 161 / 100 + 0.5)
}

/** The trip between two typed readings, in kilometres. Null until both are numbers in the right order. */
fun odometerTripKm(odometerStart: String, odometerEnd: String, unit: OdometerUnit): Double? =
    odometerDelta(odometerStart, odometerEnd)?.let { odometerDistanceKm(it, unit) }

/** `48 ק״מ`, or `48 ק״מ (30 מייל)` for someone whose odometer counts miles. */
fun odometerTripLabel(odometerStart: String, odometerEnd: String, unit: OdometerUnit): String? {
    val driven = odometerDelta(odometerStart, odometerEnd) ?: return null
    val km = "${formatNumber(odometerDistanceKm(driven, unit))} ק״מ"
    return if (unit == OdometerUnit.KM) km else "$km (${formatNumber(driven)} ${unit.label})"
}

/** A reading's field name. Miles are named, since kilometres are what everyone expects. */
fun odometerFieldLabel(label: String, unit: OdometerUnit): String =
    if (unit == OdometerUnit.KM) label else "$label (${unit.label})"

/** The unit of a report's readings: its own once it is finished with the same car, otherwise the chosen car's. */
fun reportOdometerUnit(
    status: ParticipationStatus,
    savedPlate: String?,
    savedUnit: OdometerUnit,
    chosenPlate: String,
    chosenUnit: OdometerUnit?,
): OdometerUnit {
    val sameCar = plateDigits(savedPlate.orEmpty()) == plateDigits(chosenPlate)
    if (status == ParticipationStatus.DONE && sameCar) return savedUnit
    return chosenUnit ?: if (sameCar) savedUnit else OdometerUnit.KM
}

/** The unit of a shift's readings: its own once it has both or its car is gone, otherwise its car's. */
fun shiftOdometerUnit(hasBothReadings: Boolean, shiftUnit: OdometerUnit, carUnit: OdometerUnit?): OdometerUnit =
    if (hasBothReadings) shiftUnit else carUnit ?: shiftUnit

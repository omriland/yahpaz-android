package com.yahpz.domain

data class TreatedPlate(
    val plateNumber: String,
    val model: String? = null,
    val color: String? = null,
    val leftWhere: String? = null,
    val manufacturer: String? = null,
    val logoSlug: String? = null,
    val plateType: PlateType = PlateType.DEFAULT,
)

/** Shown for a yellow plate; the other types carry their own text. */
val TREATED_PLATE_LENGTH_ERROR = PlateType.YELLOW.lengthError
const val TREATED_PLATE_DUPLICATE_ERROR = "מספר זה כבר נוסף."
const val TREATED_PLATE_LEFTOVER_ERROR = "יש ללחוץ הוספה לשמירת המספר"

sealed class CommitTreatedPlateResult {
    data class Ok(val plate: TreatedPlate, val plates: List<TreatedPlate>) : CommitTreatedPlateResult()
    data class Error(val message: String) : CommitTreatedPlateResult()
}

fun treatedPlateCaption(model: String?, color: String?): String? {
    val nextModel = model?.trim().orEmpty()
    val nextColor = color?.trim().orEmpty()
    if (nextModel.isNotEmpty() && nextColor.isNotEmpty()) return "$nextModel · $nextColor"
    if (nextModel.isNotEmpty()) return nextModel
    if (nextColor.isNotEmpty()) return nextColor
    return null
}

/** Manufacturer, model and colour, as the registry has them: "מאזדה 3 · לבן". */
fun treatedVehicleTitle(manufacturer: String?, model: String?, color: String?): String? {
    val maker = normalizeManufacturer(manufacturer.orEmpty())
    val nextModel = model?.trim().orEmpty()
    val name = if (nextModel.contains(maker, ignoreCase = true)) nextModel else "$maker $nextModel".trim()
    return treatedPlateCaption(model = name, color = color)
}

fun commitTreatedPlate(
    pending: String,
    plates: List<TreatedPlate>,
    type: PlateType = PlateType.DEFAULT,
): CommitTreatedPlateResult {
    plateInputError(type, pending)?.let { return CommitTreatedPlateResult.Error(it) }
    val digits = plateDigits(pending)
    if (plates.any { plateDigits(it.plateNumber) == digits }) {
        return CommitTreatedPlateResult.Error(TREATED_PLATE_DUPLICATE_ERROR)
    }
    val plate = TreatedPlate(plateNumber = storedPlateNumber(type, pending), plateType = type)
    return CommitTreatedPlateResult.Ok(plate = plate, plates = plates + plate)
}

fun leftoverTreatedPlateError(pending: String, mode: FillMode): String? {
    if (mode != FillMode.COMPLETE) return null
    if (plateDigits(pending).isEmpty()) return null
    return TREATED_PLATE_LEFTOVER_ERROR
}

sealed class SettledPendingPlate {
    /** [committed] is the plate the pending number became, or null when nothing was waiting. */
    data class Ok(val plates: List<TreatedPlate>, val committed: TreatedPlate?) : SettledPendingPlate()
    data class Error(val message: String) : SettledPendingPlate()
}

/** On complete, a finished number left in the field is added instead of blocking the report. */
fun settleTreatedPlatePending(pending: String, plates: List<TreatedPlate>, type: PlateType): SettledPendingPlate {
    if (cleanPlateInput(type, pending).isEmpty()) return SettledPendingPlate.Ok(plates, committed = null)
    if (plateInputError(type, pending) != null) return SettledPendingPlate.Error(TREATED_PLATE_LEFTOVER_ERROR)
    return when (val result = commitTreatedPlate(pending, plates, type)) {
        is CommitTreatedPlateResult.Ok -> SettledPendingPlate.Ok(result.plates, result.plate)
        is CommitTreatedPlateResult.Error -> SettledPendingPlate.Error(result.message)
    }
}

fun removeTreatedPlate(plates: List<TreatedPlate>, plateDigitsKey: String): List<TreatedPlate> {
    val key = plateDigits(plateDigitsKey)
    return plates.filter { plateDigits(it.plateNumber) != key }
}

fun setTreatedPlateLeftWhere(
    plates: List<TreatedPlate>,
    plateDigitsKey: String,
    leftWhere: String,
): List<TreatedPlate> {
    val key = plateDigits(plateDigitsKey)
    return plates.map { row ->
        if (plateDigits(row.plateNumber) != key) row
        else row.copy(leftWhere = leftWhere.ifEmpty { null })
    }
}

/** The registry knows only yellow plates, and a late answer must not land on another type with the same digits. */
fun applyTreatedPlateLookup(
    plates: List<TreatedPlate>,
    plateDigitsKey: String,
    hit: PlateLookupHit,
): List<TreatedPlate> {
    val key = plateDigits(plateDigitsKey)
    val manufacturer = hit.manufacturer?.trim()?.takeIf { it.isNotEmpty() }
    return plates.map { row ->
        if (row.plateType != PlateType.YELLOW || plateDigits(row.plateNumber) != key) row
        else row.copy(
            model = hit.model,
            color = hit.color,
            manufacturer = manufacturer,
            logoSlug = resolveCarLogoSlug(manufacturer),
        )
    }
}

data class TreatedPlateRowInput(
    val plateNumber: String? = null,
    val model: String? = null,
    val color: String? = null,
    val leftWhere: String? = null,
    val manufacturer: String? = null,
    val logoSlug: String? = null,
    val sortOrder: Int? = null,
    val plateType: String? = null,
)

/** Map DB rows (optional sort_order) into TreatedPlate[], ordered. */
fun mapTreatedPlateRows(rows: List<TreatedPlateRowInput>?): List<TreatedPlate> {
    return (rows ?: emptyList())
        .sortedBy { it.sortOrder ?: 0 }
        .mapNotNull { row ->
            val plateNumber = row.plateNumber?.trim().orEmpty()
            if (plateNumber.isEmpty()) null
            else {
                val manufacturer = row.manufacturer?.trim()?.takeIf { it.isNotEmpty() }
                val storedSlug = row.logoSlug?.trim()?.takeIf { it.isNotEmpty() }
                TreatedPlate(
                    plateNumber = plateNumber,
                    model = row.model,
                    color = row.color,
                    leftWhere = row.leftWhere?.trim()?.takeIf { it.isNotEmpty() },
                    manufacturer = manufacturer,
                    logoSlug = storedSlug ?: resolveCarLogoSlug(manufacturer),
                    plateType = plateTypeFrom(row.plateType, plateNumber),
                )
            }
        }
}

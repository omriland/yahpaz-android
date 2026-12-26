package com.yahpz.domain

/** Which car a report starts with. Mirrors web `defaultVehicle.ts` and `responderVehicleChoices`. */
data class FillVehicleRow(
    val plate: String,
    val model: String = "",
    val archived: Boolean = false,
    val isDefault: Boolean = false,
)

data class FillVehicleChoices(val options: List<FillVehicleRow>, val selectedPlate: String)

/** The saved plate, then the starred car, then the only car; empty when the person has to choose. */
fun pickDefaultVehiclePlate(vehicles: List<FillVehicleRow>, existingPlate: String?): String {
    val existing = plateDigits(existingPlate.orEmpty())
    if (existing.isNotEmpty() && vehicles.any { it.plate == existing }) return existing
    return vehicles.firstOrNull { it.isDefault }?.plate ?: vehicles.singleOrNull()?.plate.orEmpty()
}

/** Active cars the person can pick, plus the saved plate when it was archived after the assignment. */
fun fillVehicleChoices(vehicles: List<FillVehicleRow>, existingPlate: String?): FillVehicleChoices {
    val existing = plateDigits(existingPlate.orEmpty())
    val options = vehicles
        .map { it.copy(plate = plateDigits(it.plate), model = it.model.trim(), isDefault = it.isDefault && !it.archived) }
        .filter { it.plate.isNotEmpty() && (!it.archived || it.plate == existing) }
        .distinctBy { it.plate }
    return FillVehicleChoices(options, pickDefaultVehiclePlate(options, existing))
}

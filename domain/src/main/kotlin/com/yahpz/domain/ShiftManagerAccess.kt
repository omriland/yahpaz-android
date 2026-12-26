package com.yahpz.domain

/** Powers of a מנהל משמרות. Mirrors web `shiftManagerAccess.ts` and `shiftOdometerAccess.ts`. */
const val PERSONAL_CAR_ODOMETER_ADMIN_ONLY = "ברכב פרטי רק מנהל או מנהל משמרות מעדכנים את מד האוץ."

fun hasShiftManagerPowers(roles: List<String>): Boolean {
    val held = roleSet(roles)
    return AppRole.SHIFT_MANAGER in held || AppRole.ADMIN in held || AppRole.SUPER_ADMIN in held
}

/** The kilometres of a private-car shift are set by a מנהל משמרות or an admin only. */
fun canEditShiftOdometer(roles: List<String>, vehicleType: String): Boolean =
    vehicleType != "personal" || hasShiftManagerPowers(roles)

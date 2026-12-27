package com.yahpz.domain

const val SHOW_SHIFT_EVENTS_LABEL = "הצג אירועים ממשמרות"

/** Off (the default) hides events born from a shift from the unit list. */
fun <T> filterShiftEvents(rows: List<T>, showShiftEvents: Boolean, origin: (T) -> String?): List<T> =
    if (showShiftEvents) rows else rows.filter { origin(it) != "shift" }

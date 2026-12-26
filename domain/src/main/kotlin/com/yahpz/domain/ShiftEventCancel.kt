package com.yahpz.domain

/** Marking a shift event as cancelled. Mirrors web `shiftEventCancel.ts`. */
const val SHIFT_EVENT_CANCEL_ACTION = "סימון כבוטל"
const val SHIFT_EVENT_CANCEL_TITLE = "לסמן את האירוע כבוטל?"
const val SHIFT_EVENT_CANCEL_BODY = "האירוע יסומן כבוטל ולא יידרש בו תיעוד. אי אפשר לפתוח אותו מחדש."
const val SHIFT_EVENT_CANCEL_KEEP = "חזרה"
const val SHIFT_EVENT_CANCELLED_TOAST = "האירוע סומן כבוטל"
const val SHIFT_EVENT_CANCEL_BLOCKED = "לא ניתן לבטל אירוע שטופלו בו רכבים"
private const val CANCEL_WINDOW_CLOSED = "חלון התיעוד של המשמרת נסגר, ולכן אי אפשר לסמן את האירוע כבוטל."
private const val CANCEL_NOT_FOUND = "האירוע לא נמצא. רעננו את הדף ונסו שוב."
private const val CANCEL_NOT_SIGNED_IN = "צריך להתחבר מחדש כדי לסמן את האירוע כבוטל."
private const val CANCEL_FAILED = "לא הצלחנו לסמן את האירוע כבוטל. נסו שוב."

enum class ShiftEventCancelControl { HIDDEN, ENABLED, BLOCKED_TREATED }

fun shiftEventCancelControl(cancelled: Boolean, treatedCount: Int, windowOpen: Boolean): ShiftEventCancelControl = when {
    !windowOpen || cancelled -> ShiftEventCancelControl.HIDDEN
    treatedCount > 0 -> ShiftEventCancelControl.BLOCKED_TREATED
    else -> ShiftEventCancelControl.ENABLED
}

fun shiftEventCancelError(rawMessage: String?): String {
    val raw = rawMessage.orEmpty()
    return when {
        raw.contains("treated_vehicles_exist") -> SHIFT_EVENT_CANCEL_BLOCKED
        raw.contains("shift_window_closed") -> CANCEL_WINDOW_CLOSED
        raw.contains("event_not_found") -> CANCEL_NOT_FOUND
        raw.contains("not_authenticated") -> CANCEL_NOT_SIGNED_IN
        else -> CANCEL_FAILED
    }
}

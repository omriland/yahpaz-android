package com.yahpz.domain

import java.time.Duration
import java.time.Instant

/** The caller's live shift from `my_current_shift()`. Mirrors web `src/lib/currentShift.ts`. */

const val NEW_EVENT_SHEET_TITLE = "איזה אירוע?"
const val NEW_EVENT_SHEET_CLOSE = "סגירה"
const val NEW_EVENT_MORE_TYPES_TITLE = "סוגים נוספים"
const val NEW_EVENT_HINT =
    "לחיצה פותחת את האירוע ואת הדיווח. פתחת אירוע בטעות? ניתן למחוק אותו כל עוד לא הוזנו בו נתונים"

const val LIVE_SHIFT_NEW_EVENT_ACTION = "אירוע חדש"
const val LIVE_SHIFT_ODOMETER_ACTION = "קילומטרים"
const val ON_SHIFT_BAR_ACTION = "למשמרת"
const val LIVE_SHIFT_ACTIVE_STAMP = "במשמרת"
const val LIVE_SHIFT_PLANNED_STAMP = "מתוכננת"
const val LIVE_SHIFT_NO_EVENTS = "עוד לא נפתחו אירועים במשמרת."
const val LIVE_SHIFT_BACK = "חזרה"
const val LIVE_SHIFT_LOADING = "טוען משמרת…"
const val LIVE_SHIFT_RETRY = "רענון"
const val LIVE_SHIFT_UNNAMED_CREW_MEMBER = "מתנדב"
const val LIVE_SHIFT_LOAD_FAILED = "טעינת המשמרת נכשלה. בדקו את החיבור ונסו שוב."
const val LIVE_SHIFT_NOT_AVAILABLE = "אין לך הרשאה לצפות במשמרת זו או שהמשמרת אינה קיימת."
const val SHIFT_EVENT_DELETE_TITLE = "למחוק את האירוע?"
const val SHIFT_EVENT_DELETE_BODY = "האירוע עוד ריק, ולכן אפשר למחוק אותו."
const val SHIFT_EVENT_MENU_LABEL = "פעולות לאירוע"
const val SHIFT_EVENT_DELETE_ACTION = "מחיקת האירוע"
const val SHIFT_EVENT_DELETE_CANCEL = "ביטול"

val NEW_EVENT_PRIMARY_TYPES = listOf("תאונה", "תקוע", "נטוש", "הפוך")

data class CurrentShift(
    val id: String,
    val shiftKind: String,
    val shiftDate: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val vehicleType: String,
)

data class NewEventTypeOrder<T>(val primary: List<T>, val more: List<T>)

private fun hoursLeftLabel(hours: Long): String =
    if (hours == 1L) "עוד שעה" else "עוד $hours שעות"

private const val MILLIS_PER_HOUR = 3_600_000L

private fun hoursLeftUntil(deadline: Instant, now: Instant): Long {
    val millisLeft = Duration.between(now, deadline).toMillis()
    return Math.floorDiv(millisLeft + MILLIS_PER_HOUR - 1, MILLIS_PER_HOUR)
}

/** Hours left while active, hours left to document while finishing, nothing otherwise. */
fun shiftTimeLeftLabel(phase: ShiftPhase, endsAt: Instant, now: Instant): String? = when (phase) {
    ShiftPhase.ACTIVE -> hoursLeftLabel(hoursLeftUntil(endsAt, now))
    ShiftPhase.FINISHING -> hoursLeftLabel(hoursLeftUntil(endsAt.plus(CREW_GRACE), now))
    else -> null
}

fun liveShiftStamp(phase: ShiftPhase, status: ShiftStatus): StampDescriptor = when (phase) {
    ShiftPhase.ACTIVE -> StampDescriptor(LIVE_SHIFT_ACTIVE_STAMP, StampTone.PARTIAL)
    ShiftPhase.PLANNED -> StampDescriptor(LIVE_SHIFT_PLANNED_STAMP, StampTone.DRAFT)
    else -> shiftStamp(status)
}

fun liveShiftEventsTitle(count: Int): String = "אירועי המשמרת ($count)"

fun liveShiftEventTypeLabel(typeName: String): String =
    if (typeName.isEmpty()) "(משמרת)" else "$typeName (משמרת)"

/** The bar over the navigation: which shift is running, or that its documentation is still open. */
fun onShiftBarTitle(shift: CurrentShift, phase: ShiftPhase): String {
    if (phase == ShiftPhase.FINISHING) return "המשמרת הסתיימה, אפשר להשלים תיעוד"
    return "במשמרת ${currentShiftTitle(shift)}"
}

/** The end of the bar: until when the shift runs, or how long is left to document it. */
fun onShiftBarNote(shift: CurrentShift, phase: ShiftPhase, now: Instant): String {
    if (phase == ShiftPhase.FINISHING) return hoursLeftLabel(hoursLeftUntil(shift.endsAt.plus(CREW_GRACE), now))
    return "עד ${formatJerusalemTimeOfDay(shift.endsAt)}"
}

fun currentShiftTitle(shift: CurrentShift): String =
    "${shiftKindLabel(shift.shiftKind)} · ${VEHICLE_TYPE_LABELS[shift.vehicleType] ?: shift.vehicleType}"

/** "נותרו 5:12 שעות". The last hour counts in minutes. */
fun shiftClockLeftLabel(endsAt: Instant, now: Instant): String {
    val minutes = Duration.between(now, endsAt).toMinutes().coerceAtLeast(0)
    if (minutes < MINUTES_PER_HOUR) return "נותרו $minutes דקות"
    val rest = (minutes % MINUTES_PER_HOUR).toString().padStart(2, '0')
    return "נותרו ${minutes / MINUTES_PER_HOUR}:$rest שעות"
}

private const val MINUTES_PER_HOUR = 60L

/** How much of the shift has passed, from 0 to 1. */
fun shiftProgress(startsAt: Instant, endsAt: Instant, now: Instant): Float {
    val whole = Duration.between(startsAt, endsAt).toMillis()
    if (whole <= 0) return 1f
    return (Duration.between(startsAt, now).toMillis().toFloat() / whole).coerceIn(0f, 1f)
}

fun shouldOpenShiftScreen(phase: ShiftPhase, alreadyOpened: Boolean): Boolean =
    phase == ShiftPhase.ACTIVE && !alreadyOpened

fun showBar(phase: ShiftPhase, onShiftScreenOfThisShift: Boolean): Boolean =
    isShiftBarPhase(phase) && !onShiftScreenOfThisShift

/** Everyone, leads included, opens events only while the shift's event window is open. */
fun canCreateShiftEvent(window: ShiftCrewWindow, now: Instant): Boolean = window.isEventWindowOpen(now)

/** Only an empty event. Leads at any time; the crew while the window is open and the event is not done. */
fun canDeleteShiftEvent(
    canManage: Boolean,
    window: ShiftCrewWindow,
    empty: Boolean,
    done: Boolean,
    now: Instant,
): Boolean {
    if (!empty) return false
    if (canManage) return true
    return window.isEventWindowOpen(now) && !done
}

fun <T> orderEventTypesForNewEvent(types: List<T>, nameOf: (T) -> String): NewEventTypeOrder<T> {
    val primary = NEW_EVENT_PRIMARY_TYPES.mapNotNull { name -> types.firstOrNull { nameOf(it) == name } }
    val more = types.filter { it !in primary }
    return NewEventTypeOrder(primary, more)
}

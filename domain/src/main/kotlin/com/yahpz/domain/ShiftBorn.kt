package com.yahpz.domain

import java.time.Instant

/**
 * Shift-born events (`events.origin = 'shift'`): one shared report for the whole crew,
 * saved through `save_shift_born_event_fill`. Mirrors web `src/lib/shiftBornEvents.ts`
 * and `src/lib/shiftBornFill.ts`.
 */

const val SHIFT_ORIGIN = "shift"
const val SHIFT_BORN_CHIP = "ממשמרת"
const val SHIFT_BORN_FILL_TITLE = "תיעוד אירוע ממשמרת"
const val SHIFT_BORN_REOPEN_ACTION = "פתיחה מחדש"
const val SHIFT_BORN_REOPENED = "האירוע נפתח מחדש"
const val STALE_SAVE_MESSAGE = "מישהו שמר לפניך — רעננו"
const val COUNT_DECREASE_BLOCKED = "לא ניתן להקטין — קיימים אירועים שמולאו"
const val SHIFT_BORN_TOO_EARLY = "ניתן לתעד החל מתאריך המשמרת."
const val SHIFT_NOT_STARTED = "המשמרת עוד לא התחילה."
const val SHIFT_WINDOW_CLOSED = "חלון התיעוד של המשמרת נסגר."
const val SHIFT_BORN_DONE_LOCKED = "התיעוד כבר הושלם. רק אחמ״ש יכול לערוך."
const val SHIFT_BORN_CANCELLED_LOCKED =
    "האירוע סומן כבוטל, ולכן אי אפשר להוסיף בו רכבים שטופלו או לפתוח אותו מחדש."
const val SHIFT_LEAD_CURRENT_INVALID_ERROR =
    "לאחמ״ש הנוכחי של האירוע אין תפקיד אחמ״ש, ולכן אי אפשר להחליף אותו כאן. בחרו אותו שוב או פנו למנהל."
const val SHIFT_LEAD_INVALID_ERROR = "האחמ״ש שנבחר אינו פעיל או אינו בעל תפקיד אחמ״ש."
const val SHIFT_BORN_CONFLICT_NOTICE =
    "מישהו שמר את האירוע בזמן שמילאתם. הפרטים שהזנתם נשמרו כאן ולא נמחקו. " +
        "בדקו אותם ולחצו שוב על שמירה כדי להחליף את הגרסה שנשמרה."
const val SHIFT_BORN_SAVE_FAILED = "שמירת האירוע נכשלה. בדקו את החיבור ונסו שוב."
const val SHIFT_BORN_NO_PERMISSION = "אין הרשאה"
const val SHIFT_BORN_ROAD_ERROR = "יש לבחור כביש"
const val SHIFT_BORN_LOCATION_ERROR = "יש להזין מיקום"
const val SHIFT_BORN_COMPLETE_FORM_ERROR = "יש להשלים את השדות המסומנים כדי לסיים את הדיווח."

data class ShiftBornEventSnapshot(
    val status: EventStatus,
    val policeEventId: String? = null,
    val treatmentDetail: String? = null,
    val treatmentNotes: String? = null,
    val roadId: String? = null,
    val location: String? = null,
    val treatedCount: Int = 0,
    val onSitePatrol: String? = null,
    val cancelled: Boolean = false,
)

private fun blank(value: String?): Boolean = value.isNullOrBlank()

fun isShiftBornEventEmpty(event: ShiftBornEventSnapshot): Boolean =
    blank(event.policeEventId) &&
        blank(event.treatmentDetail) &&
        blank(event.treatmentNotes) &&
        blank(event.roadId) &&
        blank(event.location) &&
        blank(event.onSitePatrol) &&
        event.treatedCount <= 0

/**
 * Missing פירוט הטיפול always stays pending, never סיימת לתעד / הושלם.
 * A cancelled event needs no report, so it is plain בוטל.
 */
fun shiftBornFillStamp(event: ShiftBornEventSnapshot): StampDescriptor {
    if (event.cancelled) return cancelledStamp(false)
    if (blank(event.treatmentDetail)) return StampDescriptor("ממתין לתיעוד", StampTone.PENDING)
    if (event.status == EventStatus.DONE) return StampDescriptor("הושלם", StampTone.DONE)
    if (isShiftBornEventEmpty(event)) return StampDescriptor("ממתין לתיעוד", StampTone.DRAFT)
    return StampDescriptor("טיוטה נשמרה", StampTone.DRAFT)
}

/** Mine inbox: open until פירוט הטיפול is filled and status is done. A cancelled event needs no report. */
fun mineShiftBornIsOpen(status: EventStatus, treatmentDetail: String?, cancelled: Boolean = false): Boolean {
    if (cancelled) return false
    if (blank(treatmentDetail)) return true
    return status != EventStatus.DONE
}

/** Pending in the personal inbox: still open, and the shift date has come. */
fun mineShiftBornIsPending(
    status: EventStatus,
    treatmentDetail: String?,
    shiftDate: String,
    today: String,
    cancelled: Boolean = false,
): Boolean = !isShiftFuture(shiftDate, today) && mineShiftBornIsOpen(status, treatmentDetail, cancelled)

/**
 * CTA on a shift-born card. It follows the shared report, not the viewer's own
 * participation row: a crew row marked done by an old per-responder fill must not hide
 * the way into a report that is still open.
 */
fun shiftBornFillCtaLabel(event: ShiftBornEventSnapshot): String? {
    if (!mineShiftBornIsOpen(event.status, event.treatmentDetail, event.cancelled)) return null
    return if (isShiftBornEventEmpty(event)) "השלמת התיעוד" else "המשך התיעוד"
}

fun lastSavedByLabel(name: String?): String? {
    val trimmed = name?.trim()
    if (trimmed.isNullOrEmpty()) return null
    return "נשמר ע״י $trimmed"
}

/** Leads always; the crew once the shift may be documented and until its 30 days end. */
fun canEditShift(canManage: Boolean, onCrew: Boolean, window: ShiftCrewWindow, now: Instant): Boolean =
    canManage || (onCrew && !window.isTooEarly(now) && !window.isCrewEditExpired(now))

/** Whether the shared report opens for editing, and why not, in words the reader can act on. */
data class ShiftBornFillAccess(val readOnly: Boolean, val notice: String? = null)

private fun lockedFill(notice: String?) = ShiftBornFillAccess(readOnly = true, notice = notice)

/**
 * A lead or admin always edits. On a shift with hours the crew edits, a done event too, while its
 * window is open. On an old shift without hours the crew edits from the shift date until the report
 * is complete, and only until 30 days after that date.
 */
fun shiftBornFillAccess(
    canManage: Boolean,
    onCrew: Boolean,
    eventDone: Boolean,
    window: ShiftCrewWindow,
    now: Instant,
): ShiftBornFillAccess = when {
    canManage -> ShiftBornFillAccess(readOnly = false)
    !onCrew -> lockedFill(null)
    window.isCrewEditExpired(now) -> lockedFill(SHIFT_CREW_EDIT_EXPIRED_MESSAGE)
    window.hasHours -> if (window.isTooEarly(now)) lockedFill(SHIFT_NOT_STARTED) else ShiftBornFillAccess(false)
    eventDone && !window.isReopened(now) -> lockedFill(SHIFT_BORN_DONE_LOCKED)
    window.isTooEarly(now) -> lockedFill(SHIFT_BORN_TOO_EARLY)
    else -> ShiftBornFillAccess(readOnly = false)
}

/** 'פתיחה מחדש' of a done event; a cancelled one stays cancelled. */
fun canReopenShiftBornEvent(
    canManage: Boolean,
    onCrew: Boolean,
    eventDone: Boolean,
    cancelled: Boolean,
    window: ShiftCrewWindow,
    now: Instant,
): Boolean {
    if (!eventDone || cancelled) return false
    if (!window.hasHours && !window.isReopened(now)) return false
    if (canManage) return true
    return onCrew && !window.isTooEarly(now) && !window.isCrewEditExpired(now)
}

/** Whether photos may be added to the event from the shared report. */
fun shiftBornMediaWritable(
    canManage: Boolean,
    onCrew: Boolean,
    cancelled: Boolean,
    window: ShiftCrewWindow,
    now: Instant,
): Boolean {
    if (!onCrew || cancelled || window.isTooEarly(now)) return false
    return canManage || !window.isCrewEditExpired(now)
}

data class ShiftBornTreated(val vehicleKindId: String, val quantity: Int)

data class ShiftBornFillDraft(
    val policeEventId: String = "",
    val treatmentDetail: String = "",
    val treatmentNotes: String = "",
    val roadId: String = "",
    val location: String = "",
    val treated: List<ShiftBornTreated> = emptyList(),
    val treatedPlates: List<TreatedPlate> = emptyList(),
    val onSitePatrol: String = "",
    /** The event's main אחמ״ש. */
    val shiftLeadId: String = "",
)

data class ShiftBornFillErrors(
    val roadId: String? = null,
    val location: String? = null,
    val treatmentDetail: String? = null,
) {
    val isEmpty: Boolean get() = roadId == null && location == null && treatmentDetail == null
}

/**
 * Completion bar for the shared report: where it happened and what was done.
 * No end time, KM, plate or odometer — those never apply to a shift-born event.
 * A cancelled event keeps the place fields and has no פירוט minimum:
 * blank and short text are both valid.
 */
fun shiftBornCompleteErrors(draft: ShiftBornFillDraft, cancelled: Boolean = false): ShiftBornFillErrors {
    val detail = treatmentDetailError(draft.treatmentDetail, FillMode.COMPLETE, cancelled)
    return ShiftBornFillErrors(
        roadId = if (draft.roadId.isBlank()) SHIFT_BORN_ROAD_ERROR else null,
        location = if (draft.location.isBlank()) SHIFT_BORN_LOCATION_ERROR else null,
        treatmentDetail = detail,
    )
}

/** Counter step for רכבים שטופלו, clamped to 0..99; a zero row is dropped. */
fun bumpShiftBornTreated(
    treated: List<ShiftBornTreated>,
    vehicleKindId: String,
    delta: Int,
): List<ShiftBornTreated> {
    val previous = treated.firstOrNull { it.vehicleKindId == vehicleKindId }?.quantity ?: 0
    val quantity = (previous + delta).coerceIn(0, 99)
    val others = treated.filter { it.vehicleKindId != vehicleKindId }
    return if (quantity > 0) others + ShiftBornTreated(vehicleKindId, quantity) else others
}

/**
 * The RPC raises Hebrew messages the user can act on; show those as-is.
 * Anything else (network, unknown) gets the generic save failure.
 */
fun mapShiftBornFillError(message: String?): String {
    val raw = message.orEmpty()
    val known = listOf(
        STALE_SAVE_MESSAGE,
        COUNT_DECREASE_BLOCKED,
        SHIFT_BORN_TOO_EARLY,
        SHIFT_BORN_DONE_LOCKED,
        SHIFT_LEAD_CURRENT_INVALID_ERROR,
        SHIFT_LEAD_INVALID_ERROR,
        POLICE_EVENT_ID_DUPLICATE_ERROR,
    )
    if (raw.contains(SHIFT_WINDOW_CLOSED)) return SHIFT_CREW_EDIT_EXPIRED_MESSAGE
    if (raw.contains("event_cancelled")) return SHIFT_BORN_CANCELLED_LOCKED
    known.firstOrNull { raw.contains(it) }?.let { return it }
    knownLiveShiftMessage(raw)?.let { return it }
    if (raw.contains(SHIFT_BORN_NO_PERMISSION)) return SHIFT_BORN_NO_PERMISSION
    return SHIFT_BORN_SAVE_FAILED
}

/** Device copy of the shared report, with the version and the main אחמ״ש the edits were typed over. */
data class ShiftBornStash(
    val draft: ShiftBornFillDraft,
    val baseUpdatedAt: String?,
    val baseShiftLeadId: String,
)

data class RestoredShiftBornDraft(
    val draft: ShiftBornFillDraft,
    val restored: Boolean,
    /** A teammate saved after these edits were typed, so the next save would replace their text. */
    val serverMovedOn: Boolean,
)

/** After a teammate moved the lead, a picker this person never touched follows the server. */
fun followServerLeadWhenUntouched(
    draft: ShiftBornFillDraft,
    previousServerLeadId: String,
    nextServerLeadId: String,
): ShiftBornFillDraft =
    if (draft.shiftLeadId == previousServerLeadId) draft.copy(shiftLeadId = nextServerLeadId) else draft

fun resolveShiftBornStash(
    server: ShiftBornFillDraft,
    serverUpdatedAt: String?,
    stash: ShiftBornStash?,
): RestoredShiftBornDraft {
    val unchanged = RestoredShiftBornDraft(server, restored = false, serverMovedOn = false)
    if (stash == null) return unchanged
    val typed = followServerLeadWhenUntouched(stash.draft, stash.baseShiftLeadId, server.shiftLeadId)
    if (typed == server) return unchanged
    return RestoredShiftBornDraft(typed, restored = true, serverMovedOn = stash.baseUpdatedAt != serverUpdatedAt)
}

/** The id to send to the server: null unless someone else was picked. */
fun shiftLeadIdToSave(chosenLeadId: String, savedLeadId: String?): String? {
    val chosen = chosenLeadId.trim()
    return chosen.takeIf { it.isNotEmpty() && it != savedLeadId.orEmpty().trim() }
}

data class ShiftLeadOption(val id: String, val label: String)

/** The current lead is added when the list does not hold them, so the picker never shows blank. */
fun shiftBornLeadOptions(
    candidates: List<ShiftLeadOption>,
    currentLeadId: String,
    currentLeadLabel: String,
): List<ShiftLeadOption> {
    val currentIsMissing = currentLeadId.isNotBlank() && currentLeadLabel.isNotBlank() &&
        candidates.none { it.id == currentLeadId }
    return if (currentIsMissing) listOf(ShiftLeadOption(currentLeadId, currentLeadLabel)) + candidates else candidates
}

package com.yahpz.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * When the crew may write on a shift. Mirrors web `shiftWindow.ts`, `shiftCrewEditLimit.ts` and
 * `shiftReopenWindow.ts`; the database holds the same rules. [ShiftPhase] is only for what the
 * screens call the shift, not for what is allowed.
 */
val SHIFT_EVENT_OPENS_BEFORE: Duration = Duration.ofMinutes(30)
const val CREW_EDIT_LIMIT_DAYS = 30L

const val SHIFT_CREW_EDIT_EXPIRED_MESSAGE = "לא ניתן לערוך משמרת זו היות ובוצעה לפני למעלה מ-30 יום"

private val SHIFT_ZONE: ZoneId = ZoneId.of("Asia/Jerusalem")

data class ShiftCrewWindow(
    val shiftDate: String,
    val startsAt: Instant?,
    val endsAt: Instant?,
    /** Set when a super admin reopened a finished shift for its crew. */
    val reopenedUntil: Instant? = null,
) {
    /** A shift without hours is an old one, and follows the date rules. */
    val hasHours: Boolean get() = startsAt != null && endsAt != null

    fun isReopened(now: Instant): Boolean = reopenedUntil != null && now.isBefore(reopenedUntil)

    /** From 30 minutes before the start until 30 days after the end, or until a reopen ends. */
    fun isEventWindowOpen(now: Instant): Boolean {
        if (startsAt == null || endsAt == null) return false
        if (now.isBefore(startsAt.minus(SHIFT_EVENT_OPENS_BEFORE))) return false
        return now.isBefore(endsAt.plus(Duration.ofDays(CREW_EDIT_LIMIT_DAYS))) || isReopened(now)
    }

    fun isCrewEditExpired(now: Instant): Boolean {
        if (isReopened(now)) return false
        if (endsAt != null) return !now.isBefore(endsAt.plus(Duration.ofDays(CREW_EDIT_LIMIT_DAYS)))
        val today = now.atZone(SHIFT_ZONE).toLocalDate()
        val lastDay = runCatching { LocalDate.parse(shiftDate).plusDays(CREW_EDIT_LIMIT_DAYS) }.getOrNull()
        return lastDay != null && today.isAfter(lastDay)
    }

    fun isBeforeShiftDate(now: Instant): Boolean =
        isShiftFuture(shiftDate, now.atZone(SHIFT_ZONE).toLocalDate().toString())

    /** Too early for the crew: before the event window of a live shift, before the date of an old one. */
    fun isTooEarly(now: Instant): Boolean =
        if (startsAt != null && endsAt != null) now.isBefore(startsAt.minus(SHIFT_EVENT_OPENS_BEFORE))
        else isBeforeShiftDate(now)
}

/** `המשמרת נפתחה לתיעוד עד 27.12.2026, 14:30` */
fun shiftReopenLine(reopenedUntil: Instant): String =
    "המשמרת נפתחה לתיעוד עד ${formatDateTime(reopenedUntil.toString())}"

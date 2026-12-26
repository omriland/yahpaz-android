package com.yahpz.domain

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/** Correcting your own finished report. Mirrors web `responderLogEditWindow.ts` and the database rule. */
val LOG_EDIT_WINDOW: Duration = Duration.ofHours(12)

const val FILL_LOCKED_ERROR = "לא ניתן לערוך דיווח שהושלם. רק אחמ״ש יכול לערוך."
const val FILL_WINDOW_CLOSED_ERROR = "פג זמן העריכה. רק אחמ״ש יכול לערוך."

/** PostgREST sends offsets like "+00:00", which Instant.parse rejects on older Androids. */
fun parseServerInstant(value: String?): Instant? =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

fun logEditDeadline(finalizedAt: String?): Instant? = parseServerInstant(finalizedAt)?.plus(LOG_EDIT_WINDOW)

/**
 * A finished report is editable until 12 hours after its first סיום דיווח; a done event does not
 * close that window, a cancelled one does. A finished report with no stored time stays locked.
 */
fun canEditOwnFinalLog(
    participationStatus: ParticipationStatus,
    finalizedAt: String?,
    eventCancelled: Boolean,
    now: Instant,
): Boolean {
    if (participationStatus != ParticipationStatus.DONE) return true
    if (eventCancelled) return false
    return logEditDeadline(finalizedAt)?.let { now.isBefore(it) } ?: false
}

/** Whether the person may change this report now. */
fun isFillReadOnly(
    participationStatus: ParticipationStatus,
    eventStatus: EventStatus,
    finalizedAt: String?,
    eventCancelled: Boolean,
    now: Instant,
): Boolean =
    if (participationStatus == ParticipationStatus.DONE) {
        !canEditOwnFinalLog(participationStatus, finalizedAt, eventCancelled, now)
    } else {
        eventStatus == EventStatus.DONE
    }

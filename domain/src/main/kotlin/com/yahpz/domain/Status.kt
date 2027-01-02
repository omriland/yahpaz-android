package com.yahpz.domain

enum class EventStatus(val raw: String) {
    DRAFT("draft"),
    IN_PROGRESS("in_progress"),
    PARTIAL("partial"),
    DONE("done");

    companion object {
        fun fromRaw(raw: String?): EventStatus =
            entries.find { it.raw == raw } ?: IN_PROGRESS
    }
}

enum class ParticipationStatus(val raw: String) {
    PENDING("pending"),
    IN_PROGRESS("in_progress"),
    DONE("done");

    companion object {
        fun fromRaw(raw: String?): ParticipationStatus =
            entries.find { it.raw == raw } ?: PENDING
    }
}

enum class StampTone {
    DONE, PARTIAL, PENDING, DRAFT, ALERT
}

/** [caption]: small secondary line under the chip. */
data class StampDescriptor(val label: String, val tone: StampTone, val caption: String? = null)

const val MISSING_KM_STAMP_LABEL = "חסר ק״מ"

fun eventStamp(status: EventStatus): StampDescriptor = when (status) {
    EventStatus.DRAFT -> StampDescriptor("אירוע בהזנה", StampTone.DRAFT)
    EventStatus.IN_PROGRESS -> StampDescriptor("ממתין לתיעוד", StampTone.PENDING)
    EventStatus.PARTIAL -> StampDescriptor("תועד חלקית", StampTone.PARTIAL)
    EventStatus.DONE -> StampDescriptor("הושלם", StampTone.DONE)
}

/**
 * Viewer-relative documentation stamp for אחמ״ש lists.
 * Does not change event/participation status — only the lead-facing label.
 */
fun reportingDocumentationStamp(status: EventStatus, missingKm: Boolean): StampDescriptor =
    overlayMissingKmOnDoneStamp(eventStamp(status), missingKm)

fun overlayMissingKmOnDoneStamp(stamp: StampDescriptor, missingKm: Boolean): StampDescriptor =
    if (missingKm && stamp.tone == StampTone.DONE && stamp.label == "הושלם") {
        StampDescriptor(MISSING_KM_STAMP_LABEL, StampTone.PARTIAL)
    } else {
        stamp
    }

const val AWAITING_DOCUMENTATION_LABEL = "ממתין לתיעוד"
const val CANCELLED_AWAITING_DOCUMENTATION_LABEL = "בוטל, ממתין לתיעוד"

/**
 * Cancelled stamp. A cancellation that still needs documentation keeps that
 * need in the label, because בוטל alone hides ממתין לתיעוד.
 */
fun cancelledStamp(awaitingDocumentation: Boolean = false): StampDescriptor =
    StampDescriptor(
        if (awaitingDocumentation) CANCELLED_AWAITING_DOCUMENTATION_LABEL else "בוטל",
        StampTone.DRAFT,
    )

/**
 * Surfaces that replace the status with בוטל when the event is cancelled.
 * Waiting for documentation stays visible. Every other status stays בוטל.
 */
fun cancelledEventStamp(documentation: StampDescriptor, isCancelled: Boolean): StampDescriptor {
    if (!isCancelled) return documentation
    return cancelledStamp(documentation.label == AWAITING_DOCUMENTATION_LABEL)
}

fun participationStamp(status: ParticipationStatus, isViewer: Boolean): StampDescriptor {
    if (status == ParticipationStatus.DONE) return StampDescriptor("הושלם", StampTone.DONE)
    if (status == ParticipationStatus.IN_PROGRESS && isViewer) {
        return StampDescriptor("טיוטה נשמרה", StampTone.DRAFT)
    }
    return StampDescriptor(if (isViewer) "ממתין לתיעוד" else "ממתין למתנדב", StampTone.PENDING)
}

const val LEAD_ENTERED_LABEL = "הוזן בהצלחה"
const val AWAITING_RESPONDER_CAPTION = "ממתין למתנדב"

/**
 * Lead-facing: the אחמ״ש's part is complete and [openResponders] volunteers still owe
 * their fill. One per-person card always gets the singular caption.
 */
fun leadEnteredStamp(openResponders: Int): StampDescriptor = StampDescriptor(
    label = LEAD_ENTERED_LABEL,
    tone = StampTone.DONE,
    caption = if (openResponders > 1) "ממתין ל־$openResponders מתנדבים" else AWAITING_RESPONDER_CAPTION,
)

/** Responder finished fill; lead KM still missing. Replaces הושלם on their own stamp. */
const val FILL_DONE_AWAITING_KM_LABEL = "סיימת לתעד"

/** Responder-facing: they finished; the lead has not entered KM yet. */
const val LEAD_KM_PENDING_NOTE = "אחמ״ש טרם הזין ק״מ"

/** Responder-facing: they finished; the lead still owes end time (or other done-gate fields). */
const val AWAITING_LEAD_DETAILS_NOTE = "ממתין לפרטים נוספים מאחמש"

/** Lead-owned field that keeps stored status from becoming `done`. */
fun eventMissingLeadDoneDetails(endedAt: String?): Boolean = endedAt.isNullOrBlank()

fun leadKmPendingNote(
    participation: ParticipationStatus?,
    totalKm: Double?,
    origin: String? = null,
    missingLeadDetails: Boolean = false,
): String? {
    if (origin == "shift") return null
    if (participation != ParticipationStatus.DONE) return null
    if (missingLeadDetails) return AWAITING_LEAD_DETAILS_NOTE
    return if (totalKm == null) LEAD_KM_PENDING_NOTE else null
}

/** Own-row stamp for mine inbox / fill / detail: סיימת לתעד when lead KM is still null. */
fun mineParticipationStamp(
    status: ParticipationStatus?,
    totalKm: Double?,
    missingLeadDetails: Boolean = false,
): StampDescriptor {
    val resolved = status ?: ParticipationStatus.PENDING
    if (resolved == ParticipationStatus.DONE && missingLeadDetails) {
        return eventStamp(EventStatus.PARTIAL)
    }
    if (resolved == ParticipationStatus.DONE && totalKm == null) {
        return StampDescriptor(FILL_DONE_AWAITING_KM_LABEL, StampTone.DONE)
    }
    return participationStamp(resolved, true)
}

/** Mine inbox: fill still open, or fill done but lead KM is missing. */
fun mineInboxIsOpen(participation: ParticipationStatus?, totalKm: Double?): Boolean {
    if (participation != ParticipationStatus.DONE) return true
    return totalKm == null
}

const val EDIT_FINISHED_REPORT_LABEL = "עריכת הדיווח"

/** [finishedEditable]: a finished report still inside the time its owner may correct it. */
fun mineFillCtaLabel(status: ParticipationStatus, finishedEditable: Boolean = false): String? = when (status) {
    ParticipationStatus.DONE -> EDIT_FINISHED_REPORT_LABEL.takeIf { finishedEditable }
    ParticipationStatus.IN_PROGRESS -> "המשך התיעוד"
    ParticipationStatus.PENDING -> "השלמת התיעוד שלי"
}

fun deriveEventStatusAfterParticipation(statuses: List<ParticipationStatus>): EventStatus {
    if (statuses.isEmpty()) return EventStatus.DRAFT
    if (statuses.all { it == ParticipationStatus.DONE }) return EventStatus.DONE
    if (statuses.contains(ParticipationStatus.DONE)) return EventStatus.PARTIAL
    return EventStatus.IN_PROGRESS
}

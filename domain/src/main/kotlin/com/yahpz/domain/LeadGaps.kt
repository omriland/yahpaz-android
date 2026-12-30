package com.yahpz.domain

import java.time.Duration
import java.time.Instant

/** The details a shift lead has to fill, in the order the police give them, which is the order of the form. */
enum class LeadGapField(val label: String) {
    POLICE_EVENT_ID("מספר אירוע"),
    PATROL_CALLSIGN("או״ק"),
    DISTRICT("שלוחה"),
    EVENT_TYPE("סוג אירוע"),
    ROAD("כביש"),
    LOCATION("מיקום"),
    START_TIME("שעת התחלה"),
    END_TIME("שעת סיום"),
    RESPONDERS("מתנדב"),
    KM("ק״מ"),
}

/** One missing detail. Kilometres are missing per volunteer, so they carry whose they are. */
data class LeadGap(val field: LeadGapField, val responderId: String? = null, val personName: String? = null) {
    val label: String
        get() = if (this.field == LeadGapField.KM) "ק״מ של ${firstName(personName)}" else this.field.label
}

data class LeadGapPerson(val responderId: String, val name: String?, val owesKm: Boolean)

/** What an event holds now, from a list row or from a form in progress. */
data class LeadGapSource(
    val hasEventType: Boolean,
    val hasRoad: Boolean,
    val policeEventId: String?,
    val patrolCallsignNumber: String?,
    val hasDistrict: Boolean,
    val location: String?,
    val startTime: String?,
    val endTime: String?,
    val people: List<LeadGapPerson>,
    val isCancelled: Boolean = false,
    val isShiftBorn: Boolean = false,
)

private fun firstName(name: String?): String = name?.trim()?.substringBefore(' ')?.ifEmpty { null } ?: "מתנדב"

/** Everything still missing. A cancelled event owes nothing, and a shift's event belongs to its crew. */
fun leadGaps(source: LeadGapSource): List<LeadGap> {
    if (source.isCancelled || source.isShiftBorn) return emptyList()
    val missing = listOf(
        LeadGapField.POLICE_EVENT_ID to source.policeEventId.isNullOrBlank(),
        LeadGapField.PATROL_CALLSIGN to source.patrolCallsignNumber.isNullOrBlank(),
        LeadGapField.DISTRICT to !source.hasDistrict,
        LeadGapField.EVENT_TYPE to !source.hasEventType,
        LeadGapField.ROAD to !source.hasRoad,
        LeadGapField.LOCATION to source.location.isNullOrBlank(),
        LeadGapField.START_TIME to source.startTime.isNullOrBlank(),
        LeadGapField.END_TIME to source.endTime.isNullOrBlank(),
        LeadGapField.RESPONDERS to source.people.isEmpty(),
    ).filter { it.second }.map { LeadGap(it.first) }
    return missing + source.people.filter { it.owesKm }.map { LeadGap(LeadGapField.KM, it.responderId, it.name) }
}

/** After the edit lock only missing kilometres may still be added. */
fun fillableLeadGaps(gaps: List<LeadGap>, isLocked: Boolean): List<LeadGap> =
    if (isLocked) gaps.filter { it.field == LeadGapField.KM } else gaps

fun leadGapsLine(gaps: List<LeadGap>): String = "חסר: ${gaps.joinToString(" · ") { it.label }}"

/** The spoken name of the button that opens the drawer. */
fun leadFillActionName(gaps: List<LeadGap>): String = when {
    gaps.size != 1 -> "השלמת פרטים"
    gaps.first().field == LeadGapField.RESPONDERS -> "שיבוץ מתנדב"
    else -> "השלמת ${gaps.first().label}"
}

const val LEAD_FILL_LABEL = "השלמה"
const val LEAD_ASSIGN_LABEL = "שיבוץ"

fun leadFillActionLabel(gaps: List<LeadGap>): String =
    if (gaps.singleOrNull()?.field == LeadGapField.RESPONDERS) LEAD_ASSIGN_LABEL else LEAD_FILL_LABEL

const val FILL_MISSING_ERROR = "חסר"
const val FILL_MISSING_KM_ERROR = "צריך להזין מספר"

/**
 * What stops the drawer from saving. One asked detail must be filled. Out of several, any one is
 * enough: the rest stay missing on the list.
 */
fun leadFillErrors(asked: List<LeadGap>, stillMissing: List<LeadGap>): Map<LeadGap, String> {
    val typed = asked.filter { it.field != LeadGapField.RESPONDERS }
    val blank = typed.filter { it in stillMissing }
    if (blank.isEmpty() || blank.size < typed.size) return emptyMap()
    return blank.associateWith {
        if (it.field == LeadGapField.KM && typed.size == 1) FILL_MISSING_KM_ERROR else FILL_MISSING_ERROR
    }
}

const val KM_WAITS_FOR_MANAGER_HINT = "חריגת ק״מ (80 ומעלה) - ממתין לאישור מנהל"
const val KM_FUEL_HINT = "זה המספר שנכנס להחזר הדלק"
const val ENDS_NEXT_DAY_HINT = "מסתיים ביום למחרת"

fun kmWaitsForManager(km: String): Boolean = (km.trim().toDoubleOrNull() ?: 0.0) >= KM_EXCEPTION_THRESHOLD

fun leadFillSavedMessage(left: List<LeadGap>, savedKmWaits: Boolean, volunteersStillReporting: Boolean): String = when {
    savedKmWaits -> "נשמר, ממתין לאישור מנהל"
    left.isNotEmpty() -> "נשמר. ${leadGapsLine(left)}"
    volunteersStillReporting -> "כל הפרטים שלך הושלמו"
    else -> "האירוע הושלם"
}

/** How far back the unit's part of the front page looks. Same clock as the 12 hour list: when the event was opened. */
val UNIT_FRONT_WINDOW: Duration = Duration.ofHours(2)

fun isInUnitFrontWindow(createdAt: String?, now: Instant): Boolean {
    val created = createdAt?.let(::parseServerInstant) ?: return false
    return !created.isBefore(now.minus(UNIT_FRONT_WINDOW))
}

/** The same reading of an event while the lead is filling it. */
fun EventDraft.leadGapSource(nameOf: (responderId: String) -> String?): LeadGapSource = LeadGapSource(
    hasEventType = eventTypeId.isNotBlank(),
    hasRoad = roadId.isNotBlank(),
    policeEventId = policeEventId,
    patrolCallsignNumber = patrolCallsignNumber,
    hasDistrict = districtId.isNotBlank(),
    location = location,
    startTime = startTime,
    endTime = endTime,
    people = responders.map { LeadGapPerson(it.responderId, nameOf(it.responderId), owesKm = it.hasVehicle && it.totalKm.isBlank()) },
    isCancelled = isCancelled,
)

/** Kilometres typed on a locked event, by assignment. Only a number that was missing may be written. */
fun lockedKmWrites(stored: EventDraft, next: EventDraft): Map<String, Double> {
    val missing = stored.responders.filter { it.totalKm.isBlank() }.map { it.assignmentId }.toSet()
    return next.responders
        .filter { it.assignmentId in missing }
        .mapNotNull { row -> leadKmForSave(row.hasVehicle, row.totalKm)?.let { row.assignmentId to it } }
        .toMap()
}

/** Choosing "now" as the end is right only when the clock gives a time after the start: today, or past midnight. */
fun offersEndNow(eventDate: String, startTime: String, today: String, now: String): Boolean = when (eventDate) {
    today -> true
    else -> daysBetween(eventDate, today) == 1L && startTime.isNotBlank() && now < startTime
}

private fun daysBetween(from: String, to: String): Long? = runCatching {
    java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(from), java.time.LocalDate.parse(to))
}.getOrNull()

/** "HH:mm", so many minutes before [now]. */
fun minutesBefore(now: String, minutes: Long): String =
    java.time.LocalTime.parse(now).minusMinutes(minutes).let { "%02d:%02d".format(java.util.Locale.ROOT, it.hour, it.minute) }

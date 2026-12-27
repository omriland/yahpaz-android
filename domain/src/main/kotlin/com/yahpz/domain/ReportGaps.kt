package com.yahpz.domain

/** What a report still misses, so a person can complete only that. */

enum class ReportField(val label: String) {
    CAR("הרכב שלי באירוע"),
    ODOMETER_START("מד אוץ התחלה"),
    ODOMETER_END("מד אוץ סיום"),
    ROAD("כביש"),
    LOCATION("מיקום"),
    ROUTE("נתיב נסיעה"),
    DETAIL("פירוט הטיפול"),
}

/** The missing fields of one person's report, in form order, each with the error to show at it. */
fun reportGaps(draft: ResponderFillDraft, allowedPlates: List<String>, cancelled: Boolean = false): Map<ReportField, String> {
    val errors = validateResponderFillDraft(draft, FillMode.COMPLETE, allowedPlates, cancelled = cancelled)
    return listOf(
        ReportField.CAR to errors.vehiclePlate,
        ReportField.ODOMETER_START to errors.odometerStart,
        ReportField.ODOMETER_END to errors.odometerEnd,
        ReportField.ROUTE to errors.route,
        ReportField.DETAIL to errors.treatmentDetail,
    ).withErrors()
}

/** The missing fields of a shift event's shared report. */
fun shiftReportGaps(draft: ShiftBornFillDraft, cancelled: Boolean = false): Map<ReportField, String> {
    val errors = shiftBornCompleteErrors(draft, cancelled)
    return listOf(
        ReportField.ROAD to errors.roadId,
        ReportField.LOCATION to errors.location,
        ReportField.DETAIL to errors.treatmentDetail,
    ).withErrors()
}

private fun List<Pair<ReportField, String?>>.withErrors(): Map<ReportField, String> =
    mapNotNull { (field, error) -> error?.let { field to it } }.toMap()

/** Up to this many missing fields fit a drawer; with more, the whole report opens. */
const val REPORT_DRAWER_FIELDS = 2
const val SHIFT_REPORT_DRAWER_FIELDS = 1

/** How a report that waits reads in a list, and what its button does. [asked] is empty when the whole report opens. */
data class ReportProgress(
    val line: String,
    val actionLabel: String,
    val actionName: String,
    val asked: List<ReportField> = emptyList(),
)

val REPORT_NOT_STARTED = ReportProgress("ממתין לתיעוד", "תיעוד", "תיעוד האירוע")

/** A started report whose content is not known here. */
val REPORT_STARTED = ReportProgress("טיוטה נשמרה", "המשך", "המשך התיעוד")

fun startedReportProgress(gaps: Collection<ReportField>): ReportProgress = when {
    gaps.isEmpty() -> ReportProgress("מלא, נשאר לסיים", "סיום", "סיום הדיווח")
    gaps.size <= REPORT_DRAWER_FIELDS -> fewFieldsLeft(gaps)
    else -> REPORT_STARTED
}

fun shiftReportProgress(gaps: Collection<ReportField>): ReportProgress = when {
    gaps.isEmpty() -> ReportProgress("מוכן לסיום", "סיום", "סיום הדיווח")
    gaps.size <= SHIFT_REPORT_DRAWER_FIELDS -> fewFieldsLeft(gaps)
    else -> ReportProgress(missingFieldsLine(gaps), "תיעוד", "תיעוד האירוע")
}

private fun fewFieldsLeft(gaps: Collection<ReportField>) = ReportProgress(
    line = missingFieldsLine(gaps),
    actionLabel = "השלמה",
    actionName = "השלמת ${gaps.joinToString(" ו") { it.label }}",
    asked = gaps.toList(),
)

private fun missingFieldsLine(gaps: Collection<ReportField>): String = "חסר: ${gaps.joinToString(" · ") { it.label }}"

/** The front page's sentence about what waits, under its big number. */
fun waitingSentence(events: Int, shifts: Int): String {
    val ofEvents = when (events) {
        0 -> null
        1 -> "אירוע אחד"
        2 -> "שני אירועים"
        else -> "$events אירועים"
    }
    val ofShifts = when (shifts) {
        0 -> null
        1 -> "משמרת אחת"
        2 -> "שתי משמרות"
        else -> "$shifts משמרות"
    }
    val verb = when {
        events + shifts != 1 -> "ממתינים"
        shifts == 1 -> "ממתינה"
        else -> "ממתין"
    }
    return "${listOfNotNull(ofEvents, ofShifts).joinToString(" ו")}\n$verb לתיעוד שלך"
}

fun shiftEventsLeftLine(count: Int): String =
    if (count == 1) "נשאר אירוע אחד לתיעוד" else "נשארו $count אירועים לתיעוד"

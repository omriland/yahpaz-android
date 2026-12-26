package com.yahpz.domain

/** The person's own kilometres by month and quarter. Mirrors web `profileKmBreakdown.ts`. */
const val PROFILE_KM_TITLE = "הק״מ שלי"
const val PROFILE_KM_MONTHS_TAB = "לפי חודש"
const val PROFILE_KM_QUARTERS_TAB = "לפי רבעון"
const val PROFILE_KM_EMPTY = "עוד לא נרשמו לך ק״מ."
const val PROFILE_KM_LOAD_FAILED = "טעינת הק״מ נכשלה. בדקו את החיבור ונסו שוב."

/** [month] is the first day of the month, YYYY-MM-DD. */
data class ProfileKmMonth(val month: String, val km: Double)

data class KmPeriod(val key: String, val label: String, val km: Double)

data class ProfileKmBreakdown(val months: List<KmPeriod>, val quarters: List<KmPeriod>)

private val MONTH_NAMES_HE = listOf(
    "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
    "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
)

private const val MONTHS_PER_QUARTER = 3

private data class YearMonthKm(val year: Int, val month: Int, val km: Double) {
    val quarter: Int get() = (month + MONTHS_PER_QUARTER - 1) / MONTHS_PER_QUARTER
}

private fun ProfileKmMonth.parsed(): YearMonthKm? {
    val parts = month.split("-").mapNotNull { it.toIntOrNull() }
    if (parts.size < 2 || parts[1] !in 1..MONTH_NAMES_HE.size) return null
    return YearMonthKm(parts[0], parts[1], km)
}

private fun kmPeriods(rows: List<YearMonthKm>, key: (YearMonthKm) -> String, label: (YearMonthKm) -> String): List<KmPeriod> =
    rows.groupBy(key)
        .map { (periodKey, periodRows) -> KmPeriod(periodKey, label(periodRows.first()), periodRows.sumOf { it.km }) }
        .sortedByDescending { it.key }

fun buildProfileKmBreakdown(rows: List<ProfileKmMonth>): ProfileKmBreakdown {
    val parsed = rows.mapNotNull { it.parsed() }
    return ProfileKmBreakdown(
        months = kmPeriods(
            parsed,
            key = { "${it.year}-${it.month.toString().padStart(2, '0')}" },
            label = { "${MONTH_NAMES_HE[it.month - 1]} ${it.year}" },
        ),
        quarters = kmPeriods(
            parsed,
            key = { "${it.year}-Q${it.quarter}" },
            label = { "רבעון ${it.quarter}, ${it.year}" },
        ),
    )
}

package com.yahpz.domain

import java.time.LocalDate

internal val HEBREW_MONTH_NAMES = listOf(
    "ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני",
    "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר",
)

/** Monday first, as in [LocalDate.getDayOfWeek]. */
private val HEBREW_DAY_NAMES = listOf("יום שני", "יום שלישי", "יום רביעי", "יום חמישי", "יום שישי", "שבת", "יום ראשון")

/** "שבת, 26 בדצמבר". */
fun hebrewLongDate(date: LocalDate): String =
    "${HEBREW_DAY_NAMES[date.dayOfWeek.value - 1]}, ${date.dayOfMonth} ב${HEBREW_MONTH_NAMES[date.monthValue - 1]}"

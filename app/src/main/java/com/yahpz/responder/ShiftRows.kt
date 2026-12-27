package com.yahpz.responder

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatJerusalemTimeOfDay
import com.yahpz.domain.hebrewWeekdayLetter
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.liveShiftStamp
import com.yahpz.domain.shiftWindowPhase
import java.time.Instant
import java.time.LocalDate

/** "26.12" over the day: today, or its name. */
@Composable
fun ShiftDate(shiftDate: String, below: String = shiftDayName(shiftDate)) = DateColumn(formatDate(shiftDate).take(DAY_AND_MONTH), below)

private const val DAY_AND_MONTH = 5

/** "היום · 26.12". */
internal fun shiftDayAndDate(shiftDate: String): String = "${shiftDayName(shiftDate)} · ${formatDate(shiftDate).take(DAY_AND_MONTH)}"

internal fun shiftDayName(shiftDate: String, today: LocalDate = israelTodayDate()): String {
    if (shiftDate.take(10) == today.toString()) return "היום"
    val letter = hebrewWeekdayLetter(shiftDate)
    return if (letter == "ש") "שבת" else "יום $letter׳"
}

internal fun hoursRange(startsAt: Instant, endsAt: Instant): String =
    // Digits read left to right inside a Hebrew line, so the range is isolated to keep start before end.
    "\u2066${formatJerusalemTimeOfDay(startsAt)}–${formatJerusalemTimeOfDay(endsAt)}\u2069"

internal fun ShiftListItem.hoursLabel(): String? = toShiftWindow()?.let { hoursRange(it.startsAt, it.endsAt) }

internal fun eventCountLabel(count: Int): String = if (count == 1) "אירוע אחד" else "$count אירועים"

internal fun crewCountLabel(count: Int): String = if (count == 1) "מתנדב אחד" else "$count מתנדבים"

/** A shift in any list. */
@Composable
fun ShiftRecordRow(
    shift: ShiftListItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = shift.title,
    meta: String = listOfNotNull(
        shift.hoursLabel(),
        shift.shiftLead?.fullName?.takeIf { it.isNotBlank() }?.let { "אחמ״ש $it" },
    ).joinToString(" · "),
    dateBelow: String = shiftDayName(shift.shiftDate),
    stamp: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    highlight: String = "",
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) = RecordRow(
    title = title,
    modifier = modifier,
    meta = meta,
    onClick = onClick,
    selected = selected,
    topAligned = trailing == null,
    highlight = highlight,
    leading = { ShiftDate(shift.shiftDate, dateBelow) },
    titleEnd = stamp,
    trailing = trailing,
    below = below,
)

internal fun ShiftListItem.phase(now: Instant): ShiftPhase = toShiftWindow().let { shiftWindowPhase(it?.startsAt, it?.endsAt, now) }

internal fun ShiftListItem.isRunning(now: Instant): Boolean = phase(now) == ShiftPhase.ACTIVE

/** A running shift is a live state, in navy. Anything else is a record, with its own stamp. */
@Composable
internal fun ShiftStateStamp(shift: ShiftListItem, now: Instant) {
    val phase = shift.phase(now)
    val stamp = liveShiftStamp(phase, shift.logStatus(now))
    Stamp(stamp.label, stamp.tone.ink, live = phase == ShiftPhase.ACTIVE)
}

package com.yahpz.responder

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatTime
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.placeDisplay
import java.time.LocalDate

/** A line under an event row: what is stuck, and on whom. */
data class RowNote(val text: String, val tone: NoteTone, val icon: ImageVector = tone.icon)

/** An event in any list: the road's sign, what happened, when and where, and its stamp. */
@Composable
fun EventRecordRow(
    event: EventListItem,
    stamp: StampDescriptor,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = israelTodayDate(),
    /** For a lead: how many volunteers the report still waits for. */
    waiting: String? = null,
    note: RowNote? = null,
    selected: Boolean = false,
    highlight: String = "",
    trailing: (@Composable () -> Unit)? = null,
) {
    RecordRow(
        title = event.typeLabel.ifEmpty { "אירוע" },
        modifier = modifier,
        meta = listOfNotNull(eventRowMeta(event, today, highlight), waiting).joinToString(" · "),
        onClick = onClick,
        selected = selected,
        topAligned = true,
        titleColor = if (event.isCancelled) FieldTheme.textSecondary else FieldTheme.textPrimary,
        highlight = highlight,
        leading = { RoadSign(event.road?.name) },
        titleEnd = { StampChip(stamp) },
        trailing = trailing,
        below = note?.let { { InlineNote(it.text, tone = it.tone, icon = it.icon) } },
    )
}

/** The road is on the sign, so its name shows only when the sign has no number for it. */
internal fun eventPlace(event: EventListItem): String =
    placeDisplay(event.road?.name?.takeIf { roadSignMark(it) == RoadSignMark.Named }, event.location)

/** When and where. */
internal fun eventRowMeta(event: EventListItem, today: LocalDate, query: String = ""): String {
    // The number is not on the row; a search that found the event by it shows why.
    val policeId = event.policeEventId?.takeIf { query.isNotBlank() && it.contains(query.trim()) }
    return listOfNotNull(
        eventWhenLabel(event.eventDate, event.startedAt, today),
        eventPlace(event).takeIf { it.isNotEmpty() },
        policeId,
    ).joinToString(" · ")
}

/**
 * Card date for this list only: "היום 07:40", "אתמול 22:30", "15.11 · 18:10",
 * with the year only when it is not this year. The shared formatDate stays as is.
 */
internal fun eventWhenLabel(eventDate: String, startedAt: String?, today: LocalDate): String {
    val day = runCatching { LocalDate.parse(eventDate.take(10)) }.getOrNull()
    val time = formatTime(startedAt)
    val dayLabel = when {
        day == null -> eventDate
        day == today -> "היום"
        day == today.minusDays(1) -> "אתמול"
        day.year == today.year -> "${twoDigits(day.dayOfMonth)}.${twoDigits(day.monthValue)}"
        else -> formatDate(eventDate)
    }
    if (time == null) return dayLabel
    return if (day == today || day == today.minusDays(1)) "$dayLabel $time" else "$dayLabel · $time"
}

private fun twoDigits(n: Int) = n.toString().padStart(2, '0')

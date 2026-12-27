package com.yahpz.responder

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.REPORT_NOT_STARTED
import com.yahpz.domain.REPORT_STARTED
import com.yahpz.domain.ReportProgress
import com.yahpz.domain.formatNumber
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.shiftEventsLeftLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal const val LEAD_OWES_KM = "אחמ״ש טרם הזין ק״מ"
private const val LEAD_OWES_DETAILS = "אחמ״ש טרם השלים את פרטי האירוע"

/** Reports kept only on this phone count as started too. */
private fun EventListItem.isReportStarted(userId: String?): Boolean {
    val own = responders.firstOrNull { it.responderId == userId } ?: return false
    if (own.status == ParticipationStatus.DONE) return false
    return own.status == ParticipationStatus.IN_PROGRESS || FillDraftStore.live(own.id) != null
}

/** How far each started report got, by event. Read again whenever the events are. */
@Composable
internal fun rememberReportProgress(events: List<EventListItem>, userId: String?, actions: ReportFillActions): Map<String, ReportProgress> {
    val known = remember(userId) { mutableStateMapOf<String, ReportProgress>() }
    LaunchedEffect(events, userId) {
        events.filter { !it.isShiftBorn && it.isReportStarted(userId) }.forEach { event ->
            launch {
                try {
                    actions.loadProgress(event)?.let { known[event.id] = it }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // The row then offers to go on with the report, without saying what is missing.
                }
            }
        }
    }
    return known
}

private fun EventListItem.reportProgress(userId: String?, known: Map<String, ReportProgress>): ReportProgress =
    if (isReportStarted(userId)) known[id] ?: REPORT_STARTED else REPORT_NOT_STARTED

/** An event that waits for the person's own report. */
@Composable
internal fun WaitingReportRow(
    event: EventListItem,
    userId: String?,
    known: Map<String, ReportProgress>,
    onOpen: () -> Unit,
    onFill: (ReportFillRequest) -> Unit,
    onReport: () -> Unit,
    selected: Boolean = false,
    query: String = "",
) {
    val progress = event.reportProgress(userId, known)
    val note = mineEventNote(event, userId)?.takeIf { it.tone == NoteTone.BAD || it.tone == NoteTone.INFO }
    WorkItem(
        title = event.typeLabel.ifEmpty { "אירוע" },
        lines = listOf(eventRowMeta(event, israelTodayDate(), query)),
        statuses = listOfNotNull(
            WorkStatus(progress.line, StatusTone.DUE, YzIcons.Alert),
            WorkStatus("בוטל").takeIf { event.isCancelled },
            note?.let { WorkStatus(it.text, if (it.tone == NoteTone.BAD) StatusTone.BAD else StatusTone.PLAIN, it.icon) },
        ),
        onOpen = onOpen,
        leading = { RoadSign(event.road?.name) },
        action = WorkAction(progress.actionLabel, progress.actionName) {
            if (progress.asked.isEmpty()) onReport() else onFill(ReportFillRequest(event.id, shiftBorn = false, asked = progress.asked))
        },
        selected = selected,
        highlight = query,
    )
}

/** An event whose report the person finished. */
@Composable
internal fun DocumentedRow(event: EventListItem, userId: String?, onOpen: () -> Unit, selected: Boolean = false, query: String = "") = WorkItem(
    title = event.typeLabel.ifEmpty { "אירוע" },
    lines = listOf(eventRowMeta(event, israelTodayDate(), query)),
    statuses = documentedStatuses(event, userId),
    onOpen = onOpen,
    leading = { RoadSign(event.road?.name) },
    selected = selected,
    highlight = query,
)

internal fun documentedStatuses(event: EventListItem, userId: String?): List<WorkStatus> {
    if (event.isCancelled) return listOf(WorkStatus("בוטל"))
    if (event.freeze.isFrozen) return listOf(WorkStatus("ממתין לאישור מנהל", icon = YzIcons.Frozen))
    if (event.isShiftBorn) return listOf(WorkStatus("הושלם", StatusTone.DONE, YzIcons.Check))
    val km = userId?.let(event::ownTotalKm)
    if (mineEventNote(event, userId)?.tone != NoteTone.WARN) {
        val done = listOfNotNull("הושלם", km?.let { "${formatNumber(it)} ק״מ" }).joinToString(" · ")
        return listOf(WorkStatus(done, StatusTone.DONE, YzIcons.Check))
    }
    return listOf(
        WorkStatus("סיימת לתעד", StatusTone.DONE, YzIcons.Check),
        WorkStatus(if (km == null) LEAD_OWES_KM else LEAD_OWES_DETAILS, icon = YzIcons.Clock),
    )
}

/** One row for a shift, whatever its number of open events. */
@Composable
internal fun WaitingShiftRow(shiftId: String, open: List<EventListItem>, ui: AppUiState, onOpen: () -> Unit) {
    val shift = ui.shifts.firstOrNull { it.id == shiftId }
    WorkItem(
        title = shift?.title ?: open.first().shiftGroupTitle,
        lines = listOfNotNull(shift?.let { listOfNotNull(shiftDayAndDate(it.shiftDate), it.hoursLabel()).joinToString(" · ") }),
        statuses = listOf(WorkStatus(shiftEventsLeftLine(open.size), StatusTone.DUE, YzIcons.Alert)),
        onOpen = onOpen,
        leading = { LeadIcon(YzIcons.Shifts) },
        action = WorkAction("תיעוד", "תיעוד משמרת", onOpen),
    )
}

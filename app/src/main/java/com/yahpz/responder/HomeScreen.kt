package com.yahpz.responder

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yahpz.domain.AvailabilityStatus
import com.yahpz.domain.ProfileKmBreakdown
import com.yahpz.domain.formatNumber
import com.yahpz.domain.isShiftFuture
import com.yahpz.domain.israelToday
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.parseServerInstant
import com.yahpz.domain.waitingSentence
import java.time.Instant
import kotlinx.coroutines.launch

internal const val EVENTS_TO_REPORT_TITLE = "אירועים לתיעוד"
internal const val SHIFTS_TO_REPORT_TITLE = "משמרות לתיעוד"
private const val FINISHED_TITLE = "סיימת לתעד"
private const val OWN_TITLE = "אזור אישי"
private const val ALL_DONE_TITLE = "הכול מתועד"
private const val ALL_DONE_CAPTION = "אירוע חדש יופיע כאן כשישויך אליך."
internal const val FUEL_NEEDS_REPORT_NOTE = "אירוע שלא תועד, או ללא ק״מ, לא נכלל בהחזר הדלק הרבעוני."
internal const val DOCUMENTED_LINK = "האירועים שכבר תיעדת"

/** What the front page does to the app. */
class HomeActions(
    val refresh: suspend () -> Unit,
    val openEvent: (String) -> Unit,
    val openShift: (String) -> Unit,
    val openShifts: () -> Unit,
    val openKm: () -> Unit,
    val saveAvailability: suspend (AvailabilityStatus, String?) -> String?,
    val report: ReportFillActions,
) {
    companion object {
        fun of(app: AppModel) = HomeActions(
            refresh = app::refreshToday,
            openEvent = app::openEvent,
            openShift = app::openListedLiveShift,
            openShifts = { app.setTab(AppTab.SHIFTS) },
            openKm = { app.setToolsDestination(ToolsDestination.MY_KM) },
            saveAvailability = app::saveAvailability,
            report = ReportFillActions.of(app),
        )
    }
}

/** What waits for this person's own report. A volunteer opens on it; a shift lead has it as the second place. */
@Composable
fun HomeScreen(app: AppModel, ui: AppUiState, now: Instant, head: PageHead, onDocumented: (() -> Unit)? = null) {
    val km = rememberOwnKm(ui.userId, enabled = ui.canRespond)
    LaunchedEffect(ui.userId) {
        if (ui.userId != null && ui.events.isEmpty()) app.reloadEvents()
    }
    HomeContent(ui, now, km.breakdown, remember(app) { HomeActions.of(app) }, head, onDocumented)
}

@Composable
internal fun HomeContent(
    ui: AppUiState,
    now: Instant,
    km: ProfileKmBreakdown?,
    actions: HomeActions,
    head: PageHead = { it() },
    onDocumented: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var filling by remember { mutableStateOf<ReportFillRequest?>(null) }
    val waiting = remember(ui.events, ui.userId) { waitingReports(ui) }
    val finished = remember(ui.events, ui.userId) {
        pendingMineEvents(ui.events, ui.userId, israelToday()).filter { it.waitsForLead(ui.userId) }
    }
    val progress = rememberReportProgress(waiting.events, ui.userId, actions.report)
    val loading = ui.eventsLoading && ui.events.isEmpty()
    val refresh: () -> Unit = {
        scope.launch {
            refreshing = true
            actions.refresh()
            refreshing = false
        }
    }

    HeadedList(head = { head { if (!loading && !ui.eventsFailed) WaitingSummary(waiting) } }) { headInList ->
        PullToRefreshBox(refreshing, refresh, Modifier.fillMaxSize().background(FieldTheme.page)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "head") {
                    headInList()
                }
                if (ui.eventsFailed) {
                    item(key = "failed") {
                        EmptyState(
                            title = "טעינת האירועים נכשלה",
                            caption = "בדקו את החיבור ונסו שוב.",
                            modifier = Modifier.padding(horizontal = 16.dp),
                            actionTitle = "ניסיון נוסף",
                            onAction = refresh,
                        )
                    }
                }
                if (loading) item(key = "loading") { LoadingBlock("טוען את הדיווחים שלך…", Modifier.padding(horizontal = 16.dp)) }
                if (waiting.events.isNotEmpty()) {
                    item(key = "events") { WorkHeading(EVENTS_TO_REPORT_TITLE, waiting.events.size) }
                    items(waiting.events, key = { it.id }) { event ->
                        WaitingReportRow(
                            event = event,
                            userId = ui.userId,
                            known = progress,
                            onOpen = { actions.openEvent(event.id) },
                            onFill = { filling = it },
                            onReport = { actions.report.openWhole(event.id, false) },
                            selected = ui.openEventId == event.id,
                        )
                    }
                }
                if (waiting.shiftEvents.isNotEmpty()) {
                    item(key = "shifts") { WorkHeading(SHIFTS_TO_REPORT_TITLE, waiting.shiftEvents.size) }
                    items(waiting.shiftEvents.entries.toList(), key = { "shift-${it.key}" }) { (shiftId, open) ->
                        WaitingShiftRow(shiftId, open, ui) { actions.openShift(shiftId) }
                    }
                }
                if (waiting.events.isNotEmpty() && ui.canRespond) {
                    item(key = "fuel") { FieldNote(note = FUEL_NEEDS_REPORT_NOTE, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) }
                }
                if (finished.isNotEmpty()) {
                    item(key = "finished") { WorkHeading(FINISHED_TITLE) }
                    items(finished, key = { it.id }) { event ->
                        DocumentedRow(event, ui.userId, { actions.openEvent(event.id) }, selected = ui.openEventId == event.id)
                    }
                }
                item(key = "own") { OwnThings(ui, now, km, actions, onDocumented) }
            }
        }
    }
    filling?.let { ReportFillSheet(it, ui, actions.report, onDismiss = { filling = null }) }
}

@Composable
private fun WaitingSummary(waiting: WaitingReports) {
    if (waiting.size == 0) {
        AllDocumented()
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            waiting.size.toString(),
            style = TypeScale.numeric.copy(fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold),
            color = FieldTheme.go,
        )
        Text(
            waitingSentence(waiting.events.size, waiting.shiftEvents.size),
            style = TypeScale.bodyStrong,
            color = FieldTheme.onNavy,
        )
    }
}

@Composable
private fun AllDocumented() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DrawnCheck()
        Text(ALL_DONE_TITLE, style = TypeScale.title, color = FieldTheme.onNavy)
        Text(ALL_DONE_CAPTION, style = TypeScale.meta, color = FieldTheme.onNavyMuted, textAlign = TextAlign.Center)
    }
}

private const val CHECK_DRAW_MS = 450

/** A check that draws itself once. */
@Composable
private fun DrawnCheck() {
    val still = rememberReducedMotion()
    val drawn = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(if (still) 0 else CHECK_DRAW_MS)) }
    val ink = FieldTheme.go
    Canvas(Modifier.size(56.dp)) {
        val start = Offset(size.width * 0.23f, size.height * 0.52f)
        val turn = Offset(size.width * 0.42f, size.height * 0.71f)
        val end = Offset(size.width * 0.77f, size.height * 0.29f)
        fun stroke(from: Offset, to: Offset) = drawLine(ink, from, to, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        val firstPart = (drawn.value / FIRST_STROKE).coerceAtMost(1f)
        val secondPart = ((drawn.value - FIRST_STROKE) / (1 - FIRST_STROKE)).coerceIn(0f, 1f)
        if (firstPart > 0f) stroke(start, along(start, turn, firstPart))
        if (secondPart > 0f) stroke(turn, along(turn, end, secondPart))
    }
}

/** The short stroke's share of the whole check. */
private const val FIRST_STROKE = 0.35f

private fun DrawScope.along(from: Offset, to: Offset, share: Float): Offset = from + (to - from) * share

/** The person's own things under the work: whether they are free, the next shift, and the quarter's kilometres. */
@Composable
private fun OwnThings(ui: AppUiState, now: Instant, km: ProfileKmBreakdown?, actions: HomeActions, onDocumented: (() -> Unit)?) {
    Column {
        WorkHeading(OWN_TITLE)
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (ui.canRespond && !ui.canManageUnit) {
                AvailabilityBlock(ui.profile, locked = ui.impersonating, save = actions.saveAvailability)
            }
            val next = nextShift(ui.shifts, now, israelToday(), runningId = ui.currentShift?.id)
            RecordRow(
                title = if (next == null) "המשמרות שלי" else "המשמרת הבאה",
                meta = next?.let { listOfNotNull(shiftDayAndDate(it.shiftDate), it.hoursLabel(), it.title).joinToString(" · ") }
                    ?: "אין משמרת קרובה",
                onClick = { if (next?.isLive == true) actions.openShift(next.id) else actions.openShifts() },
                leading = { LeadIcon(YzIcons.Shifts) },
            )
            if (ui.canRespond && km != null) {
                val quarter = km.quarters.firstOrNull { it.key == currentQuarter(israelTodayDate()).key }
                RecordRow(
                    title = "${formatNumber(quarter?.km ?: 0.0)} ק״מ ברבעון הזה",
                    meta = "לפי מה שהאחמ״ש רשם",
                    onClick = actions.openKm,
                    leading = { LeadIcon(YzIcons.Gauge) },
                )
            }
            if (onDocumented != null) {
                RecordRow(title = DOCUMENTED_LINK, onClick = onDocumented, leading = { LeadIcon(YzIcons.Archive) })
            }
        }
    }
}

internal fun nextShift(shifts: List<ShiftListItem>, now: Instant, today: String, runningId: String?): ShiftListItem? =
    shifts.filter { shift ->
        val starts = parseServerInstant(shift.startsAt)
        shift.id != runningId && if (starts != null) starts.isAfter(now) else isShiftFuture(shift.shiftDate, today)
    }.minByOrNull { it.startsAt ?: it.shiftDate }

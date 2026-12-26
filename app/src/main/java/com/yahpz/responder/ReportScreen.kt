package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.REPORT_FAILED_TITLE
import com.yahpz.domain.REPORT_LOADING_TITLE
import com.yahpz.domain.REPORT_LOAD_ACTION
import com.yahpz.domain.REPORT_RANGE_ERROR
import com.yahpz.domain.ReportRow
import com.yahpz.domain.ReportSpec
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.filterReportRows
import com.yahpz.domain.isValidReportRange
import com.yahpz.domain.normalizeReturnDate
import com.yahpz.domain.reportRowSummary
import com.yahpz.domain.reportSpec
import com.yahpz.domain.returnDateToInput
import kotlinx.coroutines.launch

/**
 * One screen for every report in the library: date range, search, rows. Report kinds
 * differ only in copy and in how the loader collapses source rows into [ReportRow].
 */
@Composable
fun ReportScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val spec = remember(ui.reportKind) { reportSpec(ui.reportKind) }
    val defaults = remember(ui.reportKind) { app.defaultReportRange(ui.reportKind) }
    var from by remember(ui.reportKind) {
        mutableStateOf(returnDateToInput(ui.reportFrom ?: defaults.first))
    }
    var to by remember(ui.reportKind) {
        mutableStateOf(returnDateToInput(ui.reportTo ?: defaults.second))
    }
    var query by remember(ui.reportKind) { mutableStateOf("") }
    var rangeError by remember(ui.reportKind) { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var actionRow by remember(ui.reportKind) { mutableStateOf<ReportRow?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var applying by remember { mutableStateOf(false) }

    suspend fun load() {
        // Reports without a range still send the defaults; their loader ignores them.
        val fromIso = normalizeReturnDate(from) ?: defaults.first.takeUnless { spec.hasDateRange }
        val toIso = normalizeReturnDate(to) ?: defaults.second.takeUnless { spec.hasDateRange }
        if (fromIso == null || toIso == null || !isValidReportRange(fromIso, toIso)) {
            rangeError = REPORT_RANGE_ERROR
            return
        }
        rangeError = null
        app.reloadReport(fromIso, toIso)
    }

    LaunchedEffect(ui.reportKind) {
        if (ui.reportRows.isEmpty()) load()
    }

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(spec.title, onBack = onBack)
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    load()
                    refreshing = false
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            ReportContent(
                ui = ui,
                spec = spec,
                range = ReportRange(from, to, rangeError),
                onRange = { nextFrom, nextTo ->
                    from = nextFrom
                    to = nextTo
                },
                query = query,
                onQuery = { query = it },
                onLoad = { scope.launch { load() } },
                // A row that offers a write opens its confirm sheet instead of the fill.
                openRow = { row ->
                    if (row.actionId != null) {
                        { actionError = null; actionRow = row }
                    } else {
                        row.eventId?.takeIf { ui.ownsEventParticipation(it) }?.let { eventId -> { app.openFill(eventId) } }
                    }
                },
            )
        }
    }

    actionRow?.let { row ->
        val actionId = row.actionId ?: return@let
        AdaptiveBottomSheet(onDismissRequest = { actionRow = null }) {
            SheetBody(row.title, sub = row.subtitle) {
                row.trailing?.let { Text(it, style = TypeScale.numeric, color = FieldTheme.textPrimary) }
                row.actionConfirm?.let { Text(it, style = TypeScale.body, color = FieldTheme.textSecondary) }
                actionError?.let { NoteBox(it, tone = NoteTone.BAD) }
                PrimaryButton(
                    title = row.actionTitle.orEmpty(),
                    busy = applying,
                    onClick = {
                        scope.launch {
                            applying = true
                            val error = app.applyReportRowAction(actionId)
                            applying = false
                            actionError = error
                            if (error == null) actionRow = null
                        }
                    },
                )
                GhostButton(title = "ביטול", onClick = { actionRow = null })
            }
        }
    }
}

/** A row is tappable only when the viewer is the responder who still owns the documentation. */
private fun AppUiState.ownsEventParticipation(eventId: String): Boolean {
    val viewer = userId ?: return false
    val event = (unitEvents + events).firstOrNull { it.id == eventId } ?: return false
    return event.ownParticipation(viewer) != null
}

internal data class ReportRange(val from: String, val to: String, val error: String?)

@Composable
internal fun ReportContent(
    ui: AppUiState,
    spec: ReportSpec,
    range: ReportRange,
    onRange: (from: String, to: String) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onLoad: () -> Unit,
    openRow: (ReportRow) -> (() -> Unit)?,
) {
    val rows = filterReportRows(ui.reportRows, query.trim())
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(spec.includes, style = TypeScale.meta, color = FieldTheme.textSecondary)
        if (spec.hasDateRange) {
            FormFieldRow {
                ReturnDateField("מתאריך", range.from, { onRange(it, range.to) }, Modifier.weight(1f), showCalendar = true)
                ReturnDateField("עד תאריך", range.to, { onRange(range.from, it) }, Modifier.weight(1f), showCalendar = true)
            }
            range.error?.let { NoteBox(it, tone = NoteTone.BAD) }
        }
        YzButton(
            REPORT_LOAD_ACTION,
            onClick = onLoad,
            modifier = Modifier.fillMaxWidth(),
            look = ButtonLook.TONAL,
            icon = YzIcons.Refresh,
            busy = ui.reportLoading,
        )
        if (ui.reportRows.isNotEmpty()) SearchField(query, onQuery, spec.searchPlaceholder)
        when {
            ui.reportFailed -> EmptyState(title = REPORT_FAILED_TITLE, actionTitle = "ניסיון נוסף", onAction = onLoad)
            ui.reportLoading && ui.reportRows.isEmpty() -> LoadingBlock(REPORT_LOADING_TITLE)
            ui.reportRows.isEmpty() -> EmptyState(title = spec.emptyTitle)
            rows.isEmpty() -> EmptyState(
                title = "לא נמצאו שורות תואמות",
                actionTitle = "ניקוי חיפוש",
                onAction = { onQuery("") },
            )
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHead(reportRowSummary(rows.size))
                RecordGroup { rows.forEach { ReportRecordRow(it, query, openRow(it)) } }
            }
        }
    }
}

@Composable
private fun ReportRecordRow(row: ReportRow, query: String, onOpen: (() -> Unit)?) {
    RecordRow(
        title = row.title,
        meta = row.subtitle.ifEmpty { null },
        onClick = onOpen,
        topAligned = true,
        highlight = query,
        titleEnd = { row.stampLabel?.let { StampChip(StampDescriptor(it, row.stampTone)) } },
        below = {
            row.trailing?.let { Text(it, style = TypeScale.numeric, color = FieldTheme.textPrimary) }
            row.detail?.let { Text(it, style = TypeScale.meta, color = FieldTheme.textSecondary) }
        },
    )
}

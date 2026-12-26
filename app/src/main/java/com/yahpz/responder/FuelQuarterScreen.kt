package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.FUEL_QUARTER_CAPTION
import com.yahpz.domain.FUEL_QUARTER_EMPTY
import com.yahpz.domain.FUEL_QUARTER_LOAD_FAILED
import com.yahpz.domain.FUEL_QUARTER_SEARCH_EMPTY
import com.yahpz.domain.FUEL_QUARTER_SEARCH_PLACEHOLDER
import com.yahpz.domain.FUEL_QUARTER_TITLE
import com.yahpz.domain.FuelQuarterRow
import com.yahpz.domain.defaultFuelQuarter
import com.yahpz.domain.filterFuelQuarterRows
import com.yahpz.domain.formatNumber
import com.yahpz.domain.fuelQuarterLabel
import com.yahpz.domain.sumRemainingKm
import com.yahpz.domain.unitFuelQuarterKpisFromRows
import kotlinx.coroutines.launch

@Composable
fun FuelQuarterScreen(app: AppModel, ui: AppUiState, onBack: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val initial = remember { defaultFuelQuarter() }
    var year by remember { mutableIntStateOf(ui.fuelQuarterYear ?: initial.year) }
    var quarter by remember { mutableIntStateOf(ui.fuelQuarterQuarter ?: initial.quarter) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(year, quarter, ui.userId) {
        if (ui.userId != null && ui.canAdmin) {
            app.reloadFuelQuarter(year, quarter)
        }
    }

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(FUEL_QUARTER_TITLE, onBack = onBack)
        FuelQuarterContent(
            ui = ui,
            year = year,
            quarter = quarter,
            onPeriod = { nextYear, nextQuarter ->
                year = nextYear
                quarter = nextQuarter
            },
            query = query,
            onQuery = { query = it },
            onRetry = { scope.launch { app.reloadFuelQuarter(year, quarter) } },
        )
    }
}

@Composable
internal fun FuelQuarterContent(
    ui: AppUiState,
    year: Int,
    quarter: Int,
    onPeriod: (year: Int, quarter: Int) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val workbook = ui.fuelQuarter?.takeIf { it.year == year && it.quarter == quarter }
    val rows = workbook?.rows.orEmpty()
    val filtered = filterFuelQuarterRows(rows, query)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(FUEL_QUARTER_CAPTION, style = TypeScale.meta, color = FieldTheme.textSecondary)
        QuarterPicker(year, quarter, onPeriod)
        when {
            ui.fuelQuarterFailed && workbook == null -> EmptyState(
                title = FUEL_QUARTER_LOAD_FAILED,
                actionTitle = "ניסיון נוסף",
                onAction = onRetry,
            )
            workbook == null -> LoadingBlock("טוען כרטיסי דלק…")
            rows.isEmpty() -> EmptyState(title = FUEL_QUARTER_EMPTY)
            else -> {
                if (workbook.status == "locked") NoteBox("הרבעון נעול.", icon = YzIcons.Lock)
                FuelUnitSummary(rows)
                SearchField(query, onQuery, FUEL_QUARTER_SEARCH_PLACEHOLDER)
                if (filtered.isEmpty()) {
                    EmptyState(title = FUEL_QUARTER_SEARCH_EMPTY, actionTitle = "ניקוי חיפוש", onAction = { onQuery("") })
                } else {
                    RecordGroup { filtered.forEach { FuelResponderRow(it, workbook.monthLabels, query) } }
                }
            }
        }
    }
}

@Composable
private fun QuarterPicker(year: Int, quarter: Int, onPeriod: (year: Int, quarter: Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var shownYear by remember(open) { mutableIntStateOf(year) }
    PickerField(label = "", value = "${fuelQuarterLabel(quarter)} · $year", placeholder = "", onClick = { open = true })
    if (!open) return
    AdaptiveBottomSheet(onDismissRequest = { open = false }) {
        SheetBody("בחירת רבעון") {
            YearStepper(shownYear, onChange = { shownYear = it })
            choiceRows(listOf(1, 2, 3, 4)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { option ->
                        ChoiceTile(
                            title = fuelQuarterLabel(option),
                            selected = option == quarter && shownYear == year,
                            onClick = {
                                onPeriod(shownYear, option)
                                open = false
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun YearStepper(year: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("שנה", style = TypeScale.label, color = FieldTheme.textSecondary, modifier = Modifier.weight(1f))
        YzIconButton(YzIcons.Minus, "שנה קודמת", onClick = { onChange(year - 1) }, tint = FieldTheme.accent)
        Text(year.toString(), style = TypeScale.numeric, color = FieldTheme.textPrimary)
        YzIconButton(YzIcons.Plus, "שנה הבאה", onClick = { onChange(year + 1) }, tint = FieldTheme.accent)
    }
}

@Composable
private fun FuelUnitSummary(rows: List<FuelQuarterRow>) {
    val kpis = unitFuelQuarterKpisFromRows(rows)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("סיכום היחידה")
        RecordGroup {
            Column(Modifier.padding(horizontal = 4.dp)) {
                LedgerRow("סה״כ ק״מ", formatNumber(kpis.totalKm))
                LedgerRow("כרטיסים מוקצים", formatNumber(kpis.suggestedCards))
                LedgerRow("כרטיסים שחולקו", formatNumber(kpis.issuedCards))
                LedgerRow("יתרה כוללת (ק״מ)", formatNumber(sumRemainingKm(rows)))
            }
        }
    }
}

/** One volunteer: the quarter in a line, and the months behind a tap. */
@Composable
private fun FuelResponderRow(row: FuelQuarterRow, monthLabels: List<String>, query: String) {
    var open by rememberSaveable(row.responderId) { mutableStateOf(false) }
    RecordRow(
        title = row.fullName,
        meta = listOfNotNull(
            "${formatNumber(row.cards)} כרטיסים",
            "יתרה ${formatNumber(row.remainingKm)} ק״מ",
            "לא פעיל".takeIf { !row.active },
        ).joinToString(" · "),
        onClick = { open = !open },
        onClickLabel = if (open) "סגירת הפירוט" else "פירוט לפי חודש",
        topAligned = true,
        highlight = query,
        leading = { Avatar(row.fullName) },
        titleEnd = { Text("${formatNumber(row.quarterKm)} ק״מ", style = TypeScale.bodyStrong, color = FieldTheme.textPrimary) },
        below = if (open) {
            {
                LedgerRow("יתרה מרבעון קודם", formatNumber(row.openingBalanceKm))
                monthLabels.zip(listOf(row.kmMonth1, row.kmMonth2, row.kmMonth3)).forEach { (month, km) ->
                    LedgerRow(month, formatNumber(km))
                }
                LedgerRow("יתרה (ק״מ)", formatNumber(row.remainingKm))
            }
        } else {
            null
        },
    )
}

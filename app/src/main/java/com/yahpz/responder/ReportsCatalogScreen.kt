package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ReportKindId
import com.yahpz.domain.ReportSpec
import com.yahpz.domain.visibleReportSpecs

/** The reports these roles can open. */
@Composable
fun ReportsCatalogScreen(app: AppModel, ui: AppUiState, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar("דוחות וסטטיסטיקות", onBack = onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            val reports = visibleReportSpecs(ui.roles)
            val (needsCare, summaries) = reports.partition { it.id in NEEDS_CARE }
            ReportGroup("דורשים טיפול", needsCare, app::openReport)
            ReportGroup("סיכומים", summaries, app::openReport)
        }
    }
}

/** Reports that list what somebody still has to settle. The rest only sum up. */
private val NEEDS_CARE = setOf(
    ReportKindId.KM_EXCEPTIONS,
    ReportKindId.DUPLICATE_EVENTS,
    ReportKindId.KM_DISCREPANCY,
    ReportKindId.OPEN_DOCUMENTATION,
)

@Composable
private fun ReportGroup(title: String, reports: List<ReportSpec>, onOpen: (ReportKindId) -> Unit) {
    if (reports.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title)
        RecordGroup {
            reports.forEach { spec ->
                RecordRow(
                    title = spec.title,
                    meta = spec.includes,
                    onClick = { onOpen(spec.id) },
                    leading = { LeadIcon(spec.id.icon) },
                )
            }
        }
    }
}

private val ReportKindId.icon: ImageVector
    get() = when (this) {
        ReportKindId.OPEN_DOCUMENTATION -> YzIcons.Clock
        ReportKindId.EVENTS_BY_RESPONDER -> YzIcons.People
        ReportKindId.KM_EXCEPTIONS -> YzIcons.Gauge
        ReportKindId.KM_DISCREPANCY -> YzIcons.Swap
        ReportKindId.DUPLICATE_EVENTS -> YzIcons.Copy
        ReportKindId.FUEL_REFUND -> YzIcons.Route
    }

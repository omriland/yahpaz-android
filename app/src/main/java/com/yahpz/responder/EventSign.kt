package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yahpz.domain.LeadGapField
import com.yahpz.domain.israelTodayDate

/** The top of an open record. It stays in place, so the way back is always there. */
@Composable
internal fun RecordBar(onBack: () -> Unit, beside: Boolean, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(FieldTheme.navy).heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YzIconButton(
            if (beside) YzIcons.Close else YzIcons.Back,
            if (beside) "סגירה" else BACK_LABEL,
            onBack,
            tint = FieldTheme.onNavy,
        )
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** The rest of the blue head: what the record is. It scrolls away with the page. */
@Composable
internal fun RecordSign(content: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(FieldTheme.navy)) {
        content()
        SheetEdge(Modifier.padding(top = 16.dp))
    }
}

/** An event's sign: its road, its type, when and where, and how far it got. */
@Composable
internal fun EventSignBody(event: EventListItem, lead: LeadEvent) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoadSign(event.road?.name, onSign = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                event.typeLabel.ifEmpty { "אירוע" },
                style = TypeScale.title,
                color = FieldTheme.onNavy,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(eventRowMeta(event, israelTodayDate()), style = TypeScale.meta, color = FieldTheme.onNavyMuted)
        }
    }
    if (event.isCancelled) {
        Text("האירוע בוטל", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = TypeScale.metaStrong, color = FieldTheme.onNavy)
    } else if (!event.isShiftBorn) {
        EventSteps(eventSteps(lead))
    }
}

internal enum class StepState { DONE, MISSING, WAITING }

internal data class EventStep(val label: String, val state: StepState)

/** Whether each part of the event is in. Only the reports wait for someone other than the lead. */
internal fun eventSteps(lead: LeadEvent): List<EventStep> {
    val missing = lead.gaps.map { it.field }.toSet()
    val hasCrew = lead.event.responders.isNotEmpty()
    fun step(label: String, done: Boolean, otherwise: StepState = StepState.MISSING) =
        EventStep(label, if (done) StepState.DONE else otherwise)
    return listOf(
        step("פרטים", (missing - setOf(LeadGapField.KM, LeadGapField.RESPONDERS)).isEmpty()),
        step("מתנדב", hasCrew),
        step("תיעוד", hasCrew && lead.waitingFor.isEmpty(), StepState.WAITING),
        step("ק״מ", hasCrew && LeadGapField.KM !in missing),
    )
}

@Composable
private fun EventSteps(steps: List<EventStep>) {
    val spoken = steps.joinToString(", ") { "${it.label} ${if (it.state == StepState.DONE) "הושלם" else "חסר"}" }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp).clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        steps.forEach { step ->
            val done = step.state == StepState.DONE
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(4.dp).background(
                        when (step.state) {
                            StepState.DONE -> FieldTheme.onNavy
                            StepState.MISSING -> FieldTheme.go
                            StepState.WAITING -> FieldTheme.navyRaised
                        },
                        CircleShape,
                    ),
                )
                Text(step.label, style = TypeScale.label, color = if (done) FieldTheme.onNavy else FieldTheme.onNavyMuted)
            }
        }
    }
}

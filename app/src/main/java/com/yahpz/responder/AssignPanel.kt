package com.yahpz.responder

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.EVENT_ASSIGN_REMOVE
import com.yahpz.domain.EVENT_ASSIGN_REMOVE_CANCEL
import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventResponderDraft
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.canBeVehicleResponder
import com.yahpz.domain.eventReleasedToResponders
import com.yahpz.domain.eventResponderHasFilledFields
import com.yahpz.domain.filterAssignableProfiles
import com.yahpz.domain.pickerNeedsVehicleResponder
import com.yahpz.domain.toggleEventResponder

internal const val ASSIGN_TITLE = "שיבוץ מתנדבים"
internal const val ASSIGN_SEARCH_HINT = "חיפוש לפי שם או או״ק"
internal const val ASSIGN_LEAD_BLOCKED = "משובץ/ת כאחמ״ש באירוע"
private const val ASSIGN_CAR_FIRST = "באירוע חייב להיות מתנדב עם רכב, ולכן מוצגים כרגע רק מתנדבים עם רכב."

/**
 * The people to offer. Whoever was on the event when the drawer opened, [chosenBefore], comes first and stays there after
 * a removal, so no row moves under the finger. Among the rest, the first volunteer must have a car.
 */
internal fun assignCandidates(
    draft: EventDraft,
    roster: List<AssignableProfile>,
    unavailable: Set<String>,
    query: String,
    chosenBefore: Set<String> = emptySet(),
): AssignLists {
    val keeps = draft.responderIds.toSet() + chosenBefore
    val needsCar = pickerNeedsVehicleResponder(draft.responders, roster)
    val offered = roster.filter { it.id in keeps || !needsCar || canBeVehicleResponder(it) }
    val (chosen, others) = filterAssignableProfiles(offered, query).partition { it.id in chosenBefore }
    return AssignLists(chosen, others.sortedBy { it.id in unavailable })
}

internal data class AssignLists(val chosen: List<AssignableProfile>, val others: List<AssignableProfile>)

internal const val CHOSEN_TITLE = "משובצים לאירוע"
internal const val OTHERS_TITLE = "מתנדבים נוספים"

/** Assigning, always with a search. The drawer saves once, on סיום, so nobody is called by a slip of the finger. */
@Composable
internal fun ColumnScope.AssignPanel(
    about: String,
    draft: EventDraft,
    storedIds: Set<String>,
    ui: AppUiState,
    loadUnavailable: suspend () -> Set<String>,
    busy: Boolean,
    error: String?,
    onChange: (EventDraft) -> Unit,
    onDone: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var unavailable by remember { mutableStateOf(emptySet<String>()) }
    var removing by remember { mutableStateOf<AssignableProfile?>(null) }
    LaunchedEffect(Unit) { unavailable = loadUnavailable() }
    val chosenBefore = remember { draft.responderIds.toSet() }
    var removed by remember { mutableStateOf<RemovedResponder?>(null) }
    val people = assignCandidates(draft, ui.assignableProfiles, unavailable, query, chosenBefore)

    fun toggle(person: AssignableProfile) {
        removed = draft.responders.removalOf(person.id)
        onChange(draft.copy(responders = toggleEventResponder(draft.responders, person.id, hasVehicle = person.hasVehicle)))
    }
    val row: @Composable (AssignableProfile) -> Unit = { person ->
        val assigned = draft.responders.firstOrNull { it.responderId == person.id }
        AssignRow(
            person = person,
            isAssigned = assigned != null,
            isEventLead = person.id == draft.shiftLeadId && assigned == null,
            isUnavailable = person.id in unavailable,
            onToggle = { if (assigned != null && assigned.holdsData()) removing = person else toggle(person) },
        )
    }

    SheetBody(ASSIGN_TITLE, sub = about, scrolls = false) {
        SearchField(query, { query = it }, ASSIGN_SEARCH_HINT)
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 460.dp)) {
            if (people.chosen.isNotEmpty()) {
                item(key = CHOSEN_TITLE) { SectionHead(CHOSEN_TITLE, Modifier.padding(vertical = 6.dp)) }
                items(people.chosen, key = { it.id }) { row(it) }
                if (people.others.isNotEmpty()) {
                    item(key = OTHERS_TITLE) { SectionHead(OTHERS_TITLE, Modifier.padding(top = 16.dp, bottom = 6.dp)) }
                }
            }
            items(people.others, key = { it.id }) { row(it) }
            if (people.chosen.isEmpty() && people.others.isEmpty()) {
                item { SheetEmpty(if (query.isBlank()) "אין מתנדבים לשיבוץ" else "לא נמצאו מתנדבים תואמים") }
            }
        }
        removed?.let { gone ->
            UndoBar(
                UndoOffer(
                    id = gone.row.responderId,
                    name = ui.assignableProfiles.firstOrNull { it.id == gone.row.responderId }?.fullName ?: "המתנדב",
                    onUndo = {
                        onChange(draft.copy(responders = draft.responders.withRestored(gone)))
                        removed = null
                    },
                    onEnd = { removed = null },
                ),
            )
        }
        if (pickerNeedsVehicleResponder(draft.responders, ui.assignableProfiles)) FieldNote(note = ASSIGN_CAR_FIRST)
        if (error != null) NoteBox(error, tone = NoteTone.BAD)
        PrimaryButton("סיום", onClick = onDone, busy = busy)
    }
    removing?.let { person ->
        ConfirmDialog(
            title = "להסיר את ${person.fullName}?",
            text = "כבר הוזנו פרטים עבור המתנדב באירוע הזה, והם יימחקו.",
            confirmTitle = EVENT_ASSIGN_REMOVE,
            onConfirm = {
                toggle(person)
                removing = null
            },
            dismissTitle = EVENT_ASSIGN_REMOVE_CANCEL,
            onDismiss = { removing = null },
            danger = true,
        )
    }
}

/** Kilometres the lead wrote, or a report the volunteer started. */
private fun EventResponderDraft.holdsData(): Boolean =
    status != ParticipationStatus.PENDING || eventResponderHasFilledFields(copy(emergencyMeans = false))

@Composable
private fun AssignRow(
    person: AssignableProfile,
    isAssigned: Boolean,
    isEventLead: Boolean,
    isUnavailable: Boolean,
    onToggle: () -> Unit,
) {
    val sub = when {
        isEventLead -> ASSIGN_LEAD_BLOCKED
        else -> listOfNotNull(
            person.callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" },
            "בלי רכב".takeIf { !person.hasVehicle },
            "לא זמין".takeIf { isUnavailable },
        ).joinToString(" · ")
    }
    RecordRow(
        title = person.fullName,
        meta = sub,
        selected = isAssigned,
        titleColor = if (isEventLead) FieldTheme.textMuted else FieldTheme.textPrimary,
        leading = { if (isAssigned) ChosenMark() else Avatar(person.fullName) },
        trailing = {
            if (!isEventLead) {
                YzButton(
                    if (isAssigned) "הסרה" else "הוספה",
                    onToggle,
                    look = if (isAssigned) ButtonLook.OUTLINE else ButtonLook.TONAL,
                    small = true,
                )
            }
        },
    )
}

/** What the lead hears after סיום. Null when nothing changed. */
internal fun assignedMessage(draft: EventDraft, before: List<String>, nameOf: (String) -> String?): String? {
    val added = draft.responderIds - before.toSet()
    val released = eventReleasedToResponders(
        origin = null,
        policeEventId = draft.policeEventId,
        patrolCallsignNumber = draft.patrolCallsignNumber,
        hasRoad = draft.roadId.isNotBlank(),
        hasEventType = draft.eventTypeId.isNotBlank(),
    )
    return when {
        draft.responders.isEmpty() -> "לא שובצו מתנדבים"
        added.isEmpty() -> "השיבוץ עודכן".takeIf { before.size != draft.responders.size }
        !released -> "שובצו. האירוע יוצג להם כשיושלמו הפרטים"
        else -> "האירוע נשלח ל${added.joinToString(", ") { nameOf(it)?.substringBefore(' ') ?: "מתנדב" }}"
    }
}

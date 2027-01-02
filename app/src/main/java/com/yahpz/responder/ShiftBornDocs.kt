package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.LookupOption
import com.yahpz.domain.ON_SITE_PATROL_LABEL
import com.yahpz.domain.PlateType
import com.yahpz.domain.SHIFT_BORN_CANCELLED_LOCKED
import com.yahpz.domain.SHIFT_BORN_CONFLICT_NOTICE
import com.yahpz.domain.SHIFT_BORN_REOPEN_ACTION
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftBornFillErrors
import com.yahpz.domain.ShiftLeadOption
import com.yahpz.domain.bumpShiftBornTreated
import com.yahpz.domain.formatDate
import com.yahpz.domain.onSitePatrolForInput
import com.yahpz.domain.policeEventIdForInput
import com.yahpz.domain.removeTreatedPlate
import com.yahpz.domain.setTreatedPlateLeftWhere
import com.yahpz.domain.shiftBornLeadOptions
import com.yahpz.domain.shiftLeadIdToSave
import com.yahpz.domain.shiftReopenLine
import com.yahpz.domain.treatmentDetailCounter
import java.time.Instant

internal data class ShiftBornDocsState(
    val context: ShiftBornFillContext,
    val draft: ShiftBornFillDraft,
    val now: Instant,
    val leads: List<ShiftLeadOption> = emptyList(),
    val errors: ShiftBornFillErrors = ShiftBornFillErrors(),
    val formError: String? = null,
    /** Why the report is locked. */
    val notice: String? = null,
    val readOnly: Boolean = false,
    val canReopen: Boolean = false,
    val conflict: Boolean = false,
    val restoredFromDevice: Boolean = false,
    val platePending: String = "",
    val platePendingType: PlateType = PlateType.DEFAULT,
    val plateError: String? = null,
    val saving: Boolean = false,
    val completing: Boolean = false,
)

internal class ShiftBornDocsActions(
    /** The new text, and which field errors it settles. */
    val edit: (ShiftBornFillDraft, (ShiftBornFillErrors) -> ShiftBornFillErrors) -> Unit,
    val changePendingPlate: (String) -> Unit,
    val changePlateType: (PlateType) -> Unit,
    val addPlate: () -> Unit,
    val scanPlate: () -> Unit,
    val reopen: () -> Unit,
    val save: () -> Unit,
    val complete: () -> Unit,
) {
    fun edit(draft: ShiftBornFillDraft) = edit(draft) { it }
}

/** The text side of the shared shift report, with its save buttons. */
@Composable
internal fun ShiftBornDocs(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    val draft = state.draft
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ShiftBornNotices(state)
            ShiftBornPlaceFields(state, actions)
            ShiftBornTreatmentDetail(state, actions)
            ShiftBornPlates(state, actions)
            ShiftBornVehicleCounts(state, actions)
            if (state.showsLeadPicker) ShiftBornLeadPicker(state, actions)
            FormArea(
                label = "הערות",
                value = draft.treatmentNotes,
                onValueChange = { actions.edit(draft.copy(treatmentNotes = it)) },
                minHeight = 80,
                optional = !state.readOnly,
                enabled = !state.readOnly,
            )
            state.formError?.let { NoteBox(it, tone = NoteTone.BAD) }
            ShiftBornFacts(state)
        }
        ShiftBornButtons(state, actions)
    }
}

private val ShiftBornDocsState.showsLeadPicker: Boolean get() = leads.isNotEmpty() && !readOnly

/** What finishing still asks for. A cancelled event asks for nothing. */
private val ShiftBornDocsState.missing: List<String>
    get() = if (readOnly || context.isCancelled) {
        emptyList()
    } else {
        listOfNotNull(
            "כביש".takeIf { draft.roadId.isBlank() },
            "מיקום".takeIf { draft.location.isBlank() },
            "פירוט הטיפול".takeIf { !treatmentDetailCounter(draft.treatmentDetail).met },
        )
    }

@Composable
private fun ShiftBornFacts(state: ShiftBornDocsState) {
    RecordGroup {
        Column(Modifier.padding(horizontal = 4.dp)) {
            LedgerRow("תאריך", formatDate(state.context.eventDate))
            LedgerRow("סוג אירוע", state.context.eventTypeName.orEmpty())
            if (!state.showsLeadPicker) LedgerRow("אחמ״ש", state.context.shiftLeadLabel)
        }
    }
}

@Composable
private fun ShiftBornNotices(state: ShiftBornDocsState) {
    if (state.context.isCancelled) NoteBox(SHIFT_BORN_CANCELLED_LOCKED)
    if (state.conflict) NoteBox(SHIFT_BORN_CONFLICT_NOTICE, tone = NoteTone.BAD)
    state.notice?.let { NoteBox(it, icon = YzIcons.Lock) }
    val reopenedUntil = state.context.crewWindow.reopenedUntil
    if (reopenedUntil != null && state.context.crewWindow.isReopened(state.now)) NoteBox(shiftReopenLine(reopenedUntil), icon = YzIcons.Clock)
    if (state.restoredFromDevice && !state.readOnly && !state.conflict) {
        NoteBox("שוחזרו פרטים שהוזנו במכשיר ולא נשמרו. בדקו אותם ולחצו על שמירה.", tone = NoteTone.WARN)
    }
}

@Composable
private fun ShiftBornLeadPicker(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    val savedLeadId = state.context.draft.shiftLeadId
    val savedLabel = state.context.shiftLeadLabel
    val changed = shiftLeadIdToSave(state.draft.shiftLeadId, savedLeadId) != null
    LookupPickerField(
        label = "אחמ״ש",
        options = shiftBornLeadOptions(state.leads, savedLeadId, savedLabel).map { LookupOption(it.id, it.label) },
        selectedId = state.draft.shiftLeadId,
        onSelect = { id -> actions.edit(state.draft.copy(shiftLeadId = id)) },
        placeholder = "בחירת אחמ״ש",
        searchPlaceholder = "חיפוש לפי שם או או״ק",
        optional = true,
        help = if (changed && savedLabel.isNotEmpty()) {
            "$savedLabel יתווסף כאחמ״ש משני."
        } else {
            "ברירת המחדל היא אחמ״ש המשמרת."
        },
    )
}

@Composable
private fun ShiftBornPlaceFields(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    val draft = state.draft
    val roads = state.context.roads
    FormField(
        label = "מספר אירוע",
        value = draft.policeEventId,
        onValueChange = { actions.edit(draft.copy(policeEventId = policeEventIdForInput(it))) },
        keyboardType = KeyboardType.Number,
        mono = true,
        optional = !state.readOnly,
        enabled = !state.readOnly,
    )
    FormField(
        label = ON_SITE_PATROL_LABEL,
        value = draft.onSitePatrol,
        onValueChange = { actions.edit(draft.copy(onSitePatrol = onSitePatrolForInput(it))) },
        optional = !state.readOnly,
        enabled = !state.readOnly,
    )
    if (state.readOnly) {
        FormField(
            label = "כביש",
            value = roads.firstOrNull { it.id == draft.roadId }?.name.orEmpty(),
            onValueChange = {},
            enabled = false,
        )
    } else {
        LookupPickerField(
            label = "כביש",
            options = roads,
            selectedId = draft.roadId,
            onSelect = { id -> actions.edit(draft.copy(roadId = id)) { it.copy(roadId = null) } },
            placeholder = "בחירת כביש",
            searchPlaceholder = "חיפוש כביש",
            error = state.errors.roadId,
            needed = "כביש" in state.missing,
        )
    }
    FormField(
        label = "מיקום",
        value = draft.location,
        onValueChange = { value -> actions.edit(draft.copy(location = value)) { it.copy(location = null) } },
        error = state.errors.location,
        needed = "מיקום" in state.missing,
        enabled = !state.readOnly,
        placeholder = "למשל: מחלף שורק, לכיוון צפון",
    )
}

@Composable
private fun ShiftBornTreatmentDetail(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    val counter = treatmentDetailCounter(state.draft.treatmentDetail)
    FormArea(
        label = "פירוט הטיפול",
        value = state.draft.treatmentDetail,
        onValueChange = { value ->
            actions.edit(state.draft.copy(treatmentDetail = value)) { it.copy(treatmentDetail = null) }
        },
        error = state.errors.treatmentDetail,
        needed = !state.readOnly && !state.context.isCancelled && state.draft.treatmentDetail.isBlank(),
        enabled = !state.readOnly,
        counter = counter.text.takeIf { !state.readOnly && !state.context.isCancelled },
        counterMet = counter.met,
    )
}

/** A cancelled event keeps the vehicles it has and takes no new ones. */
@Composable
private fun ShiftBornPlates(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    val draft = state.draft
    TreatedPlatesSection(
        plates = draft.treatedPlates,
        pending = state.platePending,
        pendingType = state.platePendingType,
        error = state.plateError,
        readOnly = state.readOnly || state.context.isCancelled,
        onPendingChange = actions.changePendingPlate,
        onPendingTypeChange = actions.changePlateType,
        onCommit = actions.addPlate,
        onScanClick = actions.scanPlate,
        onRemove = { number ->
            actions.edit(draft.copy(treatedPlates = removeTreatedPlate(draft.treatedPlates, plateDigitsKey = number)))
        },
        onLeftWhereChange = { number, leftWhere ->
            actions.edit(
                draft.copy(treatedPlates = setTreatedPlateLeftWhere(draft.treatedPlates, plateDigitsKey = number, leftWhere = leftWhere)),
            )
        },
    )
}

@Composable
private fun ShiftBornVehicleCounts(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    val draft = state.draft
    val locked = state.readOnly || state.context.isCancelled
    val shown = state.context.vehicleKinds.map { kind -> kind to (draft.treated.firstOrNull { it.vehicleKindId == kind.id }?.quantity ?: 0) }
        .filter { (_, quantity) -> !locked || quantity > 0 }
    if (shown.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("סוגי הרכבים שטופלו")
        RecordGroup {
            shown.forEach { (kind, quantity) ->
                if (locked) {
                    LedgerRow(kind.name, quantity.toString())
                } else {
                    TreatedVehicleStepper(
                        label = kind.name,
                        value = quantity,
                        onDelta = { delta -> actions.edit(draft.copy(treated = bumpShiftBornTreated(draft.treated, kind.id, delta))) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ShiftBornButtons(state: ShiftBornDocsState, actions: ShiftBornDocsActions) {
    if (state.readOnly && !state.canReopen) return
    val missing = state.missing
    ActionDock(summary = missing.takeIf { it.isNotEmpty() }?.let { "כדי לסיים חסרים: ${it.joinToString(", ")}." }) {
        if (state.canReopen) {
            GhostButton(
                title = SHIFT_BORN_REOPEN_ACTION,
                enabled = !state.saving && !state.completing,
                onClick = actions.reopen,
            )
        }
        if (!state.readOnly) {
            ReportButtons(
                primaryTitle = "סיום דיווח",
                onPrimary = actions.complete,
                primaryBusy = state.completing,
                secondaryTitle = "שמירת טיוטה",
                onSecondary = actions.save,
                enabled = !state.saving && !state.completing,
                primaryIcon = YzIcons.Check,
            )
        }
    }
}

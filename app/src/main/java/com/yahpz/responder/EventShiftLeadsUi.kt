package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.EVENT_ASSIGN_CLOSE
import com.yahpz.domain.LookupOption
import com.yahpz.domain.MAIN_LEAD_LOCKED_HINT
import com.yahpz.domain.SECONDARY_LEAD_ADD
import com.yahpz.domain.SECONDARY_LEAD_LABEL
import com.yahpz.domain.SECONDARY_LEAD_LOCKED_HINT
import com.yahpz.domain.SECONDARY_LEAD_PICKER_EMPTY
import com.yahpz.domain.SECONDARY_LEAD_PICKER_NONE
import com.yahpz.domain.SECONDARY_LEAD_REMOVE
import com.yahpz.domain.SecondaryLead
import com.yahpz.domain.canChangeEventMainLead
import com.yahpz.domain.canManageSecondaryLeads
import com.yahpz.domain.canRemoveSecondaryLead
import com.yahpz.domain.eventLeadFieldLabel
import com.yahpz.domain.formatLeadPerson
import com.yahpz.domain.reassignMainLeads

@Composable
fun EventLeadLedgerRows(
    main: PersonName?,
    secondaries: List<EventSecondaryLeadRow>,
) {
    val mapped = secondaries.map { it.asDomain() }
    LedgerRow(
        eventLeadFieldLabel(mapped.isNotEmpty()),
        formatLeadPerson(main?.fullName, main?.callsign).ifEmpty { "—" },
    )
    mapped.forEach { row ->
        LedgerRow(SECONDARY_LEAD_LABEL, row.display.ifEmpty { "—" })
    }
}

@Composable
fun EventShiftLeadsFields(
    roles: List<String>,
    viewerId: String?,
    eventExists: Boolean,
    shiftLeadId: String,
    shiftLeadName: String,
    shiftLeadCallsign: String,
    secondaryLeads: List<SecondaryLead>,
    shiftLeadUsers: List<AssignableProfile>,
    onChange: (mainId: String, mainName: String, mainCallsign: String, secondaries: List<SecondaryLead>) -> Unit,
) {
    val canChangeMain = canChangeEventMainLead(
        roles = roles,
        eventExists = eventExists,
        viewerIsCurrentMain = viewerId != null && viewerId == shiftLeadId,
        hasSecondaries = secondaryLeads.isNotEmpty(),
    )
    val canManage = canManageSecondaryLeads(roles)
    val excludeIds = buildSet {
        add(shiftLeadId)
        addAll(secondaryLeads.map { it.userId })
    }
    val mainOptions = shiftLeadUsers.map { LookupOption(id = it.id, name = it.display) }

    fun emit(
        mainId: String,
        mainName: String,
        mainCallsign: String,
        secondaries: List<SecondaryLead>,
    ) {
        onChange(mainId, mainName, mainCallsign, secondaries)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (canChangeMain) {
            LookupPickerField(
                label = eventLeadFieldLabel(secondaryLeads.isNotEmpty()),
                options = mainOptions,
                selectedId = shiftLeadId,
                onSelect = { nextId ->
                    if (nextId == shiftLeadId) return@LookupPickerField
                    val nextPerson = shiftLeadUsers.firstOrNull { it.id == nextId }
                    val reassigned = reassignMainLeads(
                        previousMainId = shiftLeadId,
                        nextMainId = nextId,
                        previousMainName = shiftLeadName,
                        previousMainCallsign = shiftLeadCallsign,
                        secondaries = secondaryLeads,
                    )
                    emit(
                        reassigned.mainId,
                        nextPerson?.fullName.orEmpty(),
                        nextPerson?.callsign.orEmpty(),
                        reassigned.secondaries,
                    )
                },
                placeholder = "בחירת אחמ״ש",
                searchPlaceholder = "חיפוש אחמ״ש",
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LedgerRow(
                eventLeadFieldLabel(secondaryLeads.isNotEmpty()),
                formatLeadPerson(shiftLeadName, shiftLeadCallsign).ifEmpty { "—" },
            )
            if (canManage) {
                FieldNote(note = MAIN_LEAD_LOCKED_HINT)
            }
        }

        if (secondaryLeads.isNotEmpty()) {
            RecordGroup {
                secondaryLeads.forEach { row ->
                    val remove = {
                        emit(shiftLeadId, shiftLeadName, shiftLeadCallsign, secondaryLeads.filter { it.userId != row.userId })
                    }
                    RecordRow(
                        title = row.display.ifEmpty { "—" },
                        meta = if (row.locked) "$SECONDARY_LEAD_LABEL · $SECONDARY_LEAD_LOCKED_HINT" else SECONDARY_LEAD_LABEL,
                        leading = { Avatar(row.fullName) },
                        trailing = {
                            if (canRemoveSecondaryLead(roles, row.locked)) {
                                YzIconButton(YzIcons.Close, label = SECONDARY_LEAD_REMOVE, onClick = remove, tint = FieldTheme.textMuted)
                            }
                        },
                    )
                }
            }
        }

        if (canManage) {
            SecondaryLeadPicker(
                people = shiftLeadUsers,
                excludeIds = excludeIds,
                onAdd = { person ->
                    emit(
                        shiftLeadId,
                        shiftLeadName,
                        shiftLeadCallsign,
                        secondaryLeads + SecondaryLead(
                            userId = person.id,
                            locked = false,
                            fullName = person.fullName,
                            callsign = person.callsign,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun SecondaryLeadPicker(
    people: List<AssignableProfile>,
    excludeIds: Set<String>,
    onAdd: (AssignableProfile) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    YzButton(SECONDARY_LEAD_ADD, onClick = { open = true }, look = ButtonLook.TEXT, icon = YzIcons.Plus)
    if (!open) return
    val pool = people.filter { it.id !in excludeIds }
    PeopleSheet(
        title = SECONDARY_LEAD_ADD,
        closeLabel = EVENT_ASSIGN_CLOSE,
        people = pool,
        emptyText = { if (pool.isEmpty()) SECONDARY_LEAD_PICKER_EMPTY else SECONDARY_LEAD_PICKER_NONE },
        onAdd = {
            onAdd(it)
            open = false
        },
        onDismiss = { open = false },
    )
}

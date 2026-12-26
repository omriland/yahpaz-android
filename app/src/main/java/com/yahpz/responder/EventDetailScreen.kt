package com.yahpz.responder

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yahpz.domain.COCKPIT_MAPS_FAILED
import com.yahpz.domain.DOCUMENTED_EVENT_KM_LABEL
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EVENT_DELETE_CONFIRM
import com.yahpz.domain.EVENT_DELETE_CONFIRM_WITH_RESPONDERS
import com.yahpz.domain.EVENT_DELETE_TITLE
import com.yahpz.domain.EVENT_EDIT_LOCKED_TOOLTIP
import com.yahpz.domain.EVENT_EDIT_TITLE
import com.yahpz.domain.IncompleteField
import com.yahpz.domain.LEAD_ENTERED_LABEL
import com.yahpz.domain.LEAD_KM_VIEW_LABEL
import com.yahpz.domain.MY_ACTIVE_REMOVE_LOCKED
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.RESPONDERS_HELD_FOR_POLICE_ID_NOTE
import com.yahpz.domain.SECONDARY_LEAD_LABEL
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.StampTone
import com.yahpz.domain.blocksAssignedVolunteerEdit
import com.yahpz.domain.canDeleteUnassignedEvent
import com.yahpz.domain.cockpitMapsOpenUris
import com.yahpz.domain.documentedEventKmTotal
import com.yahpz.domain.eventLeadFieldLabel
import com.yahpz.domain.eventMissingLeadDoneDetails
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatNumber
import com.yahpz.domain.formatPatrolCallsign
import com.yahpz.domain.formatPlate
import com.yahpz.domain.formatTime
import com.yahpz.domain.isEventEditAgeLocked
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.leadEnteredStamp
import com.yahpz.domain.mineParticipationStamp
import com.yahpz.domain.missingEventFields
import com.yahpz.domain.participationStamp
import com.yahpz.domain.plateDigits
import com.yahpz.domain.plateLabel
import com.yahpz.domain.plateTypeFrom
import com.yahpz.domain.resolvePatrolCallsign
import com.yahpz.domain.responderCardShowsLeadKm
import com.yahpz.domain.viewerSeesDocumentedEventKm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Everything an open event does to the app, so the screen can run on plain state (and in tests). */
class EventDetailActions(
    val close: () -> Unit,
    val edit: (eventId: String) -> Unit,
    val fill: (eventId: String) -> Unit,
    /** Deletes the event; the answer is the refusal to show, or null when it is gone. */
    val delete: suspend (eventId: String) -> String?,
    val addToMyActive: suspend (eventId: String) -> Unit,
    val removeFromMyActive: suspend (eventId: String) -> Unit,
    val showToast: (text: String, tone: StampTone) -> Unit,
    val loadResponders: suspend (eventId: String) -> UnitEventDetailRespondersWrap,
    val enrichments: EnrichmentActions,
) {
    companion object {
        fun of(app: AppModel) = EventDetailActions(
            close = app::closeEvent,
            edit = app::openEditEvent,
            fill = app::openFill,
            delete = app::deleteUnitEvent,
            addToMyActive = app::addEventToMyActiveBoard,
            removeFromMyActive = app::removeEventFromMyActiveBoard,
            showToast = app::showToast,
            loadResponders = YahpazAPI::fetchUnitEventDetailResponders,
            enrichments = EnrichmentActions.live,
        )
    }
}

/** The event from whichever list holds it, freshest first. */
internal fun findEvent(ui: AppUiState, eventId: String): EventListItem? {
    val unitFirst = ui.canManageUnit
    val unit = ui.unitEvents + ui.myActiveUnitEvents + ui.myActivePinnedEvents
    return (if (unitFirst) unit + ui.events else ui.events + unit).firstOrNull { it.id == eventId }
}

/** One event's record: over the tabs on a phone, beside its list on a wide screen. */
@Composable
fun EventDetailScreen(eventId: String, ui: AppUiState, actions: EventDetailActions, besideList: Boolean = false) {
    val event = findEvent(ui, eventId)
    Column(Modifier.fillMaxSize().background(FieldTheme.page).testTag(EVENT_DETAIL_TAG)) {
        if (event == null) {
            ScreenBar("", onBack = actions.close)
            EmptyState("האירוע לא נמצא", Modifier.padding(horizontal = 16.dp), actionTitle = BACK_LABEL, onAction = actions.close)
        } else {
            EventRecord(event, ui, actions, besideList)
        }
    }
}

internal const val EVENT_DETAIL_TAG = "event-detail"

@Composable
private fun ColumnScope.EventRecord(event: EventListItem, ui: AppUiState, actions: EventDetailActions, besideList: Boolean) {
    var editBlocked by remember(event.id) { mutableStateOf(false) }
    var asksDelete by remember(event.id) { mutableStateOf(false) }
    val leads = ui.canManageUnit
    val ownPart = ui.userId?.let(event::ownParticipation)
    val crew = rememberEventCrew(event.id, enabled = leads && event.responders.isNotEmpty(), load = actions.loadResponders)

    ScreenBar(
        title = "",
        onBack = actions.close,
        backLabel = if (besideList) "סגירה" else BACK_LABEL,
        backIcon = if (besideList) YzIcons.Close else YzIcons.Back,
        actions = { if (leads) EventMenu(event, ui, actions, onAskDelete = { asksDelete = true }) },
    )
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        RecordHead(
            title = event.typeLabel.ifEmpty { "אירוע" },
            meta = listOfNotNull(
                eventWhenLabel(event.eventDate, event.startedAt, israelTodayDate()),
                event.road?.name?.let(::roadLabel),
                event.location?.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
            stamp = if (leads && ownPart == null) unitEventStamp(event, ui.userId) else recordStamp(event, ui),
        )
        EventNotes(event, ui, leads)
        if (leads) {
            CrewSection(event, ui, crew, actions)
            FieldCard { EventFacts(event, ui, crew.loaded) }
        } else {
            FieldCard { EventFacts(event, ui, loaded = null) }
            CrewSection(event, ui, crew, actions)
        }
        RecordGroup { EnrichmentsRow(event.id, ui.userId, actions.enrichments, actions.showToast) }
    }
    EventDock(
        event = event,
        ui = ui,
        ownPart = ownPart,
        onEdit = { if (event.blocksAssignedVolunteerEdit(ui.userId)) editBlocked = true else actions.edit(event.id) },
        actions = actions,
    )

    if (editBlocked) AssignedVolunteerEditBlockedSheet(onDismiss = { editBlocked = false })
    if (asksDelete) DeleteEventDialog(event, actions, onClose = { asksDelete = false })
}

private fun recordStamp(event: EventListItem, ui: AppUiState): StampDescriptor {
    val mine = ui.userId?.let(event::ownParticipation)
    return if (mine != null || event.isShiftBorn) mineEventStamp(event, ui.userId) else unitEventStamp(event, ui.userId)
}

/** A record's name in large, its stamp pressed across the corner, and a line under them. */
@Composable
fun RecordHead(title: String, meta: String, stamp: StampDescriptor?) {
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Text(
                title,
                style = TypeScale.display,
                color = FieldTheme.textPrimary,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (stamp != null) BigStamp(stamp.label, stamp.tone.ink)
        }
        Text(meta, style = TypeScale.body, color = FieldTheme.textSecondary)
        stamp?.caption?.let { Text(it, style = TypeScale.meta, color = FieldTheme.textSecondary) }
    }
}

@Composable
private fun EventNotes(event: EventListItem, ui: AppUiState, leads: Boolean) {
    event.freeze.tooltipHe?.let { NoteBox(it, tone = NoteTone.INFO, icon = YzIcons.Frozen) }
    if (leads && !event.releasedToResponders()) {
        NoteBox(RESPONDERS_HELD_FOR_POLICE_ID_NOTE, tone = NoteTone.WARN)
    }
    val mine = mineEventNote(event, ui.userId)?.takeIf { it.icon != YzIcons.Frozen }
    if (mine != null) NoteBox(mine.text, tone = mine.tone, icon = mine.icon)
}

// ---------- the facts ----------

@Composable
private fun EventFacts(event: EventListItem, ui: AppUiState, loaded: UnitEventDetailRespondersWrap?) {
    val missing = missingEventFields(event.asIncompleteSnapshot())
    val callsign = resolvePatrolCallsign(event.patrolCallsignPrefix, event.patrolCallsignNumber, event.patrolCallsign)
    LedgerRow("תאריך", formatDate(event.eventDate))
    LedgerRow("מספר אירוע", event.policeEventId.orEmpty(), missing = IncompleteField.POLICE_EVENT_ID in missing)
    LedgerRow(
        "או״ק",
        formatPatrolCallsign(callsign.prefix, callsign.number),
        missing = IncompleteField.PATROL_CALLSIGN in missing,
    )
    LedgerRow("שעת התחלה", formatTime(event.startedAt).orEmpty(), missing = event.startedAt.isNullOrBlank())
    LedgerRow("שעת סיום", formatTime(event.endedAt).orEmpty(), missing = event.endedAt.isNullOrBlank())
    LedgerRow("סוג אירוע", event.typeLabel, missing = IncompleteField.EVENT_TYPE in missing)
    event.district?.name?.let { LedgerRow("שלוחה", it) }
    LedgerRow("כביש", event.road?.name.orEmpty(), missing = IncompleteField.ROAD in missing)
    LedgerRow("מיקום", event.location.orEmpty(), missing = IncompleteField.LOCATION in missing)
    LedgerRow("נת״צ", if (event.busLane) "כן" else "לא")
    KmFacts(event, ui, loaded)
    if (event.isShiftBorn && loaded != null) {
        shiftEventPlates(loaded).takeIf { it.isNotEmpty() }?.let { LedgerRow("מספרי כלי רכב", treatedPlatesLabel(it)) }
    }
}

@Composable
private fun KmFacts(event: EventListItem, ui: AppUiState, loaded: UnitEventDetailRespondersWrap?) {
    val ownKm = ui.userId?.let(event::ownTotalKm)
    if (ownKm != null && !event.isShiftBorn) LedgerRow(OWN_KM_LABEL, "${formatNumber(ownKm)} ק״מ")
    val rows = loaded?.responders.orEmpty()
    val total = documentedEventKmTotal(rows.map { it.totalKm }) ?: return
    val viewerRow = rows.firstOrNull { it.responderId == ui.userId }
    val seesTotal = viewerSeesDocumentedEventKm(
        hasLeadRole = ui.canManageUnit,
        shiftBorn = event.isShiftBorn,
        ownParticipation = viewerRow?.status,
        ownTotalKm = viewerRow?.totalKm,
        total = total,
    )
    if (seesTotal) LedgerRow(DOCUMENTED_EVENT_KM_LABEL, "${formatNumber(total)} ק״מ")
}

private const val OWN_KM_LABEL = "הק״מ שלך, לפי האחמ״ש"

// ---------- the people ----------

internal class EventCrew(val loaded: UnitEventDetailRespondersWrap?, val failed: Boolean, val retry: () -> Unit)

@Composable
private fun rememberEventCrew(
    eventId: String,
    enabled: Boolean,
    load: suspend (String) -> UnitEventDetailRespondersWrap,
): EventCrew {
    val scope = rememberCoroutineScope()
    var loaded by remember(eventId) { mutableStateOf<UnitEventDetailRespondersWrap?>(null) }
    var failed by remember(eventId) { mutableStateOf(false) }

    suspend fun reload() {
        failed = false
        try {
            loaded = load(eventId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
    LaunchedEffect(eventId, enabled) { if (enabled) reload() }
    return EventCrew(loaded, failed, retry = { scope.launch { reload() } })
}

@Composable
private fun CrewSection(event: EventListItem, ui: AppUiState, crew: EventCrew, actions: EventDetailActions) {
    val phones = remember(ui.contacts) { ui.contacts.associate { it.id to it.phone } }
    RecordGroup {
        LeadRow(event.shiftLead, eventLeadFieldLabel(event.secondaryLeads.isNotEmpty()), phones[event.shiftLeadId], actions)
        event.secondaryLeads.forEach { LeadRow(it.profile, SECONDARY_LEAD_LABEL, phones[it.userId], actions) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("מתנדבים", count = event.responders.size)
        if (crew.failed) NoteBox(EVENT_RESPONDERS_LOAD_FAILED, tone = NoteTone.BAD, actionTitle = "ניסיון נוסף", onAction = crew.retry)
        val details = crew.loaded?.responders.orEmpty().associateBy { it.id }
        RecordGroup {
            if (event.responders.isEmpty()) EmptyLine("טרם שובצו מתנדבים לאירוע")
            event.responders.forEach { person ->
                ResponderRow(person, event, ui, details[person.id], phones[person.responderId], actions)
            }
        }
    }
}

private const val EVENT_RESPONDERS_LOAD_FAILED = "לא הצלחנו לטעון את המתנדבים."

@Composable
private fun LeadRow(person: PersonName?, role: String, phone: String?, actions: EventDetailActions) {
    val name = person?.fullName?.trim().orEmpty().ifEmpty { "—" }
    RecordRow(
        title = name,
        meta = listOfNotNull(role, person?.callsign?.takeIf { it.isNotBlank() }?.let { "או״ק $it" }).joinToString(" · "),
        leading = { Avatar(name) },
        trailing = { CallButton(name, phone, onError = { actions.showToast(it, StampTone.PENDING) }) },
    )
}

@Composable
private fun ResponderRow(
    person: ResponderSummary,
    event: EventListItem,
    ui: AppUiState,
    details: UnitEventDetailResponderRow?,
    phone: String?,
    actions: EventDetailActions,
) {
    var open by remember(person.id) { mutableStateOf(false) }
    val isViewer = person.responderId == ui.userId
    val name = person.profile?.fullName?.trim().orEmpty().ifEmpty { "מתנדב" }
    val showsKm = responderCardShowsLeadKm(ui.canManageUnit) && !event.isShiftBorn
    val callsign = person.profile?.callsign?.trim()?.takeIf { it.isNotEmpty() }?.let { "או״ק $it" }
    RecordRow(
        title = if (isViewer) "$name (הפרופיל שלי)" else name,
        meta = callsign,
        onClick = if (details != null) ({ open = !open }) else null,
        onClickLabel = if (open) "הסתרת הדיווח" else "הצגת הדיווח",
        topAligned = true,
        leading = { Avatar(name) },
        titleEnd = {
            // One report for the whole crew: no stamp of its own for each person.
            if (!event.isShiftBorn) StampChip(responderStamp(person, event, ui, isViewer))
        },
        trailing = if (isViewer) null else ({ CallButton(name, phone, onError = { actions.showToast(it, StampTone.PENDING) }) }),
        below = {
            if (showsKm) {
                val km = person.totalKm
                Text(
                    if (km == null) "ק״מ עוד לא נרשם" else "$LEAD_KM_VIEW_LABEL: ${formatNumber(km)}",
                    style = if (km == null) TypeScale.metaStrong else TypeScale.meta,
                    color = if (km == null) FieldTheme.partialOnTint else FieldTheme.textSecondary,
                )
            }
            if (open && details != null) ResponderReport(details, event.isShiftBorn)
        },
    )
}

private fun responderStamp(person: ResponderSummary, event: EventListItem, ui: AppUiState, isViewer: Boolean): StampDescriptor {
    val missingLeadDetails = eventMissingLeadDoneDetails(event.endedAt)
    if (isViewer) return mineParticipationStamp(person.status, person.totalKm, missingLeadDetails)
    val leadIsDone = ui.canManageUnit && unitEventStamp(event, ui.userId).label == LEAD_ENTERED_LABEL
    if (leadIsDone && person.status != ParticipationStatus.DONE) return leadEnteredStamp(1)
    return participationStamp(person.status, false)
}

/** What one volunteer wrote, for the lead. */
@Composable
private fun ResponderReport(row: UnitEventDetailResponderRow, shiftBorn: Boolean) {
    Column(Modifier.padding(top = 8.dp)) {
        LedgerRow("אמצעים", if (row.emergencyMeans) "כן" else "לא")
        treatedVehiclesLabel(row.treated).takeIf { it.isNotEmpty() }?.let { LedgerRow("רכבים שטופלו", it) }
        if (!shiftBorn) {
            treatedPlatesLabel(row.treatedPlates).takeIf { it.isNotEmpty() }?.let { LedgerRow("מספרי כלי רכב", it) }
            row.vehiclePlate?.trim()?.takeIf { it.isNotEmpty() }?.let { LedgerRow("לוחית רישוי", formatPlate(it)) }
            row.odometerStart?.let { LedgerRow("מד אוץ התחלה", formatNumber(it)) }
            row.odometerEnd?.let { LedgerRow("מד אוץ סיום", formatNumber(it)) }
            row.route?.trim()?.takeIf { it.isNotEmpty() }?.let { LedgerRow("נתיב נסיעה", it) }
        }
        ReportText("פירוט הטיפול", row.treatmentDetail)
        ReportText("הערות לטיפול", row.treatmentNotes)
    }
}

@Composable
private fun ReportText(label: String, text: String?) {
    val shown = text?.trim().orEmpty()
    if (shown.isEmpty()) return
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = TypeScale.meta, color = FieldTheme.textSecondary)
        Text(shown, style = TypeScale.body, color = FieldTheme.textPrimary)
    }
}

private fun treatedVehiclesLabel(treated: List<TreatedVehicleKindRow>): String =
    treated.mapNotNull { row ->
        val quantity = row.quantity ?: return@mapNotNull null
        "${row.kind?.name?.trim().orEmpty().ifEmpty { "רכב" }} × $quantity"
    }.joinToString(", ")

/** One list for a shift-born event: the lead's plates and whatever each volunteer logged, without repeats. */
private fun shiftEventPlates(detail: UnitEventDetailRespondersWrap): List<EventTreatedPlateRow> =
    (detail.sharedPlates + detail.responders.flatMap { it.treatedPlates }).distinctBy { plateDigits(it.plateNumber.orEmpty()) }

private fun treatedPlatesLabel(plates: List<EventTreatedPlateRow>): String =
    plates.mapNotNull { plate ->
        plate.plateNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { plateLabel(plateTypeFrom(plate.plateType, it), it) }
    }.joinToString(", ")

// ---------- actions ----------

@Composable
private fun EventDock(
    event: EventListItem,
    ui: AppUiState,
    ownPart: ParticipationStatus?,
    onEdit: () -> Unit,
    actions: EventDetailActions,
) {
    val context = LocalContext.current
    val fillLabel = if (ownPart != null && event.releasedToResponders()) event.fillCtaLabel(ui.userId) else null
    val mapUris = cockpitMapsOpenUris(null, null, event.road?.name, event.location)
    val canNavigate = fillLabel != null && mapUris.isNotEmpty()
    if (fillLabel == null && !ui.canManageUnit) return
    val ageLocked = ui.canManageUnit && isEventEditAgeLocked(event.createdAt, ui.roles)
    ActionDock(summary = EVENT_EDIT_LOCKED_TOOLTIP.takeIf { ageLocked }) {
        if (fillLabel != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canNavigate) {
                    YzButton(
                        "ניווט",
                        onClick = {
                            if (!openFirstMap(context, mapUris)) actions.showToast(COCKPIT_MAPS_FAILED, StampTone.PENDING)
                        },
                        look = ButtonLook.OUTLINE,
                        icon = YzIcons.Navigate,
                        large = true,
                    )
                }
                YzButton(fillLabel, { actions.fill(event.id) }, Modifier.weight(1f), icon = YzIcons.Edit, large = true)
            }
        }
        if (ui.canManageUnit) {
            GhostButton(EVENT_EDIT_TITLE, onEdit, enabled = !ageLocked, icon = YzIcons.Edit)
        }
    }
}

/** Opens the first map app that takes one of [uris]. False when none does. */
internal fun openFirstMap(context: Context, uris: List<String>): Boolean = uris.any { uri ->
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.isSuccess
}

@Composable
private fun EventMenu(event: EventListItem, ui: AppUiState, actions: EventDetailActions, onAskDelete: () -> Unit) {
    val scope = rememberCoroutineScope()
    val onBoard = unitEventLists(ui.copy(unitEventsQuery = "")).active.any { it.id == event.id }
    val canDelete = canDeleteUnassignedEvent(ui.canManageUnit, ui.canAdmin, ui.userId, event.shiftLeadId)
    OverflowMenu("פעולות לאירוע") { close ->
        if (onBoard) {
            val canLeave = canLeaveMyActive(event, ui.userId)
            MenuItem("הסרה מהאירועים הפעילים שלי", YzIcons.Minus, enabled = canLeave, note = MY_ACTIVE_REMOVE_LOCKED.takeIf { !canLeave }) {
                close()
                scope.launch { actions.removeFromMyActive(event.id) }
            }
        } else {
            MenuItem("הוספה לאירועים הפעילים שלי", YzIcons.Plus) {
                close()
                scope.launch { actions.addToMyActive(event.id) }
            }
        }
        if (canDelete) {
            MenuItem(EVENT_DELETE_TITLE, YzIcons.Trash, danger = true) {
                close()
                onAskDelete()
            }
        }
    }
}

@Composable
private fun DeleteEventDialog(event: EventListItem, actions: EventDetailActions, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    ConfirmDialog(
        title = "למחוק את האירוע?",
        text = if (event.responders.isNotEmpty()) EVENT_DELETE_CONFIRM_WITH_RESPONDERS else EVENT_DELETE_CONFIRM,
        confirmTitle = EVENT_DELETE_ACTION,
        onConfirm = {
            scope.launch {
                deleting = true
                error = actions.delete(event.id)
                deleting = false
                if (error == null) {
                    onClose()
                    actions.close()
                }
            }
        },
        onDismiss = onClose,
        danger = true,
        busy = deleting,
        error = error,
    )
}

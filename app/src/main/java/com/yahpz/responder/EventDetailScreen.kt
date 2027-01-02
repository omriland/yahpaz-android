package com.yahpz.responder

import com.yahpz.domain.EDIT_FINISHED_REPORT_LABEL
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yahpz.domain.BUS_LANE_LOCATION_LABEL
import com.yahpz.domain.DOCUMENTED_EVENT_KM_LABEL
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EVENT_DELETE_CONFIRM
import com.yahpz.domain.EVENT_DELETE_CONFIRM_WITH_RESPONDERS
import com.yahpz.domain.EVENT_DELETE_TITLE
import com.yahpz.domain.EVENT_EDIT_LOCKED_TOOLTIP
import com.yahpz.domain.EVENT_EDIT_TITLE
import com.yahpz.domain.LeadGap
import com.yahpz.domain.LeadGapField
import com.yahpz.domain.MY_ACTIVE_REMOVE_LOCKED
import com.yahpz.domain.OdometerUnit
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.RESPONDERS_HELD_FOR_POLICE_ID_NOTE
import com.yahpz.domain.ReportProgress
import com.yahpz.domain.SECONDARY_LEAD_LABEL
import com.yahpz.domain.StampTone
import com.yahpz.domain.blocksAssignedVolunteerEdit
import com.yahpz.domain.canDeleteUnassignedEvent
import com.yahpz.domain.documentedEventKmTotal
import com.yahpz.domain.eventLeadFieldLabel
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatNumber
import com.yahpz.domain.formatPatrolCallsign
import com.yahpz.domain.formatPlate
import com.yahpz.domain.formatTime
import com.yahpz.domain.isEventEditAgeLocked
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.leadFillActionName
import com.yahpz.domain.plateDigits
import com.yahpz.domain.plateLabel
import com.yahpz.domain.plateTypeFrom
import com.yahpz.domain.resolvePatrolCallsign
import com.yahpz.domain.responderCardShowsLeadKm
import com.yahpz.domain.responderOdometerKm
import com.yahpz.domain.viewerSeesDocumentedEventKm
import java.time.Instant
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
    val loadPhotos: suspend (eventId: String) -> EventPhotoSet,
    val enrichments: EnrichmentActions,
    val lead: LeadFillActions,
    val report: ReportFillActions,
    val assigningOpened: () -> Unit = {},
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
            loadPhotos = EventPhotoSet::load,
            enrichments = EnrichmentActions.live,
            lead = LeadFillActions.of(app),
            report = ReportFillActions.of(app),
            assigningOpened = app::assigningOpened,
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
            RecordBar(onBack = actions.close, beside = besideList)
            RecordSign(besideList)
            EmptyState("האירוע לא נמצא", Modifier.padding(horizontal = 16.dp), actionTitle = BACK_LABEL, onAction = actions.close)
        } else {
            EventRecord(event, ui, actions, besideList)
        }
    }
}

internal const val EVENT_DETAIL_TAG = "event-detail"

/** What is open over the event page. */
private sealed interface EventOverlay {
    data class Lead(val request: LeadFillRequest) : EventOverlay
    data class Report(val request: ReportFillRequest) : EventOverlay
    data class Contact(val contact: UnitContact) : EventOverlay
    data object EditBlocked : EventOverlay
    data object Delete : EventOverlay
}

@Composable
private fun ColumnScope.EventRecord(event: EventListItem, ui: AppUiState, actions: EventDetailActions, besideList: Boolean) {
    var overlay by remember(event.id) { mutableStateOf<EventOverlay?>(null) }
    val close = { overlay = null }
    val leads = ui.canManageUnit
    val lead = remember(event, ui.userId, ui.roles) { leadEvent(event, ui) }
    val crew = rememberEventCrew(event.id, enabled = leads && event.responders.isNotEmpty(), load = actions.loadResponders)
    val progress = rememberReportProgress(listOf(event), ui.userId, actions.report)
    val openPerson: (String?) -> Unit = { id -> ui.contacts.firstOrNull { it.id == id }?.let { overlay = EventOverlay.Contact(it) } }
    val fillLead: (List<LeadGap>) -> Unit = { overlay = EventOverlay.Lead(LeadFillRequest(event.id, it)) }
    val mayEdit = lead.mayEdit(ui)
    val openForm = { if (event.blocksAssignedVolunteerEdit(ui.userId)) overlay = EventOverlay.EditBlocked else actions.edit(event.id) }

    LaunchedEffect(ui.assignEventId) {
        if (ui.assignEventId == event.id) {
            fillLead(emptyList())
            actions.assigningOpened()
        }
    }
    val paint = signPaint(besideList)
    RecordBar(
        onBack = actions.close,
        beside = besideList,
        actions = {
            if (leads) {
                val ageLocked = isEventEditAgeLocked(event.createdAt, ui.roles)
                YzIconButton(
                    YzIcons.Edit,
                    EVENT_EDIT_TITLE,
                    onClick = openForm,
                    tint = if (ageLocked) paint.mutedInk else paint.ink,
                    enabled = !ageLocked,
                )
                EventMenu(event, ui, actions, paint.ink, onAskDelete = { overlay = EventOverlay.Delete })
            } else if (event.shiftLeadId != ui.userId) {
                YzIconButton(YzIcons.Phone, "אחמ״ש האירוע", { openPerson(event.shiftLeadId) }, tint = paint.ink)
            }
        },
    )
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        RecordSign(besideList) { EventSignBody(event, lead, besideList) }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            EventNotes(event, ui, leads)
            CrewSection(event, ui, crew, lead, mayEdit, actions, openPerson, fillLead) { id ->
                overlay = EventOverlay.Lead(LeadFillRequest(event.id, volunteerId = id))
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHead(
                    "פרטי האירוע",
                    actionTitle = "עריכה".takeIf { leads && !isEventEditAgeLocked(event.createdAt, ui.roles) },
                    onAction = openForm,
                )
                Column(Modifier.padding(horizontal = 4.dp)) { EventFacts(event, ui, crew.loaded.takeIf { leads }, lead, mayEdit, fillLead) }
            }
            EventPhotos(event.id, ui.userId, actions.loadPhotos)
            RecordGroup { EnrichmentsRow(event.id, ui.userId, actions.enrichments, actions.showToast) }
        }
    }
    EventDock(event, ui, lead, progress[event.id], fillLead, onReport = { overlay = EventOverlay.Report(it) }, actions)

    when (val shown = overlay) {
        null -> {}
        is EventOverlay.Lead -> LeadFillSheet(shown.request, ui, actions.lead, onDismiss = {
            close()
            crew.retry()
        })
        is EventOverlay.Report -> ReportFillSheet(shown.request, ui, actions.report, onDismiss = close)
        is EventOverlay.Contact -> ContactCard(shown.contact, shown.contact.id == ui.userId, actions.showToast, close)
        EventOverlay.EditBlocked -> AssignedVolunteerEditBlockedSheet(onDismiss = close)
        EventOverlay.Delete -> DeleteEventDialog(event, actions, onClose = close)
    }
}

@Composable
private fun EventNotes(event: EventListItem, ui: AppUiState, leads: Boolean) {
    event.freeze.tooltipHe?.let { NoteBox(it, tone = NoteTone.INFO, icon = YzIcons.Frozen) }
    if (leads && !event.releasedToResponders()) {
        NoteBox(RESPONDERS_HELD_FOR_POLICE_ID_NOTE, tone = NoteTone.WARN)
    }
    if (leads && isEventEditAgeLocked(event.createdAt, ui.roles)) NoteBox(EVENT_EDIT_LOCKED_TOOLTIP, icon = YzIcons.Lock)
    val mine = mineEventNote(event, ui.userId)?.takeIf { it.icon != YzIcons.Frozen }
    if (mine != null) NoteBox(mine.text, tone = mine.tone, icon = mine.icon)
}

/** Whether this viewer may change what is already written, right from the page. */
private fun LeadEvent.mayEdit(ui: AppUiState): Boolean =
    isMine && !isBlockedAsVolunteer && !event.isCancelled && !isEventEditAgeLocked(event.createdAt, ui.roles)

// ---------- the facts ----------

@Composable
private fun EventFacts(
    event: EventListItem,
    ui: AppUiState,
    loaded: UnitEventDetailRespondersWrap?,
    lead: LeadEvent,
    mayEdit: Boolean,
    onFill: (List<LeadGap>) -> Unit,
) {
    val callsign = resolvePatrolCallsign(event.patrolCallsignPrefix, event.patrolCallsignNumber, event.patrolCallsign)
    @Composable
    fun fact(label: String, field: LeadGapField, value: String?) {
        val gap = lead.fillable.firstOrNull { it.field == field }
        when {
            gap != null -> GapRow(label) { onFill(listOf(gap)) }
            mayEdit -> EditableRow(label, value.orEmpty()) { onFill(listOf(LeadGap(field))) }
            else -> LedgerRow(label, value.orEmpty())
        }
    }
    fact("מספר אירוע", LeadGapField.POLICE_EVENT_ID, event.policeEventId)
    fact("או״ק", LeadGapField.PATROL_CALLSIGN, formatPatrolCallsign(callsign.prefix, callsign.number))
    fact("שלוחה", LeadGapField.DISTRICT, event.district?.name)
    fact("סוג אירוע", LeadGapField.EVENT_TYPE, event.typeLabel)
    fact("כביש", LeadGapField.ROAD, event.road?.name)
    fact("מיקום", LeadGapField.LOCATION, event.location)
    LedgerRow("תאריך", formatDate(event.eventDate))
    fact("שעת התחלה", LeadGapField.START_TIME, formatTime(event.startedAt))
    fact("שעת סיום", LeadGapField.END_TIME, formatTime(event.endedAt))
    LedgerRow("נת״צ", if (event.busLane) "כן" else "לא")
    event.busLaneLocation?.takeIf { it.isNotBlank() }?.let { LedgerRow(BUS_LANE_LOCATION_LABEL, it) }
    KmFacts(event, ui, loaded)
    if (event.isShiftBorn && loaded != null) {
        shiftEventPlates(loaded).takeIf { it.isNotEmpty() }?.let { LedgerRow("מספרי כלי רכב", treatedPlatesLabel(it)) }
    }
}

/** A detail that is missing, with the button that asks only for it. */
@Composable
private fun GapRow(label: String, onFill: () -> Unit) = Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, style = TypeScale.meta, color = FieldTheme.textSecondary, modifier = Modifier.weight(1f))
    YzButton(
        "השלמה",
        onFill,
        Modifier.semantics { contentDescription = "השלמת $label" },
        look = ButtonLook.TONAL,
        icon = YzIcons.Plus,
        small = true,
    )
}

/** A detail that is in and can be changed: a tap opens only it. */
@Composable
private fun EditableRow(label: String, value: String, onEdit: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "עריכת $label", role = Role.Button, onClick = onEdit),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Box(Modifier.weight(1f)) { LedgerRow(label, value) }
    Icon(YzIcons.Edit, contentDescription = null, tint = FieldTheme.accent, modifier = Modifier.size(18.dp))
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
private fun CrewSection(
    event: EventListItem,
    ui: AppUiState,
    crew: EventCrew,
    lead: LeadEvent,
    mayEdit: Boolean,
    actions: EventDetailActions,
    onPerson: (String?) -> Unit,
    onFill: (List<LeadGap>) -> Unit,
    onEditVolunteer: (responderId: String) -> Unit,
) {
    val phones = remember(ui.contacts) { ui.contacts.associate { it.id to it.phone } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("מתנדבים", count = event.responders.size.takeIf { it > 0 })
        if (crew.failed) NoteBox(EVENT_RESPONDERS_LOAD_FAILED, tone = NoteTone.BAD, actionTitle = "ניסיון נוסף", onAction = crew.retry)
        val details = crew.loaded?.responders.orEmpty().associateBy { it.id }
        RecordGroup {
            if (event.responders.isEmpty()) EmptyLine("טרם שובצו מתנדבים לאירוע")
            event.responders.forEach { person ->
                val gap = lead.fillable.firstOrNull { it.field == LeadGapField.KM && it.responderId == person.responderId }
                ResponderRow(
                    person = person,
                    event = event,
                    ui = ui,
                    details = details[person.id],
                    phone = phones[person.responderId],
                    onPerson = { onPerson(person.responderId) },
                    onKm = gap?.let { { onFill(listOf(it)) } },
                    onEdit = { onEditVolunteer(person.responderId) }.takeIf { mayEdit },
                    onError = { actions.showToast(it, StampTone.PENDING) },
                )
            }
        }
        if (mayEdit) {
            YzButton(
                if (event.responders.isEmpty()) "שיבוץ מתנדבים" else "מתנדב נוסף",
                { onFill(emptyList()) },
                Modifier.padding(horizontal = 4.dp),
                look = ButtonLook.TONAL,
                icon = YzIcons.Assign,
                small = true,
            )
        }
    }
    RecordGroup {
        LeadRow(event.shiftLead, eventLeadFieldLabel(event.secondaryLeads.isNotEmpty()), phones[event.shiftLeadId], actions) {
            onPerson(event.shiftLeadId)
        }
        event.secondaryLeads.forEach { other ->
            LeadRow(other.profile, SECONDARY_LEAD_LABEL, phones[other.userId], actions) { onPerson(other.userId) }
        }
    }
}

private const val EVENT_RESPONDERS_LOAD_FAILED = "לא הצלחנו לטעון את המתנדבים."

@Composable
private fun LeadRow(person: PersonName?, role: String, phone: String?, actions: EventDetailActions, onPerson: () -> Unit) {
    val name = person?.fullName?.trim().orEmpty().ifEmpty { "—" }
    RecordRow(
        title = name,
        meta = listOfNotNull(role, person?.callsign?.takeIf { it.isNotBlank() }?.let { "או״ק $it" }).joinToString(" · "),
        onClick = onPerson,
        leading = { Avatar(name) },
        trailing = { CallButton(name, phone, onError = { actions.showToast(it, StampTone.PENDING) }) },
    )
}

/** One volunteer. For a lead the row opens their report; for anyone else, their contact card. */
@Composable
private fun ResponderRow(
    person: ResponderSummary,
    event: EventListItem,
    ui: AppUiState,
    details: UnitEventDetailResponderRow?,
    phone: String?,
    onPerson: () -> Unit,
    onKm: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    onError: (String) -> Unit,
) {
    var open by remember(person.id) { mutableStateOf(false) }
    val isViewer = person.responderId == ui.userId
    val name = person.profile?.fullName?.trim().orEmpty().ifEmpty { "מתנדב" }
    val km = person.totalKm?.takeIf { (responderCardShowsLeadKm(ui.canManageUnit) || isViewer) && !event.isShiftBorn }
    RecordRow(
        title = if (isViewer) "$name (הפרופיל שלי)" else name,
        meta = listOfNotNull(
            person.profile?.callsign?.trim()?.takeIf { it.isNotEmpty() }?.let { "או״ק $it" },
            km?.let { "${formatNumber(it)} ק״מ" },
        ).joinToString(" · "),
        onClick = if (details != null) ({ open = !open }) else onPerson,
        onClickLabel = when {
            details == null -> "פרטי קשר"
            open -> "הסתרת הדיווח"
            else -> "הצגת הדיווח"
        },
        topAligned = true,
        leading = { Avatar(name) },
        trailing = {
            when {
                onKm != null -> YzButton(
                    "ק״מ",
                    onKm,
                    Modifier.semantics { contentDescription = "השלמת ק״מ של $name" },
                    look = ButtonLook.TONAL,
                    icon = YzIcons.Plus,
                    small = true,
                )
                !isViewer -> CallButton(name, phone, onError)
            }
        },
        below = {
            // One report for the whole crew: no status of its own for each person.
            if (!event.isShiftBorn && !event.isCancelled) StatusLine(responderStatus(person, isViewer))
            if (onEdit != null) {
                YzButton(
                    "עריכת ק״מ ורכבים שטופלו",
                    onEdit,
                    Modifier.semantics { contentDescription = "עריכת ק״מ ורכבים שטופלו של $name" },
                    look = ButtonLook.TEXT,
                    icon = YzIcons.Edit,
                    small = true,
                )
            }
            if (open && details != null) {
                ResponderReport(details, event.isShiftBorn)
                if (!isViewer) YzButton("פרטי קשר", onPerson, look = ButtonLook.TEXT, icon = YzIcons.User)
            }
        },
    )
}

private fun responderStatus(person: ResponderSummary, isViewer: Boolean): WorkStatus = when (person.status) {
    ParticipationStatus.DONE -> WorkStatus("התיעוד הושלם", StatusTone.DONE, YzIcons.Check)
    else -> WorkStatus(if (isViewer) "ממתין לתיעוד שלך" else "ממתין למתנדב", icon = YzIcons.Clock)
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
            OdometerRows(row)
            row.route?.trim()?.takeIf { it.isNotEmpty() }?.let { LedgerRow("נתיב נסיעה", it) }
        }
        ReportText("פירוט הטיפול", row.treatmentDetail)
        ReportText("הערות לטיפול", row.treatmentNotes)
    }
}

/** This page speaks only kilometres, so readings in miles show as the distance between them. */
@Composable
private fun OdometerRows(row: UnitEventDetailResponderRow) {
    val unit = OdometerUnit.of(row.odometerUnit)
    if (unit == OdometerUnit.KM) {
        row.odometerStart?.let { LedgerRow("מד אוץ התחלה", formatNumber(it)) }
        row.odometerEnd?.let { LedgerRow("מד אוץ סיום", formatNumber(it)) }
        return
    }
    responderOdometerKm(row.odometerStart, row.odometerEnd, unit)?.let { LedgerRow("לפי מד האוץ", "${formatNumber(it)} ק״מ") }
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

/** One orange button: the next thing this viewer has to do here. Nothing when there is none. */
@Composable
private fun EventDock(
    event: EventListItem,
    ui: AppUiState,
    lead: LeadEvent,
    progress: ReportProgress?,
    onFillLead: (List<LeadGap>) -> Unit,
    onReport: (ReportFillRequest) -> Unit,
    actions: EventDetailActions,
) {
    val gaps = lead.fillable
    if (gaps.isNotEmpty()) {
        val title = if (gaps.size == 1) leadFillActionName(gaps) else "השלמת ${gaps.size} פרטים"
        ActionDock {
            if (event.canEditFinishedReport(ui.userId)) SavedReportLine(onEdit = { actions.fill(event.id) })
            PrimaryButton(title, { onFillLead(gaps) }, icon = YzIcons.Edit, large = true)
        }
        return
    }
    if (event.canEditFinishedReport(ui.userId)) {
        ActionDock { SavedReportLine(onEdit = { actions.fill(event.id) }) }
        return
    }
    val reportLabel = event.fillCtaLabel(ui.userId)?.takeIf { event.releasedToResponders() } ?: return
    val asked = progress?.asked.orEmpty()
    val isOwnDraft = !event.isShiftBorn && ui.userId?.let(event::ownParticipation) == ParticipationStatus.IN_PROGRESS
    ActionDock(summary = DRAFT_NOT_SENT_NOTE.takeIf { isOwnDraft }) {
        PrimaryButton(
            title = if (asked.isEmpty()) reportLabel else progress?.actionName ?: reportLabel,
            onClick = {
                if (asked.isEmpty()) actions.fill(event.id) else onReport(ReportFillRequest(event.id, event.isShiftBorn, asked))
            },
            icon = YzIcons.Edit,
            large = true,
        )
    }
}

private const val DRAFT_NOT_SENT_NOTE = "הטיוטה נשמרה. הדיווח עוד לא נשלח."

/** The person's own report is in. It says so first, and still lets them correct it. */
@Composable
private fun SavedReportLine(onEdit: () -> Unit) = Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    StatusLine(WorkStatus(REPORT_SAVED_AND_SENT, StatusTone.DONE, YzIcons.Check), Modifier.weight(1f))
    YzButton(EDIT_FINISHED_REPORT_LABEL, onEdit, look = ButtonLook.OUTLINE, icon = YzIcons.Edit, small = true)
}

/** Opens the first map app that takes one of [uris]. False when none does. */
internal fun openFirstMap(context: Context, uris: List<String>): Boolean = uris.any { uri ->
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.isSuccess
}

@Composable
private fun EventMenu(event: EventListItem, ui: AppUiState, actions: EventDetailActions, tint: Color, onAskDelete: () -> Unit) {
    val scope = rememberCoroutineScope()
    val onBoard = leadEventLists(ui.copy(unitEventsQuery = ""), LeadListFilter.OPEN, israelTodayDate(), Instant.now()).own.any { it.event.id == event.id }
    val canDelete = canDeleteUnassignedEvent(ui.canManageUnit, ui.canAdmin, ui.userId, event.shiftLeadId)
    OverflowMenu("פעולות לאירוע", tint = tint) { close ->
        if (onBoard) {
            val canLeave = canLeaveMyActive(event, ui.userId)
            MenuItem("הסרה מהאירועים הפעילים שלי", YzIcons.Minus, enabled = canLeave, note = MY_ACTIVE_REMOVE_LOCKED.takeIf { !canLeave }) {
                close()
                scope.launch { actions.removeFromMyActive(event.id) }
            }
        } else if (leadEvent(event, ui).waitsForLead) {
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

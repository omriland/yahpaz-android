package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ENDS_NEXT_DAY_HINT
import com.yahpz.domain.EVENT_STATION_LABEL
import com.yahpz.domain.EVENT_TYPE_DETAIL_LABEL
import com.yahpz.domain.EVENT_TYPE_DETAIL_MAX_LENGTH
import com.yahpz.domain.EventDraft
import com.yahpz.domain.KM_WAITS_FOR_MANAGER_HINT
import com.yahpz.domain.LOCATION_GOOGLE_UNAVAILABLE
import com.yahpz.domain.LeadGap
import com.yahpz.domain.LeadGapField
import com.yahpz.domain.LookupOption
import com.yahpz.domain.PATROL_CALLSIGN_NUMBER_LABEL
import com.yahpz.domain.PATROL_CALLSIGN_PREFIX_LABEL
import com.yahpz.domain.POLICE_EVENT_ID_DUPLICATE_ERROR
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.STATION_MAX_LENGTH
import com.yahpz.domain.StampTone
import com.yahpz.domain.applyDistrictRoadDefault
import com.yahpz.domain.districtNeedsStation
import com.yahpz.domain.fillableLeadGaps
import com.yahpz.domain.formatPatrolCallsign
import com.yahpz.domain.isEventEditAgeLocked
import com.yahpz.domain.isOtherEventTypeId
import com.yahpz.domain.isOvernightEnd
import com.yahpz.domain.israelNowTime
import com.yahpz.domain.israelToday
import com.yahpz.domain.kmWaitsForManager
import com.yahpz.domain.leadFillErrors
import com.yahpz.domain.leadFillSavedMessage
import com.yahpz.domain.leadGapSource
import com.yahpz.domain.leadGaps
import com.yahpz.domain.minutesBefore
import com.yahpz.domain.normalizeReturnDate
import com.yahpz.domain.offersEndNow
import com.yahpz.domain.patrolCallsignNumberForInput
import com.yahpz.domain.patrolCallsignPrefixForInput
import com.yahpz.domain.policeEventIdForInput
import com.yahpz.domain.roadIdAfterJunctionSelection
import com.yahpz.domain.stationAfterDistrictChange
import com.yahpz.domain.textIncludesQuery
import com.yahpz.domain.withLocationPin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Which event the drawer opens for, and the details it asks for. An empty [asked] opens assigning. */
data class LeadFillRequest(val eventId: String, val asked: List<LeadGap> = emptyList())

/** What the drawer does to the app. */
class LeadFillActions(
    val load: suspend (eventId: String) -> LeadEventDraft,
    /** Saves the difference between the two; the answer is the refusal to show, or null. */
    val save: suspend (eventId: String, stored: EventDraft, next: EventDraft) -> String?,
    val loadLists: suspend () -> Unit,
    /** People who marked themselves unavailable now. */
    val unavailableIds: suspend () -> Set<String>,
    val showToast: (text: String, tone: StampTone) -> Unit,
) {
    companion object {
        fun of(app: AppModel) = LeadFillActions(
            load = app::loadLeadEvent,
            save = app::saveLeadEvent,
            loadLists = app::reloadLookups,
            unavailableIds = app::unavailableVolunteerIds,
            showToast = app::showToast,
        )
    }
}

/** The drawer that asks only for what is missing. Assigning opens inside it, so nothing typed is lost on the way. */
@Composable
internal fun LeadFillSheet(request: LeadFillRequest, ui: AppUiState, actions: LeadFillActions, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val assignOnly = request.asked.all { it.field == LeadGapField.RESPONDERS }
    var opened by remember(request) { mutableStateOf<LeadEventDraft?>(null) }
    var draft by remember(request) { mutableStateOf<EventDraft?>(null) }
    var loadFailed by remember(request) { mutableStateOf(false) }
    var attempt by remember(request) { mutableStateOf(0) }
    var assigning by remember(request) { mutableStateOf(assignOnly) }
    var saving by remember(request) { mutableStateOf(false) }
    var errors by remember(request) { mutableStateOf(emptyMap<LeadGap, String>()) }
    var saveError by remember(request) { mutableStateOf<String?>(null) }

    LaunchedEffect(request, attempt) {
        loadFailed = false
        if (ui.lookups.isEmpty) actions.loadLists()
        try {
            actions.load(request.eventId).let {
                opened = it
                draft = it.draft
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            loadFailed = true
        }
    }

    fun nameOf(id: String): String? = ui.assignableProfiles.firstOrNull { it.id == id }?.fullName
        ?: request.asked.firstOrNull { it.responderId == id }?.personName
    fun gapsOf(value: EventDraft) =
        fillableLeadGaps(leadGaps(value.leadGapSource(::nameOf)), isEventEditAgeLocked(value.createdAt, ui.roles))

    fun save(message: (EventDraft) -> String?) {
        val stored = opened?.stored ?: return
        val next = draft ?: return
        if (saving) return
        scope.launch {
            saving = true
            saveError = actions.save(request.eventId, stored, next)
            saving = false
            if (saveError != null) return@launch
            message(next)?.let { actions.showToast(it, StampTone.DONE) }
            onDismiss()
        }
    }
    fun saveDetails() {
        val next = draft ?: return
        errors = leadFillErrors(request.asked, gapsOf(next))
        if (errors.isNotEmpty()) return
        save {
            leadFillSavedMessage(
                left = gapsOf(it),
                savedKmWaits = request.asked.any { gap -> gap.field == LeadGapField.KM && kmWaitsForManager(it.kmOf(gap)) },
                volunteersStillReporting = it.responders.any { row -> row.status != ParticipationStatus.DONE },
            )
        }
    }

    AdaptiveBottomSheet(onDismissRequest = { if (!saving) onDismiss() }) {
        val event = findEvent(ui, request.eventId)
        val about = listOfNotNull(
            event?.typeLabel?.ifEmpty { null } ?: "אירוע",
            event?.road?.name?.let(::roadInWords),
            event?.location?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        val value = draft
        when {
            loadFailed -> SheetBody("הפרטים לא נטענו", sub = about) {
                GhostButton("ניסיון נוסף", onClick = { attempt++ })
            }
            value == null || (ui.lookups.isEmpty && !ui.lookupsFailed) ->
                SheetBody(fillTitle(request.asked), sub = about) { LoadingBlock("טוען פרטים…") }
            assigning -> AssignPanel(
                about = about,
                draft = value,
                storedIds = opened?.stored?.responderIds.orEmpty().toSet(),
                ui = ui,
                loadUnavailable = actions.unavailableIds,
                busy = saving,
                error = saveError,
                onChange = { draft = it },
                onDone = {
                    if (assignOnly) save { assignedMessage(it, opened?.stored?.responderIds.orEmpty(), ::nameOf) } else assigning = false
                },
            )
            else -> FillBody(request.asked, about, saving, saveError.takeIf { it != POLICE_EVENT_ID_DUPLICATE_ERROR }, onSave = ::saveDetails) {
                val onlyKm = request.asked.singleOrNull()?.takeIf { it.field == LeadGapField.KM }
                if (onlyKm != null) {
                    KmPad(
                        value = value.kmOf(onlyKm),
                        error = errors[onlyKm],
                        onChange = {
                            draft = value.withKm(onlyKm, it)
                            errors = emptyMap()
                        },
                        onEnter = ::saveDetails,
                    )
                    return@FillBody
                }
                CompositionLocalProvider(LocalFieldLabelHidden provides (request.asked.size == 1)) {
                    request.asked.forEach { gap ->
                        FillField(
                            gap = gap,
                            draft = value,
                            ui = ui,
                            error = errors[gap]
                                ?: saveError.takeIf { gap.field == LeadGapField.POLICE_EVENT_ID && it == POLICE_EVENT_ID_DUPLICATE_ERROR },
                            onChange = {
                                draft = it
                                errors = errors - gap
                                saveError = null
                            },
                            onAssign = { assigning = true },
                            onMapsUnavailable = { actions.showToast(LOCATION_GOOGLE_UNAVAILABLE, StampTone.PENDING) },
                        )
                    }
                }
            }
        }
    }
}

private fun fillTitle(asked: List<LeadGap>): String = when {
    asked.all { it.field == LeadGapField.RESPONDERS } -> ASSIGN_TITLE
    asked.size == 1 -> asked.first().label
    else -> "השלמת פרטים"
}

/** "443" reads "כביש 443"; a road with a name keeps it. */
internal fun roadInWords(name: String): String = if (name.trim().all(Char::isDigit)) "כביש ${name.trim()}" else name

/** The title and the button stay in sight; only the fields between them scroll. */
@Composable
private fun ColumnScope.FillBody(
    asked: List<LeadGap>,
    about: String,
    saving: Boolean,
    saveError: String?,
    onSave: () -> Unit,
    fields: @Composable ColumnScope.() -> Unit,
) {
    SheetBody(fillTitle(asked), sub = about, scrolls = false) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = fields,
        )
        if (saveError != null) NoteBox(saveError, tone = NoteTone.BAD)
        PrimaryButton("שמירה", onClick = onSave, busy = saving)
    }
}

internal fun EventDraft.kmOf(gap: LeadGap): String = responders.firstOrNull { it.responderId == gap.responderId }?.totalKm.orEmpty()

internal fun EventDraft.withKm(gap: LeadGap, km: String): EventDraft =
    copy(responders = responders.map { if (it.responderId == gap.responderId) it.copy(totalKm = km) else it })

@Composable
private fun FillField(
    gap: LeadGap,
    draft: EventDraft,
    ui: AppUiState,
    error: String?,
    onChange: (EventDraft) -> Unit,
    onAssign: () -> Unit,
    onMapsUnavailable: () -> Unit,
) {
    val lists = ui.lookups
    when (gap.field) {
        LeadGapField.EVENT_TYPE -> {
            InlineLookup(gap.label, lists.eventTypes, draft.eventTypeId, error) { onChange(draft.copy(eventTypeId = it)) }
            if (isOtherEventTypeId(draft.eventTypeId, lists.eventTypes)) {
                AlwaysLabelled {
                    FormField(
                        label = EVENT_TYPE_DETAIL_LABEL,
                        value = draft.eventTypeDetail,
                        onValueChange = { onChange(draft.copy(eventTypeDetail = it.take(EVENT_TYPE_DETAIL_MAX_LENGTH))) },
                    )
                }
            }
        }
        LeadGapField.ROAD -> InlineLookup(gap.label, lists.roads, draft.roadId, error) { onChange(draft.copy(roadId = it)) }
        LeadGapField.DISTRICT -> {
            InlineLookup(gap.label, lists.districts, draft.districtId, error) { next ->
                onChange(
                    draft.copy(
                        districtId = next,
                        roadId = applyDistrictRoadDefault(draft.districtId, next, lists.districts, lists.roads, draft.roadId),
                        station = stationAfterDistrictChange(lists.districts, next, draft.station),
                    ),
                )
            }
            if (districtNeedsStation(lists.districts, draft.districtId)) {
                AlwaysLabelled {
                    FormField(EVENT_STATION_LABEL, draft.station, { onChange(draft.copy(station = it.take(STATION_MAX_LENGTH))) })
                }
            }
        }
        LeadGapField.POLICE_EVENT_ID -> FormField(
            label = gap.label,
            value = draft.policeEventId,
            onValueChange = { onChange(draft.copy(policeEventId = policeEventIdForInput(it))) },
            keyboardType = KeyboardType.Number,
            mono = true,
            ltr = true,
            error = error,
        )
        LeadGapField.PATROL_CALLSIGN -> AlwaysLabelled {
            FormFieldRow {
                FormField(
                    label = PATROL_CALLSIGN_PREFIX_LABEL,
                    value = draft.patrolCallsignPrefix,
                    onValueChange = { onChange(draft.withCallsign(prefix = patrolCallsignPrefixForInput(it))) },
                    modifier = Modifier.weight(1f),
                )
                FormField(
                    label = PATROL_CALLSIGN_NUMBER_LABEL,
                    value = draft.patrolCallsignNumber,
                    onValueChange = { onChange(draft.withCallsign(number = patrolCallsignNumberForInput(it))) },
                    keyboardType = KeyboardType.Number,
                    mono = true,
                    ltr = true,
                    error = error,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        LeadGapField.LOCATION -> LocationPlacesField(
            value = draft.locationPin,
            onChange = { onChange(draft.withLocationPin(it)) },
            onJunctionCommit = { junction ->
                onChange(draft.copy(roadId = roadIdAfterJunctionSelection(draft.roadId, junction.roads, lists.roads)))
            },
            roadName = lists.roads.firstOrNull { it.id == draft.roadId }?.name,
            error = error,
            mapsApiKey = BuildConfig.MAPS_API_KEY,
            onGoogleUnavailable = onMapsUnavailable,
            placeholder = "מחלף, צומת או כתובת",
        )
        LeadGapField.START_TIME -> TimeField(gap.label, draft.startTime, { onChange(draft.copy(startTime = it)) }, error = error, showNow = true)
        LeadGapField.END_TIME -> EndTimeField(gap.label, draft, error, onChange)
        LeadGapField.RESPONDERS -> CrewField(gap.label, draft, ui, onAssign)
        LeadGapField.KM -> {
            val km = draft.kmOf(gap)
            FormField(
                label = "קילומטרים, ${gap.personName ?: "מתנדב"}",
                value = km,
                onValueChange = { onChange(draft.withKm(gap, kmForInput(it))) },
                keyboardType = KeyboardType.Number,
                mono = true,
                suffix = "ק״מ",
                error = error,
                help = KM_WAITS_FOR_MANAGER_HINT.takeIf { kmWaitsForManager(km) },
            )
        }
    }
}

/** A second field inside a one-field drawer still needs its own name. */
@Composable
private fun AlwaysLabelled(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalFieldLabelHidden provides false, content = content)

private fun EventDraft.withCallsign(prefix: String = patrolCallsignPrefix, number: String = patrolCallsignNumber): EventDraft =
    copy(patrolCallsignPrefix = prefix, patrolCallsignNumber = number, patrolCallsign = formatPatrolCallsign(prefix, number))

/** Up to three digits, without zeros in front. */
internal fun kmForInput(raw: String): String = raw.filter(Char::isDigit).trimStart('0').take(3).ifEmpty { if ('0' in raw) "0" else "" }

@Composable
private fun EndTimeField(label: String, draft: EventDraft, error: String?, onChange: (EventDraft) -> Unit) {
    val now = remember { israelNowTime() }
    val today = remember { israelToday() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeField(
            label = label,
            value = draft.endTime,
            onValueChange = { onChange(draft.copy(endTime = it)) },
            error = error,
            help = ENDS_NEXT_DAY_HINT.takeIf { isOvernightEnd(draft.startTime, draft.endTime) },
        )
        if (offersEndNow(normalizeReturnDate(draft.eventDate).orEmpty(), draft.startTime, today, now)) {
            ChipFlow {
                listOf(0L to "עכשיו", 15L to "לפני 15 דק׳", 30L to "לפני 30 דק׳").forEach { (minutes, name) ->
                    val time = minutesBefore(now, minutes)
                    YzChip(name, draft.endTime == time, { onChange(draft.copy(endTime = time)) }, role = Role.RadioButton)
                }
            }
        }
    }
}

@Composable
private fun CrewField(label: String, draft: EventDraft, ui: AppUiState, onAssign: () -> Unit) {
    FieldFrame(label) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val names = draft.responderIds.mapNotNull { id -> ui.assignableProfiles.firstOrNull { it.id == id }?.fullName }
            if (names.isNotEmpty()) StatusLine(WorkStatus(names.joinToString(", "), StatusTone.DONE, YzIcons.Check))
            YzButton(if (names.isEmpty()) "בחירת מתנדב" else "שינוי השיבוץ", onAssign, look = ButtonLook.TONAL, icon = YzIcons.Assign)
        }
    }
}

@Composable
internal fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** A list this short is in sight whole; a longer one opens with a search over it. */
private const val INLINE_WHOLE = 12
private const val INLINE_MATCHES = 9

/** A closed list open inside the drawer, so choosing takes one tap. */
@Composable
internal fun InlineLookup(label: String, options: List<LookupOption>, selectedId: String, error: String?, onSelect: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val searched = options.size > INLINE_WHOLE
    val matches = if (query.isBlank()) options else options.filter { textIncludesQuery(it.name, query.trim()) }
    val shown = if (searched) {
        (options.filter { it.id == selectedId } + matches.filter { it.id != selectedId }.take(INLINE_MATCHES))
    } else {
        options
    }
    FieldFrame(label, error = error) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (searched) SearchField(query, { query = it }, "חיפוש $label")
            if (matches.isEmpty()) SheetEmpty("$label לא נמצא ברשימה")
            ChipFlow {
                shown.forEach { option ->
                    YzChip(
                        label = option.name,
                        selected = option.id == selectedId,
                        onClick = {
                            onSelect(if (option.id == selectedId) "" else option.id)
                            query = ""
                        },
                        role = Role.RadioButton,
                    )
                }
            }
        }
    }
}

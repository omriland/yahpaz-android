package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ASSIGNED_VOLUNTEER_EVENT_EDIT_ERROR
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.EVENT_ASSIGN_EMPTY
import com.yahpz.domain.EVENT_ASSIGN_REMOVE
import com.yahpz.domain.EVENT_ASSIGN_REMOVE_CANCEL
import com.yahpz.domain.EVENT_CANCELLED_LABEL
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EVENT_DELETE_CONFIRM
import com.yahpz.domain.EVENT_DELETE_CONFIRM_WITH_RESPONDERS
import com.yahpz.domain.EVENT_EDIT_LOAD_FAILED
import com.yahpz.domain.EVENT_EDIT_LOCKED_TOOLTIP
import com.yahpz.domain.EVENT_EDIT_TITLE
import com.yahpz.domain.EVENT_END_TIME_LABEL
import com.yahpz.domain.EVENT_FORM_RESPONDERS_SECTION
import com.yahpz.domain.EVENT_NEW_TITLE
import com.yahpz.domain.EVENT_SELF_ASSIGN_DISABLED_HINT
import com.yahpz.domain.EVENT_SELF_ASSIGN_ON_CREATE_ERROR
import com.yahpz.domain.EVENT_START_TIME_LABEL
import com.yahpz.domain.EVENT_STATION_LABEL
import com.yahpz.domain.EVENT_TYPE_DETAIL_LABEL
import com.yahpz.domain.BUS_LANE_LOCATION_LABEL
import com.yahpz.domain.BUS_LANE_LOCATION_MAX_LENGTH
import com.yahpz.domain.EVENT_TYPE_DETAIL_MAX_LENGTH
import com.yahpz.domain.busLaneAfterTyping
import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventDraftErrors
import com.yahpz.domain.EventFormFieldNoteId
import com.yahpz.domain.EventResponderDraft
import com.yahpz.domain.FOREIGN_EVENT_EDIT_BODY
import com.yahpz.domain.FOREIGN_EVENT_EDIT_CANCEL
import com.yahpz.domain.FOREIGN_EVENT_EDIT_CONFIRM
import com.yahpz.domain.LOCATION_GOOGLE_UNAVAILABLE
import com.yahpz.domain.LocationPinFields
import com.yahpz.domain.LookupOption
import com.yahpz.domain.NO_VEHICLE_KM_PLACEHOLDER
import com.yahpz.domain.PATROL_CALLSIGN_NUMBER_LABEL
import com.yahpz.domain.PATROL_CALLSIGN_PREFIX_LABEL
import com.yahpz.domain.PICKER_NEEDS_VEHICLE_NOTE
import com.yahpz.domain.PICKER_NO_VEHICLE_CANDIDATES
import com.yahpz.domain.POLICE_EVENT_ID_DUPLICATE_ERROR
import com.yahpz.domain.SHIFT_ASSIGN_OPEN
import com.yahpz.domain.STATION_MAX_LENGTH
import com.yahpz.domain.SecondaryLead
import com.yahpz.domain.StampTone
import com.yahpz.domain.UNIT_EVENT_ID_LABEL
import com.yahpz.domain.UNIT_EVENT_ISSUE_ERROR
import com.yahpz.domain.UNIT_EVENT_TIP
import com.yahpz.domain.UNIT_EVENT_TOGGLE_LABEL
import com.yahpz.domain.applyDistrictRoadDefault
import com.yahpz.domain.assignedResponderCaption
import com.yahpz.domain.blocksAssignedVolunteerEdit
import com.yahpz.domain.bumpTreatedVehicle
import com.yahpz.domain.canDeleteUnassignedEvent
import com.yahpz.domain.canManageSecondaryLeads
import com.yahpz.domain.canToggleEventCancelled
import com.yahpz.domain.createIncludesSelfAssign
import com.yahpz.domain.districtNeedsStation
import com.yahpz.domain.eventDraftSummary
import com.yahpz.domain.eventResponderHasFilledFields
import com.yahpz.domain.eventResponderRemoveConfirm
import com.yahpz.domain.forPersistCompare
import com.yahpz.domain.foreignEventEditLeadName
import com.yahpz.domain.foreignEventEditTitle
import com.yahpz.domain.formatPatrolCallsign
import com.yahpz.domain.hasDetailBeyondOpen
import com.yahpz.domain.isEventEditAgeLocked
import com.yahpz.domain.isForeignShiftLeadEvent
import com.yahpz.domain.isOtherEventTypeId
import com.yahpz.domain.isSelfAssignDisabledOnCreate
import com.yahpz.domain.isUnitEventId
import com.yahpz.domain.israelNowTime
import com.yahpz.domain.israelToday
import com.yahpz.domain.leadKmForSave
import com.yahpz.domain.patrolCallsignNumberForInput
import com.yahpz.domain.patrolCallsignPrefixForInput
import com.yahpz.domain.pickerCandidates
import com.yahpz.domain.pickerNeedsVehicleResponder
import com.yahpz.domain.policeEventIdForInput
import com.yahpz.domain.respondersForEventCancelToggle
import com.yahpz.domain.returnDateToInput
import com.yahpz.domain.roadIdAfterJunctionSelection
import com.yahpz.domain.showUnitEventToggle
import com.yahpz.domain.stationAfterDistrictChange
import com.yahpz.domain.toggleEventResponder
import com.yahpz.domain.treatedQuantity
import com.yahpz.domain.updateEventResponder
import com.yahpz.domain.withTyped
import com.yahpz.domain.readyToSend
import com.yahpz.domain.eventAutosaveDelayMs
import com.yahpz.domain.EVENT_AUTOSAVE_KEPT
import com.yahpz.domain.EVENT_DRAFT_SAVE_FAILED
import com.yahpz.domain.validateEventDraft
import com.yahpz.domain.validateEventDraftPartial
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val NEW_EVENT_TITLE = EVENT_NEW_TITLE

/** A new event goes from saving straight to assigning. */
internal const val NEW_EVENT_SAVE_LABEL = "שמירה ושיבוץ מתנדבים"

@Composable
fun EventFormScreen(
    app: AppModel,
    ui: AppUiState,
    onBack: () -> Unit,
    eventId: String? = null,
) {
    val editing = eventId != null
    val scope = rememberCoroutineScope()
    var eventDate by remember { mutableStateOf(returnDateToInput(israelToday())) }
    var policeEventId by remember { mutableStateOf("") }
    // אירוע יחידתי is offered on a form opened to create an event.
    val openedToCreate = remember { eventId == null }
    var issuingUnitId by remember { mutableStateOf(false) }
    var patrolCallsignPrefix by remember { mutableStateOf("") }
    var patrolCallsignNumber by remember { mutableStateOf("") }
    var startTime by remember { mutableStateOf(if (editing) "" else israelNowTime()) }
    var endTime by remember { mutableStateOf("") }
    var createdAt by remember { mutableStateOf("") }
    var eventTypeId by remember { mutableStateOf("") }
    var eventTypeDetail by remember { mutableStateOf("") }
    var roadId by remember { mutableStateOf("") }
    var districtId by remember { mutableStateOf("") }
    var locationPin by remember { mutableStateOf(LocationPinFields()) }
    var station by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var responders by remember { mutableStateOf(emptyList<EventResponderDraft>()) }
    var isCancelled by remember { mutableStateOf(false) }
    var busLane by remember { mutableStateOf(false) }
    var busLaneLocation by remember { mutableStateOf("") }
    var previousIsCancelled by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(!editing) }
    var loadFailed by remember { mutableStateOf(false) }
    var shiftLeadId by remember { mutableStateOf(if (editing) "" else ui.userId.orEmpty()) }
    var shiftLeadName by remember { mutableStateOf(if (editing) "" else ui.profile?.fullName.orEmpty()) }
    var shiftLeadCallsign by remember { mutableStateOf(if (editing) "" else ui.profile?.callsign.orEmpty()) }
    var secondaryLeads by remember { mutableStateOf(emptyList<SecondaryLead>()) }
    var shiftLeadUsers by remember { mutableStateOf(emptyList<AssignableProfile>()) }
    var persistedDraft by remember { mutableStateOf<EventDraft?>(null) }
    var foreignEditAcked by remember { mutableStateOf(false) }
    var assignedBlocked by remember { mutableStateOf(false) }
    var errors by remember { mutableStateOf(EventDraftErrors()) }
    var formError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember(eventId) { mutableStateOf(false) }
    var deleting by remember(eventId) { mutableStateOf(false) }
    /** Set once מחיקה goes through: nothing may save or stash the event again. */
    var discarded by remember { mutableStateOf(false) }
    var vehicleOwnerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var detailResponderId by remember { mutableStateOf<String?>(null) }
    var removeResponderId by remember { mutableStateOf<String?>(null) }
    /** While the removal can still be taken back nothing saves by itself: the server would delete what the volunteer wrote. */
    var removed by remember { mutableStateOf<RemovedResponder?>(null) }
    var createdEventId by remember { mutableStateOf<String?>(null) }
    var quietSaving by remember { mutableStateOf(false) }
    var quietPending by remember { mutableStateOf(false) }
    /** Saves in a row that did not get through. What was typed waits on the phone and is sent again. */
    var quietFailures by remember { mutableStateOf(0) }
    var pendingSave by remember { mutableStateOf<Boolean?>(null) }
    var opensAssigning by remember { mutableStateOf(false) }
    val formSession = remember { java.util.UUID.randomUUID().toString() }
    val leaveFlush = remember {
        object {
            var eventId: String? = null
            var draft: EventDraft? = null
            var previous: EventDraft? = null
            var skip: Boolean = true
        }
    }

    LaunchedEffect(ui.userId) {
        if (ui.lookups.isEmpty && !ui.lookupsLoading) app.reloadLookups()
        if (!editing && shiftLeadId.isEmpty()) {
            shiftLeadId = ui.userId.orEmpty()
            shiftLeadName = ui.profile?.fullName.orEmpty()
            shiftLeadCallsign = ui.profile?.callsign.orEmpty()
        }
        if (canManageSecondaryLeads(ui.roles)) {
            shiftLeadUsers = runCatching { YahpazAPI.fetchShiftLeadProfiles() }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(responders.map { it.responderId }.sorted().joinToString()) {
        val ids = responders.map { it.responderId }
        if (ids.isEmpty()) {
            vehicleOwnerIds = emptySet()
            return@LaunchedEffect
        }
        val owners = runCatching {
            YahpazAPI.fetchVehiclesForResponders(ids).map { it.userId }.toSet()
        }.getOrDefault(emptySet())
        vehicleOwnerIds = owners
        val updated = responders.map { row -> row.copy(hasVehicle = owners.contains(row.responderId)) }
        if (updated != responders) responders = updated
    }

    LaunchedEffect(responders.size) {
        confirmDelete = false
    }

    LaunchedEffect(Unit) {
        if (!editing && createdEventId == null) {
            val stashed = EventDraftStore.read()
            if (stashed != null && stashed.draft.hasDetailBeyondOpen()) {
                val d = stashed.draft
                eventDate = d.eventDate.ifBlank { eventDate }
                policeEventId = d.policeEventId
                patrolCallsignPrefix = d.patrolCallsignPrefix
                patrolCallsignNumber = d.patrolCallsignNumber
                startTime = d.startTime.ifBlank { startTime }
                endTime = d.endTime
                eventTypeId = d.eventTypeId
                eventTypeDetail = d.eventTypeDetail
                roadId = d.roadId
                districtId = d.districtId
                locationPin = d.locationPin
                station = d.station
                notes = d.notes
                responders = d.responders
                isCancelled = d.isCancelled
                busLane = d.busLane
                busLaneLocation = d.busLaneLocation
                secondaryLeads = d.secondaryLeads
            }
        }
    }

    LaunchedEffect(eventId) {
        if (eventId == null) return@LaunchedEffect
        loaded = false
        loadFailed = false
        assignedBlocked = false
        try {
            val detail = YahpazAPI.fetchEventFormDetail(eventId)
            val vehicles = YahpazAPI.fetchVehiclesForResponders(detail.responders.map { it.responderId })
            val ownerIds = vehicles.map { it.userId }.toSet()
            // The model offers the current time as a start. A start that was never set must read as missing.
            val hasStart = detail.startedAt != null || detail.responders.any { it.startedAt != null }
            fun EventDraft.withRealStart() = if (hasStart) this else copy(startTime = "")
            val stored = detail.toPersistedDraft(ownerIds).withRealStart()
            val shown = detail.toDraft(ownerIds).withRealStart()
            val kept = ui.userId?.let { EventDraftStore.keptEdit(it, eventId) }
            val draft = if (kept == null) shown else shown.withTyped(kept.base, kept.typed)
            eventDate = draft.eventDate
            policeEventId = draft.policeEventId
            patrolCallsignPrefix = draft.patrolCallsignPrefix
            patrolCallsignNumber = draft.patrolCallsignNumber
            startTime = draft.startTime
            endTime = draft.endTime
            createdAt = draft.createdAt
            eventTypeId = draft.eventTypeId
            eventTypeDetail = draft.eventTypeDetail
            roadId = draft.roadId
            districtId = draft.districtId
            locationPin = draft.locationPin
            station = draft.station
            notes = draft.notes
            responders = draft.responders
            isCancelled = draft.isCancelled
            busLane = draft.busLane
            busLaneLocation = draft.busLaneLocation
            previousIsCancelled = stored.isCancelled
            shiftLeadId = draft.shiftLeadId.ifEmpty { detail.shiftLeadId.orEmpty() }
            shiftLeadName = detail.shiftLead?.fullName.orEmpty()
            shiftLeadCallsign = detail.shiftLead?.callsign.orEmpty()
            secondaryLeads = draft.secondaryLeads
            persistedDraft = stored
            foreignEditAcked = false
            assignedBlocked = stored.blocksAssignedVolunteerEdit(ui.userId)
            loaded = true
        } catch (_: Exception) {
            loadFailed = true
            assignedBlocked = false
            loaded = true
        }
    }

    fun draft() = EventDraft(
        eventDate = eventDate,
        policeEventId = policeEventId,
        patrolCallsign = formatPatrolCallsign(patrolCallsignPrefix, patrolCallsignNumber),
        patrolCallsignPrefix = patrolCallsignPrefix,
        patrolCallsignNumber = patrolCallsignNumber,
        startTime = startTime,
        endTime = endTime,
        createdAt = createdAt,
        eventTypeId = eventTypeId,
        eventTypeDetail = eventTypeDetail,
        roadId = roadId,
        districtId = districtId,
        location = locationPin.location,
        locationPlaceId = locationPin.locationPlaceId,
        locationLat = locationPin.locationLat,
        locationLng = locationPin.locationLng,
        locationPinSource = locationPin.locationPinSource,
        locationPinnedAt = locationPin.locationPinnedAt,
        locationPinnedBy = locationPin.locationPinnedBy,
        station = station,
        notes = notes,
        responders = responders,
        isCancelled = isCancelled,
        busLane = busLane,
        busLaneLocation = busLaneLocation,
        shiftLeadId = shiftLeadId,
        secondaryLeads = secondaryLeads,
    )

    val foreignEditPending =
        editing &&
            loaded &&
            !loadFailed &&
            !assignedBlocked &&
            isForeignShiftLeadEvent(ui.userId, shiftLeadId) &&
            !foreignEditAcked

    fun persist(allowPartial: Boolean, quiet: Boolean = false) {
        if (deleting || discarded) return
        if (quiet && removed != null) return
        if (saving || quietSaving) {
            if (quiet) quietPending = true else pendingSave = allowPartial
            return
        }
        if (assignedBlocked) {
            if (!quiet) formError = ASSIGNED_VOLUNTEER_EVENT_EDIT_ERROR
            return
        }
        if (editing && isEventEditAgeLocked(createdAt, ui.roles)) {
            if (!quiet) formError = EVENT_EDIT_LOCKED_TOOLTIP
            return
        }
        if (isForeignShiftLeadEvent(ui.userId, shiftLeadId) && !foreignEditAcked) return
        // What saves by itself waits for the end of a half-typed hour; the button takes the form as it is.
        val base = persistedDraft ?: EventDraft(eventDate = "")
        val current = if (quiet) draft().readyToSend(base) else draft()
        if (quiet && current.forPersistCompare() == persistedDraft?.forPersistCompare()) return
        if (!editing && createIncludesSelfAssign(ui.userId.orEmpty(), current.responders)) {
            if (!quiet) formError = EVENT_SELF_ASSIGN_ON_CREATE_ERROR
            return
        }
        if (
            current.responders.any { row ->
                row.hasVehicle && row.totalKm.isNotBlank() &&
                    leadKmForSave(row.hasVehicle, row.totalKm) == null
            }
        ) {
            if (!quiet) formError = "קילומטרים חייבים להיות מספר."
            return
        }
        val next = if (allowPartial || quiet) {
            validateEventDraftPartial(current)
        } else {
            validateEventDraft(current, ui.lookups.districts)
        }
        if (!next.isEmpty) {
            if (!quiet) {
                errors = next
                formError = next.eventDate ?: next.formMessage
            }
            return
        }
        if (!quiet) {
            errors = next
            formError = null
        }
        scope.launch {
            if (quiet) quietSaving = true else saving = true
            val existingId = eventId ?: createdEventId
            val stored = persistedDraft
            if (existingId != null && quiet && stored != null) {
                val result = app.autosaveEvent(existingId, stored, current)
                if (result.saved != null) {
                    persistedDraft = result.saved
                    previousIsCancelled = result.saved.isCancelled
                }
                quietFailures = if (result.saved == null) quietFailures + 1 else 0
                formError = result.error?.takeIf { it != EVENT_DRAFT_SAVE_FAILED }
            } else if (existingId != null) {
                val error = app.updateUnitEvent(
                    eventId = existingId,
                    draft = current,
                    previousIsCancelled = previousIsCancelled,
                    allowPartial = allowPartial || quiet,
                    previousDraft = persistedDraft,
                    stayOnForm = (allowPartial && eventId == null) || quiet,
                    quiet = quiet,
                )
                if (!quiet) formError = error
                if (error == null) {
                    persistedDraft = current
                    quietFailures = 0
                }
                if (error == null && opensAssigning && !quiet) {
                    app.showNewEvent(existingId, assigns = current.responders.isEmpty())
                    return@launch
                }
            } else {
                val outcome = app.createUnitEvent(
                    current,
                    allowPartial = allowPartial || quiet,
                    stayOnForm = allowPartial || quiet,
                    quiet = quiet,
                    formSession = formSession,
                )
                if (!quiet || outcome.error == POLICE_EVENT_ID_DUPLICATE_ERROR) formError = outcome.error
                if (outcome.error == null && (allowPartial || quiet)) {
                    createdEventId = outcome.eventId
                    persistedDraft = current
                    EventDraftStore.clear()
                }
                val savedId = outcome.eventId
                if (outcome.error == null && savedId != null && opensAssigning && !quiet) {
                    app.showNewEvent(savedId, assigns = current.responders.isEmpty())
                    return@launch
                }
            }
            if (quiet) quietSaving = false else saving = false
            val explicit = pendingSave
            if (explicit != null) {
                pendingSave = null
                quietPending = false
                persist(allowPartial = explicit, quiet = false)
            } else if (quietPending) {
                quietPending = false
                persist(allowPartial = true, quiet = true)
            }
        }
    }

    val autosaveDraft = draft()
    leaveFlush.eventId = eventId ?: createdEventId
    leaveFlush.draft = autosaveDraft
    leaveFlush.previous = persistedDraft
    leaveFlush.skip = discarded ||
        assignedBlocked ||
        foreignEditPending ||
        (editing && !loaded) ||
        (editing && isEventEditAgeLocked(createdAt, ui.roles))

    DisposableEffect(formSession) {
        onDispose {
            val snapshot = leaveFlush.draft ?: return@onDispose
            if (discarded) return@onDispose
            if (!editing && leaveFlush.eventId == null && snapshot.hasDetailBeyondOpen()) {
                EventDraftStore.stash(snapshot)
            }
            if (leaveFlush.skip) return@onDispose
            app.flushEventForm(
                formSession = formSession,
                eventId = leaveFlush.eventId,
                draft = snapshot,
                previousDraft = leaveFlush.previous,
            )
        }
    }

    val savedEventId = eventId ?: createdEventId
    DisposableEffect(savedEventId) {
        savedEventId?.let { app.eventEditOpen(it, true) }
        onDispose { savedEventId?.let { app.eventEditOpen(it, false) } }
    }

    LaunchedEffect(autosaveDraft, loaded, foreignEditAcked, assignedBlocked, removed, quietFailures, persistedDraft) {
        if (editing && !loaded) return@LaunchedEffect
        if (assignedBlocked || foreignEditPending) return@LaunchedEffect
        if (editing && isEventEditAgeLocked(createdAt, ui.roles)) return@LaunchedEffect
        if (eventId == null && createdEventId == null) {
            if (autosaveDraft.hasDetailBeyondOpen()) {
                EventDraftStore.stash(autosaveDraft)
            } else {
                return@LaunchedEffect
            }
        }
        val stored = persistedDraft
        if (savedEventId != null && stored != null && !discarded) app.keepEventEdit(savedEventId, stored, autosaveDraft)
        if (removed != null) return@LaunchedEffect
        if (stored != null && stored.forPersistCompare() == autosaveDraft.forPersistCompare()) {
            return@LaunchedEffect
        }
        delay(eventAutosaveDelayMs(quietFailures))
        persist(allowPartial = true, quiet = true)
    }

    fun removeFromCrew(id: String) {
        removed = responders.removalOf(id)
        responders = responders.filterNot { it.responderId == id }
        if (detailResponderId == id) detailResponderId = null
    }

    val mayDeleteEvent = !editing ||
        canDeleteUnassignedEvent(ui.canManageUnit, ui.canAdmin, ui.userId, shiftLeadId)

    /** Deletes the saved event, or for a new event that never reached the server just drops it. */
    fun deleteEvent() {
        if (deleting) return
        scope.launch {
            deleting = true
            // A save already running may still be creating the event: let it land first.
            while (saving || quietSaving) delay(50)
            val id = eventId ?: createdEventId
            val error = id?.let { app.deleteUnitEvent(it) }
            deleting = false
            if (error != null) {
                formError = error
                confirmDelete = false
                return@launch
            }
            discarded = true
            EventDraftStore.clear()
            if (id != null) ui.userId?.let { EventDraftStore.clearEdit(it, id) }
            onBack()
        }
    }

    val detailResponder = detailResponderId?.let { id -> responders.firstOrNull { it.responderId == id } }
    val detailProfile = detailResponderId?.let { id -> ui.assignableProfiles.firstOrNull { it.id == id } }
    val removeResponder = removeResponderId?.let { id -> responders.firstOrNull { it.responderId == id } }
    val removeProfile = removeResponderId?.let { id -> ui.assignableProfiles.firstOrNull { it.id == id } }

    val savedOnServer = eventId != null || createdEventId != null
    val saveState = when {
        saving || quietSaving -> "שומר…"
        formError == POLICE_EVENT_ID_DUPLICATE_ERROR && savedOnServer -> "הכול נשמר חוץ ממספר האירוע"
        savedOnServer && quietFailures > 0 -> EVENT_AUTOSAVE_KEPT
        savedOnServer && persistedDraft?.let { autosaveDraft.readyToSend(it).forPersistCompare() != it.forPersistCompare() } != false -> "שומר…"
        savedOnServer -> "השינויים נשמרים אוטומטית"
        else -> "הטיוטה נשמרת אוטומטית במכשיר"
    }
    val formOpen = !loadFailed &&
        (!editing || loaded) &&
        !assignedBlocked &&
        !(editing && isEventEditAgeLocked(createdAt, ui.roles)) &&
        !foreignEditPending &&
        !ui.lookups.isEmpty
    val missing = listOfNotNull(
        "כביש".takeIf { roadId.isBlank() },
        "מספר אירוע".takeIf { policeEventId.isBlank() },
        "או״ק".takeIf { patrolCallsignNumber.isBlank() },
    )
    var showMore by remember(eventId) { mutableStateOf(editing) }
    // A mistake in a closed part must not hide there.
    LaunchedEffect(errors) { if (errors.eventDate != null) showMore = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldTheme.page)
            .imePadding(),
    ) {
        ScreenBar(
            title = if (editing) EVENT_EDIT_TITLE else EVENT_NEW_TITLE,
            sub = saveState.takeIf { formOpen },
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when {
                loadFailed -> EmptyState(
                    title = EVENT_EDIT_LOAD_FAILED,
                    actionTitle = "חזרה",
                    onAction = onBack,
                )
                editing && !loaded -> LoadingBlock("טוען אירוע…")
                assignedBlocked -> EmptyState(
                    title = ASSIGNED_VOLUNTEER_EVENT_EDIT_ERROR,
                    actionTitle = "חזרה",
                    onAction = onBack,
                )
                editing && isEventEditAgeLocked(createdAt, ui.roles) -> Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    EmptyState(
                        title = EVENT_EDIT_LOCKED_TOOLTIP,
                        actionTitle = "חזרה",
                        onAction = onBack,
                    )
                    if (mayDeleteEvent) {
                        YzButton("מחיקת האירוע", onClick = { confirmDelete = true }, look = ButtonLook.DANGER_TEXT, icon = YzIcons.Trash)
                    }
                }
                foreignEditPending -> { /* confirm sheet below */ }
                ui.lookupsFailed && ui.lookups.isEmpty -> EmptyState(
                    title = "טעינת הרשימות נכשלה. בדקו את החיבור ונסו שוב.",
                    actionTitle = "ניסיון נוסף",
                    onAction = { scope.launch { app.reloadLookups() } },
                )
                ui.lookups.isEmpty -> LoadingBlock("טוען רשימות…")
                else -> {
                    if (isCancelled) NoteBox("האירוע מסומן כמבוטל.", tone = NoteTone.WARN)
                    if (!savedOnServer) {
                        Text(OPEN_WITH_WHAT_YOU_HAVE, style = TypeScale.meta, color = FieldTheme.textSecondary)
                    }
                    FormFieldRow {
                        val unitEvent = isUnitEventId(policeEventId)
                        FormField(
                            label = if (unitEvent) UNIT_EVENT_ID_LABEL else "מספר אירוע",
                            value = policeEventId,
                            onValueChange = {
                                if (unitEvent) return@FormField
                                policeEventId = policeEventIdForInput(it)
                                if (formError == POLICE_EVENT_ID_DUPLICATE_ERROR) formError = null
                            },
                            keyboardType = KeyboardType.Number,
                            mono = true,
                            ltr = true,
                            enabled = !unitEvent,
                            error = if (formError == POLICE_EVENT_ID_DUPLICATE_ERROR) formError else null,
                            needed = policeEventId.isBlank(),
                            modifier = Modifier.weight(1.2f),
                        )
                        FormField(
                            label = PATROL_CALLSIGN_PREFIX_LABEL,
                            value = patrolCallsignPrefix,
                            onValueChange = { patrolCallsignPrefix = patrolCallsignPrefixForInput(it) },
                            modifier = Modifier.weight(1f),
                        )
                        FormField(
                            label = PATROL_CALLSIGN_NUMBER_LABEL,
                            value = patrolCallsignNumber,
                            onValueChange = { patrolCallsignNumber = patrolCallsignNumberForInput(it) },
                            keyboardType = KeyboardType.Number,
                            mono = true,
                            ltr = true,
                            error = errors.patrolCallsignNumber,
                            needed = patrolCallsignNumber.isBlank(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    FieldNote(field = EventFormFieldNoteId.PATROL_CALLSIGN)
                    if (showUnitEventToggle(ui.canManageUnit, openedToCreate, policeEventId)) {
                        UnitEventToggle(
                            checked = isUnitEventId(policeEventId),
                            busy = issuingUnitId,
                            onCheckedChange = { on ->
                                if (formError == POLICE_EVENT_ID_DUPLICATE_ERROR) formError = null
                                if (!on) {
                                    // Back to a police number; the unit ID stays retired.
                                    policeEventId = ""
                                    persist(allowPartial = true, quiet = true)
                                } else {
                                    scope.launch {
                                        issuingUnitId = true
                                        val code = YahpazAPI.issueUnitEventId()
                                        issuingUnitId = false
                                        if (code == null) {
                                            app.showToast(UNIT_EVENT_ISSUE_ERROR, StampTone.ALERT)
                                        } else {
                                            policeEventId = code
                                            persist(allowPartial = true, quiet = true)
                                        }
                                    }
                                }
                            },
                        )
                    }
                    LookupPickerField(
                        label = "שלוחה",
                        options = ui.lookups.districts,
                        selectedId = districtId,
                        onSelect = { next ->
                            roadId = applyDistrictRoadDefault(
                                previousDistrictId = districtId,
                                nextDistrictId = next,
                                districts = ui.lookups.districts,
                                roads = ui.lookups.roads,
                                currentRoadId = roadId,
                            )
                            station = stationAfterDistrictChange(ui.lookups.districts, next, station)
                            districtId = next
                        },
                        placeholder = "בחירת שלוחה",
                        searchPlaceholder = "חיפוש שלוחה",
                        allowClear = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (districtNeedsStation(ui.lookups.districts, districtId)) {
                        FormField(
                            label = EVENT_STATION_LABEL,
                            value = station,
                            onValueChange = { station = it.take(STATION_MAX_LENGTH) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    LookupPickerField(
                        label = "סוג אירוע",
                        options = ui.lookups.eventTypes,
                        selectedId = eventTypeId,
                        onSelect = { eventTypeId = it },
                        placeholder = "בחירת סוג",
                        searchPlaceholder = "חיפוש סוג אירוע",
                        error = errors.eventType,
                        needed = eventTypeId.isEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isOtherEventTypeId(eventTypeId, ui.lookups.eventTypes)) {
                        FormField(
                            label = EVENT_TYPE_DETAIL_LABEL,
                            value = eventTypeDetail,
                            onValueChange = { eventTypeDetail = it.take(EVENT_TYPE_DETAIL_MAX_LENGTH) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LocationPlacesField(
                            value = locationPin,
                            onChange = { locationPin = it },
                            onJunctionCommit = { junction ->
                                roadId = roadIdAfterJunctionSelection(
                                    currentRoadId = roadId,
                                    junctionRoads = junction.roads,
                                    lookups = ui.lookups.roads,
                                )
                            },
                            roadName = ui.lookups.roads.firstOrNull { it.id == roadId }?.name,
                            error = errors.location,
                            mapsApiKey = BuildConfig.MAPS_API_KEY,
                            onGoogleUnavailable = {
                                app.showToast(LOCATION_GOOGLE_UNAVAILABLE, StampTone.PENDING)
                            },
                            placeholder = "",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FieldNote(field = EventFormFieldNoteId.LOCATION)
                    }
                    LookupPickerField(
                        label = "כביש",
                        options = ui.lookups.roads,
                        selectedId = roadId,
                        onSelect = { roadId = it },
                        placeholder = "בחירת כביש",
                        searchPlaceholder = "חיפוש כביש",
                        error = errors.road,
                        needed = roadId.isBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FormFieldRow {
                            TimeField(
                                label = EVENT_START_TIME_LABEL,
                                value = startTime,
                                onValueChange = { startTime = it },
                                imeAction = ImeAction.Next,
                                showNow = true,
                                modifier = Modifier.weight(1f),
                            )
                            TimeField(
                                label = EVENT_END_TIME_LABEL,
                                value = endTime,
                                onValueChange = { endTime = it },
                                showNow = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FieldNote(field = EventFormFieldNoteId.EVENT_TIMES)
                    }
                    val pickerNeedsVehicle = pickerNeedsVehicleResponder(responders, ui.assignableProfiles)
                    CrewAssignmentSection(
                        assignOpenLabel = SHIFT_ASSIGN_OPEN,
                        assignCloseLabel = "סיום",
                        profiles = ui.assignableProfiles,
                        selectedIds = responders.map { it.responderId },
                        onAdd = { id ->
                            if (!isSelfAssignDisabledOnCreate(!editing, ui.userId, id)) {
                                responders = toggleEventResponder(
                                    responders,
                                    id,
                                    hasVehicle = vehicleOwnerIds.contains(id),
                                )
                                detailResponderId = id
                            }
                        },
                        disabledIds = if (!editing) setOfNotNull(ui.userId) else emptySet(),
                        disabledHint = EVENT_SELF_ASSIGN_DISABLED_HINT,
                        onRemove = { id ->
                            val row = responders.firstOrNull { it.responderId == id }
                            if (row != null && eventResponderHasFilledFields(row)) {
                                removeResponderId = id
                            } else {
                                removeFromCrew(id)
                            }
                        },
                        undo = removed?.let { gone ->
                            UndoOffer(
                                id = gone.row.responderId,
                                name = ui.assignableProfiles.firstOrNull { it.id == gone.row.responderId }?.fullName ?: "המתנדב",
                                onUndo = {
                                    responders = responders.withRestored(gone)
                                    removed = null
                                },
                                onEnd = { removed = null },
                            )
                        },
                        onResponderClick = { detailResponderId = it },
                        rowCaptions = responders.associate { row ->
                            row.responderId to assignedResponderCaption(
                                totalKm = row.totalKm,
                                hasVehicle = row.hasVehicle,
                                treatedCount = row.treated.sumOf { it.quantity },
                            )
                        },
                        title = EVENT_FORM_RESPONDERS_SECTION,
                        caption = eventDraftSummary(responders.size),
                        emptyHint = EVENT_ASSIGN_EMPTY,
                        emptyRoster = "אין משתמשים פעילים להקצאה.",
                        emptyQuery = "לא נמצאו מתנדבים להקצאה",
                        candidates = pickerCandidates(responders, ui.assignableProfiles),
                        pickerNote = PICKER_NEEDS_VEHICLE_NOTE.takeIf { pickerNeedsVehicle },
                        emptyCandidates = PICKER_NO_VEHICLE_CANDIDATES.takeIf { pickerNeedsVehicle },
                    )
                    if (showMore) {
                        SectionHead(MORE_DETAILS)
                        ReturnDateField(
                            label = "תאריך",
                            value = eventDate,
                            onValueChange = { eventDate = it },
                            showCalendar = true,
                            error = errors.eventDate,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        EventShiftLeadsFields(
                            roles = ui.roles,
                            viewerId = ui.userId,
                            eventExists = editing,
                            shiftLeadId = shiftLeadId,
                            shiftLeadName = shiftLeadName,
                            shiftLeadCallsign = shiftLeadCallsign,
                            secondaryLeads = secondaryLeads,
                            shiftLeadUsers = shiftLeadUsers,
                            onChange = { mainId, mainName, mainCallsign, secondaries ->
                                shiftLeadId = mainId
                                shiftLeadName = mainName
                                shiftLeadCallsign = mainCallsign
                                secondaryLeads = secondaries
                            },
                        )
                        FormArea(
                            label = "הערות",
                            value = notes,
                            onValueChange = { notes = it },
                            minHeight = 96,
                            optional = true,
                        )
                        FormCheckbox(
                            label = EVENT_CANCELLED_LABEL,
                            checked = isCancelled,
                            enabled = !isCancelled || ui.canManageUnit,
                            onCheckedChange = { next ->
                                formError = canToggleEventCancelled(next, ui.canManageUnit)
                                if (formError == null) {
                                    isCancelled = next
                                    responders = respondersForEventCancelToggle(
                                        isCreate = !editing,
                                        nextCancelled = next,
                                        responders = responders,
                                    )
                                }
                            },
                        )
                    } else {
                        RecordGroup {
                            RecordRow(
                                title = MORE_DETAILS,
                                meta = listOfNotNull(
                                    eventDate.takeIf { it.isNotBlank() },
                                    shiftLeadName.takeIf { it.isNotBlank() }?.let { "אחמ״ש $it" },
                                    "הערות",
                                ).joinToString(" · "),
                                onClick = { showMore = true },
                                trailing = { Icon(YzIcons.Down, contentDescription = null, tint = FieldTheme.textSecondary) },
                            )
                        }
                    }
                    if (mayDeleteEvent && (savedOnServer || autosaveDraft.hasDetailBeyondOpen())) {
                        YzButton(
                            "מחיקת האירוע",
                            onClick = { confirmDelete = true },
                            look = ButtonLook.DANGER_TEXT,
                            icon = YzIcons.Trash,
                            enabled = !deleting,
                        )
                    }
                }
            }
        }
        if (formOpen) {
            ActionDock(
                summary = missing.takeIf { it.isNotEmpty() && formError == null }
                    ?.let { "חסרים ${it.joinToString(", ")}. עד שיושלמו, האירוע לא יוצג למתנדבים." },
            ) {
                formError?.let { NoteBox(it, tone = NoteTone.BAD) }
                PrimaryButton(
                    title = if (editing) "שמירת האירוע" else NEW_EVENT_SAVE_LABEL,
                    busy = saving,
                    enabled = !deleting,
                    large = true,
                    onClick = {
                        // A new event may open with what is known. The rest is completed later.
                        opensAssigning = !editing
                        removed = null
                        persist(allowPartial = !editing)
                    },
                )
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "מחיקת אירוע",
            text = if (responders.isNotEmpty()) EVENT_DELETE_CONFIRM_WITH_RESPONDERS else EVENT_DELETE_CONFIRM,
            confirmTitle = EVENT_DELETE_ACTION,
            onConfirm = { deleteEvent() },
            onDismiss = { if (!deleting) confirmDelete = false },
            danger = true,
            busy = deleting,
        )
    }

    if (foreignEditPending) {
        ConfirmDialog(
            title = foreignEventEditTitle(foreignEventEditLeadName(shiftLeadName, shiftLeadCallsign)),
            text = FOREIGN_EVENT_EDIT_BODY,
            confirmTitle = FOREIGN_EVENT_EDIT_CONFIRM,
            onConfirm = { foreignEditAcked = true },
            dismissTitle = FOREIGN_EVENT_EDIT_CANCEL,
            onDismiss = onBack,
        )
    }

    if (removeResponder != null) {
        ConfirmDialog(
            title = EVENT_ASSIGN_REMOVE,
            text = eventResponderRemoveConfirm(removeProfile?.fullName.orEmpty()),
            confirmTitle = "הסרה",
            onConfirm = {
                removeFromCrew(removeResponder.responderId)
                removeResponderId = null
            },
            dismissTitle = EVENT_ASSIGN_REMOVE_CANCEL,
            onDismiss = { removeResponderId = null },
            danger = true,
        )
    }

    if (detailResponder != null && detailProfile != null) {
        AdaptiveBottomSheet(onDismissRequest = { detailResponderId = null }) {
            EventResponderDetailSheet(
                profile = detailProfile,
                responder = detailResponder,
                vehicleKinds = ui.lookups.vehicleKinds,
                busLane = busLane,
                busLaneLocation = busLaneLocation,
                onBusLaneChange = { marked, location ->
                    busLane = marked
                    busLaneLocation = location
                },
                onDismiss = { detailResponderId = null },
                onChange = { updated ->
                    responders = updateEventResponder(responders, updated.responderId) { updated }
                },
            )
        }
    }
}

@Composable
private fun EventResponderDetailSheet(
    profile: AssignableProfile,
    responder: EventResponderDraft,
    vehicleKinds: List<LookupOption>,
    busLane: Boolean,
    busLaneLocation: String,
    onBusLaneChange: (isMarked: Boolean, location: String) -> Unit,
    onDismiss: () -> Unit,
    onChange: (EventResponderDraft) -> Unit,
) {
    SheetBody(profile.fullName, sub = callsignInWords(profile.callsign)) {
        VolunteerFields(responder, vehicleKinds, busLane, busLaneLocation, onBusLaneChange, onChange)
        PrimaryButton(title = "סיום", onClick = onDismiss)
    }
}

/** What a lead fills in about one volunteer: kilometres, means, and the vehicles they treated. */
@Composable
internal fun VolunteerFields(
    responder: EventResponderDraft,
    vehicleKinds: List<LookupOption>,
    busLane: Boolean,
    busLaneLocation: String,
    onBusLaneChange: (isMarked: Boolean, location: String) -> Unit,
    onChange: (EventResponderDraft) -> Unit,
) {
    FormField(
        label = "קילומטרים",
        value = if (responder.hasVehicle) responder.totalKm else "",
        onValueChange = { onChange(responder.copy(totalKm = it)) },
        keyboardType = KeyboardType.Decimal,
        mono = true,
        enabled = responder.hasVehicle,
        placeholder = if (responder.hasVehicle) null else NO_VEHICLE_KM_PLACEHOLDER,
        suffix = "ק״מ".takeIf { responder.hasVehicle },
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("רכבים שטופלו")
        if (vehicleKinds.isEmpty()) {
            FieldNote(note = "אין סוגי רכב ברשימה הסגורה.")
        } else {
            RecordGroup {
                vehicleKinds.forEach { kind ->
                    TreatedVehicleStepper(
                        label = kind.name,
                        value = treatedQuantity(responder, kind.id),
                        onDelta = { delta ->
                            onChange(bumpTreatedVehicle(listOf(responder), responder.responderId, kind.id, delta).first())
                        },
                    )
                }
            }
        }
    }
    Column {
        FormCheckbox(
            label = "אמצעים",
            checked = responder.emergencyMeans,
            onCheckedChange = { onChange(responder.copy(emergencyMeans = it)) },
        )
        FormCheckbox(label = "נת״צ", checked = busLane, onCheckedChange = { onBusLaneChange(it, busLaneLocation) })
        FormField(
            label = BUS_LANE_LOCATION_LABEL,
            value = busLaneLocation,
            onValueChange = { typed ->
                val location = typed.take(BUS_LANE_LOCATION_MAX_LENGTH)
                onBusLaneChange(busLaneAfterTyping(busLane, location), location)
            },
        )
    }
}

/** How many of one kind of vehicle: a row with minus, the number, and plus. */
@Composable
internal fun TreatedVehicleStepper(label: String, value: Int, onDelta: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TypeScale.rowTitle, color = FieldTheme.textPrimary, modifier = Modifier.weight(1f))
        YzIconButton(YzIcons.Minus, "פחות: $label", onClick = { onDelta(-1) }, tint = FieldTheme.accent, enabled = value > 0)
        Text(
            value.toString(),
            style = TypeScale.numeric,
            color = if (value > 0) FieldTheme.textPrimary else FieldTheme.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(32.dp),
        )
        YzIconButton(YzIcons.Plus, "עוד: $label", onClick = { onDelta(1) }, tint = FieldTheme.accent)
    }
}

/** אירוע יחידתי: an event with no police number, which gets the unit's own ID. */
@Composable
private fun UnitEventToggle(checked: Boolean, busy: Boolean, onCheckedChange: (Boolean) -> Unit) = FormCheckbox(
    label = UNIT_EVENT_TOGGLE_LABEL,
    checked = checked,
    enabled = !busy,
    onCheckedChange = onCheckedChange,
    note = UNIT_EVENT_TIP,
)

private const val MORE_DETAILS = "עוד פרטים"
private const val OPEN_WITH_WHAT_YOU_HAVE =
    "אפשר לפתוח אירוע עם מה שיש. הוא יוצג למתנדבים כשיהיו בו כביש, מספר אירוע ואו״ק."

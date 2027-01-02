package com.yahpz.responder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yahpz.domain.ActivePref
import com.yahpz.domain.AppRole
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.AvailabilityStatus
import com.yahpz.domain.BROADCAST_LOAD_FAILED
import com.yahpz.domain.BroadcastCandidate
import com.yahpz.domain.BroadcastDraft
import com.yahpz.domain.BroadcastLogEntry
import com.yahpz.domain.CrewMember
import com.yahpz.domain.CurrentShift
import com.yahpz.domain.EVENT_DELETED
import com.yahpz.domain.EVENT_DRAFT_PARTIAL_SAVED
import com.yahpz.domain.EVENT_DRAFT_SAVED
import com.yahpz.domain.EVENT_DRAFT_SAVE_FAILED
import com.yahpz.domain.POLICE_EVENT_ID_DUPLICATE_ERROR
import com.yahpz.domain.EVENT_AUTOSAVE_KEPT
import com.yahpz.domain.readyToSend
import com.yahpz.domain.withTyped
import com.yahpz.domain.EventDraft
import com.yahpz.domain.EventWriteOutcome
import com.yahpz.domain.FEEDBACK_SENT
import com.yahpz.domain.FillMode
import com.yahpz.domain.FillWriteLedger
import com.yahpz.domain.IMPERSONATION_STARTED
import com.yahpz.domain.IMPERSONATION_STOPPED
import com.yahpz.domain.InviteDraft
import com.yahpz.domain.KM_DISCREPANCY_APPLIED
import com.yahpz.domain.MY_ACTIVE_EVENT_DISMISSED
import com.yahpz.domain.MY_ACTIVE_REMOVE_LOCKED
import com.yahpz.domain.MediaPlateOwner
import com.yahpz.domain.NavSnapshot
import com.yahpz.domain.OdometerUnit
import com.yahpz.domain.PendingMediaLink
import com.yahpz.domain.ProfileVehicle
import com.yahpz.domain.REPORT_FAILED_TITLE
import com.yahpz.domain.ROLE_PREVIEW_STARTED
import com.yahpz.domain.ROLE_PREVIEW_STOPPED
import com.yahpz.domain.ReportKindId
import com.yahpz.domain.ReportRow
import com.yahpz.domain.ResponderFillDraft
import com.yahpz.domain.SHIFT_DRAFT_SAVED
import com.yahpz.domain.SIGN_IN_FAILED_TEXT
import com.yahpz.domain.SessionRestoreOutcome
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftDraft
import com.yahpz.domain.SigningDocument
import com.yahpz.domain.SigningState
import com.yahpz.domain.StampTone
import com.yahpz.domain.USER_DELETED
import com.yahpz.domain.USER_SAVED
import com.yahpz.domain.androidSessionRpcParams
import com.yahpz.domain.broadcastResultCopy
import com.yahpz.domain.buildShiftWindow
import com.yahpz.domain.canRemoveFromMyActive
import com.yahpz.domain.canToggleEventCancelled
import com.yahpz.domain.defaultReportRange
import com.yahpz.domain.effectiveRoles
import com.yahpz.domain.eventCancelToast
import com.yahpz.domain.findCrewOverlapMessage
import com.yahpz.domain.forPersistCompare
import com.yahpz.domain.hasDetailBeyondOpen
import com.yahpz.domain.isAdmin
import com.yahpz.domain.isEventEditAgeLocked
import com.yahpz.domain.isResponder
import com.yahpz.domain.israelToday
import com.yahpz.domain.lockedKmWrites
import com.yahpz.domain.managesUnit
import com.yahpz.domain.mobileNavEntries
import com.yahpz.domain.needsPersonalVehiclePrompt
import com.yahpz.domain.normalizeReturnDate
import com.yahpz.domain.otpFlagToast
import com.yahpz.domain.parseRolePreviewRole
import com.yahpz.domain.parseTrackToken
import com.yahpz.domain.prefsAfterAddToMyActive
import com.yahpz.domain.prefsAfterRemoveFromMyActive
import com.yahpz.domain.prefsRestoringEvent
import com.yahpz.domain.reportSpec
import com.yahpz.domain.restoreNavSnapshot
import com.yahpz.domain.sessionRestoreOutcome
import com.yahpz.domain.setActiveToast
import com.yahpz.domain.shiftWindowPhase
import com.yahpz.domain.shouldOpenShiftScreen
import com.yahpz.domain.shouldReportAndroidSession
import com.yahpz.domain.toBundleMap
import com.yahpz.domain.validateEventDraftPartial
import com.yahpz.domain.validateResponderFillDraft
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class AppTab { TODAY, COCKPIT, INBOX, UNIT_EVENTS, SHIFTS, UNIT_SHIFTS, CONTACTS }

enum class ToolsDestination {
    /** No tool is open: the tab itself shows. */
    HUB,
    PROFILE, MY_KM, MAP,
    REPORT_CATALOG, REPORT,
    ADMIN_USERS, CLOSED_LISTS, FUEL_QUARTER, BROADCAST,
    MY_DOCUMENTS, ADMIN_DOCUMENTS,
    NEW_EVENT, EDIT_EVENT, NEW_SHIFT, EDIT_SHIFT
}

/** Destinations that need no id or report kind kept beside them, so they can reopen alone. */
private val RESTORABLE_TOOLS_DESTINATIONS = listOf(
    ToolsDestination.HUB,
    ToolsDestination.PROFILE,
    ToolsDestination.MY_KM,
    ToolsDestination.MAP,
    ToolsDestination.REPORT_CATALOG,
    ToolsDestination.ADMIN_USERS,
    ToolsDestination.NEW_EVENT,
    ToolsDestination.NEW_SHIFT,
    ToolsDestination.BROADCAST,
    ToolsDestination.FUEL_QUARTER,
    ToolsDestination.CLOSED_LISTS,
    ToolsDestination.MY_DOCUMENTS,
    ToolsDestination.ADMIN_DOCUMENTS,
)

/** The tab of a mobile view, or null for a view that opens over the tabs instead. */
fun appTabForMobileView(view: String): AppTab? = when (view) {
    "today" -> AppTab.TODAY
    "cockpit" -> AppTab.COCKPIT
    "mine" -> AppTab.INBOX
    "my_shifts" -> AppTab.SHIFTS
    "contacts" -> AppTab.CONTACTS
    "events" -> AppTab.UNIT_EVENTS
    "shifts" -> AppTab.UNIT_SHIFTS
    else -> null
}

fun allowedTabs(roles: List<String>): Set<AppTab> =
    mobileNavEntries(roles).mapNotNull { appTabForMobileView(it.view) }.toSet()

/** What a role must hold before a restored destination may open again. */
private fun ToolsDestination.isAllowed(ui: AppUiState): Boolean = when (this) {
    ToolsDestination.ADMIN_USERS,
    ToolsDestination.CLOSED_LISTS,
    ToolsDestination.FUEL_QUARTER,
    ToolsDestination.BROADCAST,
    ToolsDestination.ADMIN_DOCUMENTS,
    -> ui.canAdmin
    ToolsDestination.REPORT_CATALOG,
    ToolsDestination.REPORT,
    ToolsDestination.NEW_EVENT,
    ToolsDestination.EDIT_EVENT,
    ToolsDestination.NEW_SHIFT,
    ToolsDestination.EDIT_SHIFT,
    -> ui.canManageUnit
    ToolsDestination.HUB, ToolsDestination.PROFILE, ToolsDestination.MY_KM, ToolsDestination.MAP,
    ToolsDestination.MY_DOCUMENTS,
    -> true
}

data class AppUiState(
    val booting: Boolean = true,
    val installedFromPlay: Boolean = false,
    val forceUpdate: ForceUpdateRequired? = null,
    val optionalUpdate: OptionalUpdateAvailable? = null,
    val userId: String? = null,
    val profile: ProfileRecord? = null,
    val actualRoles: List<String> = emptyList(),
    val roles: List<String> = emptyList(),
    val impersonating: Boolean = false,
    /** Once per app session: a volunteer with no active vehicle is asked to send their plate to support. */
    val personalVehiclePromptOpen: Boolean = false,
    val impersonationName: String? = null,
    val impersonationCallsign: String? = null,
    val previewRole: String? = null,
    val events: List<EventListItem> = emptyList(),
    val eventsFailed: Boolean = false,
    val eventsLoading: Boolean = false,
    val shifts: List<ShiftListItem> = emptyList(),
    val shiftsFailed: Boolean = false,
    val shiftsFailedMessage: String = com.yahpz.domain.loadFailedMessage("המשמרות", network = true),
    val shiftsLoading: Boolean = false,
    val vehicles: List<ProfileVehicle> = emptyList(),
    val vehiclesFailed: Boolean = false,
    val vehiclesLoading: Boolean = false,
    val contacts: List<UnitContact> = emptyList(),
    val contactsFailed: Boolean = false,
    val contactsLoading: Boolean = false,
    val unitEvents: List<EventListItem> = emptyList(),
    val myActiveUnitEvents: List<EventListItem> = emptyList(),
    val myActiveEventPrefs: List<MyActiveEventPrefRow> = emptyList(),
    val myActivePinnedEvents: List<EventListItem> = emptyList(),
    val unitEventsFailed: Boolean = false,
    val unitEventsLoading: Boolean = false,
    /** Off by default: the אירועים catalog is the last 12 hours plus this lead's open gaps. */
    val showOlderUnitEvents: Boolean = false,
    /** Off by default each session: shift-born events stay off the unit list. */
    val showShiftEvents: Boolean = false,
    val unitShifts: List<ShiftListItem> = emptyList(),
    val unitShiftsFailed: Boolean = false,
    val unitShiftsLoading: Boolean = false,
    val adminUsers: List<AdminUserListItem> = emptyList(),
    val adminUsersFailed: Boolean = false,
    val adminUsersLoading: Boolean = false,
    val broadcastCandidates: List<BroadcastCandidate> = emptyList(),
    val broadcastLog: List<BroadcastLogEntry> = emptyList(),
    val broadcastFailed: Boolean = false,
    val broadcastLoading: Boolean = false,
    val reportKind: ReportKindId = ReportKindId.OPEN_DOCUMENTATION,
    val reportRows: List<ReportRow> = emptyList(),
    val reportFailed: Boolean = false,
    val reportLoading: Boolean = false,
    val reportFrom: String? = null,
    val reportTo: String? = null,
    val lookups: EventLookups = EventLookups(),
    val assignableProfiles: List<AssignableProfile> = emptyList(),
    val lookupsLoading: Boolean = false,
    val lookupsFailed: Boolean = false,
    val editingEventId: String? = null,
    val editingShiftId: String? = null,
    val fuelQuarter: FuelQuarterWorkbook? = null,
    val fuelQuarterLoading: Boolean = false,
    val fuelQuarterFailed: Boolean = false,
    val fuelQuarterYear: Int? = null,
    val fuelQuarterQuarter: Int? = null,
    val tab: AppTab = AppTab.TODAY,
    val toolsDestination: ToolsDestination = ToolsDestination.HUB,
    /** The screens under [toolsDestination], the nearest last. */
    val toolsBehind: List<ToolsDestination> = emptyList(),
    /** Where back from the shifts leads. */
    val tabBehindShifts: AppTab? = null,
    /** The reports a shift lead already finished are open, over their own documentation tab. */
    val documentedOpen: Boolean = false,
    val toast: String? = null,
    val toastTone: StampTone = StampTone.DONE,
    val trackToken: String? = null,
    val mustChangePassword: Boolean = false,
    val fillEventId: String? = null,
    /** The open fill is the crew's shared shift-born report, not a per-responder fill. */
    val fillShiftBorn: Boolean = false,
    val signingIn: Boolean = false,
    val signInError: String? = null,
    val privacyOpen: Boolean = false,
    val currentShift: CurrentShift? = null,
    /** The shift whose live screen is on show: the current shift, or one opened from a shift list. */
    val liveShiftScreenId: String? = null,
    val unitEventsQuery: String = "",
    /** The event whose record is open: over the tabs on a phone, beside its list on a wide screen. */
    val openEventId: String? = null,
    /** A new event that was just saved: assigning opens over it once. */
    val assignEventId: String? = null,
    /** The profile could not load for lack of a connection: the user stays signed in and can retry. */
    val sessionOffline: Boolean = false,
    /** Mandatory documents, and the screen that holds the app until they are signed. */
    val signing: SigningState = SigningState(),
    /** Every document the person is asked to sign, signed or not. Null until it loaded once. */
    val myDocuments: List<SigningDocument>? = null,
    val myDocumentsFailed: Boolean = false,
) {
    val isSignedIn: Boolean get() = userId != null && profile != null
    val canManageUnit: Boolean get() = managesUnit(roles)
    val canAdmin: Boolean get() = isAdmin(roles)
    val canRespond: Boolean get() = isResponder(roles)
    val documentsToSign: Int get() = myDocuments.orEmpty().count { !it.isSigned }
}

/** One save of a report: what to write, and the photos waiting for its vehicles. */
data class FillSaveRequest(
    val fill: FillContext,
    val draft: ResponderFillDraft,
    val complete: Boolean,
    val unfinishedMediaCount: Int,
    val photoLinks: List<PendingMediaLink>,
)

data class ShiftBornSaveRequest(
    val context: ShiftBornFillContext,
    val draft: ShiftBornFillDraft,
    val complete: Boolean,
    val reopen: Boolean,
    val photoLinks: List<PendingMediaLink>,
)

/** Long enough to read two lines, and to find the message at the bottom of the screen. */
private const val TOAST_MS = 4_500L
private const val KEPT_EDITS_PAUSE_MS = 30_000L

class AppModel : ViewModel() {
    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state
    private var toastJob: Job? = null
    private var lastAndroidReportAtMs: Long? = null
    private var liveShiftScreenOpenedThisStart = false
    private var bootstrapJob: Job? = null
    val signing = SigningController(viewModelScope, _state) { showToast(it, StampTone.DONE) }

    /** False only for a model the process has just built, which is what a link from an earlier process needs. */
    val hasBootstrapped: Boolean get() = bootstrapJob != null

    /**
     * Runs once per process. A recreated activity finds the model booted, signed in or not,
     * or still booting: it keeps exactly what the model has.
     * [savedNavigation] is the map [navigationMap] gave before the process died.
     */
    fun bootstrap(
        installedFromPlay: Boolean = false,
        skippedOptionalVersionCode: Int = 0,
        savedNavigation: Map<String, String>? = null,
    ) {
        if (hasBootstrapped) return
        bootstrapJob = launchBootstrap(installedFromPlay, skippedOptionalVersionCode, savedNavigation)
    }

    private fun launchBootstrap(
        installedFromPlay: Boolean,
        skippedOptionalVersionCode: Int,
        savedNavigation: Map<String, String>?,
    ): Job {
        return viewModelScope.launch {
            _state.update { it.copy(booting = true, installedFromPlay = installedFromPlay) }
            // Side by side: a slow update check must not hold back the screen people came for.
            launch { showAvailableUpdate(installedFromPlay, skippedOptionalVersionCode) }
            restoreSession(savedNavigation)
            _state.update { it.copy(booting = false) }
        }
    }

    private suspend fun showAvailableUpdate(installedFromPlay: Boolean, skippedOptionalVersionCode: Int) {
        val check = checkSideloadUpdates(BuildConfig.VERSION_CODE)
        val optional = check.optional?.takeIf {
            !installedFromPlay && check.force == null && it.latestVersionCode != skippedOptionalVersionCode
        }
        _state.update {
            it.copy(
                forceUpdate = check.force,
                optionalUpdate = optional,
                booting = it.booting && check.force == null,
            )
        }
    }

    private suspend fun restoreSession(savedNavigation: Map<String, String>?) {
        val userId = YahpazAPI.sessionUserId()
        if (userId == null) {
            _state.update { it.copy(userId = null, profile = null) }
            return
        }
        try {
            applySession(userId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // applySession already set the offline or signed-out state.
            navigationToRestoreOnRetry = savedNavigation
            return
        }
        savedNavigation?.let { restoreNavigation(it) }
    }

    /** The place the user is at, for the saved state that outlives the process. */
    fun navigationMap(): Map<String, String> {
        val state = _state.value
        return NavSnapshot(
            tab = state.tab.name,
            fillEventId = state.fillEventId,
            fillShiftBorn = state.fillShiftBorn,
            liveShiftScreenId = state.liveShiftScreenId,
            toolsDestination = state.toolsDestination.name,
            unitEventsQuery = state.unitEventsQuery,
        ).toBundleMap()
    }

    /** Needs the current shift first: a saved live screen only comes back while it is still that shift. */
    private suspend fun restoreNavigation(saved: Map<String, String>) {
        reloadCurrentShift()
        val snapshot = restoreNavSnapshot(
            map = saved,
            validTabs = allowedTabs(_state.value.roles).map { it.name }.toSet(),
            validToolsDestinations = restorableToolsDestinationNames(),
            currentShiftId = _state.value.currentShift?.id,
        ) ?: return
        _state.update {
            it.copy(
                tab = AppTab.valueOf(snapshot.tab),
                toolsDestination = ToolsDestination.valueOf(snapshot.toolsDestination),
                fillEventId = snapshot.fillEventId,
                fillShiftBorn = snapshot.fillShiftBorn,
                liveShiftScreenId = snapshot.liveShiftScreenId,
                unitEventsQuery = snapshot.unitEventsQuery,
            )
        }
    }

    private fun restorableToolsDestinationNames(): Set<String> =
        RESTORABLE_TOOLS_DESTINATIONS.filter { it.isAllowed(_state.value) }.map { it.name }.toSet()

    fun setUnitEventsQuery(query: String) {
        _state.update { it.copy(unitEventsQuery = query) }
    }

    /** Opens the live screen of the current shift. [closingFill] first leaves an open fill, which flushes its draft as it leaves. */
    fun openLiveShift(closingFill: Boolean = false) {
        _state.update { state ->
            val id = state.currentShift?.id ?: return@update state
            if (closingFill) {
                state.copy(liveShiftScreenId = id, openEventId = null, fillEventId = null, fillShiftBorn = false)
            } else {
                state.copy(liveShiftScreenId = id, openEventId = null)
            }
        }
    }

    fun openListedLiveShift(shiftId: String) {
        _state.update { it.copy(liveShiftScreenId = shiftId) }
    }

    fun closeLiveShift() {
        _state.update { it.copy(liveShiftScreenId = null) }
        refreshShiftBar()
    }

    /** When the app opens or comes back: also takes the person to a shift that has started. */
    private suspend fun reloadCurrentShift() {
        fetchCurrentShift()?.let(::openLiveShiftOnFirstActiveStart)
    }

    /** After anything that may finish or reopen the shift's documentation. Never moves the person to another screen. */
    fun refreshShiftBar() {
        if (_state.value.isSignedIn) viewModelScope.launch { fetchCurrentShift() }
    }

    /**
     * The server decides which shift the bar shows, if any. A failed fetch keeps the shift already known, so the
     * bar does not blink off on a bad network. One at a time, so an answer from before a save never lands last.
     */
    private suspend fun fetchCurrentShift(): CurrentShift? = currentShiftMutex.withLock {
        val row = runCatching { YahpazAPI.fetchMyCurrentShift() }.getOrElse { return null }
        val shift = row?.let(::currentShiftFromRow)
        _state.update { it.withCurrentShift(shift, Instant.now()) }
        shift
    }

    private fun openLiveShiftOnFirstActiveStart(shift: CurrentShift) {
        val phase = shiftWindowPhase(shift.startsAt, shift.endsAt, Instant.now())
        if (!shouldOpenShiftScreen(phase, liveShiftScreenOpenedThisStart)) return
        liveShiftScreenOpenedThisStart = true
        openLiveShift()
    }

    /** A row with unreadable hours is no current shift; it must never throw out of a session or foreground. */
    private fun currentShiftFromRow(row: CurrentShiftRow): CurrentShift? {
        val window = parseShiftWindow(row.startsAt, row.endsAt) ?: return null
        return CurrentShift(
            id = row.id,
            shiftKind = row.shiftKind,
            shiftDate = row.shiftDate,
            startsAt = window.startsAt,
            endsAt = window.endsAt,
            vehicleType = row.vehicleType,
        )
    }

    fun dismissOptionalUpdate() {
        _state.update { it.copy(optionalUpdate = null) }
    }

    fun onForeground() {
        viewModelScope.launch {
            if (_state.value.isSignedIn) {
                launch { reloadCurrentShift() }
                launch { signing.refresh() }
            }
            reportAndroidSessionIfDue()
            val check = checkSideloadUpdates(BuildConfig.VERSION_CODE)
            if (check.force != null && _state.value.forceUpdate == null) {
                _state.update { it.copy(forceUpdate = check.force) }
            }
        }
    }

    fun applyIncomingUrl(url: String) {
        parseTrackToken(url)?.let { token ->
            _state.update { it.copy(trackToken = token) }
            return
        }
        if (isPrivacyPolicyUrl(url)) {
            _state.update { it.copy(privacyOpen = true) }
        }
    }

    fun openPrivacy() {
        _state.update { it.copy(privacyOpen = true) }
    }

    fun closePrivacy() {
        _state.update { it.copy(privacyOpen = false) }
    }

    suspend fun submitUserFeedback(
        kind: String,
        body: String,
        pagePath: String?,
        audioBytes: ByteArray?,
        audioMime: String?,
        attachments: List<FeedbackAttachmentUpload> = emptyList(),
    ): String? {
        val error = YahpazAPI.submitUserFeedback(
            kind,
            body,
            pagePath,
            audioBytes,
            audioMime,
            attachments,
        )
        if (error == null) showToast(FEEDBACK_SENT, StampTone.DONE)
        return error
    }

    fun setTab(tab: AppTab) {
        _state.update { it.withTab(tab) }
    }

    fun closeShifts() {
        _state.update { it.withShiftsClosed() }
    }

    fun showDocumented(open: Boolean) {
        _state.update { it.copy(documentedOpen = open) }
    }

    fun openEvent(eventId: String) {
        _state.update { it.copy(openEventId = eventId) }
    }

    fun closeEvent() {
        _state.update { it.copy(openEventId = null, assignEventId = null) }
    }

    /** After saving a new event: its page, with assigning open over it unless someone is already on it. */
    fun showNewEvent(eventId: String, assigns: Boolean) {
        _state.update {
            it.copy(
                tab = frontTab(it.roles),
                toolsDestination = ToolsDestination.HUB,
                openEventId = eventId,
                assignEventId = eventId.takeIf { assigns },
            )
        }
    }

    fun assigningOpened() {
        _state.update { it.copy(assignEventId = null) }
    }

    fun setToolsDestination(destination: ToolsDestination) {
        _state.update { it.withTool(destination) }
    }

    fun closeTool() {
        _state.update { it.withToolClosed() }
    }

    fun openEditEvent(eventId: String) {
        _state.update { it.withTool(ToolsDestination.EDIT_EVENT).copy(editingEventId = eventId) }
    }

    fun openEditShift(shiftId: String) {
        _state.update { it.withTool(ToolsDestination.EDIT_SHIFT).copy(editingShiftId = shiftId) }
    }

    /**
     * The one door into documentation. A shift-born event always opens the crew's shared
     * report; an event whose origin is not loaded here is checked again by [FillScreen].
     */
    fun openFill(eventId: String) {
        val state = _state.value
        val known = (state.events + state.unitEvents + state.myActiveUnitEvents + state.myActivePinnedEvents)
            .firstOrNull { it.id == eventId }
        if (known != null && !known.releasedToResponders()) return
        val shiftBorn = known?.isShiftBorn == true ||
            (state.shifts + state.unitShifts).any { shift -> shift.bornEvents.any { it.id == eventId } }
        _state.update { it.copy(fillEventId = eventId, fillShiftBorn = shiftBorn) }
    }

    fun openShiftBornFill(eventId: String) {
        _state.update { it.copy(fillEventId = eventId, fillShiftBorn = true) }
    }

    fun closeFill() {
        _state.update { it.copy(fillEventId = null, fillShiftBorn = false) }
    }

    fun closeTrack() {
        _state.update { it.copy(trackToken = null) }
    }

    fun submitSignIn(email: String, password: String) {
        if (_state.value.signingIn) return
        viewModelScope.launch {
            _state.update { it.copy(signingIn = true, signInError = null) }
            val error = signIn(email, password)
            _state.update { it.copy(signingIn = false, signInError = error) }
        }
    }

    fun clearSignInError() {
        _state.update { it.copy(signInError = null) }
    }

    private suspend fun signIn(email: String, password: String): String? {
        YahpazAPI.signIn(email, password)?.let { return it }
        val id = YahpazAPI.sessionUserId() ?: return SIGN_IN_FAILED_TEXT
        return try {
            applySession(id)
            // A forced password change clears the invite when the new password is saved.
            if (!_state.value.mustChangePassword) {
                viewModelScope.launch { YahpazAPI.clearInvitePendingAfterSignIn() }
            }
            null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (error.isNetworkFailure()) {
                // Back to the login screen with the reason, not the offline screen that has no way out.
                signOutLocally()
                SIGN_IN_FAILED_TEXT
            } else {
                error.message ?: SIGN_IN_FAILED_TEXT
            }
        }
    }

    private var personalVehiclePromptShown = false

    private fun maybeOpenPersonalVehiclePrompt() {
        val s = _state.value
        if (personalVehiclePromptShown || s.impersonating || s.mustChangePassword || s.vehiclesFailed) return
        val activeVehicles = s.vehicles.count { !it.archived }
        if (!needsPersonalVehiclePrompt(s.profile?.volunteerStatus, activeVehicles)) return
        personalVehiclePromptShown = true
        _state.update { it.copy(personalVehiclePromptOpen = true) }
    }

    fun reloadMyDocuments() {
        viewModelScope.launch { signing.reloadMine() }
    }

    fun dismissPersonalVehiclePrompt() {
        _state.update { it.copy(personalVehiclePromptOpen = false) }
    }

    fun signOut() {
        viewModelScope.launch {
            YahpazAPI.signOut()
            CrashReports.signedOut()
            lastAndroidReportAtMs = null
            personalVehiclePromptShown = false
            liveShiftScreenOpenedThisStart = false
            signing.stop()
            _state.value = AppUiState(booting = false)
        }
    }

    fun startRolePreview(role: AppRole) {
        viewModelScope.launch {
            ViewAsStore.clearImpersonation()
            ViewAsStore.writeRolePreview(role.raw)
            val id = YahpazAPI.sessionUserId() ?: return@launch
            runCatching { applySession(id) }
            showToast(ROLE_PREVIEW_STARTED, StampTone.DONE)
        }
    }

    fun stopRolePreview() {
        viewModelScope.launch {
            ViewAsStore.clearRolePreview()
            val id = YahpazAPI.sessionUserId() ?: return@launch
            runCatching { applySession(id) }
            showToast(ROLE_PREVIEW_STOPPED, StampTone.DONE)
        }
    }

    suspend fun startImpersonation(targetUserId: String): String? {
        YahpazAPI.startImpersonation(targetUserId)?.let { return it }
        val id = YahpazAPI.sessionUserId() ?: return "פתיחת הצפייה נכשלה. נסו שוב."
        return try {
            applySession(id)
            showToast(IMPERSONATION_STARTED, StampTone.DONE)
            null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            error.message ?: "פתיחת הצפייה נכשלה. נסו שוב."
        }
    }

    fun stopImpersonation() {
        viewModelScope.launch {
            val error = YahpazAPI.stopImpersonation()
            if (error != null) {
                showToast(error, StampTone.PENDING)
                if (error.contains("התחברו")) {
                    signing.stop()
                    _state.value = AppUiState(booting = false)
                }
                return@launch
            }
            val id = YahpazAPI.sessionUserId()
            if (id == null) {
                signing.stop()
                _state.value = AppUiState(booting = false)
                showToast(IMPERSONATION_STOPPED, StampTone.DONE)
                return@launch
            }
            runCatching { applySession(id) }
            showToast(IMPERSONATION_STOPPED, StampTone.DONE)
        }
    }

    /** Everything the היום screen draws on, side by side. */
    suspend fun refreshToday() = coroutineScope {
        launch { reloadCurrentShift() }
        launch { reloadEvents() }
        launch { reloadShifts() }
        if (_state.value.canManageUnit) launch { reloadUnitEvents() }
    }

    fun reloadLookupsSoon() {
        viewModelScope.launch { reloadLookups() }
    }

    fun reloadEventsSoon() {
        viewModelScope.launch { reloadEvents() }
    }

    suspend fun reloadEvents() {
        if (_state.value.userId == null) return
        val hadEvents = _state.value.events.isNotEmpty()
        _state.update {
            it.copy(
                eventsLoading = if (hadEvents) it.eventsLoading else true,
                eventsFailed = false,
            )
        }
        try {
            val events = YahpazAPI.fetchMyEvents()
            _state.update { it.copy(events = events, eventsFailed = false) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (hadEvents) {
                showToast("טעינת האירועים נכשלה. בדקו את החיבור ונסו שוב.", StampTone.PENDING)
            } else {
                _state.update { it.copy(eventsFailed = true) }
            }
        } finally {
            _state.update { it.copy(eventsLoading = false) }
        }
    }

    suspend fun reloadShifts() {
        if (_state.value.userId == null) return
        val hadShifts = _state.value.shifts.isNotEmpty()
        _state.update {
            it.copy(
                shiftsLoading = if (hadShifts) it.shiftsLoading else true,
                shiftsFailed = false,
            )
        }
        try {
            val shifts = YahpazAPI.fetchMyShifts()
            _state.update { it.copy(shifts = shifts, shiftsFailed = false) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val message = com.yahpz.domain.loadFailedMessage("המשמרות", error.isNetworkFailure())
            if (hadShifts) {
                showToast(message, StampTone.PENDING)
            } else {
                _state.update { it.copy(shiftsFailed = true, shiftsFailedMessage = message) }
            }
        } finally {
            _state.update { it.copy(shiftsLoading = false) }
        }
    }

    /** After a shift changed: the person's shift cards and the bar both read it. */
    private fun refreshOwnShifts() {
        viewModelScope.launch { reloadShifts() }
        refreshShiftBar()
    }

    suspend fun reloadVehicles() {
        if (_state.value.userId == null) return
        val hadVehicles = _state.value.vehicles.isNotEmpty()
        _state.update {
            it.copy(
                vehiclesLoading = if (hadVehicles) it.vehiclesLoading else true,
                vehiclesFailed = false,
            )
        }
        try {
            val vehicles = YahpazAPI.fetchMyVehicles()
            _state.update { it.copy(vehicles = vehicles, vehiclesFailed = false) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (hadVehicles) {
                showToast("טעינת הרכבים נכשלה. בדקו את החיבור ונסו שוב.", StampTone.PENDING)
            } else {
                _state.update { it.copy(vehiclesFailed = true) }
            }
        } finally {
            _state.update { it.copy(vehiclesLoading = false) }
        }
    }

    /**
     * Shared load pattern for the list sections: first load shows a spinner and can fail into an
     * empty state, a refresh over existing rows keeps them and only toasts.
     */
    private suspend fun <T> loadSection(
        read: (AppUiState) -> List<T>,
        write: (AppUiState, List<T>?, Boolean, Boolean) -> AppUiState,
        failureMessage: String,
        fetch: suspend () -> List<T>,
    ) {
        if (_state.value.userId == null) return
        val hadRows = read(_state.value).isNotEmpty()
        _state.update { write(it, null, !hadRows, false) }
        try {
            val rows = fetch()
            _state.update { write(it, rows, false, false) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (hadRows) {
                _state.update { write(it, null, false, false) }
                showToast(failureMessage, StampTone.PENDING)
            } else {
                _state.update { write(it, null, false, true) }
            }
        }
    }

    suspend fun reloadContacts() = loadSection(
        read = { it.contacts },
        write = { state, rows, loading, failed ->
            state.copy(
                contacts = rows ?: state.contacts,
                contactsLoading = loading,
                contactsFailed = failed,
            )
        },
        failureMessage = "טעינת אנשי הקשר נכשלה. בדקו את החיבור ונסו שוב.",
        fetch = { YahpazAPI.fetchUnitContacts() },
    )

    fun setShowShiftEvents(show: Boolean) {
        _state.update { it.copy(showShiftEvents = show) }
    }

    fun setShowOlderUnitEvents(show: Boolean) {
        _state.update { it.copy(showOlderUnitEvents = show) }
    }

    private val unitEventReads = ReadOrder()

    private class UnitEventLists(
        val unit: List<EventListItem>,
        val active: List<EventListItem>,
        val prefs: List<MyActiveEventPrefRow>,
        val pinned: List<EventListItem>,
    )

    private suspend fun fetchUnitEventLists(viewer: AppUiState): UnitEventLists = coroutineScope {
        val recent = async { YahpazAPI.fetchUnitEvents() }
        // The unit's last events may not reach back to this lead's older ones.
        val own = async {
            if (com.yahpz.domain.shouldApplyShiftLeadRecentWindow(viewer.roles)) {
                YahpazAPI.fetchUnitEvents(shiftLeadId = viewer.userId)
            } else {
                emptyList()
            }
        }
        val activeRead = async { YahpazAPI.fetchMyActiveUnitEvents() }
        val prefsRead = async { YahpazAPI.fetchMyActiveEventPrefs() }
        val unit = (recent.await() + own.await()).distinctBy { it.id }
        val active = activeRead.await()
        val prefs = prefsRead.await()
        val knownIds = (unit + active).map { it.id }.toSet()
        val pinnedIds = prefs.filter { it.kind == "pin" }.map { it.eventId }.toSet()
        val pinned = YahpazAPI.fetchUnitEventsByIds((pinnedIds - knownIds).toList())
        val withMedia = YahpazAPI.fetchEventIdsWithMedia((unit + active + pinned).map { it.id })
        fun List<EventListItem>.markImages() = map { if (it.id in withMedia) it.copy(hasImage = true) else it }
        UnitEventLists(unit.markImages(), active.markImages(), prefs, pinned.markImages())
    }

    /** After a save: the one event that changed, as the server has it. If that fails, the refresh that follows brings it. */
    private suspend fun showSavedEvent(eventId: String) {
        val viewerId = _state.value.userId
        val ticket = unitEventReads.take()
        val saved = try {
            YahpazAPI.fetchUnitEvent(eventId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        if (saved == null || _state.value.userId != viewerId) return
        if (unitEventReads.mayShow(ticket)) _state.update { it.withSavedEvent(saved) }
    }

    private var eventsRefresh: Job? = null

    /** Brings the lists up to date while the person goes on working. A newer save restarts it. */
    private fun refreshEventsInBackground() {
        eventsRefresh?.cancel()
        eventsRefresh = viewModelScope.launch {
            launch { reloadUnitEvents() }
            launch { reloadEvents() }
            refreshShiftBar()
        }
    }

    suspend fun reloadUnitEvents() {
        if (_state.value.userId == null) return
        val snapshot = _state.value
        val hadEvents = snapshot.unitEvents.isNotEmpty()
        val ticket = unitEventReads.take()
        _state.update { it.copy(unitEventsLoading = !hadEvents, unitEventsFailed = false) }
        try {
            val lists = fetchUnitEventLists(snapshot)
            // Whoever signed in meanwhile must not get the previous person's events.
            if (_state.value.userId == snapshot.userId && unitEventReads.mayShow(ticket)) {
                _state.update {
                    it.copy(
                        unitEvents = lists.unit,
                        myActiveUnitEvents = lists.active,
                        myActiveEventPrefs = lists.prefs,
                        myActivePinnedEvents = lists.pinned,
                        unitEventsFailed = false,
                    )
                }
                viewModelScope.launch { sendKeptEventEdits() }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            val outcome = com.yahpz.domain.listRefreshFailure(hadEvents, com.yahpz.domain.UNIT_EVENTS_REFRESH_FAILED_TOAST)
            _state.update { it.copy(unitEventsFailed = outcome.showEmptyFailure) }
            outcome.toast?.let { showToast(it, StampTone.PENDING) }
        } finally {
            _state.update { it.copy(unitEventsLoading = false) }
        }
    }

    suspend fun reloadUnitShifts() = loadSection(
        read = { it.unitShifts },
        write = { state, rows, loading, failed ->
            state.copy(
                unitShifts = rows ?: state.unitShifts,
                unitShiftsLoading = loading,
                unitShiftsFailed = failed,
            )
        },
        failureMessage = "טעינת המשמרות נכשלה. בדקו את החיבור ונסו שוב.",
        fetch = { YahpazAPI.fetchUnitShifts() },
    )

    suspend fun reloadAdminUsers() = loadSection(
        read = { it.adminUsers },
        write = { state, rows, loading, failed ->
            state.copy(
                adminUsers = rows ?: state.adminUsers,
                adminUsersLoading = loading,
                adminUsersFailed = failed,
            )
        },
        failureMessage = "טעינת המשתמשים נכשלה. בדקו את החיבור ונסו שוב.",
        fetch = { YahpazAPI.fetchAdminUsers() },
    )

    /** The recipient pool and the sent log are always shown together, so they load as one unit. */
    suspend fun reloadBroadcast() {
        if (_state.value.userId == null) return
        val hadCandidates = _state.value.broadcastCandidates.isNotEmpty()
        _state.update {
            it.copy(broadcastLoading = !hadCandidates, broadcastFailed = false)
        }
        try {
            val candidates = YahpazAPI.fetchBroadcastCandidates()
            val log = YahpazAPI.fetchBroadcastLog()
            _state.update {
                it.copy(broadcastCandidates = candidates, broadcastLog = log, broadcastFailed = false)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (hadCandidates) {
                showToast(BROADCAST_LOAD_FAILED, StampTone.PENDING)
            } else {
                _state.update { it.copy(broadcastFailed = true) }
            }
        } finally {
            _state.update { it.copy(broadcastLoading = false) }
        }
    }

    /** Returns an error to show inline, or null after toasting the send summary. */
    suspend fun sendBroadcast(draft: BroadcastDraft): String? {
        val result = YahpazAPI.sendUnitBroadcast(draft)
        result.exceptionOrNull()?.let { return it.message ?: BROADCAST_LOAD_FAILED }
        showToast(broadcastResultCopy(result.getOrThrow()), StampTone.DONE)
        viewModelScope.launch { reloadBroadcast() }
        return null
    }

    suspend fun inviteUser(draft: InviteDraft): AdminUsersActionResult {
        val result = YahpazAPI.inviteAdminUser(draft)
        if (result.ok) reloadAdminUsers()
        return result
    }

    suspend fun saveAdminUser(draft: InviteDraft): String? {
        YahpazAPI.saveAdminUser(draft)?.let { return it }
        reloadAdminUsers()
        showToast(USER_SAVED, StampTone.DONE)
        return null
    }

    suspend fun deleteAdminUser(userId: String): String? {
        YahpazAPI.deleteAdminUser(userId)?.let { return it }
        reloadAdminUsers()
        showToast(USER_DELETED, StampTone.DONE)
        return null
    }

    suspend fun resendAdminInvite(userId: String): AdminUsersActionResult =
        YahpazAPI.resendAdminInvite(userId)

    suspend fun copyAdminInviteLink(userId: String): AdminUsersActionResult =
        YahpazAPI.copyAdminInviteLink(userId)

    suspend fun setAdminUserOtp(userId: String, kind: String, enabled: Boolean): String? {
        YahpazAPI.setAdminUserOtp(userId, kind, enabled)?.let { return it }
        reloadAdminUsers()
        showToast(otpFlagToast(kind, enabled), StampTone.DONE)
        return null
    }

    suspend fun deleteAdminVehicle(vehicleId: String): String? =
        YahpazAPI.deleteAdminVehicle(vehicleId)

    suspend fun archiveAdminVehicle(vehicleId: String): String? =
        YahpazAPI.archiveAdminVehicle(vehicleId)

    suspend fun unarchiveAdminVehicle(vehicleId: String): String? =
        YahpazAPI.unarchiveAdminVehicle(vehicleId)

    suspend fun createOwnVehicle(plateNumber: String, model: String): String? =
        YahpazAPI.createOwnVehicle(plateNumber, model)

    suspend fun updateOwnVehicle(vehicleId: String, plateNumber: String, model: String): String? =
        YahpazAPI.updateOwnVehicle(vehicleId, plateNumber, model)

    suspend fun setDefaultVehicle(vehicleId: String): String? =
        YahpazAPI.setDefaultVehicle(vehicleId)

    suspend fun isVehicleAttachedToEvents(
        userId: String,
        vehicleId: String,
        plateNumber: String,
    ): Boolean = YahpazAPI.isVehicleAttachedToEvents(userId, vehicleId, plateNumber)

    suspend fun setUserActive(userId: String, active: Boolean): String? {
        YahpazAPI.setAdminUserActive(userId, active)?.let { return it }
        reloadAdminUsers()
        showToast(setActiveToast(active), StampTone.DONE)
        return null
    }

    /** Reports share one slot of state, so opening a different kind clears the previous rows. */
    fun openReport(kind: ReportKindId) {
        _state.update { current ->
            val switching = current.reportKind != kind
            current.withTool(ToolsDestination.REPORT).copy(
                reportKind = kind,
                reportRows = if (switching) emptyList() else current.reportRows,
                reportFrom = if (switching) null else current.reportFrom,
                reportTo = if (switching) null else current.reportTo,
                reportFailed = false,
            )
        }
    }

    suspend fun reloadReport(from: String, to: String) {
        val kind = _state.value.reportKind
        _state.update { it.copy(reportFrom = from, reportTo = to) }
        loadSection(
            read = { it.reportRows },
            write = { state, rows, loading, failed ->
                state.copy(
                    reportRows = rows ?: state.reportRows,
                    reportLoading = loading,
                    reportFailed = failed,
                )
            },
            failureMessage = REPORT_FAILED_TITLE,
            fetch = { YahpazAPI.fetchReport(kind, from, to) },
        )
    }

    /**
     * The only report write today: replace the lead's km with the responder's odometer.
     * [ReportRow.actionId] carries the assignment id the loader put there.
     */
    suspend fun applyReportRowAction(actionId: String): String? {
        YahpazAPI.applyLeadKmFromOdometer(actionId)?.let { return it }
        val from = _state.value.reportFrom
        val to = _state.value.reportTo
        if (from != null && to != null) reloadReport(from, to)
        showToast(KM_DISCREPANCY_APPLIED, StampTone.DONE)
        return null
    }

    fun defaultReportRange(kind: ReportKindId): Pair<String, String> =
        defaultReportRange(reportSpec(kind), israelToday())

    /** Closed lists and the assignable crew back both create forms, so they load together. */
    suspend fun reloadLookups() {
        if (_state.value.userId == null) return
        _state.update { it.copy(lookupsLoading = true, lookupsFailed = false) }
        try {
            val (lookups, profiles) = coroutineScope {
                val profilesRead = async { YahpazAPI.fetchAssignableProfiles() }
                YahpazAPI.fetchEventLookups() to profilesRead.await()
            }
            _state.update {
                it.copy(lookups = lookups, assignableProfiles = profiles, lookupsFailed = false)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            _state.update { it.copy(lookupsFailed = true) }
        } finally {
            _state.update { it.copy(lookupsLoading = false) }
        }
    }

    private val eventWriteMutex = Mutex()
    private val autosavedEventIds = mutableMapOf<String, String>()

    suspend fun createUnitEvent(
        draft: EventDraft,
        allowPartial: Boolean = false,
        stayOnForm: Boolean = false,
        quiet: Boolean = false,
        formSession: String? = null,
    ): EventWriteOutcome = surviveNavigation {
        val outcome = YahpazAPI.createUnitEvent(
            draft = draft,
            districts = _state.value.lookups.districts,
            vehicleKinds = _state.value.lookups.vehicleKinds,
            allowPartial = allowPartial,
            eventTypes = _state.value.lookups.eventTypes,
        )
        if (outcome.error != null) return@surviveNavigation outcome
        val createdId = outcome.eventId
        if (formSession != null && createdId != null) {
            autosavedEventIds[formSession] = createdId
        }
        if (!quiet && createdId != null) showSavedEvent(createdId)
        refreshEventsInBackground()
        if (!quiet) {
            showToast(if (allowPartial) EVENT_DRAFT_PARTIAL_SAVED else EVENT_DRAFT_SAVED, StampTone.DONE)
        }
        if (!stayOnForm && !quiet) setTab(frontTab(_state.value.roles))
        outcome
    }

    suspend fun updateUnitEvent(
        eventId: String,
        draft: EventDraft,
        previousIsCancelled: Boolean,
        allowPartial: Boolean = false,
        stayOnForm: Boolean = false,
        previousDraft: EventDraft? = null,
        quiet: Boolean = false,
        /** The person sees the event right after this save, so its page must have it. */
        showsResult: Boolean = !quiet,
    ): String? = surviveNavigation {
        YahpazAPI.updateUnitEvent(
            eventId = eventId,
            draft = draft,
            districts = _state.value.lookups.districts,
            vehicleKinds = _state.value.lookups.vehicleKinds,
            viewerIsAdmin = _state.value.canManageUnit,
            viewerRoles = _state.value.roles,
            previousIsCancelled = previousIsCancelled,
            allowPartial = allowPartial,
            previousDraft = previousDraft,
            eventTypes = _state.value.lookups.eventTypes,
        )?.let { return@surviveNavigation it }
        if (showsResult) showSavedEvent(eventId)
        refreshEventsInBackground()
        if (!quiet) {
            showToast(if (allowPartial) EVENT_DRAFT_PARTIAL_SAVED else EVENT_DRAFT_SAVED, StampTone.DONE)
        }
        if (!stayOnForm && !quiet) {
            if (_state.value.toolsDestination == ToolsDestination.EDIT_EVENT) closeTool() else setTab(frontTab(_state.value.roles))
        }
        null
    }

    /** The event as the server has it, ready for the drawer that fills only what is missing. */
    suspend fun loadLeadEvent(eventId: String): LeadEventDraft {
        val detail = YahpazAPI.fetchEventFormDetail(eventId)
        val owners = YahpazAPI.fetchVehiclesForResponders(detail.responders.map { it.responderId }).map { it.userId }.toSet()
        val hasStart = detail.startedAt != null || detail.responders.any { it.startedAt != null }
        // The model offers the current time as a start. A start that is missing must read as missing, or it is never saved.
        fun EventDraft.withRealStart() = if (hasStart) this else copy(startTime = "")
        val draft = detail.toDraft(owners).withRealStart()
        val kept = _state.value.userId?.let { EventDraftStore.keptEdit(it, eventId) }
        return LeadEventDraft(
            stored = detail.toPersistedDraft(owners).withRealStart(),
            draft = draft,
            typed = if (kept == null) draft else draft.withTyped(kept.base, kept.typed),
        )
    }

    /** Events open in a form or in the drawer. Those send what is typed by themselves. */
    private val openEventEdits = mutableListOf<String>()

    fun eventEditOpen(eventId: String, isOpen: Boolean) {
        if (isOpen) openEventEdits += eventId else openEventEdits -= eventId
    }

    /** Keeps on the phone what was typed over [base], or forgets it once the server has it all. */
    fun keepEventEdit(eventId: String, base: EventDraft, typed: EventDraft) {
        val userId = _state.value.userId ?: return
        if (base.forPersistCompare() == typed.forPersistCompare()) {
            EventDraftStore.clearEdit(userId, eventId)
        } else {
            EventDraftStore.keepEdit(userId, eventId, KeptEventEdit(base, typed))
        }
    }

    /** The form or the drawer was closed. What it did not send yet goes now, and stays on the phone if it cannot go. */
    fun leaveEventEdit(eventId: String, opened: LeadEventDraft) {
        keepEventEdit(eventId, opened.draft, opened.typed)
        if (opened.draft.forPersistCompare() == opened.typed.forPersistCompare()) return
        // On a locked event a kilometre figure can be written only once, so a half-typed one must not go by itself.
        if (isEventEditAgeLocked(opened.stored.createdAt, _state.value.roles)) return
        viewModelScope.launch { sendKeptEdit(eventId, opened, tell = true) }
    }

    private suspend fun sendKeptEdit(eventId: String, opened: LeadEventDraft, tell: Boolean) {
        val userId = _state.value.userId ?: return
        val result = saveLeadEvent(eventId, opened.stored, opened.typed.readyToSend(opened.stored))
        if (result.saved != null && eventId !in openEventEdits) EventDraftStore.clearEdit(userId, eventId)
        when {
            result.error == null -> {}
            result.saved != null -> showToast(result.error, StampTone.ALERT)
            tell -> showToast(if (result.error == EVENT_DRAFT_SAVE_FAILED) EVENT_AUTOSAVE_KEPT else result.error, StampTone.PENDING)
        }
    }

    private var keptEditsSentAt = 0L

    /** Sends what an earlier form could not. Runs after the lists were read, which means there is a connection. */
    private suspend fun sendKeptEventEdits() {
        val userId = _state.value.userId ?: return
        val now = System.currentTimeMillis()
        if (now - keptEditsSentAt < KEPT_EDITS_PAUSE_MS) return
        val waiting = EventDraftStore.keptEditIds(userId) - openEventEdits.toSet()
        if (waiting.isEmpty()) return
        keptEditsSentAt = now
        if (_state.value.lookups.isEmpty) reloadLookups()
        if (_state.value.lookups.isEmpty) return
        for (eventId in waiting) {
            val opened = try {
                loadLeadEvent(eventId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                continue
            }
            if (_state.value.userId != userId || eventId in openEventEdits) continue
            if (isEventEditAgeLocked(opened.stored.createdAt, _state.value.roles)) continue
            sendKeptEdit(eventId, opened, tell = false)
        }
    }

    /** Assigning still works when the unit's availability cannot be read; it only loses the mark. */
    suspend fun unavailableVolunteerIds(): Set<String> = try {
        YahpazAPI.fetchUnitMapPins().filter { it.availability == com.yahpz.domain.AvailabilityStatus.UNAVAILABLE }.map { it.userId }.toSet()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        emptySet()
    }

    suspend fun saveLeadEvent(eventId: String, stored: EventDraft, next: EventDraft): EventSave {
        if (stored.forPersistCompare() == next.forPersistCompare()) return EventSave(next)
        if (!isEventEditAgeLocked(stored.createdAt, _state.value.roles)) return autosaveEvent(eventId, stored, next)
        return surviveNavigation {
            YahpazAPI.saveLockedLeadKm(lockedKmWrites(stored, next), stored.isCancelled)?.let { return@surviveNavigation EventSave(null, it) }
            showSavedEvent(eventId)
            refreshEventsInBackground()
            EventSave(next)
        }
    }

    /** Saves without a word. A number that another event already has stays out, and the other details still go. */
    suspend fun autosaveEvent(eventId: String, stored: EventDraft, next: EventDraft): EventSave {
        suspend fun write(draft: EventDraft) = updateUnitEvent(
            eventId = eventId,
            draft = draft,
            previousIsCancelled = stored.isCancelled,
            allowPartial = true,
            stayOnForm = true,
            previousDraft = stored,
            quiet = true,
            showsResult = true,
        )
        val error = write(next) ?: return EventSave(next)
        val withoutNumber = next.copy(policeEventId = stored.policeEventId)
        if (error != POLICE_EVENT_ID_DUPLICATE_ERROR || withoutNumber == next) return EventSave(null, error)
        val rest = if (withoutNumber.forPersistCompare() == stored.forPersistCompare()) null else write(withoutNumber)
        return if (rest == null) EventSave(withoutNumber, error) else EventSave(null, rest)
    }

    /**
     * Last keystrokes after the form is gone. Serialized with the other event
     * writes so an older snapshot cannot land on top of a newer one.
     */
    fun flushEventForm(formSession: String, eventId: String?, draft: EventDraft, previousDraft: EventDraft?) {
        viewModelScope.launch {
            val known = eventId ?: eventWriteMutex.withLock { autosavedEventIds[formSession] }
            if (known == null) {
                eventWriteMutex.withLock { createFromLeftForm(formSession, draft) }
                return@launch
            }
            val stored = previousDraft ?: try {
                loadLeadEvent(known).stored
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
            leaveEventEdit(known, LeadEventDraft(stored, stored, draft))
        }
    }

    private suspend fun createFromLeftForm(formSession: String, left: EventDraft) {
        val draft = left.readyToSend(EventDraft(eventDate = ""))
        if (!draft.hasDetailBeyondOpen() || !validateEventDraftPartial(draft).isEmpty) return
        val outcome = YahpazAPI.createUnitEvent(
            draft = draft,
            districts = _state.value.lookups.districts,
            vehicleKinds = _state.value.lookups.vehicleKinds,
            allowPartial = true,
            eventTypes = _state.value.lookups.eventTypes,
        )
        if (outcome.error != null) return
        outcome.eventId?.let { autosavedEventIds[formSession] = it }
        // It is on the server now, so the next new event must open empty.
        if (EventDraftStore.live() == left) EventDraftStore.clear()
        refreshEventsInBackground()
    }

    /**
     * The form's coroutine dies when the lead leaves the screen. This one does
     * not, so the last keystrokes still reach the server.
     */
    private suspend fun <T> surviveNavigation(mutex: Mutex = eventWriteMutex, block: suspend () -> T): T {
        val gate = CompletableDeferred<T>()
        viewModelScope.launch {
            try {
                mutex.withLock { gate.complete(block()) }
            } catch (error: CancellationException) {
                gate.cancel(error)
                throw error
            } catch (error: Throwable) {
                gate.completeExceptionally(error)
            }
        }
        return gate.await()
    }

    suspend fun deleteUnitEvent(eventId: String): String? {
        YahpazAPI.deleteUnitEvent(eventId)?.let { return it }
        // A list that left the server before the delete must not bring the event back.
        unitEventReads.mayShow(unitEventReads.take())
        _state.update { it.withoutEvent(eventId) }
        refreshEventsInBackground()
        showToast(EVENT_DELETED, StampTone.DONE)
        return null
    }

    suspend fun addEventToMyActiveBoard(eventId: String) {
        val snapshot = _state.value
        val autoIds = snapshot.myActiveUnitEvents.map { it.id }.toSet()
        val alreadyAuto = eventId in autoIds
        val previousForEvent = snapshot.myActiveEventPrefs.filter { it.eventId == eventId }
        val previousPinned = snapshot.myActivePinnedEvents
        val userId = snapshot.userId.orEmpty()
        val event = (
            snapshot.unitEvents + snapshot.myActiveUnitEvents + snapshot.myActivePinnedEvents
            ).firstOrNull { it.id == eventId }
        val nextPrefs = prefsAfterAddToMyActive(
            prefs = snapshot.myActiveEventPrefs.map { ActivePref(it.eventId, it.kind) },
            eventId = eventId,
            alreadyAuto = alreadyAuto,
        ).toPrefRows(snapshot.myActiveEventPrefs, userId)
        _state.update { current ->
            current.copy(
                myActiveEventPrefs = nextPrefs,
                myActivePinnedEvents = if (
                    event != null &&
                    !alreadyAuto &&
                    current.myActivePinnedEvents.none { it.id == eventId }
                ) {
                    current.myActivePinnedEvents + event
                } else {
                    current.myActivePinnedEvents
                },
            )
        }
        val error = YahpazAPI.addEventToMyActive(eventId, alreadyAuto = alreadyAuto)
        if (error != null) {
            _state.update { current ->
                current.copy(
                    myActiveEventPrefs = prefsRestoringEvent(
                        prefs = current.myActiveEventPrefs.map { ActivePref(it.eventId, it.kind) },
                        eventId = eventId,
                        previous = previousForEvent.map { ActivePref(it.eventId, it.kind) },
                    ).toPrefRows(previousForEvent + current.myActiveEventPrefs, userId),
                    myActivePinnedEvents = previousPinned,
                )
            }
            showToast(error, StampTone.PENDING)
            return
        }
    }

    private fun List<ActivePref>.toPrefRows(
        existing: List<MyActiveEventPrefRow>,
        userId: String,
    ): List<MyActiveEventPrefRow> = map { pref ->
        existing.firstOrNull { it.eventId == pref.eventId && it.kind == pref.kind }
            ?: MyActiveEventPrefRow(userId = userId, eventId = pref.eventId, kind = pref.kind)
    }

    suspend fun removeEventFromMyActiveBoard(eventId: String) {
        val snapshot = _state.value
        val viewerId = snapshot.userId
        val event = (
            snapshot.unitEvents + snapshot.myActiveUnitEvents + snapshot.myActivePinnedEvents
            ).firstOrNull { it.id == eventId }
        if (
            event != null &&
            viewerId != null &&
            !canRemoveFromMyActive(viewerId, event.shiftLeadId, event.status, event.isCancelled)
        ) {
            showToast(MY_ACTIVE_REMOVE_LOCKED, StampTone.PENDING)
            return
        }
        val autoIds = snapshot.myActiveUnitEvents.map { it.id }.toSet()
        val error = YahpazAPI.removeEventFromMyActive(eventId, isAuto = eventId in autoIds)
        if (error != null) {
            showToast(error, StampTone.PENDING)
            return
        }
        unitEventReads.mayShow(unitEventReads.take())
        _state.update { current ->
            val left = prefsAfterRemoveFromMyActive(
                prefs = current.myActiveEventPrefs.map { ActivePref(it.eventId, it.kind) },
                eventId = eventId,
                isAuto = eventId in autoIds,
            )
            current.copy(myActiveEventPrefs = left.toPrefRows(current.myActiveEventPrefs, viewerId.orEmpty()))
        }
        refreshEventsInBackground()
        showToast(MY_ACTIVE_EVENT_DISMISSED, StampTone.DONE)
    }

    /**
     * The refusal when a chosen crew member is already on another live shift in these hours.
     * A failed lookup lets the save go on: the database refuses an overlap too.
     */
    private suspend fun crewOverlapRefusal(shiftId: String?, draft: ShiftDraft): String? {
        if (draft.isLegacy || !com.yahpz.domain.validateShiftDraft(draft).isEmpty) return null
        val shiftDate = normalizeReturnDate(draft.shiftDate) ?: return null
        val window = buildShiftWindow(shiftDate, draft.startTime, draft.endTime)
        val others = try {
            YahpazAPI.fetchCrewLiveShifts(draft.responderIds, shiftDate)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return null
        }
        val namesById = _state.value.assignableProfiles.associate { it.id to it.fullName }
        val crew = draft.responderIds.map { CrewMember(it, namesById[it] ?: it) }
        return findCrewOverlapMessage(window, crew, others, shiftId)
    }

    suspend fun createUnitShift(draft: ShiftDraft): String? {
        crewOverlapRefusal(null, draft)?.let { return it }
        YahpazAPI.createUnitShift(draft)?.let { return it }
        reloadUnitShifts()
        refreshOwnShifts()
        showToast(SHIFT_DRAFT_SAVED, StampTone.DONE)
        setTab(AppTab.UNIT_SHIFTS)
        return null
    }

    suspend fun updateUnitShift(shiftId: String, draft: ShiftDraft): String? {
        crewOverlapRefusal(shiftId, draft)?.let { return it }
        YahpazAPI.updateUnitShift(shiftId, draft)?.let { return it }
        reloadUnitShifts()
        refreshOwnShifts()
        showToast(SHIFT_DRAFT_SAVED, StampTone.DONE)
        closeTool()
        return null
    }

    /** Goes on when the person leaves the screen, so the device copy is dropped exactly when the server has the text. */
    suspend fun saveShiftBornReport(request: ShiftBornSaveRequest): ShiftBornSave = surviveNavigation(fillWriteMutex) {
        val eventId = request.context.eventId
        val result = YahpazAPI.saveShiftBornFill(
            eventId = eventId,
            expectedUpdatedAt = request.context.expectedUpdatedAt,
            draft = request.draft,
            complete = request.complete,
            reopen = request.reopen,
            savedShiftLeadId = request.context.draft.shiftLeadId,
        )
        if (result is ShiftBornSave.Ok) {
            ShiftBornDraftStore.clear(eventId)
            linkWaitingPhotos(eventId, request.photoLinks, MediaPlateOwner.Event(eventId))
            refreshAfterShiftBornSave()
        }
        result
    }

    /** The report's vehicles have rows now. Photos still in the phone's queue link themselves when they are sent. */
    private suspend fun linkWaitingPhotos(eventId: String, links: List<PendingMediaLink>, owner: MediaPlateOwner) {
        YahpazAPI.linkPendingMedia(eventId, links.filterNot { PhotoQueue.holds(it.mediaId) }, owner)
        PhotoQueue.sendSoon()
    }

    /** After the shared report saves: the inbox stamps and the shift cards both read it. */
    private fun refreshAfterShiftBornSave() {
        viewModelScope.launch { reloadEvents() }
        refreshOwnShifts()
        if (_state.value.canManageUnit) viewModelScope.launch { reloadUnitShifts() }
    }

    suspend fun saveShiftOdometer(shiftId: String, odometerStart: String, odometerEnd: String, unit: OdometerUnit): String? {
        YahpazAPI.saveShiftOdometer(shiftId, odometerStart, odometerEnd, unit)?.let { return it }
        showToast(com.yahpz.domain.SHIFT_ODOMETER_SAVED, StampTone.DONE)
        refreshOwnShifts()
        if (_state.value.canManageUnit) viewModelScope.launch { reloadUnitShifts() }
        return null
    }

    suspend fun autoSaveUnitShift(shiftId: String, draft: ShiftDraft): String? {
        crewOverlapRefusal(shiftId, draft)?.let { return it }
        val error = YahpazAPI.updateUnitShift(shiftId, draft)
        if (error == null) {
            reloadUnitShifts()
            refreshOwnShifts()
        }
        return error
    }

    fun flushShiftForm(shiftId: String, draft: ShiftDraft) {
        viewModelScope.launch {
            if (com.yahpz.domain.validateShiftDraft(draft).isEmpty && crewOverlapRefusal(shiftId, draft) == null) {
                val error = YahpazAPI.updateUnitShift(shiftId, draft)
                if (error == null) {
                    reloadUnitShifts()
                    refreshOwnShifts()
                }
            }
        }
    }

    private val currentShiftMutex = Mutex()
    private val fillWriteMutex = Mutex()
    private val fillWriteLedger = FillWriteLedger()

    /** Waits for a save still on its way out, so a report reopened right after leaving shows its last text. */
    suspend fun loadFill(eventId: String): FillLoad = fillWriteMutex.withLock {
        val load = YahpazAPI.fetchFillContext(eventId)
        if (load is FillLoad.Ready) fillWriteLedger.loaded(load.context.assignmentId, load.context.draft)
        load
    }

    fun isFillOnServer(assignmentId: String, draft: ResponderFillDraft): Boolean =
        fillWriteLedger.serverHas(assignmentId, draft)

    /** The person's own save. Returns the error to show, or null once the report is on the server. */
    suspend fun saveFill(request: FillSaveRequest): String? {
        val ticket = fillWriteLedger.takeTicket()
        val error = surviveNavigation(fillWriteMutex) { writeFill(request, ticket) }
        if (error == null) {
            viewModelScope.launch { reloadEvents() }
            // A lead's event page reads the unit's lists, not their own.
            if (_state.value.canManageUnit) viewModelScope.launch { reloadUnitEvents() }
        }
        return error
    }

    /** Every list shows the saved report at once; the reload that follows can be slow or fail. */
    private fun showOwnReportSaved(assignmentId: String, complete: Boolean) {
        val savedAt = Instant.now().toString()
        fun List<EventListItem>.saved() = map { it.withOwnReportSaved(assignmentId, complete, savedAt) }
        _state.update {
            it.copy(
                events = it.events.saved(),
                unitEvents = it.unitEvents.saved(),
                myActiveUnitEvents = it.myActiveUnitEvents.saved(),
                myActivePinnedEvents = it.myActivePinnedEvents.saved(),
            )
        }
    }

    /** Saves in the background when the text differs from the server's. True when something was written. */
    suspend fun autosaveFill(request: FillSaveRequest): Boolean {
        val ticket = fillWriteLedger.takeTicket()
        return surviveNavigation(fillWriteMutex) { writeFillIfChanged(request, ticket) }
    }

    fun flushFillDraft(request: FillSaveRequest) {
        val ticket = fillWriteLedger.takeTicket()
        viewModelScope.launch { fillWriteMutex.withLock { writeFillIfChanged(request, ticket) } }
    }

    private suspend fun writeFillIfChanged(request: FillSaveRequest, ticket: Long): Boolean {
        if (!fillWriteLedger.shouldWrite(request.fill.assignmentId, request.draft, ticket)) return false
        if (!validateResponderFillDraft(request.draft, FillMode.DRAFT).isEmpty) return false
        return writeFill(request, ticket) == null
    }

    private suspend fun writeFill(request: FillSaveRequest, ticket: Long): String? {
        val fill = request.fill
        val error = YahpazAPI.saveFill(
            context = fill,
            draft = request.draft,
            complete = request.complete,
            writePlates = fillWriteLedger.mustWritePlates(fill.assignmentId, request.draft.treatedPlates),
            unfinishedMediaDraftCount = request.unfinishedMediaCount,
        )
        if (error != null) {
            fillWriteLedger.failed(fill.assignmentId)
            return error
        }
        fillWriteLedger.saved(fill.assignmentId, request.draft, ticket, finished = request.complete)
        showOwnReportSaved(fill.assignmentId, request.complete)
        if (request.complete) {
            FillDraftStore.clear(fill.assignmentId)
        } else {
            FillDraftStore.clearSent(fill.assignmentId, request.draft)
        }
        linkWaitingPhotos(fill.eventId, request.photoLinks, MediaPlateOwner.Responder(fill.assignmentId))
        return null
    }

    suspend fun reloadFuelQuarter(year: Int, quarter: Int) {
        if (_state.value.userId == null || !_state.value.canAdmin) return
        _state.update {
            it.copy(
                fuelQuarterLoading = true,
                fuelQuarterFailed = false,
                fuelQuarterYear = year,
                fuelQuarterQuarter = quarter,
            )
        }
        try {
            val workbook = YahpazAPI.loadFuelQuarterWorkbook(year, quarter)
            _state.update {
                it.copy(fuelQuarter = workbook, fuelQuarterFailed = false)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            _state.update { it.copy(fuelQuarter = null, fuelQuarterFailed = true) }
        } finally {
            _state.update { it.copy(fuelQuarterLoading = false) }
        }
    }

    suspend fun setEventCancelled(eventId: String, isCancelled: Boolean): String? {
        canToggleEventCancelled(isCancelled, _state.value.canManageUnit)?.let { return it }
        YahpazAPI.setEventCancelled(eventId, isCancelled)?.let { return it }
        showSavedEvent(eventId)
        refreshEventsInBackground()
        showToast(eventCancelToast(isCancelled), StampTone.DONE)
        return null
    }

    fun dismissToast() {
        toastJob?.cancel()
        _state.update { it.copy(toast = null) }
    }

    fun showToast(text: String, tone: StampTone = StampTone.DONE) {
        _state.update { it.copy(toast = text, toastTone = tone) }
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            delay(TOAST_MS)
            _state.update { it.copy(toast = null) }
        }
    }

    suspend fun saveAvailability(status: AvailabilityStatus, availableFrom: String?): String? {
        val userId = _state.value.userId ?: return "יש להתחבר מחדש."
        YahpazAPI.saveAvailability(userId, status, availableFrom)?.let { return it }
        _state.update { current ->
            current.copy(
                profile = current.profile?.copy(
                    availability = status,
                    availableFrom = if (status == AvailabilityStatus.AVAILABLE) {
                        null
                    } else {
                        availableFrom?.let { normalizeReturnDate(it) ?: it }
                    },
                ),
            )
        }
        showToast("הזמינות עודכנה.", StampTone.DONE)
        return null
    }

    suspend fun completePasswordChange(password: String): String? {
        YahpazAPI.updatePassword(password)?.let { return it }
        _state.update {
            it.copy(
                mustChangePassword = false,
                profile = it.profile?.copy(mustChangePassword = false),
            )
        }
        showToast("הסיסמה עודכנה.", StampTone.DONE)
        return null
    }

    private suspend fun applySession(userId: String) {
        try {
            val (profile, roles) = YahpazAPI.loadProfile()
            val preview = parseRolePreviewRole(ViewAsStore.rolePreviewRaw())
            val visible = effectiveRoles(roles, preview)
            val impersonation = ViewAsStore.readImpersonation()
            _state.update {
                it.copy(
                    userId = userId,
                    sessionOffline = false,
                    profile = profile,
                    actualRoles = roles,
                    roles = visible,
                    impersonating = impersonation != null,
                    impersonationName = impersonation?.targetFullName,
                    impersonationCallsign = impersonation?.targetCallsign,
                    previewRole = preview?.raw,
                    tab = AppTab.TODAY,
                    openEventId = null,
                    toolsDestination = ToolsDestination.HUB,
                    mustChangePassword = profile.mustChangePassword,
                    vehiclesLoading = true,
                    vehiclesFailed = false,
                    fillEventId = null,
                    fillShiftBorn = false,
                    liveShiftScreenId = null,
                    unitEventsQuery = "",
                    currentShift = null,
                    showOlderUnitEvents = false,
                    showShiftEvents = false,
                )
            }
            coroutineScope {
                launch { reloadEvents() }
                launch { reloadShifts() }
                launch { reloadVehicles() }
                launch { signing.start(userId) }
            }
            maybeOpenPersonalVehiclePrompt()
            CrashReports.signedIn(userId)
            PhotoQueue.sendSoon()
            // Secondary surfaces load in the background so boot is not blocked on them.
            viewModelScope.launch { reloadContacts() }
            viewModelScope.launch { reloadCurrentShift() }
            if (managesUnit(visible)) {
                viewModelScope.launch { reloadUnitEvents() }
                viewModelScope.launch { reloadUnitShifts() }
                viewModelScope.launch { reloadLookups() }
            }
            if (isAdmin(visible)) viewModelScope.launch { reloadAdminUsers() }
            reportAndroidSessionIfDue()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            when (sessionRestoreOutcome(hasSession = true, failure = YahpazAPI.sessionLoadFailure(error))) {
                SessionRestoreOutcome.KEEP_SIGNED_IN_OFFLINE -> keepSignedInOffline(userId)
                else -> signOutLocally()
            }
            throw error
        }
    }

    private fun keepSignedInOffline(userId: String) {
        _state.update { it.copy(userId = userId, sessionOffline = true) }
    }

    private fun signOutLocally() {
        signing.stop()
        _state.update {
            it.copy(
                userId = null,
                profile = null,
                sessionOffline = false,
                vehicles = emptyList(),
                vehiclesFailed = false,
                vehiclesLoading = false,
            )
        }
    }

    private var retrySessionJob: Job? = null
    private var navigationToRestoreOnRetry: Map<String, String>? = null

    fun retrySession() {
        val id = _state.value.userId ?: return
        if (retrySessionJob?.isActive == true) return
        retrySessionJob = viewModelScope.launch { applySessionAfterRetry(id) }
    }

    private suspend fun applySessionAfterRetry(userId: String) {
        try {
            applySession(userId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // applySession already set the offline or signed-out state.
            return
        }
        val saved = navigationToRestoreOnRetry ?: return
        navigationToRestoreOnRetry = null
        restoreNavigation(saved)
    }

    private suspend fun reportAndroidSessionIfDue() {
        if (YahpazAPI.sessionUserId() == null) return
        val now = System.currentTimeMillis()
        if (!shouldReportAndroidSession(lastAndroidReportAtMs, now)) return
        val params = androidSessionRpcParams(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        runCatching { YahpazAPI.reportAndroidSession(params.versionCode, params.versionName) }
            .onSuccess { lastAndroidReportAtMs = now }
    }
}

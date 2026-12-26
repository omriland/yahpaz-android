package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yahpz.domain.CommitTreatedPlateResult
import com.yahpz.domain.EventStatus
import com.yahpz.domain.FillBackAction
import com.yahpz.domain.FillMode
import com.yahpz.domain.MediaPlateOwner
import com.yahpz.domain.PendingMediaLink
import com.yahpz.domain.PlateType
import com.yahpz.domain.SHIFT_BORN_COMPLETE_FORM_ERROR
import com.yahpz.domain.SHIFT_BORN_FILL_TITLE
import com.yahpz.domain.SHIFT_BORN_REOPENED
import com.yahpz.domain.STALE_SAVE_MESSAGE
import com.yahpz.domain.SettledPendingPlate
import com.yahpz.domain.ShiftBornFillDraft
import com.yahpz.domain.ShiftBornFillErrors
import com.yahpz.domain.ShiftBornStash
import com.yahpz.domain.ShiftLeadOption
import com.yahpz.domain.StampTone
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.applyTreatedPlateLookup
import com.yahpz.domain.canReopenShiftBornEvent
import com.yahpz.domain.cleanPlateInput
import com.yahpz.domain.commitTreatedPlate
import com.yahpz.domain.decideFillBack
import com.yahpz.domain.followServerLeadWhenUntouched
import com.yahpz.domain.lastSavedByLabel
import com.yahpz.domain.leftoverEventMediaError
import com.yahpz.domain.loadFailedMessage
import com.yahpz.domain.plateDigits
import com.yahpz.domain.resolveShiftBornStash
import com.yahpz.domain.settleTreatedPlatePending
import com.yahpz.domain.shiftBornCompleteErrors
import com.yahpz.domain.shiftBornFillAccess
import com.yahpz.domain.shiftBornMediaWritable
import com.yahpz.domain.skippedPhotoDigits
import com.yahpz.domain.unlinkedPhotosNote
import com.yahpz.domain.vehiclePhotosPrompt
import com.yahpz.domain.withPendingPhotoLinks
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private enum class ShiftBornLoad { LOADING, READY, NOT_FOUND, FAILED }

private const val STASH_DEBOUNCE_MS = 400L
private const val LOOKUP_BEFORE_FINISH_MS = 3_000L

/** The version the text on screen was typed over. */
private data class ShiftBornBase(val updatedAt: String?, val shiftLeadId: String)

/**
 * The crew's shared report for a shift-born event. Port of web `ShiftBornFillPage`:
 * no plate, odometer, route, end time or KM, ever.
 */
@Composable
fun ShiftBornFillScreen(eventId: String, app: AppModel) {
    val ui by app.state.collectAsState()
    val scope = rememberCoroutineScope()
    var load by remember(eventId) { mutableStateOf(ShiftBornLoad.LOADING) }
    var loadError by remember(eventId) { mutableStateOf("") }
    var context by remember(eventId) { mutableStateOf<ShiftBornFillContext?>(null) }
    var draft by remember(eventId) { mutableStateOf(ShiftBornFillDraft()) }
    var base by remember(eventId) { mutableStateOf(ShiftBornBase(null, "")) }
    var leads by remember(eventId) { mutableStateOf<List<ShiftLeadOption>>(emptyList()) }
    var errors by remember(eventId) { mutableStateOf(ShiftBornFillErrors()) }
    var formError by remember(eventId) { mutableStateOf<String?>(null) }
    var conflict by remember(eventId) { mutableStateOf(false) }
    var restoredFromDevice by remember(eventId) { mutableStateOf(false) }
    var reopened by remember(eventId) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var completing by remember { mutableStateOf(false) }
    var platePending by rememberSaveable(eventId) { mutableStateOf("") }
    var platePendingType by rememberSaveable(eventId) { mutableStateOf(PlateType.DEFAULT) }
    var plateError by remember(eventId) { mutableStateOf<String?>(null) }
    var plateScanOpen by remember { mutableStateOf(false) }
    var pane by rememberSaveable(eventId) { mutableStateOf(ReportPane.DOCS) }
    var unfinishedMediaDrafts by remember(eventId) { mutableIntStateOf(0) }
    var dropUnfinishedTick by remember(eventId) { mutableIntStateOf(0) }
    // Photos linked to form vehicles with no saved row yet; linked once the report saves them.
    var pendingMediaLinks by remember(eventId) { mutableStateOf<List<PendingMediaLink>>(emptyList()) }
    var vehiclesSavedTick by remember(eventId) { mutableIntStateOf(0) }
    var mediaError by remember(eventId) { mutableStateOf<String?>(null) }
    var missingPhotoPlates by remember(eventId) { mutableStateOf<List<TreatedPlate>>(emptyList()) }
    var unlinkedPhotoNote by remember(eventId) { mutableStateOf<String?>(null) }
    var pendingPhotoSaveComplete by remember(eventId) { mutableStateOf<Boolean?>(null) }
    // Vehicles the user chose to save without a photo; a vehicle added later is still asked about.
    var photoSkippedDigits by remember(eventId) { mutableStateOf<Set<String>>(emptySet()) }
    var now by remember { mutableStateOf(Instant.now()) }

    fun showLoaded(next: ShiftBornFillContext) {
        val stash = ShiftBornDraftStore.read(eventId, System.currentTimeMillis())
        val resolved = resolveShiftBornStash(next.draft, next.expectedUpdatedAt, stash)
        context = next
        draft = resolved.draft
        restoredFromDevice = resolved.restored
        conflict = resolved.serverMovedOn
        base = ShiftBornBase(
            updatedAt = if (resolved.serverMovedOn) stash?.baseUpdatedAt else next.expectedUpdatedAt,
            shiftLeadId = next.draft.shiftLeadId,
        )
        load = ShiftBornLoad.READY
    }

    suspend fun fetch() {
        load = ShiftBornLoad.LOADING
        try {
            val next = YahpazAPI.fetchShiftBornFillContext(eventId)
            if (next == null) load = ShiftBornLoad.NOT_FOUND else showLoaded(next)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            loadError = loadFailedMessage("הדיווח", error.isNetworkFailure())
            load = ShiftBornLoad.FAILED
        }
    }

    LaunchedEffect(eventId) { fetch() }
    LaunchedEffect(eventId) {
        // Without the list the report still works; the אחמ״ש is then only shown.
        leads = runCatching { YahpazAPI.fetchShiftLeadProfiles() }.getOrDefault(emptyList())
            .map { person -> ShiftLeadOption(person.id, PersonName(person.fullName, person.callsign).display.orEmpty()) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MS)
            now = Instant.now()
        }
    }

    val ctx = context
    val canManage = ui.canManageUnit
    val onCrew = ctx != null && ui.userId in ctx.responderIds
    val eventDone = ctx?.status == EventStatus.DONE
    val access = ctx?.let { shiftBornFillAccess(canManage, onCrew, eventDone, it.crewWindow, now) }
    val readOnly = access == null || (access.readOnly && !reopened)
    val canReopen = ctx != null && !reopened &&
        canReopenShiftBornEvent(canManage, onCrew, eventDone, ctx.isCancelled, ctx.crewWindow, now)

    fun keepOnDevice() {
        val loaded = context ?: return
        if (readOnly) return
        if (draft == loaded.draft) {
            ShiftBornDraftStore.clear(eventId)
        } else {
            val stash = ShiftBornStash(draft, base.updatedAt, base.shiftLeadId)
            ShiftBornDraftStore.stash(eventId, stash, System.currentTimeMillis())
        }
    }
    val keepLatestOnDevice by rememberUpdatedState(::keepOnDevice)

    LaunchedEffect(draft, ctx?.draft) {
        delay(STASH_DEBOUNCE_MS)
        keepLatestOnDevice()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { keepLatestOnDevice() }
    DisposableEffect(eventId) { onDispose { keepLatestOnDevice() } }

    fun edit(next: ShiftBornFillDraft, clear: (ShiftBornFillErrors) -> ShiftBornFillErrors = { it }) {
        draft = next
        errors = clear(errors)
        formError = null
    }

    suspend fun applyVehicleLookup(plate: TreatedPlate) {
        val hit = lookUpTreatedPlate(plate) ?: return
        draft = draft.copy(
            treatedPlates = applyTreatedPlateLookup(draft.treatedPlates, plateDigits(plate.plateNumber), hit),
        )
    }

    fun addPlate(number: String, type: PlateType) {
        when (val result = commitTreatedPlate(number, draft.treatedPlates, type)) {
            is CommitTreatedPlateResult.Error -> plateError = result.message
            is CommitTreatedPlateResult.Ok -> {
                edit(draft.copy(treatedPlates = result.plates))
                platePending = ""
                plateError = null
                scope.launch { applyVehicleLookup(result.plate) }
            }
        }
    }

    /** A full number left in the field when finishing is added; a partial one stops the save. */
    suspend fun settlePendingPlate(): Boolean {
        when (val settled = settleTreatedPlatePending(platePending, draft.treatedPlates, platePendingType)) {
            is SettledPendingPlate.Error -> {
                plateError = settled.message
                pane = ReportPane.DOCS
                app.showToast(settled.message, StampTone.PENDING)
                return false
            }
            is SettledPendingPlate.Ok -> {
                platePending = ""
                draft = draft.copy(treatedPlates = settled.plates)
                settled.committed?.let { added ->
                    withTimeoutOrNull(LOOKUP_BEFORE_FINISH_MS) { applyVehicleLookup(added) }
                }
                return true
            }
        }
    }

    fun showSaved(saved: ShiftBornFillDraft, updatedAt: String) {
        val loaded = context ?: return
        val reopenedToDraft = reopened
        context = loaded.copy(
            draft = saved,
            expectedUpdatedAt = updatedAt,
            status = if (reopenedToDraft) EventStatus.IN_PROGRESS else loaded.status,
            shiftLeadLabel = leads.firstOrNull { it.id == saved.shiftLeadId }?.label ?: loaded.shiftLeadLabel,
        )
        base = ShiftBornBase(updatedAt, saved.shiftLeadId)
        conflict = false
        reopened = false
        restoredFromDevice = false
        vehiclesSavedTick += 1
    }

    /** Someone saved first: keeps what was typed and takes their version, so a deliberate second save wins. */
    suspend fun takeNewerVersion() {
        val next = runCatching { YahpazAPI.fetchShiftBornFillContext(eventId) }.getOrNull() ?: return
        draft = followServerLeadWhenUntouched(draft, base.shiftLeadId, next.draft.shiftLeadId)
        base = base.copy(shiftLeadId = next.draft.shiftLeadId)
        context = next
        conflict = true
    }

    suspend fun persist(complete: Boolean): Boolean {
        val loaded = context ?: return false
        val sent = draft
        val request = ShiftBornSaveRequest(loaded, sent, complete, reopened, pendingMediaLinks)
        return when (val result = app.saveShiftBornReport(request)) {
            is ShiftBornSave.Ok -> {
                showSaved(sent, result.updatedAt)
                true
            }
            is ShiftBornSave.Failed -> {
                formError = result.message
                app.showToast(result.message, StampTone.PENDING)
                if (result.message == STALE_SAVE_MESSAGE) takeNewerVersion()
                false
            }
        }
    }

    /** Opens the "no photo for these vehicles" question when one is due. */
    suspend fun asksAboutPhotos(complete: Boolean): Boolean {
        val covered = withPendingPhotoLinks(
            withContext(Dispatchers.IO) { YahpazAPI.fetchEventPhotoCoverage(eventId) },
            pendingMediaLinks,
        )
        val missing = vehiclePhotosPrompt(draft.treatedPlates, covered, photoSkippedDigits)
        if (missing.isEmpty()) return false
        unlinkedPhotoNote = unlinkedPhotosNote(
            withContext(Dispatchers.IO) { YahpazAPI.fetchUnlinkedOwnPhotoCount(eventId, ui.userId) },
        )
        missingPhotoPlates = missing
        pendingPhotoSaveComplete = complete
        return true
    }

    fun onSave() {
        if (saving || completing) return
        saving = true
        scope.launch {
            try {
                if (!asksAboutPhotos(complete = false) && persist(complete = false)) app.showToast("הטיוטה נשמרה")
            } finally {
                saving = false
            }
        }
    }

    /** Opens a finished event again. It takes effect at once, together with what is on the screen. */
    fun onReopen() {
        if (saving || completing) return
        saving = true
        reopened = true
        scope.launch {
            try {
                if (persist(complete = false)) app.showToast(SHIFT_BORN_REOPENED) else reopened = false
            } finally {
                saving = false
            }
        }
    }

    /** Shows what is missing. True when the report can be finished. */
    fun passesCompletionCheck(cancelled: Boolean): Boolean {
        errors = shiftBornCompleteErrors(draft, cancelled)
        if (!errors.isEmpty) {
            pane = ReportPane.DOCS
            app.showToast(SHIFT_BORN_COMPLETE_FORM_ERROR, StampTone.PENDING)
            return false
        }
        val leftover = leftoverEventMediaError(unfinishedMediaDrafts, FillMode.COMPLETE) ?: return true
        mediaError = leftover
        pane = ReportPane.MEDIA
        app.showToast(leftover, StampTone.PENDING)
        return false
    }

    fun onComplete() {
        val loaded = context ?: return
        if (saving || completing) return
        completing = true
        scope.launch {
            try {
                if (!settlePendingPlate() || !passesCompletionCheck(loaded.isCancelled)) return@launch
                if (asksAboutPhotos(complete = true)) return@launch
                if (persist(complete = true)) {
                    app.showToast("הדיווח הושלם")
                    app.closeFill()
                }
            } finally {
                completing = false
            }
        }
    }

    fun onBack() {
        when (decideFillBack(pane == ReportPane.MEDIA, unfinishedMediaDrafts)) {
            FillBackAction.DROP_UNFINISHED_PHOTO -> dropUnfinishedTick += 1
            FillBackAction.SHOW_DOCS -> pane = ReportPane.DOCS
            FillBackAction.LEAVE -> app.closeFill()
        }
    }

    BackHandler { onBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldTheme.page),
    ) {
        ScreenBar(title = SHIFT_BORN_FILL_TITLE, sub = lastSavedByLabel(ctx?.lastSavedName) ?: ctx?.eventTypeName, onBack = { onBack() })
        when (load) {
            ShiftBornLoad.LOADING -> LoadingBlock("טוען את הדיווח…", Modifier.padding(16.dp))
            ShiftBornLoad.NOT_FOUND -> EmptyState(
                title = FILL_NOT_FOUND_TITLE,
                modifier = Modifier.padding(16.dp),
                actionTitle = "חזרה",
                onAction = { app.closeFill() },
            )
            ShiftBornLoad.FAILED -> EmptyState(
                title = loadError,
                modifier = Modifier.padding(16.dp),
                actionTitle = "ניסיון נוסף",
                onAction = { scope.launch { fetch() } },
            )
            ShiftBornLoad.READY -> if (ctx != null) {
                ReportPanes(
                    sideBySide = currentAdaptiveLayout().reportSideBySide,
                    pane = pane,
                    onPaneChange = { pane = it },
                    docs = {
                        ShiftBornDocs(
                            state = ShiftBornDocsState(
                                context = ctx,
                                draft = draft,
                                leads = leads,
                                errors = errors,
                                formError = formError,
                                notice = access?.notice?.takeIf { readOnly },
                                readOnly = readOnly,
                                canReopen = canReopen,
                                conflict = conflict,
                                restoredFromDevice = restoredFromDevice,
                                platePending = platePending,
                                platePendingType = platePendingType,
                                plateError = plateError,
                                saving = saving,
                                completing = completing,
                                now = now,
                            ),
                            actions = ShiftBornDocsActions(
                                edit = ::edit,
                                changePendingPlate = { value ->
                                    platePending = cleanPlateInput(platePendingType, value)
                                    plateError = null
                                },
                                changePlateType = { type ->
                                    platePendingType = type
                                    platePending = cleanPlateInput(type, platePending)
                                    plateError = null
                                },
                                addPlate = { addPlate(platePending, platePendingType) },
                                scanPlate = { plateScanOpen = true },
                                reopen = ::onReopen,
                                save = ::onSave,
                                complete = ::onComplete,
                            ),
                        )
                    },
                    media = {
                        FillMediaTab(
                            eventId = ctx.eventId,
                            viewerId = ui.userId,
                            canWrite = shiftBornMediaWritable(canManage, onCrew, ctx.isCancelled, ctx.crewWindow, now),
                            leftoverError = mediaError,
                            modifier = Modifier.fillMaxSize(),
                            dropUnfinishedTick = dropUnfinishedTick,
                            formVehicles = draft.treatedPlates,
                            plateOwner = MediaPlateOwner.Event(ctx.eventId),
                            vehiclesSavedTick = vehiclesSavedTick,
                            onPendingLinksChange = { pendingMediaLinks = it },
                            onUnfinishedChange = {
                                unfinishedMediaDrafts = it
                                if (it == 0) mediaError = null
                            },
                            onToast = { text, tone -> app.showToast(text, tone) },
                        )
                    },
                )
            }
        }
    }

    if (missingPhotoPlates.isNotEmpty()) {
        VehiclePhotosPromptSheet(
            plates = missingPhotoPlates,
            note = unlinkedPhotoNote,
            onBack = {
                missingPhotoPlates = emptyList()
                pendingPhotoSaveComplete = null
            },
            onProceed = {
                val complete = pendingPhotoSaveComplete
                photoSkippedDigits = photoSkippedDigits + skippedPhotoDigits(missingPhotoPlates)
                missingPhotoPlates = emptyList()
                pendingPhotoSaveComplete = null
                when (complete) {
                    true -> onComplete()
                    false -> onSave()
                    null -> Unit
                }
            },
        )
    }

    if (plateScanOpen) {
        ExperimentalPlateScanDialog(
            onDismiss = { plateScanOpen = false },
            onPlateScanned = { digits ->
                plateScanOpen = false
                addPlate(digits, PlateType.YELLOW)
            },
        )
    }
}

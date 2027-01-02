package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yahpz.domain.CommitTreatedPlateResult
import com.yahpz.domain.FILL_CANCELLED_NOTE
import com.yahpz.domain.FillBackAction
import com.yahpz.domain.FillMode
import com.yahpz.domain.MediaPlateOwner
import com.yahpz.domain.NO_LINKED_VEHICLE_FILL_HINT
import com.yahpz.domain.OdometerUnit
import com.yahpz.domain.ParticipationStatus
import com.yahpz.domain.PendingMediaLink
import com.yahpz.domain.PlateType
import com.yahpz.domain.ResponderFillDraft
import com.yahpz.domain.ResponderFillErrors
import com.yahpz.domain.SettledPendingPlate
import com.yahpz.domain.StampTone
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.applyTreatedPlateLookup
import com.yahpz.domain.cleanPlateInput
import com.yahpz.domain.commitTreatedPlate
import com.yahpz.domain.decideFillBack
import com.yahpz.domain.digitsOnly
import com.yahpz.domain.fillDraftSavedLabel
import com.yahpz.domain.formatDate
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.formatNumber
import com.yahpz.domain.isFillReadOnly
import com.yahpz.domain.leadKmPendingNote
import com.yahpz.domain.loadFailedMessage
import com.yahpz.domain.logEditDeadline
import com.yahpz.domain.mineParticipationStamp
import com.yahpz.domain.odometerFieldLabel
import com.yahpz.domain.odometerRangeError
import com.yahpz.domain.odometerTripLabel
import com.yahpz.domain.plateDigits
import com.yahpz.domain.removeTreatedPlate
import com.yahpz.domain.setTreatedPlateLeftWhere
import com.yahpz.domain.settleTreatedPlatePending
import com.yahpz.domain.shouldPreferStashedFillDraft
import com.yahpz.domain.skippedPhotoDigits
import com.yahpz.domain.treatmentDetailCounter
import com.yahpz.domain.unlinkedPhotosNote
import com.yahpz.domain.validateResponderFillDraft
import com.yahpz.domain.vehiclePhotosPrompt
import com.yahpz.domain.withPendingPhotoLinks
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The event is gone or the viewer is not on it; nothing a retry would fix. */
internal const val FILL_NOT_FOUND_TITLE = "אין לך הרשאה לצפות באירוע זה או שהאירוע אינו קיים."

/** Long enough to not save on every keystroke, short enough to survive a kill. */
private const val FILL_SAVE_DEBOUNCE_MS = 600L

/** The plate registry can be slow; a report being finished does not wait for it longer than this. */
private const val LOOKUP_BEFORE_FINISH_MS = 3_000L
internal const val REPORT_SAVED_AND_SENT = "הדיווח שלך נשמר ונשלח"
private const val EDIT_WINDOW_CHECK_MS = 30_000L

@Composable
fun FillScreen(eventId: String, app: AppModel) {
    val ui by app.state.collectAsState()
    val scope = rememberCoroutineScope()
    var context by remember { mutableStateOf<FillContext?>(null) }
    var draft by remember { mutableStateOf(ResponderFillDraft()) }
    var errors by remember { mutableStateOf(ResponderFillErrors()) }
    var formError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var notAssigned by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf("") }
    var savingDraft by remember { mutableStateOf(false) }
    var completing by remember { mutableStateOf(false) }
    var pane by rememberSaveable { mutableStateOf(ReportPane.DOCS) }
    var unfinishedMediaDrafts by remember { mutableIntStateOf(0) }
    var dropUnfinishedTick by remember { mutableIntStateOf(0) }
    // Photos linked to form vehicles with no saved row yet; linked once the report saves them.
    var pendingMediaLinks by remember { mutableStateOf<List<PendingMediaLink>>(emptyList()) }
    var vehiclesSavedTick by remember { mutableIntStateOf(0) }
    var plateScanOpen by remember { mutableStateOf(false) }
    var localSavedAt by remember { mutableLongStateOf(0L) }
    var restoredFromDevice by remember { mutableStateOf(false) }
    // Vehicles the responder chose to save without a photo; a vehicle added later is still asked about.
    var photoSkippedDigits by remember { mutableStateOf<Set<String>>(emptySet()) }
    var missingPhotoPlates by remember { mutableStateOf<List<TreatedPlate>>(emptyList()) }
    var unlinkedPhotoNote by remember { mutableStateOf<String?>(null) }
    var pendingPhotoSaveComplete by remember { mutableStateOf<Boolean?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }

    fun isReadOnly(fill: FillContext): Boolean =
        isFillReadOnly(fill.participationStatus, fill.eventStatus, fill.finalizedAt, fill.isCancelled, now)

    /** A finished report still inside its 12 hours. It changes only when the person presses save. */
    fun isCorrectingFinished(fill: FillContext): Boolean =
        fill.participationStatus == ParticipationStatus.DONE && !isReadOnly(fill)

    suspend fun applyVehicleLookup(plate: TreatedPlate) {
        val hit = lookUpTreatedPlate(plate) ?: return
        draft = draft.copy(
            treatedPlates = applyTreatedPlateLookup(draft.treatedPlates, plateDigits(plate.plateNumber), hit),
        )
    }

    fun addPlate(number: String, type: PlateType) {
        when (val result = commitTreatedPlate(number, draft.treatedPlates, type)) {
            is CommitTreatedPlateResult.Error -> errors = errors.copy(treatedPlates = result.message)
            is CommitTreatedPlateResult.Ok -> {
                draft = draft.copy(treatedPlates = result.plates, treatedPlatePending = "")
                errors = errors.copy(treatedPlates = null)
                scope.launch { applyVehicleLookup(result.plate) }
            }
        }
    }

    /** A full number left in the field when finishing is added; a partial one stops the save. */
    suspend fun settlePendingPlate(): Boolean {
        when (
            val settled = settleTreatedPlatePending(
                draft.treatedPlatePending,
                draft.treatedPlates,
                draft.treatedPlatePendingType,
            )
        ) {
            is SettledPendingPlate.Error -> {
                errors = errors.copy(treatedPlates = settled.message)
                // The save can come from the photos, where the vehicle's number is not on the screen.
                pane = ReportPane.DOCS
                app.showToast(settled.message, StampTone.PENDING)
                return false
            }
            is SettledPendingPlate.Ok -> {
                draft = draft.copy(treatedPlates = settled.plates, treatedPlatePending = "")
                settled.committed?.let { added ->
                    withTimeoutOrNull(LOOKUP_BEFORE_FINISH_MS) { applyVehicleLookup(added) }
                }
                return true
            }
        }
    }

    val latestDraft by rememberUpdatedState(draft)
    val latestContext by rememberUpdatedState(context)

    fun saveRequest(fill: FillContext, complete: Boolean) = FillSaveRequest(
        fill = fill,
        draft = latestDraft,
        complete = complete,
        unfinishedMediaCount = unfinishedMediaDrafts,
        photoLinks = pendingMediaLinks,
    )

    fun persistLocalDraft() {
        val fill = latestContext ?: return
        if (isReadOnly(fill)) return
        // A copy of text the server already has would come back later, on top of someone's newer edit.
        if (app.isFillOnServer(fill.assignmentId, latestDraft)) {
            FillDraftStore.clear(fill.assignmentId)
            return
        }
        localSavedAt = System.currentTimeMillis()
        FillDraftStore.stash(fill.assignmentId, latestDraft, localSavedAt)
    }

    /** Keeps the text on the phone, and sends it when it differs from what the server has. */
    fun keepText() {
        persistLocalDraft()
        val fill = latestContext ?: return
        if (!isReadOnly(fill) && !isCorrectingFinished(fill)) {
            app.flushFillDraft(saveRequest(fill, complete = false))
        }
    }

    /** Opens the "no photo for these vehicles" question when one is due. */
    suspend fun asksAboutPhotos(fill: FillContext, complete: Boolean): Boolean {
        val covered = withPendingPhotoLinks(
            withContext(Dispatchers.IO) { YahpazAPI.fetchEventPhotoCoverage(fill.eventId) },
            pendingMediaLinks,
        )
        val missing = vehiclePhotosPrompt(draft.treatedPlates, covered, photoSkippedDigits)
        if (missing.isEmpty()) return false
        unlinkedPhotoNote = unlinkedPhotosNote(
            withContext(Dispatchers.IO) { YahpazAPI.fetchUnlinkedOwnPhotoCount(fill.eventId, ui.userId) },
        )
        missingPhotoPlates = missing
        pendingPhotoSaveComplete = complete
        return true
    }

    suspend fun save(fill: FillContext, complete: Boolean) {
        formError = null
        if (complete && !settlePendingPlate()) return
        errors = validateResponderFillDraft(
            draft,
            if (complete) FillMode.COMPLETE else FillMode.DRAFT,
            fill.vehicles.map { it.plate },
            fill.totalKm,
            unfinishedMediaDrafts,
            fill.isCancelled,
        )
        if (!errors.isEmpty) {
            pane = if (errors.eventMedia != null) ReportPane.MEDIA else ReportPane.DOCS
            errors.firstMessage?.let { app.showToast(it, StampTone.PENDING) }
            return
        }
        if (asksAboutPhotos(fill, complete)) return
        val correctedFinished = isCorrectingFinished(fill)
        val error = app.saveFill(saveRequest(fill, complete))
        if (error != null) {
            formError = error
            app.showToast(error, StampTone.PENDING)
            return
        }
        app.showToast(
            when {
                correctedFinished -> "העדכון נשמר"
                complete -> REPORT_SAVED_AND_SENT
                else -> "הטיוטה נשמרה"
            },
        )
        app.closeFill()
    }

    fun startSave(fill: FillContext, complete: Boolean) {
        if (completing || savingDraft) return
        if (complete) completing = true else savingDraft = true
        scope.launch {
            try {
                save(fill, complete)
            } finally {
                completing = false
                savingDraft = false
            }
        }
    }

    fun onFillBack() {
        when (decideFillBack(pane == ReportPane.MEDIA, unfinishedMediaDrafts)) {
            FillBackAction.DROP_UNFINISHED_PHOTO -> dropUnfinishedTick += 1
            FillBackAction.SHOW_DOCS -> pane = ReportPane.DOCS
            FillBackAction.LEAVE -> app.closeFill()
        }
    }

    fun showLoaded(next: FillContext) {
        context = next
        val openedAt = System.currentTimeMillis()
        val live = FillDraftStore.live(next.assignmentId)
        val stashed = FillDraftStore.read(next.assignmentId, openedAt)
        val kept = live ?: stashed?.draft?.takeIf {
            shouldPreferStashedFillDraft(it, stashed.savedAt, next.draft, openedAt)
        }
        restoredFromDevice = kept != null && kept != next.draft
        draft = kept ?: next.draft
        localSavedAt = stashed?.savedAt ?: 0L
    }

    suspend fun load() {
        loading = true
        failed = false
        notAssigned = false
        try {
            when (val load = app.loadFill(eventId)) {
                // Safety net behind AppModel.openFill: never a per-responder fill for a shift-born event.
                FillLoad.ShiftBorn -> {
                    app.openShiftBornFill(eventId)
                    return
                }
                FillLoad.NotAssigned -> notAssigned = true
                is FillLoad.Ready -> showLoaded(load.context)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            loadError = loadFailedMessage("הדיווח", error.isNetworkFailure())
            failed = true
        }
        loading = false
    }

    LaunchedEffect(eventId) { load() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(EDIT_WINDOW_CHECK_MS)
            now = Instant.now()
        }
    }

    LaunchedEffect(draft, context?.assignmentId) {
        val fill = context ?: return@LaunchedEffect
        if (isReadOnly(fill)) return@LaunchedEffect
        if (!app.isFillOnServer(fill.assignmentId, draft)) FillDraftStore.rememberLive(fill.assignmentId, draft)
        delay(FILL_SAVE_DEBOUNCE_MS)
        persistLocalDraft()
        if (isCorrectingFinished(fill)) return@LaunchedEffect
        // Runs apart from this effect, so the next keystroke cannot stop a save halfway.
        scope.launch {
            if (app.autosaveFill(saveRequest(fill, complete = false))) vehiclesSavedTick += 1
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context?.assignmentId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) keepText()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            keepText()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler { onFillBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldTheme.page),
    ) {
        val fill = context
        ScreenBar(title = fillTitle(fill), sub = fill?.let(::fillSubtitle), onBack = { onFillBack() })
        when {
            loading -> LoadingBlock("טוען את הדיווח…", Modifier.padding(16.dp))
            notAssigned -> EmptyState(
                title = FILL_NOT_FOUND_TITLE,
                modifier = Modifier.padding(16.dp),
                actionTitle = "חזרה",
                onAction = { app.closeFill() },
            )
            failed || fill == null -> EmptyState(
                title = loadError.ifEmpty { loadFailedMessage("הדיווח", network = true) },
                modifier = Modifier.padding(16.dp),
                actionTitle = "ניסיון נוסף",
                onAction = { scope.launch { load() } },
            )
            else -> {
                val docsState = FillDocsState(
                    fill = fill,
                    draft = draft,
                    errors = errors,
                    formError = formError,
                    readOnly = isReadOnly(fill),
                    correctingFinished = isCorrectingFinished(fill),
                    restoredFromDevice = restoredFromDevice,
                    savedLine = savedCaption(localSavedAt, isCorrectingFinished(fill)),
                    completing = completing,
                    savingDraft = savingDraft,
                )
                ReportPanes(
                    sideBySide = currentAdaptiveLayout().reportSideBySide,
                    pane = pane,
                    onPaneChange = { pane = it },
                    docs = {
                        FillDocs(
                            state = docsState,
                            onDraftChange = { draft = it },
                            onAddPlate = { addPlate(draft.treatedPlatePending, draft.treatedPlatePendingType) },
                            onScanPlate = { plateScanOpen = true },
                            onSave = { complete -> startSave(fill, complete) },
                            footer = { EnrichmentsButton(fill.eventId, ui.userId, onToast = { text, tone -> app.showToast(text, tone) }) },
                        )
                    },
                    mediaDock = { FillDock(docsState, onSave = { complete -> startSave(fill, complete) }) },
                    media = {
                        FillMediaTab(
                            eventId = fill.eventId,
                            viewerId = ui.userId,
                            canWrite = !fill.isCancelled,
                            leftoverError = errors.eventMedia,
                            modifier = Modifier.fillMaxSize(),
                            dropUnfinishedTick = dropUnfinishedTick,
                            formVehicles = draft.treatedPlates,
                            plateOwner = MediaPlateOwner.Responder(fill.assignmentId),
                            vehiclesSavedTick = vehiclesSavedTick,
                            onPendingLinksChange = { pendingMediaLinks = it },
                            onUnfinishedChange = { unfinishedMediaDrafts = it },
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
                val fill = context
                val complete = pendingPhotoSaveComplete
                photoSkippedDigits = photoSkippedDigits + skippedPhotoDigits(missingPhotoPlates)
                missingPhotoPlates = emptyList()
                pendingPhotoSaveComplete = null
                if (fill != null && complete != null) startSave(fill, complete)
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

private fun fillTitle(fill: FillContext?): String =
    if (fill?.participationStatus == ParticipationStatus.DONE) "הדיווח שלי" else "השלמת התיעוד שלי"

private fun fillSubtitle(fill: FillContext): String =
    listOfNotNull(fill.eventTypeName, fill.roadName?.let(::roadLabel), fill.location).filter { it.isNotBlank() }.joinToString(" · ")

private fun savedCaption(localSavedAt: Long, correctingFinished: Boolean): String = when {
    correctingFinished -> "השינויים יישלחו רק בלחיצה על שמירת עדכון."
    localSavedAt > 0L -> "נשמר אוטומטית במכשיר ${fillDraftSavedLabel(localSavedAt)}"
    else -> "הפרטים נשמרים אוטומטית במכשיר ובענן עד לשליחה."
}

internal data class FillDocsState(
    val fill: FillContext,
    val draft: ResponderFillDraft,
    val errors: ResponderFillErrors = ResponderFillErrors(),
    val formError: String? = null,
    val readOnly: Boolean = false,
    val correctingFinished: Boolean = false,
    val restoredFromDevice: Boolean = false,
    /** Where the text is kept until it is sent. */
    val savedLine: String? = null,
    val completing: Boolean = false,
    val savingDraft: Boolean = false,
)

/** The text side of the report, with its save buttons. */
@Composable
internal fun FillDocs(
    state: FillDocsState,
    onDraftChange: (ResponderFillDraft) -> Unit,
    onAddPlate: () -> Unit,
    onScanPlate: () -> Unit,
    onSave: (complete: Boolean) -> Unit,
    /** Shown under the report's fields. */
    footer: @Composable () -> Unit = {},
) {
    val draft = state.draft
    val readOnly = state.readOnly
    val open = !readOnly && !state.fill.isCancelled
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            FillNotices(state)
            FillVehicleField(state, onSelect = { onDraftChange(draft.copy(vehiclePlate = it)) })
            FillOdometerFields(state, onDraftChange)
            FormArea(
                "נתיב נסיעה",
                draft.route,
                { onDraftChange(draft.copy(route = it)) },
                minHeight = 80,
                error = state.errors.route,
                needed = open && draft.route.isBlank(),
                enabled = !readOnly,
            )
            val detailCounter = treatmentDetailCounter(draft.treatmentDetail)
            FormArea(
                "פירוט הטיפול",
                draft.treatmentDetail,
                { onDraftChange(draft.copy(treatmentDetail = it)) },
                error = state.errors.treatmentDetail,
                needed = open && draft.treatmentDetail.isBlank(),
                enabled = !readOnly,
                counter = detailCounter.text.takeIf { open },
                counterMet = detailCounter.met,
            )
            FillTreatedPlates(state, onDraftChange, onAddPlate, onScanPlate)
            FormArea(
                "הערות לטיפול",
                draft.treatmentNotes,
                { onDraftChange(draft.copy(treatmentNotes = it)) },
                minHeight = 80,
                optional = !readOnly,
                enabled = !readOnly,
            )
            state.formError?.let { NoteBox(it, tone = NoteTone.BAD) }
            FillEventFacts(state.fill)
            footer()
        }
        FillDock(state, onSave)
    }
}

@Composable
private fun FillEventFacts(fill: FillContext) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("פרטי האירוע")
        RecordGroup {
            Column(Modifier.padding(horizontal = 4.dp)) {
                LedgerRow("תאריך", formatDate(fill.eventDate))
                LedgerRow("מספר אירוע", fill.policeEventId.orEmpty())
                LedgerRow("סוג אירוע", fill.eventTypeName.orEmpty())
                LedgerRow("כביש", fill.roadName.orEmpty())
                LedgerRow("מיקום", fill.location.orEmpty())
                LedgerRow("אחמ״ש", fill.shiftLeadName.orEmpty())
            }
        }
    }
}

@Composable
private fun FillNotices(state: FillDocsState) {
    val fill = state.fill
    if (!state.readOnly) state.savedLine?.let { SavedLine(it) }
    if (state.restoredFromDevice && !state.readOnly) {
        val button = if (state.correctingFinished) "שמירת עדכון" else "סיום דיווח"
        NoteBox("שוחזרו פרטים שנשמרו במכשיר ולא נשלחו. בדקו אותם ולחצו על $button.", tone = NoteTone.WARN)
    }
    if (fill.isCancelled) NoteBox(FILL_CANCELLED_NOTE)
    if (fill.participationStatus != ParticipationStatus.DONE && !state.readOnly) return
    val kmNote = leadKmPendingNote(fill.participationStatus, fill.totalKm)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StampWithNote(mineParticipationStamp(fill.participationStatus, fill.totalKm), note = kmNote)
        finishedNote(fill, state.correctingFinished)?.let { FieldNote(note = it) }
    }
}

private fun finishedNote(fill: FillContext, correctingFinished: Boolean): String? {
    val finishedAt = fill.finalizedAt ?: fill.updatedAt ?: return null
    val finished = "הדיווח הושלם ב־${formatDateTime(finishedAt)}."
    val deadline = logEditDeadline(fill.finalizedAt)?.takeIf { correctingFinished }
        ?: return "$finished רק אחמ״ש יכול לערוך לאחר סיום."
    return "$finished אפשר לערוך עד ${formatDateTime(deadline.toString())}."
}

@Composable
private fun FillVehicleField(state: FillDocsState, onSelect: (String) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val vehicles = state.fill.vehicles
    val selected = vehicles.firstOrNull { it.plate == state.draft.vehiclePlate }
    if (vehicles.isEmpty()) {
        NoteBox(NO_LINKED_VEHICLE_FILL_HINT, icon = YzIcons.Car)
        return
    }
    val canChoose = !state.readOnly && (vehicles.size > 1 || selected == null)
    PickerField(
        label = VEHICLE_FIELD_LABEL,
        value = selected?.label.orEmpty(),
        placeholder = "בחירת רכב",
        onClick = { choosing = true },
        error = state.errors.vehiclePlate,
        needed = selected == null && !state.readOnly,
        enabled = canChoose,
        content = selected?.let { vehicle -> { VehicleChoice(vehicle, hint = "הקשה להחלפת רכב".takeIf { canChoose }) } },
    )
    if (choosing) {
        AdaptiveBottomSheet(onDismissRequest = { choosing = false }) {
            SheetBody("בחירת רכב") {
                RecordGroup {
                    vehicles.forEach { vehicle ->
                        RecordRow(
                            title = vehicle.model.ifBlank { "רכב" },
                            onClick = {
                                onSelect(vehicle.plate)
                                choosing = false
                            },
                            leading = { RadioMark(vehicle.plate == state.draft.vehiclePlate) },
                            trailing = { LicensePlate(vehicle.plate) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleChoice(vehicle: ResponderVehicle, hint: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(vehicle.model.ifBlank { "הרכב שלי" }, style = TypeScale.bodyStrong, color = FieldTheme.textPrimary)
            if (hint != null) Text(hint, style = TypeScale.micro, color = FieldTheme.textMuted)
        }
        LicensePlate(vehicle.plate)
    }
}

private const val VEHICLE_FIELD_LABEL = "הרכב שלי באירוע"
private const val KM_FOR_RECORD_NOTE = "להחזר הדלק נכנס רק המספר שהאחמ״ש רשם. מד האוץ נשמר לתיעוד בלבד."

@Composable
private fun FillOdometerFields(state: FillDocsState, onDraftChange: (ResponderFillDraft) -> Unit) {
    val draft = state.draft
    val open = !state.readOnly && !state.fill.isCancelled
    val unit = state.fill.odometerUnit(draft.vehiclePlate)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FormFieldRow {
            FormField(
                label = odometerFieldLabel("מד אוץ התחלה", unit),
                value = draft.odometerStart,
                onValueChange = { onDraftChange(draft.copy(odometerStart = digitsOnly(it))) },
                modifier = Modifier.weight(1f),
                keyboardType = KeyboardType.Number,
                mono = true,
                error = state.errors.odometerStart,
                needed = open && draft.odometerStart.isBlank(),
                enabled = !state.readOnly,
            )
            FormField(
                label = odometerFieldLabel("מד אוץ סיום", unit),
                value = draft.odometerEnd,
                onValueChange = { onDraftChange(draft.copy(odometerEnd = digitsOnly(it))) },
                modifier = Modifier.weight(1f),
                keyboardType = KeyboardType.Number,
                mono = true,
                error = state.errors.odometerEnd,
                needed = open && draft.odometerEnd.isBlank(),
                enabled = !state.readOnly,
            )
        }
        odometerRangeError(draft.odometerStart, draft.odometerEnd)
            ?.takeIf { it != state.errors.odometerEnd && !state.readOnly }
            ?.let { NoteBox(it, tone = NoteTone.BAD) }
        TripKm(draft, state.fill, unit)
    }
}

/** The two numbers side by side: what the car says, and what counts. Nothing until both readings make sense. */
@Composable
private fun TripKm(draft: ResponderFillDraft, fill: FillContext, unit: OdometerUnit) {
    val distance = odometerTripLabel(draft.odometerStart, draft.odometerEnd, unit)
    if (distance == null && fill.totalKm == null) return
    Column(Modifier.padding(horizontal = 4.dp)) {
        if (distance != null) LedgerRow("לפי מד האוץ שלך", distance)
        LedgerRow("האחמ״ש רשם לך", fill.totalKm?.let { "${formatNumber(it)} ק״מ" } ?: "עוד לא נרשם")
        FieldNote(note = KM_FOR_RECORD_NOTE)
    }
}

@Composable
private fun FillTreatedPlates(
    state: FillDocsState,
    onDraftChange: (ResponderFillDraft) -> Unit,
    onAddPlate: () -> Unit,
    onScanPlate: () -> Unit,
) {
    val draft = state.draft
    TreatedPlatesSection(
        plates = draft.treatedPlates,
        pending = draft.treatedPlatePending,
        pendingType = draft.treatedPlatePendingType,
        error = state.errors.treatedPlates,
        readOnly = state.readOnly,
        onPendingChange = {
            onDraftChange(draft.copy(treatedPlatePending = cleanPlateInput(draft.treatedPlatePendingType, it)))
        },
        onPendingTypeChange = { type ->
            onDraftChange(
                draft.copy(
                    treatedPlatePendingType = type,
                    treatedPlatePending = cleanPlateInput(type, draft.treatedPlatePending),
                ),
            )
        },
        onCommit = onAddPlate,
        onScanClick = onScanPlate,
        onRemove = { number ->
            onDraftChange(draft.copy(treatedPlates = removeTreatedPlate(draft.treatedPlates, plateDigitsKey = number)))
        },
        onLeftWhereChange = { number, leftWhere ->
            onDraftChange(
                draft.copy(treatedPlates = setTreatedPlateLeftWhere(draft.treatedPlates, plateDigitsKey = number, leftWhere = leftWhere)),
            )
        },
    )
}

/** The save buttons, the same under the text and under the photos. */
@Composable
internal fun FillDock(state: FillDocsState, onSave: (complete: Boolean) -> Unit) {
    if (!state.readOnly) ActionDock { FillButtons(state, onSave) }
}

@Composable
private fun FillButtons(state: FillDocsState, onSave: (complete: Boolean) -> Unit) {
    if (state.correctingFinished) {
        PrimaryButton(title = "שמירת עדכון", busy = state.completing, onClick = { onSave(true) }, icon = YzIcons.Check, large = true)
        return
    }
    ReportButtons(
        primaryTitle = "סיום דיווח",
        onPrimary = { onSave(true) },
        primaryBusy = state.completing,
        secondaryTitle = "שמירת טיוטה",
        onSecondary = { onSave(false) },
        enabled = !state.savingDraft && !state.completing,
        primaryIcon = YzIcons.Check,
    )
}

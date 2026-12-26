package com.yahpz.responder

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.yahpz.domain.EVENT_MEDIA_ASSIGN
import com.yahpz.domain.EVENT_MEDIA_ASSIGN_HINT
import com.yahpz.domain.EVENT_MEDIA_ASSIGN_SAVED
import com.yahpz.domain.EVENT_MEDIA_BAD_TYPE
import com.yahpz.domain.EVENT_MEDIA_CAMERA_DENIED
import com.yahpz.domain.EVENT_MEDIA_CAMERA_FAILED
import com.yahpz.domain.EVENT_MEDIA_CAP
import com.yahpz.domain.EVENT_MEDIA_CAP_ERROR
import com.yahpz.domain.EVENT_MEDIA_DELETED
import com.yahpz.domain.EVENT_MEDIA_EMPTY
import com.yahpz.domain.EVENT_MEDIA_FROM_GALLERY
import com.yahpz.domain.EVENT_MEDIA_LOAD_FAILED
import com.yahpz.domain.EVENT_MEDIA_NETWORK
import com.yahpz.domain.EVENT_MEDIA_PENDING_VEHICLE
import com.yahpz.domain.EVENT_MEDIA_PHOTO_LOST
import com.yahpz.domain.EVENT_MEDIA_PLATES_TITLE
import com.yahpz.domain.EVENT_MEDIA_STEP_TITLE
import com.yahpz.domain.EVENT_MEDIA_TAKE_PHOTO
import com.yahpz.domain.EVENT_MEDIA_TITLE
import com.yahpz.domain.EVENT_MEDIA_UNASSIGNED_LABEL
import com.yahpz.domain.EVENT_MEDIA_UPDATED
import com.yahpz.domain.EVENT_MEDIA_VEHICLE_PROMPT
import com.yahpz.domain.EVENT_MEDIA_VIDEO_DELETED
import com.yahpz.domain.EventMedia
import com.yahpz.domain.EventMediaKind
import com.yahpz.domain.EventMediaPlateOption
import com.yahpz.domain.EventMediaTakenWhen
import com.yahpz.domain.MediaPlateOwner
import com.yahpz.domain.PHOTO_QUEUE_HINT
import com.yahpz.domain.PHOTO_QUEUE_STORE_FAILED
import com.yahpz.domain.PendingMediaLink
import com.yahpz.domain.PhotoAttachWrite
import com.yahpz.domain.QueuedPhoto
import com.yahpz.domain.QueuedPhotoState
import com.yahpz.domain.StampTone
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.canAddMoreMedia
import com.yahpz.domain.canDeleteEventMedia
import com.yahpz.domain.captionError
import com.yahpz.domain.chosenVehicleDigits
import com.yahpz.domain.eventMediaKind
import com.yahpz.domain.eventMediaTakenWhenLabel
import com.yahpz.domain.formVehicleKey
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.groupMediaByTakenWhen
import com.yahpz.domain.isVideoMedia
import com.yahpz.domain.keepOfferedChoices
import com.yahpz.domain.mediaChoiceKeys
import com.yahpz.domain.mediaPlateLabel
import com.yahpz.domain.mediaVehicleOptions
import com.yahpz.domain.pendingLinksInForm
import com.yahpz.domain.photoAttachWrite
import com.yahpz.domain.photoStepCanSave
import com.yahpz.domain.photoStepVehicleNote
import com.yahpz.domain.prunePendingLinks
import com.yahpz.domain.rejectVideoFile
import com.yahpz.domain.resolveMediaPlateChoice
import com.yahpz.domain.slotsRemaining
import com.yahpz.domain.togglePlateId
import com.yahpz.domain.treatedPlateCaption
import com.yahpz.domain.uniquePlateIds
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val fieldShape = RoundedCornerShape(4.dp)
private val cardShape = RoundedCornerShape(8.dp)

internal data class MediaDraft(
    val key: String,
    val uri: Uri,
    val kind: EventMediaKind = EventMediaKind.IMAGE,
    /** The picked video's type; photos are always uploaded as JPEG. */
    val videoMimeType: String? = null,
    val takenWhen: EventMediaTakenWhen? = null,
    val treatedPlateIds: List<String> = emptyList(),
    val caption: String = "",
    val saving: Boolean = false,
    val error: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillMediaTab(
    eventId: String,
    viewerId: String?,
    canWrite: Boolean,
    leftoverError: String?,
    modifier: Modifier = Modifier,
    dropUnfinishedTick: Int = 0,
    /** Vehicles in the form being filled, saved or not. Null: the event's saved vehicles. */
    formVehicles: List<TreatedPlate>? = null,
    /** Whose report the form's vehicles are saved under. */
    plateOwner: MediaPlateOwner? = null,
    /** Increment after the form saved its vehicles, to re-read the photos' links. */
    vehiclesSavedTick: Int = 0,
    /** Photos linked to a form vehicle that has no saved row yet. */
    onPendingLinksChange: (List<PendingMediaLink>) -> Unit = {},
    onUnfinishedChange: (Int) -> Unit,
    onToast: (String, StampTone) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember(eventId) { mutableStateOf<List<EventMedia>>(emptyList()) }
    var plates by remember(eventId) { mutableStateOf<List<EventMediaPlateOption>>(emptyList()) }
    var drafts by remember(eventId) { mutableStateOf<List<MediaDraft>>(emptyList()) }
    var loading by remember(eventId) { mutableStateOf(true) }
    var loadFailed by remember(eventId) { mutableStateOf(false) }
    val allQueued by PhotoQueue.photos.collectAsState()
    val queued = remember(allQueued, eventId, viewerId) { allQueued.filter { it.eventId == eventId && it.userId == viewerId } }
    // A photo that just arrived keeps its tile until the list from the server shows it.
    var shownQueue by remember(eventId) { mutableStateOf(queued) }
    var viewer by remember { mutableStateOf<EventMedia?>(null) }
    var immersive by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Delete chosen from the tile menu: ביטול goes back to the grid, not into the viewer.
    var deleteFromTile by remember { mutableStateOf(false) }
    var editTakenWhen by remember { mutableStateOf(EventMediaTakenWhen.BEFORE_TREATMENT) }
    var editPlateIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var editCaption by remember { mutableStateOf("") }
    var editError by remember { mutableStateOf<String?>(null) }
    var savingEdit by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var assignTarget by remember { mutableStateOf<EventMedia?>(null) }
    var assignPlateIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var assignError by remember { mutableStateOf<String?>(null) }
    var assigning by remember { mutableStateOf(false) }

    // Per photo, the plate digits of form vehicles it waits on until the form saves them.
    var pending by remember(eventId) { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    val formMode = formVehicles != null
    val options = mediaVehicleOptions(formVehicles, plates)
    val optionKey = options.joinToString(",") { it.id }

    val waitingForUpload = shownQueue.filter { !it.isUploaded && items.none { item -> item.id == it.id } }
    val inFlight = waitingForUpload.size
    val addEnabled = canWrite && canAddMoreMedia(items.size, inFlight)
    val remaining = slotsRemaining(items.size, inFlight)

    /** Re-reads photos and vehicles together; on failure what is on the screen stays. */
    suspend fun refresh(): Boolean {
        val fresh = runCatchingUnlessCancelled {
            withContext(Dispatchers.IO) { YahpazAPI.listEventMedia(eventId) to YahpazAPI.listEventMediaPlates(eventId) }
        }.getOrNull() ?: return false
        items = fresh.first
        plates = fresh.second
        loadFailed = false
        return true
    }

    suspend fun load() {
        loading = true
        loadFailed = !refresh()
        loading = false
    }

    /** The saved vehicles as they are now, or null when they could not be read. */
    suspend fun freshPlates(): List<EventMediaPlateOption>? {
        val fresh = runCatchingUnlessCancelled {
            withContext(Dispatchers.IO) { YahpazAPI.listEventMediaPlates(eventId) }
        }.getOrNull() ?: return null
        plates = fresh
        return fresh
    }

    LaunchedEffect(eventId) { load() }
    LaunchedEffect(queued) {
        val stillQueued = queued.map { it.id }.toSet()
        val arrived = shownQueue.any { it.id !in stillQueued } ||
            queued.any { it.isUploaded && items.none { item -> item.id == it.id } }
        if (arrived) refresh()
        shownQueue = queued
    }
    LaunchedEffect(drafts) {
        onUnfinishedChange(drafts.count { it.takenWhen == null })
    }
    LaunchedEffect(optionKey, loading) {
        // Keeps the person's choice while its vehicle is still offered; never picks one for them.
        if (loading) return@LaunchedEffect
        drafts = drafts.map { draft ->
            val kept = keepOfferedChoices(draft.treatedPlateIds, options)
            if (draft.saving || kept.size == draft.treatedPlateIds.size) draft
            else draft.copy(treatedPlateIds = kept)
        }
    }
    LaunchedEffect(pending, optionKey, queued) {
        val waiting = pending + queued.associate { it.id to it.vehicleDigits }
        if (formMode) onPendingLinksChange(pendingLinksInForm(waiting, options))
    }
    // The form saved: plate rows were replaced, so re-read them and the photos' links.
    LaunchedEffect(vehiclesSavedTick) {
        if (vehiclesSavedTick <= 0) return@LaunchedEffect
        if (refresh()) pending = prunePendingLinks(pending, items, plates)
    }

    fun setPendingFor(mediaId: String, digits: List<String>) {
        pending = if (digits.isEmpty()) pending - mediaId else pending + (mediaId to digits)
    }
    LaunchedEffect(dropUnfinishedTick) {
        if (dropUnfinishedTick <= 0) return@LaunchedEffect
        val last = drafts.lastOrNull { it.takenWhen == null && !it.saving } ?: return@LaunchedEffect
        drafts = drafts.filterNot { it.key == last.key }
    }

    fun addPicked(uris: List<Uri>) {
        val picked = uris.map { uri -> uri to pickedMimeType(context, uri) }
        val supported = picked.filter { (_, type) -> eventMediaKind(type) != null }
        if (supported.size < picked.size) onToast(EVENT_MEDIA_BAD_TYPE, StampTone.PENDING)
        drafts = drafts + supported.take(remaining).map { (uri, type) ->
            val kind = eventMediaKind(type) ?: EventMediaKind.IMAGE
            MediaDraft(
                key = UUID.randomUUID().toString(),
                uri = uri,
                kind = kind,
                videoMimeType = type.takeIf { kind == EventMediaKind.VIDEO },
            )
        }
        scope.launch { freshPlates() }
    }

    // A photo taken here lands in a cache file that FileProvider shares with the camera app.
    // The path is saved state: the camera app can outlive this process, and the photo is still found.
    var pendingCameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val photo = pendingCameraPath?.let(::File)
        pendingCameraPath = null
        when {
            photo != null && photo.length() > 0 -> addPicked(listOf(cameraFileUri(context, photo)))
            taken -> onToast(EVENT_MEDIA_PHOTO_LOST, StampTone.PENDING)
            else -> photo?.delete()
        }
    }
    fun openCamera() {
        val folder = File(context.cacheDir, "event_photos").apply { mkdirs() }
        val file = File(folder, "${UUID.randomUUID()}.jpg")
        pendingCameraPath = file.absolutePath
        runCatching { camera.launch(cameraFileUri(context, file)) }.onFailure {
            pendingCameraPath = null
            onToast(EVENT_MEDIA_CAMERA_FAILED, StampTone.PENDING)
        }
    }
    // CAMERA is declared for the plate scanner, so the camera app may only be opened once it is granted.
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else onToast(EVENT_MEDIA_CAMERA_DENIED, StampTone.PENDING)
    }
    fun takePhoto() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) openCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(EVENT_MEDIA_CAP),
    ) { picked -> if (picked.isNotEmpty()) addPicked(picked) }

    fun patchDraft(key: String, patch: MediaDraft.() -> MediaDraft) {
        drafts = drafts.map { if (it.key == key) it.patch() else it }
    }

    fun saveDraft(key: String, takenWhen: EventMediaTakenWhen, write: PhotoAttachWrite) {
        val draft = drafts.firstOrNull { it.key == key } ?: return
        val userId = viewerId ?: return
        if (write.blocked) return
        patchDraft(key) { copy(saving = true, error = null) }
        scope.launch {
            val error = keepOnPhone(
                context = context,
                draft = draft,
                photo = { file, mimeType, width, height ->
                    QueuedPhoto(
                        id = draft.key,
                        userId = userId,
                        eventId = eventId,
                        filePath = file.absolutePath,
                        mimeType = mimeType,
                        width = width,
                        height = height,
                        takenWhen = takenWhen,
                        caption = write.caption,
                        vehicleDigits = chosenVehicleDigits(write.vehicleIds, plates),
                        owner = plateOwner,
                        queuedAt = System.currentTimeMillis(),
                    )
                },
            )
            if (error == null) {
                drafts = drafts.filterNot { it.key == key }
            } else {
                patchDraft(key) { copy(saving = false, error = error) }
            }
        }
    }

    fun openViewer(item: EventMedia) {
        viewer = item
        editing = false
        confirmDelete = false
        deleteFromTile = false
        editTakenWhen = item.takenWhen
        editPlateIds = mediaChoiceKeys(item.treatedPlateIds, plates, pending[item.id].orEmpty(), formMode)
        editCaption = item.caption.orEmpty()
        editError = null
    }

    fun openAssign(item: EventMedia) {
        assignTarget = item
        assignPlateIds = mediaChoiceKeys(item.treatedPlateIds, plates, pending[item.id].orEmpty(), formMode)
        assignError = null
    }

    fun removeFromTile(item: EventMedia) {
        openViewer(item)
        deleteFromTile = true
        confirmDelete = true
    }

    val grouped = groupMediaByTakenWhen(items)
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(EVENT_MEDIA_TITLE, style = TypeScale.label, color = FieldTheme.textSecondary)
                if (canWrite) {
                    Text(
                        "${items.size}/$EVENT_MEDIA_CAP",
                        style = TypeScale.caption,
                        color = FieldTheme.textMuted,
                    )
                }
            }
            leftoverError?.let { Text(it, style = TypeScale.caption, color = FieldTheme.alert) }
            if (loading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = FieldTheme.accent, modifier = Modifier.size(28.dp))
                }
            }
            if (loadFailed && !loading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(EVENT_MEDIA_LOAD_FAILED, style = TypeScale.body, color = FieldTheme.textPrimary)
                    GhostButton(title = "ניסיון נוסף", onClick = { scope.launch { load() } })
                }
            }
            if (waitingForUpload.any { it.state == QueuedPhotoState.WAITING }) {
                Text(PHOTO_QUEUE_HINT, style = TypeScale.caption, color = FieldTheme.textSecondary)
            }
            if (!loading && !loadFailed && items.isEmpty() && drafts.isEmpty() && !canWrite) {
                Text(EVENT_MEDIA_EMPTY, style = TypeScale.body, color = FieldTheme.textMuted)
            }
            MediaBand(
                heading = eventMediaTakenWhenLabel(EventMediaTakenWhen.BEFORE_TREATMENT),
                items = grouped.before,
                queued = waitingForUpload.filter { it.takenWhen == EventMediaTakenWhen.BEFORE_TREATMENT },
                hasMenu = { canDeleteEventMedia(it, viewerId, canWrite) },
                canAssign = options.isNotEmpty(),
                onOpen = ::openViewer,
                onAssign = ::openAssign,
                onRemove = ::removeFromTile,
            )
            MediaBand(
                heading = eventMediaTakenWhenLabel(EventMediaTakenWhen.DURING_AFTER_TREATMENT),
                items = grouped.during,
                queued = waitingForUpload.filter { it.takenWhen == EventMediaTakenWhen.DURING_AFTER_TREATMENT },
                hasMenu = { canDeleteEventMedia(it, viewerId, canWrite) },
                canAssign = options.isNotEmpty(),
                onOpen = ::openViewer,
                onAssign = ::openAssign,
                onRemove = ::removeFromTile,
            )
            // Keyed per photo: a sheet that is swiped away but stays composed keeps an invisible
            // window over the screen that swallows every touch. The next photo gets a fresh sheet.
            drafts.firstOrNull()?.let { draft -> key(draft.key) {
                val write = photoAttachWrite(draft.caption, draft.treatedPlateIds.firstOrNull())
                val canSave = photoStepCanSave(
                    caption = draft.caption,
                    takenWhen = draft.takenWhen,
                    platesLoaded = !loading,
                )
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                AdaptiveBottomSheet(
                    onDismissRequest = {
                        if (!draft.saving) drafts = drafts.filterNot { it.key == draft.key }
                    },
                    sheetState = sheetState,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(EVENT_MEDIA_STEP_TITLE, style = TypeScale.section, color = FieldTheme.textPrimary)
                        MediaDraftCard(
                            draft = draft,
                            plates = options,
                            platesLoaded = !loading,
                            pendingVehicle = formMode && !loading &&
                                resolveMediaPlateChoice(draft.treatedPlateIds, plates, plateOwner).missing.isNotEmpty(),
                            canSave = canSave,
                            onCaption = { patchDraft(draft.key) { copy(caption = it) } },
                            onPlates = { patchDraft(draft.key) { copy(treatedPlateIds = it) } },
                            onTakenWhen = { chosen -> patchDraft(draft.key) { copy(takenWhen = chosen) } },
                            onSave = {
                                draft.takenWhen?.let { whenTaken ->
                                    saveDraft(draft.key, whenTaken, write)
                                }
                            },
                            onRemove = { drafts = drafts.filterNot { it.key == draft.key } },
                        )
                        if (drafts.size > 1) {
                            Text(
                                "אחרי השמירה אפשר לשייך את התמונה הבאה.",
                                style = TypeScale.caption,
                                color = FieldTheme.textMuted,
                            )
                        }
                    }
                }
            } }
        }
        if (canWrite) {
            Column(
                modifier = Modifier
                    .background(FieldTheme.raised)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AddMediaButton(EVENT_MEDIA_TAKE_PHOTO, Icons.Outlined.PhotoCamera, addEnabled, Modifier.weight(1f), ::takePhoto)
                    AddMediaButton(EVENT_MEDIA_FROM_GALLERY, Icons.Outlined.AddPhotoAlternate, addEnabled, Modifier.weight(1f)) {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    }
                }
                if (!addEnabled) {
                    Text(EVENT_MEDIA_CAP_ERROR, style = TypeScale.caption, color = FieldTheme.textMuted)
                }
            }
        }
    }

    assignTarget?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        AdaptiveBottomSheet(
            onDismissRequest = { if (!assigning) assignTarget = null },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(EVENT_MEDIA_ASSIGN, style = TypeScale.section, color = FieldTheme.textPrimary)
                Text(EVENT_MEDIA_ASSIGN_HINT, style = TypeScale.body, color = FieldTheme.textSecondary)
                MediaPlateChips(
                    plates = options,
                    selected = assignPlateIds,
                    enabled = !assigning,
                    onChange = { assignPlateIds = it },
                )
                assignError?.let { Text(it, style = TypeScale.caption, color = FieldTheme.alert) }
                PrimaryButton(title = "שמירה", busy = assigning, onClick = {
                    scope.launch {
                        assigning = true
                        val savedPlates = freshPlates()
                        if (savedPlates == null) {
                            assignError = EVENT_MEDIA_NETWORK
                            assigning = false
                            return@launch
                        }
                        val resolved = resolveMediaPlateChoice(assignPlateIds, savedPlates, plateOwner)
                        val result = withContext(Dispatchers.IO) {
                            YahpazAPI.replaceMediaPlates(target.id, resolved.ids)
                        }
                        assigning = false
                        when (result) {
                            EventMediaWriteResult.Done -> {
                                val linkedIds = uniquePlateIds(resolved.ids)
                                items = items.map { if (it.id == target.id) it.copy(treatedPlateIds = linkedIds) else it }
                                setPendingFor(target.id, resolved.missing)
                                assignTarget = null
                                onToast(EVENT_MEDIA_ASSIGN_SAVED, StampTone.DONE)
                            }
                            is EventMediaWriteResult.Error -> assignError = result.message
                        }
                    }
                })
                GhostButton(title = "ביטול", enabled = !assigning, onClick = { assignTarget = null })
            }
        }
    }

    viewer?.let { current ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val own = canDeleteEventMedia(current, viewerId, canWrite)
        val linked = plates.filter { it.id in current.treatedPlateIds } +
            options.filter { option -> option.id in pending[current.id].orEmpty().map(::formVehicleKey) }
        val currentIsVideo = isVideoMedia(current.mimeType)
        AdaptiveBottomSheet(
            onDismissRequest = {
                if (!deleting && !savingEdit && !immersive) {
                    viewer = null
                    editing = false
                    confirmDelete = false
                    immersive = false
                }
            },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    when {
                        !confirmDelete -> eventMediaTakenWhenLabel(current.takenWhen)
                        currentIsVideo -> "למחוק את הסרטון?"
                        else -> "למחוק את התמונה?"
                    },
                    style = TypeScale.section,
                    color = FieldTheme.textPrimary,
                )
                if (confirmDelete) {
                    Text("לא ניתן לשחזר.", style = TypeScale.body, color = FieldTheme.textPrimary)
                    PrimaryButton(title = "מחיקה", busy = deleting, onClick = {
                        scope.launch {
                            deleting = true
                            val result = withContext(Dispatchers.IO) {
                                YahpazAPI.deleteEventMedia(current.id, current.storagePath)
                            }
                            deleting = false
                            when (result) {
                                EventMediaWriteResult.Done -> {
                                    items = items.filterNot { it.id == current.id }
                                    immersive = false
                                    viewer = null
                                    confirmDelete = false
                                    onToast(
                                        if (currentIsVideo) EVENT_MEDIA_VIDEO_DELETED else EVENT_MEDIA_DELETED,
                                        StampTone.DONE,
                                    )
                                }
                                is EventMediaWriteResult.Error -> onToast(result.message, StampTone.PENDING)
                            }
                        }
                    })
                    GhostButton(title = "ביטול", enabled = !deleting, onClick = {
                        confirmDelete = false
                        if (deleteFromTile) viewer = null
                    })
                } else {
                    val videoUrl = current.signedUrl.takeIf { currentIsVideo }
                    if (videoUrl != null) {
                        PlayVideoButton(url = videoUrl, mimeType = current.mimeType)
                    } else if (current.signedUrl != null) {
                        AsyncImage(
                            model = current.signedUrl,
                            contentDescription = current.caption,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .clip(cardShape)
                                .background(FieldTheme.sunken)
                                .clickable { immersive = true },
                        )
                    } else {
                        Text(EVENT_MEDIA_NETWORK, style = TypeScale.body, color = FieldTheme.textMuted)
                    }
                    if (editing) {
                        TakenWhenPicker(value = editTakenWhen, enabled = !savingEdit, onChange = { editTakenWhen = it })
                        MediaPlateChips(
                            plates = options,
                            selected = editPlateIds,
                            enabled = !savingEdit,
                            onChange = { editPlateIds = it },
                        )
                        FormField(
                            label = "תיאור",
                            value = editCaption,
                            onValueChange = {
                                editCaption = it
                                editError = null
                            },
                            error = editError,
                            enabled = !savingEdit,
                            placeholder = "למשל: פגיעה בגלגל קדמי",
                        )
                        PrimaryButton(title = "שמירה", busy = savingEdit, onClick = {
                            val captionIssue = captionError(editCaption)
                            if (captionIssue != null) {
                                editError = captionIssue
                                return@PrimaryButton
                            }
                            scope.launch {
                                savingEdit = true
                                val savedPlates = freshPlates()
                                if (savedPlates == null) {
                                    editError = EVENT_MEDIA_NETWORK
                                    savingEdit = false
                                    return@launch
                                }
                                val resolved = resolveMediaPlateChoice(editPlateIds, savedPlates, plateOwner)
                                val result = withContext(Dispatchers.IO) {
                                    YahpazAPI.updateEventMedia(
                                        id = current.id,
                                        takenWhen = editTakenWhen,
                                        treatedPlateIds = resolved.ids,
                                        caption = editCaption.trim().ifEmpty { null },
                                    )
                                }
                                savingEdit = false
                                when (result) {
                                    EventMediaWriteResult.Done -> {
                                        setPendingFor(current.id, resolved.missing)
                                        val next = current.copy(
                                            takenWhen = editTakenWhen,
                                            treatedPlateIds = uniquePlateIds(resolved.ids),
                                            caption = editCaption.trim().ifEmpty { null },
                                        )
                                        items = items.map { if (it.id == next.id) next else it }
                                        viewer = next
                                        editing = false
                                        onToast(EVENT_MEDIA_UPDATED, StampTone.DONE)
                                    }
                                    is EventMediaWriteResult.Error -> {
                                        editError = result.message
                                        onToast(result.message, StampTone.PENDING)
                                    }
                                }
                            }
                        })
                        GhostButton(title = "ביטול", enabled = !savingEdit, onClick = { editing = false })
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("תיאור", style = TypeScale.label, color = FieldTheme.textSecondary)
                            Text(
                                current.caption?.trim()?.ifEmpty { null } ?: "—",
                                style = TypeScale.body,
                                color = FieldTheme.textPrimary,
                            )
                            Text("רכבים בתמונה", style = TypeScale.label, color = FieldTheme.textSecondary)
                            if (linked.isEmpty()) {
                                Text(EVENT_MEDIA_UNASSIGNED_LABEL, style = TypeScale.body, color = FieldTheme.textPrimary)
                            } else {
                                linked.forEach { plate -> MediaPlateRow(plate) }
                            }
                            Text(
                                listOfNotNull(current.uploaderName, formatDateTime(current.createdAt))
                                    .joinToString(" · "),
                                style = TypeScale.caption,
                                color = FieldTheme.textMuted,
                            )
                        }
                        if (own) {
                            GhostButton(title = "עריכה", onClick = { editing = true })
                            GhostButton(title = "מחיקה", danger = true, onClick = { confirmDelete = true })
                        }
                    }
                }
            }
        }
        val signedUrl = current.signedUrl
        if (immersive && signedUrl != null && !currentIsVideo) {
            ImmersiveImageViewer(
                model = signedUrl,
                contentDescription = current.caption,
                onDismiss = { immersive = false },
            )
        }
    }
}

@Composable
internal fun MediaDraftCard(
    draft: MediaDraft,
    plates: List<EventMediaPlateOption>,
    platesLoaded: Boolean,
    canSave: Boolean,
    /** The chosen vehicle is in the form but not saved yet. */
    pendingVehicle: Boolean = false,
    onCaption: (String) -> Unit,
    onPlates: (List<String>) -> Unit,
    onTakenWhen: (EventMediaTakenWhen) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FieldTheme.raised, cardShape)
            .border(1.dp, FieldTheme.hairline, cardShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box {
            val preview = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(fieldShape)
            if (draft.kind == EventMediaKind.VIDEO) {
                VideoTile(contentDescription = "סרטון", modifier = preview)
            } else {
                AsyncImage(
                    model = draft.uri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = preview,
                )
            }
            if (draft.saving) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
                }
            }
            IconButton(
                onClick = onRemove,
                enabled = !draft.saving,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.35f)),
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "הסרה", tint = Color.White)
            }
        }
        if (!platesLoaded) {
            Text("טוען רכבים…", style = TypeScale.caption, color = FieldTheme.textMuted)
        } else {
            MediaPlateChips(
                plates = plates,
                selected = draft.treatedPlateIds,
                enabled = !draft.saving,
                single = true,
                onChange = onPlates,
            )
            val vehicleNote = photoStepVehicleNote(plates.size)
                ?: EVENT_MEDIA_PENDING_VEHICLE.takeIf { pendingVehicle }
            vehicleNote?.let {
                Text(it, style = TypeScale.caption, color = FieldTheme.textSecondary)
            }
        }
        FormField(
            label = "תיאור",
            value = draft.caption,
            onValueChange = onCaption,
            enabled = !draft.saving,
            placeholder = "אופציונלי, למשל: פגיעה בגלגל קדמי",
        )
        TakenWhenPicker(
            value = draft.takenWhen,
            enabled = !draft.saving,
            required = true,
            onChange = onTakenWhen,
        )
        draft.error?.let { Text(it, style = TypeScale.caption, color = FieldTheme.alert) }
        if (draft.saving) {
            Text("שומרת…", style = TypeScale.caption, color = FieldTheme.textMuted)
        }
        PrimaryButton(
            title = "שמירה",
            busy = draft.saving,
            enabled = canSave,
            onClick = onSave,
        )
        GhostButton(
            title = "ביטול",
            enabled = !draft.saving,
            onClick = onRemove,
        )
    }
}

@Composable
private fun TakenWhenPicker(
    value: EventMediaTakenWhen?,
    enabled: Boolean,
    onChange: (EventMediaTakenWhen) -> Unit,
    required: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("מתי צולמה", style = TypeScale.label, color = FieldTheme.textSecondary)
        EventMediaTakenWhen.entries.forEach { option ->
            val selected = value == option
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .border(
                        1.dp,
                        when {
                            selected -> FieldTheme.accent
                            required && value == null -> FieldTheme.alert
                            else -> FieldTheme.strong
                        },
                        fieldShape,
                    )
                    .clickable(enabled = enabled) { onChange(option) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    eventMediaTakenWhenLabel(option),
                    style = if (selected) TypeScale.bodyStrong else TypeScale.body,
                    color = if (selected) FieldTheme.accent else FieldTheme.textPrimary,
                )
            }
        }
    }
}

/**
 * One toggle chip per saved treated vehicle (logo + plate) and one "ללא שיוך לרכב" chip,
 * which is on while no vehicle is chosen. Accent border, tint and a check when on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaPlateChips(
    plates: List<EventMediaPlateOption>,
    selected: List<String>,
    enabled: Boolean,
    onChange: (List<String>) -> Unit,
    single: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (single) EVENT_MEDIA_VEHICLE_PROMPT else EVENT_MEDIA_PLATES_TITLE,
            style = TypeScale.label,
            color = FieldTheme.textSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            plates.forEach { plate ->
                MediaChoiceChip(
                    checked = plate.id in selected,
                    label = mediaPlateLabel(plate),
                    enabled = enabled,
                    single = single,
                    onToggle = { onChange(if (single) listOf(plate.id) else togglePlateId(selected, plate.id)) },
                ) {
                    CarLogo(slug = plate.logoSlug)
                    LicensePlate(plate = plate.plateNumber, type = plate.plateType)
                }
            }
            MediaChoiceChip(
                checked = selected.isEmpty(),
                label = EVENT_MEDIA_UNASSIGNED_LABEL,
                enabled = enabled,
                single = single,
                onToggle = { onChange(emptyList()) },
            ) {
                Text(EVENT_MEDIA_UNASSIGNED_LABEL, style = TypeScale.body, color = FieldTheme.textPrimary)
            }
        }
    }
}

@Composable
private fun MediaChoiceChip(
    checked: Boolean,
    label: String,
    enabled: Boolean,
    single: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(fieldShape)
            .background(if (checked) FieldTheme.accentSubtle else FieldTheme.raised)
            .border(
                if (checked) 2.dp else 1.dp,
                if (checked) FieldTheme.accent else FieldTheme.strong,
                fieldShape,
            )
            .toggleable(
                value = checked,
                enabled = enabled,
                role = if (single) Role.RadioButton else Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = if (checked) "נבחר" else "לא נבחר"
            }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
        Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            if (checked) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = FieldTheme.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun MediaPlateRow(plate: EventMediaPlateOption, modifier: Modifier = Modifier) {
    val caption = treatedPlateCaption(model = plate.model, color = plate.color)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CarLogo(slug = plate.logoSlug)
        LicensePlate(plate = plate.plateNumber, type = plate.plateType)
        if (caption != null) {
            Text(
                caption,
                style = TypeScale.caption,
                color = FieldTheme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

@Composable
internal fun ImmersiveImageViewer(
    model: Any,
    contentDescription: String?,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = onDismiss)
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transformState = rememberTransformableState { zoomChange, panChange, _ ->
            val next = (scale * zoomChange).coerceIn(1f, 8f)
            scale = next
            offset = if (next <= 1.01f) Offset.Zero else offset + panChange
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .transformable(transformState),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = model,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(4.dp)
                    .size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "סגירה",
                    tint = Color.White,
                )
            }
        }
    }
}

/**
 * Puts the picked photo in the phone's queue, compressed, or the video as it is.
 * Returns why it could not be kept, or null when the queue has it.
 */
private suspend fun keepOnPhone(
    context: Context,
    draft: MediaDraft,
    photo: (file: File, mimeType: String, width: Int?, height: Int?) -> QueuedPhoto,
): String? = withContext(Dispatchers.IO) {
    val file = PhotoQueue.newFile(context, draft.key)
    val videoType = draft.videoMimeType
    var width: Int? = null
    var height: Int? = null
    val problem = runCatching {
        if (videoType != null) {
            copyVideo(context, draft.uri, file)
        } else {
            when (val compressed = compressEventImage(context, draft.uri)) {
                is CompressEventImageResult.Error -> compressed.message
                is CompressEventImageResult.Ok -> {
                    file.writeBytes(compressed.image.bytes)
                    width = compressed.image.width
                    height = compressed.image.height
                    null
                }
            }
        }
    }.getOrDefault(PHOTO_QUEUE_STORE_FAILED)
    val kept = problem == null && PhotoQueue.add(photo(file, videoType ?: "image/jpeg", width, height))
    if (!kept) file.delete()
    when {
        problem != null -> problem
        !kept -> PHOTO_QUEUE_STORE_FAILED
        else -> null
    }
}

/** Why the video cannot be sent, or null once it is copied. Some providers report no size, so the copy is checked too. */
private fun copyVideo(context: Context, uri: Uri, target: File): String? {
    val reportedSize = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    if (reportedSize > 0) rejectVideoFile(reportedSize)?.let { return it }
    val source = context.contentResolver.openInputStream(uri) ?: return PHOTO_QUEUE_STORE_FAILED
    source.use { input -> target.outputStream().use { input.copyTo(it) } }
    return rejectVideoFile(target.length())
}

@Composable
private fun AddMediaButton(label: String, icon: ImageVector, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (enabled) FieldTheme.accent else FieldTheme.textMuted
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, FieldTheme.strong, fieldShape),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(end = 8.dp))
        Text(label, style = TypeScale.bodyStrong, color = color)
    }
}

/** Plays the video in the phone's own player; the signed link lasts an hour. */
@Composable
private fun PlayVideoButton(url: String, mimeType: String) {
    val context = LocalContext.current
    VideoTile(
        contentDescription = "הפעלת הסרטון",
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(cardShape)
            .clickable {
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), mimeType)
                runCatching { context.startActivity(intent) }
            },
    )
    Text("הקישו כדי להפעיל את הסרטון", style = TypeScale.caption, color = FieldTheme.textMuted)
}

private fun cameraFileUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

/** Leaving the screen must stop the work, not be reported as a failed load. */
private inline fun <T> runCatchingUnlessCancelled(block: () -> T): Result<T> =
    runCatching(block).onFailure { if (it is CancellationException) throw it }

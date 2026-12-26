package com.yahpz.responder

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yahpz.domain.ENRICHMENTS_EMPTY
import com.yahpz.domain.ENRICHMENTS_LABEL
import com.yahpz.domain.ENRICHMENTS_LOADING
import com.yahpz.domain.ENRICHMENTS_LOAD_ERROR
import com.yahpz.domain.ENRICHMENTS_RETRY_LABEL
import com.yahpz.domain.ENRICHMENT_ADDED
import com.yahpz.domain.ENRICHMENT_ADD_IMAGES_LABEL
import com.yahpz.domain.ENRICHMENT_GOLD_ERROR
import com.yahpz.domain.ENRICHMENT_IMAGES_CAP_ERROR
import com.yahpz.domain.ENRICHMENT_IMAGES_MAX
import com.yahpz.domain.ENRICHMENT_IMAGE_BAD_TYPE
import com.yahpz.domain.ENRICHMENT_IMAGE_LABEL
import com.yahpz.domain.ENRICHMENT_INPUT_LABEL
import com.yahpz.domain.ENRICHMENT_REMOVE_IMAGE_LABEL
import com.yahpz.domain.ENRICHMENT_SUBMIT_LABEL
import com.yahpz.domain.EventEnrichment
import com.yahpz.domain.PHOTO_QUEUE_STORE_FAILED
import com.yahpz.domain.StampTone
import com.yahpz.domain.canSubmitEnrichment
import com.yahpz.domain.enrichmentAuthorLabel
import com.yahpz.domain.enrichmentBodyForSave
import com.yahpz.domain.enrichmentsHeading
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.goldToggleLabel
import com.yahpz.domain.setEnrichmentGold
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val enrichmentShape = RoundedCornerShape(12.dp)
private val thumbnailSize = 88.dp

/** Where the section reads and writes, so a test can stand in for the server. */
class EnrichmentActions(
    val load: suspend (eventId: String) -> List<EventEnrichment>,
    /** Returns what went wrong, or null. */
    val add: suspend (eventId: String, body: String, images: List<File>) -> String?,
    val setGold: suspend (enrichmentId: String, isGold: Boolean) -> Unit,
    val imageUrl: suspend (path: String) -> String?,
) {
    companion object {
        val live = EnrichmentActions(
            load = YahpazAPI::listEventEnrichments,
            add = YahpazAPI::addEventEnrichment,
            setGold = YahpazAPI::setEnrichmentGold,
            imageUrl = YahpazAPI::enrichmentImageUrl,
        )
    }
}

private data class EnrichmentDraft(val text: String = "", val images: List<File> = emptyList())

/** Unsent text and photos per person and event, kept while the app is open. */
private object EnrichmentDrafts {
    private val drafts = mutableMapOf<String, EnrichmentDraft>()

    fun read(key: String): EnrichmentDraft = drafts[key] ?: EnrichmentDraft()

    fun save(key: String, draft: EnrichmentDraft) {
        drafts[key] = draft
    }
}

/** One line that says how many העשרות the event has, and opens them in a sheet with their own form. */
@Composable
fun EnrichmentsRow(eventId: String, userId: String?, actions: EnrichmentActions, onToast: (String, StampTone) -> Unit) {
    var open by remember(eventId) { mutableStateOf(false) }
    val count by produceState<Int?>(null, eventId, open) {
        if (!open) value = runCatching { actions.load(eventId).size }.getOrNull()
    }
    RecordRow(
        title = ENRICHMENTS_LABEL,
        meta = when (count) {
            null -> null
            0 -> ENRICHMENTS_EMPTY
            1 -> "העשרה אחת"
            else -> "$count העשרות"
        },
        onClick = { open = true },
        leading = { LeadIcon(YzIcons.Star) },
    )
    if (open) EnrichmentsSheet(eventId, userId, actions, onToast) { open = false }
}

/** The report shows העשרות behind one button, so their form never mixes with the report's own. */
@Composable
fun EnrichmentsButton(eventId: String, userId: String?, onToast: (String, StampTone) -> Unit) {
    var open by remember(eventId) { mutableStateOf(false) }
    GhostButton(title = ENRICHMENTS_LABEL, onClick = { open = true }, icon = YzIcons.Star)
    if (open) EnrichmentsSheet(eventId, userId, EnrichmentActions.live, onToast) { open = false }
}

@Composable
private fun EnrichmentsSheet(
    eventId: String,
    userId: String?,
    actions: EnrichmentActions,
    onToast: (String, StampTone) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title = null) { EventEnrichments(eventId, userId, actions, onToast) }
    }
}

/** העשרות of an event: what others should know, with photos and a gold star. */
@Composable
fun EventEnrichments(
    eventId: String,
    userId: String?,
    actions: EnrichmentActions,
    onToast: (String, StampTone) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var items by remember(eventId) { mutableStateOf<List<EventEnrichment>?>(null) }
    var failed by remember(eventId) { mutableStateOf(false) }
    var busyGoldIds by remember(eventId) { mutableStateOf(setOf<String>()) }

    suspend fun load() {
        failed = false
        try {
            items = actions.load(eventId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = items == null
        }
    }
    LaunchedEffect(eventId) { load() }

    fun toggleGold(item: EventEnrichment) {
        val wanted = !item.isGold
        busyGoldIds = busyGoldIds + item.id
        items = items?.let { setEnrichmentGold(it, item.id, wanted) }
        scope.launch {
            try {
                actions.setGold(item.id, wanted)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                items = items?.let { setEnrichmentGold(it, item.id, item.isGold) }
                onToast(ENRICHMENT_GOLD_ERROR, StampTone.PENDING)
            } finally {
                busyGoldIds = busyGoldIds - item.id
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val loaded = items
        Text(
            loaded?.let { enrichmentsHeading(it.size) } ?: ENRICHMENTS_LABEL,
            style = TypeScale.title,
            color = FieldTheme.textPrimary,
        )
        when {
            failed -> NoteBox(
                ENRICHMENTS_LOAD_ERROR,
                tone = NoteTone.BAD,
                actionTitle = ENRICHMENTS_RETRY_LABEL,
                onAction = { scope.launch { load() } },
            )
            loaded == null -> LoadingBlock(ENRICHMENTS_LOADING)
            loaded.isEmpty() -> Text(ENRICHMENTS_EMPTY, style = TypeScale.body, color = FieldTheme.textSecondary)
            else -> loaded.forEach { item ->
                EnrichmentCard(item, goldBusy = item.id in busyGoldIds, actions.imageUrl, onToggleGold = { toggleGold(item) })
            }
        }
        EnrichmentComposer(
            eventId = eventId,
            draftKey = "$userId/$eventId",
            add = actions.add,
            onToast = onToast,
            onAdded = { scope.launch { load() } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnrichmentCard(
    item: EventEnrichment,
    goldBusy: Boolean,
    imageUrl: suspend (path: String) -> String?,
    onToggleGold: () -> Unit,
) {
    val edge = if (item.isGold) FieldTheme.gold else FieldTheme.hairline
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FieldTheme.raised, enrichmentShape)
            .border(if (item.isGold) 2.dp else 1.dp, edge, enrichmentShape)
            .padding(start = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                Text(enrichmentAuthorLabel(item), style = TypeScale.bodyStrong, color = FieldTheme.textPrimary)
                Text(formatDateTime(item.createdAt), style = TypeScale.caption, color = FieldTheme.textMuted)
            }
            YzIconButton(
                if (item.isGold) YzIcons.StarFilled else YzIcons.Star,
                goldToggleLabel(item.isGold),
                onToggleGold,
                tint = if (item.isGold) FieldTheme.gold else FieldTheme.textMuted,
                enabled = !goldBusy,
            )
        }
        if (item.body.isNotBlank()) {
            Text(item.body, style = TypeScale.body, color = FieldTheme.textPrimary, modifier = Modifier.padding(end = 12.dp))
        }
        if (item.imagePaths.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item.imagePaths.forEach { path -> EnrichmentPhoto(path, imageUrl) }
            }
        }
    }
}

@Composable
private fun EnrichmentPhoto(path: String, imageUrl: suspend (path: String) -> String?) {
    val url by produceState<String?>(null, path) { value = imageUrl(path) }
    var enlarged by remember(path) { mutableStateOf(false) }
    AsyncImage(
        model = url,
        contentDescription = ENRICHMENT_IMAGE_LABEL,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(thumbnailSize)
            .clip(enrichmentShape)
            .background(FieldTheme.sunken)
            .clickable(enabled = url != null) { enlarged = true },
    )
    val shown = url
    if (enlarged && shown != null) ImmersiveImageViewer(shown, ENRICHMENT_IMAGE_LABEL, onDismiss = { enlarged = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnrichmentComposer(
    eventId: String,
    draftKey: String,
    add: suspend (eventId: String, body: String, images: List<File>) -> String?,
    onToast: (String, StampTone) -> Unit,
    onAdded: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(draftKey) { mutableStateOf(EnrichmentDrafts.read(draftKey)) }
    var preparing by remember(draftKey) { mutableStateOf(false) }
    var saving by remember(draftKey) { mutableStateOf(false) }
    val busy = preparing || saving
    val hasRoom = draft.images.size < ENRICHMENT_IMAGES_MAX

    fun change(next: EnrichmentDraft) {
        draft = next
        EnrichmentDrafts.save(draftKey, next)
    }

    fun attach(picked: List<Uri>) {
        val room = ENRICHMENT_IMAGES_MAX - draft.images.size
        if (picked.size > room) onToast(ENRICHMENT_IMAGES_CAP_ERROR, StampTone.PENDING)
        scope.launch {
            preparing = true
            picked.take(room).forEach { uri ->
                val prepared = prepareEnrichmentPhoto(context, uri)
                prepared.onSuccess { change(draft.copy(images = draft.images + it)) }
                prepared.onFailure { onToast(it.message ?: ENRICHMENT_IMAGE_BAD_TYPE, StampTone.PENDING) }
            }
            preparing = false
        }
    }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(ENRICHMENT_IMAGES_MAX),
    ) { picked -> if (picked.isNotEmpty()) attach(picked) }

    fun remove(image: File) {
        change(draft.copy(images = draft.images - image))
        image.delete()
    }

    fun submit() {
        val sent = draft
        scope.launch {
            saving = true
            // Closing the sheet must not cut the send in half. Meanwhile the draft is not offered again.
            EnrichmentDrafts.save(draftKey, EnrichmentDraft())
            val error = withContext(NonCancellable) {
                val problem = add(eventId, enrichmentBodyForSave(sent.text), sent.images)
                if (problem != null) EnrichmentDrafts.save(draftKey, sent) else sent.images.forEach { it.delete() }
                onToast(problem ?: ENRICHMENT_ADDED, if (problem != null) StampTone.PENDING else StampTone.DONE)
                problem
            }
            saving = false
            if (error == null) {
                draft = EnrichmentDraft()
                onAdded()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormArea(
            ENRICHMENT_INPUT_LABEL,
            draft.text,
            { change(draft.copy(text = it)) },
            minHeight = 80,
            enabled = !saving,
        )
        if (draft.images.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                draft.images.forEach { image -> DraftPhoto(image, enabled = !saving, onRemove = { remove(image) }) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GhostButton(
                title = ENRICHMENT_ADD_IMAGES_LABEL,
                enabled = hasRoom && !busy,
                onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f),
                icon = YzIcons.Image,
            )
            Text("${draft.images.size}/$ENRICHMENT_IMAGES_MAX", style = TypeScale.caption, color = FieldTheme.textMuted)
        }
        PrimaryButton(
            title = ENRICHMENT_SUBMIT_LABEL,
            busy = busy,
            enabled = canSubmitEnrichment(draft.text, draft.images.size, busy),
            onClick = { submit() },
        )
    }
}

@Composable
private fun DraftPhoto(image: File, enabled: Boolean, onRemove: () -> Unit) {
    Box(Modifier.size(thumbnailSize).clip(enrichmentShape)) {
        AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(48.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = ENRICHMENT_REMOVE_IMAGE_LABEL },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                YzIcons.Close,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), CircleShape).padding(4.dp).size(16.dp),
            )
        }
    }
}

/** The compressed photo in a file of its own, or a failure whose message can be shown. */
private suspend fun prepareEnrichmentPhoto(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
    val compressed = runCatching { compressEventImage(context, uri) }
        .getOrDefault(CompressEventImageResult.Error(ENRICHMENT_IMAGE_BAD_TYPE))
    when (compressed) {
        is CompressEventImageResult.Error -> Result.failure(APIException(compressed.message))
        is CompressEventImageResult.Ok -> runCatching {
            val folder = File(context.cacheDir, "enrichment_photos").apply { mkdirs() }
            File(folder, "${UUID.randomUUID()}.jpg").apply { writeBytes(compressed.image.bytes) }
        }.recoverCatching { throw APIException(PHOTO_QUEUE_STORE_FAILED) }
    }
}

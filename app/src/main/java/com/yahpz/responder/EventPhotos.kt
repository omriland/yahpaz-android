package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yahpz.domain.EVENT_MEDIA_EMPTY
import com.yahpz.domain.EVENT_MEDIA_LOAD_FAILED
import com.yahpz.domain.EventMedia
import com.yahpz.domain.EventMediaPlateOption
import com.yahpz.domain.EventMediaTakenWhen
import com.yahpz.domain.eventMediaTakenWhenLabel
import com.yahpz.domain.groupMediaByTakenWhen
import com.yahpz.domain.isVideoMedia
import kotlinx.coroutines.CancellationException

/** The photos and videos of an event, with the vehicles they can belong to. */
class EventPhotoSet(val items: List<EventMedia>, val vehicles: List<EventMediaPlateOption>) {
    companion object {
        suspend fun load(eventId: String) =
            EventPhotoSet(YahpazAPI.listEventMedia(eventId), YahpazAPI.listEventMediaPlates(eventId))
    }
}

/** Every photo of the event, to look at only. Adding and changing them stays in the report. */
@Composable
internal fun EventPhotos(eventId: String, viewerId: String?, load: suspend (String) -> EventPhotoSet) {
    val allQueued by PhotoQueue.photos.collectAsState()
    val queued = allQueued.filter { it.eventId == eventId && it.userId == viewerId && !it.isUploaded }
    var photos by remember(eventId) { mutableStateOf<EventPhotoSet?>(null) }
    var failed by remember(eventId) { mutableStateOf(false) }
    var reads by remember(eventId) { mutableIntStateOf(0) }
    var opened by remember(eventId) { mutableStateOf<EventMedia?>(null) }

    // The links to the photos last an hour, so coming back to the app asks for new ones.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reads += 1 }
    LaunchedEffect(eventId, reads, queued.size) {
        if (reads == 0) return@LaunchedEffect
        failed = false
        try {
            photos = load(eventId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }

    val shown = photos
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHead("תמונות וסרטונים", count = shown?.items?.size?.takeIf { it > 0 })
        if (failed) {
            NoteBox(EVENT_MEDIA_LOAD_FAILED, tone = NoteTone.WARN, actionTitle = "ניסיון נוסף", onAction = { reads += 1 })
        }
        when {
            shown == null && !failed -> EmptyLine("טוען תמונות…")
            shown != null && shown.items.isEmpty() && queued.isEmpty() -> EmptyLine(EVENT_MEDIA_EMPTY)
        }
        val bands = groupMediaByTakenWhen(shown?.items.orEmpty())
        listOf(
            EventMediaTakenWhen.BEFORE_TREATMENT to bands.before,
            EventMediaTakenWhen.DURING_AFTER_TREATMENT to bands.during,
        ).forEach { (takenWhen, items) ->
            MediaBand(
                heading = eventMediaTakenWhenLabel(takenWhen),
                items = items,
                queued = queued.filter { it.takenWhen == takenWhen },
                hasMenu = { false },
                canAssign = false,
                onOpen = { opened = it },
                onAssign = {},
                onRemove = {},
            )
        }
    }
    opened?.let { item ->
        PhotoSheet(item, shown?.vehicles.orEmpty().filter { it.id in item.treatedPlateIds }, onDismiss = { opened = null })
    }
}

@Composable
private fun PhotoSheet(item: EventMedia, vehicles: List<EventMediaPlateOption>, onDismiss: () -> Unit) {
    var enlarged by remember(item.id) { mutableStateOf(false) }
    AdaptiveBottomSheet(
        onDismissRequest = { if (!enlarged) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SheetBody(eventMediaTakenWhenLabel(item.takenWhen)) {
            MediaPicture(item, onEnlarge = { enlarged = true })
            MediaFacts(item, vehicles)
        }
    }
    if (enlarged && item.signedUrl != null && !isVideoMedia(item.mimeType)) {
        ImmersiveImageViewer(mediaImage(item), item.caption, onDismiss = { enlarged = false })
    }
}

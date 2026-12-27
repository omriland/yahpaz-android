package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yahpz.domain.EVENT_MEDIA_ASSIGN
import com.yahpz.domain.EVENT_MEDIA_UNASSIGNED_LABEL
import com.yahpz.domain.EventMedia
import com.yahpz.domain.PHOTO_QUEUE_RETRY
import com.yahpz.domain.QueuedPhoto
import com.yahpz.domain.QueuedPhotoState
import com.yahpz.domain.isVideoMedia
import com.yahpz.domain.mediaGridColumns
import com.yahpz.domain.queuedPhotoLabel
import java.io.File

internal val tileShape = RoundedCornerShape(12.dp)

@Composable
internal fun MediaBand(
    heading: String,
    items: List<EventMedia>,
    /** Photos of this band that are still on the phone. */
    queued: List<QueuedPhoto>,
    hasMenu: (EventMedia) -> Boolean,
    canAssign: Boolean,
    onOpen: (EventMedia) -> Unit,
    onAssign: (EventMedia) -> Unit,
    onRemove: (EventMedia) -> Unit,
) {
    if (items.isEmpty() && queued.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(heading, count = items.size + queued.size)
        TileGrid(count = items.size + queued.size) { index, tile ->
            val item = items.getOrNull(index)
            if (item != null) {
                MediaTile(item, heading, tile, hasMenu(item), canAssign, onOpen, onAssign, onRemove)
            } else {
                QueuedTile(queued[index - items.size], tile)
            }
        }
    }
}

@Composable
private fun TileGrid(count: Int, tile: @Composable (index: Int, modifier: Modifier) -> Unit) {
    BoxWithConstraints {
        val columns = mediaGridColumns(maxWidth.value.toInt())
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until count).chunked(columns).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { index -> tile(index, Modifier.weight(1f).aspectRatio(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Your own media while editing: a tap offers צפייה / שיוך לרכב / הסרה; otherwise it opens the viewer. */
@Composable
private fun MediaTile(
    item: EventMedia,
    heading: String,
    modifier: Modifier,
    hasMenu: Boolean,
    canAssign: Boolean,
    onOpen: (EventMedia) -> Unit,
    onAssign: (EventMedia) -> Unit,
    onRemove: (EventMedia) -> Unit,
) {
    val isVideo = isVideoMedia(item.mimeType)
    var menuOpen by remember(item.id) { mutableStateOf(false) }
    fun choose(action: (EventMedia) -> Unit) {
        menuOpen = false
        action(item)
    }
    Box(modifier = modifier) {
        val tile = Modifier
            .fillMaxSize()
            .clip(tileShape)
            .border(1.dp, FieldTheme.hairline, tileShape)
            .clickable(
                onClickLabel = if (!hasMenu) null else if (isVideo) "פעולות לסרטון" else "פעולות לתמונה",
            ) { if (hasMenu) menuOpen = true else onOpen(item) }
        if (isVideo) {
            VideoTile(contentDescription = "סרטון: ${item.caption ?: heading}", modifier = tile)
        } else {
            AsyncImage(
                model = mediaImage(item),
                contentDescription = item.caption ?: heading,
                contentScale = ContentScale.Crop,
                modifier = tile.background(FieldTheme.sunken),
            )
        }
        if (item.treatedPlateIds.isEmpty() && canAssign && hasMenu) TileCaption(EVENT_MEDIA_UNASSIGNED_LABEL)
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = FieldTheme.raised) {
            TileMenuItem("צפייה") { choose(onOpen) }
            if (canAssign) TileMenuItem(EVENT_MEDIA_ASSIGN) { choose(onAssign) }
            TileMenuItem("הסרה", danger = true) { choose(onRemove) }
        }
    }
}

/** A photo that is still on the phone, with where it stands. */
@Composable
internal fun QueuedTile(photo: QueuedPhoto, modifier: Modifier) {
    var menuOpen by remember(photo.id) { mutableStateOf(false) }
    val sending = photo.state == QueuedPhotoState.UPLOADING
    val failed = photo.state == QueuedPhotoState.FAILED
    val label = queuedPhotoLabel(photo.state)
    Box(
        modifier = modifier
            .clip(tileShape)
            .border(if (failed) 2.dp else 1.dp, if (failed) FieldTheme.alert else FieldTheme.hairline, tileShape)
            .clickable(enabled = !sending, onClickLabel = "פעולות לתמונה") { menuOpen = true },
    ) {
        if (isVideoMedia(photo.mimeType)) {
            VideoTile(contentDescription = "סרטון", modifier = Modifier.fillMaxSize())
        } else {
            AsyncImage(
                model = File(photo.filePath),
                contentDescription = photo.caption ?: "תמונה",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        TileCaption(
            label,
            icon = when (photo.state) {
                QueuedPhotoState.WAITING -> YzIcons.Clock
                QueuedPhotoState.FAILED -> YzIcons.Alert
                QueuedPhotoState.UPLOADING, QueuedPhotoState.LINKING -> YzIcons.Upload
            },
            failed = failed,
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = FieldTheme.raised) {
            photo.error?.let {
                Text(
                    it,
                    style = TypeScale.caption,
                    color = FieldTheme.alert,
                    modifier = Modifier.widthIn(max = 240.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            TileMenuItem(PHOTO_QUEUE_RETRY) {
                menuOpen = false
                PhotoQueue.retry(photo.id)
            }
            TileMenuItem("הסרה", danger = true) {
                menuOpen = false
                PhotoQueue.remove(photo.id)
            }
        }
    }
}

/** What the photo's state is, on a strip along its bottom edge. */
@Composable
private fun BoxScope.TileCaption(text: String, icon: ImageVector? = null, failed: Boolean = false) {
    val ink = if (failed) Color.White else FieldTheme.onNavy
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(if (failed) FAILED_STRIP else FieldTheme.navy.copy(alpha = 0.88f), RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp)) }
        Text(text, style = TypeScale.micro, color = ink, maxLines = 2)
    }
}

private val FAILED_STRIP = Color(0xFFB3261E)

@Composable
private fun TileMenuItem(label: String, danger: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = TypeScale.body, color = if (danger) FieldTheme.alert else FieldTheme.textPrimary) },
        onClick = onClick,
    )
}

/** Videos have no stored poster frame, so the tile is a dark frame with a play badge. */
@Composable
internal fun VideoTile(contentDescription: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(FieldTheme.navy)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(FieldTheme.raised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(YzIcons.Play, contentDescription = null, tint = FieldTheme.textPrimary)
        }
    }
}

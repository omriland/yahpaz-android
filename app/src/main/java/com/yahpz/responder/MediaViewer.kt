package com.yahpz.responder

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yahpz.domain.EVENT_MEDIA_NETWORK
import com.yahpz.domain.EVENT_MEDIA_PLATES_TITLE
import com.yahpz.domain.EVENT_MEDIA_UNASSIGNED_LABEL
import com.yahpz.domain.EventMedia
import com.yahpz.domain.EventMediaPlateOption
import com.yahpz.domain.formatDateTime
import com.yahpz.domain.isVideoMedia
import com.yahpz.domain.treatedPlateCaption

/** A photo to look at, or the button that plays the video. */
@Composable
internal fun MediaPicture(item: EventMedia, onEnlarge: () -> Unit) {
    val url = item.signedUrl
    when {
        url == null -> Text(EVENT_MEDIA_NETWORK, style = TypeScale.body, color = FieldTheme.textMuted)
        isVideoMedia(item.mimeType) -> PlayVideoButton(url = url, mimeType = item.mimeType)
        else -> AsyncImage(
            model = mediaImage(item),
            contentDescription = item.caption ?: "תמונה מהאירוע",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .clip(tileShape)
                .background(FieldTheme.sunken)
                .clickable(onClickLabel = "הגדלת התמונה", onClick = onEnlarge),
        )
    }
}

/** What is written about a photo: its text, the vehicles in it, and who took it when. */
@Composable
internal fun MediaFacts(item: EventMedia, vehicles: List<EventMediaPlateOption>) {
    item.caption?.trim()?.ifEmpty { null }?.let {
        Text(it, style = TypeScale.body, color = FieldTheme.textPrimary)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(EVENT_MEDIA_PLATES_TITLE, style = TypeScale.label, color = FieldTheme.textSecondary)
        if (vehicles.isEmpty()) {
            Text(EVENT_MEDIA_UNASSIGNED_LABEL, style = TypeScale.body, color = FieldTheme.textPrimary)
        } else {
            vehicles.forEach { plate -> MediaPlateRow(plate) }
        }
    }
    Text(
        listOfNotNull(item.uploaderName, formatDateTime(item.createdAt)).joinToString(" · "),
        style = TypeScale.meta,
        color = FieldTheme.textSecondary,
    )
}

/**
 * The signed link changes on every read, so the picture is kept under its fixed place in the storage:
 * a second look at the same event does not download it again.
 */
@Composable
internal fun mediaImage(item: EventMedia): ImageRequest = ImageRequest.Builder(LocalContext.current)
    .data(item.signedUrl)
    .memoryCacheKey(item.storagePath)
    .diskCacheKey(item.storagePath)
    .build()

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

/** Plays the video in the phone's own player; the signed link lasts an hour. */
@Composable
private fun PlayVideoButton(url: String, mimeType: String) {
    val context = LocalContext.current
    VideoTile(
        contentDescription = "הפעלת הסרטון",
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(tileShape)
            .clickable {
                val intent = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), mimeType)
                runCatching { context.startActivity(intent) }
            },
    )
    Text("הקישו כדי להפעיל את הסרטון", style = TypeScale.meta, color = FieldTheme.textSecondary)
}

@Composable
internal fun ImmersiveImageViewer(
    model: Any,
    contentDescription: String?,
    onDismiss: () -> Unit,
) {
    HoldsSigning()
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
                    imageVector = YzIcons.Close,
                    contentDescription = "סגירה",
                    tint = Color.White,
                )
            }
        }
    }
}

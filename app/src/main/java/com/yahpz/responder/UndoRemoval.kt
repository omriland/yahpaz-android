package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yahpz.domain.EventResponderDraft
import kotlinx.coroutines.delay

/** Someone taken off an event a moment ago, with all that was written about them and their place in the list. */
internal data class RemovedResponder(val row: EventResponderDraft, val index: Int)

internal fun List<EventResponderDraft>.removalOf(responderId: String): RemovedResponder? =
    indexOfFirst { it.responderId == responderId }.takeIf { it >= 0 }?.let { RemovedResponder(this[it], it) }

/** Puts [removed] back as they were. Someone already added again stays as they are now. */
internal fun List<EventResponderDraft>.withRestored(removed: RemovedResponder): List<EventResponderDraft> =
    if (any { it.responderId == removed.row.responderId }) {
        this
    } else {
        toMutableList().apply { add(removed.index.coerceAtMost(size), removed.row) }
    }

/** A chance to take back a removal. [id] is whose it was, so removing the next person starts the time again. */
internal class UndoOffer(val id: String, val name: String, val onUndo: () -> Unit, val onEnd: () -> Unit)

private const val UNDO_MS = 6_000L

@Composable
internal fun UndoBar(offer: UndoOffer, modifier: Modifier = Modifier) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(offer.id) {
        // People who asked their phone for more time to act get it here too.
        delay(accessibility?.calculateRecommendedTimeoutMillis(UNDO_MS, containsText = true, containsControls = true) ?: UNDO_MS)
        offer.onEnd()
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(FieldTheme.textPrimary, shape)
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("השיבוץ של ${offer.name} הוסר", style = TypeScale.meta, color = FieldTheme.page, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = offer.onUndo)
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(UNDO_LABEL, style = TypeScale.metaStrong, color = if (FieldTheme.palette.isNight) FieldTheme.navy else FieldTheme.go) }
    }
}

internal const val UNDO_LABEL = "ביטול ההסרה"

/** Stands where the initials were, for someone already picked. */
@Composable
internal fun ChosenMark() {
    Box(Modifier.size(40.dp).background(FieldTheme.accent, CircleShape), contentAlignment = Alignment.Center) {
        Icon(YzIcons.Check, contentDescription = "נבחר", tint = FieldTheme.textOnAccent)
    }
}

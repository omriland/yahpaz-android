package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yahpz.domain.LookupOption
import com.yahpz.domain.NEW_EVENT_HINT
import com.yahpz.domain.NEW_EVENT_MORE_TYPES_TITLE
import com.yahpz.domain.NEW_EVENT_SHEET_CLOSE
import com.yahpz.domain.NEW_EVENT_SHEET_TITLE
import com.yahpz.domain.orderEventTypesForNewEvent

private val TypeTileShape = RoundedCornerShape(12.dp)
private val TypeTileMinHeight = 64.dp
private val TypeChipMinHeight = 48.dp
private const val PRIMARY_TILES_PER_ROW = 2

/** One tap on an event type opens the event; the primary types are big tiles, the rest smaller chips. */
@Composable
fun NewShiftEventSheet(
    types: List<LookupOption>,
    errorMessage: String?,
    onPick: (LookupOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val ordered = orderEventTypesForNewEvent(types) { it.name }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(NEW_EVENT_SHEET_TITLE, sub = NEW_EVENT_HINT) {
            errorMessage?.let { NoteBox(it, tone = NoteTone.BAD) }
            PrimaryTypeTiles(ordered.primary, onPick)
            if (ordered.more.isNotEmpty()) MoreTypeChips(ordered.more, onPick)
            YzButton(NEW_EVENT_SHEET_CLOSE, onDismiss, Modifier.fillMaxWidth(), look = ButtonLook.TEXT)
        }
    }
}

@Composable
private fun PrimaryTypeTiles(types: List<LookupOption>, onPick: (LookupOption) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        types.chunked(PRIMARY_TILES_PER_ROW).forEach { rowTypes ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowTypes.forEach { type ->
                    TypeButton(type, TypeTileMinHeight, onPick, Modifier.weight(1f))
                }
                if (rowTypes.size < PRIMARY_TILES_PER_ROW) Box(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreTypeChips(types: List<LookupOption>, onPick: (LookupOption) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(NEW_EVENT_MORE_TYPES_TITLE, style = TypeScale.label, color = FieldTheme.textSecondary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            types.forEach { type -> TypeButton(type, TypeChipMinHeight, onPick, Modifier) }
        }
    }
}

@Composable
private fun TypeButton(
    type: LookupOption,
    minHeight: Dp,
    onPick: (LookupOption) -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(TypeTileShape)
            .background(FieldTheme.raised)
            .border(1.dp, FieldTheme.strong, TypeTileShape)
            .clickable(role = Role.Button) { onPick(type) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        eventTypeIcon(type.name)?.let { Icon(it, contentDescription = null, tint = FieldTheme.textSecondary) }
        Text(type.name, style = TypeScale.bodyStrong, color = FieldTheme.textPrimary)
    }
}

/** A sign for the types people open in a hurry. The rest go by name alone. */
private fun eventTypeIcon(name: String): ImageVector? = when (name) {
    "תאונה" -> YzIcons.Car
    "תקוע" -> YzIcons.Alert
    "הפוך" -> YzIcons.Swap
    "נטוש" -> YzIcons.Flag
    else -> null
}

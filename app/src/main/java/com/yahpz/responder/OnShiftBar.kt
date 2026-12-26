package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yahpz.domain.CurrentShift
import com.yahpz.domain.LIVE_SHIFT_ACTIVE_STAMP
import com.yahpz.domain.ON_SHIFT_BAR_ACTION
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.onShiftBarNote
import com.yahpz.domain.onShiftBarTitle
import com.yahpz.domain.shiftWindowPhase
import com.yahpz.domain.showBar
import java.time.Instant
import kotlinx.coroutines.delay

/** The live shift as the navigation shows it. Null while there is nothing to say. */
data class OnShiftNotice(val title: String, val note: String, val live: Boolean, val onOpen: () -> Unit)

@Composable
fun rememberMinuteClock(): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(CLOCK_TICK_MS)
            now = Instant.now()
        }
    }
    return now
}

/** [onShiftScreen]: the shift's own screen is on show, so the bar has nothing to add. */
fun onShiftNotice(shift: CurrentShift?, now: Instant, onShiftScreen: Boolean, onOpen: () -> Unit): OnShiftNotice? {
    if (shift == null) return null
    val phase = shiftWindowPhase(shift.startsAt, shift.endsAt, now)
    if (!showBar(phase, onShiftScreenOfThisShift = onShiftScreen)) return null
    return OnShiftNotice(
        title = onShiftBarTitle(shift, phase),
        note = onShiftBarNote(shift, phase, now),
        live = phase == ShiftPhase.ACTIVE,
        onOpen = onOpen,
    )
}

/** Stays over the navigation while a shift runs. The whole bar opens the shift. */
@Composable
fun OnShiftBar(notice: OnShiftNotice, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(4.dp, shape)
            .background(FieldTheme.navy, shape)
            .clip(shape)
            .clickable(onClickLabel = ON_SHIFT_BAR_ACTION, role = Role.Button, onClick = notice.onOpen)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (notice.live) Beacon() else Icon(YzIcons.Clock, null, tint = FieldTheme.onNavyMuted, modifier = Modifier.size(20.dp))
        Text(
            notice.title,
            style = TypeScale.metaStrong,
            color = FieldTheme.onNavy,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(notice.note, style = TypeScale.meta, color = FieldTheme.onNavyMuted, maxLines = 1)
    }
}

/** The same shift on the side rail: the light and one word. */
@Composable
fun OnShiftRailItem(notice: OnShiftNotice) {
    Column(
        modifier = Modifier
            .width(80.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = ON_SHIFT_BAR_ACTION, role = Role.Button, onClick = notice.onOpen)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${notice.title}, ${notice.note}" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        if (notice.live) Beacon() else Icon(YzIcons.Clock, null, tint = FieldTheme.textSecondary, modifier = Modifier.size(20.dp))
        Text(
            if (notice.live) LIVE_SHIFT_ACTIVE_STAMP else RAIL_FINISHING_LABEL,
            style = TypeScale.micro.copy(fontWeight = FontWeight.Bold),
            color = FieldTheme.textPrimary,
        )
    }
}

private const val RAIL_FINISHING_LABEL = "להשלמה"

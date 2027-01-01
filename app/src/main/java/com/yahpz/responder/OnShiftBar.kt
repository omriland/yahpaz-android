package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yahpz.domain.CurrentShift
import com.yahpz.domain.ON_SHIFT_BAR_ACTION
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.onShiftBarNote
import com.yahpz.domain.onShiftBarTitle
import com.yahpz.domain.postponedUntilClock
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

/** Runs once when the shift's hours are over: everything may already be documented, and then the bar has to go. */
@Composable
fun OnShiftEnded(shift: CurrentShift?, now: Instant, onEnded: () -> Unit) {
    val endedShiftId = shift?.takeIf { shiftWindowPhase(it.startsAt, it.endsAt, now) == ShiftPhase.FINISHING }?.id
    LaunchedEffect(endedShiftId) {
        if (endedShiftId != null) onEnded()
    }
}

/** On the blue head of the main screens while a shift runs. The whole bar opens the shift. */
@Composable
fun OnShiftBar(notice: OnShiftNotice, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(FieldTheme.go)
            .clickable(onClickLabel = ON_SHIFT_BAR_ACTION, role = Role.Button, onClick = notice.onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(if (notice.live) YzIcons.Shifts else YzIcons.Clock, null, tint = FieldTheme.onGo, modifier = Modifier.size(20.dp))
        Text(
            notice.title,
            style = TypeScale.metaStrong,
            color = FieldTheme.onGo,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(notice.note, style = TypeScale.meta, color = FieldTheme.onGo, maxLines = 1)
        Icon(YzIcons.Chevron, null, tint = FieldTheme.onGo, modifier = Modifier.size(20.dp))
    }
}

/** On the blue head while a postponed signing runs. The whole bar goes to the signing. */
@Composable
fun PostponedSigningBar(untilMs: Long, onSign: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(FieldTheme.navyRaised)
            .clickable(role = Role.Button, onClick = onSign)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(YzIcons.Document, null, tint = FieldTheme.onNavy, modifier = Modifier.size(20.dp))
        Text("החתימה נדחתה עד ${postponedUntilClock(untilMs)}", style = TypeScale.metaStrong, color = FieldTheme.onNavy, modifier = Modifier.weight(1f))
        Text("לחתימה", style = TypeScale.metaStrong, color = FieldTheme.onNavy)
        Icon(YzIcons.Chevron, null, tint = FieldTheme.onNavy, modifier = Modifier.size(20.dp))
    }
}

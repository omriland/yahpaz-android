package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yahpz.domain.KM_FUEL_HINT
import com.yahpz.domain.KM_WAITS_FOR_MANAGER_HINT
import com.yahpz.domain.kmWaitsForManager

private const val ERASE = "erase"
private val PAD_ROWS = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", ERASE))

/** One number in large, with its own keys, so the phone's keyboard never covers the save button. */
@Composable
internal fun KmPad(value: String, error: String?, onChange: (String) -> Unit, onEnter: () -> Unit) = NumberPad(
    value = value,
    status = when {
        error != null -> WorkStatus(error, StatusTone.BAD, YzIcons.Alert)
        kmWaitsForManager(value) -> WorkStatus(KM_WAITS_FOR_MANAGER_HINT, StatusTone.DUE, YzIcons.Clock)
        else -> WorkStatus(KM_FUEL_HINT)
    },
    unit = "ק״מ",
    clean = ::kmForInput,
    onChange = onChange,
    onEnter = onEnter,
)

@Composable
internal fun NumberPad(
    value: String,
    status: WorkStatus,
    clean: (String) -> String,
    onChange: (String) -> Unit,
    onEnter: () -> Unit,
    unit: String? = null,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // Fast taps come before the screen redraws with the new [value], so the pad keeps count itself.
    val typed = remember { mutableStateOf(value) }
    SideEffect { typed.value = value }
    fun press(key: String) {
        typed.value = if (key == ERASE) typed.value.dropLast(1) else clean(typed.value + key)
        onChange(typed.value)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val digit = event.utf16CodePoint.toChar()
                when {
                    event.key == Key.Enter || event.key == Key.NumPadEnter -> onEnter()
                    event.key == Key.Backspace -> press(ERASE)
                    digit in '0'..'9' -> press(digit.toString())
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusRequester(focus)
            .focusable(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(value.ifEmpty { "0" }, unit).joinToString(" ")
                liveRegion = LiveRegionMode.Polite
            },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                value.ifEmpty { "0" },
                style = TypeScale.numeric.copy(fontSize = if (unit == null) 48.sp else 60.sp, lineHeight = 68.sp, fontWeight = FontWeight.Bold),
                color = if (value.isEmpty()) FieldTheme.textMuted else FieldTheme.textPrimary,
                modifier = Modifier.alignByBaseline(),
            )
            if (unit != null) Text(unit, style = TypeScale.title, color = FieldTheme.textMuted, modifier = Modifier.alignByBaseline())
        }
        StatusLine(status)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PAD_ROWS.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { key -> PadKey(key, onPress = { press(key) }, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PadKey(key: String, onPress: () -> Unit, modifier: Modifier) {
    if (key.isEmpty()) {
        Box(modifier)
        return
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(FieldTheme.sunken, shape)
            .clickable(role = Role.Button, onClick = onPress)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (key == ERASE) {
            Icon(YzIcons.Back, contentDescription = "מחיקת ספרה", tint = FieldTheme.textPrimary)
        } else {
            Text(key, style = TypeScale.title, color = FieldTheme.textPrimary)
        }
    }
}

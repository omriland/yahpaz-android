package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AvailabilityStatus
import com.yahpz.domain.IMPERSONATION_AVAILABILITY_LOCKED
import com.yahpz.domain.availabilityLabel
import com.yahpz.domain.availabilityReturnCaption
import com.yahpz.domain.effectiveAvailability
import com.yahpz.domain.israelToday
import com.yahpz.domain.returnDateToInput
import kotlinx.coroutines.launch

private const val AVAILABILITY_TITLE = "זמינות"
private const val AVAILABILITY_HINT = "הסטטוס יוצג לאחמ״ש בשיבוץ לאירוע."

/** The person's availability with its switch. Turning it off asks until when; turning it on needs no question. */
@Composable
fun AvailabilityBlock(
    profile: ProfileRecord?,
    locked: Boolean,
    save: suspend (AvailabilityStatus, String?) -> String?,
) {
    if (profile == null) return
    val scope = rememberCoroutineScope()
    var pausing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val effective = effectiveAvailability(profile.availability, profile.availableFrom, israelToday())
    val available = effective == AvailabilityStatus.AVAILABLE
    val until = if (available) null else availabilityReturnCaption(profile.availableFrom)

    RecordGroup {
        Column {
            SwitchRow(
                title = "$AVAILABILITY_TITLE: ${availabilityLabel(effective)}",
                checked = available,
                enabled = !locked && !saving,
                meta = when {
                    locked -> IMPERSONATION_AVAILABILITY_LOCKED
                    until != null -> "$until. $AVAILABILITY_HINT"
                    else -> AVAILABILITY_HINT
                },
                onCheckedChange = { turnOn ->
                    error = null
                    if (!turnOn) {
                        pausing = true
                    } else {
                        scope.launch {
                            saving = true
                            error = save(AvailabilityStatus.AVAILABLE, null)
                            saving = false
                        }
                    }
                },
            )
            if (!available && !locked) {
                YzButton("שינוי תאריך החזרה", { pausing = true }, look = ButtonLook.TEXT, icon = YzIcons.Calendar)
            }
            error?.let { InlineNote(it, Modifier.padding(bottom = 12.dp), tone = NoteTone.BAD) }
        }
    }
    if (pausing) {
        AdaptiveBottomSheet(onDismissRequest = { pausing = false }) {
            PauseAvailability(
                savedDate = profile.availableFrom?.takeIf { !available }.orEmpty(),
                save = { date -> save(AvailabilityStatus.UNAVAILABLE, date) },
                onClose = { pausing = false },
            )
        }
    }
}

@Composable
internal fun PauseAvailability(savedDate: String, save: suspend (String?) -> String?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var returnDate by remember { mutableStateOf(returnDateToInput(savedDate)) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    SheetBody("שינוי הזמינות ל״לא זמין״", sub = AVAILABILITY_HINT) {
        ReturnDateField(
            label = "תאריך חזרה",
            value = returnDate,
            onValueChange = {
                returnDate = it
                error = null
            },
            showCalendar = true,
            optional = true,
            error = error,
            help = "ניתן לבחור רק תאריך עתידי",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YzButton("ביטול", onClose, Modifier.weight(1f), look = ButtonLook.OUTLINE, enabled = !saving)
            YzButton(
                "שמירת זמינות",
                onClick = {
                    scope.launch {
                        saving = true
                        error = save(returnDate.ifBlank { null })
                        saving = false
                        if (error == null) onClose()
                    }
                },
                modifier = Modifier.weight(2f),
                busy = saving,
            )
        }
    }
}

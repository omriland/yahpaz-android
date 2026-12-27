package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.PERSONAL_CAR_ODOMETER_ADMIN_ONLY
import com.yahpz.domain.SHIFT_FILL_TITLE
import com.yahpz.domain.SHIFT_ODOMETER_OPTIONAL_HINT
import com.yahpz.domain.SHIFT_ODOMETER_SAVE_TITLE
import com.yahpz.domain.canEditShiftOdometer
import com.yahpz.domain.digitsOnly
import com.yahpz.domain.formatDate
import com.yahpz.domain.isShiftOdometerOptional
import com.yahpz.domain.odometerFieldLabel
import com.yahpz.domain.odometerTripLabel
import com.yahpz.domain.shiftOdometerError
import kotlinx.coroutines.launch

private fun odometerInput(value: Double?): String = when {
    value == null -> ""
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> value.toString()
}

/**
 * The shift's one odometer pair, as on the web shift form: either reading may be saved
 * alone, only a reversed pair is refused. Status follows on the server.
 */
@Composable
internal fun ShiftOdometerSheet(shift: ShiftListItem, app: AppModel, roles: List<String>, onDismiss: () -> Unit) {
    val mayEdit = canEditShiftOdometer(roles, shift.vehicleType)
    val unit = shift.readingsUnit
    val scope = rememberCoroutineScope()
    var start by remember(shift.id) { mutableStateOf(odometerInput(shift.odometerStart)) }
    var end by remember(shift.id) { mutableStateOf(odometerInput(shift.odometerEnd)) }
    var error by remember(shift.id) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(SHIFT_FILL_TITLE, sub = "${shift.title} · ${formatDate(shift.shiftDate)}") {
            when {
                !mayEdit -> NoteBox(PERSONAL_CAR_ODOMETER_ADMIN_ONLY, icon = YzIcons.Lock)
                isShiftOdometerOptional(shift.vehicleType) -> FieldNote(note = SHIFT_ODOMETER_OPTIONAL_HINT)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OdometerField(odometerFieldLabel("מד אוץ התחלה", unit), start, mayEdit) {
                    start = it
                    error = null
                }
                OdometerField(odometerFieldLabel("מד אוץ סיום", unit), end, mayEdit) {
                    end = it
                    error = null
                }
            }
            error?.let { NoteBox(it, tone = NoteTone.BAD) }
            LedgerRow("קילומטרים", odometerTripLabel(start, end, unit).orEmpty())
            if (mayEdit) {
                PrimaryButton(
                    title = SHIFT_ODOMETER_SAVE_TITLE,
                    busy = saving,
                    enabled = !saving,
                    large = true,
                    onClick = {
                        error = shiftOdometerError(start, end)
                        if (error == null) {
                            scope.launch {
                                saving = true
                                error = app.saveShiftOdometer(shift.id, start, end, unit)
                                saving = false
                                if (error == null) onDismiss()
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RowScope.OdometerField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) = FormField(
    label = label,
    value = value,
    onValueChange = { onChange(digitsOnly(it)) },
    modifier = Modifier.weight(1f),
    keyboardType = KeyboardType.Number,
    mono = true,
    enabled = enabled,
)

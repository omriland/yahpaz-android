package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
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
import com.yahpz.domain.formatNumber
import com.yahpz.domain.isShiftOdometerOptional
import com.yahpz.domain.odometerDelta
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShiftOdometerSheet(shift: ShiftListItem, app: AppModel, roles: List<String>, onDismiss: () -> Unit) {
    val mayEdit = canEditShiftOdometer(roles, shift.vehicleType)
    val scope = rememberCoroutineScope()
    var start by remember(shift.id) { mutableStateOf(odometerInput(shift.odometerStart)) }
    var end by remember(shift.id) { mutableStateOf(odometerInput(shift.odometerEnd)) }
    var error by remember(shift.id) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .padding(16.dp)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(SHIFT_FILL_TITLE, style = TypeScale.section, color = FieldTheme.textPrimary)
            Text(
                "${shift.title} · ${formatDate(shift.shiftDate)}",
                style = TypeScale.caption,
                color = FieldTheme.textMuted,
            )
            when {
                !mayEdit -> Text(PERSONAL_CAR_ODOMETER_ADMIN_ONLY, style = TypeScale.body, color = FieldTheme.textSecondary)
                isShiftOdometerOptional(shift.vehicleType) ->
                    Text(SHIFT_ODOMETER_OPTIONAL_HINT, style = TypeScale.caption, color = FieldTheme.textSecondary)
            }
            FormField(
                label = "מד אוץ התחלה",
                value = start,
                onValueChange = {
                    start = digitsOnly(it)
                    error = null
                },
                keyboardType = KeyboardType.Number,
                mono = true,
                enabled = mayEdit,
            )
            FormField(
                label = "מד אוץ סיום",
                value = end,
                onValueChange = {
                    end = digitsOnly(it)
                    error = null
                },
                keyboardType = KeyboardType.Number,
                mono = true,
                enabled = mayEdit,
                error = error,
            )
            LedgerRow("קילומטרים", odometerDelta(start, end)?.let { formatNumber(it) }.orEmpty())
            if (mayEdit) PrimaryButton(
                title = SHIFT_ODOMETER_SAVE_TITLE,
                busy = saving,
                onClick = {
                    shiftOdometerError(start, end)?.let {
                        error = it
                        return@PrimaryButton
                    }
                    scope.launch {
                        saving = true
                        val failed = app.saveShiftOdometer(shift.id, start, end)
                        saving = false
                        if (failed == null) onDismiss() else error = failed
                    }
                },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}


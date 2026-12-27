package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.OdometerUnit
import com.yahpz.domain.ReportField
import com.yahpz.domain.digitsOnly
import com.yahpz.domain.formatPlate
import com.yahpz.domain.odometerFieldLabel
import com.yahpz.domain.odometerTripLabel
import com.yahpz.domain.treatmentDetailCounter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val ODOMETER_DIGITS = 7

/** The drawer that finishes a report by asking only for what it still misses. */
@Composable
internal fun ReportFillSheet(
    request: ReportFillRequest,
    ui: AppUiState,
    actions: ReportFillActions,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var report by remember(request) { mutableStateOf<OpenReport?>(null) }
    var values by remember(request) { mutableStateOf(ReportValues()) }
    var errors by remember(request) { mutableStateOf(emptyMap<ReportField, String>()) }
    var failed by remember(request) { mutableStateOf(false) }
    var attempt by remember(request) { mutableStateOf(0) }
    var saving by remember(request) { mutableStateOf(false) }
    var refusal by remember(request) { mutableStateOf<String?>(null) }

    fun openWhole() {
        onDismiss()
        actions.openWhole(request.eventId, request.shiftBorn)
    }
    LaunchedEffect(request, attempt) {
        failed = false
        try {
            val loaded = actions.load(request)
            if (loaded == null) {
                openWhole()
            } else {
                report = loaded
                values = loaded.values
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
    fun edit(next: ReportValues) {
        values = next
        errors = emptyMap()
        refusal = null
    }
    fun finish() {
        val open = report ?: return
        if (saving) return
        val missing = open.gapsOf(values)
        errors = missing.filterKeys { it in request.asked }
        if (errors.isNotEmpty()) return
        if (missing.isNotEmpty()) {
            // Something else went missing since the list was drawn.
            open.keep(values)
            openWhole()
            return
        }
        scope.launch {
            saving = true
            val outcome = try {
                open.finish(values)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                ReportFinish.Refused("השמירה נכשלה. בדקו את החיבור ונסו שוב.")
            }
            saving = false
            when (outcome) {
                ReportFinish.Done -> {
                    actions.showToast("הדיווח הושלם")
                    onDismiss()
                }
                ReportFinish.NeedsWholeReport -> openWhole()
                is ReportFinish.Refused -> refusal = outcome.message
            }
        }
    }
    fun leave() {
        if (saving) return
        report?.keep?.invoke(values)
        onDismiss()
    }

    AdaptiveBottomSheet(onDismissRequest = ::leave) {
        val event = findEvent(ui, request.eventId)
        val about = listOfNotNull(event?.typeLabel, event?.road?.name?.let(::roadLabel), event?.location?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
        val unit = report?.unitOf?.invoke(values) ?: OdometerUnit.KM
        SheetBody(request.asked.singleOrNull()?.labelIn(unit) ?: "השלמת פרטים", sub = about, scrolls = false) {
            val open = report
            when {
                failed -> GhostButton("הפרטים לא נטענו. ניסיון נוסף", onClick = { attempt++ })
                open == null -> LoadingBlock("טוען את הדיווח…")
                else -> {
                    ReportFields(request.asked, values, unit, errors, open.cars, ui, ::edit, ::finish)
                    refusal?.let { NoteBox(it, tone = NoteTone.BAD) }
                    PrimaryButton("סיום דיווח", onClick = ::finish, busy = saving, icon = YzIcons.Check)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ReportFields(
    asked: List<ReportField>,
    values: ReportValues,
    unit: OdometerUnit,
    errors: Map<ReportField, String>,
    cars: List<ResponderVehicle>,
    ui: AppUiState,
    onChange: (ReportValues) -> Unit,
    onEnter: () -> Unit,
) {
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (asked == listOf(ReportField.ODOMETER_END)) {
            NumberPad(
                value = values.odometerEnd,
                status = endReadingStatus(values, unit, errors[ReportField.ODOMETER_END]),
                clean = { digitsOnly(it).take(ODOMETER_DIGITS) },
                onChange = { onChange(values.copy(odometerEnd = it)) },
                onEnter = onEnter,
            )
            return@Column
        }
        CompositionLocalProvider(LocalFieldLabelHidden provides (asked.size == 1)) {
            asked.forEach { ReportFieldInput(it, values, unit, errors[it], cars, ui, onChange) }
        }
    }
}

private fun ReportField.labelIn(unit: OdometerUnit): String = when (this) {
    ReportField.ODOMETER_START, ReportField.ODOMETER_END -> odometerFieldLabel(label, unit)
    else -> label
}

private fun endReadingStatus(values: ReportValues, unit: OdometerUnit, error: String?): WorkStatus {
    if (error != null) return WorkStatus(error, StatusTone.BAD, YzIcons.Alert)
    val distance = odometerTripLabel(values.odometerStart, values.odometerEnd, unit)
        ?: return WorkStatus("${ReportField.ODOMETER_START.labelIn(unit)}: ${values.odometerStart}")
    return WorkStatus("$distance לפי מד האוץ", StatusTone.DONE, YzIcons.Check)
}

@Composable
private fun ReportFieldInput(
    field: ReportField,
    values: ReportValues,
    unit: OdometerUnit,
    error: String?,
    cars: List<ResponderVehicle>,
    ui: AppUiState,
    onChange: (ReportValues) -> Unit,
) {
    when (field) {
        ReportField.CAR -> FieldFrame(field.label, error = error) {
            ChipFlow {
                cars.forEach { car ->
                    val name = listOf(car.model, formatPlate(car.plate)).filter { it.isNotBlank() }.joinToString(" ")
                    YzChip(name, values.car == car.plate, { onChange(values.copy(car = car.plate)) }, role = Role.RadioButton)
                }
            }
        }
        ReportField.ODOMETER_START -> ReadingField(field.labelIn(unit), values.odometerStart, error) { onChange(values.copy(odometerStart = it)) }
        ReportField.ODOMETER_END -> ReadingField(field.labelIn(unit), values.odometerEnd, error) { onChange(values.copy(odometerEnd = it)) }
        ReportField.ROAD -> InlineLookup(field.label, ui.lookups.roads, values.roadId, error) { onChange(values.copy(roadId = it)) }
        ReportField.LOCATION ->
            FormField(field.label, values.location, { onChange(values.copy(location = it)) }, error = error, placeholder = "מחלף, צומת או כתובת")
        ReportField.ROUTE ->
            FormField(field.label, values.route, { onChange(values.copy(route = it)) }, error = error, placeholder = "דרך צומת וכביש")
        ReportField.DETAIL -> {
            val counter = treatmentDetailCounter(values.detail)
            FormArea(
                field.label,
                values.detail,
                { onChange(values.copy(detail = it)) },
                error = error,
                counter = counter.text,
                counterMet = counter.met,
            )
        }
    }
}

@Composable
private fun ReadingField(label: String, value: String, error: String?, onChange: (String) -> Unit) = FormField(
    label = label,
    value = value,
    onValueChange = { onChange(digitsOnly(it).take(ODOMETER_DIGITS)) },
    keyboardType = KeyboardType.Number,
    mono = true,
    error = error,
)

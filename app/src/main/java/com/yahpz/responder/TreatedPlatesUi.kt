package com.yahpz.responder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.PLATE_TYPE_LABEL
import com.yahpz.domain.PlateLookupHit
import com.yahpz.domain.PlateType
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.TypedPlateCheck
import com.yahpz.domain.VEHICLE_PHOTOS_BACK
import com.yahpz.domain.VEHICLE_PHOTOS_PROCEED
import com.yahpz.domain.VEHICLE_PHOTOS_TITLE
import com.yahpz.domain.canLookUpTypedPlate
import com.yahpz.domain.lookupPlate
import com.yahpz.domain.plateLabel
import com.yahpz.domain.resolveCarLogoSlug
import com.yahpz.domain.treatedVehicleTitle
import com.yahpz.domain.typedPlateAnswer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val ADD_PLATE = "הוספת רכב שטופל"
private const val LEFT_WHERE = "איפה הרכב הושאר"

/** The vehicles treated in this report: a list to read, and one row that adds another in a sheet. */
@Composable
internal fun TreatedPlatesSection(
    plates: List<TreatedPlate>,
    pending: String,
    pendingType: PlateType,
    error: String?,
    readOnly: Boolean,
    onPendingChange: (String) -> Unit,
    onPendingTypeChange: (PlateType) -> Unit,
    onCommit: () -> Unit,
    onScanClick: () -> Unit,
    onRemove: (String) -> Unit,
    onLeftWhereChange: (String, String) -> Unit,
) {
    if (readOnly && plates.isEmpty()) return
    var adding by remember { mutableStateOf(false) }
    // The sheet closes once its number became a row.
    LaunchedEffect(plates.size) { adding = false }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead("רכבים שטופלו", count = plates.size.takeIf { it > 0 })
        RecordGroup {
            plates.forEach { row ->
                if (readOnly) {
                    TreatedPlateRow(row)
                } else {
                    TreatedPlateRow(row, onRemove = { onRemove(row.plateNumber) })
                    LeftWhereField(row, onChange = { onLeftWhereChange(row.plateNumber, it) })
                }
            }
            if (!readOnly && pending.isNotBlank() && !adding) {
                RecordRow(
                    title = "עוד לא נוסף",
                    meta = "הקישו כדי להשלים את ההוספה",
                    titleColor = FieldTheme.alert,
                    onClick = { adding = true },
                    leading = { LicensePlate(plate = pending, type = pendingType) },
                )
            }
            if (!readOnly) AddRow(ADD_PLATE) { adding = true }
        }
        error?.takeUnless { adding }?.let { InlineNote(it, tone = NoteTone.BAD) }
    }

    if (adding) {
        AddPlateSheet(
            pending = pending,
            type = pendingType,
            error = error,
            onPendingChange = onPendingChange,
            onTypeChange = onPendingTypeChange,
            onCommit = onCommit,
            onScan = {
                adding = false
                onScanClick()
            },
            onDismiss = { adding = false },
        )
    }
}

/** The last line of a list that can grow. */
@Composable
internal fun AddRow(title: String, enabled: Boolean = true, onClick: () -> Unit) {
    RecordRow(
        title = title,
        titleColor = if (enabled) FieldTheme.accent else FieldTheme.textMuted,
        onClick = onClick.takeIf { enabled },
        leading = { LeadIcon(YzIcons.Plus, tone = if (enabled) IconTone.ACCENT else IconTone.QUIET) },
    )
}

/** One treated vehicle. Without [onRemove] it is only read, and says where the vehicle was left. */
@Composable
private fun TreatedPlateRow(row: TreatedPlate, onRemove: (() -> Unit)? = null) {
    val leftWhere = row.leftWhere?.trim().orEmpty()
    val plateBelow = LocalConfiguration.current.screenWidthDp < PLATE_BESIDE_MIN_DP
    RecordRow(
        title = treatedVehicleTitle(row.manufacturer, row.model, row.color) ?: row.plateType.label,
        meta = "הושאר: $leftWhere".takeIf { onRemove == null && leftWhere.isNotEmpty() },
        leading = row.logoSlug?.let { slug -> { CarLogo(slug) } },
        below = if (plateBelow) ({ LicensePlate(plate = row.plateNumber, type = row.plateType) }) else null,
        trailing = {
            if (!plateBelow) LicensePlate(plate = row.plateNumber, type = row.plateType)
            if (onRemove != null) {
                YzIconButton(
                    YzIcons.Close,
                    label = "הסרת מספר ${plateLabel(row.plateType, row.plateNumber)}",
                    onClick = onRemove,
                    tint = FieldTheme.textMuted,
                )
            }
        },
    )
}

/** Open right under its vehicle, like on the website. Each letter goes into the report, which saves itself. */
@Composable
private fun LeftWhereField(row: TreatedPlate, onChange: (String) -> Unit) {
    FormField(
        label = LEFT_WHERE,
        value = row.leftWhere.orEmpty(),
        onValueChange = onChange,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
        imeAction = ImeAction.Done,
        optional = true,
        placeholder = "למשל: שוליים, חניון גרר",
    )
}

@Composable
private fun AddPlateSheet(
    pending: String,
    type: PlateType,
    error: String?,
    onPendingChange: (String) -> Unit,
    onTypeChange: (PlateType) -> Unit,
    onCommit: () -> Unit,
    onScan: () -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(ADD_PLATE) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(PLATE_TYPE_LABEL, style = TypeScale.label, color = FieldTheme.textSecondary)
                ChipRow(Modifier.selectableGroup()) {
                    PlateType.entries.forEach { option ->
                        YzChip(option.label, selected = option == type, onClick = { onTypeChange(option) }, role = Role.RadioButton)
                    }
                }
            }
            FormField(
                label = "מספר הרכב",
                value = pending,
                onValueChange = onPendingChange,
                keyboardType = if (type.allowsLetters) KeyboardType.Text else KeyboardType.Number,
                mono = true,
                ltr = true,
                error = error,
                imeAction = ImeAction.Done,
                onSubmit = onCommit,
                placeholder = type.numberHint,
                suffix = type.letters.takeIf { it.isNotEmpty() }?.let { "-$it" },
            )
            TypedPlateLine(rememberTypedPlateCheck(type, pending))
            PrimaryButton(title = "הוספה", onClick = onCommit, icon = YzIcons.Plus, enabled = pending.isNotBlank())
            // The scanner reads yellow plates only.
            if (type == PlateType.YELLOW) GhostButton(title = "סריקה ניסיונית", onClick = onScan, icon = YzIcons.Scan)
        }
    }
}

/** Long enough to not ask the registry about every digit. */
private const val TYPED_PLATE_DEBOUNCE_MS = 400L

@Composable
private fun rememberTypedPlateCheck(type: PlateType, typed: String): TypedPlateCheck {
    val lookUp = LocalPlateLookup.current
    val check by produceState<TypedPlateCheck>(TypedPlateCheck.Idle, type, typed) {
        value = TypedPlateCheck.Idle
        if (!canLookUpTypedPlate(type, typed)) return@produceState
        delay(TYPED_PLATE_DEBOUNCE_MS)
        value = TypedPlateCheck.Checking
        value = typedPlateAnswer(typed, lookUp(typed))
    }
    return check
}

/** Which vehicle the typed number belongs to, so a wrong digit shows before the vehicle is added. */
@Composable
private fun TypedPlateLine(check: TypedPlateCheck) {
    when (check) {
        TypedPlateCheck.Idle -> Unit
        TypedPlateCheck.Checking -> InlineNote("בודקים את המספר…", tone = NoteTone.INFO)
        TypedPlateCheck.NotFound -> InlineNote("לא מצאנו את פרטי הרכב. כדאי לבדוק את המספר.", tone = NoteTone.WARN)
        is TypedPlateCheck.Found -> {
            val vehicle = check.vehicle
            RecordRow(
                title = treatedVehicleTitle(vehicle.manufacturer, vehicle.model, vehicle.color) ?: "הרכב נמצא",
                meta = "זה הרכב לפי מספר הרישוי",
                leading = resolveCarLogoSlug(vehicle.manufacturer)?.let { slug -> { CarLogo(slug) } },
            )
        }
    }
}

private val PlateType.numberHint: String
    get() = when (this) {
        PlateType.YELLOW -> "xx-xxx-xx"
        PlateType.EMBASSY -> "12CD345"
        else -> "123456"
    }

/** "לא צורפו תמונות לרכבים הבאים:" before a save; used by the fill and the shift-born report. */
@Composable
internal fun VehiclePhotosPromptSheet(
    plates: List<TreatedPlate>,
    note: String? = null,
    onBack: () -> Unit,
    onProceed: () -> Unit,
) {
    AdaptiveBottomSheet(onDismissRequest = onBack) {
        SheetBody(VEHICLE_PHOTOS_TITLE, sub = note) {
            RecordGroup { plates.forEach { TreatedPlateRow(it) } }
            ReportButtons(
                primaryTitle = VEHICLE_PHOTOS_BACK,
                onPrimary = onBack,
                secondaryTitle = VEHICLE_PHOTOS_PROCEED,
                onSecondary = onProceed,
            )
        }
    }
}

/** Reads the vehicle registry. Tests and previews put their own answer here. */
internal val LocalPlateLookup = staticCompositionLocalOf<suspend (String) -> PlateLookupHit?> {
    { number -> withContext(Dispatchers.IO) { lookupPlate(number) } }
}

/** The registry's model and colour. It knows only yellow plates, and no answer is not an error. */
internal suspend fun lookUpTreatedPlate(plate: TreatedPlate): PlateLookupHit? =
    if (plate.plateType == PlateType.YELLOW) withContext(Dispatchers.IO) { lookupPlate(plate.plateNumber) } else null

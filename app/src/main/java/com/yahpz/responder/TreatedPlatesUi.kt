package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yahpz.domain.PLATE_TYPE_LABEL
import com.yahpz.domain.PlateLookupHit
import com.yahpz.domain.PlateType
import com.yahpz.domain.TreatedPlate
import com.yahpz.domain.VEHICLE_PHOTOS_BACK
import com.yahpz.domain.VEHICLE_PHOTOS_PROCEED
import com.yahpz.domain.VEHICLE_PHOTOS_TITLE
import com.yahpz.domain.lookupPlate
import com.yahpz.domain.plateLabel
import com.yahpz.domain.treatedPlateCaption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("מספרי כלי רכב", style = TypeScale.label, color = FieldTheme.textSecondary)
        plates.forEach { row ->
            TreatedPlateCard(
                row = row,
                removable = !readOnly,
                onRemove = onRemove,
                onLeftWhereChange = onLeftWhereChange,
            )
        }
        if (!readOnly) {
            TreatedPlateAddRow(
                pending = pending,
                type = pendingType,
                error = error,
                onPendingChange = onPendingChange,
                onTypeChange = onPendingTypeChange,
                onCommit = onCommit,
                onScanClick = onScanClick,
            )
        }
    }
}

@Composable
private fun TreatedPlateAddRow(
    pending: String,
    type: PlateType,
    error: String?,
    onPendingChange: (String) -> Unit,
    onTypeChange: (PlateType) -> Unit,
    onCommit: () -> Unit,
    onScanClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlateTypeChips(selected = type, onSelect = onTypeChange)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlateNumberField(
                value = pending,
                type = type,
                hasError = error != null,
                onChange = onPendingChange,
                onDone = onCommit,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCommit,
                modifier = Modifier
                    .height(FormControlHeight)
                    .border(1.dp, FieldTheme.strong, RoundedCornerShape(4.dp)),
            ) {
                Text("הוספה", style = TypeScale.bodyStrong, color = FieldTheme.accent)
            }
        }
        error?.let { Text(it, style = TypeScale.caption, color = FieldTheme.alert) }
        // The scanner reads yellow plates only.
        if (type == PlateType.YELLOW) ScanPlateButton(onScanClick)
    }
}

/** One row that scrolls sideways, so the types never push the number field off a small screen. */
@Composable
private fun PlateTypeChips(selected: PlateType, onSelect: (PlateType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(PLATE_TYPE_LABEL, style = TypeScale.label, color = FieldTheme.textSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlateType.entries.forEach { type ->
                PlateTypeChip(type, selected = type == selected, onSelect = { onSelect(type) })
            }
        }
    }
}

@Composable
private fun PlateTypeChip(type: PlateType, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .background(if (selected) FieldTheme.accentSubtle else FieldTheme.raised, shape)
            .border(1.dp, if (selected) FieldTheme.accent else FieldTheme.strong, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 12.dp),
    ) {
        Text(
            type.label,
            style = if (selected) TypeScale.bodyStrong else TypeScale.body,
            color = if (selected) FieldTheme.accent else FieldTheme.textSecondary,
        )
    }
}

private val PlateType.numberHint: String
    get() = when (this) {
        PlateType.YELLOW -> "xx-xxx-xx"
        PlateType.EMBASSY -> "12CD345"
        else -> "123456"
    }

@Composable
private fun PlateNumberField(
    value: String,
    type: PlateType,
    hasError: Boolean,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        TextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TypeScale.numeric,
            placeholder = { Text(type.numberHint, style = TypeScale.numeric, color = FieldTheme.textMuted) },
            suffix = type.letters.takeIf { it.isNotEmpty() }?.let { letters ->
                { Text("-$letters", style = TypeScale.bodyStrong, color = FieldTheme.textPrimary) }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = if (type.allowsLetters) KeyboardType.Text else KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    onDone()
                },
            ),
            colors = treatedPlateFieldColors(),
            modifier = modifier
                .height(FormControlHeight)
                .semantics { contentDescription = "מספר ${type.label}" }
                .border(1.dp, if (hasError) FieldTheme.alert else FieldTheme.strong, RoundedCornerShape(4.dp)),
        )
    }
}

@Composable
private fun ScanPlateButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(FormControlHeight)
            .border(1.dp, FieldTheme.strong, RoundedCornerShape(4.dp)),
    ) {
        Icon(
            imageVector = Icons.Outlined.PhotoCamera,
            contentDescription = null,
            tint = FieldTheme.accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text("סריקה ניסיונית", style = TypeScale.bodyStrong, color = FieldTheme.accent)
    }
}

@Composable
private fun TreatedPlateCard(
    row: TreatedPlate,
    removable: Boolean,
    onRemove: (String) -> Unit,
    onLeftWhereChange: (String, String) -> Unit,
) {
    val caption = treatedPlateCaption(model = row.model, color = row.color)
    val leftWhere = row.leftWhere.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FieldTheme.raised, RoundedCornerShape(8.dp))
            .border(1.dp, FieldTheme.hairline, RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LicensePlate(plate = row.plateNumber, type = row.plateType)
            CarLogo(slug = row.logoSlug)
            Spacer(Modifier.weight(1f))
            if (removable) {
                IconButton(
                    onClick = { onRemove(row.plateNumber) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "הסרת מספר ${plateLabel(row.plateType, row.plateNumber)}",
                        tint = FieldTheme.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (caption != null) {
            Text(
                text = caption,
                style = TypeScale.body,
                color = FieldTheme.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (removable) {
            TextField(
                value = leftWhere,
                onValueChange = { onLeftWhereChange(row.plateNumber, it) },
                singleLine = true,
                textStyle = TypeScale.body,
                placeholder = {
                    Text("איפה הרכב הושאר", style = TypeScale.body, color = FieldTheme.textMuted)
                },
                colors = treatedPlateFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FormControlHeight)
                    .border(1.dp, FieldTheme.strong, RoundedCornerShape(4.dp)),
            )
        } else if (leftWhere.isNotEmpty()) {
            Text(
                text = leftWhere,
                style = TypeScale.body,
                color = FieldTheme.textSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun treatedPlateFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = FieldTheme.raised,
    unfocusedContainerColor = FieldTheme.raised,
    disabledContainerColor = FieldTheme.raised,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    focusedTextColor = FieldTheme.textPrimary,
    unfocusedTextColor = FieldTheme.textPrimary,
)

/** "לא צורפו תמונות לרכבים הבאים:" before a save; used by the fill and the shift-born report. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VehiclePhotosPromptSheet(
    plates: List<TreatedPlate>,
    note: String? = null,
    onBack: () -> Unit,
    onProceed: () -> Unit,
) {
    AdaptiveBottomSheet(onDismissRequest = onBack) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(VEHICLE_PHOTOS_TITLE, style = TypeScale.section, color = FieldTheme.textPrimary)
            plates.forEach { plate ->
                TreatedPlateCard(
                    row = plate,
                    removable = false,
                    onRemove = {},
                    onLeftWhereChange = { _, _ -> },
                )
            }
            note?.let { Text(it, style = TypeScale.body, color = FieldTheme.textSecondary) }
            ReportButtons(
                primaryTitle = VEHICLE_PHOTOS_BACK,
                onPrimary = onBack,
                secondaryTitle = VEHICLE_PHOTOS_PROCEED,
                onSecondary = onProceed,
            )
        }
    }
}

/** The registry's model and colour. It knows only yellow plates, and no answer is not an error. */
internal suspend fun lookUpTreatedPlate(plate: TreatedPlate): PlateLookupHit? =
    if (plate.plateType == PlateType.YELLOW) withContext(Dispatchers.IO) { lookupPlate(plate.plateNumber) } else null

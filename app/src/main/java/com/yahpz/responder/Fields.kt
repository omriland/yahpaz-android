package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yahpz.domain.EventFormFieldNoteId
import com.yahpz.domain.TIME_NOW_LABEL
import com.yahpz.domain.applyReturnDateKeystroke
import com.yahpz.domain.applyTimeKeystroke
import com.yahpz.domain.eventFormFieldNote
import com.yahpz.domain.isoDateToUtcMillis
import com.yahpz.domain.israelNowTime
import com.yahpz.domain.shouldAdvanceAfterTimeEntry
import com.yahpz.domain.utcMillisToReturnDateInput

/** Shared control height so paired form fields line up. */
val FormControlHeight = 56.dp
val fieldShape = RoundedCornerShape(12.dp)
private val fieldCorner = 12.dp

const val FIELD_NEEDED_TAG = "חסר"

/** A field that still has to be filled is outlined with dashes, like an empty line on a paper form. */
fun Modifier.dashedOutline(color: Color, corner: Dp, width: Dp = 1.5.dp): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(corner.toPx()),
        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
    )
}

/** The outline every input shares. */
fun Modifier.fieldOutline(focused: Boolean = false, error: Boolean = false, needed: Boolean = false): Modifier = when {
    error -> border(if (focused) 2.dp else 1.5.dp, FieldTheme.alert, fieldShape)
    focused -> border(2.dp, FieldTheme.accent, fieldShape)
    needed -> dashedOutline(FieldTheme.strong, fieldCorner)
    else -> border(1.5.dp, FieldTheme.strong, fieldShape)
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, needed: Boolean = false, optional: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, style = TypeScale.label, color = FieldTheme.textPrimary, modifier = Modifier.weight(1f, fill = false))
        if (optional) Text("(לא חובה)", style = TypeScale.meta, color = FieldTheme.textMuted)
        if (needed) NeededTag()
    }
}

@Composable
fun NeededTag(modifier: Modifier = Modifier) {
    Text(
        FIELD_NEEDED_TAG,
        style = TypeScale.micro,
        color = FieldTheme.partial,
        modifier = modifier.dashedOutline(FieldTheme.partial, 4.dp, 1.dp).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}


/** On when a sheet's title already names its only field. The name stays for screen readers. */
internal val LocalFieldLabelHidden = compositionLocalOf { false }

/** Label above, control, then what is wrong or what helps. */
@Composable
fun FieldFrame(
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    help: String? = null,
    needed: Boolean = false,
    optional: Boolean = false,
    labelEnd: (@Composable () -> Unit)? = null,
    control: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (labelEnd != null || (label.isNotEmpty() && !LocalFieldLabelHidden.current)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FieldLabel(label, Modifier.weight(1f), needed = needed, optional = optional)
                labelEnd?.invoke()
            }
        }
        control()
        when {
            error != null -> Text(error, style = TypeScale.caption, color = FieldTheme.alert)
            help != null -> Text(help, style = TypeScale.caption, color = FieldTheme.textMuted)
        }
    }
}

/** What stands around the typed text: hint, icon, unit and an action at the end. */
@Composable
private fun InputBox(
    empty: Boolean,
    placeholder: String?,
    style: TextStyle,
    enabled: Boolean,
    focused: Boolean,
    error: Boolean,
    needed: Boolean,
    minHeight: Dp = FormControlHeight,
    leading: ImageVector? = null,
    suffix: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    innerTextField: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .background(FieldTheme.sunken, fieldShape)
            .fieldOutline(focused, error, needed && !focused)
            .padding(start = 14.dp, end = if (trailing == null) 14.dp else 4.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leading != null) Icon(leading, null, tint = FieldTheme.textSecondary, modifier = Modifier.size(20.dp))
        Box(
            Modifier
                .weight(1f)
                .then(if (singleLine) Modifier else Modifier.heightIn(min = minHeight).padding(vertical = 14.dp)),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
        ) {
            if (empty && placeholder != null) {
                Text(
                    placeholder,
                    style = style,
                    color = FieldTheme.textMuted,
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            innerTextField()
        }
        if (suffix != null) Text(suffix, style = TypeScale.meta, color = FieldTheme.textMuted)
        trailing?.invoke()
    }
}

/** Numbers, dates and addresses read left to right but sit where a Hebrew line starts. */
private fun TextStyle.leftToRight() = copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Right)

@Composable
fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    mono: Boolean = false,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    password: Boolean = false,
    onSubmit: (() -> Unit)? = null,
    enabled: Boolean = true,
    placeholder: String? = null,
    ltr: Boolean = false,
    needed: Boolean = false,
    optional: Boolean = false,
    help: String? = null,
    suffix: String? = null,
    leading: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    var passwordShown by remember { mutableStateOf(false) }
    val hidden = password && !passwordShown
    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboard?.hide()
        onSubmit?.invoke()
    }
    val base = TypeScale.numeric
    val style = if (ltr || mono || password) base.leftToRight() else base
    FieldFrame(label, modifier, error, help, needed = needed && value.isBlank(), optional = optional) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = style.copy(color = if (enabled) FieldTheme.textPrimary else FieldTheme.textSecondary),
            cursorBrush = SolidColor(FieldTheme.accent),
            interactionSource = interactions,
            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = !password && keyboardType != KeyboardType.Email,
                keyboardType = if (password && keyboardType == KeyboardType.Text) KeyboardType.Password else keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onDone = { dismissKeyboard() },
                onGo = { dismissKeyboard() },
                onSearch = { dismissKeyboard() },
                onSend = { dismissKeyboard() },
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
            ),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                InputBox(
                    empty = value.isEmpty(),
                    placeholder = placeholder,
                    // A Hebrew hint inside a left-to-right field still reads right to left.
                    style = base,
                    enabled = enabled,
                    focused = focused,
                    error = error != null,
                    needed = needed && value.isBlank(),
                    leading = leading,
                    suffix = suffix,
                    trailing = trailing ?: if (password) {
                        {
                            YzIconButton(
                                YzIcons.Eye,
                                if (passwordShown) "הסתרת הסיסמה" else "הצגת הסיסמה",
                                onClick = { passwordShown = !passwordShown },
                                tint = if (passwordShown) FieldTheme.accent else FieldTheme.textSecondary,
                            )
                        }
                    } else {
                        null
                    },
                    innerTextField = inner,
                )
            },
        )
    }
}

@Composable
fun ReturnDateField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    showCalendar: Boolean = false,
    error: String? = null,
    needed: Boolean = false,
    help: String? = null,
    optional: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showPicker by remember { mutableStateOf(false) }
    FormattedNumberField(
        label = label,
        value = value,
        format = ::applyReturnDateKeystroke,
        onFormatted = { _, next -> onValueChange(next) },
        modifier = modifier,
        placeholder = "30/12/2026",
        error = error,
        needed = needed,
        optional = optional,
        help = help,
        keyboardActions = KeyboardActions(
            onDone = {
                focusManager.clearFocus()
                keyboard?.hide()
            },
        ),
        trailing = if (showCalendar) {
            { YzIconButton(YzIcons.Calendar, "בחירת תאריך", onClick = { showPicker = true }, tint = FieldTheme.accent) }
        } else {
            null
        },
    )
    if (showPicker) {
        HoldsSigning()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = isoDateToUtcMillis(value))
        val colors = DatePickerDefaults.colors(containerColor = FieldTheme.over)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            colors = colors,
            confirmButton = {
                YzButton("אישור", look = ButtonLook.TEXT, onClick = {
                    datePickerState.selectedDateMillis?.let { millis -> onValueChange(utcMillisToReturnDateInput(millis)) }
                    showPicker = false
                })
            },
            dismissButton = { YzButton("ביטול", look = ButtonLook.TEXT, onClick = { showPicker = false }) },
        ) {
            DatePicker(state = datePickerState, colors = colors)
        }
    }
}

@Composable
fun TimeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    focusRequester: FocusRequester? = null,
    onFourDigitsComplete: (() -> Unit)? = null,
    showNow: Boolean = false,
    error: String? = null,
    needed: Boolean = false,
    optional: Boolean = false,
    help: String? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    FormattedNumberField(
        label = label,
        value = value,
        format = ::applyTimeKeystroke,
        onFormatted = { previous, next ->
            onValueChange(next)
            if (shouldAdvanceAfterTimeEntry(previous, next)) onFourDigitsComplete?.invoke()
        },
        modifier = modifier,
        placeholder = placeholder,
        error = error,
        needed = needed,
        optional = optional,
        help = help,
        imeAction = imeAction,
        focusRequester = focusRequester,
        keyboardActions = KeyboardActions(
            onDone = {
                focusManager.clearFocus()
                keyboard?.hide()
            },
            onNext = { onFourDigitsComplete?.invoke() },
        ),
        trailing = if (showNow) {
            { YzButton(TIME_NOW_LABEL, look = ButtonLook.TEXT, onClick = { onValueChange(israelNowTime()) }) }
        } else {
            null
        },
    )
}

/** A date or a time: digits only, with the separators put in while typing. */
@Composable
private fun FormattedNumberField(
    label: String,
    value: String,
    format: (previous: String, next: String) -> String,
    onFormatted: (previous: String, next: String) -> Unit,
    modifier: Modifier,
    placeholder: String?,
    error: String?,
    needed: Boolean,
    optional: Boolean,
    help: String?,
    keyboardActions: KeyboardActions,
    imeAction: ImeAction = ImeAction.Done,
    focusRequester: FocusRequester? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) {
        if (value != field.text) field = TextFieldValue(value, TextRange(value.length))
    }
    val missing = needed && value.isBlank()
    FieldFrame(label, modifier, error, help, needed = missing, optional = optional) {
        BasicTextField(
            value = field,
            onValueChange = { incoming ->
                val previous = field.text
                val formatted = format(previous, incoming.text)
                field = TextFieldValue(formatted, TextRange(formatted.length))
                onFormatted(previous, formatted)
            },
            singleLine = true,
            textStyle = TypeScale.numeric.leftToRight().copy(color = FieldTheme.textPrimary),
            cursorBrush = SolidColor(FieldTheme.accent),
            interactionSource = interactions,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            keyboardActions = keyboardActions,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .semantics { contentDescription = label },
            decorationBox = { inner ->
                InputBox(
                    empty = field.text.isEmpty(),
                    placeholder = placeholder?.takeIf { it.isNotEmpty() },
                    style = TypeScale.numeric.leftToRight(),
                    enabled = true,
                    focused = focused,
                    error = error != null,
                    needed = missing,
                    trailing = trailing,
                    innerTextField = inner,
                )
            },
        )
    }
}

@Composable
fun FormArea(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Int = 116,
    error: String? = null,
    enabled: Boolean = true,
    /** e.g. "12 מתוך 25"; turns green once [counterMet]. */
    counter: String? = null,
    counterMet: Boolean = false,
    placeholder: String? = null,
    needed: Boolean = false,
    optional: Boolean = false,
    help: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val missing = needed && value.isBlank()
    FieldFrame(
        label,
        modifier,
        error,
        help,
        needed = missing,
        optional = optional,
        labelEnd = counter?.let {
            { Text(it, style = TypeScale.meta, color = if (counterMet) FieldTheme.done else FieldTheme.textMuted) }
        },
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            textStyle = TypeScale.body.copy(color = if (enabled) FieldTheme.textPrimary else FieldTheme.textSecondary),
            cursorBrush = SolidColor(FieldTheme.accent),
            interactionSource = interactions,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            decorationBox = { inner ->
                InputBox(
                    empty = value.isEmpty(),
                    placeholder = placeholder,
                    style = TypeScale.body,
                    enabled = enabled,
                    focused = focused,
                    error = error != null,
                    needed = missing,
                    minHeight = minHeight.dp,
                    trailing = trailing,
                    singleLine = false,
                    innerTextField = inner,
                )
            },
        )
    }
}

/** Shows the chosen value and opens something that lets the person choose. */
@Composable
fun PickerField(
    label: String,
    value: String,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    help: String? = null,
    needed: Boolean = false,
    optional: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector = YzIcons.Down,
    content: (@Composable () -> Unit)? = null,
) {
    val missing = needed && value.isBlank()
    FieldFrame(label, modifier.fillMaxWidth(), error, help, needed = missing, optional = optional) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FormControlHeight)
                .clip(fieldShape)
                .background(FieldTheme.sunken)
                .fieldOutline(error = error != null, needed = missing)
                .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (content != null) {
                    content()
                } else {
                    Text(
                        text = value.ifEmpty { placeholder },
                        style = TypeScale.numeric,
                        color = if (value.isEmpty()) FieldTheme.textMuted else FieldTheme.textPrimary,
                    )
                }
            }
            Icon(icon, contentDescription = null, tint = FieldTheme.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    /** Inside the blue head of a page. */
    onSign: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val ink = if (onSign) FieldTheme.onNavy else FieldTheme.textPrimary
    val quiet = if (onSign) FieldTheme.onNavyMuted else FieldTheme.textMuted
    val fill = if (onSign) FieldTheme.navyRaised else FieldTheme.sunken
    val ring = if (onSign) FieldTheme.go else FieldTheme.accent
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TypeScale.body.copy(color = ink),
        cursorBrush = SolidColor(ring),
        interactionSource = interactions,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                focusManager.clearFocus()
                keyboard?.hide()
            },
        ),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = "חיפוש" },
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .background(fill, CircleShape)
                    .then(if (focused) Modifier.border(3.dp, ring, CircleShape) else Modifier)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(YzIcons.Search, contentDescription = null, tint = quiet, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = TypeScale.body,
                            color = quiet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    YzIconButton(YzIcons.Close, "ניקוי חיפוש", onClick = { onValueChange("") }, tint = ink, size = 20)
                }
            }
        },
    )
}

@Composable
fun FormFieldRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun FormSectionHeading(title: String, modifier: Modifier = Modifier) {
    SectionHead(title, modifier = modifier)
}

@Composable
fun FieldNote(
    field: EventFormFieldNoteId? = null,
    note: String? = null,
    tooltip: String? = null,
    modifier: Modifier = Modifier,
) {
    val fromRegistry = field?.let { eventFormFieldNote(it) }
    val text = (note ?: fromRegistry?.note)?.trim().orEmpty()
    val tip = (tooltip ?: fromRegistry?.tooltip)?.trim().orEmpty()
    var showTip by remember { mutableStateOf(false) }
    if (text.isEmpty() && tip.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (text.isNotEmpty()) {
                Text(
                    text,
                    style = TypeScale.caption,
                    color = FieldTheme.textMuted,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (tip.isNotEmpty()) {
                YzIconButton(YzIcons.Help, "מידע נוסף", onClick = { showTip = !showTip }, tint = FieldTheme.accent, size = 20)
            }
        }
        if (showTip && tip.isNotEmpty()) NoteBox(tip)
    }
}

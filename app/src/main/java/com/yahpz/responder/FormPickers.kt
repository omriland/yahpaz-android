package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AssignableProfile
import com.yahpz.domain.EVENT_ASSIGN_EDIT_HINT
import com.yahpz.domain.EVENT_ASSIGN_REMOVE
import com.yahpz.domain.LookupOption
import com.yahpz.domain.filterAssignableProfiles
import com.yahpz.domain.textIncludesQuery
import kotlinx.coroutines.flow.drop

/** One line of a list that picks a single thing. */
@Composable
internal fun ChoiceRow(title: String, selected: Boolean, onClick: () -> Unit) {
    RecordRow(title = title, selected = selected, onClick = onClick, leading = { RadioMark(selected) })
}

/** Inline selector for short closed lists (shift kind, vehicle type): every option is in sight. */
@Composable
fun OptionRowSelector(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    error: String? = null,
    needed: Boolean = false,
    /** A small line under an option's name, by its value. */
    captions: Map<String, String> = emptyMap(),
) {
    FieldFrame(label, error = error, needed = needed && selected.isEmpty()) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            choiceRows(options).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (value, title) ->
                        ChoiceTile(
                            title = title,
                            caption = captions[value],
                            selected = selected == value,
                            onClick = { onSelect(value) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/** Rows of two or three, so no tile is narrow and none stands alone. */
internal fun <T> choiceRows(options: List<T>): List<List<T>> = when {
    options.size <= 3 -> listOf(options).filter { it.isNotEmpty() }
    options.size % 3 == 0 -> options.chunked(3)
    else -> listOf(options.take(2)) + choiceRows(options.drop(2))
}

@Composable
internal fun ChoiceTile(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    icon: ImageVector? = null,
) {
    val ink = if (selected) FieldTheme.accentOnSubtle else FieldTheme.textPrimary
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(fieldShape)
            .background(if (selected) FieldTheme.accentSubtle else FieldTheme.raised)
            .border(1.dp, if (selected) FieldTheme.accent else FieldTheme.strong, fieldShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Text(title, style = TypeScale.bodyStrong, color = ink)
        }
        if (caption != null) Text(caption, style = TypeScale.micro, color = if (selected) ink else FieldTheme.textMuted)
    }
}

/** Searchable single-select over a long closed list (roads, event types, שלוחות). */
@Composable
fun LookupPickerField(
    label: String,
    options: List<LookupOption>,
    selectedId: String,
    onSelect: (String) -> Unit,
    placeholder: String,
    searchPlaceholder: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    allowClear: Boolean = false,
    needed: Boolean = false,
    optional: Boolean = false,
    help: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    val selectedName = options.firstOrNull { it.id == selectedId }?.name.orEmpty()
    PickerField(
        label = label,
        value = selectedName,
        placeholder = placeholder,
        onClick = { open = true },
        modifier = modifier,
        error = error,
        help = help,
        needed = needed,
        optional = optional,
    )
    if (open) {
        LookupSheet(
            title = label,
            options = options,
            selectedId = selectedId,
            searchPlaceholder = searchPlaceholder,
            allowClear = allowClear,
            onSelect = {
                onSelect(it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

/** A list this short is read faster than it is searched. */
private const val SEARCH_FROM = 8

@Composable
private fun LookupSheet(
    title: String,
    options: List<LookupOption>,
    selectedId: String,
    searchPlaceholder: String,
    allowClear: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val visible = if (trimmed.isEmpty()) options else options.filter { textIncludesQuery(it.name, trimmed) }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title, scrolls = false) {
            if (options.size > SEARCH_FROM) SearchField(query, { query = it }, searchPlaceholder)
            SheetList {
                if (allowClear && trimmed.isEmpty()) {
                    item { ChoiceRow("ללא", selected = selectedId.isEmpty(), onClick = { onSelect("") }) }
                }
                items(visible, key = { it.id }) { option ->
                    ChoiceRow(option.name, selected = option.id == selectedId, onClick = { onSelect(option.id) })
                }
                if (visible.isEmpty()) item { SheetEmpty("לא נמצאו פריטים תואמים") }
            }
        }
    }
}

/** The scrolling part of a picking sheet. */
@Composable
internal fun SheetList(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), content = content)
}

@Composable
internal fun SheetEmpty(text: String) {
    Text(text, style = TypeScale.body, color = FieldTheme.textSecondary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp))
}

@Composable
fun FormCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    note: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(fieldShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CheckMark(checked, enabled = enabled)
        Column {
            Text(label, style = TypeScale.body, color = if (enabled) FieldTheme.textPrimary else FieldTheme.textMuted)
            if (note != null) Text(note, style = TypeScale.meta, color = FieldTheme.textSecondary)
        }
    }
}

/**
 * Lead assignment: the chosen crew as a list on the form, and a last line that opens a searchable
 * sheet with the rest. The sheet stays open while several people are added.
 */
@Composable
internal fun CrewAssignmentSection(
    assignOpenLabel: String,
    assignCloseLabel: String,
    profiles: List<AssignableProfile>,
    selectedIds: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    caption: String,
    emptyHint: String,
    emptyRoster: String,
    emptyQuery: String,
    modifier: Modifier = Modifier,
    title: String = caption,
    error: String? = null,
    removeLabel: String = EVENT_ASSIGN_REMOVE,
    onResponderClick: ((String) -> Unit)? = null,
    rowCaptions: Map<String, String> = emptyMap(),
    disabledIds: Set<String> = emptySet(),
    disabledHint: String? = null,
    /** The people the sheet may offer before the search; defaults to everyone not selected. */
    candidates: List<AssignableProfile>? = null,
    /** Shown in the sheet above the list, e.g. why only some people are offered. */
    pickerNote: String? = null,
    /** Replaces [emptyQuery] when [candidates] is empty and the roster is not. */
    emptyCandidates: String? = null,
    /** Someone removed a moment ago. Null for a crew whose removals cannot be taken back. */
    undo: UndoOffer? = null,
) {
    var open by remember { mutableStateOf(false) }
    val selectedPeople = selectedIds.map { id ->
        profiles.firstOrNull { it.id == id } ?: AssignableProfile(id, "מתנדב", "—")
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title, count = selectedPeople.size.takeIf { it > 0 })
        RecordGroup {
            selectedPeople.forEach { person ->
                CrewRow(
                    person = person,
                    caption = (rowCaptions[person.id] ?: EVENT_ASSIGN_EDIT_HINT).takeIf { onResponderClick != null },
                    onClick = onResponderClick?.let { { it(person.id) } },
                    removeLabel = "$removeLabel: ${person.fullName}",
                    onRemove = { onRemove(person.id) },
                )
            }
            AddRow(assignOpenLabel) { open = true }
        }
        when {
            error != null -> InlineNote(error, tone = NoteTone.BAD)
            selectedPeople.isEmpty() -> FieldNote(note = emptyHint)
        }
        if (undo != null && !open) UndoBar(undo)
    }
    if (open) {
        val pool = candidates ?: profiles.filter { it.id !in selectedIds }
        PeopleSheet(
            title = assignOpenLabel,
            closeLabel = assignCloseLabel,
            people = pool,
            note = pickerNote,
            emptyText = { query ->
                when {
                    profiles.isEmpty() -> emptyRoster
                    pool.isEmpty() && emptyCandidates != null -> emptyCandidates
                    query.isBlank() && pool.isEmpty() -> "כולם כבר שובצו"
                    else -> emptyQuery
                }
            },
            disabledIds = disabledIds,
            disabledHint = disabledHint,
            onAdd = { onAdd(it.id) },
            onDismiss = { open = false },
            chosen = selectedPeople,
            onRemove = { onRemove(it.id) },
            undo = undo,
        )
    }
}

@Composable
private fun CrewRow(
    person: AssignableProfile,
    caption: String?,
    onClick: (() -> Unit)?,
    removeLabel: String,
    onRemove: () -> Unit,
) {
    RecordRow(
        title = person.fullName,
        meta = listOfNotNull(person.callsign.takeIf { it.isNotBlank() && it != "—" }, caption).joinToString(" · ").ifEmpty { null },
        onClick = onClick,
        leading = { Avatar(person.fullName) },
        trailing = { YzIconButton(YzIcons.Close, label = removeLabel, onClick = onRemove, tint = FieldTheme.textMuted) },
    )
}

/** A searchable list of people to add; it stays open so several can be added in a row. */
@Composable
internal fun PeopleSheet(
    title: String,
    closeLabel: String,
    people: List<AssignableProfile>,
    emptyText: (query: String) -> String,
    onAdd: (AssignableProfile) -> Unit,
    onDismiss: () -> Unit,
    note: String? = null,
    disabledIds: Set<String> = emptySet(),
    disabledHint: String? = null,
    /** People already picked. Those picked before the sheet opened come first, marked, and can be removed here too. */
    chosen: List<AssignableProfile> = emptyList(),
    onRemove: (AssignableProfile) -> Unit = {},
    undo: UndoOffer? = null,
) {
    var query by remember { mutableStateOf("") }
    val before = remember { chosen }
    val chosenIds = chosen.map { it.id }.toSet()
    val beforeIds = before.map { it.id }.toSet()
    // Someone picked just now stays in their place, so no row moves under the finger.
    val rest = remember(people, chosen) { (people + chosen).distinctBy { it.id }.filter { it.id !in beforeIds }.sortedBy { it.fullName } }
    val visibleBefore = filterAssignableProfiles(before, query)
    val visible = filterAssignableProfiles(rest, query)
    val row: @Composable (AssignableProfile) -> Unit = { person ->
        PersonToPick(
            person = person,
            isChosen = person.id in chosenIds,
            disabledHint = if (person.id in disabledIds) disabledHint ?: "לא ניתן לשבץ" else null,
            onAdd = { onAdd(person) },
            onRemove = { onRemove(person) },
        )
    }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title, sub = note, scrolls = false) {
            SearchField(query, { query = it }, "חיפוש לפי שם או או״ק")
            SheetList {
                if (visibleBefore.isNotEmpty()) {
                    item(key = CHOSEN_TITLE) { SectionHead("כבר שובצו", Modifier.padding(vertical = 6.dp)) }
                    items(visibleBefore, key = { it.id }) { row(it) }
                    if (visible.isNotEmpty()) item(key = OTHERS_TITLE) { SectionHead(OTHERS_TITLE, Modifier.padding(top = 16.dp, bottom = 6.dp)) }
                }
                items(visible, key = { it.id }) { row(it) }
                if (visible.isEmpty() && (visibleBefore.isEmpty() || query.isBlank())) item { SheetEmpty(emptyText(query)) }
            }
            if (undo != null) UndoBar(undo)
            GhostButton(title = closeLabel, onClick = onDismiss)
        }
    }
}

@Composable
private fun PersonToPick(person: AssignableProfile, isChosen: Boolean, disabledHint: String?, onAdd: () -> Unit, onRemove: () -> Unit) {
    val disabled = disabledHint != null && !isChosen
    RecordRow(
        title = person.fullName,
        meta = if (disabled) disabledHint else person.callsign,
        titleColor = if (disabled) FieldTheme.textMuted else FieldTheme.textPrimary,
        selected = isChosen,
        onClick = onAdd.takeUnless { disabled || isChosen },
        onClickLabel = "הוספה",
        leading = { if (isChosen) ChosenMark() else Avatar(person.fullName) },
        trailing = {
            when {
                isChosen -> YzButton("הסרה", onRemove, look = ButtonLook.OUTLINE, small = true)
                !disabled -> Icon(YzIcons.Plus, contentDescription = null, tint = FieldTheme.accent, modifier = Modifier.size(24.dp))
            }
        },
    )
}

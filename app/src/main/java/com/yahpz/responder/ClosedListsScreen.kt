package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.yahpz.domain.CLOSED_LISTS
import com.yahpz.domain.CLOSED_LISTS_SEARCH_PLACEHOLDER
import com.yahpz.domain.CLOSED_LISTS_TITLE
import com.yahpz.domain.CLOSED_LIST_ADD
import com.yahpz.domain.CLOSED_LIST_CREATED
import com.yahpz.domain.CLOSED_LIST_DELETED
import com.yahpz.domain.CLOSED_LIST_EDIT
import com.yahpz.domain.CLOSED_LIST_EMPTY
import com.yahpz.domain.CLOSED_LIST_LOAD_FAILED
import com.yahpz.domain.CLOSED_LIST_LOAD_FAILED_CAPTION
import com.yahpz.domain.CLOSED_LIST_NAME_LABEL
import com.yahpz.domain.CLOSED_LIST_NO_RESULTS
import com.yahpz.domain.CLOSED_LIST_REMOVE
import com.yahpz.domain.CLOSED_LIST_SYSTEM_BADGE
import com.yahpz.domain.CLOSED_LIST_UPDATED
import com.yahpz.domain.ClosedListItem
import com.yahpz.domain.ClosedListMutationResult
import com.yahpz.domain.SYSTEM_DISTRICT_LOCKED_ERROR
import com.yahpz.domain.StampTone
import com.yahpz.domain.canMutateClosedListItem
import com.yahpz.domain.closedListMeta
import com.yahpz.domain.filterClosedListItems
import kotlinx.coroutines.launch

private sealed class ClosedListEditor {
    data object Create : ClosedListEditor()
    data class Edit(val item: ClosedListItem) : ClosedListEditor()
}

@Composable
fun ClosedListsScreen(app: AppModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var selectedKey by remember { mutableStateOf(CLOSED_LISTS.first().key) }
    var items by remember { mutableStateOf<List<ClosedListItem>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var banner by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<ClosedListEditor?>(null) }
    var draftName by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var actionItem by remember { mutableStateOf<ClosedListItem?>(null) }

    LaunchedEffect(selectedKey, reloadKey) {
        items = null
        failed = false
        banner = null
        editor = null
        runCatching { YahpazAPI.fetchClosedListItems(selectedKey) }
            .onSuccess { items = it }
            .onFailure { failed = true }
    }

    val meta = closedListMeta(selectedKey)
    val filtered = filterClosedListItems(items.orEmpty(), query)

    val startCreate = {
        banner = null
        formError = null
        draftName = ""
        editor = ClosedListEditor.Create
    }
    val save: () -> Unit = {
        val key = selectedKey
        val opened = editor
        if (opened != null) {
            scope.launch {
                saving = true
                formError = null
                val result = when (opened) {
                    ClosedListEditor.Create -> YahpazAPI.createClosedListItem(key, draftName)
                    is ClosedListEditor.Edit -> YahpazAPI.updateClosedListItem(key, opened.item.id, draftName)
                }
                when (result) {
                    is ClosedListMutationResult.Ok -> {
                        val done = if (opened is ClosedListEditor.Create) CLOSED_LIST_CREATED else CLOSED_LIST_UPDATED
                        app.showToast(done, StampTone.DONE)
                        editor = null
                        reloadKey += 1
                    }
                    is ClosedListMutationResult.Err -> formError = result.error
                }
                saving = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        val key = selectedKey
        ScreenBar(CLOSED_LISTS_TITLE, onBack = onBack) {
            YzIconButton(YzIcons.Plus, CLOSED_LIST_ADD, onClick = startCreate)
        }
        UnderlineTabs(
            labels = CLOSED_LISTS.map { it.label },
            selected = CLOSED_LISTS.indexOf(meta),
            onSelect = {
                query = ""
                selectedKey = CLOSED_LISTS[it].key
            },
        )
        ClosedListContent(
            description = meta.description,
            items = items,
            filtered = filtered,
            failed = failed,
            banner = banner,
            query = query,
            onQuery = { query = it },
            isLocked = { !canMutateClosedListItem(key, it) },
            onItem = { item ->
                if (canMutateClosedListItem(key, item)) {
                    actionItem = item
                } else {
                    app.showToast(SYSTEM_DISTRICT_LOCKED_ERROR, StampTone.PENDING)
                }
            },
            onAdd = startCreate,
            onRetry = { reloadKey += 1 },
        )
    }

    editor?.let { opened ->
        AdaptiveBottomSheet(onDismissRequest = { if (!saving) editor = null }) {
            SheetBody(if (opened is ClosedListEditor.Create) CLOSED_LIST_ADD else CLOSED_LIST_EDIT) {
                FormField(
                    label = CLOSED_LIST_NAME_LABEL,
                    value = draftName,
                    onValueChange = { draftName = it },
                    error = formError,
                    enabled = !saving,
                    imeAction = ImeAction.Done,
                    onSubmit = save,
                )
                PrimaryButton(title = "שמירה", busy = saving, onClick = save)
                GhostButton(title = "ביטול", enabled = !saving, onClick = { editor = null })
            }
        }
    }

    actionItem?.let { opened ->
        val key = selectedKey
        AdaptiveBottomSheet(onDismissRequest = { actionItem = null }) {
            SheetBody(opened.name) {
                GhostButton(
                    title = CLOSED_LIST_EDIT,
                    icon = YzIcons.Edit,
                    onClick = {
                        actionItem = null
                        formError = null
                        draftName = opened.name
                        editor = ClosedListEditor.Edit(opened)
                    },
                )
                GhostButton(
                    title = CLOSED_LIST_REMOVE,
                    danger = true,
                    icon = YzIcons.Trash,
                    onClick = {
                        scope.launch {
                            when (val result = YahpazAPI.deleteClosedListItem(key, opened.id)) {
                                is ClosedListMutationResult.Ok -> {
                                    app.showToast(CLOSED_LIST_DELETED, StampTone.DONE)
                                    actionItem = null
                                    reloadKey += 1
                                }
                                is ClosedListMutationResult.Err -> {
                                    if (result.inUse) {
                                        banner = result.error
                                        actionItem = null
                                    } else {
                                        app.showToast(result.error, StampTone.PENDING)
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun ClosedListContent(
    description: String?,
    /** Null until the list arrived. */
    items: List<ClosedListItem>?,
    filtered: List<ClosedListItem>,
    failed: Boolean,
    banner: String?,
    query: String,
    onQuery: (String) -> Unit,
    isLocked: (ClosedListItem) -> Boolean,
    onItem: (ClosedListItem) -> Unit,
    onAdd: () -> Unit,
    onRetry: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SearchField(query, onQuery, CLOSED_LISTS_SEARCH_PLACEHOLDER)
                description?.let { Text(it, style = TypeScale.meta, color = FieldTheme.textSecondary) }
                banner?.let { NoteBox(it, tone = NoteTone.WARN) }
            }
        }
        when {
            failed -> item {
                EmptyState(CLOSED_LIST_LOAD_FAILED, caption = CLOSED_LIST_LOAD_FAILED_CAPTION, actionTitle = "ניסיון נוסף", onAction = onRetry)
            }
            items == null -> item { LoadingBlock("טוען רשימה…") }
            items.isEmpty() -> item { EmptyState(CLOSED_LIST_EMPTY, actionTitle = CLOSED_LIST_ADD, onAction = onAdd) }
            filtered.isEmpty() -> item {
                EmptyState(CLOSED_LIST_NO_RESULTS, actionTitle = "ניקוי חיפוש", onAction = { onQuery("") })
            }
            else -> itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                ClosedListRow(
                    item = item,
                    query = query,
                    locked = isLocked(item),
                    onClick = { onItem(item) },
                    modifier = Modifier.recordRules(first = index == 0, last = index == filtered.lastIndex),
                )
            }
        }
    }
}

@Composable
private fun ClosedListRow(item: ClosedListItem, query: String, locked: Boolean, onClick: () -> Unit, modifier: Modifier) {
    RecordRow(
        title = item.name,
        modifier = modifier,
        onClick = onClick,
        highlight = query,
        trailing = {
            if (locked) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(YzIcons.Lock, contentDescription = null, tint = FieldTheme.textMuted, modifier = Modifier.size(16.dp))
                    Text(CLOSED_LIST_SYSTEM_BADGE, style = TypeScale.meta, color = FieldTheme.textMuted)
                }
            } else {
                Icon(YzIcons.Edit, contentDescription = null, tint = FieldTheme.textMuted, modifier = Modifier.size(20.dp))
            }
        },
    )
}

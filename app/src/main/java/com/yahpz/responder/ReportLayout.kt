package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yahpz.domain.EVENT_MEDIA_DOCS_TAB_LABEL
import com.yahpz.domain.EVENT_MEDIA_TAB_LABEL

/** What the report of an ordinary event and the shared report of a shift event look like around their fields. */

internal enum class ReportPane { DOCS, MEDIA }

@Composable
internal fun ReportTopBar(
    title: String,
    caption: String?,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("חזרה", color = FieldTheme.accent, style = TypeScale.body)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = TypeScale.section, color = FieldTheme.textPrimary)
            caption?.let { Text(it, style = TypeScale.caption, color = FieldTheme.textMuted) }
        }
        trailing()
    }
}

/**
 * The report's text and its photos: behind two tabs on a phone, side by side on an open foldable or
 * a tablet. Both parts move between the two layouts without being rebuilt, so folding the phone in
 * the middle of a sentence or an upload loses nothing.
 */
@Composable
internal fun ReportPanes(
    sideBySide: Boolean,
    pane: ReportPane,
    onPaneChange: (ReportPane) -> Unit,
    modifier: Modifier = Modifier,
    docs: @Composable () -> Unit,
    media: @Composable () -> Unit,
) {
    val currentDocs by rememberUpdatedState(docs)
    val currentMedia by rememberUpdatedState(media)
    val movableDocs = remember { movableContentOf { currentDocs() } }
    val movableMedia = remember { movableContentOf { currentMedia() } }
    if (sideBySide) {
        Row(modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) { movableDocs() }
            Spacer(Modifier.width(1.dp).fillMaxHeight().background(FieldTheme.hairline))
            Box(Modifier.weight(1f).fillMaxHeight()) { movableMedia() }
        }
        return
    }
    Column(modifier.fillMaxSize()) {
        ReportTabs(pane, onPaneChange)
        Box(Modifier.weight(1f)) {
            Box(hiddenUnless(pane == ReportPane.DOCS)) { movableDocs() }
            Box(hiddenUnless(pane == ReportPane.MEDIA)) { movableMedia() }
        }
    }
}

/**
 * The tab that is not shown keeps its text, scroll position and uploads. It is measured but not
 * placed, so nothing of it is drawn, can be touched or is read aloud.
 */
private fun hiddenUnless(shown: Boolean): Modifier =
    if (shown) {
        Modifier.fillMaxSize()
    } else {
        Modifier.layout { measurable, constraints ->
            measurable.measure(constraints)
            layout(0, 0) {}
        }
    }

@Composable
private fun ReportTabs(pane: ReportPane, onPaneChange: (ReportPane) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReportTab(EVENT_MEDIA_DOCS_TAB_LABEL, pane == ReportPane.DOCS) { onPaneChange(ReportPane.DOCS) }
        ReportTab(EVENT_MEDIA_TAB_LABEL, pane == ReportPane.MEDIA) { onPaneChange(ReportPane.MEDIA) }
    }
}

@Composable
private fun RowScope.ReportTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .background(if (selected) FieldTheme.accentSubtle else FieldTheme.raised, shape)
            .border(1.dp, if (selected) FieldTheme.accent else FieldTheme.strong, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = if (selected) TypeScale.bodyStrong else TypeScale.body,
            color = if (selected) FieldTheme.accent else FieldTheme.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ReportActionBar(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(FieldTheme.raised)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) { content() }
}

/** The two actions of a step on one line, so they never cover half of a small screen. */
@Composable
internal fun ReportButtons(
    primaryTitle: String,
    onPrimary: () -> Unit,
    secondaryTitle: String,
    onSecondary: () -> Unit,
    primaryBusy: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrimaryButton(
            title = primaryTitle,
            busy = primaryBusy,
            onClick = onPrimary,
            enabled = enabled || primaryBusy,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        )
        GhostButton(
            title = secondaryTitle,
            enabled = enabled && !primaryBusy,
            onClick = onSecondary,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        )
    }
}

@Composable
internal fun ReportBanner(text: String, background: Color = FieldTheme.accentSubtle) {
    Text(
        text,
        style = TypeScale.body,
        color = FieldTheme.textPrimary,
        modifier = Modifier
            .background(background, RoundedCornerShape(4.dp))
            .padding(12.dp)
            .fillMaxWidth(),
    )
}

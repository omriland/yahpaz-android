package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.yahpz.domain.EVENT_MEDIA_DOCS_TAB_LABEL
import com.yahpz.domain.EVENT_MEDIA_TAB_LABEL

/** What the report of an ordinary event and the shared report of a shift event look like around their fields. */

internal enum class ReportPane { DOCS, MEDIA }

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
    /** The report's save buttons, under the photos. Side by side, the ones next to the text already show. */
    mediaDock: @Composable () -> Unit = {},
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
        Segmented(
            listOf(EVENT_MEDIA_DOCS_TAB_LABEL, EVENT_MEDIA_TAB_LABEL),
            selected = pane.ordinal,
            onSelect = { onPaneChange(ReportPane.entries[it]) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Box(Modifier.weight(1f)) {
            Box(hiddenUnless(pane == ReportPane.DOCS)) { movableDocs() }
            Box(hiddenUnless(pane == ReportPane.MEDIA)) { movableMedia() }
        }
        if (pane == ReportPane.MEDIA) mediaDock()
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

/** The two actions of a step on one line, so they never cover half of a small screen. The main one is the wider. */
@Composable
internal fun ReportButtons(
    primaryTitle: String,
    onPrimary: () -> Unit,
    secondaryTitle: String,
    onSecondary: () -> Unit,
    primaryBusy: Boolean = false,
    enabled: Boolean = true,
    primaryIcon: ImageVector? = null,
    primaryEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GhostButton(
            title = secondaryTitle,
            enabled = enabled && !primaryBusy,
            onClick = onSecondary,
            modifier = Modifier.weight(2f),
        )
        PrimaryButton(
            title = primaryTitle,
            busy = primaryBusy,
            onClick = onPrimary,
            enabled = enabled && primaryEnabled && !primaryBusy,
            icon = primaryIcon,
            modifier = Modifier.weight(3f),
        )
    }
}

/** A quiet line on top of a report: that it is saved, and where. */
@Composable
internal fun SavedLine(text: String) {
    Row(
        Modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(YzIcons.Check, contentDescription = null, tint = FieldTheme.textSecondary, modifier = Modifier.padding(top = 2.dp).size(16.dp))
        Text(text, style = TypeScale.meta, color = FieldTheme.textSecondary)
    }
}

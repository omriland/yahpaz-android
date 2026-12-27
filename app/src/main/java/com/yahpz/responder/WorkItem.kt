package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class StatusTone { PLAIN, DUE, DONE, BAD }

/** Where a piece of work stands, in words with a small mark. */
data class WorkStatus(val text: String, val tone: StatusTone = StatusTone.PLAIN, val icon: ImageVector? = null)

/** The one thing to do about a piece of work. [spoken] is the full name for screen readers. */
class WorkAction(val label: String, val spoken: String, val onClick: () -> Unit)

/** One work item: what it is, what is missing, and the button that opens only the missing part. */
@Composable
fun WorkItem(
    title: String,
    lines: List<String>,
    statuses: List<WorkStatus>,
    onOpen: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    action: WorkAction? = null,
    selected: Boolean = false,
    highlight: String = "",
    menu: (@Composable () -> Unit)? = null,
    /** False inside a screen that already keeps room at its sides. */
    inset: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (inset) 8.dp else 0.dp)
            .clip(shape)
            .background(if (selected) FieldTheme.accentSubtle else Color.Transparent)
            .padding(end = if (inset) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier
                .weight(1f)
                .clip(shape)
                .clickable(role = Role.Button, onClick = onOpen)
                .heightIn(min = 64.dp)
                .padding(start = if (inset) 12.dp else 4.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    highlighted(title, highlight),
                    style = TypeScale.rowTitle,
                    color = FieldTheme.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                lines.filter { it.isNotBlank() }.forEach { line ->
                    Text(
                        highlighted(line, highlight),
                        style = TypeScale.meta,
                        color = FieldTheme.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                statuses.forEach { StatusLine(it) }
            }
        }
        if (action != null) {
            YzButton(
                action.label,
                onClick = action.onClick,
                modifier = Modifier.widthIn(min = 88.dp).semantics { contentDescription = action.spoken },
                look = ButtonLook.DUE,
                small = true,
            )
        }
        menu?.invoke()
    }
}

@Composable
fun StatusLine(status: WorkStatus, modifier: Modifier = Modifier) {
    val ink = when (status.tone) {
        StatusTone.PLAIN -> FieldTheme.textMuted
        StatusTone.DUE -> FieldTheme.partial
        StatusTone.DONE -> FieldTheme.done
        StatusTone.BAD -> FieldTheme.alert
    }
    Row(modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (status.icon != null) {
            Icon(status.icon, contentDescription = null, tint = ink, modifier = Modifier.padding(top = 2.dp).size(17.dp))
        }
        Text(status.text, style = TypeScale.metaStrong, color = ink)
    }
}

/** The name of a group of work, and how much is in it. */
@Composable
fun WorkHeading(title: String, count: Int? = null) {
    SectionHead(title, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp), count = count?.takeIf { it > 0 })
}

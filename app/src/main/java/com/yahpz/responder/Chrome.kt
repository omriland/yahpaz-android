package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yahpz.domain.StampTone

const val BACK_LABEL = "חזרה"

/** The bar of a screen opened from another: back, its name, and a line about it. */
@Composable
fun ScreenBar(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String = BACK_LABEL,
    backIcon: ImageVector = YzIcons.Back,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (sub.isNullOrBlank()) 56.dp else 64.dp)
            .padding(start = if (onBack == null) 16.dp else 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onBack != null) YzIconButton(backIcon, backLabel, onBack)
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                title,
                style = TypeScale.title,
                color = FieldTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (!sub.isNullOrBlank()) {
                Text(sub, style = TypeScale.label, color = FieldTheme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** The head of a screen that stands alone: its name in large, and a line under it. */
@Composable
fun MainHead(title: String, modifier: Modifier = Modifier, sub: String? = null) {
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = TypeScale.display, color = FieldTheme.textPrimary, modifier = Modifier.semantics { heading() })
        if (!sub.isNullOrBlank()) Text(sub, style = TypeScale.meta, color = FieldTheme.textSecondary)
    }
}

/** The blue field on top of a main screen: its name, the account, and what matters now. The page starts as a sheet over it. */
@Composable
fun SignHead(title: String, account: AccountEntry, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().background(FieldTheme.navy)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 20.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = TypeScale.display,
                color = FieldTheme.onNavy,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            AccountButton(account)
        }
        content()
        SheetEdge(Modifier.padding(top = 16.dp))
    }
}

/** The blue head of a page opened from a tab: the way back in place of the account. */
@Composable
fun PushedSignHead(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(FieldTheme.navy)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 20.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            YzIconButton(YzIcons.Back, BACK_LABEL, onBack, tint = FieldTheme.onNavy)
            Text(
                title,
                style = TypeScale.title,
                color = FieldTheme.onNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        content()
        SheetEdge(Modifier.padding(top = 16.dp))
    }
}

/** The rounded top edge of the page, where it covers the blue. */
@Composable
fun SheetEdge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(FieldTheme.page, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
    )
}

/** Underlined tabs under a main screen's head. */
@Composable
fun UnderlineTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val line = FieldTheme.hairline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height - 0.5.dp.toPx()
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) }),
            ) {
                Box(Modifier.heightIn(min = 45.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = if (on) TypeScale.button else TypeScale.bodyStrong,
                        color = if (on) FieldTheme.accent else FieldTheme.textSecondary,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(if (on) FieldTheme.accent else Color.Transparent),
                )
            }
        }
    }
}

/** Two or three choices in one pill. */
@Composable
fun Segmented(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badge: (@Composable (index: Int) -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(CircleShape)
            .border(1.dp, FieldTheme.strong, CircleShape)
            .selectableGroup(),
    ) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(FieldTheme.strong))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (on) FieldTheme.accentSubtle else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) })
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = if (on) FieldTheme.accentOnSubtle else FieldTheme.textPrimary
                if (on) Icon(YzIcons.Check, null, tint = ink, modifier = Modifier.size(18.dp))
                Text(
                    label,
                    style = if (on) TypeScale.metaStrong else TypeScale.label,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                badge?.invoke(index)
            }
        }
    }
}

/** A filter or a small choice. */
@Composable
fun YzChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.Tab,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val view = remember { BringIntoViewRequester() }
    // Only after a tap: a chip that starts selected must not scroll the page under it.
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !wasSelected) view.bringIntoView()
        wasSelected = selected
    }
    val shape = RoundedCornerShape(if (selected) 24.dp else 16.dp)
    val ink = when {
        !enabled -> FieldTheme.textMuted
        selected -> FieldTheme.textOnAccent
        else -> FieldTheme.textPrimary
    }
    Row(
        modifier = modifier
            .bringIntoViewRequester(view)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) FieldTheme.accent else FieldTheme.sunken)
            .selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, style = TypeScale.bodyStrong, color = ink, maxLines = 1)
    }
}

/** A line of chips that scrolls sideways to the edge of the screen. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, edge: Int = 0, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = edge.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** The main action of a screen, always at the bottom and never scrolled away. */
@Composable
fun ActionDock(modifier: Modifier = Modifier, summary: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(FieldTheme.raised)
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (summary != null) Text(summary, style = TypeScale.meta, color = FieldTheme.textSecondary)
        content()
    }
}

@Composable
fun YzSwitch(checked: Boolean, label: String, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = FieldTheme.textOnAccent,
            checkedTrackColor = FieldTheme.accent,
            checkedBorderColor = FieldTheme.accent,
            uncheckedThumbColor = FieldTheme.textMuted,
            uncheckedTrackColor = FieldTheme.sunken,
            uncheckedBorderColor = FieldTheme.strong,
        ),
        modifier = if (onCheckedChange == null) Modifier else Modifier.semantics { contentDescription = label },
    )
}

/** A setting: its name, what it does, and the switch. The whole row can be pressed. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, meta: String? = null, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = TypeScale.rowTitle, color = FieldTheme.textPrimary)
            if (!meta.isNullOrBlank()) Text(meta, style = TypeScale.meta, color = FieldTheme.textSecondary)
        }
        YzSwitch(checked, title, onCheckedChange = null, enabled = enabled)
    }
}

/** The round mark of one choice out of several. */
@Composable
fun RadioMark(on: Boolean) {
    Box(
        Modifier.size(22.dp).border(2.dp, if (on) FieldTheme.accent else FieldTheme.strong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Box(Modifier.size(10.dp).background(FieldTheme.accent, CircleShape))
    }
}

@Composable
fun CheckMark(on: Boolean, enabled: Boolean = true) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .size(22.dp)
            .background(if (on) FieldTheme.accent else Color.Transparent, shape)
            .border(2.dp, if (on) FieldTheme.accent else if (enabled) FieldTheme.strong else FieldTheme.hairline, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(YzIcons.Check, null, tint = FieldTheme.textOnAccent, modifier = Modifier.size(16.dp))
    }
}

/** What just happened, at the bottom of the screen where the thumb is. */
@Composable
fun Snackbar(text: String, tone: StampTone, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val failed = tone == StampTone.PENDING || tone == StampTone.ALERT
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(12.dp, shape)
            .background(FieldTheme.textPrimary, shape)
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (failed) Icon(YzIcons.Alert, null, tint = FieldTheme.go, modifier = Modifier.size(20.dp))
        Text(text, style = TypeScale.meta, color = FieldTheme.page, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
        YzIconButton(YzIcons.Close, "סגירת ההודעה", onDismiss, tint = FieldTheme.page, size = 20)
    }
}

/** A bar over the whole app: no reception, or viewing as someone else. */
@Composable
fun TopBanner(
    text: String,
    actionTitle: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector,
    /** The first thing on the screen, so its colour also fills the strip behind the clock. */
    underClock: Boolean = false,
    navy: Boolean = false,
) {
    val field = if (navy) FieldTheme.navyRaised else FieldTheme.partialTint
    val ink = if (navy) FieldTheme.onNavy else FieldTheme.partialOnTint
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(field)
            .then(if (underClock) Modifier.windowInsetsPadding(topRoom) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(text, style = TypeScale.meta, color = ink, modifier = Modifier.weight(1f))
        Box(
            Modifier
                .clip(shape)
                .border(1.5.dp, ink, shape)
                .clickable(role = Role.Button, onClick = onAction)
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(actionTitle, style = TypeScale.metaStrong, color = ink) }
    }
}

/** The three dots, and the actions behind them. [items] gets a function that closes the menu. */
@Composable
fun OverflowMenu(label: String, modifier: Modifier = Modifier, tint: Color = FieldTheme.textPrimary, items: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        YzIconButton(YzIcons.Dots, label, onClick = { open = true }, tint = tint)
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = FieldTheme.over,
        ) { items { open = false } }
    }
}

@Composable
fun MenuItem(
    title: String,
    icon: ImageVector,
    enabled: Boolean = true,
    danger: Boolean = false,
    /** Why the action is off. */
    note: String? = null,
    onClick: () -> Unit,
) {
    val ink = when {
        !enabled -> FieldTheme.textMuted
        danger -> FieldTheme.alert
        else -> FieldTheme.textPrimary
    }
    DropdownMenuItem(
        text = {
            Column {
                Text(title, style = TypeScale.body, color = ink)
                if (note != null) Text(note, style = TypeScale.meta, color = FieldTheme.textMuted)
            }
        },
        leadingIcon = { Icon(icon, contentDescription = null, tint = ink) },
        enabled = enabled,
        onClick = onClick,
    )
}

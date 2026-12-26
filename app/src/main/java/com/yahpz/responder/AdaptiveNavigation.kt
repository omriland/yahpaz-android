package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AdaptiveLayout
import com.yahpz.domain.MainDestination
import com.yahpz.domain.NavigationStyle

internal const val BOTTOM_BAR_TAG = "bottom-bar"
internal const val NAVIGATION_RAIL_TAG = "navigation-rail"

/** The one create action of the list on show. */
data class CreateAction(val label: String, val onClick: () -> Unit)

/** Who is signed in, and the way to their profile. */
data class ProfileEntry(val name: String, val onOpen: () -> Unit)

/**
 * Main navigation: a bar at the bottom of a phone, a rail beside the content from 600dp.
 * [pushed] is a screen opened over the tabs. On a phone it takes the whole screen; the rail stays beside it.
 */
@Composable
internal fun MainNavigation(
    layout: AdaptiveLayout,
    destinations: List<MainDestination>,
    selected: MainDestination?,
    onSelect: (MainDestination) -> Unit,
    profile: ProfileEntry,
    onShift: OnShiftNotice?,
    create: CreateAction?,
    pushed: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (layout.navigation == NavigationStyle.RAIL) {
        Row(
            Modifier
                .fillMaxSize()
                .background(FieldTheme.page)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            MainRail(destinations, selected, onSelect, profile, onShift)
            Box(Modifier.weight(1f).fillMaxHeight().safeDrawingPadding()) {
                content()
                if (!pushed && create != null) CreateFab(create, Modifier.align(Alignment.BottomEnd).padding(16.dp))
            }
        }
        return
    }
    if (pushed) {
        Box(Modifier.fillMaxSize().background(FieldTheme.page).safeDrawingPadding()) { content() }
        return
    }
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
            content()
            if (create != null && onShift == null) CreateFab(create, Modifier.align(Alignment.BottomEnd).padding(16.dp))
        }
        if (onShift != null) OnShiftRow(onShift, create)
        MainBottomBar(destinations, selected, onSelect)
    }
}

@Composable
private fun CreateFab(create: CreateAction, modifier: Modifier) = PrimaryCreateFab(create.label, modifier, create.onClick)

/** The shift and the create action share one line, so neither hides the list. */
@Composable
private fun OnShiftRow(onShift: OnShiftNotice, create: CreateAction?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OnShiftBar(onShift, Modifier.weight(1f))
        if (create != null) {
            FloatingActionButton(
                onClick = create.onClick,
                shape = RoundedCornerShape(16.dp),
                containerColor = FieldTheme.accent,
                contentColor = FieldTheme.textOnAccent,
            ) { Icon(YzIcons.Plus, contentDescription = create.label) }
        }
    }
}

private val MainDestination.icon: ImageVector
    get() = when (this) {
        MainDestination.TODAY -> YzIcons.Home
        MainDestination.EVENTS -> YzIcons.Events
        MainDestination.SHIFTS -> YzIcons.Shifts
        MainDestination.COCKPIT -> YzIcons.Cockpit
        MainDestination.MAP -> YzIcons.Map
        MainDestination.CONTACTS -> YzIcons.People
        MainDestination.MORE -> YzIcons.More
    }

@Composable
private fun MainBottomBar(destinations: List<MainDestination>, selected: MainDestination?, onSelect: (MainDestination) -> Unit) {
    val line = FieldTheme.hairline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FieldTheme.raised)
            .drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .navigationBarsPadding()
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .selectableGroup()
            .testTag(BOTTOM_BAR_TAG),
    ) {
        destinations.forEach { destination ->
            NavigationItem(destination, destination == selected, Modifier.weight(1f)) { onSelect(destination) }
        }
    }
}

@Composable
private fun MainRail(
    destinations: List<MainDestination>,
    selected: MainDestination?,
    onSelect: (MainDestination) -> Unit,
    profile: ProfileEntry,
    onShift: OnShiftNotice?,
) {
    val line = FieldTheme.hairline
    Column(
        modifier = Modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(FieldTheme.raised)
            // The line is on the side of the content, which is the left in Hebrew.
            .drawBehind { drawLine(line, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
            // Scrolls on a phone held sideways, where not every item fits the height.
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp)
            .testTag(NAVIGATION_RAIL_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ProfileButton(profile, navy = true)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            destinations.forEach { destination ->
                NavigationItem(destination, destination == selected, Modifier.width(80.dp)) { onSelect(destination) }
            }
        }
        if (onShift != null) OnShiftRailItem(onShift)
    }
}

@Composable
private fun NavigationItem(destination: MainDestination, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .heightIn(min = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 60.dp, height = 32.dp)
                .clip(CircleShape)
                .background(if (selected) FieldTheme.accentSubtle else Color.Transparent)
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                destination.icon,
                contentDescription = null,
                tint = if (selected) FieldTheme.accentOnSubtle else FieldTheme.textSecondary,
            )
        }
        Text(
            destination.label,
            style = if (selected) TypeScale.micro.copy(fontWeight = FontWeight.Bold) else TypeScale.micro,
            color = if (selected) FieldTheme.textPrimary else FieldTheme.textSecondary,
            maxLines = 1,
        )
    }
}

/** The person's initials, on the head of every main screen and on top of the rail. */
@Composable
fun ProfileButton(profile: ProfileEntry, modifier: Modifier = Modifier, navy: Boolean = false) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = profile.onOpen)
            .semantics { contentDescription = "הפרופיל שלי, ${profile.name}" },
        contentAlignment = Alignment.Center,
    ) { Avatar(profile.name, navy = navy) }
}

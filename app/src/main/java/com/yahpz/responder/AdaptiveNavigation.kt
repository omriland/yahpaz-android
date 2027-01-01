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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AdaptiveLayout
import com.yahpz.domain.MobileNavEntry
import com.yahpz.domain.NavigationStyle
import com.yahpz.domain.waitingDocumentsLabel

internal const val BOTTOM_BAR_TAG = "bottom-bar"
internal const val NAVIGATION_RAIL_TAG = "navigation-rail"

/** The one create action of the screen on show. */
data class CreateAction(val label: String, val onClick: () -> Unit)

/** Who is signed in, and the way to their account menu. */
data class AccountEntry(
    val name: String,
    /** Documents the person is asked to sign. */
    val toSign: Int = 0,
    val onOpen: () -> Unit,
)

/** The places a person moves between, and how many reports wait behind one of them. */
data class MainPlaces(val places: List<MobileNavEntry>, val selected: String?, val waiting: Map<String, Int> = emptyMap())

/**
 * Main navigation: a bar at the bottom of a phone, a rail beside the content from 600dp.
 * [pushed] is a screen opened over the tabs. On a phone it takes the whole screen; the rail stays beside it.
 */
@Composable
internal fun MainNavigation(
    layout: AdaptiveLayout,
    places: MainPlaces,
    onSelect: (String) -> Unit,
    create: CreateAction?,
    pushed: Boolean = false,
    /** The pushed screen has a blue head of its own. */
    pushedOnSign: Boolean = false,
    content: @Composable () -> Unit,
) {
    val underStatusBar = if (pushed && !pushedOnSign) FieldTheme.page else FieldTheme.navy
    if (layout.navigation == NavigationStyle.RAIL) {
        RailFrame(places, onSelect, create, underStatusBar, content)
        return
    }
    if (pushed) {
        BelowStatusBar(underStatusBar, content)
        return
    }
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        Box(Modifier.weight(1f).fillMaxWidth().background(underStatusBar).windowInsetsPadding(topRoom)) { content() }
        MainBottomBar(places, onSelect, create)
    }
}

/** Room for the clock and for the camera, which can reach lower than the status bar. */
internal val topRoom: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)

/** Only the strip behind the clock takes the head's colour. The bottom edge stays the page's. */
@Composable
internal fun BelowStatusBar(stripColor: Color, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        Box(Modifier.fillMaxWidth().background(stripColor).windowInsetsPadding(topRoom))
        Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(topRoom).safeDrawingPadding()) { content() }
    }
}

/** A wide screen is one blue frame, the rail and the clock's strip in it, and every page is a sheet inside. */
@Composable
private fun RailFrame(places: MainPlaces, onSelect: (String) -> Unit, create: CreateAction?, pageTop: Color, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxSize()
            .background(FieldTheme.navy)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        MainRail(places, onSelect, create)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.fillMaxWidth().windowInsetsPadding(topRoom))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // A page with a blue head runs into the frame. Rounding it would leave a light line in the corners.
                    .then(if (pageTop == FieldTheme.navy) Modifier else Modifier.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)))
                    .background(pageTop)
                    .consumeWindowInsets(topRoom),
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(FieldTheme.page)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                )
                Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
            }
        }
    }
}

private fun placeIcon(view: String): ImageVector = when (view) {
    "today" -> YzIcons.Home
    "cockpit" -> YzIcons.Cockpit
    "events" -> YzIcons.Events
    "mine" -> YzIcons.Edit
    else -> YzIcons.People
}

@Composable
private fun MainBottomBar(places: MainPlaces, onSelect: (String) -> Unit, create: CreateAction?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FieldTheme.page)
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag(BOTTOM_BAR_TAG),
    ) {
        Row(Modifier.weight(places.places.size.toFloat()).selectableGroup()) {
            places.places.forEach { place -> PlaceItem(place, places, Modifier.weight(1f), onRail = false) { onSelect(place.view) } }
        }
        if (create != null) CreateItem(create, Modifier.weight(1f), onRail = false)
    }
}

@Composable
private fun MainRail(places: MainPlaces, onSelect: (String) -> Unit, create: CreateAction?) {
    Column(
        modifier = Modifier
            .width(92.dp)
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical))
            // Scrolls on a phone held sideways, where not every item fits the height.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 18.dp)
            .testTag(NAVIGATION_RAIL_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (create != null) CreateItem(create, Modifier.fillMaxWidth(), onRail = true)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            places.places.forEach { place -> PlaceItem(place, places, Modifier.fillMaxWidth(), onRail = true) { onSelect(place.view) } }
        }
    }
}

@Composable
private fun PlaceItem(place: MobileNavEntry, places: MainPlaces, modifier: Modifier, onRail: Boolean, onClick: () -> Unit) {
    val selected = place.view == places.selected
    val pill = if (onRail) FieldTheme.navyRaised else FieldTheme.accentSubtle
    val selectedIcon = if (onRail) FieldTheme.onNavy else FieldTheme.accentOnSubtle
    val selectedInk = if (onRail) FieldTheme.onNavy else FieldTheme.textPrimary
    val restInk = if (onRail) FieldTheme.onNavyMuted else FieldTheme.textSecondary
    val waiting = places.waiting[place.view] ?: 0
    val interaction = remember { MutableInteractionSource() }
    val spoken = if (waiting > 0) "${place.label}, $waiting ממתינים לתיעוד" else place.label
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { contentDescription = spoken }
            .heightIn(min = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 34.dp)
                    .clip(CircleShape)
                    .background(if (selected) pill else Color.Transparent)
                    .indication(interaction, ripple()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    placeIcon(place.view),
                    contentDescription = null,
                    tint = if (selected) selectedIcon else restInk,
                )
            }
            if (waiting > 0) WaitingDot(waiting, Modifier.align(Alignment.TopEnd).padding(end = 10.dp))
        }
        PlaceLabel(place.label, if (selected) selectedInk else restInk)
    }
}

/** Opens something new, so it looks like a button and never like the place the person is in. */
@Composable
private fun CreateItem(create: CreateAction, modifier: Modifier, onRail: Boolean) {
    val shape = RoundedCornerShape(if (onRail) 18.dp else 12.dp)
    Column(
        modifier = modifier.clickable(role = Role.Button, onClick = create.onClick).heightIn(min = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .then(if (onRail) Modifier.size(56.dp) else Modifier.size(width = 64.dp, height = 34.dp))
                .background(if (onRail) FieldTheme.onNavy else FieldTheme.accent, shape),
            contentAlignment = Alignment.Center,
        ) { Icon(YzIcons.Plus, contentDescription = null, tint = if (onRail) FieldTheme.navy else FieldTheme.textOnAccent) }
        PlaceLabel(create.label, if (onRail) FieldTheme.onNavy else FieldTheme.textPrimary)
    }
}

@Composable
private fun PlaceLabel(text: String, color: Color) = Text(
    text,
    style = TypeScale.label,
    color = color,
    textAlign = TextAlign.Center,
    maxLines = 2,
)

@Composable
internal fun WaitingDot(count: Int, modifier: Modifier) {
    Box(
        modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).background(FieldTheme.go, CircleShape).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text("$count", style = TypeScale.micro.copy(fontWeight = FontWeight.Bold), color = FieldTheme.onGo) }
}

/** The person's initials, on the head of every main screen. */
@Composable
fun AccountButton(account: AccountEntry, modifier: Modifier = Modifier) {
    val spoken = "החשבון והכלים שלי, ${account.name}" + if (account.toSign > 0) ", ${waitingDocumentsLabel(account.toSign)}" else ""
    Box(modifier) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(FieldTheme.navyRaised)
                .clickable(role = Role.Button, onClick = account.onOpen)
                .semantics { contentDescription = spoken },
            contentAlignment = Alignment.Center,
        ) { Text(initialsOf(account.name), style = TypeScale.label, color = FieldTheme.onNavy, modifier = Modifier.clearAndSetSemantics {}) }
        if (account.toSign > 0) WaitingDot(account.toSign, Modifier.align(Alignment.TopStart).clearAndSetSemantics {})
    }
}

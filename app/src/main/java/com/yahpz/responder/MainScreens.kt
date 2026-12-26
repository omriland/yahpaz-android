package com.yahpz.responder

import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AdaptiveLayout
import com.yahpz.domain.MainDestination
import com.yahpz.domain.NavigationStyle
import com.yahpz.domain.destinationViews
import com.yahpz.domain.hebrewLongDate
import com.yahpz.domain.israelTodayDate
import com.yahpz.domain.mainDestinations
import java.time.Instant

/** Forms cover whatever they were opened from; every other tool sits under an open event. */
private val FORM_DESTINATIONS = setOf(
    ToolsDestination.NEW_EVENT,
    ToolsDestination.EDIT_EVENT,
    ToolsDestination.NEW_SHIFT,
    ToolsDestination.EDIT_SHIFT,
)

private val EVENT_TABS = setOf(AppTab.INBOX, AppTab.UNIT_EVENTS)
private val SHIFT_TABS = setOf(AppTab.SHIFTS, AppTab.UNIT_SHIFTS)

private enum class MoreDialog { VIEW_AS_USER, VIEW_AS_ROLE, FEEDBACK }

/** The one screen that covers the tabs now. Null while a tab itself is on show. */
private sealed interface PushedScreen {
    data class Tool(val destination: ToolsDestination) : PushedScreen
    data class Event(val id: String) : PushedScreen
    data class LiveShift(val id: String) : PushedScreen
}

private fun pushedScreen(ui: AppUiState, tab: AppTab, listDetail: Boolean): PushedScreen? {
    val tool = ui.toolsDestination.takeIf { it != ToolsDestination.HUB }?.let(PushedScreen::Tool)
    if (tool != null && tool.destination in FORM_DESTINATIONS) return tool
    val event = ui.openEventId?.takeUnless { listDetail && tab in EVENT_TABS && tool == null }
    if (event != null) return PushedScreen.Event(event)
    val shift = ui.liveShiftScreenId?.takeUnless { listDetail && tab in SHIFT_TABS && tool == null }
    if (shift != null) return PushedScreen.LiveShift(shift)
    return tool
}

/** The tabs, the navigation around them, and the screens that open over them. */
@Composable
fun MainScreens(app: AppModel, ui: AppUiState) {
    val layout = currentAdaptiveLayout()
    val onRail = layout.navigation == NavigationStyle.RAIL
    val allowed = remember(ui.roles) { allowedTabs(ui.roles) }
    val tab = ui.tab.takeIf { it in allowed } ?: AppTab.TODAY
    val now = rememberMinuteClock()
    val pushed = pushedScreen(ui, tab, layout.listDetail)
    val profile = ProfileEntry(ui.profile?.fullName.orEmpty(), onOpen = { app.setToolsDestination(ToolsDestination.PROFILE) })
    var dialog by remember { mutableStateOf<MoreDialog?>(null) }
    val create = createAction(app, tab).takeIf { pushed == null }

    val shiftOnScreen = pushed is PushedScreen.LiveShift || (layout.listDetail && tab in SHIFT_TABS && ui.liveShiftScreenId != null)
    val onShift = onShiftNotice(
        shift = ui.currentShift,
        now = now,
        onShiftScreen = shiftOnScreen && ui.liveShiftScreenId == ui.currentShift?.id,
        onOpen = { app.openLiveShift() },
        // On a phone, today already opens with the shift itself.
    )?.takeIf { onRail || tab != AppTab.TODAY }

    MainNavigation(
        layout = layout,
        destinations = remember(ui.roles, onRail) { mainDestinations(ui.roles, onRail) },
        selected = selectedDestination(ui, tab, onRail),
        onSelect = { app.openDestination(it) },
        profile = profile,
        onShift = onShift,
        // Beside an open item the button belongs to the list, not to the item.
        create = create.takeUnless { layout.listDetail },
        pushed = pushed != null,
    ) {
        if (pushed != null) {
            PushedBody(app, ui, pushed)
        } else {
            Crossfade(
                targetState = tab,
                animationSpec = tween(if (rememberReducedMotion()) 0 else 200),
                label = "main-tab",
            ) { shown ->
                TabWithDetail(app, ui, shown, layout, create) {
                    TabBody(app, ui, shown, now, profile.takeUnless { onRail }) { dialog = it }
                }
            }
        }
    }
    MoreDialogs(app, ui, dialog, onClose = { dialog = null })
}

private fun createAction(app: AppModel, tab: AppTab): CreateAction? = when (tab) {
    AppTab.UNIT_EVENTS -> CreateAction(NEW_EVENT_TITLE) { app.setToolsDestination(ToolsDestination.NEW_EVENT) }
    AppTab.UNIT_SHIFTS -> CreateAction(NEW_SHIFT_TITLE) { app.setToolsDestination(ToolsDestination.NEW_SHIFT) }
    else -> null
}

private fun selectedDestination(ui: AppUiState, tab: AppTab, onRail: Boolean): MainDestination? = when {
    onRail && ui.toolsDestination == ToolsDestination.COCKPIT -> MainDestination.COCKPIT
    onRail && ui.toolsDestination == ToolsDestination.MAP -> MainDestination.MAP
    else -> MainDestination.entries.firstOrNull { destination -> destination.views.any { appTabForMobileView(it) == tab } }
}

/** A destination with two lists opens the person's own one. */
private fun AppModel.openDestination(destination: MainDestination) {
    when (destination) {
        MainDestination.COCKPIT -> openTool(ToolsDestination.COCKPIT)
        MainDestination.MAP -> openTool(ToolsDestination.MAP)
        else -> destination.views.firstNotNullOfOrNull(::appTabForMobileView)?.let(::setTab)
    }
}

private fun AppModel.openTool(destination: ToolsDestination) {
    setTab(AppTab.MORE)
    setToolsDestination(destination)
}

/** On a wide screen, the events and shifts lists keep their open item beside them. */
@Composable
private fun TabWithDetail(
    app: AppModel,
    ui: AppUiState,
    tab: AppTab,
    layout: AdaptiveLayout,
    create: CreateAction?,
    list: @Composable () -> Unit,
) {
    val eventId = ui.openEventId
    val shiftId = ui.liveShiftScreenId
    when (tab) {
        in EVENT_TABS -> ListDetailLayout(
            layout = layout,
            detailPane = eventId?.let { id -> { EventDetailScreen(id, ui, rememberEventActions(app), besideList = true) } },
            onCloseDetail = app::closeEvent,
            list = { ListWithCreate(layout, create, list) },
        )
        in SHIFT_TABS -> ListDetailLayout(
            layout = layout,
            detailPane = shiftId?.let { id -> { LiveShiftScreen(id, app, ui, onBack = app::closeLiveShift, besideList = true) } },
            onCloseDetail = app::closeLiveShift,
            list = { ListWithCreate(layout, create, list) },
        )
        else -> list()
    }
}

@Composable
private fun ListWithCreate(layout: AdaptiveLayout, create: CreateAction?, list: @Composable () -> Unit) {
    if (!layout.listDetail || create == null) return list()
    Box(Modifier.fillMaxSize()) {
        list()
        PrimaryCreateFab(create.label, Modifier.align(Alignment.BottomEnd).padding(16.dp), create.onClick)
    }
}

@Composable
private fun rememberEventActions(app: AppModel): EventDetailActions = remember(app) { EventDetailActions.of(app) }

// ---------- tabs ----------

@Composable
private fun TabBody(
    app: AppModel,
    ui: AppUiState,
    tab: AppTab,
    now: Instant,
    profile: ProfileEntry?,
    onDialog: (MoreDialog) -> Unit,
) {
    val context = LocalContext.current
    val header: @Composable () -> Unit = { TabHead(app, ui, tab, profile) }
    when (tab) {
        AppTab.TODAY -> TodayScreen(app, ui, now, header)
        AppTab.INBOX -> InboxScreen(app, ui, header)
        AppTab.UNIT_EVENTS -> UnitEventsScreen(app, ui, header)
        AppTab.SHIFTS -> MyShiftsScreen(app, ui, now, header)
        AppTab.UNIT_SHIFTS -> UnitShiftsScreen(app, ui, now, header)
        AppTab.CONTACTS -> ContactsScreen(app, ui, header)
        AppTab.MORE -> MoreScreen(
            ui = ui,
            actions = MoreActions(
                open = app::setToolsDestination,
                feedback = { onDialog(MoreDialog.FEEDBACK) },
                support = { openSupportWhatsapp(context) },
                viewAsUser = { onDialog(MoreDialog.VIEW_AS_USER) },
                viewAsRole = { onDialog(MoreDialog.VIEW_AS_ROLE) },
                privacy = app::openPrivacy,
            ),
            header = header,
        )
    }
}

private const val OWN_LIST_LABEL = "שלי"
private const val UNIT_LIST_LABEL = "היחידה"

/** The tab's name, the way to the profile, and for events and shifts the choice between own and unit. */
@Composable
private fun TabHead(app: AppModel, ui: AppUiState, tab: AppTab, profile: ProfileEntry?) {
    val destination = MainDestination.entries.first { destination -> destination.views.any { appTabForMobileView(it) == tab } }
    val lists = destinationViews(destination, ui.roles).mapNotNull(::appTabForMobileView)
    MainHead(
        title = destination.label,
        sub = if (tab == AppTab.TODAY) hebrewLongDate(israelTodayDate()) else null,
        actions = { if (profile != null) ProfileButton(profile) },
    )
    if (lists.size > 1) {
        UnderlineTabs(listOf(OWN_LIST_LABEL, UNIT_LIST_LABEL), lists.indexOf(tab), onSelect = { app.setTab(lists[it]) })
    }
}

// ---------- screens over the tabs ----------

@Composable
private fun PushedBody(app: AppModel, ui: AppUiState, pushed: PushedScreen) {
    when (pushed) {
        is PushedScreen.Event -> {
            BackHandler(onBack = app::closeEvent)
            AdaptiveContentFrame(currentAdaptiveLayout()) { EventDetailScreen(pushed.id, ui, rememberEventActions(app)) }
        }
        is PushedScreen.LiveShift -> {
            BackHandler(onBack = app::closeLiveShift)
            AdaptiveContentFrame(currentAdaptiveLayout()) { LiveShiftScreen(pushed.id, app, ui, onBack = app::closeLiveShift) }
        }
        is PushedScreen.Tool -> {
            val goBack = { app.setToolsDestination(destinationBehind(pushed.destination)) }
            BackHandler(onBack = goBack)
            ToolBody(app, ui, pushed.destination, goBack)
        }
    }
}

private fun destinationBehind(destination: ToolsDestination): ToolsDestination =
    if (destination == ToolsDestination.REPORT) ToolsDestination.REPORT_CATALOG else ToolsDestination.HUB

@Composable
private fun ToolBody(app: AppModel, ui: AppUiState, destination: ToolsDestination, onBack: () -> Unit) {
    val capped: @Composable (@Composable () -> Unit) -> Unit = { AdaptiveContentFrame(currentAdaptiveLayout(), it) }
    when (destination) {
        ToolsDestination.HUB -> {}
        ToolsDestination.PROFILE -> capped { ProfileScreen(app, ui, onBack) }
        ToolsDestination.MY_KM -> capped { MyKmScreen(ui.userId, onBack) }
        ToolsDestination.MAP -> MapScreen(app, ui, onBack)
        ToolsDestination.COCKPIT -> CockpitScreen(app, ui, onBack)
        ToolsDestination.REPORT_CATALOG -> capped { ReportsCatalogScreen(app, ui, onBack) }
        ToolsDestination.REPORT -> ReportScreen(app, ui, onBack)
        ToolsDestination.ADMIN_USERS -> AdminUsersScreen(app, ui, onBack)
        ToolsDestination.CLOSED_LISTS -> ClosedListsScreen(app, onBack)
        ToolsDestination.FUEL_QUARTER -> FuelQuarterScreen(app, ui, onBack)
        ToolsDestination.BROADCAST -> BroadcastScreen(app, ui, onBack)
        ToolsDestination.NEW_EVENT -> capped { EventFormScreen(app, ui, onBack) }
        ToolsDestination.EDIT_EVENT -> capped { EventFormScreen(app, ui, onBack, eventId = ui.editingEventId) }
        ToolsDestination.NEW_SHIFT -> capped { ShiftFormScreen(app, ui, onBack) }
        ToolsDestination.EDIT_SHIFT -> capped { ShiftFormScreen(app, ui, onBack, shiftId = ui.editingShiftId) }
    }
}

@Composable
private fun MoreDialogs(app: AppModel, ui: AppUiState, dialog: MoreDialog?, onClose: () -> Unit) {
    when (dialog) {
        null -> {}
        MoreDialog.VIEW_AS_ROLE -> RolePreviewSheet(
            onClose = onClose,
            onPick = { role ->
                onClose()
                app.startRolePreview(role)
            },
        )
        MoreDialog.VIEW_AS_USER -> ui.userId?.let { actorId ->
            ImpersonationSheet(actorUserId = actorId, onClose = onClose, onConfirm = app::startImpersonation)
        }
        MoreDialog.FEEDBACK -> FeedbackSheet(
            onDismiss = onClose,
            onSubmit = { kind, body, audio, mime, attachments ->
                app.submitUserFeedback(kind, body, feedbackPagePathForUi(ui), audio, mime, attachments)
            },
        )
    }
}

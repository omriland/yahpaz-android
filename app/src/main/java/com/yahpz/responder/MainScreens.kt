package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AdaptiveLayout
import com.yahpz.domain.NavigationStyle
import com.yahpz.domain.mainPlaces
import java.time.Instant

/** Forms cover whatever they were opened from; every other tool sits under an open event. */
private val FORM_DESTINATIONS = setOf(
    ToolsDestination.NEW_EVENT,
    ToolsDestination.EDIT_EVENT,
    ToolsDestination.NEW_SHIFT,
    ToolsDestination.EDIT_SHIFT,
)

private val EVENT_TABS = setOf(AppTab.TODAY, AppTab.COCKPIT, AppTab.INBOX, AppTab.UNIT_EVENTS)

private enum class AccountDialog { MENU, VIEW_AS_USER, VIEW_AS_ROLE, FEEDBACK }

/** Where a person of these roles lands, and where back leads. */
internal fun frontTab(roles: List<String>): AppTab =
    mainPlaces(roles).firstNotNullOfOrNull { appTabForMobileView(it.view) } ?: AppTab.TODAY

private fun shownTab(ui: AppUiState): AppTab = ui.tab.takeIf { it in allowedTabs(ui.roles) } ?: frontTab(ui.roles)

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

/** Whether blue is under the status bar, so the icons there must be light. */
internal fun AppUiState.showsBlueTop(layout: AdaptiveLayout): Boolean {
    if (!isSignedIn || privacyOpen) return false
    if (showsViewAsBanner) return true
    if (mustChangePassword || trackToken != null || sessionOffline) return false
    if (signing.isOpen) return true
    if (fillEventId != null) return false
    if (layout.navigation == NavigationStyle.RAIL) return true
    val tab = shownTab(this)
    return when (pushedScreen(this, tab, layout.listDetail)) {
        null -> tab !in SHIFT_TABS
        is PushedScreen.Event -> true
        else -> false
    }
}

/** The tabs, the navigation around them, and the screens that open over them. */
@Composable
fun MainScreens(app: AppModel, ui: AppUiState) {
    val layout = currentAdaptiveLayout()
    val tab = shownTab(ui)
    val now = rememberMinuteClock()
    val pushed = pushedScreen(ui, tab, layout.listDetail)
    // A list keeps its place and its filter while something is open over it.
    val places = rememberSaveableStateHolder()
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    val account = AccountEntry(ui.profile?.fullName.orEmpty(), ui.documentsToSign, onOpen = { dialog = AccountDialog.MENU })
    val onShift = onShiftNotice(ui.currentShift, now, onShiftScreen = false, onOpen = { app.openLiveShift() })
    OnShiftEnded(ui.currentShift, now, app::refreshShiftBar)

    MainNavigation(
        layout = layout,
        places = MainPlaces(
            places = remember(ui.roles) { mainPlaces(ui.roles) },
            selected = mainPlaces(ui.roles).firstOrNull { appTabForMobileView(it.view) == tab }?.view,
            waiting = if (ui.canManageUnit) mapOf("mine" to waitingReports(ui).size) else emptyMap(),
        ),
        onSelect = { view -> appTabForMobileView(view)?.let(app::setTab) },
        create = CreateAction(NEW_EVENT_TITLE) { app.setToolsDestination(ToolsDestination.NEW_EVENT) }.takeIf { ui.canManageUnit },
        pushed = pushed != null || tab in SHIFT_TABS,
        pushedOnSign = pushed is PushedScreen.Event,
    ) {
        if (pushed != null) {
            PushedBody(app, ui, pushed)
        } else {
            BackHandler(enabled = tab in SHIFT_TABS, onBack = app::closeShifts)
            Crossfade(
                targetState = tab,
                animationSpec = tween(if (rememberReducedMotion()) 0 else 200),
                label = "main-tab",
            ) { shown ->
                places.SaveableStateProvider(shown.name) {
                    TabWithDetail(app, ui, shown, layout) { TabBody(app, ui, shown, now, account, onShift) }
                }
            }
        }
    }
    AccountDialogs(app, ui, dialog, onShow = { dialog = it })
}

/** On a wide screen, the events and shifts lists keep their open item beside them. */
@Composable
private fun TabWithDetail(
    app: AppModel,
    ui: AppUiState,
    tab: AppTab,
    layout: AdaptiveLayout,
    list: @Composable () -> Unit,
) {
    val eventId = ui.openEventId
    val shiftId = ui.liveShiftScreenId
    when (tab) {
        in EVENT_TABS -> HeadedListDetail(
            layout = layout,
            detailPane = eventId?.let { id -> { EventDetailScreen(id, ui, rememberEventActions(app), besideList = true) } },
            onCloseDetail = app::closeEvent,
            page = list,
        )
        in SHIFT_TABS -> ListDetailLayout(
            layout = layout,
            detailPane = shiftId?.let { id -> { LiveShiftScreen(id, app, ui, onBack = app::closeLiveShift, besideList = true) } },
            onCloseDetail = app::closeLiveShift,
            list = { ShiftsWithCreate(app, tab, list) },
        )
        else -> list()
    }
}

@Composable
private fun ShiftsWithCreate(app: AppModel, tab: AppTab, list: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        list()
        if (tab == AppTab.UNIT_SHIFTS) {
            PrimaryCreateFab(NEW_SHIFT_TITLE, Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                app.setToolsDestination(ToolsDestination.NEW_SHIFT)
            }
        }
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
    account: AccountEntry,
    onShift: OnShiftNotice?,
) {
    val head: PageHead = { below -> TabHead(ui, tab, account, onShift, app.signing::resume, below) }
    when (tab) {
        AppTab.TODAY -> HomeScreen(app, ui, now, head)
        AppTab.COCKPIT -> CockpitScreen(app, ui, now, head)
        AppTab.INBOX -> if (ui.canManageUnit) LeadDocumentation(app, ui, now, head) else OwnEventsScreen(app, ui, head)
        AppTab.UNIT_EVENTS -> UnitEventsScreen(app, ui, now, head)
        AppTab.SHIFTS -> MyShiftsScreen(app, ui, now) { ShiftsHead(app, ui, tab) }
        AppTab.UNIT_SHIFTS -> UnitShiftsScreen(app, ui, now) { ShiftsHead(app, ui, tab) }
        AppTab.CONTACTS -> ContactsScreen(app, ui, head)
    }
}

/** A shift lead's own reports, with the finished ones one step behind them. */
@Composable
private fun LeadDocumentation(app: AppModel, ui: AppUiState, now: Instant, head: PageHead) {
    if (ui.documentedOpen) {
        DocumentedEventsScreen(app, ui, onBack = { app.showDocumented(false) })
    } else {
        HomeScreen(app, ui, now, head, onDocumented = { app.showDocumented(true) })
    }
}

/** The place's name, the account, and the running shift. */
@Composable
private fun TabHead(
    ui: AppUiState,
    tab: AppTab,
    account: AccountEntry,
    onShift: OnShiftNotice?,
    onSign: () -> Unit,
    below: @Composable () -> Unit,
) {
    val place = mainPlaces(ui.roles).firstOrNull { appTabForMobileView(it.view) == tab }
    SignHead(place?.label.orEmpty(), account) {
        if (onShift != null && tab != AppTab.CONTACTS) {
            OnShiftBar(onShift, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
        }
        ui.signing.postponedUntilMs?.let { PostponedSigningBar(it, onSign, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) }
        below()
    }
}

private const val OWN_LIST_LABEL = "שלי"
private const val UNIT_LIST_LABEL = "היחידה"

/** The way back, and for whoever manages the unit the choice between own shifts and all of them. */
@Composable
private fun ShiftsHead(app: AppModel, ui: AppUiState, tab: AppTab) {
    ScreenBar("משמרות", onBack = app::closeShifts)
    if (!ui.canManageUnit) return
    ChipRow(edge = 20) {
        YzChip(OWN_LIST_LABEL, tab == AppTab.SHIFTS, { app.setTab(AppTab.SHIFTS) })
        YzChip(UNIT_LIST_LABEL, tab == AppTab.UNIT_SHIFTS, { app.setTab(AppTab.UNIT_SHIFTS) })
    }
}

// ---------- screens over the tabs ----------

@Composable
private fun PushedBody(app: AppModel, ui: AppUiState, pushed: PushedScreen) {
    when (pushed) {
        is PushedScreen.Event -> {
            BackHandler(onBack = app::closeEvent)
            // Its blue head runs edge to edge, so the page takes the full width like the list does.
            EventDetailScreen(pushed.id, ui, rememberEventActions(app))
        }
        is PushedScreen.LiveShift -> {
            BackHandler(onBack = app::closeLiveShift)
            AdaptiveContentFrame(currentAdaptiveLayout()) { LiveShiftScreen(pushed.id, app, ui, onBack = app::closeLiveShift) }
        }
        is PushedScreen.Tool -> {
            BackHandler(onBack = app::closeTool)
            ToolBody(app, ui, pushed.destination, app::closeTool)
        }
    }
}

@Composable
private fun ToolBody(app: AppModel, ui: AppUiState, destination: ToolsDestination, onBack: () -> Unit) {
    val capped: @Composable (@Composable () -> Unit) -> Unit = { AdaptiveContentFrame(currentAdaptiveLayout(), it) }
    when (destination) {
        ToolsDestination.HUB -> {}
        ToolsDestination.PROFILE -> capped { ProfileScreen(app, ui, onBack) }
        ToolsDestination.MY_KM -> capped { MyKmScreen(ui.userId, onBack) }
        ToolsDestination.MY_DOCUMENTS -> capped {
            MyDocumentsScreen(ui, remember(app) { SigningActions.of(app.signing) }, onReload = app::reloadMyDocuments, onBack)
        }
        ToolsDestination.ADMIN_DOCUMENTS -> capped { AdminDocumentsScreen(onBack) }
        ToolsDestination.MAP -> MapScreen(app, ui, onBack)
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
private fun AccountDialogs(app: AppModel, ui: AppUiState, dialog: AccountDialog?, onShow: (AccountDialog?) -> Unit) {
    val context = LocalContext.current
    val close = { onShow(null) }
    fun leaving(action: () -> Unit): () -> Unit = {
        close()
        action()
    }
    when (dialog) {
        null -> {}
        AccountDialog.MENU -> AccountSheet(
            ui = ui,
            actions = AccountActions(
                openTool = { tool -> leaving { app.setToolsDestination(tool) }() },
                openShifts = leaving { app.setTab(AppTab.SHIFTS) },
                feedback = { onShow(AccountDialog.FEEDBACK) },
                support = leaving { openSupportWhatsapp(context) },
                viewAsUser = { onShow(AccountDialog.VIEW_AS_USER) },
                viewAsRole = { onShow(AccountDialog.VIEW_AS_ROLE) },
                privacy = leaving(app::openPrivacy),
            ),
            onDismiss = close,
        )
        AccountDialog.VIEW_AS_ROLE -> RolePreviewSheet(
            onClose = close,
            onPick = { role ->
                close()
                app.startRolePreview(role)
            },
        )
        AccountDialog.VIEW_AS_USER -> ui.userId?.let { actorId ->
            ImpersonationSheet(actorUserId = actorId, onClose = close, onConfirm = app::startImpersonation)
        }
        AccountDialog.FEEDBACK -> FeedbackSheet(
            onDismiss = close,
            onSubmit = { kind, body, audio, mime, attachments ->
                app.submitUserFeedback(kind, body, feedbackPagePathForUi(ui), audio, mime, attachments)
            },
        )
    }
}

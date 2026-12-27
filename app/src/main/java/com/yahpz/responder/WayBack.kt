package com.yahpz.responder

/** Opened from the account menu or a personal area, so they have a way back and stand over the bar. */
internal val SHIFT_TABS = setOf(AppTab.SHIFTS, AppTab.UNIT_SHIFTS)

internal fun AppUiState.withTab(next: AppTab): AppUiState = copy(
    tab = next,
    tabBehindShifts = when {
        next !in SHIFT_TABS -> null
        tab in SHIFT_TABS -> tabBehindShifts
        else -> tab
    },
    toolsDestination = ToolsDestination.HUB,
    documentedOpen = false,
    openEventId = null,
    liveShiftScreenId = null,
)

/** Back from the shifts: to the tab they were opened from. */
internal fun AppUiState.withShiftsClosed(): AppUiState = withTab(tabBehindShifts ?: frontTab(roles))

/** Opens a screen over whatever is open now, and remembers what that was. */
internal fun AppUiState.withTool(next: ToolsDestination): AppUiState = copy(
    toolsDestination = next,
    toolsBehind = when (toolsDestination) {
        ToolsDestination.HUB -> emptyList()
        next -> toolsBehind
        else -> toolsBehind + toolsDestination
    },
    editingEventId = editingEventId.takeIf { next == ToolsDestination.EDIT_EVENT },
    editingShiftId = editingShiftId.takeIf { next == ToolsDestination.EDIT_SHIFT },
)

/** Back from a screen: to the one it was opened over. A report restored after the app was closed still knows its list. */
internal fun AppUiState.withToolClosed(): AppUiState {
    val behind = toolsBehind.lastOrNull()
        ?: if (toolsDestination == ToolsDestination.REPORT) ToolsDestination.REPORT_CATALOG else ToolsDestination.HUB
    return copy(toolsDestination = behind, toolsBehind = toolsBehind.dropLast(1), editingEventId = null, editingShiftId = null)
}

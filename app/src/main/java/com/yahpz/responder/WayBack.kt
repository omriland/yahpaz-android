package com.yahpz.responder

import com.yahpz.domain.CurrentShift
import com.yahpz.domain.ShiftPhase
import com.yahpz.domain.shiftWindowPhase
import java.time.Instant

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

/**
 * The server's answer on the person's current shift. None after the hours ended means everything is documented, so a
 * shift being read stays open. None at any other time means the shift is no longer theirs, and its screen closes.
 */
internal fun AppUiState.withCurrentShift(next: CurrentShift?, now: Instant): AppUiState {
    val previous = currentShift
    val lostOpenShift = next == null && previous != null && previous.id == liveShiftScreenId &&
        shiftWindowPhase(previous.startsAt, previous.endsAt, now) != ShiftPhase.FINISHING
    return copy(currentShift = next, liveShiftScreenId = liveShiftScreenId.takeUnless { lostOpenShift })
}

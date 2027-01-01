package com.yahpz.responder

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

private var openWindows by mutableIntStateOf(0)

/** Put in every sheet and dialog: someone may be in the middle of something there, so the signing screen waits. */
@Composable
internal fun HoldsSigning() {
    DisposableEffect(Unit) {
        openWindows++
        onDispose { openWindows-- }
    }
}

/** Screens with nothing to fill in. From any other, the signing screen waits until it is closed. */
private val READ_ONLY_TOOLS = setOf(
    ToolsDestination.HUB,
    ToolsDestination.MY_KM,
    ToolsDestination.MAP,
    ToolsDestination.REPORT_CATALOG,
    ToolsDestination.REPORT,
    ToolsDestination.ADMIN_DOCUMENTS,
)

internal fun AppUiState.allowsSigningScreen(): Boolean =
    isSignedIn && !mustChangePassword && forceUpdate == null && !privacyOpen &&
        fillEventId == null && trackToken == null && toolsDestination in READ_ONLY_TOOLS

/** A document that arrived, or a postponement that ended, while the app is in use. Never takes anyone out of a form. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OpenSigningWhenFree(ui: AppUiState, onOpen: () -> Unit) {
    val waits = ui.signing.due.isNotEmpty() && !ui.signing.isOpen
    val free = ui.allowsSigningScreen() && openWindows == 0 && !WindowInsets.isImeVisible
    LaunchedEffect(waits, free) {
        if (waits && free) onOpen()
    }
}

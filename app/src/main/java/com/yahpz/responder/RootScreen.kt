package com.yahpz.responder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yahpz.domain.OFFLINE_RETRY_ACTION
import com.yahpz.domain.OFFLINE_RETRY_BANNER
import com.yahpz.domain.normalizeLoginEmail
import com.yahpz.domain.normalizeLoginSecret
import kotlinx.coroutines.launch

/** What the app shows, from the outside in: what must be settled first, then an open report, then the tabs. */
@Composable
fun RootScreen(
    app: AppModel,
    ui: AppUiState,
    onPlayUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(FieldTheme.page)) {
        Column(Modifier.fillMaxSize()) {
            val bannerShown = TopBanners(app, ui)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    // The banner already sits under the status bar; the screen below must not leave that room again.
                    .then(if (bannerShown) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
            ) {
                CurrentScreen(app, ui, onPlayUpdate)
                val ready = ui.isSignedIn && ui.forceUpdate == null && !ui.mustChangePassword
                if (ui.personalVehiclePromptOpen && ready) {
                    PersonalVehiclePromptSheet(onDismiss = app::dismissPersonalVehiclePrompt)
                }
            }
        }
        ui.toast?.let { toast ->
            Snackbar(
                text = toast,
                tone = ui.toastTone,
                onDismiss = app::dismissToast,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = SNACKBAR_BOTTOM_ROOM)
                    .widthIn(max = 560.dp),
            )
        }
        if (ui.privacyOpen && ui.forceUpdate == null) PrivacyPolicyScreen(onClose = app::closePrivacy)
        val optionalUpdate = ui.optionalUpdate
        if (optionalUpdate != null && ui.forceUpdate == null && !ui.privacyOpen) {
            OptionalUpdateSheet(
                update = optionalUpdate,
                onLater = {
                    OptionalUpdatePrefs.skip(context, optionalUpdate.latestVersionCode)
                    app.dismissOptionalUpdate()
                },
            )
        }
    }
}

/** Keeps the message above the navigation bar and above a docked button. */
private val SNACKBAR_BOTTOM_ROOM = 88.dp

/** Lines that stay over every screen while they are true. Returns whether any is on show. */
@Composable
private fun TopBanners(app: AppModel, ui: AppUiState): Boolean {
    if (!ui.isSignedIn || ui.forceUpdate != null) return false
    val viewAs = viewAsBanner(app, ui)
    if (viewAs != null) {
        TopBanner(viewAs.text, viewAs.stopLabel, viewAs.onStop, Modifier.statusBarsPadding(), YzIcons.Eye, navy = true)
    }
    if (ui.sessionOffline) {
        val room = if (viewAs == null) Modifier.statusBarsPadding() else Modifier
        TopBanner(OFFLINE_RETRY_BANNER, OFFLINE_RETRY_ACTION, app::retrySession, room, YzIcons.Offline)
    }
    return viewAs != null || ui.sessionOffline
}

@Composable
private fun CurrentScreen(app: AppModel, ui: AppUiState, onPlayUpdate: () -> Unit) {
    val sideBySideReport = currentAdaptiveLayout().reportSideBySide
    when {
        ui.booting -> Booting()
        ui.forceUpdate != null -> ForceUpdateScreen(ui.forceUpdate, ui.installedFromPlay, onPlayUpdate)
        ui.trackToken != null && !ui.isSignedIn -> SafeEdgeScreen { LiveTrackScreen(ui.trackToken, app::closeTrack) }
        ui.sessionOffline && !ui.isSignedIn -> SafeEdgeScreen {
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                EmptyState(title = OFFLINE_RETRY_BANNER, actionTitle = OFFLINE_RETRY_ACTION, onAction = app::retrySession)
            }
        }
        !ui.isSignedIn -> LoginGate(app, ui)
        ui.mustChangePassword -> SafeEdgeScreen { NewPasswordScreen(app) }
        ui.fillEventId != null -> SafeEdgeScreen(capWidth = !sideBySideReport) {
            if (ui.fillShiftBorn) ShiftBornFillScreen(ui.fillEventId, app) else FillScreen(ui.fillEventId, app)
        }
        else -> MainScreens(app, ui)
    }
    val trackOverTabs = ui.trackToken != null && ui.isSignedIn && ui.forceUpdate == null &&
        ui.fillEventId == null && !ui.mustChangePassword
    val trackShown = trackOverTabs || (ui.trackToken != null && !ui.isSignedIn && ui.forceUpdate == null && !ui.booting)
    BackHandler(enabled = trackShown, onBack = app::closeTrack)
    if (trackOverTabs) {
        Box(Modifier.fillMaxSize().background(FieldTheme.page)) {
            SafeEdgeScreen { LiveTrackScreen(ui.trackToken.orEmpty(), app::closeTrack) }
        }
    }
}

/** A screen with no navigation around it, kept clear of the system bars and at a readable width. */
@Composable
private fun SafeEdgeScreen(capWidth: Boolean = true, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(FieldTheme.page).safeDrawingPadding()) {
        val layout = currentAdaptiveLayout()
        AdaptiveContentFrame(if (capWidth) layout else layout.copy(contentMaxWidthDp = null), content)
    }
}

@Composable
private fun Booting() {
    Column(
        modifier = Modifier.fillMaxSize().background(FieldTheme.navy),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(APP_NAME, style = TypeScale.brand, color = FieldTheme.onNavy)
        CircularProgressIndicator(color = FieldTheme.onNavyMuted, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
    }
}

internal const val APP_NAME = "אבן דרך"

@Composable
private fun LoginGate(app: AppModel, ui: AppUiState) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(LoginMode.SIGNIN) }
    var resetError by remember { mutableStateOf<String?>(null) }
    var resetBusy by remember { mutableStateOf(false) }

    fun requestReset(address: String) {
        scope.launch {
            resetBusy = true
            resetError = YahpazAPI.requestPasswordReset(address)
            if (resetError == null) mode = LoginMode.RESET_SENT
            resetBusy = false
        }
    }
    fun toggleMode() {
        resetError = null
        app.clearSignInError()
        mode = if (mode == LoginMode.SIGNIN) LoginMode.RESET else LoginMode.SIGNIN
    }
    BackHandler(enabled = mode != LoginMode.SIGNIN, onBack = ::toggleMode)
    LoginScreen(
        busy = if (mode == LoginMode.SIGNIN) ui.signingIn else resetBusy,
        error = if (mode == LoginMode.SIGNIN) ui.signInError else resetError,
        email = email,
        password = password,
        mode = mode,
        onEmail = { email = it },
        onPassword = { password = it },
        onSubmit = {
            val address = normalizeLoginEmail(email)
            if (mode == LoginMode.SIGNIN) app.submitSignIn(address, normalizeLoginSecret(password)) else requestReset(address)
        },
        onToggleMode = ::toggleMode,
        onSupport = { openSupportWhatsapp(context) },
        onOpenPrivacy = app::openPrivacy,
    )
}

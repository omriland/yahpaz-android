package com.yahpz.responder

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yahpz.domain.LIVE_SHARING_STOPS_ON_LOCK_NOTE
import kotlinx.coroutines.launch

@Composable
fun LiveTrackScreen(token: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val tracker = remember { LocationTracker(context.applicationContext) }
    val state by tracker.state.collectAsState()
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        tracker.onPermissionResult(grants.values.any { it })
    }

    LaunchedEffect(token) {
        if (tracker.hasLocationPermission()) {
            tracker.start(token)
        } else {
            permission.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
            tracker.start(token)
        }
    }
    DisposableEffect(token) {
        onDispose { tracker.stop() }
    }

    Column(Modifier.fillMaxSize().background(FieldTheme.page)) {
        ScreenBar(
            "שיתוף מיקום",
            onBack = {
                tracker.stop()
                onClose()
            },
            backLabel = "סגירה",
            backIcon = YzIcons.Close,
        )
        Column(
            Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            NavyCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.sharing) Beacon() else Icon(YzIcons.Pin, contentDescription = null, tint = FieldTheme.onNavyMuted)
                    Text(state.statusText, style = TypeScale.section, color = FieldTheme.onNavy)
                }
                if (state.ended) Text("אפשר לסגור את המסך.", style = TypeScale.meta, color = FieldTheme.onNavyMuted)
            }
            state.failed?.takeUnless { state.ended }?.let { NoteBox(it, tone = NoteTone.BAD) }
            NoteBox(LIVE_SHARING_STOPS_ON_LOCK_NOTE)
        }
    }
}

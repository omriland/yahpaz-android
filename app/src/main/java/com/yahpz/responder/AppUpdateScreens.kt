package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private const val UPDATE_NEEDED_TITLE = "יש גרסה חדשה. צריך לעדכן כדי להמשיך"
private const val DOWNLOAD_FAILED = "ההורדה נכשלה. נסו שוב."
private const val INSTALL_PERMISSION_NEEDED = "אשרו התקנה מאבן דרך בהגדרות, ואז לחצו עדכון שוב."

private class UpdateStep(val title: String, val text: String)

private val UPDATE_STEPS = listOf(
    UpdateStep("הורדה", "כדאי להישאר במסך הזה עד שהיא מסתיימת."),
    UpdateStep("אישור התקנה", "המכשיר יבקש לאשר התקנה מהאפליקציה הזאת."),
    UpdateStep("הפעלה מחדש", "פותחים שוב את האפליקציה, עם אותו חשבון."),
)

/** The app cannot be used until it is updated. */
@Composable
internal fun ForceUpdateScreen(update: ForceUpdateRequired, installedFromPlay: Boolean, onPlayUpdate: () -> Unit) {
    val downloads = remember { ApkDownload() }
    Box(Modifier.fillMaxSize().background(FieldTheme.navy).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxHeight().padding(horizontal = 24.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 40.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(APP_NAME, style = TypeScale.brand.copy(fontSize = 40.sp), color = FieldTheme.onNavy)
                Text(
                    UPDATE_NEEDED_TITLE,
                    style = TypeScale.display,
                    color = FieldTheme.onNavy,
                    modifier = Modifier.semantics { heading() },
                )
                if (update.messageHe.isNotBlank()) Text(update.messageHe, style = TypeScale.body, color = FieldTheme.onNavyMuted)
                if (!installedFromPlay) UPDATE_STEPS.forEachIndexed { index, step -> UpdateStepRow(index + 1, step) }
            }
            Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DownloadState(downloads, onNavy = true)
                if (installedFromPlay) {
                    YzButton("עדכון גרסה", onPlayUpdate, Modifier.fillMaxWidth(), look = ButtonLook.ON_NAVY, large = true)
                } else {
                    DownloadButton("הורדה והתקנה", update.apkUrl, downloads, ButtonLook.ON_NAVY)
                }
            }
        }
    }
}

@Composable
private fun UpdateStepRow(number: Int, step: UpdateStep) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(28.dp).border(1.dp, FieldTheme.onNavyMuted, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("$number", style = TypeScale.metaStrong, color = FieldTheme.onNavy) }
        Column {
            Text(step.title, style = TypeScale.bodyStrong, color = FieldTheme.onNavy)
            Text(step.text, style = TypeScale.meta, color = FieldTheme.onNavyMuted)
        }
    }
}

@Composable
internal fun OptionalUpdateSheet(update: OptionalUpdateAvailable, onLater: () -> Unit) {
    val downloads = remember { ApkDownload() }
    AdaptiveBottomSheet(onDismissRequest = { if (!downloads.busy) onLater() }) {
        SheetBody("גרסה חדשה", sub = update.messageHe.ifBlank { DEFAULT_OPTIONAL_UPDATE_MESSAGE }) {
            DownloadState(downloads, onNavy = false)
            DownloadButton("עדכון", update.apkUrl, downloads, ButtonLook.FILLED)
            YzButton("אחר כך", onLater, Modifier.fillMaxWidth(), look = ButtonLook.TEXT, enabled = !downloads.busy)
        }
    }
}

private class ApkDownload {
    var busy by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var error by mutableStateOf<String?>(null)
}

@Composable
private fun DownloadState(download: ApkDownload, onNavy: Boolean) {
    download.error?.let { NoteBox(it, tone = NoteTone.BAD) }
    if (!download.busy) return
    val ink = if (onNavy) FieldTheme.onNavy else FieldTheme.textPrimary
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("מוריד את העדכון…", style = TypeScale.bodyStrong, color = ink)
            Text("${(download.progress * 100).toInt()}%", style = TypeScale.numeric, color = ink)
        }
        if (onNavy) {
            Meter(download.progress, track = FieldTheme.onNavy.copy(alpha = 0.2f), fill = FieldTheme.onNavy)
        } else {
            Meter(download.progress)
        }
    }
}

/** Downloads and installs the APK in-process. Do not open the APK URL in a browser. */
@Composable
private fun DownloadButton(title: String, apkUrl: String, download: ApkDownload, look: ButtonLook) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    YzButton(
        title,
        onClick = {
            download.error = null
            download.progress = 0f
            download.busy = true
            scope.launch {
                val result = SideloadApkInstaller.downloadAndInstall(context, apkUrl) { download.progress = it }
                download.busy = false
                result.onFailure { error ->
                    download.error = if (error is NeedsUnknownSourcesException) INSTALL_PERMISSION_NEEDED else DOWNLOAD_FAILED
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        look = look,
        large = true,
        busy = download.busy,
        enabled = !download.busy,
    )
}

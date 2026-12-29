package com.yahpz.responder

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yahpz.domain.FEEDBACK_ATTACH_ADD
import com.yahpz.domain.FEEDBACK_ATTACH_COUNT_ERROR
import com.yahpz.domain.FEEDBACK_ATTACH_HINT
import com.yahpz.domain.FEEDBACK_ATTACH_MAX
import com.yahpz.domain.FEEDBACK_ATTACH_TYPE_ERROR
import com.yahpz.domain.FEEDBACK_BODY_MAX
import com.yahpz.domain.FEEDBACK_KIND_BUG
import com.yahpz.domain.FEEDBACK_KIND_SUGGESTION
import com.yahpz.domain.FEEDBACK_LABEL
import com.yahpz.domain.FEEDBACK_MIC_ERROR
import com.yahpz.domain.FEEDBACK_RECORD_MAX_SECONDS
import com.yahpz.domain.FeedbackPickedMeta
import com.yahpz.domain.SUPPORT_WHATSAPP_HREF
import com.yahpz.domain.addFeedbackAttachments
import com.yahpz.domain.feedbackAttachmentError
import com.yahpz.domain.feedbackAttachmentKind
import com.yahpz.domain.feedbackSubmitError
import com.yahpz.domain.formatRecordSeconds
import com.yahpz.domain.shouldAutoStopRecording
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun openSupportWhatsapp(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_WHATSAPP_HREF)))
    } catch (_: ActivityNotFoundException) {
        // https links open in a browser when WhatsApp is missing; this only fires if nothing can view the URL.
    }
}

fun feedbackPagePathForUi(ui: AppUiState): String {
    val tabName = when (ui.tab) {
        AppTab.TODAY -> "today"
        AppTab.COCKPIT -> "cockpit"
        AppTab.INBOX -> "inbox"
        AppTab.UNIT_EVENTS -> "events"
        AppTab.SHIFTS -> "my_shifts"
        AppTab.UNIT_SHIFTS -> "shifts"
        AppTab.CONTACTS -> "contacts"
    }
    val overlay = if (ui.toolsDestination == ToolsDestination.HUB) {
        "HUB"
    } else {
        ui.toolsDestination.name
    }
    return com.yahpz.domain.feedbackPagePath(ui.fillEventId, tabName, overlay)
}

@Composable
fun FeedbackSheet(
    onDismiss: () -> Unit,
    onSubmit: suspend (
        kind: String,
        body: String,
        audioBytes: ByteArray?,
        mime: String?,
        attachments: List<FeedbackAttachmentUpload>,
    ) -> String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf<String?>(null) }
    var body by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var files by remember { mutableStateOf<List<FeedbackPickedUi>>(emptyList()) }

    fun releaseRecorder() {
        recorder?.runCatching {
            stop()
            release()
        }
        recorder = null
        recording = false
    }

    fun stopRecording() {
        val rec = recorder ?: return
        try {
            rec.stop()
        } catch (_: Exception) {
        }
        rec.release()
        recorder = null
        recording = false
        val file = audioFile
        if (file == null || !file.exists() || file.length() == 0L) {
            audioFile = null
            file?.delete()
        }
    }

    fun startRecording(): String? {
        val file = File(context.cacheDir, "yahpaz-feedback-${System.currentTimeMillis()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= 31) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(96_000)
            rec.setAudioSamplingRate(44_100)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            audioFile?.delete()
            audioFile = file
            recorder = rec
            elapsed = 0
            recording = true
            null
        } catch (_: Exception) {
            rec.release()
            file.delete()
            FEEDBACK_MIC_ERROR
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = FEEDBACK_ATTACH_MAX),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val next = files.toMutableList()
        var nextError: String? = null
        for (uri in uris) {
            if (next.size >= FEEDBACK_ATTACH_MAX) {
                nextError = FEEDBACK_ATTACH_COUNT_ERROR
                break
            }
            val picked = readFeedbackPicked(context, uri)
            val fileError = if (picked.size <= 0) {
                if (feedbackAttachmentKind(picked.mime, picked.name) == null) {
                    FEEDBACK_ATTACH_TYPE_ERROR
                } else {
                    null
                }
            } else {
                feedbackAttachmentError(FeedbackPickedMeta(picked.name, picked.mime, picked.size))
            }
            if (fileError != null) {
                nextError = fileError
                continue
            }
            next += picked
        }
        files = next
        error = nextError
    }

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            error = startRecording()
        } else {
            error = FEEDBACK_MIC_ERROR
        }
    }

    fun askToRecord() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) error = startRecording() else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseRecorder()
        }
    }

    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        val started = System.currentTimeMillis()
        while (true) {
            val seconds = ((System.currentTimeMillis() - started) / 1000).toInt()
            elapsed = seconds
            if (shouldAutoStopRecording(seconds)) {
                stopRecording()
                break
            }
            delay(250)
        }
    }

    AdaptiveBottomSheet(
        onDismissRequest = {
            if (!busy) {
                releaseRecorder()
                onDismiss()
            }
        },
    ) {
        SheetBody(FEEDBACK_LABEL, sub = "אפשר לכתוב, להקליט, לצרף קבצים, או לשלב.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KindChoice(FEEDBACK_KIND_BUG, YzIcons.Bug, kind == "bug") { kind = "bug"; error = null }
                KindChoice(FEEDBACK_KIND_SUGGESTION, YzIcons.Bulb, kind == "suggestion") { kind = "suggestion"; error = null }
            }
            FormArea(
                "הערה",
                body,
                {
                    body = it.take(FEEDBACK_BODY_MAX)
                    error = null
                },
                placeholder = "למשל: אחרי שמירה המסך נשאר ריק",
                minHeight = 120,
            )
            if (recording) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    YzButton("עצירת הקלטה", { stopRecording() }, look = ButtonLook.TONAL, icon = YzIcons.Stop)
                    Text(
                        "${formatRecordSeconds(elapsed)} / ${formatRecordSeconds(FEEDBACK_RECORD_MAX_SECONDS)}",
                        style = TypeScale.numeric,
                        color = FieldTheme.textSecondary,
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YzButton("הקלטת הודעה", ::askToRecord, Modifier.weight(1f), look = ButtonLook.TONAL, icon = YzIcons.Mic, enabled = !busy && audioFile == null)
                    YzButton(
                        FEEDBACK_ATTACH_ADD,
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        Modifier.weight(1f),
                        look = ButtonLook.TONAL,
                        icon = YzIcons.Clip,
                        enabled = !busy && files.size < FEEDBACK_ATTACH_MAX,
                    )
                }
            }
            if (audioFile != null && !recording || files.isNotEmpty()) {
                RecordGroup {
                    if (audioFile != null && !recording) {
                        AttachedRow("הקלטה מוכנה", YzIcons.Mic, "מחיקת הקלטה", enabled = !busy) {
                            audioFile?.delete()
                            audioFile = null
                            elapsed = 0
                        }
                    }
                    files.forEachIndexed { index, file ->
                        AttachedRow(file.name, YzIcons.Image, "הסרת קובץ", enabled = !busy) {
                            files = files.filterIndexed { itemIndex, _ -> itemIndex != index }
                            error = null
                        }
                    }
                }
            }
            FieldNote(note = FEEDBACK_ATTACH_HINT)
            error?.let { NoteBox(it, tone = NoteTone.BAD) }
            PrimaryButton(
                title = "שליחה",
                icon = YzIcons.Send,
                large = true,
                busy = busy,
                enabled = !busy && !recording,
                onClick = {
                    val next = feedbackSubmitError(kind, body, audioFile != null)
                    if (next != null || kind == null) {
                        error = next
                        return@PrimaryButton
                    }
                    scope.launch {
                        busy = true
                        val bytes = audioFile?.takeIf { it.exists() }?.readBytes()
                        val uploads = withContext(Dispatchers.IO) {
                            files.mapNotNull { picked ->
                                val fileBytes = readFeedbackBytes(context, picked.uri) ?: return@mapNotNull null
                                FeedbackAttachmentUpload(picked.name, picked.mime, fileBytes)
                            }
                        }
                        val check = addFeedbackAttachments(
                            emptyList(),
                            uploads.map { FeedbackPickedMeta(it.name, it.mime, it.bytes.size) },
                        )
                        if (check.error != null) {
                            busy = false
                            error = check.error
                            return@launch
                        }
                        val fail = onSubmit(
                            kind!!,
                            body,
                            bytes,
                            if (bytes != null) "audio/mp4" else null,
                            uploads,
                        )
                        busy = false
                        if (fail != null) {
                            error = fail
                        } else {
                            audioFile?.delete()
                            onDismiss()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun RowScope.KindChoice(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) =
    ChoiceTile(label, selected, onClick, Modifier.weight(1f), icon = icon)

@Composable
private fun AttachedRow(name: String, icon: ImageVector, removeLabel: String, enabled: Boolean, onRemove: () -> Unit) = RecordRow(
    title = name,
    leading = { LeadIcon(icon) },
    trailing = { YzIconButton(YzIcons.Trash, removeLabel, onRemove, tint = FieldTheme.alert, enabled = enabled) },
)

private data class FeedbackPickedUi(
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Int,
)

private fun readFeedbackPicked(context: Context, uri: Uri): FeedbackPickedUi {
    val resolver = context.contentResolver
    var name = uri.lastPathSegment ?: "קובץ"
    var size = 0
    resolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                size = cursor.getLong(sizeIdx).toInt().coerceAtLeast(0)
            }
        }
    }
    return FeedbackPickedUi(
        uri = uri,
        name = name,
        mime = resolver.getType(uri).orEmpty(),
        size = size,
    )
}

private fun readFeedbackBytes(context: Context, uri: Uri): ByteArray? =
    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }

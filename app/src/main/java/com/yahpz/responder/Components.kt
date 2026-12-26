package com.yahpz.responder

import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.yahpz.domain.ASSIGNED_VOLUNTEER_EVENT_EDIT_CLOSE
import com.yahpz.domain.ASSIGNED_VOLUNTEER_EVENT_EDIT_ERROR
import com.yahpz.domain.EVENT_DELETE_ACTION
import com.yahpz.domain.EVENT_DELETE_TITLE

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return scale == 0f
}

@Composable
fun EventDeleteControls(
    visible: Boolean,
    confirmArmed: Boolean,
    hint: String?,
    deleting: Boolean,
    onClick: () -> Unit,
) {
    if (!visible) return
    hint?.let {
        Text(it, style = TypeScale.caption, color = FieldTheme.alert)
    }
    GhostButton(
        title = if (confirmArmed) EVENT_DELETE_ACTION else EVENT_DELETE_TITLE,
        danger = true,
        enabled = !deleting,
        onClick = onClick,
    )
}

@Composable
fun AssignedVolunteerEditBlockedSheet(onDismiss: () -> Unit) {
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title = null) {
            NoteBox(ASSIGNED_VOLUNTEER_EVENT_EDIT_ERROR, tone = NoteTone.WARN)
            PrimaryButton(title = ASSIGNED_VOLUNTEER_EVENT_EDIT_CLOSE, onClick = onDismiss)
        }
    }
}

@Composable
fun CarLogo(slug: String?) {
    val context = LocalContext.current
    val bitmap = remember(slug) {
        val trimmed = slug?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            null
        } else {
            runCatching {
                context.assets.open("car-logos/$trimmed.png").use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

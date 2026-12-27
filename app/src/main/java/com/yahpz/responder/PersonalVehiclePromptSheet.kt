package com.yahpz.responder

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_BODY
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_CANCEL
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_EMPTY_ERROR
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_FIELD
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_HINT
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_SEND
import com.yahpz.domain.PERSONAL_VEHICLE_PROMPT_TITLE
import com.yahpz.domain.personalVehicleWhatsAppHref

/** Asks a volunteer with no vehicle for their plate and opens WhatsApp to support. */
@Composable
fun PersonalVehiclePromptSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var vehicleNumber by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(PERSONAL_VEHICLE_PROMPT_TITLE) {
            Text(PERSONAL_VEHICLE_PROMPT_BODY, style = TypeScale.body, color = FieldTheme.textPrimary)
            Text(PERSONAL_VEHICLE_PROMPT_HINT, style = TypeScale.body, color = FieldTheme.textSecondary)
            FormField(
                label = PERSONAL_VEHICLE_PROMPT_FIELD,
                value = vehicleNumber,
                onValueChange = {
                    vehicleNumber = it
                    error = null
                },
                error = error,
            )
            YzButton(title = PERSONAL_VEHICLE_PROMPT_SEND, modifier = Modifier.fillMaxWidth(), look = ButtonLook.WHATSAPP, icon = YzIcons.WhatsApp, onClick = {
                val href = personalVehicleWhatsAppHref(vehicleNumber)
                if (href == null) {
                    error = PERSONAL_VEHICLE_PROMPT_EMPTY_ERROR
                    return@YzButton
                }
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(href))) }
                onDismiss()
            })
            YzButton(PERSONAL_VEHICLE_PROMPT_CANCEL, onDismiss, Modifier.fillMaxWidth(), look = ButtonLook.TEXT)
        }
    }
}

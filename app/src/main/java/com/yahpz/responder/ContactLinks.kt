package com.yahpz.responder

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.yahpz.domain.telHref

private const val NO_PHONE = "אין מספר טלפון זמין לאיש הקשר הזה."
private const val NO_APP_FOR_LINK = "לא נמצאה אפליקציה שיכולה לפתוח את הקישור."

/** Opens the dialer, WhatsApp or mail. [onError] gets the reason when it cannot. */
fun openContactLink(context: Context, href: String?, onError: (String) -> Unit) {
    if (href == null) {
        onError(NO_PHONE)
        return
    }
    try {
        val action = if (href.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW
        context.startActivity(Intent(action, Uri.parse(href)))
    } catch (_: ActivityNotFoundException) {
        onError(NO_APP_FOR_LINK)
    }
}

/** Calls the person of a row. Not drawn when there is no number to call. */
@Composable
fun CallButton(name: String, phone: String?, onError: (String) -> Unit) {
    val context = LocalContext.current
    val href = telHref(phone) ?: return
    YzIconButton(YzIcons.Phone, "התקשרות אל $name", onClick = { openContactLink(context, href, onError) })
}

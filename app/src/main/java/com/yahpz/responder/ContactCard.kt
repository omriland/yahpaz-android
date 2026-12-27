package com.yahpz.responder

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.yahpz.domain.AddressKind
import com.yahpz.domain.SHEET_MAX_WIDTH_DP
import com.yahpz.domain.StampTone
import com.yahpz.domain.formatPhone
import com.yahpz.domain.telHref
import com.yahpz.domain.whatsAppHref
import kotlinx.coroutines.CancellationException

private const val NO_APP_TO_SAVE = "לא נמצאה אפליקציית אנשי קשר בטלפון."

data class ContactAddress(val kindLabel: String, val text: String)

internal val UnitContact.shownName: String get() = fullName.ifBlank { "מתנדב" }

/** One person's addresses. The server lists only active people who have a vehicle, so others come back empty. */
internal suspend fun loadContactAddresses(userId: String): List<ContactAddress> = try {
    YahpazAPI.fetchUnitMapPins().filter { it.userId == userId }.map { pin ->
        val kind = when (pin.kind) {
            AddressKind.HOME -> "כתובת, בית"
            AddressKind.WORK -> "כתובת, עבודה"
            AddressKind.OTHER -> "כתובת, ${pin.label.ifBlank { "אחר" }}"
        }
        ContactAddress(kind, pin.formattedAddress)
    }.filter { it.text.isNotBlank() }
} catch (error: CancellationException) {
    throw error
} catch (_: Exception) {
    emptyList()
}

/** A person's card: call, message or save them, and copy each detail. */
@Composable
internal fun ContactCard(
    contact: UnitContact,
    isViewer: Boolean,
    showToast: (String, StampTone) -> Unit,
    onDismiss: () -> Unit,
    loadAddresses: suspend (userId: String) -> List<ContactAddress> = ::loadContactAddresses,
) {
    AdaptiveBottomSheet(onDismissRequest = onDismiss) {
        SheetBody(title = contact.shownName, sub = contact.callsignLine) {
            ContactDetails(contact, isViewer, showToast, loadAddresses)
        }
    }
}

private val UnitContact.callsignLine: String? get() = callsign.takeIf { it.isNotBlank() }?.let { "או״ק $it" }

/** The same card beside the list of a wide screen. */
@Composable
internal fun ContactPane(
    contact: UnitContact,
    isViewer: Boolean,
    showToast: (String, StampTone) -> Unit,
    onClose: () -> Unit,
    loadAddresses: suspend (userId: String) -> List<ContactAddress> = ::loadContactAddresses,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenBar(contact.shownName, sub = contact.callsignLine, onBack = onClose, backLabel = "סגירה", backIcon = YzIcons.Close)
        Column(
            Modifier.widthIn(max = SHEET_MAX_WIDTH_DP.dp).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { ContactDetails(contact, isViewer, showToast, loadAddresses) }
    }
}

/** The buttons, and each detail with a way to copy it. */
@Composable
private fun ContactDetails(
    contact: UnitContact,
    isViewer: Boolean,
    showToast: (String, StampTone) -> Unit,
    loadAddresses: suspend (userId: String) -> List<ContactAddress>,
) {
    val context = LocalContext.current
    val loaded by produceState<Pair<String, List<ContactAddress>>?>(null, contact.id) {
        value = contact.id to loadAddresses(contact.id)
    }
    // Another person's addresses must not show here while this one's are loading.
    val addresses = loaded?.takeIf { it.first == contact.id }?.second.orEmpty()
    val onError: (String) -> Unit = { showToast(it, StampTone.PENDING) }
    if (!isViewer) ContactButtons(contact, onSave = { saveToPhone(context, contact, onError) }, onError)
    Column {
        val phone = contact.phone?.let(::formatPhone)?.takeIf { it.isNotBlank() }
        ContactLine(YzIcons.Phone, phone ?: "אין מספר טלפון", "נייד", copies = phone, showToast)
        val email = contact.email.takeIf { it.isNotBlank() }
        ContactLine(YzIcons.Mail, email ?: "אין דוא״ל", "דוא״ל", copies = email, showToast)
        addresses.forEach { ContactLine(YzIcons.Pin, it.text, it.kindLabel, copies = it.text, showToast) }
    }
}

@Composable
private fun ContactButtons(contact: UnitContact, onSave: () -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val tel = telHref(contact.phone)
    val whatsApp = whatsAppHref(contact.phone)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val share = Modifier.weight(1f)
        YzButton("חיוג", { openContactLink(context, tel, onError) }, share, look = ButtonLook.TONAL, small = true, enabled = tel != null)
        YzButton(
            "וואטסאפ",
            { openContactLink(context, whatsApp, onError) },
            // Wider than the others: it is the longest word and the only one with an icon.
            Modifier.weight(1.4f),
            look = ButtonLook.WHATSAPP,
            icon = YzIcons.WhatsApp,
            small = true,
            enabled = whatsApp != null,
        )
        YzButton("שמירה", onSave, share, look = ButtonLook.TONAL, small = true)
    }
}

@Composable
private fun ContactLine(icon: ImageVector, text: String, label: String, copies: String?, showToast: (String, StampTone) -> Unit) {
    val clipboard = LocalClipboardManager.current
    RecordRow(
        title = text,
        meta = label,
        titleColor = if (copies == null) FieldTheme.textMuted else FieldTheme.textPrimary,
        leading = { LeadIcon(icon) },
        trailing = if (copies == null) null else ({
            YzIconButton(YzIcons.Copy, "העתקת $label", onClick = {
                clipboard.setText(AnnotatedString(copies))
                showToast("$label: הועתק", StampTone.DONE)
            })
        }),
    )
}

/** Opens the phone's own new-contact screen, filled in. The person saves it there. */
private fun saveToPhone(context: Context, contact: UnitContact, onError: (String) -> Unit) {
    val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
        putExtra(ContactsContract.Intents.Insert.NAME, contact.shownName)
        contact.phone?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
        if (contact.email.isNotBlank()) putExtra(ContactsContract.Intents.Insert.EMAIL, contact.email)
    }
    runCatching { context.startActivity(intent) }.onFailure { onError(NO_APP_TO_SAVE) }
}

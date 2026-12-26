package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yahpz.domain.PASSWORD_RULES_TITLE
import com.yahpz.domain.passwordRuleChecklist
import kotlinx.coroutines.launch

/** The first sign-in with a password someone else set: nothing opens until the person chooses their own. */
@Composable
fun NewPasswordScreen(app: AppModel) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun save() {
        if (password != confirm) {
            error = "הסיסמאות אינן זהות."
            return
        }
        scope.launch {
            busy = true
            error = app.completePasswordChange(password)
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().background(FieldTheme.page).imePadding()) {
        MainHead("סיסמה חדשה", sub = "יש לבחור סיסמה חדשה")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FormField("סיסמה חדשה", password, { password = it }, password = true, keyboardType = KeyboardType.Password, ltr = true)
            PasswordRulesChecklist(password)
            FormField("אימות סיסמה", confirm, { confirm = it }, password = true, keyboardType = KeyboardType.Password, ltr = true)
            error?.let { NoteBox(it, tone = NoteTone.BAD) }
            YzButton("יציאה מהחשבון", app::signOut, look = ButtonLook.TEXT)
        }
        ActionDock { PrimaryButton("שמירת סיסמה", ::save, busy = busy, enabled = !busy, large = true) }
    }
}

/** The password rules up front, ticking off as the member types. */
@Composable
private fun PasswordRulesChecklist(password: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(PASSWORD_RULES_TITLE, style = TypeScale.metaStrong, color = FieldTheme.textPrimary)
        passwordRuleChecklist(password).forEach { rule ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (rule.met) YzIcons.Check else YzIcons.Minus,
                    contentDescription = if (rule.met) "בוצע" else "חסר",
                    tint = if (rule.met) FieldTheme.done else FieldTheme.textMuted,
                    modifier = Modifier.size(18.dp),
                )
                Text(rule.label, style = TypeScale.meta, color = if (rule.met) FieldTheme.doneOnTint else FieldTheme.textSecondary)
            }
        }
    }
}

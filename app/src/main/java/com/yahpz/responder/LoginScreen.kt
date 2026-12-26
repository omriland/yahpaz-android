package com.yahpz.responder

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

enum class LoginMode { SIGNIN, RESET, RESET_SENT }

private const val RESET_SENT_TEXT = "אם קיים חשבון לכתובת זו, נשלח קישור לאיפוס הסיסמה."
private const val RESET_HINT = "אחרי הזנת הדוא״ל שרשום במערכת יישלח אליו קישור לאיפוס הסיסמה."

/** The name of the app on a road in navy, and the way in on a sheet over it. */
@Composable
fun LoginScreen(
    busy: Boolean,
    error: String?,
    email: String,
    password: String,
    mode: LoginMode,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onSupport: () -> Unit = {},
) {
    Box(Modifier.fillMaxSize().background(FieldTheme.navy)) {
        RoadArt(Modifier.fillMaxWidth().height(320.dp))
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val screenHeight = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(IntrinsicSize.Max).heightIn(min = screenHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .widthIn(max = FORM_WIDTH)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 24.dp, end = 24.dp, top = (screenHeight * 0.17f).coerceAtMost(150.dp), bottom = 28.dp),
                ) {
                    Text(APP_NAME, style = TypeScale.brand, color = FieldTheme.onNavy)
                    Text("היחידה הארצית לפינוי צירים", style = TypeScale.body, color = FieldTheme.onNavyMuted)
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(FieldTheme.page, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        Modifier.widthIn(max = FORM_WIDTH).fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            if (mode == LoginMode.SIGNIN) "כניסה למערכת" else "איפוס סיסמה",
                            style = TypeScale.title,
                            color = FieldTheme.textPrimary,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (mode == LoginMode.RESET_SENT) {
                            NoteBox(RESET_SENT_TEXT, tone = NoteTone.DONE, icon = YzIcons.Mail)
                            GhostButton(title = "חזרה לכניסה", onClick = onToggleMode)
                        } else {
                            LoginFields(mode, email, password, onEmail, onPassword, onSubmit)
                            if (error != null) NoteBox(error, tone = NoteTone.BAD)
                            PrimaryButton(
                                title = if (mode == LoginMode.SIGNIN) "כניסה" else "שליחת קישור",
                                onClick = onSubmit,
                                busy = busy,
                                enabled = email.isNotBlank() && !busy,
                                large = true,
                            )
                        }
                        LoginLinks(mode, onToggleMode, onSupport)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Text(
                            "מדיניות פרטיות",
                            style = TypeScale.metaStrong,
                            color = FieldTheme.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = onOpenPrivacy)
                                .padding(horizontal = 6.dp, vertical = 14.dp),
                        )
                        Text("· גרסה ${BuildConfig.VERSION_NAME}", style = TypeScale.meta, color = FieldTheme.textMuted)
                    }
                }
            }
        }
    }
}

private val FORM_WIDTH = 480.dp

@Composable
private fun LoginFields(
    mode: LoginMode,
    email: String,
    password: String,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val signingIn = mode == LoginMode.SIGNIN
    if (!signingIn) Text(RESET_HINT, style = TypeScale.body, color = FieldTheme.textSecondary)
    FormField(
        label = "דוא״ל",
        value = email,
        onValueChange = onEmail,
        keyboardType = KeyboardType.Email,
        ltr = true,
        imeAction = if (signingIn) ImeAction.Next else ImeAction.Go,
        onSubmit = if (signingIn) null else onSubmit,
    )
    if (signingIn) {
        FormField(
            label = "סיסמה",
            value = password,
            onValueChange = onPassword,
            password = true,
            keyboardType = KeyboardType.Password,
            ltr = true,
            imeAction = ImeAction.Go,
            onSubmit = onSubmit,
        )
    }
}

@Composable
private fun LoginLinks(mode: LoginMode, onToggleMode: () -> Unit, onSupport: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        if (mode != LoginMode.RESET_SENT) {
            YzButton(if (mode == LoginMode.SIGNIN) "שכחתי סיסמה" else "חזרה לכניסה", onToggleMode, look = ButtonLook.TEXT)
        }
        YzButton("פנייה לתמיכה", onSupport, look = ButtonLook.TEXT)
    }
}

/** A road that climbs from the corner: the unit clears roads. */
@Composable
private fun RoadArt(modifier: Modifier) {
    Canvas(modifier.clearAndSetSemantics {}) {
        // Drawn on a 412 by 300 board, and anchored to the left like the design.
        val unit = 300.dp.toPx() / 300f
        fun x(value: Float) = value * unit
        val road = Path().apply {
            moveTo(x(-20f), x(300f))
            cubicTo(x(80f), x(220f), x(150f), x(150f), x(190f), x(-10f))
        }
        drawPath(road, Color.White.copy(alpha = 0.10f), style = Stroke(width = x(64f)))
        drawPath(
            road,
            Color.White.copy(alpha = 0.55f),
            style = Stroke(width = x(3f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(x(18f), x(16f)))),
        )
    }
}

package com.yahpz.responder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

enum class ButtonLook { FILLED, TONAL, DUE, OUTLINE, TEXT, DANGER, DANGER_TEXT, DANGER_OUTLINE, ON_NAVY, ON_NAVY_OUTLINE, WHATSAPP }

private data class ButtonPaint(val fill: Color, val ink: Color, val edge: Color? = null)

/** WhatsApp's green, darkened until white text on it is easy to read. */
private val whatsAppGreen = Color(0xFF107C4F)

private val ButtonLook.paint: ButtonPaint
    get() = when (this) {
        ButtonLook.FILLED -> ButtonPaint(FieldTheme.go, FieldTheme.onGo)
        ButtonLook.TONAL -> ButtonPaint(FieldTheme.accentSubtle, FieldTheme.accentOnSubtle)
        ButtonLook.DUE -> ButtonPaint(FieldTheme.partialTint, FieldTheme.partialOnTint)
        ButtonLook.OUTLINE -> ButtonPaint(Color.Transparent, FieldTheme.accent, FieldTheme.strong)
        ButtonLook.TEXT -> ButtonPaint(Color.Transparent, FieldTheme.accent)
        ButtonLook.DANGER -> ButtonPaint(FieldTheme.alert, FieldTheme.textOnAlert)
        ButtonLook.DANGER_TEXT -> ButtonPaint(Color.Transparent, FieldTheme.alert)
        ButtonLook.DANGER_OUTLINE -> ButtonPaint(Color.Transparent, FieldTheme.alert, FieldTheme.alert)
        ButtonLook.ON_NAVY -> ButtonPaint(FieldTheme.go, FieldTheme.onGo)
        ButtonLook.ON_NAVY_OUTLINE -> ButtonPaint(Color.Transparent, FieldTheme.onNavy, Color.White.copy(alpha = 0.5f))
        ButtonLook.WHATSAPP -> ButtonPaint(whatsAppGreen, Color.White)
    }

private val buttonShape = RoundedCornerShape(28.dp)

/** The app's button. As wide as its text; [PrimaryButton] and [GhostButton] fill the line. */
@Composable
fun YzButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    look: ButtonLook = ButtonLook.FILLED,
    icon: ImageVector? = null,
    large: Boolean = false,
    busy: Boolean = false,
    enabled: Boolean = true,
    /** For a button inside a card, beside its text. */
    small: Boolean = false,
) {
    val paint = look.paint
    val bare = look == ButtonLook.TEXT || look == ButtonLook.DANGER_TEXT
    val hollow = paint.fill == Color.Transparent
    Button(
        onClick = { if (!busy) onClick() },
        enabled = enabled,
        shape = buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = paint.fill,
            contentColor = paint.ink,
            disabledContainerColor = if (hollow) Color.Transparent else FieldTheme.sunken,
            disabledContentColor = FieldTheme.textMuted,
        ),
        border = paint.edge?.let { BorderStroke(1.5.dp, if (enabled) it else FieldTheme.hairline) },
        elevation = null,
        contentPadding = PaddingValues(horizontal = if (bare) 12.dp else if (small) { if (icon == null) 16.dp else 12.dp } else 24.dp, vertical = 10.dp),
        modifier = modifier.heightIn(min = if (bare || small) 48.dp else 56.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = paint.ink, strokeWidth = 2.5.dp)
            } else if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(
                title,
                style = when {
                    large -> TypeScale.button.copy(fontSize = TypeScale.section.fontSize)
                    small -> TypeScale.metaStrong
                    else -> TypeScale.button
                },
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun PrimaryButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    enabled: Boolean = true,
    /** On the navy screens: sign-in and update. */
    command: Boolean = false,
    icon: ImageVector? = null,
    large: Boolean = false,
) = YzButton(
    title = title,
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    look = if (command) ButtonLook.ON_NAVY else ButtonLook.FILLED,
    icon = icon,
    large = large,
    busy = busy,
    enabled = enabled,
)

@Composable
fun GhostButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    icon: ImageVector? = null,
) = YzButton(
    title = title,
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    look = if (danger) ButtonLook.DANGER_OUTLINE else ButtonLook.OUTLINE,
    icon = icon,
    enabled = enabled,
)

/** The one create action of a list. */
@Composable
fun PrimaryCreateFab(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        containerColor = FieldTheme.accent,
        contentColor = FieldTheme.textOnAccent,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(YzIcons.Plus, contentDescription = null)
            Text(label, style = TypeScale.button)
        }
    }
}

/** A 48dp icon with a spoken name. */
@Composable
fun YzIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = FieldTheme.textPrimary,
    enabled: Boolean = true,
    size: Int = 24,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp)) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) tint else tint.copy(alpha = 0.45f),
            modifier = Modifier.size(size.dp),
        )
    }
}


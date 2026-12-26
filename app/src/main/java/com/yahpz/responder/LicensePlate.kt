package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yahpz.domain.PlateType
import com.yahpz.domain.plateLabel
import com.yahpz.domain.platePresentation

/** Plate yellow, and the blue band at its start. */
private val PlateFieldYellow = Color(0xFFF6C915)
private val PlateBandBlue = Color(0xFF1D4E89)

/** A plate looks the same by day and by night, so its ink does not follow the palette. */
private val PlateInk = Color(0xFF0F1B2D)

private val PlateShape = RoundedCornerShape(6.dp)

private data class PlatePaint(val field: Color, val ink: Color)

/** The real plate colours: black for army and engineering vehicles, red for police, blue for military police. */
private val PlateType.paint: PlatePaint
    get() = when (this) {
        PlateType.YELLOW -> PlatePaint(PlateFieldYellow, PlateInk)
        PlateType.MILITARY, PlateType.ENGINEERING -> PlatePaint(Color.Black, Color.White)
        PlateType.POLICE -> PlatePaint(Color(0xFFEB2127), Color.White)
        PlateType.MILITARY_POLICE -> PlatePaint(Color(0xFF005CA1), Color.White)
        PlateType.EMBASSY -> PlatePaint(Color.White, PlateInk)
    }

/** Read-only plate mark in the colours of its type. Only a yellow plate has the blue band. */
@Composable
fun LicensePlate(plate: String, modifier: Modifier = Modifier, type: PlateType = PlateType.DEFAULT) {
    val (letters, serial) = platePresentation(type, plate)
    if (serial.isEmpty()) return
    val spokenLabel = if (type == PlateType.YELLOW) serial else "${type.label} ${plateLabel(type, plate)}"

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .height(32.dp)
                .clip(PlateShape)
                .background(type.paint.field)
                .border(1.5.dp, PlateInk, PlateShape)
                .clearAndSetSemantics { contentDescription = spokenLabel },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (type == PlateType.YELLOW) Box(Modifier.width(14.dp).fillMaxHeight().background(PlateBandBlue))
            Text(
                text = if (letters.isEmpty()) serial else "$serial-",
                style = TypeScale.numeric.copy(fontSize = 16.sp, color = type.paint.ink, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(start = 8.dp, end = if (letters.isEmpty()) 8.dp else 0.dp),
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    style = TypeScale.bodyStrong.copy(fontSize = 16.sp, color = type.paint.ink),
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }
    }
}

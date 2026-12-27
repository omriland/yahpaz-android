package com.yahpz.responder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The colours of road number signs: sign 611 in the Ministry of Transport's sign table (January 2018, page 45, and
 * September 2020, page 47), which shows 1 in blue, 75 in red, 553 in green and 7155 in black.
 * https://www.gov.il/BlobFolder/dynamiccollectorresultitem/answer-freedom-information-3980/he/לוח%20תמרורים%20ינואר%202018.pdf
 *
 * The table goes by the kind of road and not by its digits, so a few freeways with two or three digits
 * (20 and 431, for example) are blue on the road and red or green here.
 */
internal enum class RoadSignColor(val color: Color) {
    BLUE(Color(0xFF0038C7)),
    RED(Color(0xFFD3121B)),
    GREEN(Color(0xFF007A33)),
    BLACK(Color(0xFF1B1B1B)),
}

internal fun roadSignColor(number: String): RoadSignColor = when (number.length) {
    1 -> RoadSignColor.BLUE
    2 -> RoadSignColor.RED
    3 -> RoadSignColor.GREEN
    else -> RoadSignColor.BLACK
}

/** The road's number as its sign on the road, the opening mark of every event row. Hollow while the road is missing. */
@Composable
fun RoadSign(roadName: String?, modifier: Modifier = Modifier, onSign: Boolean = false, large: Boolean = onSign) {
    val mark = roadSignMark(roadName)
    val spoken = if (roadName.isNullOrBlank()) "כביש חסר" else roadName
    val shape = RoundedCornerShape(if (large) 12.dp else 9.dp)
    val missingInk = if (onSign) FieldTheme.onNavy else FieldTheme.partial
    Box(
        modifier = modifier
            .size(width = if (large) 74.dp else 56.dp, height = if (large) 54.dp else 41.dp)
            .then(
                when (mark) {
                    RoadSignMark.Missing -> Modifier.border(2.dp, missingInk, shape)
                    RoadSignMark.Named -> Modifier.background(if (onSign) FieldTheme.navyRaised else FieldTheme.accentSubtle, shape)
                    is RoadSignMark.Number -> Modifier
                        .background(Color.White, shape)
                        .padding(1.5.dp)
                        .background(roadSignColor(mark.text).color, RoundedCornerShape(if (large) 10.5.dp else 7.5.dp))
                        .drawBehind { drawPath(numberPlate(size), Color.White) }
                },
            )
            .clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        when (mark) {
            RoadSignMark.Missing -> Text("?", style = TypeScale.section, color = missingInk)
            RoadSignMark.Named -> Icon(YzIcons.Route, null, tint = if (onSign) FieldTheme.onNavy else FieldTheme.accentOnSubtle)
            is RoadSignMark.Number -> SignNumber(mark.text, large)
        }
    }
}

/** Plain digits, as the app's own have a slashed zero that no road sign has. They keep the sign's size when the phone's text is enlarged, as they would not fit in it otherwise. */
@Composable
private fun SignNumber(number: String, large: Boolean) {
    val height = when (number.length) {
        1, 2 -> 22.dp
        3 -> 19.dp
        4 -> 15.dp
        else -> 12.dp
    } * (if (large) 1.32f else 1f)
    val fontSize = with(LocalDensity.current) { height.toSp() }
    Text(
        number,
        style = TypeScale.section.copy(fontFamily = FontFamily.SansSerif, fontSize = fontSize, lineHeight = fontSize, fontWeight = FontWeight.Bold),
        color = roadSignColor(number).color,
        maxLines = 1,
        softWrap = false,
    )
}

/** The white plate inside the frame. Its sides come to a shallow point in the middle. */
private fun numberPlate(frame: Size): Path {
    val edge = frame.height * 0.1f
    val inset = frame.width * 0.13f
    val dip = frame.height * 0.05f
    return Path().apply {
        moveTo(edge, frame.height / 2)
        lineTo(inset, edge + dip)
        lineTo(frame.width / 2, edge)
        lineTo(frame.width - inset, edge + dip)
        lineTo(frame.width - edge, frame.height / 2)
        lineTo(frame.width - inset, frame.height - edge - dip)
        lineTo(frame.width / 2, frame.height - edge)
        lineTo(inset, frame.height - edge - dip)
        close()
    }
}

internal sealed interface RoadSignMark {
    data object Missing : RoadSignMark

    /** A road known by a name and not by a number. */
    data object Named : RoadSignMark
    data class Number(val text: String) : RoadSignMark
}

private val roadNumber = Regex("""^(?:כביש\s*)?(\d{1,5})$""")

internal fun roadSignMark(roadName: String?): RoadSignMark {
    val name = roadName?.trim().orEmpty()
    if (name.isEmpty()) return RoadSignMark.Missing
    val number = roadNumber.find(name)?.groupValues?.get(1) ?: return RoadSignMark.Named
    return RoadSignMark.Number(number)
}

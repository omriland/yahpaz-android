package com.yahpz.responder

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yahpz.domain.EventFreezeFlags
import com.yahpz.domain.StampDescriptor
import com.yahpz.domain.StampTone
import com.yahpz.domain.searchHighlightRanges

/** A heading over a group: its name, how many, and one action at the end of the line. */
@Composable
fun SectionHead(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    actionTitle: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = TypeScale.section,
                color = FieldTheme.textPrimary,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            )
            if (count != null) Text(count.toString(), style = TypeScale.meta, color = FieldTheme.textMuted)
        }
        if (actionTitle != null && onAction != null) {
            Text(
                actionTitle,
                style = TypeScale.metaStrong,
                color = FieldTheme.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(vertical = 2.dp),
            )
        }
    }
}

/** Rows on a ruled sheet: a heavy line on top, thin lines between, one line below. */
@Composable
fun RecordGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val seams = remember { mutableListOf<Int>() }
    val top = FieldTheme.textPrimary
    val between = FieldTheme.hairline
    val bottom = FieldTheme.strong
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth().drawWithContent {
            drawContent()
            drawLine(top, Offset(0f, 1.dp.toPx()), Offset(size.width, 1.dp.toPx()), 2.dp.toPx())
            seams.forEach { drawLine(between, Offset(0f, it.toFloat()), Offset(size.width, it.toFloat()), 1.dp.toPx()) }
            val end = size.height - 0.5.dp.toPx()
            drawLine(bottom, Offset(0f, end), Offset(size.width, end), 1.dp.toPx())
        },
    ) { measurables, constraints ->
        val rows = measurables.map { it.measure(constraints.copy(minHeight = 0)) }.filter { it.height > 0 }
        val topRule = 2.dp.roundToPx()
        val rule = 1.dp.roundToPx()
        seams.clear()
        var y = topRule
        val tops = rows.mapIndexed { index, row ->
            if (index > 0) seams += y
            y.also { y += row.height + rule }
        }
        layout(constraints.maxWidth, y) { rows.forEachIndexed { index, row -> row.placeRelative(0, tops[index]) } }
    }
}

/** The lines of [RecordGroup] for a row of a long, lazily drawn list. */
fun Modifier.recordRules(first: Boolean, last: Boolean): Modifier {
    val top = FieldTheme.textPrimary
    val between = FieldTheme.hairline
    val bottom = FieldTheme.strong
    return this
        .drawBehind {
            if (first) drawLine(top, Offset(0f, 1.dp.toPx()), Offset(size.width, 1.dp.toPx()), 2.dp.toPx())
            val end = size.height - 0.5.dp.toPx()
            drawLine(if (last) bottom else between, Offset(0f, end), Offset(size.width, end), 1.dp.toPx())
        }
        .padding(top = if (first) 2.dp else 0.dp, bottom = 1.dp)
}

/** One line of a list: a mark, what it is, and where it stands. */
@Composable
fun RecordRow(
    title: String,
    modifier: Modifier = Modifier,
    meta: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    selected: Boolean = false,
    topAligned: Boolean = false,
    titleColor: Color = FieldTheme.textPrimary,
    /** A search in progress: what matches it is marked in the title and the line under it. */
    highlight: String = "",
    leading: (@Composable () -> Unit)? = null,
    titleEnd: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.clip(RoundedCornerShape(12.dp)).background(FieldTheme.accentSubtle) else Modifier,
            )
            .then(
                if (onClick != null) Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                else Modifier,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = if (selected) 8.dp else 4.dp, vertical = 12.dp),
        verticalAlignment = if (topAligned) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    highlighted(title, highlight),
                    style = TypeScale.rowTitle,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                titleEnd?.invoke()
            }
            if (!meta.isNullOrBlank()) {
                Text(
                    highlighted(meta, highlight),
                    style = TypeScale.meta,
                    color = FieldTheme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            below?.invoke(this)
        }
        trailing?.invoke()
    }
}

/** [text] with every part that matches [query] marked. */
@Composable
fun highlighted(text: String, query: String): AnnotatedString {
    val mark = SpanStyle(
        color = FieldTheme.accentOnSubtle,
        background = FieldTheme.accentSubtle,
        fontWeight = FontWeight.Bold,
    )
    return remember(text, query, mark) {
        buildAnnotatedString {
            append(text)
            searchHighlightRanges(text, query).forEach { addStyle(mark, it.start, it.endExclusive) }
        }
    }
}

/** The road's number on a road sign, the opening mark of every event row. Dashed while the road is missing. */
@Composable
fun RoadSign(roadName: String?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val mark = roadSignMark(roadName)
    val spoken = if (roadName.isNullOrBlank()) "כביש חסר" else roadName
    Box(
        modifier = modifier
            .size(48.dp)
            .then(
                if (mark == RoadSignMark.Missing) {
                    Modifier.dashedOutline(FieldTheme.strong, 10.dp, 2.dp)
                } else {
                    Modifier.background(FieldTheme.raised, shape).border(2.dp, FieldTheme.textPrimary, shape)
                },
            )
            .clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        when (mark) {
            RoadSignMark.Missing -> Text("?", style = TypeScale.rowTitle, color = FieldTheme.textMuted)
            RoadSignMark.Named -> Icon(YzIcons.Route, null, tint = FieldTheme.textPrimary)
            is RoadSignMark.Number -> Text(
                mark.text,
                style = if (mark.text.length > 3) TypeScale.metaStrong else TypeScale.section,
                color = FieldTheme.textPrimary,
                maxLines = 1,
            )
        }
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

/** "כביש 1", or the name of a road that has one. */
internal fun roadLabel(roadName: String): String = if (roadName.isNotEmpty() && roadName.all(Char::isDigit)) "כביש $roadName" else roadName

/** The date or hour a shift row opens with. */
@Composable
fun DateColumn(main: String, below: String, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(main, style = TypeScale.button, color = FieldTheme.textPrimary, maxLines = 1)
        Text(below, style = TypeScale.micro, color = FieldTheme.textMuted, maxLines = 1)
    }
}

/** A person's initials. */
@Composable
fun Avatar(name: String, modifier: Modifier = Modifier, large: Boolean = false, navy: Boolean = false) {
    Box(
        modifier = modifier
            .size(if (large) 64.dp else 40.dp)
            .background(if (navy) FieldTheme.navy else FieldTheme.accentSubtle, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initialsOf(name),
            style = if (large) TypeScale.title else TypeScale.metaStrong,
            color = if (navy) FieldTheme.onNavy else FieldTheme.accentOnSubtle,
            maxLines = 1,
        )
    }
}

internal fun initialsOf(name: String): String {
    val words = name.substringBefore('(').trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
    return when (words.size) {
        0 -> "?"
        1 -> words[0].take(2)
        else -> "${words.first().first()}${words.last().first()}"
    }
}

enum class IconTone { QUIET, ACCENT, ALERT }

/** The square icon that opens a row which is not an event or a person. */
@Composable
fun LeadIcon(icon: ImageVector, modifier: Modifier = Modifier, tone: IconTone = IconTone.QUIET) {
    val (fill, ink) = when (tone) {
        IconTone.QUIET -> FieldTheme.sunken to FieldTheme.textSecondary
        IconTone.ACCENT -> FieldTheme.accentSubtle to FieldTheme.accentOnSubtle
        IconTone.ALERT -> FieldTheme.alertTint to FieldTheme.alertOnTint
    }
    Box(modifier.size(40.dp).background(fill, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = ink)
    }
}

@Composable
fun StampChip(stamp: StampDescriptor, modifier: Modifier = Modifier) {
    val caption = stamp.caption
    if (caption.isNullOrBlank()) {
        Stamp(stamp.label, stamp.tone.ink, modifier)
        return
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Stamp(stamp.label, stamp.tone.ink)
        Text(caption, style = TypeScale.micro, color = FieldTheme.textSecondary, maxLines = 1)
    }
}

/** A record's status, pressed on like a rubber stamp. */
@Composable
fun Stamp(label: String, ink: Color, modifier: Modifier = Modifier, live: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    Text(
        text = label,
        style = TypeScale.stamp,
        color = if (live) FieldTheme.onNavy else ink,
        maxLines = 1,
        modifier = modifier
            .background(if (live) FieldTheme.navy else FieldTheme.raised, shape)
            .border(1.5.dp, if (live) FieldTheme.navy else ink, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** The tilted stamp in the corner of an open record. [hero] is the one that closes a report. */
@Composable
fun BigStamp(label: String, ink: Color, modifier: Modifier = Modifier, live: Boolean = false, hero: Boolean = false) {
    val shape = RoundedCornerShape(if (hero) 12.dp else 8.dp)
    Text(
        text = label,
        style = if (hero) TypeScale.display else TypeScale.section,
        color = if (live) FieldTheme.onNavy else ink,
        maxLines = 1,
        modifier = modifier
            .padding(vertical = if (hero) 16.dp else 8.dp)
            .rotate(if (live) 0f else 8f * STAMP_TILT)
            .background(
                when {
                    live -> FieldTheme.navy
                    hero -> Color.Transparent
                    else -> FieldTheme.raised
                },
                shape,
            )
            .border(if (hero) 4.dp else 2.5.dp, if (live) FieldTheme.navy else ink, shape)
            .padding(horizontal = if (hero) 22.dp else 14.dp, vertical = if (hero) 14.dp else 8.dp),
    )
}

private const val STAMP_TILT = -1f

@Composable
fun StampWithNote(stamp: StampDescriptor, note: String? = null, modifier: Modifier = Modifier) {
    if (note.isNullOrBlank()) {
        StampChip(stamp, modifier)
        return
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        // A note replaces the stamp's own caption.
        Stamp(stamp.label, stamp.tone.ink)
        Text(
            text = note,
            style = TypeScale.micro,
            color = FieldTheme.alert,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(top = 2.dp).widthIn(max = 176.dp),
        )
    }
}

const val FROZEN_STAMP_LABEL = "מוקפא"

/** An event frozen until a manager looks at its kilometres. */
@Composable
fun FrozenEventMark(flags: EventFreezeFlags, modifier: Modifier = Modifier) {
    val tip = flags.tooltipHe ?: return
    Icon(
        imageVector = YzIcons.Frozen,
        contentDescription = tip,
        tint = FieldTheme.accent,
        modifier = modifier.size(20.dp),
    )
}

enum class NoteTone { PLAIN, WARN, BAD, DONE, INFO }

private val NoteTone.colors: Pair<Color, Color>
    get() = when (this) {
        NoteTone.PLAIN -> FieldTheme.sunken to FieldTheme.textSecondary
        NoteTone.WARN -> FieldTheme.partialTint to FieldTheme.partialOnTint
        NoteTone.BAD -> FieldTheme.alertTint to FieldTheme.alertOnTint
        NoteTone.DONE -> FieldTheme.doneTint to FieldTheme.doneOnTint
        NoteTone.INFO -> FieldTheme.accentSubtle to FieldTheme.accentOnSubtle
    }

internal val NoteTone.icon: ImageVector
    get() = when (this) {
        NoteTone.PLAIN, NoteTone.INFO -> YzIcons.Info
        NoteTone.WARN, NoteTone.BAD -> YzIcons.Alert
        NoteTone.DONE -> YzIcons.Check
    }

/** A line or two the person should read, on its own tinted ground. */
@Composable
fun NoteBox(
    text: String,
    modifier: Modifier = Modifier,
    tone: NoteTone = NoteTone.PLAIN,
    icon: ImageVector = tone.icon,
    actionTitle: String? = null,
    onAction: (() -> Unit)? = null,
) = NoteBox(AnnotatedString(text), modifier, tone, icon, actionTitle, onAction)

@Composable
fun NoteBox(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    tone: NoteTone = NoteTone.PLAIN,
    icon: ImageVector = tone.icon,
    actionTitle: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val (fill, ink) = tone.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(fill, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = if (onAction != null) 6.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.padding(top = 12.dp).size(20.dp))
        Text(text, style = TypeScale.meta, color = ink, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        if (actionTitle != null && onAction != null) {
            Text(
                actionTitle,
                style = TypeScale.metaStrong,
                color = ink,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onAction)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
            )
        }
    }
}

/** A small note inside a row. */
@Composable
fun InlineNote(text: String, modifier: Modifier = Modifier, tone: NoteTone = NoteTone.WARN, icon: ImageVector = tone.icon) {
    val (fill, ink) = tone.colors
    Row(
        modifier = modifier
            .padding(top = 4.dp)
            .background(fill, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(text, style = TypeScale.meta, color = ink)
    }
}

/** A read-only fact: its name, dots across the page, and the value. */
@Composable
fun LedgerRow(label: String, value: String, missing: Boolean = false) {
    LedgerLine(label, missing) {
        Text(
            text = value.ifEmpty { "—" },
            style = TypeScale.bodyStrong,
            color = if (missing) FieldTheme.partial else FieldTheme.textPrimary,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
fun LedgerLine(label: String, missing: Boolean = false, value: @Composable () -> Unit) {
    val dots = FieldTheme.strong
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            label,
            style = TypeScale.meta,
            color = FieldTheme.textSecondary,
            modifier = Modifier.widthIn(max = LEDGER_LABEL_MAX).padding(bottom = 1.dp),
        )
        if (missing) NeededTag(Modifier.padding(bottom = 2.dp))
        Box(
            Modifier
                .weight(1f)
                .height(8.dp)
                .drawBehind {
                    val dot = 1.5.dp.toPx()
                    drawLine(
                        dots,
                        Offset(0f, dot),
                        Offset(size.width, dot),
                        strokeWidth = dot,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, dot * 2.4f)),
                    )
                },
        )
        Box(contentAlignment = Alignment.CenterEnd) { value() }
    }
}

/** Leaves the value its room when the fact has a long name. */
private val LEDGER_LABEL_MAX = 180.dp

/** A ruled block of free content, the read-only counterpart of [RecordGroup]. */
@Composable
fun FieldCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    RecordGroup(modifier) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 14.dp)) { content() }
    }
}

/** An empty list is still a record sheet: the ruled page with one line saying nothing is written yet. */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    actionTitle: String? = null,
    onAction: (() -> Unit)? = null,
) {
    RecordGroup(modifier.padding(top = 28.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = TypeScale.title, color = FieldTheme.textPrimary)
            if (caption != null) Text(caption, style = TypeScale.body, color = FieldTheme.textSecondary)
            if (actionTitle != null && onAction != null) {
                YzButton(actionTitle, onAction, Modifier.padding(top = 8.dp), look = ButtonLook.TONAL)
            }
        }
    }
}

private val skeletonWidths = listOf(0.56f to 0.78f, 0.40f to 0.64f, 0.62f to 0.70f)

/** What is loading, over the shape of the rows to come. */
@Composable
fun LoadingBlock(text: String, modifier: Modifier = Modifier) {
    val pulse by rememberInfiniteTransition(label = "loading").animateFloat(
        initialValue = 1f,
        targetValue = if (rememberReducedMotion()) 1f else 0.5f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "loading-pulse",
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text, style = TypeScale.meta, color = FieldTheme.textSecondary, modifier = Modifier.padding(horizontal = 4.dp))
        RecordGroup {
            skeletonWidths.forEach { (title, meta) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 12.dp).alpha(pulse),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Bone(Modifier.size(48.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Bone(Modifier.fillMaxWidth(title).height(16.dp))
                        Bone(Modifier.fillMaxWidth(meta).height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Bone(modifier: Modifier) {
    Box(modifier.background(FieldTheme.sunken, RoundedCornerShape(8.dp)))
}

/** A thin meter: how much of something is done. */
@Composable
fun Meter(share: Float, modifier: Modifier = Modifier, track: Color = FieldTheme.sunken, fill: Color = FieldTheme.accent) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(8.dp).background(fill, CircleShape))
    }
}

/** The amber light of a running shift. */
@Composable
fun Beacon(modifier: Modifier = Modifier) {
    val light = FieldTheme.beacon
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        repeat(BEACON_PULSES) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(BEACON_PULSE_MS, easing = LinearOutSlowInEasing))
        }
    }
    Box(
        modifier
            .size(10.dp)
            .drawBehind {
                drawCircle(light.copy(alpha = 0.7f * (1f - pulse.value)), radius = size.width / 2 + 10.dp.toPx() * pulse.value)
            }
            .background(light, CircleShape),
    )
}

/** It catches the eye when the screen opens, then rests. */
private const val BEACON_PULSES = 3
private const val BEACON_PULSE_MS = 2400

@Composable
fun RowDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(FieldTheme.hairline))
}

internal val StampTone.noteTone: NoteTone
    get() = when (this) {
        StampTone.DONE -> NoteTone.DONE
        StampTone.PARTIAL -> NoteTone.WARN
        StampTone.ALERT -> NoteTone.BAD
        StampTone.PENDING -> NoteTone.INFO
        StampTone.DRAFT -> NoteTone.PLAIN
    }

/** One quiet line where rows would be, with a way out when there is one. */
@Composable
fun EmptyLine(text: String, actionTitle: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = TypeScale.body, color = FieldTheme.textSecondary, modifier = Modifier.weight(1f))
        if (actionTitle != null && onAction != null) YzButton(actionTitle, onAction, look = ButtonLook.TEXT)
    }
}

/** The navy card of a live shift. */
@Composable
fun NavyCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(FieldTheme.navy, shape)
            .then(if (FieldTheme.palette.isNight) Modifier.border(1.dp, FieldTheme.navyLine, shape) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

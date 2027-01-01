package com.yahpz.responder

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream

/** One unbroken line: x and y in turns, as parts of the pad's width, so a turned phone keeps the drawing. */
private typealias Line = FloatArray

/** The lines drawn so far. */
class SignatureInk(lines: List<FloatArray> = emptyList()) {
    internal val lines = mutableStateListOf<FloatArray>().apply { addAll(lines) }

    /** A touch that never moved is no signature. */
    val hasInk: Boolean get() = lines.any { it.size > 2 }

    fun clear() = lines.clear()

    internal fun startLine(x: Float, y: Float) {
        lines += floatArrayOf(x, y)
    }

    internal fun extendLine(x: Float, y: Float) {
        // Cleared by another finger while this one still draws: a new touch starts a new line.
        if (lines.isEmpty()) return
        lines[lines.lastIndex] = lines.last() + floatArrayOf(x, y)
    }

    companion object {
        val Saver = listSaver<SignatureInk, FloatArray>(save = { it.lines.toList() }, restore = { SignatureInk(it) })
    }
}

private const val PAD_SHAPE = 4f / 3f
private const val LINE_WIDTH = 0.01f
private const val PNG_WIDTH = 1200

/** Dark ink on white paper, by day and by night, like the picture that is saved. */
private val inkColor = Color(0xFF10192B)

@Composable
internal fun SignaturePad(ink: SignatureInk, enabled: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .aspectRatio(PAD_SHAPE)
            .clip(shape)
            .background(Color.White)
            .border(1.5.dp, FieldTheme.strong, shape)
            // A line that starts near the edge must not take the person back.
            .systemGestureExclusion()
            .semantics { contentDescription = "משטח חתימה" }
            .then(if (enabled) Modifier.drawsInto(ink) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (!ink.hasInk) Text("חתמו כאן באצבע", style = TypeScale.body, color = Color(0xFF5B6475))
        Canvas(Modifier.fillMaxSize()) {
            val style = Stroke(LINE_WIDTH * size.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
            ink.lines.forEach { line -> drawPath(line.toPath(size.width), inkColor, style = style) }
        }
    }
}

private fun Modifier.drawsInto(ink: SignatureInk): Modifier = pointerInput(ink) {
    awaitEachGesture {
        val width = size.width.toFloat()
        val height = size.height.toFloat()
        fun Offset.inPad() = Offset(x.coerceIn(0f, width) / width, y.coerceIn(0f, height) / width)
        val down = awaitFirstDown()
        down.consume()
        down.position.inPad().let { ink.startLine(it.x, it.y) }
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (change.changedToUp() || !change.pressed) break
            change.historical.forEach { past -> past.position.inPad().let { ink.extendLine(it.x, it.y) } }
            change.position.inPad().let { ink.extendLine(it.x, it.y) }
            change.consume()
        }
    }
}

private fun Line.toPath(scale: Float): Path = Path().apply {
    moveTo(this@toPath[0] * scale, this@toPath[1] * scale)
    for (i in 2 until this@toPath.size step 2) lineTo(this@toPath[i] * scale, this@toPath[i + 1] * scale)
}

/** The picture that is saved: always dark on white, whatever the app's colours are. */
internal fun SignatureInk.toPng(): ByteArray {
    val bitmap = Bitmap.createBitmap(PNG_WIDTH, (PNG_WIDTH / PAD_SHAPE).toInt(), Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(AndroidColor.WHITE)
    val canvas = AndroidCanvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(0x10, 0x19, 0x2B)
        style = Paint.Style.STROKE
        strokeWidth = LINE_WIDTH * PNG_WIDTH
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    lines.forEach { line ->
        val path = AndroidPath().apply {
            moveTo(line[0] * PNG_WIDTH, line[1] * PNG_WIDTH)
            for (i in 2 until line.size step 2) lineTo(line[i] * PNG_WIDTH, line[i + 1] * PNG_WIDTH)
        }
        canvas.drawPath(path, paint)
    }
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

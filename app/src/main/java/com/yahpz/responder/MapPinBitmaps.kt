package com.yahpz.responder

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.PathParser
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.yahpz.domain.MapUserPinTone
import com.yahpz.domain.formatNumber
import kotlin.math.ceil

/**
 * The website's map colours (its tokens.css), not the app's palette, so a volunteer looks the same on both.
 * They stay the same at night, because the map under them stays light.
 */
private object MapInk {
    val white = Color(0xFFFFFFFF)
    val text = Color(0xFF0F1B2D)
    val hairline = Color(0x1F0F1B2D)
    val shadow = Color(0x3D0F1B2D)
    val blue = Color(0xFF1D4E89)
    val green = Color(0xFF2E7D5B)
    val amber = Color(0xFFB07C24)
    val red = Color(0xFFB3382F)
}

/** How one kind of volunteer is drawn, on the map and in the legend. */
internal data class MapPinLook(
    val ink: Color,
    val tint: Color,
    val text: Color,
    val iconPaths: List<String>,
    val dashed: Boolean = false,
) {
    companion object {
        val VOLUNTEER = MapPinLook(MapInk.green, Color(0xFFE3F1EA), Color(0xFF215C43), PERSON_PATHS)
        val VEHICLE_TRAINING = MapPinLook(MapInk.amber, Color(0xFFF7EEDC), Color(0xFF7A5410), GRADUATION_CAP_PATHS)
        val PHONE_TRAINING = MapPinLook(MapInk.blue, Color(0xFFDCE8F5), MapInk.blue, PHONE_PATHS)
        val LIVE = MapPinLook(MapInk.green, MapInk.green, MapInk.white, CAR_PATHS)
    }
}

/** An unavailable volunteer keeps the icon of their status, in grey with a dashed frame. */
internal fun mapPinLook(tone: MapUserPinTone, unavailable: Boolean): MapPinLook {
    val look = when (tone) {
        MapUserPinTone.VOLUNTEER -> MapPinLook.VOLUNTEER
        MapUserPinTone.VEHICLE_TRAINING -> MapPinLook.VEHICLE_TRAINING
        MapUserPinTone.PHONE_TRAINING -> MapPinLook.PHONE_TRAINING
    }
    if (!unavailable) return look
    return look.copy(ink = Color(0xFF5B6F86), tint = Color(0xFFEDF1F5), text = Color(0xFF445A73), dashed = true)
}

/** The drawing, and the point in it (0 to 1) that sits on the address. */
internal class MapPinDrawing(val bitmap: Bitmap, val anchor: Offset)

internal class MapPinIcon(val descriptor: BitmapDescriptor, val anchor: Offset)

/** The map's markers as the website draws them, not Google's default teardrop. */
internal object MapPinBitmaps {
    private val cache = LruCache<String, MapPinIcon>(256)

    fun volunteer(context: Context, look: MapPinLook, label: String): MapPinIcon =
        cached(context, "volunteer:${look.hashCode()}:$label") { drawVolunteer(context, look, label) }

    fun live(context: Context, label: String): MapPinIcon = cached(context, "live:$label") { drawLive(context, label) }

    fun cluster(context: Context, count: Int): MapPinIcon = cached(context, "cluster:$count") { drawCluster(context, count) }

    fun search(context: Context, label: String): MapPinIcon = cached(context, "search:$label") { drawSearch(context, label) }

    fun kmPost(context: Context, km: Int): MapPinIcon = cached(context, "km:$km") { drawKmPost(context, km) }

    private fun cached(context: Context, key: String, draw: () -> MapPinDrawing): MapPinIcon {
        val sizedKey = "$key:${context.resources.displayMetrics.densityDpi}"
        cache.get(sizedKey)?.let { return it }
        val drawing = draw()
        val icon = MapPinIcon(BitmapDescriptorFactory.fromBitmap(drawing.bitmap), drawing.anchor)
        cache.put(sizedKey, icon)
        return icon
    }

    fun drawVolunteer(context: Context, look: MapPinLook, label: String): MapPinDrawing = drawDotWithLabel(
        context,
        dot = Dot(sizeDp = 12f, fill = look.ink),
        label = Label(
            text = label,
            textColor = look.text,
            fill = look.tint,
            frame = look.ink,
            frameDp = 1.5f,
            dashed = look.dashed,
            medium = !look.dashed,
            iconPaths = look.iconPaths,
        ),
    )

    fun drawLive(context: Context, label: String): MapPinDrawing = drawDotWithLabel(
        context,
        dot = Dot(sizeDp = 24f, fill = MapPinLook.LIVE.ink, iconPaths = CAR_PATHS),
        label = Label(label, MapPinLook.LIVE.text, fill = MapPinLook.LIVE.tint, frame = MapPinLook.LIVE.ink),
    )

    fun drawCluster(context: Context, count: Int): MapPinDrawing = drawDotWithLabel(
        context,
        dot = Dot(sizeDp = 16f, fill = MapInk.blue),
        label = Label(formatNumber(count), MapInk.text),
    )

    fun drawSearch(context: Context, label: String): MapPinDrawing = drawDotWithLabel(
        context,
        dot = Dot(sizeDp = 12f, fill = MapInk.amber),
        label = Label(label, MapInk.text, medium = false, maxTextDp = 150f),
    )

    /** An Israeli kilometre post: a white face in a red frame. */
    fun drawKmPost(context: Context, km: Int): MapPinDrawing {
        val density = context.resources.displayMetrics.density
        val width = 40f * density
        val height = 24f * density
        val frame = 2f * density
        val margin = SHADOW_MARGIN_DP * density
        val bitmap = newBitmap(width + margin * 2, height + margin * 2)
        val canvas = Canvas(bitmap)
        val face = RectF(margin, margin, margin + width, margin + height)
        drawFramedBox(canvas, face, density, MapInk.white, MapInk.red, frame, dashed = false, shadow = true)
        val paint = textPaint(context, MapInk.text, medium = true).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(formatNumber(km), face.centerX(), face.centerY() - (paint.descent() + paint.ascent()) / 2f, paint)
        return MapPinDrawing(bitmap, Offset(face.centerX() / bitmap.width, face.centerY() / bitmap.height))
    }

    private class Dot(val sizeDp: Float, val fill: Color, val iconPaths: List<String> = emptyList())

    private class Label(
        val text: String,
        val textColor: Color,
        val fill: Color = MapInk.white,
        val frame: Color = MapInk.hairline,
        val frameDp: Float = 1f,
        val dashed: Boolean = false,
        val medium: Boolean = true,
        val iconPaths: List<String> = emptyList(),
        val maxTextDp: Float = Float.MAX_VALUE,
    )

    private fun drawDotWithLabel(context: Context, dot: Dot, label: Label): MapPinDrawing {
        val density = context.resources.displayMetrics.density
        val margin = SHADOW_MARGIN_DP * density
        val dotSize = dot.sizeDp * density
        val text = layoutLabelText(context, label, density)
        val hasIcon = label.iconPaths.isNotEmpty()
        val iconSize = if (hasIcon) LABEL_ICON_DP * density else 0f
        val iconGap = if (hasIcon) 4f * density else 0f
        val padStart = (if (hasIcon) 6f else 8f) * density
        val padEnd = 8f * density
        val padVertical = 3f * density
        val labelWidth = padStart + iconSize + iconGap + text.width + padEnd
        val labelHeight = maxOf(text.height.toFloat(), iconSize) + padVertical * 2

        val bitmap = newBitmap(maxOf(dotSize, labelWidth) + margin * 2, dotSize + 4f * density + labelHeight + margin * 2)
        val canvas = Canvas(bitmap)
        val centerX = bitmap.width / 2f
        val dotCenterY = margin + dotSize / 2f
        drawDot(canvas, dot, centerX, dotCenterY, density)

        val top = margin + dotSize + 4f * density
        val box = RectF(centerX - labelWidth / 2f, top, centerX + labelWidth / 2f, top + labelHeight)
        drawFramedBox(canvas, box, density, label.fill, label.frame, label.frameDp * density, label.dashed, shadow = true)
        // Right to left: the icon comes first, on the right.
        val iconLeft = box.right - padStart - iconSize
        drawLineIcon(canvas, label.iconPaths, iconLeft, box.centerY() - iconSize / 2f, iconSize, label.textColor)
        canvas.save()
        canvas.translate(iconLeft - iconGap - text.width, box.centerY() - text.height / 2f)
        text.draw(canvas)
        canvas.restore()
        return MapPinDrawing(bitmap, Offset(centerX / bitmap.width, dotCenterY / bitmap.height))
    }

    private fun drawDot(canvas: Canvas, dot: Dot, centerX: Float, centerY: Float, density: Float) {
        val ring = 2f * density
        val radius = dot.sizeDp * density / 2f
        canvas.drawCircle(centerX, centerY, radius, fillPaint(MapInk.white).apply { castShadow(density) })
        canvas.drawCircle(centerX, centerY, radius - ring, fillPaint(dot.fill))
        val iconSize = 16f * density
        drawLineIcon(canvas, dot.iconPaths, centerX - iconSize / 2f, centerY - iconSize / 2f, iconSize, MapInk.white)
    }

    private fun layoutLabelText(context: Context, label: Label, density: Float): StaticLayout {
        val paint = textPaint(context, label.textColor, label.medium)
        val oneLine = ceil(Layout.getDesiredWidth(label.text, paint))
        val width = minOf(oneLine, label.maxTextDp * density).toInt().coerceAtLeast(1)
        return StaticLayout.Builder.obtain(label.text, 0, label.text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()
    }
}

/** The legend's small sample of a volunteer's label. */
@Composable
internal fun MapPinLegendChip(look: MapPinLook) {
    Spacer(
        Modifier.size(width = 28.dp, height = 20.dp).drawBehind {
            drawIntoCanvas { composeCanvas ->
                val canvas = composeCanvas.nativeCanvas
                val box = RectF(0f, 0f, size.width, size.height)
                drawFramedBox(canvas, box, density, look.tint, look.ink, 1.5f * density, look.dashed, shadow = false)
                val iconSize = LABEL_ICON_DP * density
                drawLineIcon(
                    canvas,
                    look.iconPaths,
                    (size.width - iconSize) / 2f,
                    (size.height - iconSize) / 2f,
                    iconSize,
                    look.text,
                )
            }
        },
    )
}

private const val LABEL_ICON_DP = 14f

/** Room around a marker for its shadow. */
private const val SHADOW_MARGIN_DP = 5f

private fun newBitmap(width: Float, height: Float): Bitmap =
    Bitmap.createBitmap(ceil(width).toInt(), ceil(height).toInt(), Bitmap.Config.ARGB_8888)

private fun fillPaint(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    this.color = color.toArgb()
}

private fun Paint.castShadow(density: Float) = setShadowLayer(3f * density, 0f, density, MapInk.shadow.toArgb())

private fun textPaint(context: Context, color: Color, medium: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb()
    textSize = 12f * context.resources.displayMetrics.density
    typeface = ResourcesCompat.getFont(context, if (medium) R.font.yahpaz_sans_medium else R.font.yahpaz_sans_regular)
}

private fun drawFramedBox(
    canvas: Canvas,
    box: RectF,
    density: Float,
    fill: Color,
    frame: Color,
    frameWidth: Float,
    dashed: Boolean,
    shadow: Boolean,
) {
    val radius = 4f * density
    canvas.drawRoundRect(box, radius, radius, fillPaint(fill).apply { if (shadow) castShadow(density) })
    val inside = RectF(box).apply { inset(frameWidth / 2f, frameWidth / 2f) }
    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = frameWidth
        color = frame.toArgb()
        if (dashed) pathEffect = DashPathEffect(floatArrayOf(3f * density, 2f * density), 0f)
    }
    canvas.drawRoundRect(inside, radius - frameWidth / 2f, radius - frameWidth / 2f, framePaint)
}

/** Lucide stroke paths, drawn in a 24 by 24 box. Never mirrored. */
private fun drawLineIcon(canvas: Canvas, paths: List<String>, left: Float, top: Float, size: Float, color: Color) {
    if (paths.isEmpty()) return
    val scale = size / 24f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * scale
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color.toArgb()
    }
    val place = Matrix().apply {
        setScale(scale, scale)
        postTranslate(left, top)
    }
    for (data in paths) {
        val path = PathParser.createPathFromPathData(data)
        path.transform(place)
        canvas.drawPath(path, paint)
    }
}

private val PERSON_PATHS = listOf("M7 8a5 5 0 1 0 10 0a5 5 0 1 0-10 0", "M20 21a8 8 0 0 0-16 0")

private val GRADUATION_CAP_PATHS = listOf(
    "M21.42 10.922a1 1 0 0 0-.019-1.838L12.83 5.18a2 2 0 0 0-1.66 0L2.6 9.08a1 1 0 0 0 0 1.832l8.57 3.908a2 2 0 0 0 1.66 0z",
    "M22 10v6",
    "M6 12.5V16a6 3 0 0 0 12 0v-3.5",
)

private val PHONE_PATHS = listOf(
    "M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72 12.84 12.84 0 0 0 .7 2.81 2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45 12.84 12.84 0 0 0 2.81.7A2 2 0 0 1 22 16.92z",
)

private val CAR_PATHS = listOf(
    "M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2",
    "M5 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
    "M9 17h6",
    "M15 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
)

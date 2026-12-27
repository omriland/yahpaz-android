package com.yahpz.responder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

private const val INTRO_MS = 750
private const val LEAVE_MS = 220
private const val DASH_LOOP_MS = 700

/** For a screen laid over another: a tap on it must not reach the one below. */
internal fun Modifier.keepTouches(): Modifier = pointerInput(Unit) {}

/** The size Android gives its own splash icon, so ours starts exactly where that one was. */
private val EMBLEM_BOX = 288.dp
private val EMBLEM_LIFT = 56.dp
private val NAME_DROP = 72.dp

/**
 * Covers the app while it loads, and leaves once loading and the short intro are both over.
 * The app is already composed underneath, so the intro never delays the loading itself.
 */
@Composable
internal fun OpeningScreen(loading: Boolean) {
    var introOver by rememberSaveable { mutableStateOf(!loading) }
    AnimatedVisibility(
        visible = loading || !introOver,
        enter = EnterTransition.None,
        exit = fadeOut(tween(LEAVE_MS)),
    ) {
        val still = rememberReducedMotion()
        val intro = remember { Animatable(if (still || introOver) 1f else 0f) }
        LaunchedEffect(Unit) {
            intro.animateTo(1f, tween(INTRO_MS, easing = FastOutSlowInEasing))
            introOver = true
        }
        OpeningArt(progress = { intro.value }, moving = !still)
    }
}

/** The emblem, the name and the road. [progress] runs from the system's splash (0) to the full picture (1). */
@Composable
internal fun OpeningArt(progress: () -> Float, moving: Boolean) {
    Box(
        Modifier
            .fillMaxSize()
            .keepTouches()
            .background(FieldTheme.navy)
            .clearAndSetSemantics { contentDescription = "$APP_NAME, בטעינה" },
        contentAlignment = Alignment.Center,
    ) {
        OpeningRoad(progress, moving)
        Image(
            painterResource(R.drawable.ic_splash_emblem),
            contentDescription = null,
            modifier = Modifier.size(EMBLEM_BOX).graphicsLayer { translationY = -EMBLEM_LIFT.toPx() * progress() },
        )
        Column(
            Modifier.offset(y = NAME_DROP).graphicsLayer {
                val shown = ((progress() - 0.35f) / 0.65f).coerceIn(0f, 1f)
                alpha = shown
                translationY = 16.dp.toPx() * (1f - shown)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(APP_NAME, style = TypeScale.brand, color = FieldTheme.onNavy)
            Text(UNIT_NAME, style = TypeScale.body, color = FieldTheme.onNavyMuted)
        }
    }
}

/** The sign-in's road, drawn from the corner. Its centre line keeps moving while the app loads. */
@Composable
private fun OpeningRoad(progress: () -> Float, moving: Boolean) {
    val drive = if (moving) {
        rememberInfiniteTransition(label = "road").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(DASH_LOOP_MS, easing = LinearEasing)),
            label = "road",
        )
    } else {
        null
    }
    val measure = remember { PathMeasure() }
    Canvas(Modifier.fillMaxSize()) {
        measure.setPath(roadPath(size), forceClosed = false)
        val driven = Path().also { measure.getSegment(0f, measure.length * progress(), it) }
        val dash = 18.dp.toPx()
        val gap = 16.dp.toPx()
        val phase = -(drive?.value ?: 0f) * (dash + gap)
        drawPath(driven, Color.White.copy(alpha = 0.10f), style = Stroke(width = 64.dp.toPx()))
        drawPath(
            driven,
            Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), phase)),
        )
    }
}

private fun roadPath(size: Size) = Path().apply {
    moveTo(size.width * -0.10f, size.height * 1.02f)
    cubicTo(
        size.width * 0.35f, size.height * 0.96f,
        size.width * 0.55f, size.height * 0.84f,
        size.width * 1.12f, size.height * 0.76f,
    )
}

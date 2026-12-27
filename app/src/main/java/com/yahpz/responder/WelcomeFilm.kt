package com.yahpz.responder

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

internal const val WELCOME_FILM_LABEL = "מה חדש באפליקציה"
private const val WELCOME_FILM_SUMMARY =
    "סרטון קצר בלי קול. מתנדבים נכנסים, רואים מה מחכה ומשלימים רק את מה שחסר. " +
        "אחמ״שים רואים קודם את האירועים הפתוחים שלהם, ומשבצים לפי שם או או״ק. " +
        "בלחיצה על איש קשר רואים טלפון, דוא״ל וכתובת."

/** The film's own background, day and night, so its edges don't show. */
private val FILM_BLUE = Color(0xFF0F4DA3)

/** Phones decode the film's blue a shade apart from ours, so its top and bottom melt into the page. */
private val filmEdges = Brush.verticalGradient(
    0f to FILM_BLUE,
    0.05f to FILM_BLUE.copy(alpha = 0f),
    0.95f to FILM_BLUE.copy(alpha = 0f),
    1f to FILM_BLUE,
)

/** Remembers that this phone has already shown the film by itself. */
object WelcomeFilmPrefs {
    private const val PREF = "yahpaz_welcome_film"
    private const val SEEN = "seen"

    fun seen(context: Context): Boolean = prefs(context).getBoolean(SEEN, false)

    fun markSeen(context: Context) = prefs(context).edit().putBoolean(SEEN, true).apply()

    private fun prefs(context: Context) = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}

/**
 * Whether the film may open by itself. Someone who came for a report, a link or a running shift
 * is in the middle of something: the film waits for another opening, and stays in the menu.
 */
internal fun AppUiState.canOpenWelcomeFilm(): Boolean =
    !booting && isSignedIn && !sessionOffline && forceUpdate == null && optionalUpdate == null &&
        !mustChangePassword && !personalVehiclePromptOpen && !impersonating &&
        fillEventId == null && trackToken == null && openEventId == null && currentShift == null && !privacyOpen && !welcomeFilmOpen

@Composable
fun WelcomeFilmScreen(onClose: () -> Unit) {
    var ended by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    Column(
        Modifier.fillMaxSize().keepTouches().background(FILM_BLUE).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { context -> FilmView(context, onEnd = { ended = true }) },
                modifier = Modifier
                    .aspectRatio(9f / 16f)
                    .drawWithContent {
                        drawContent()
                        drawRect(filmEdges)
                    }
                    .semantics { contentDescription = WELCOME_FILM_SUMMARY },
            )
        }
        Box(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (ended) {
                PrimaryButton("סיום", onClose)
            } else {
                TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("דילוג", style = TypeScale.bodyStrong, color = Color.White)
                }
            }
        }
    }
}

/** Plays the film once, without touching the phone's audio. A film that cannot play counts as ended. */
private class FilmView(context: Context, private val onEnd: () -> Unit) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var position = 0

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        player = MediaPlayer.create(context, R.raw.welcome)?.apply {
            setSurface(Surface(texture))
            setOnCompletionListener { onEnd() }
            setOnErrorListener { _, _, _ -> onEnd(); true }
            seekTo(position)
            start()
        }
        if (player == null) onEnd()
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        player?.let { position = it.currentPosition; it.release() }
        player = null
        return true
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}

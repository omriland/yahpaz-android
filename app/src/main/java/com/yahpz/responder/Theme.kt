package com.yahpz.responder

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.yahpz.domain.StampTone

/** Every colour of the app, once for day and once for night. */
data class YzPalette(
    val isNight: Boolean,
    val page: Color,
    val raised: Color,
    val sunken: Color,
    /** Sheets, dialogs and menus. */
    val over: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val hairline: Color,
    val strong: Color,
    val accent: Color,
    val accentHover: Color,
    val textOnAccent: Color,
    val accentSubtle: Color,
    val accentOnSubtle: Color,
    val navy: Color,
    val navyRaised: Color,
    val onNavy: Color,
    val onNavyMuted: Color,
    val navyLine: Color,
    val done: Color,
    val doneTint: Color,
    val doneOnTint: Color,
    val partial: Color,
    val partialTint: Color,
    val partialOnTint: Color,
    val alert: Color,
    val alertTint: Color,
    val alertOnTint: Color,
    val textOnAlert: Color,
    val gold: Color,
    val scrim: Color,
)

val DayPalette = YzPalette(
    isNight = false,
    page = Color(0xFFF2F5F8),
    raised = Color(0xFFFFFFFF),
    sunken = Color(0xFFE6ECF2),
    over = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF0F1B2D),
    textSecondary = Color(0xFF3F536B),
    textMuted = Color(0xFF56697F),
    hairline = Color(0x330F1B2D),
    strong = Color(0x8A0F1B2D),
    accent = Color(0xFF1D4E89),
    accentHover = Color(0xFF17416E),
    textOnAccent = Color(0xFFFFFFFF),
    accentSubtle = Color(0xFFDCE8F5),
    accentOnSubtle = Color(0xFF113762),
    navy = Color(0xFF14233B),
    navyRaised = Color(0xFF1E3152),
    onNavy = Color(0xFFF2F6FA),
    onNavyMuted = Color(0xFFC2CFDE),
    navyLine = Color(0x2EF2F6FA),
    done = Color(0xFF2E7D5B),
    doneTint = Color(0xFFE1F0E8),
    doneOnTint = Color(0xFF1C5740),
    partial = Color(0xFF8E6212),
    partialTint = Color(0xFFF7EEDC),
    partialOnTint = Color(0xFF6E4C0D),
    alert = Color(0xFFB3382F),
    alertTint = Color(0xFFF9E9E7),
    alertOnTint = Color(0xFF8C261D),
    textOnAlert = Color(0xFFFFFFFF),
    gold = Color(0xFFB07C24),
    scrim = Color(0x8009111E),
)

val NightPalette = YzPalette(
    isNight = true,
    page = Color(0xFF0B1422),
    raised = Color(0xFF152238),
    sunken = Color(0xFF08101C),
    over = Color(0xFF1C2C47),
    textPrimary = Color(0xFFEDF2F8),
    textSecondary = Color(0xFFC0CCDB),
    textMuted = Color(0xFF9AABBF),
    hairline = Color(0x24EDF2F8),
    strong = Color(0x70EDF2F8),
    accent = Color(0xFF9CC4EE),
    accentHover = Color(0xFFB6D4F3),
    textOnAccent = Color(0xFF0A2342),
    accentSubtle = Color(0xFF213E63),
    accentOnSubtle = Color(0xFFDBE9F8),
    navy = Color(0xFF213A62),
    navyRaised = Color(0xFF2B4A7A),
    onNavy = Color(0xFFF2F6FA),
    onNavyMuted = Color(0xFFC2CFDE),
    navyLine = Color(0x2EF2F6FA),
    done = Color(0xFF6FCBA1),
    doneTint = Color(0xFF143229),
    doneOnTint = Color(0xFF93DBB9),
    partial = Color(0xFFE3B564),
    partialTint = Color(0xFF33290F),
    partialOnTint = Color(0xFFEDC985),
    alert = Color(0xFFF08B81),
    alertTint = Color(0xFF3A1B1A),
    alertOnTint = Color(0xFFF7ADA6),
    textOnAlert = Color(0xFF2B0D0A),
    gold = Color(0xFFE3B564),
    scrim = Color(0xA802060C),
)

/** The palette on screen. [YahpazTheme] picks day or night; everything that reads a colour redraws with it. */
object FieldTheme {
    var palette: YzPalette by mutableStateOf(DayPalette)
        internal set

    val page get() = palette.page
    val raised get() = palette.raised
    val sunken get() = palette.sunken
    val over get() = palette.over
    val textPrimary get() = palette.textPrimary
    val textSecondary get() = palette.textSecondary
    val textMuted get() = palette.textMuted
    val textOnAccent get() = palette.textOnAccent
    val accent get() = palette.accent
    val accentHover get() = palette.accentHover
    val accentSubtle get() = palette.accentSubtle
    val accentOnSubtle get() = palette.accentOnSubtle
    val hairline get() = palette.hairline
    val strong get() = palette.strong
    val navy get() = palette.navy
    val navyRaised get() = palette.navyRaised
    val onNavy get() = palette.onNavy
    val onNavyMuted get() = palette.onNavyMuted
    val navyLine get() = palette.navyLine
    val done get() = palette.done
    val doneTint get() = palette.doneTint
    val doneOnTint get() = palette.doneOnTint
    val alert get() = palette.alert
    val alertTint get() = palette.alertTint
    val alertOnTint get() = palette.alertOnTint
    val textOnAlert get() = palette.textOnAlert
    val partial get() = palette.partial
    val partialOnTint get() = palette.partialOnTint
    val partialTint get() = palette.partialTint
    val gold get() = palette.gold
    val scrim get() = palette.scrim

    /** Amber is only for what is live right now: the beacon and the shift's progress. */
    val beacon = Color(0xFFF2A93B)
}

/** What the person chose in the profile. */
enum class AppearanceChoice(val label: String) {
    DEVICE("לפי המכשיר"),
    DAY("יום"),
    NIGHT("לילה"),
}

object AppearancePrefs {
    private const val PREFS = "appearance"
    private const val KEY = "choice"

    var choice: AppearanceChoice by mutableStateOf(AppearanceChoice.DEVICE)
        private set

    fun load(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        choice = AppearanceChoice.entries.firstOrNull { it.name == saved } ?: AppearanceChoice.DEVICE
    }

    fun save(context: Context, next: AppearanceChoice) {
        choice = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next.name).apply()
    }
}

@Composable
fun appearanceIsNight(): Boolean = when (AppearancePrefs.choice) {
    AppearanceChoice.DEVICE -> isSystemInDarkTheme()
    AppearanceChoice.DAY -> false
    AppearanceChoice.NIGHT -> true
}

@Composable
fun YahpazTheme(night: Boolean = appearanceIsNight(), content: @Composable () -> Unit) {
    val palette = if (night) NightPalette else DayPalette
    if (FieldTheme.palette != palette) FieldTheme.palette = palette
    MaterialTheme(colorScheme = materialColors(palette), typography = yahpazTypography()) {
        CompositionLocalProvider(
            LocalTextSelectionColors provides TextSelectionColors(palette.accent, palette.accentSubtle),
            content = content,
        )
    }
}

/** Material's own parts (date picker, menus, switches) in the app's colours. */
private fun materialColors(palette: YzPalette) = (if (palette.isNight) darkColorScheme() else lightColorScheme()).copy(
    primary = palette.accent,
    onPrimary = palette.textOnAccent,
    primaryContainer = palette.accentSubtle,
    onPrimaryContainer = palette.accentOnSubtle,
    secondary = palette.accent,
    onSecondary = palette.textOnAccent,
    secondaryContainer = palette.accentSubtle,
    onSecondaryContainer = palette.accentOnSubtle,
    background = palette.page,
    onBackground = palette.textPrimary,
    surface = palette.raised,
    onSurface = palette.textPrimary,
    surfaceVariant = palette.sunken,
    onSurfaceVariant = palette.textSecondary,
    surfaceContainerLowest = palette.raised,
    surfaceContainerLow = palette.over,
    surfaceContainer = palette.over,
    surfaceContainerHigh = palette.over,
    surfaceContainerHighest = palette.sunken,
    surfaceTint = Color.Transparent,
    outline = palette.strong,
    outlineVariant = palette.hairline,
    error = palette.alert,
    onError = palette.textOnAlert,
    errorContainer = palette.alertTint,
    onErrorContainer = palette.alertOnTint,
    scrim = palette.scrim,
)

/** Heebo with JetBrains Mono digits, merged by scripts/build-app-font.py. */
private val textFont = FontFamily(
    Font(R.font.yahpaz_sans_regular, FontWeight.Normal),
    Font(R.font.yahpaz_sans_medium, FontWeight.Medium),
    Font(R.font.yahpaz_sans_semibold, FontWeight.SemiBold),
    Font(R.font.yahpaz_sans_bold, FontWeight.Bold),
)

private val suez = FontFamily(Font(R.font.suez_one_regular, FontWeight.Normal))

private val evenLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun textStyle(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = textFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    lineHeightStyle = evenLines,
)

object TypeScale {
    val brand = TextStyle(fontFamily = suez, fontSize = 52.sp, lineHeight = 56.sp)

    /** The name of a main screen or of the record on show. */
    val display = textStyle(30, 36, FontWeight.Bold)
    val title = textStyle(22, 28, FontWeight.Bold)

    /** The heading over a group of rows. */
    val section = textStyle(18, 24, FontWeight.Bold)
    val rowTitle = textStyle(18, 24, FontWeight.SemiBold)
    val body = textStyle(16, 24, FontWeight.Normal)
    val bodyStrong = textStyle(16, 24, FontWeight.SemiBold)
    val button = textStyle(16, 20, FontWeight.Bold)

    /** Secondary lines under a title: date, place, a short notice. */
    val meta = textStyle(14, 20, FontWeight.Normal)
    val metaStrong = textStyle(14, 20, FontWeight.Bold)
    val label = textStyle(14, 20, FontWeight.SemiBold)
    val caption = textStyle(14, 20, FontWeight.Normal)

    /** The smallest text: navigation labels, a line under a time. */
    val micro = textStyle(12, 16, FontWeight.Medium)
    val stamp = textStyle(14, 16, FontWeight.Bold)
    val numeric = textStyle(18, 24, FontWeight.Normal)
}

val StampTone.ink: Color
    get() = when (this) {
        StampTone.DONE -> FieldTheme.done
        StampTone.PARTIAL -> FieldTheme.partial
        StampTone.PENDING -> FieldTheme.accent
        StampTone.DRAFT -> FieldTheme.textMuted
        StampTone.ALERT -> FieldTheme.alert
    }

fun yahpazTypography(): Typography {
    val material = Typography()
    return Typography(
        displayLarge = material.displayLarge.copy(fontFamily = textFont),
        displayMedium = material.displayMedium.copy(fontFamily = textFont),
        displaySmall = TypeScale.display,
        headlineLarge = TypeScale.display,
        headlineMedium = TypeScale.title,
        headlineSmall = TypeScale.title,
        titleLarge = TypeScale.title,
        titleMedium = TypeScale.rowTitle,
        titleSmall = TypeScale.label,
        bodyLarge = TypeScale.body,
        bodyMedium = TypeScale.body,
        bodySmall = TypeScale.meta,
        labelLarge = TypeScale.button,
        labelMedium = TypeScale.label,
        labelSmall = TypeScale.micro,
    )
}

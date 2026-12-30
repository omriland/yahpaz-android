package com.yahpz.domain

import java.time.Duration
import java.time.Instant

/** Mirrors web `COCKPIT_WINDOW_MS`: events created in the last five hours. */
val COCKPIT_WINDOW: Duration = Duration.ofHours(5)

/** The server's clock may run a little ahead of the phone's. Mirrors web `COCKPIT_CLOCK_SKEW_MS`. */
private val COCKPIT_CLOCK_SKEW: Duration = Duration.ofMinutes(2)

const val COCKPIT_TITLE = "הקוקפיט"
const val COCKPIT_LIST_TITLE = "פתוחים מחמש השעות האחרונות"
const val COCKPIT_EMPTY = "אין אירועים פתוחים מחמש השעות האחרונות"
const val COCKPIT_EMPTY_CAPTION = "אירוע שכל הפרטים שלו הוזנו נשאר כאן עוד שעה."
const val COCKPIT_DONE_TITLE = "הפרטים הושלמו בשעה האחרונה"

/** An event stays in sight this long after its last detail was filled in. */
val COCKPIT_DONE_WINDOW: Duration = Duration.ofHours(1)

/** Whether the last of [changes] to an event with nothing missing is recent enough to keep it in the cockpit. */
fun isRecentlyFilled(changes: List<String?>, now: Instant): Boolean {
    val last = changes.mapNotNull { it?.let(::parseServerInstant) }.maxOrNull() ?: return false
    return Duration.between(last, now) in COCKPIT_CLOCK_SKEW.negated()..COCKPIT_DONE_WINDOW
}

fun isInCockpitWindow(createdAt: String?, now: Instant): Boolean {
    val created = createdAt?.let(::parseServerInstant) ?: return false
    return Duration.between(created, now) in COCKPIT_CLOCK_SKEW.negated()..COCKPIT_WINDOW
}

/** How long ago the event was opened, as the web cockpit writes it. */
fun formatCockpitAge(createdAt: String?, now: Instant): String {
    val created = createdAt?.let(::parseServerInstant) ?: return "עכשיו"
    val elapsed = Duration.between(created, now).toMinutes()
    val hours = elapsed / 60
    val minutes = elapsed % 60
    return when {
        elapsed < 1 -> "עכשיו"
        elapsed == 1L -> "לפני דקה"
        hours == 0L -> "לפני $minutes דק׳"
        elapsed == 60L -> "לפני שעה"
        minutes == 0L -> "לפני $hours שע׳"
        else -> "לפני $hours שע׳ $minutes דק׳"
    }
}

fun roadNumberForGeocode(roadName: String): String? {
    val paren = Regex("""\((\d+)\)""").find(roadName)?.groupValues?.getOrNull(1)
    if (!paren.isNullOrEmpty()) return paren
    return Regex("""\d+""").find(roadName)?.value
}

/** Google query: road number first, then the free-text location. */
fun eventGeocodeQuery(road: String?, location: String?): String? {
    val roadName = road?.trim().orEmpty()
    val place = location?.trim().orEmpty()
    val number = if (roadName.isNotEmpty()) roadNumberForGeocode(roadName) else null
    val roadPart = when {
        !number.isNullOrEmpty() -> "כביש $number"
        else -> roadName
    }
    if (roadPart.isEmpty() && place.isEmpty()) return null
    if (roadPart.isEmpty()) return place
    if (place.isEmpty()) return roadPart
    if (place.contains(roadPart) || place.contains(roadName)) return place
    return "$roadPart $place"
}

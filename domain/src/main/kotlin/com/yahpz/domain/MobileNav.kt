package com.yahpz.domain

/** What each role can open, and where it sits: three or four places in the bar, the rest in the account menu. */

const val HOME_LABEL = "בית"
const val UNIT_EVENTS_LABEL = "אירועים"
const val LEAD_DOCUMENTATION_LABEL = "התיעוד שלי"
const val OWN_EVENTS_LABEL = "האירועים שלי"

data class MobileNavEntry(
    val view: String,
    val label: String,
)

/** Everything a signed-in user can open. The role rules match web `App.tsx`. */
fun mobileNavEntries(roles: List<String>): List<MobileNavEntry> = buildList {
    addAll(mainPlaces(roles))
    if (hasOwnLists(roles)) add(MobileNavEntry("my_shifts", "המשמרות שלי"))
    add(MobileNavEntry("map", "מפה"))
    if (managesUnit(roles)) {
        add(MobileNavEntry("shifts", "משמרות"))
        add(MobileNavEntry("reports", "דוחות וסטטיסטיקות"))
    }
    if (isAdmin(roles)) {
        add(MobileNavEntry("users", "משתמשים"))
        add(MobileNavEntry("lists", "רשימות"))
        add(MobileNavEntry("fuel", "ניהול דלק"))
        add(MobileNavEntry("broadcast", "תפוצה"))
    }
    add(MobileNavEntry("profile", "פרופיל"))
}

/**
 * The places in the bottom bar or the side rail, the front page first.
 * Whoever manages the unit opens on the cockpit; a volunteer opens on what waits for them.
 */
fun mainPlaces(roles: List<String>): List<MobileNavEntry> = buildList {
    if (managesUnit(roles)) {
        add(MobileNavEntry("cockpit", COCKPIT_TITLE))
        add(MobileNavEntry("events", UNIT_EVENTS_LABEL))
        add(MobileNavEntry("mine", LEAD_DOCUMENTATION_LABEL))
    } else {
        add(MobileNavEntry("today", HOME_LABEL))
        if (hasOwnLists(roles)) add(MobileNavEntry("mine", OWN_EVENTS_LABEL))
    }
    add(MobileNavEntry("contacts", "אנשי קשר"))
}

private fun hasOwnLists(roles: List<String>): Boolean = isResponder(roles)

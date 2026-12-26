package com.yahpz.domain

/** What each role can open, and where it sits: five places in the bar, the rest inside עוד. */

const val MOBILE_MORE_LABEL = "עוד"
const val MOBILE_TODAY_LABEL = "היום"

data class MobileNavEntry(
    val view: String,
    val label: String,
)

/** Destinations a signed-in user can open. The role rules match web `App.tsx`. */
fun mobileNavEntries(roles: List<String>): List<MobileNavEntry> {
    val list = mutableListOf<MobileNavEntry>()
    val hasMineList = isResponder(roles) || roleSet(roles).contains(AppRole.SHIFT_LEAD)
    val manages = managesUnit(roles)
    val admin = isAdmin(roles)

    list += MobileNavEntry("today", MOBILE_TODAY_LABEL)
    if (hasMineList) {
        list += MobileNavEntry("mine", "האירועים שלי")
        list += MobileNavEntry("my_shifts", "המשמרות שלי")
    }
    list += MobileNavEntry("contacts", "אנשי קשר")
    list += MobileNavEntry("map", "מפה")
    if (manages) {
        list += MobileNavEntry("cockpit", "הקוקפיט")
        list += MobileNavEntry("events", "אירועים")
        list += MobileNavEntry("shifts", "משמרות")
        list += MobileNavEntry("reports", "דוחות וסטטיסטיקות")
    }
    if (admin) {
        list += MobileNavEntry("users", "משתמשים")
        list += MobileNavEntry("lists", "רשימות")
        list += MobileNavEntry("fuel", "ניהול דלק")
        list += MobileNavEntry("broadcast", "תפוצה")
    }
    list += MobileNavEntry("profile", "פרופיל")
    list += MobileNavEntry("more", MOBILE_MORE_LABEL)
    return list
}

/** A place in the bottom bar or the side rail. Events and shifts each hold an own list and a unit list. */
enum class MainDestination(val label: String, val views: List<String>) {
    TODAY(MOBILE_TODAY_LABEL, listOf("today")),
    EVENTS("אירועים", listOf("mine", "events")),
    SHIFTS("משמרות", listOf("my_shifts", "shifts")),
    COCKPIT("קוקפיט", listOf("cockpit")),
    MAP("מפה", listOf("map")),
    CONTACTS("אנשי קשר", listOf("contacts")),
    MORE(MOBILE_MORE_LABEL, listOf("more")),
}

/** Tools that a phone keeps inside עוד and a wide screen has room for on its rail. */
private val RAIL_ONLY = setOf(MainDestination.COCKPIT, MainDestination.MAP)

fun mainDestinations(roles: List<String>, onRail: Boolean): List<MainDestination> {
    val views = mobileNavEntries(roles).map { it.view }.toSet()
    return MainDestination.entries.filter { destination ->
        destination.views.any { it in views } && (onRail || destination !in RAIL_ONLY)
    }
}

/** The lists of one destination that these roles can open, own list first. */
fun destinationViews(destination: MainDestination, roles: List<String>): List<String> {
    val views = mobileNavEntries(roles).map { it.view }.toSet()
    return destination.views.filter { it in views }
}

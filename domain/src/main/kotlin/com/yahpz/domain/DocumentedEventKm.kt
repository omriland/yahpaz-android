package com.yahpz.domain

/** `סה״כ ק״מ` on a documented event. Mirrors web `documentedEventKm.ts`. */
const val DOCUMENTED_EVENT_KM_LABEL = "סה״כ ק״מ"

/** Sum of the lead-entered kilometres; a missing one is left out, and null means none is stored. */
fun documentedEventKmTotal(leadKms: List<Double?>): Double? {
    val stored = leadKms.filterNotNull().filter { it.isFinite() }
    return if (stored.isEmpty()) null else stored.sum()
}

/** A plain volunteer sees the total once their own part is closed; a lead whenever any is stored. */
fun viewerSeesDocumentedEventKm(
    hasLeadRole: Boolean,
    shiftBorn: Boolean,
    ownParticipation: ParticipationStatus?,
    ownTotalKm: Double?,
    total: Double?,
): Boolean = when {
    shiftBorn || total == null -> false
    hasLeadRole -> true
    else -> !mineInboxIsOpen(ownParticipation, ownTotalKm)
}

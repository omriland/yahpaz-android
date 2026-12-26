package com.yahpz.domain

/** ניידת במקום: optional short text on an event opened from a shift. Mirrors web `onSitePatrol.ts`. */
const val ON_SITE_PATROL_LABEL = "ניידת במקום"
const val ON_SITE_PATROL_MAX_LENGTH = 16

/** Does not trim, so a space can be typed. */
fun onSitePatrolForInput(raw: String): String = raw.take(ON_SITE_PATROL_MAX_LENGTH)

fun onSitePatrolForSave(raw: String?): String = onSitePatrolForInput(raw.orEmpty().trim()).trim()

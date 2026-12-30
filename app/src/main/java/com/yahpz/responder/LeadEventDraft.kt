package com.yahpz.responder

import com.yahpz.domain.EventDraft

/** An event opened in the drawer: what the server stores, the values shown for it, and what is typed over them. */
data class LeadEventDraft(val stored: EventDraft, val draft: EventDraft, val typed: EventDraft = draft)

/**
 * What came out of a save. [saved] is what the server has now. It can be there next to an [error], because a number
 * that another event already has does not hold back the other details.
 */
data class EventSave(val saved: EventDraft?, val error: String? = null)

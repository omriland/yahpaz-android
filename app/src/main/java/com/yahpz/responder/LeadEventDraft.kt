package com.yahpz.responder

import com.yahpz.domain.EventDraft

/** An event opened in the drawer: what the server stores, and the values being filled. */
data class LeadEventDraft(val stored: EventDraft, val draft: EventDraft)

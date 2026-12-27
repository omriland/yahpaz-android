package com.yahpz.domain

/** Whether the event number still belongs to this event, so nobody else can have taken it on that day. */
fun keepsPoliceEventId(previous: EventDraft, next: EventDraft): Boolean =
    previous.eventDate == next.eventDate &&
        previous.policeEventId == next.policeEventId &&
        previous.isCancelled == next.isCancelled

/** Whether the volunteers' own rows stay as they are. They carry the event's hours, so a changed hour changes them too. */
fun keepsCrewRows(previous: EventDraft, next: EventDraft): Boolean =
    previous.responders == next.responders &&
        previous.eventDate == next.eventDate &&
        previous.startTime == next.startTime &&
        previous.endTime == next.endTime &&
        previous.isCancelled == next.isCancelled

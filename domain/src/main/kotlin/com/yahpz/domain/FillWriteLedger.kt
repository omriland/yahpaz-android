package com.yahpz.domain

/**
 * What each open report last had on the server, so that leaving, locking the phone and autosave
 * never write a report nobody changed, and an older text never lands on a newer one.
 * Callers hold one lock around [shouldWrite], the write and its outcome.
 */
class FillWriteLedger {
    private class Entry(var saved: ResponderFillDraft) {
        var savedTicket = 0L
        var finished = false
        var platesKnown = true
    }

    private val entries = mutableMapOf<String, Entry>()
    private var lastTicket = 0L

    /** Call when the text is captured, before waiting for the lock. */
    fun takeTicket(): Long {
        lastTicket += 1
        return lastTicket
    }

    fun loaded(assignmentId: String, serverDraft: ResponderFillDraft) {
        entries[assignmentId] = Entry(serverDraft).also { it.savedTicket = takeTicket() }
    }

    fun shouldWrite(assignmentId: String, draft: ResponderFillDraft, ticket: Long): Boolean {
        val entry = entries[assignmentId] ?: return false
        return !entry.finished && ticket > entry.savedTicket && draft.asSaved() != entry.saved.asSaved()
    }

    /** A number still being typed is not part of the report. */
    private fun ResponderFillDraft.asSaved(): ResponderFillDraft =
        copy(treatedPlatePending = "", treatedPlatePendingType = PlateType.DEFAULT)

    /** The server has all of this text, so the phone needs no copy of its own. */
    fun serverHas(assignmentId: String, draft: ResponderFillDraft): Boolean {
        val saved = entries[assignmentId]?.saved ?: return false
        return draft.treatedPlatePending.isEmpty() && draft.asSaved() == saved.asSaved()
    }

    /** False only when the vehicles on the server are certainly these: rewriting them replaces their rows. */
    fun mustWritePlates(assignmentId: String, plates: List<TreatedPlate>): Boolean {
        val entry = entries[assignmentId] ?: return true
        return !entry.platesKnown || entry.saved.treatedPlates != plates
    }

    fun saved(assignmentId: String, draft: ResponderFillDraft, ticket: Long, finished: Boolean) {
        val entry = entries.getOrPut(assignmentId) { Entry(draft) }
        entry.saved = draft
        entry.savedTicket = ticket
        entry.finished = finished
        entry.platesKnown = true
    }

    /** The write may have stopped between removing the vehicles and adding them back. */
    fun failed(assignmentId: String) {
        entries[assignmentId]?.platesKnown = false
    }
}

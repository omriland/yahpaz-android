package com.yahpz.domain

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentSigningTest {
    private val start = Instant.parse("2027-01-01T15:50:00Z").toEpochMilli()
    private fun doc(id: String, kind: String = DOCUMENT_KIND) = SigningDocument(id, "מסמך $id", kind)
    private fun waiting(vararg ids: String) = SigningState(nowMs = start).loaded(ids.map { doc(it) }).opened()
    private fun List<SigningDocument>.ids() = map { it.id }

    // ---------- what holds the app ----------

    @Test
    fun aListThatNeverLoadedLocksNobodyOut() {
        val unknown = SigningState().loaded(null).opened()
        assertNull(unknown.pending)
        assertFalse(unknown.isOpen)
    }

    @Test
    fun anEmptyListLeavesTheAppOpen() = assertFalse(waiting().isOpen)

    @Test
    fun aFailedCheckKeepsWhatIsKnownAndASkippedDocumentStaysAside() {
        val state = waiting("a", "b").skipped("a").loaded(null)
        assertEquals(listOf("b"), state.queue.ids())
    }

    @Test
    fun aSkippedDocumentReturnsWithTheNextAnswerAndASignedOneDoesNot() {
        val state = waiting("a", "b").skipped("a").signed("b")
        assertFalse(state.isOpen)
        assertEquals(listOf("a"), state.loaded(listOf(doc("a"), doc("b"))).opened().queue.ids())
    }

    @Test
    fun signingMovesToTheNextAndCountsTheRound() {
        val next = waiting("a", "b").signed("a")
        assertEquals(listOf("b"), next.queue.ids())
        assertEquals(1, next.settledInRound)
        val done = next.signed("b")
        assertFalse(done.isOpen)
        assertEquals(0, done.settledInRound)
    }

    @Test
    fun aDocumentSignedOnTheWebsiteLeavesTheScreen() = assertFalse(waiting("a").loaded(emptyList()).isOpen)

    @Test
    fun aNewDocumentDoesNotOpenTheScreenByItself() {
        val state = SigningState(nowMs = start).loaded(listOf(doc("a")))
        assertFalse(state.isOpen)
        assertTrue(state.opened().isOpen)
    }

    // ---------- the postponement ----------

    @Test
    fun thePostponementCoversEverythingWaitingForTwoHours() {
        val held = waiting("a", "b").postponed(start)
        assertFalse(held.isOpen)
        assertFalse(held.opened().isOpen)
        assertEquals("19:50", postponedUntilClock(held.postponedUntilMs!!))
        assertFalse(held.copy(nowMs = start + POSTPONEMENT_MS - 1).opened().isOpen)
        assertEquals(listOf("a", "b"), held.copy(nowMs = start + POSTPONEMENT_MS).opened().queue.ids())
    }

    @Test
    fun thePostponementWorksOnce() {
        val back = waiting("a").postponed(start).copy(nowMs = start + POSTPONEMENT_MS).opened()
        assertFalse(back.canPostpone)
        assertEquals(back, back.postponed(back.nowMs))
        assertNull(back.postponedUntilMs)
    }

    @Test
    fun aNewDocumentDuringThePostponementGetsItsOwn() {
        val state = waiting("a").postponed(start).loaded(listOf(doc("a"), doc("b"))).opened()
        assertEquals(listOf("b"), state.queue.ids())
        assertTrue(state.canPostpone)
        val later = state.postponed(start + 1000)
        assertEquals(start + POSTPONEMENT_MS, later.postponements["a"])
        assertEquals(start + 1000 + POSTPONEMENT_MS, later.postponements["b"])
    }

    @Test
    fun aUsedOneComesFirstAndTheNewOneCanStillBePostponedAfterIt() {
        val state = waiting("a").postponed(start).loaded(listOf(doc("new"), doc("a"))).copy(nowMs = start + POSTPONEMENT_MS).opened()
        assertEquals(listOf("a", "new"), state.queue.ids())
        assertFalse(state.canPostpone)
        assertTrue(state.signed("a").canPostpone)
    }

    @Test
    fun settingTheClockBackDoesNotStretchIt() {
        val held = waiting("a").postponed(start)
        assertTrue(held.copy(nowMs = start - 60_000).opened().isOpen)
    }

    @Test
    fun comingBackEarlyByChoiceMayBeLeft() {
        val held = waiting("a", "b").postponed(start)
        val open = held.resumed()
        assertEquals(listOf("a", "b"), open.queue.ids())
        assertTrue(open.canLeave)
        assertFalse(open.canPostpone)
        assertFalse(open.left().isOpen)
        val expired = open.copy(nowMs = start + POSTPONEMENT_MS)
        assertFalse(expired.canLeave)
        assertTrue(expired.left().isOpen)
    }

    @Test
    fun theRequiredScreenCannotBeLeft() = assertTrue(waiting("a").left().isOpen)

    // ---------- names, dates and lists ----------

    @Test
    fun aNameOfSpacesAndInvisibleCharactersIsBlank() {
        assertFalse(hasVisibleText(" \u00A0\u200B\u200D\u2060\uFEFF\t"))
        assertTrue(hasVisibleText("\u200Bנועה"))
    }

    @Test
    fun theWholeLastDayInIsraelIsOnTime() {
        assertFalse(isSigningOverdue("2027-01-05", Instant.parse("2027-01-05T21:59:00Z")))
        assertTrue(isSigningOverdue("2027-01-05", Instant.parse("2027-01-05T22:00:00Z")))
        assertFalse(isSigningOverdue(null, Instant.now()))
    }

    @Test
    fun myDocumentsAreMineAndTheUnsignedComeFirst() {
        val chosen = "chosen"
        val signature = OwnSignature("2026-12-14T17:42:00Z", DRAWN_SIGNATURE)
        val mine = myDocuments(
            listOf(doc("signed"), doc("others").copy(audienceKind = chosen), doc("me").copy(audienceKind = chosen), doc("all")),
            chosenIds = setOf("me"),
            signatures = mapOf("signed" to signature),
        )
        assertEquals(listOf("me", "all", "signed"), mine.ids())
        assertEquals(signature, mine.last().signature)
    }

    @Test
    fun theLineUnderADocument() {
        assertEquals("מסמך · חובה · תאריך אחרון: 05.01.2027", signingMeta(doc("a").copy(dueDate = "2027-01-05")))
        assertEquals("הודעה · רשות", signingMeta(doc("a", MESSAGE_KIND).copy(mandatory = false)))
    }

    // ---------- managers ----------

    @Test
    fun aDraftIsLeftOutOfTheTotals() {
        fun request(published: Boolean) = SigningRequestSummary("r", "נוהל", DOCUMENT_KIND, true, published, null, asked = 42, signed = 39, overdue = 3)
        assertEquals(SigningTotals(39, 3, 3), signingTotals(listOf(request(true), request(false))))
    }

    @Test
    fun signersAreFilteredByWhetherTheySigned() {
        val people = listOf(DocumentSigner("1", "דנה", "214", null), DocumentSigner("2", "נועם", "318", "2026-12-30T06:15:00Z"))
        assertEquals(listOf("1"), signersFor(people, SignerFilter.MISSING).map { it.userId })
        assertEquals(listOf("2"), signersFor(people, SignerFilter.SIGNED).map { it.userId })
        assertEquals(2, signersFor(people, SignerFilter.ALL).size)
    }
}

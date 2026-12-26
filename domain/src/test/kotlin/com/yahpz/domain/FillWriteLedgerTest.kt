package com.yahpz.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FillWriteLedgerTest {
    private val server = ResponderFillDraft(route = "כביש 6", treatedPlates = listOf(TreatedPlate("12-345-67")))
    private val typed = server.copy(treatmentDetail = "חילוץ")
    private val typedMore = server.copy(treatmentDetail = "חילוץ מהכביש")
    private val ledger = FillWriteLedger().apply { loaded("a1", server) }

    @Test
    fun openingAndLeavingWritesNothing() {
        assertFalse(ledger.shouldWrite("a1", server, ledger.takeTicket()))
        assertFalse(ledger.shouldWrite("a1", server.copy(treatedPlatePending = "123"), ledger.takeTicket()))
        assertFalse(ledger.shouldWrite("never-loaded", typed, ledger.takeTicket()))
    }

    @Test
    fun anOlderTextNeverLandsOnANewerOne() {
        val older = ledger.takeTicket()
        val newer = ledger.takeTicket()
        assertTrue(ledger.shouldWrite("a1", typedMore, newer))
        ledger.saved("a1", typedMore, newer, finished = false)
        assertFalse(ledger.shouldWrite("a1", typed, older))
        assertFalse(ledger.shouldWrite("a1", typedMore, ledger.takeTicket()))
    }

    @Test
    fun aFinishedReportIsNotTurnedBackIntoADraft() {
        ledger.saved("a1", typed, ledger.takeTicket(), finished = true)
        assertFalse(ledger.shouldWrite("a1", typedMore, ledger.takeTicket()))
        ledger.loaded("a1", typed)
        assertTrue(ledger.shouldWrite("a1", typedMore, ledger.takeTicket()))
    }

    @Test
    fun vehiclesAreRewrittenOnlyWhenChangedOrUncertain() {
        assertFalse(ledger.mustWritePlates("a1", server.treatedPlates))
        assertTrue(ledger.mustWritePlates("a1", emptyList()))
        ledger.failed("a1")
        assertTrue(ledger.mustWritePlates("a1", server.treatedPlates))
    }

    @Test
    fun knowsWhenTheServerHasTheTextAndWhenItDoesNot() {
        val ledger = FillWriteLedger()
        val loaded = ResponderFillDraft(route = "כביש 1")
        val edited = loaded.copy(route = "כביש 4")
        assertFalse(ledger.serverHas("a", loaded))
        ledger.loaded("a", loaded)
        assertTrue(ledger.serverHas("a", loaded))
        assertFalse(ledger.serverHas("a", edited))
        ledger.saved("a", edited, ledger.takeTicket(), finished = false)
        assertTrue(ledger.serverHas("a", edited))
        assertFalse(ledger.serverHas("a", edited.copy(treatedPlatePending = "123")))
    }
}

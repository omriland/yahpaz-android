package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileNavTest {
    private fun views(roles: List<String>) = mobileNavEntries(roles).map { it.view }

    private val everyday = listOf(
        MainDestination.TODAY,
        MainDestination.EVENTS,
        MainDestination.SHIFTS,
        MainDestination.CONTACTS,
        MainDestination.MORE,
    )

    @Test
    fun `the bottom bar has the same five places for every role`() {
        listOf("responder", "shift_lead", "admin").forEach { role ->
            assertEquals(everyday, mainDestinations(listOf(role), onRail = false))
        }
    }

    @Test
    fun `the rail adds the map for everyone and the cockpit for whoever manages the unit`() {
        assertEquals(
            everyday.toMutableList().apply { add(3, MainDestination.MAP) },
            mainDestinations(listOf("responder"), onRail = true),
        )
        assertEquals(MainDestination.entries.toList(), mainDestinations(listOf("shift_lead"), onRail = true))
    }

    @Test
    fun `a responder has only own lists, whoever manages the unit has both`() {
        assertEquals(listOf("mine"), destinationViews(MainDestination.EVENTS, listOf("responder")))
        assertEquals(listOf("mine", "events"), destinationViews(MainDestination.EVENTS, listOf("shift_lead")))
        assertEquals(listOf("mine", "events"), destinationViews(MainDestination.EVENTS, listOf("admin")))
        assertEquals(listOf("my_shifts", "shifts"), destinationViews(MainDestination.SHIFTS, listOf("admin")))
    }

    @Test
    fun `unit tools need a manager and management tools need an admin`() {
        val responder = views(listOf("responder"))
        assertTrue(responder.none { it in listOf("cockpit", "events", "shifts", "reports", "users", "fuel") })

        val lead = views(listOf("shift_lead", "responder"))
        assertTrue(lead.containsAll(listOf("cockpit", "reports")))
        assertTrue(lead.none { it in listOf("users", "lists", "fuel", "broadcast") })

        assertTrue(views(listOf("admin")).containsAll(listOf("cockpit", "reports", "users", "lists", "fuel", "broadcast")))
    }

    @Test
    fun `a user without a role still has today, contacts and more`() {
        assertEquals(
            listOf(MainDestination.TODAY, MainDestination.CONTACTS, MainDestination.MORE),
            mainDestinations(emptyList(), onRail = false),
        )
    }
}

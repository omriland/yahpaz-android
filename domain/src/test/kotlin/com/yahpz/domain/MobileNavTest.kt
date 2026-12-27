package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileNavTest {
    private fun views(roles: List<String>) = mobileNavEntries(roles).map { it.view }
    private fun places(role: String) = mainPlaces(listOf(role)).map { it.view to it.label }

    @Test
    fun `a volunteer opens on the home page`() {
        assertEquals(
            listOf("today" to "בית", "mine" to "האירועים שלי", "contacts" to "אנשי קשר"),
            places("responder"),
        )
    }

    @Test
    fun `whoever manages the unit opens on the cockpit and has no home page`() {
        listOf("shift_lead", "shift_manager", "admin", "super_admin").forEach { role ->
            assertEquals(
                listOf("cockpit" to "הקוקפיט", "events" to "אירועים", "mine" to "התיעוד שלי", "contacts" to "אנשי קשר"),
                places(role),
            )
            assertTrue("today" !in views(listOf(role)))
        }
    }

    @Test
    fun `a responder has only own lists, whoever manages the unit has both`() {
        assertTrue(views(listOf("responder")).containsAll(listOf("mine", "my_shifts")))
        assertTrue(views(listOf("shift_lead")).containsAll(listOf("mine", "events", "my_shifts", "shifts")))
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
    fun `a user without a role still has a home page and contacts`() {
        assertEquals(listOf("today", "contacts"), mainPlaces(emptyList()).map { it.view })
    }
}

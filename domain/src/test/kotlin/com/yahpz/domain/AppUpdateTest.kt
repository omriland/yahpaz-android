package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    @Test
    fun `force when current is below min`() {
        assertTrue(needsForceUpdate(1, 2))
        assertTrue(needsForceUpdate(2, 10))
    }

    @Test
    fun `allow when current meets or exceeds min`() {
        assertFalse(needsForceUpdate(2, 2))
        assertFalse(needsForceUpdate(3, 2))
    }

    @Test
    fun `optional when current meets min but is behind latest`() {
        assertTrue(needsOptionalUpdate(24, 24, 26))
        assertTrue(needsOptionalUpdate(25, 24, 26))
    }

    @Test
    fun `not optional when current is at latest or below min`() {
        assertFalse(needsOptionalUpdate(26, 24, 26))
        assertFalse(needsOptionalUpdate(27, 24, 26))
        assertFalse(needsOptionalUpdate(23, 24, 26))
    }

    @Test
    fun `download share follows the real size when it is known`() {
        assertEquals(0.25f, downloadShare(copied = 25, knownSize = 100, likelySize = 50), 0f)
        assertEquals(1f, downloadShare(copied = 100, knownSize = 100, likelySize = 50), 0f)
    }

    @Test
    fun `download share goes by the likely size when the real one is unknown, and stops before the end`() {
        assertEquals(0.5f, downloadShare(copied = 50, knownSize = null, likelySize = 100), 0f)
        assertEquals(0.95f, downloadShare(copied = 120, knownSize = null, likelySize = 100), 0f)
        assertEquals(0f, downloadShare(copied = 50, knownSize = null, likelySize = 0), 0f)
    }
}

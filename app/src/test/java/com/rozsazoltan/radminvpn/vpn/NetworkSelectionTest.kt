package com.rozsazoltan.radminvpn.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkSelectionTest {
    @Test
    fun selectsHighestScoreAndOnlyReportsSelectionChanges() {
        val selection = NetworkSelection<String>()
        assertNull(selection.current)

        assertTrue(selection.replace(mapOf("wifi" to 3, "cell" to 2)))
        assertEquals("wifi", selection.current)

        assertFalse(selection.replace(mapOf("wifi" to 3, "cell" to 0)))
        assertEquals("wifi", selection.current)
    }

    @Test
    fun reportsSwitchFallbackAndLoss() {
        val selection = NetworkSelection<String>()
        assertTrue(selection.replace(mapOf("wifi" to 3, "cell" to 2)))

        assertTrue(selection.replace(mapOf("wifi" to 1, "cell" to 2)))
        assertEquals("cell", selection.current)

        assertTrue(selection.replace(mapOf("wifi" to 1)))
        assertEquals("wifi", selection.current)

        assertTrue(selection.replace(emptyMap()))
        assertNull(selection.current)
        assertFalse(selection.replace(emptyMap()))
    }
}

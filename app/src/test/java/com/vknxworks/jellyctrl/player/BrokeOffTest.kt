package com.vknxworks.jellyctrl.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrokeOffTest {
    private val film = 2 * 60 * 60_000L

    @Test fun farBeforeTheEnd() {
        assertTrue(endsTooSoon(0, film))
        assertTrue(endsTooSoon(film / 2, film))
        assertTrue(endsTooSoon(film - 150_000, film))
        assertTrue(endsTooSoon(18_000, 60_000))
    }

    @Test fun theEndOrNearIt() {
        assertFalse(endsTooSoon(film, film))
        assertFalse(endsTooSoon(film + 2_000, film))
        // A length that is a little wrong in the file.
        assertFalse(endsTooSoon(film - 140_000, film))
        assertFalse(endsTooSoon(35_000, 60_000))
    }

    @Test fun noKnownLength() {
        assertFalse(endsTooSoon(0, 0))
        assertFalse(endsTooSoon(90_000, 0))
        assertFalse(endsTooSoon(90_000, -1))
    }
}

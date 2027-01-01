package com.vknxworks.jellyctrl.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayedOnTest {
    private fun PlayedOn.play(from: Long, to: Long, step: Long = 40): Boolean {
        var on = false
        for (ms in from..to step step) on = at(ms)
        return on
    }

    @Test fun playing() {
        val p = PlayedOn()
        assertFalse(p.play(60_000, 61_900))
        assertTrue(p.play(61_940, 62_100))
    }

    @Test fun aJumpIsNotPlaying() {
        val p = PlayedOn()
        assertFalse(p.at(10_000))
        assertFalse(p.at(3_000_000))
        assertFalse(p.at(3_000_000))
        assertFalse(p.play(3_000_000, 3_001_500))
        // Back again, and only then on.
        assertFalse(p.at(20_000))
        assertFalse(p.play(20_000, 21_500))
        assertTrue(p.play(21_500, 22_100))
    }

    @Test fun standingStill() {
        val p = PlayedOn()
        repeat(1_000) { assertFalse(p.at(5_000)) }
    }

    @Test fun startsAnew() {
        val p = PlayedOn()
        assertTrue(p.play(0, 5_000))
        p.reset()
        assertFalse(p.at(5_040))
        assertFalse(p.play(5_040, 6_900))
        assertTrue(p.play(6_940, 7_100))
    }

    @Test fun fast() {
        assertTrue(PlayedOn().play(0, 5_000, step = 500))
    }
}

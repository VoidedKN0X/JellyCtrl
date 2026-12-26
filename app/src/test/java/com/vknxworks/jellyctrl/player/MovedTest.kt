package com.vknxworks.jellyctrl.player

import com.vknxworks.jellyctrl.data.download.ProgressRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovedTest {
    private val hour = 3_600_000L

    @Test fun `paused here and watched elsewhere meanwhile, the other place stays`() {
        val m = Moved()
        assertEquals(20 * hour - 10_000, m.see("film", true, 590_000, 20 * hour - 10_000))
        // Paused at 20:00, closed at 22:00.
        assertEquals(20 * hour, m.see("film", false, 600_000, 20 * hour))
        val at = m.see("film", false, 600_000, 22 * hour)
        assertEquals(20 * hour, at)
        assertTrue(ProgressRules.newerThere(21 * hour, at))
        // A jump while paused is a new place, going on as well, and so is another film.
        assertEquals(23 * hour, m.see("film", false, 900_000, 23 * hour))
        assertEquals(24 * hour, m.see("film", true, 900_000, 24 * hour))
        assertEquals(25 * hour, m.see("other", false, 900_000, 25 * hour))
    }

    @Test fun `the place while playing is written once a minute`() {
        val e = EachMinute()
        val due = listOf("a" to 0L, "a" to 10_000L, "a" to 60_000L, "a" to 70_000L, "b" to 80_000L, "b" to 139_999L, "b" to 140_000L).map { (i, t) -> e.over(i, t) }
        assertEquals(listOf(false, false, true, false, false, false, true), due)
    }
}

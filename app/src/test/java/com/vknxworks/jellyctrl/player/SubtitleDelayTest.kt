package com.vknxworks.jellyctrl.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleDelayTest {
    @Test
    fun laterSubtitlesAreReadFromAnEarlierMoment() {
        // 2 s later: at 5.5 s of video the line of 3.5 s is on screen.
        assertEquals(3_500_000L, Media3Engine.shiftedPosition(5_500_000L, 2_000_000L))
    }

    @Test
    fun earlierSubtitlesAreReadFromALaterMoment() {
        assertEquals(6_000_000L, Media3Engine.shiftedPosition(5_500_000L, -500_000L))
    }

    @Test
    fun noDelayChangesNothing() {
        assertEquals(42L, Media3Engine.shiftedPosition(42L, 0L))
    }
}

package com.vknxworks.jellyctrl.ui.detail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchEggTest {
    @Test
    fun firesOnlyOnTheTenthWatchOfAFilm() {
        assertTrue(WatchEgg.fires("Movie", markingWatched = true, playCountBefore = 9))
        assertFalse(WatchEgg.fires("Movie", markingWatched = true, playCountBefore = 8))
        assertFalse(WatchEgg.fires("Movie", markingWatched = true, playCountBefore = 10))
        assertFalse(WatchEgg.fires("Movie", markingWatched = true, playCountBefore = 0))
    }

    @Test
    fun neverWhenUnmarkingOrNotAFilm() {
        assertFalse(WatchEgg.fires("Movie", markingWatched = false, playCountBefore = 9))
        assertFalse(WatchEgg.fires("Episode", markingWatched = true, playCountBefore = 9))
        assertFalse(WatchEgg.fires(null, markingWatched = true, playCountBefore = 9))
    }
}

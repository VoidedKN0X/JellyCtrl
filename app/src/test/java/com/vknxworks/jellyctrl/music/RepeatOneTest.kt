package com.vknxworks.jellyctrl.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Repeat one" goes off when something else is started, and only then. */
class RepeatOneTest {
    private val album = listOf("a", "b", "c")

    @Test fun anotherSongAlbumOrMixIsSomethingElse() {
        assertTrue(isSomethingElse("b", album, listOf("x"), 0))
        assertTrue(isSomethingElse("b", album, listOf("x", "y"), 1))
        // One song of the album by itself is another queue.
        assertTrue(isSomethingElse("b", album, listOf("c"), 0))
        // Stopped, or nothing played yet.
        assertTrue(isSomethingElse(null, emptyList(), album, 0))
    }

    @Test fun theSameSongAgainOrAnotherOneOfTheSameQueueIsNot() {
        assertFalse(isSomethingElse("b", album, listOf("b"), 0))
        assertFalse(isSomethingElse("b", album, listOf("x", "b"), 1))
        assertFalse(isSomethingElse("b", album, album, 2))
    }
}

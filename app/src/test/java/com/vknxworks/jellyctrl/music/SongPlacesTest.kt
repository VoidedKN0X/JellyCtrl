package com.vknxworks.jellyctrl.music

import com.vknxworks.jellyctrl.data.api.msToTicks
import com.vknxworks.jellyctrl.data.download.PendingProgress
import com.vknxworks.jellyctrl.data.download.ProgressRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongPlacesTest {
    private val places = SongPlaces()

    @Test fun `a song that was skipped is left where it was`() {
        places.length("one", 30_000)
        places.left("one", 14_000, ended = false)
        val p = places.take("one")!!
        assertEquals(14_000L, p.ms)
        assertEquals(30_000L, p.lengthMs)
        assertNull(places.take("one"))
    }

    @Test fun `heard to the end without a server counts as played`() {
        places.length("one", 30_000)
        places.left("one", 30_000, ended = true)
        val p = places.take("one")!!
        val kept = PendingProgress("a", "one", p.ms.msToTicks(), p.lengthMs?.msToTicks(), 1)
        assertTrue(ProgressRules.toUpdate(kept)!!.played)
        assertTrue(SongPlaces.keep("Audio", kept))
    }

    @Test fun `to the end, also when its length was never told`() {
        places.length("one", null)
        places.left("one", 30_000, ended = true)
        assertEquals(30_000L, places.take("one")!!.lengthMs)
    }

    @Test fun `the length of another song isn't used`() {
        places.length("one", 30_000)
        places.left("two", 5_000, ended = false)
        assertNull(places.take("two")!!.lengthMs)
    }

    @Test fun `a jump inside a song isn't the place it is left at`() {
        places.left("one", 3_000, ended = false)
        places.forget()
        assertNull(places.take("one"))
        places.left("two", 3_000, ended = false)
        assertNull(places.take("one"))
    }

    @Test fun `half a song is not kept, half an audio book is`() {
        val half = PendingProgress("a", "one", 15_000L.msToTicks(), 30_000L.msToTicks(), 1)
        assertFalse(SongPlaces.keep("Audio", half))
        assertTrue(SongPlaces.keep("AudioBook", half))
    }
}

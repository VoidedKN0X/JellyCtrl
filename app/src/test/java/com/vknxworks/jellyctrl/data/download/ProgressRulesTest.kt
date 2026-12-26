package com.vknxworks.jellyctrl.data.download

import com.vknxworks.jellyctrl.data.api.BaseItemDto
import com.vknxworks.jellyctrl.data.api.UserItemData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressRulesTest {
    private val hour = 36_000_000_000L // ticks

    private fun p(pos: Long, at: Long = 1, item: String = "i1", account: String = "a1", runtime: Long? = hour) =
        PendingProgress(account, item, pos, runtime, at)

    @Test fun nearTheEndCountsAsWatched() {
        assertEquals(UserDataUpdate(0, played = true), ProgressRules.toUpdate(p(hour * 90 / 100)))
        assertEquals(UserDataUpdate(0, played = true), ProgressRules.toUpdate(p(hour)))
    }

    @Test fun middleIsAResumePoint() {
        assertEquals(UserDataUpdate(hour / 2, played = false), ProgressRules.toUpdate(p(hour / 2)))
    }

    @Test fun barelyStartedSendsNothing() {
        assertNull(ProgressRules.toUpdate(p(hour * 4 / 100)))
    }

    @Test fun unknownLengthSendsThePosition() {
        assertEquals(UserDataUpdate(123, played = false), ProgressRules.toUpdate(p(123, runtime = null)))
        assertEquals(UserDataUpdate(0, played = false), ProgressRules.toUpdate(p(-5, runtime = 0)))
    }

    @Test fun mergeKeepsTheLatestPerAccountAndItem() {
        var list = emptyList<PendingProgress>()
        list = ProgressRules.merge(list, p(10, at = 1))
        list = ProgressRules.merge(list, p(20, at = 3))
        list = ProgressRules.merge(list, p(15, at = 2)) // older: ignored
        list = ProgressRules.merge(list, p(5, at = 1, item = "i2"))
        list = ProgressRules.merge(list, p(7, at = 1, account = "a2"))
        assertEquals(3, list.size)
        assertEquals(20L, list.first { it.itemId == "i1" && it.accountKey == "a1" }.positionTicks)
    }

    private fun item(at: String? = null, place: Long = 5) = BaseItemDto(id = "i1", userData = UserItemData(playbackPositionTicks = place, isFavorite = true, lastPlayedDate = at))

    @Test fun startsAtTheNewestPlace() {
        val tenPast = 600_000L // 1970-01-01T00:10:00Z
        val kept = p(hour / 2, at = tenPast)
        assertEquals(hour / 2, ProgressRules.at(item(), kept).userData!!.playbackPositionTicks)
        assertEquals(hour / 2, ProgressRules.at(item("1970-01-01T00:09:59.1234567Z"), kept).userData!!.playbackPositionTicks)
        // Watched further on another phone since then.
        assertEquals(5L, ProgressRules.at(item("1970-01-01T00:10:00.0000000Z"), kept).userData!!.playbackPositionTicks)
        assertEquals(5L, ProgressRules.at(item("1970-01-01T00:20:00Z"), kept).userData!!.playbackPositionTicks)
        assertEquals(5L, ProgressRules.at(item(), null).userData!!.playbackPositionTicks)
        // Two in a row: the later one holds, whichever comes first.
        val later = p(hour / 3, at = tenPast + 1)
        assertEquals(hour / 3, ProgressRules.at(ProgressRules.at(item(), kept), later).userData!!.playbackPositionTicks)
        assertEquals(hour / 3, ProgressRules.at(ProgressRules.at(item(), later), kept).userData!!.playbackPositionTicks)
    }

    @Test fun watchedToTheEndOrBarelyStartedBeginsAgain() {
        val seen = ProgressRules.at(item(), p(hour * 95 / 100, at = 9)).userData!!
        assertEquals(0L, seen.playbackPositionTicks)
        assertEquals(true, seen.played)
        assertEquals(true, seen.isFavorite)
        val started = ProgressRules.at(item(), p(hour / 100, at = 9)).userData!!
        assertEquals(0L, started.playbackPositionTicks)
        assertEquals(false, started.played)
    }

    @Test fun aMinuteOfDifferenceBetweenTheClocksDoesntCount() {
        assertFalse(ProgressRules.newerThere(60_000, 50_000))
        assertTrue(ProgressRules.newerThere(200_000, 50_000))
        assertFalse(ProgressRules.newerThere(0, 50_000))
    }

    @Test fun markedByHandIsNewerThanAnOlderPlace() {
        val json = """{"Id":"ab-cd","SeriesId":"s1","SeasonId":"t1","AlbumId":"l1","UserData":{"PlaybackPositionTicks":5}}"""
        val e = DownloadEntry("ab-cd", "a", "film", "Episode", itemJson = json, fileName = "x.mkv", lastPlace = p(hour / 2, at = 40_000, item = "ab-cd"))
        for (id in listOf("abcd", "s1", "t1", "l1")) assertTrue(id, e.isPartOf(id))
        assertFalse(e.isPartOf("s2"))
        fun DownloadEntry.shown() = ProgressRules.at(item, lastPlace).userData!!
        assertEquals(hour / 2, e.shown().playbackPositionTicks)
        val watched = e.marked(true, 50_000)
        assertTrue(watched.shown().played)
        assertEquals(0L, watched.shown().playbackPositionTicks)
        val not = watched.marked(false, 60_000)
        assertFalse(not.shown().played)
        assertEquals("s1", not.item.seriesId)
        // Watched again after that: that place counts.
        assertEquals(hour / 4, not.copy(lastPlace = p(hour / 4, at = 70_000, item = "ab-cd")).shown().playbackPositionTicks)
        // Details that can't be read stay as they are.
        assertEquals("{", e.copy(itemJson = "{").marked(true, 50_000).itemJson)
    }
}

package com.vknxworks.jellyctrl.data.download

import org.junit.Assert.assertEquals
import org.junit.Test

/** What was set aside joins what was saved since. */
class JoinTest {
    @Test fun theLatestPositionCounts() {
        fun p(item: String, ticks: Long, at: Long) = PendingProgress("k", item, ticks, null, at)
        val all = ProgressRules.together(now = listOf(p("a", 50, 20), p("b", 5, 1)), older = listOf(p("a", 10, 10), p("b", 9, 9), p("c", 3, 3)))
        assertEquals(mapOf("a" to 50L, "b" to 9L, "c" to 3L), all.associate { it.itemId to it.positionTicks })
        assertEquals(3, all.size)
    }
}

package com.vknxworks.jellyctrl.player

/**
 * When a film or song last went on. While it's paused that time stands still: a film paused here, watched to its end on
 * another device and closed here later must not count as the newest.
 */
class Moved {
    private var id: String? = null
    private var placeMs = 0L
    private var at = 0L

    /** How it is at [now]; gives when it last went on. A jump while paused counts as well. */
    fun see(id: String, playing: Boolean, placeMs: Long, now: Long): Long {
        if (playing || this.id != id || kotlin.math.abs(placeMs - this.placeMs) > 1000) {
            this.id = id
            this.placeMs = placeMs
            at = now
        }
        return at
    }
}

/** While something plays: whether a minute is over since the last time, or since it started. */
class EachMinute {
    private var id: String? = null
    private var last = 0L

    @Synchronized fun over(id: String, at: Long): Boolean {
        val due = this.id == id && at - last >= 60_000
        if (due || this.id != id) {
            this.id = id
            last = at
        }
        return due
    }
}

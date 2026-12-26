package com.vknxworks.jellyctrl.music

import com.vknxworks.jellyctrl.data.download.PendingProgress
import com.vknxworks.jellyctrl.data.download.ProgressRules

/**
 * Where a song was left. When the player says that it went to the next one, its own place and length are already those of
 * the next one. The jump away from a song, which it tells just before, still has the old place: that one is remembered here
 * until "stopped" is reported.
 */
class SongPlaces {
    class Place(val ms: Long, val lengthMs: Long?)

    private var id: String? = null
    private var place: Place? = null
    private var lengthOf: Pair<String, Long>? = null

    /** The song that plays now is this long; null while that isn't known yet. */
    fun length(id: String, ms: Long?) {
        if (ms != null && ms > 0) lengthOf = id to ms
    }

    /** The player jumped away from [ms] in song [id]; [ended] when it had played to its end. */
    fun left(id: String?, ms: Long, ended: Boolean) {
        this.id = id
        place = id?.let { Place(ms.coerceAtLeast(0), lengthOf?.takeIf { l -> l.first == id }?.second ?: ms.takeIf { ended && it > 0 }) }
    }

    /** Where song [id] was left, once; null when the player is still in it. */
    fun take(id: String): Place? = place.takeIf { this.id == id }.also { forget() }

    /** The jump was inside a song. */
    fun forget() {
        id = null
        place = null
    }

    companion object {
        /**
         * Whether the place of a downloaded [type] is kept for when there is a connection again. A song has no place to go on
         * from, as on the server: only that it was heard to the end counts, and playing it again doesn't take that back.
         */
        fun keep(type: String?, place: PendingProgress): Boolean = type != "Audio" || ProgressRules.toUpdate(place)?.played == true
    }
}

package com.vknxworks.jellyctrl.ui.detail

/**
 * The "10th time" easter egg on a film's page. Decided only from data the page already has (the film's own play
 * count from the server's item data), so marking a film as watched never makes an extra request for it.
 */
internal object WatchEgg {
    const val MILESTONE = 10

    /**
     * True when this tap marks a film as watched and that makes it the [MILESTONE]th time: Jellyfin adds one to a
     * film's play count each time it is marked as watched or played to the end. [playCountBefore] is the count
     * shown on the page before the tap.
     */
    fun fires(type: String?, markingWatched: Boolean, playCountBefore: Int): Boolean =
        markingWatched && type == "Movie" && playCountBefore + 1 == MILESTONE
}

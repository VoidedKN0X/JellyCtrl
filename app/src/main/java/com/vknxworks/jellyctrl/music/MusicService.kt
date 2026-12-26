package com.vknxworks.jellyctrl.music

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.vknxworks.jellyctrl.MainActivity
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.ProgressReport
import com.vknxworks.jellyctrl.data.api.msToTicks
import com.vknxworks.jellyctrl.data.api.reportProgress
import com.vknxworks.jellyctrl.data.api.reportStart
import com.vknxworks.jellyctrl.data.api.reportStopped
import com.vknxworks.jellyctrl.data.download.PendingProgress
import com.vknxworks.jellyctrl.player.Moved
import com.vknxworks.jellyctrl.player.PlayReports
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Background music playback with a media notification, lock-screen and Bluetooth controls. */
class MusicService : MediaSessionService() {

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var reportedItemId: String? = null
    private val places = SongPlaces()
    private val moved = Moved()

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // No playback metrics handed to Android's media metrics service: JellyCtrl is telemetry-free.
            .setUsePlatformDiagnostics(false)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, OkHttpDataSource.Factory(container.http))))
            .build()

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(openApp).build()

        player.addListener(object : Player.Listener {
            // Told before the transition below, with the place in the song that ends.
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                places.left(oldPosition.mediaItem?.mediaId, oldPosition.positionMs, reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                stopReport(player)
                if (mediaItem != null) startReport(player, mediaItem)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                progress(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) stopReport(player)
            }

            override fun onEvents(player: Player, events: Player.Events) {
                places.forget()
                player.currentMediaItem?.mediaId?.let { places.length(it, player.duration) }
                updateRunning(player)
            }
        })

        scope.launch {
            while (isActive) {
                delay(10_000)
                if (player.isPlaying) progress(player)
            }
        }
    }

    private fun report(
        kind: PlayReports.Kind,
        player: Player,
        itemId: String,
        block: suspend com.vknxworks.jellyctrl.data.api.JellyfinClient.(ProgressReport) -> Unit,
    ) {
        val active = container.sessions.active.value ?: return
        val client = active.client
        val left = if (kind == PlayReports.Kind.STOP) places.take(itemId) else null
        val placeMs = (left?.ms ?: player.currentPosition).coerceAtLeast(0)
        // A song that gave way to the next one played until now.
        val at = moved.see(itemId, left != null || player.isPlaying, placeMs, System.currentTimeMillis())
        val r = ProgressReport(
            itemId = itemId,
            mediaSourceId = itemId,
            playSessionId = null,
            positionTicks = placeMs.msToTicks(),
            isPaused = !player.isPlaying,
            playMethod = "DirectPlay",
            audioStreamIndex = null,
            subtitleStreamIndex = null,
        )
        val runtimeTicks = (if (left != null) left.lengthMs else player.duration.takeIf { it > 0 })?.msToTicks()
        container.playReports.send(kind, itemId, failed = {
            // A downloaded song played offline: that it was heard to the end is sent once online again.
            val entry = container.downloads.find(itemId)
            if (entry?.status == com.vknxworks.jellyctrl.data.download.DownloadStatus.DONE) {
                val place = PendingProgress(entry.accountKey, itemId, r.positionTicks, runtimeTicks ?: entry.item.runTimeTicks, at)
                if (SongPlaces.keep(entry.type, place)) container.offlineProgress.record(place.accountKey, itemId, place.positionTicks, place.runtimeTicks, at)
            }
        }) {
            client.block(r)
            // "Started" isn't a place yet.
            if (kind != PlayReports.Kind.START) container.offlineProgress.arrived(container.downloads.find(itemId)?.accountKey ?: active.account.key, itemId, at)
        }
    }

    private fun startReport(player: Player, item: MediaItem) {
        val id = item.mediaId.takeIf { it.isNotBlank() } ?: return
        reportedItemId = id
        report(PlayReports.Kind.START, player, id) { reportStart(it) }
    }

    private fun progress(player: Player) {
        // The queue has ended, and "stopped" was told: it mustn't look started again.
        if (reportedItemId == null && (player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE)) return
        val id = reportedItemId ?: player.currentMediaItem?.mediaId?.also { startReport(player, player.currentMediaItem!!) } ?: return
        report(PlayReports.Kind.PROGRESS, player, id) { reportProgress(it) }
    }

    private fun stopReport(player: Player) {
        val id = reportedItemId ?: return
        reportedItemId = null
        report(PlayReports.Kind.STOP, player, id) { reportStopped(it) }
    }

    /**
     * Only hand the session to this app, controllers the platform marks as trusted (apps holding
     * MEDIA_CONTENT_CONTROL or notification access) and apps built into the phone's firmware
     * (system UI, Bluetooth, car and voice controls). Any other app that binds to the exported
     * service is refused.
     */
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        session?.takeIf { isAllowedController(controllerInfo) }

    private fun isAllowedController(info: MediaSession.ControllerInfo): Boolean {
        val pkg = info.packageName
        val uid = info.uid
        if (uid == android.os.Process.myUid()) return true
        if (info.isTrusted) return true
        if (uid == android.os.Process.SYSTEM_UID) return true
        // The package name is reported by the caller itself, so check it against the binder UID
        // before trusting it as a built-in app.
        val pkgVerified = uid >= 0 && packageManager.getPackagesForUid(uid)?.contains(pkg) == true
        return pkgVerified && isSystemApp(pkg)
    }

    private fun isSystemApp(pkg: String): Boolean = runCatching {
        val ai = packageManager.getApplicationInfo(pkg, 0)
        ai.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(false)

    /**
     * JellyCtrl swiped away from Recents: music that's playing carries on; otherwise the service stops, and its
     * notification goes with it. Since Media3 1.6 a paused service stays in the foreground for a while and the
     * app's own connection keeps it bound, so it has to be stopped and its session released here, or it lingers
     * and Android can end it with a crash.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        val keep = player != null && player.playWhenReady && player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED &&
            // Only while the service is in the foreground: one that isn't must stop.
            isPlaybackOngoing()
        if (keep) return
        runCatching { pauseAllPlayersAndStopSelf() }.onFailure { stopSelf() }
        releaseSession()
    }

    private fun releaseSession() {
        val s = session ?: return
        session = null
        // The progress timer stops first, so nothing touches the player once it's released.
        scope.cancel()
        runCatching { stopReport(s.player) }
        runCatching { s.player.release() }
        runCatching { s.release() }
    }

    override fun onDestroy() {
        releaseSession()
        if (running) {
            running = false
            runningFlow.value = false
            // With the app locked, the sign-in was only kept in memory for playback.
            container.sessions.mediaStopped()
        }
        super.onDestroy()
    }

    /** Music is playing or paused with a queue (its notification is up): that keeps the sign-in while locked. */
    private fun updateRunning(player: Player) {
        val now = player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
        if (now == running) return
        running = now
        runningFlow.value = now
        if (!now) container.sessions.mediaStopped()
    }

    companion object {
        /** Music is playing or paused with a queue: it keeps the sign-in in memory while the app is locked. */
        @Volatile var running = false
            private set

        /** [running] as a flow, for what follows it (the live connection to the server stays open while music runs). */
        val runningFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
    }
}

package com.vknxworks.jellyctrl.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.ApiException
import com.vknxworks.jellyctrl.data.api.BaseItemDto
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.UserItemData
import com.vknxworks.jellyctrl.data.api.item
import com.vknxworks.jellyctrl.data.api.PlainJson
import com.vknxworks.jellyctrl.data.crypto.DataKeyStore
import com.vknxworks.jellyctrl.data.crypto.Kept
import com.vknxworks.jellyctrl.data.crypto.KeptFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap

/** Where a download watched offline got to, waiting to be sent to the server. */
@Serializable
data class PendingProgress(
    val accountKey: String,
    val itemId: String,
    val positionTicks: Long,
    val runtimeTicks: Long? = null,
    /** When it was watched, ms since 1970. */
    val at: Long,
    /** A song that was heard to its end. That holds, whatever is played later: it has no place that a newer one replaces. */
    val heard: Boolean = false,
)

/** What to tell the server for a [PendingProgress]: a resume position, or "watched". */
data class UserDataUpdate(val positionTicks: Long, val played: Boolean)

/** Jellyfin's own resume rules, so offline viewing ends up the same as watching online. */
object ProgressRules {
    /** Jellyfin's defaults: under 5 % isn't a resume point, from 90 % on it counts as watched. */
    const val MIN_RESUME_PCT = 5
    const val MAX_RESUME_PCT = 90

    /** The update to send, or null when there's nothing worth sending (just started). */
    fun toUpdate(p: PendingProgress): UserDataUpdate? {
        val runtime = p.runtimeTicks?.takeIf { it > 0 } ?: return UserDataUpdate(p.positionTicks.coerceAtLeast(0), played = false)
        val pct = p.positionTicks * 100.0 / runtime
        return when {
            pct >= MAX_RESUME_PCT -> UserDataUpdate(0, played = true)
            pct < MIN_RESUME_PCT -> null
            else -> UserDataUpdate(p.positionTicks, played = false)
        }
    }

    /** When the server last heard of playing it, ms since 1970; 0 when it doesn't say. */
    fun playedAt(ud: UserItemData?): Long = ud?.lastPlayedDate?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

    /**
     * The server heard of playing it after the place that was watched at [here]. Its clock and the phone's may differ a
     * little: a minute doesn't count.
     */
    fun newerThere(there: Long, here: Long): Boolean = there > here + 60_000

    /**
     * [item] with [place] as where it was left: when that was watched after what the item itself knows. Under 5 % and "watched"
     * both start at the beginning, as on the server.
     */
    fun at(item: BaseItemDto, place: PendingProgress?): BaseItemDto {
        val ud = item.userData ?: UserItemData()
        if (place == null || place.at <= playedAt(ud)) return item
        val update = toUpdate(place)
        val runtime = place.runtimeTicks?.takeIf { it > 0 }
        val ticks = update?.positionTicks ?: 0L
        return item.copy(
            userData = ud.copy(
                playbackPositionTicks = ticks, played = ud.played || update?.played == true,
                playedPercentage = if (ticks > 0 && runtime != null) ticks * 100.0 / runtime else null,
                lastPlayedDate = Instant.ofEpochMilli(place.at).toString(),
            ),
        )
    }

    /** Adds [new] to [list]: only the latest per account and item is kept. */
    fun merge(list: List<PendingProgress>, new: PendingProgress): List<PendingProgress> {
        val old = list.firstOrNull { it.accountKey == new.accountKey && it.itemId == new.itemId }
        if (old != null && old.at > new.at) return list
        return list.filterNot { it.accountKey == new.accountKey && it.itemId == new.itemId } + new
    }

    /** [now] and what an [older] copy has besides it: only the latest per account and item. */
    fun together(now: List<PendingProgress>, older: List<PendingProgress>): List<PendingProgress> =
        now.fold(older) { all, p -> merge(all, p) }.takeLast(MAX_PENDING)

    /** At most this many waiting updates are kept (the oldest go first). */
    const val MAX_PENDING = 500
}

/**
 * Playback of downloads while offline: positions and "watched" are kept on the phone and sent to
 * Jellyfin by [ProgressSyncWorker] as soon as there's a connection.
 */
class OfflineProgressStore(dir: File, private val scope: CoroutineScope, keys: DataKeyStore, private val scheduleSync: () -> Unit) {
    /** Runs a report when it's its turn, between those of the players (see [com.vknxworks.jellyctrl.player.PlayReports.turn]). */
    var inLine: suspend (suspend () -> Unit) -> Unit = { it() }

    /** Whether places of this account are kept at all: not when it has signed out. */
    var mayKeep: suspend (String) -> Boolean = { true }

    /** The server got this place from [flush]. */
    var onSent: suspend (PendingProgress) -> Unit = {}

    /** The place of [itemId] that still waits to be sent. */
    fun waiting(accountKey: String, itemId: String): PendingProgress? = _pending.value.firstOrNull { it.accountKey == accountKey && it.itemId == itemId }

    private val _pending = MutableStateFlow<List<PendingProgress>>(emptyList())
    val pending: StateFlow<List<PendingProgress>> = _pending.asStateFlow()

    /**
     * Encrypted at rest with the app's data key; one from before encryption is still read. When it can't be opened it stays
     * as it is, and what is watched meanwhile joins it once it opens.
     */
    private val kept = Kept(
        KeptFile(
            dir, "offline-progress.json", keys, emptyList(),
            { PlainJson.decodeFromString(ListSerializer(PendingProgress.serializer()), it) },
            { PlainJson.encodeToString(ListSerializer(PendingProgress.serializer()), it) }, ProgressRules::together,
        ),
        emptyList(), keys, scope, onChange = { _pending.value = it }, goOn = true,
    )

    /** The saved file is encrypted and can't be opened: it's kept as it is and nothing is written over it. */
    val unreadable: StateFlow<Boolean> = kept.unreadable
    val mayStartEmpty: StateFlow<Boolean> = kept.mayStartEmpty

    /** "Try again" after [unreadable]: reads the file once more. */
    fun reload() = kept.retry()

    /** "Start empty" after [unreadable]: the file is kept under another name, not deleted. */
    suspend fun startEmpty(): Boolean = kept.startEmpty()

    /** When the newest place the server got in this run was watched, per account and item. */
    private val arrived = ConcurrentHashMap<Pair<String, String>, Long>()

    /** When an item was last marked by hand in this run, per account and item. */
    private val byHand = ConcurrentHashMap<Pair<String, String>, Long>()

    init {
        kept.start()
        scope.launch {
            // Also when it only opens later.
            _pending.first { it.isNotEmpty() }
            scheduleSync()
        }
    }

    private fun known(p: PendingProgress) = ((if (p.heard) byHand else arrived)[p.accountKey to p.itemId] ?: Long.MIN_VALUE) >= p.at

    /** Keeps a place that didn't reach the server, watched at [at]; not when the server has got a newer one meanwhile. */
    fun record(accountKey: String, itemId: String, positionTicks: Long, runtimeTicks: Long?, at: Long, heard: Boolean = false) {
        val p = PendingProgress(accountKey, itemId, positionTicks, runtimeTicks, at, heard)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // Signed out meanwhile: nothing is kept for that account any more.
            if (!mayKeep(accountKey)) return@launch
            kept.post { if (known(p)) it else ProgressRules.merge(it, p).takeLast(ProgressRules.MAX_PENDING) }
            scheduleSync()
        }
    }

    /**
     * The server got a place that was watched at [at], or what was marked [hand]: an older one that still waits here must
     * not go over it.
     */
    fun arrived(accountKey: String, itemId: String, at: Long, hand: Boolean = false) {
        if (hand) byHand.merge(accountKey to itemId, at, ::maxOf)
        arrived.merge(accountKey to itemId, at, ::maxOf)
        // Only written when there is something to drop; what slips past this is dropped in [flush].
        if (_pending.value.any(::known)) kept.post { list -> list.filterNot(::known) }
    }

    /** Sends everything waiting for [accountKey] with [client]. Returns false when something has to be tried again later. */
    suspend fun flush(accountKey: String, client: JellyfinClient): Boolean = flush(accountKey, { ProgressRules.playedAt(client.item(it).userData) }) { p, update ->
        client.postUnit(
            "UserItems/${p.itemId}/UserData",
            mapOf("userId" to client.requireUserId()),
            buildJsonObject {
                put("PlaybackPositionTicks", update.positionTicks)
                if (update.played) put("Played", true)
                put("LastPlayedDate", Instant.ofEpochMilli(p.at).toString())
            },
        )
    }

    /** [playedAt]: when the server last heard of playing an item. */
    internal suspend fun flush(accountKey: String, playedAt: suspend (String) -> Long = { 0L }, send: suspend (PendingProgress, UserDataUpdate) -> Unit): Boolean {
        kept.ready.first { it }
        var ok = true
        _pending.value.filter { it.accountKey == accountKey }.forEach { p ->
            val sent = try {
                inLine {
                    // Looked at when it's its turn: a newer place may have arrived meanwhile.
                    val update = if (known(p)) null else ProgressRules.toUpdate(p)
                    // Watched later on another device: that one holds, and this one is dropped.
                    val there = if (update != null) playedAt(p.itemId) else 0L
                    if (update != null && (p.heard || !ProgressRules.newerThere(there, p.at))) {
                        // Played again since: when that was stays as the server has it.
                        send(if (p.heard && there > p.at) p.copy(at = there) else p, update)
                        arrived(p.accountKey, p.itemId, p.at)
                        onSent(p)
                    }
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // The item is gone from the server, or this account can't change it: nothing more to do.
                // A page of something in between says nothing about the item: it waits for Jellyfin itself.
                !e.page && (e.code == 400 || e.code == 403 || e.code == 404)
            } catch (e: Exception) {
                false
            }
            if (sent) kept.change(save = false) { list -> list.filterNot { it.accountKey == p.accountKey && it.itemId == p.itemId && it.at == p.at } }
            else ok = false
        }
        kept.flush()
        return ok
    }

    /** Accounts with something waiting. */
    suspend fun accounts(): Set<String> {
        kept.ready.first { it }
        return _pending.value.map { it.accountKey }.toSet()
    }

    /** Signing out of [accountKey]. */
    fun forget(accountKey: String) = kept.post { list -> list.filterNot { it.accountKey == accountKey } }
}

/** Sends the positions of downloads watched offline once the phone is online. */
class ProgressSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        // The settings can't be read, and the accounts with them: nothing is known of them now.
        if (!c.sessions.loadedOrNot()) return Result.retry()
        var retry = false
        for (key in c.offlineProgress.accounts()) {
            val account = c.sessions.accounts.value.firstOrNull { it.key == key }
            if (account == null) {
                // Not when a list of accounts was set aside: this one may be in it, and come back when you sign in again.
                if (!c.sessions.mayMissSome() && !c.settings.hasAside()) c.offlineProgress.forget(key)
                continue
            }
            // The app lock keeps the sign-in sealed until you unlock, or the phone can't open it now: try again later.
            if (c.sessions.isSealedNow(account)) { retry = true; continue }
            val client = c.sessions.clientFor(account) ?: continue
            if (!c.offlineProgress.flush(key, client)) retry = true
        }
        return if (retry && runAttemptCount < 20) Result.retry() else Result.success()
    }

    companion object {
        const val NAME = "jellyctrl-progress-sync"
        const val TAG = "jellyctrl-progress-sync"

        fun schedule(context: Context) {
            val req = OneTimeWorkRequestBuilder<ProgressSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, req)
        }
    }
}

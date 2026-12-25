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
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.PlainJson
import com.vknxworks.jellyctrl.data.crypto.DataKeyStore
import com.vknxworks.jellyctrl.data.crypto.Kept
import com.vknxworks.jellyctrl.data.crypto.KeptFile
import kotlinx.coroutines.CoroutineScope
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
class OfflineProgressStore(dir: File, scope: CoroutineScope, keys: DataKeyStore, private val scheduleSync: () -> Unit) {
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

    init {
        kept.start()
        scope.launch {
            // Also when it only opens later.
            _pending.first { it.isNotEmpty() }
            scheduleSync()
        }
    }

    /** "Try again" after [unreadable]: reads the file once more. */
    fun reload() = kept.retry()

    /** "Start empty" after [unreadable]: the file is kept under another name, not deleted. */
    suspend fun startEmpty(): Boolean = kept.startEmpty()

    /** When the newest place the server got in this run was watched, per account and item. */
    private val arrived = ConcurrentHashMap<Pair<String, String>, Long>()

    private fun known(p: PendingProgress) = (arrived[p.accountKey to p.itemId] ?: Long.MIN_VALUE) >= p.at

    /** Keeps a place that didn't reach the server, watched at [at]; not when the server has got a newer one meanwhile. */
    fun record(accountKey: String, itemId: String, positionTicks: Long, runtimeTicks: Long?, at: Long) {
        val p = PendingProgress(accountKey, itemId, positionTicks, runtimeTicks, at)
        kept.post { if (known(p)) it else ProgressRules.merge(it, p).takeLast(ProgressRules.MAX_PENDING) }
        scheduleSync()
    }

    /** The server got a place that was watched at [at]: an older one that still waits here must not go over it. */
    fun arrived(accountKey: String, itemId: String, at: Long) {
        arrived.merge(accountKey to itemId, at, ::maxOf)
        // Only written when there is something to drop; what slips past this is dropped in [flush].
        if (_pending.value.any(::known)) kept.post { list -> list.filterNot(::known) }
    }

    /** Sends everything waiting for [accountKey] with [client]. Returns false when something has to be tried again later. */
    suspend fun flush(accountKey: String, client: JellyfinClient): Boolean {
        kept.ready.first { it }
        var ok = true
        _pending.value.filter { it.accountKey == accountKey }.forEach { p ->
            val update = if (known(p)) null else ProgressRules.toUpdate(p)
            val sent = if (update == null) true else try {
                client.postUnit(
                    "UserItems/${p.itemId}/UserData",
                    mapOf("userId" to client.requireUserId()),
                    buildJsonObject {
                        put("PlaybackPositionTicks", update.positionTicks)
                        if (update.played) put("Played", true)
                        put("LastPlayedDate", Instant.ofEpochMilli(p.at).toString())
                    },
                )
                true
            } catch (e: ApiException) {
                // The item is gone from the server, or this account can't change it: nothing more to do.
                e.code == 400 || e.code == 403 || e.code == 404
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

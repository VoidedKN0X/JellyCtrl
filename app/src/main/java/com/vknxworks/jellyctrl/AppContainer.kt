package com.vknxworks.jellyctrl

import com.vknxworks.jellyctrl.data.lock.SealNow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import com.vknxworks.jellyctrl.data.api.setPlayed
import com.vknxworks.jellyctrl.data.api.BaseItemDto
import com.vknxworks.jellyctrl.data.download.ProgressRules
import com.vknxworks.jellyctrl.ui.components.friendlyMessage
import android.widget.Toast
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.ServerAuthInterceptor
import com.vknxworks.jellyctrl.data.api.postCapabilities
import com.vknxworks.jellyctrl.data.auth.SessionManager
import com.vknxworks.jellyctrl.data.crypto.DataKeyStore
import com.vknxworks.jellyctrl.data.crypto.KeystoreWrapper
import com.vknxworks.jellyctrl.data.download.DownloadRepository
import com.vknxworks.jellyctrl.data.lock.LockReset
import com.vknxworks.jellyctrl.data.lock.LockVault
import com.vknxworks.jellyctrl.data.settings.SettingsRepository
import com.vknxworks.jellyctrl.music.MusicController
import com.vknxworks.jellyctrl.music.MusicService
import com.vknxworks.jellyctrl.player.PlayerActivity
import com.vknxworks.jellyctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Made first on purpose: it starts reading the settings file on a background thread straight away, so that
     * read runs while the main thread builds the HTTP client below, and [lockAtStart] (which still waits for
     * the stored settings, so nothing sees defaults) usually has nothing left to wait for.
     */
    val settings = SettingsRepository(context, appScope)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "JellyCtrl/${BuildConfig.VERSION_NAME} (Android)")
                    .build()
            )
        }
        // Media, image and trickplay requests to the signed-in server get the token as a header, never in the URL.
        // (runCatching: a request can start while this container is still being constructed.)
        .addInterceptor(
            ServerAuthInterceptor(
                { runCatching { sessions.active.value?.client }.getOrNull() },
                { url -> runCatching { sessions.isCleartextAllowed(url) }.getOrDefault(false) },
            )
        )
        // The same rules on every redirect hop (images, video, downloads and sign-in all use this client).
        .addNetworkInterceptor(
            com.vknxworks.jellyctrl.data.api.CredentialRedirectGuard { url -> runCatching { sessions.isCleartextAllowed(url) }.getOrDefault(false) }
        )
        .build()

    /** The app lock's PIN, fingerprint key and the key that seals the saved sign-ins while locked. */
    val vault = LockVault(context, "jellyctrl")

    /** Whether a sign-in that is saved now is sealed with the lock. Not while the lock is being turned off. */
    private val sealNow = SealNow { vault.enabled }

    /**
     * Whether there is still a lock from before the PIN. While the settings can't be read that isn't known, and nothing is
     * shown until it is ([SettingsRepository.stored]). Read once, synchronously, so the app never shows unlocked for a
     * moment at start.
     */
    val lockAtStart: Boolean = vault.enabled || runBlocking { runCatching { settings.current().appLock }.getOrDefault(false) }

    val sessions = SessionManager(context, settings, http, vault, { sealNow() }, appScope)

    /**
     * The key that encrypts the app's own files at rest (the download list and the offline positions). Making
     * this reads nothing: the Keystore is first asked on a background thread, when those files are loaded.
     */
    val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("jellyctrl_data_at_rest"))
    val downloads = DownloadRepository(context, appScope, dataKeys)

    /** Positions of downloads watched offline, sent to the server once online. */
    val offlineProgress = com.vknxworks.jellyctrl.data.download.OfflineProgressStore(context.filesDir, appScope, dataKeys) {
        com.vknxworks.jellyctrl.data.download.ProgressSyncWorker.schedule(context)
    }

    /** Playback reports to the server, in the order they happened. */
    val playReports = com.vknxworks.jellyctrl.player.PlayReports(appScope).also {
        offlineProgress.inLine = it::turn
        offlineProgress.onSent = downloads::reached
        offlineProgress.mayKeep = { key ->
            // Not when the list of accounts can't be read, or one was set aside: it may be in there.
            !sessions.loadedOrNot() || sessions.accounts.value.any { a -> a.key == key } || sessions.mayMissSome() || settings.hasAside()
        }
    }

    /** Marks [id] as watched or not, on the server and then in the downloads: an older place that still waits doesn't go over it. */
    suspend fun setPlayed(id: String, played: Boolean) {
        val active = sessions.active.value ?: error(str(R.string.not_signed_in))
        // To its end, also when the page closes meanwhile: the server may have it already, and then the downloads need it too.
        withContext(NonCancellable) {
            active.client.setPlayed(id, played)
            val at = System.currentTimeMillis()
            // The server has it: what goes wrong here isn't a reason to say that it failed.
            runCatching { (downloads.marked(active.account.key, id, played, at) + id).forEach { offlineProgress.arrived(active.account.key, it, at, hand = true) } }
        }
    }

    /** [item] with the place this phone knows better than whoever told about it: a download watched here, not sent yet. */
    fun atWaitingPlace(item: BaseItemDto, account: String? = sessions.active.value?.account?.key): BaseItemDto =
        ProgressRules.at(item, account?.let { offlineProgress.waiting(it, item.id) })

    /** What is known of a download without the server, with where watching it on this phone last stopped. */
    fun downloadedItem(id: String): BaseItemDto? = downloads.find(id)?.let { atWaitingPlace(ProgressRules.at(it.item, it.lastPlace), it.accountKey) }

    /**
     * An encrypted file of the app (the download list or the offline positions) can't be opened. Nothing is
     * deleted or written over; the app shows what happened, with "Try again" and "Start empty".
     */
    val dataUnreadable: StateFlow<Boolean> =
        combine(downloads.unreadable, offlineProgress.unreadable) { a, b -> a || b }.stateIn(appScope, SharingStarted.Eagerly, false)

    /** "Start empty" may be offered: the key is lost, or the phone still didn't answer after "Try again". */
    val dataMayStartEmpty: StateFlow<Boolean> =
        combine(downloads.mayStartEmpty, offlineProgress.mayStartEmpty) { a, b -> a || b }.stateIn(appScope, SharingStarted.Eagerly, false)

    /** "Try again": asks the Keystore for the data key once more and reads the files again. */
    fun retryUnreadableData() {
        downloads.reload()
        offlineProgress.reload()
    }

    /**
     * "Start empty": the files that can't be opened are kept under another name, not deleted, and the lists start empty. A
     * data key that's gone makes way for a new one and is kept too, so what was set aside comes back if it ever opens again.
     */
    suspend fun startEmptyData() {
        downloads.startEmpty()
        offlineProgress.startEmpty()
    }

    val music by lazy { MusicController(context, this) }

    /** JellyCtrl is on screen (or playing in picture-in-picture). Set by the app's lifecycle observer. */
    val foreground = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** The live connection to the server: remote-control commands and SyncPlay updates arrive over it. */
    val socket = com.vknxworks.jellyctrl.data.realtime.ServerSocket(http, appScope)

    /** SyncPlay ("watch together") groups. */
    val syncPlay = com.vknxworks.jellyctrl.data.realtime.SyncPlayManager(this)

    /** Carries out what another device asks this phone to play, pause or seek. */
    val remoteTarget = com.vknxworks.jellyctrl.data.realtime.RemoteControlTarget(this)

    /** The app lock is on, either with a PIN or still the old one waiting for a PIN. */
    val lockEnabled: Boolean get() = vault.enabled || settings.settings.value.appLock

    /** Runs [change] to its end, also when its screen is left; a change that can't be saved is said, not a crash. */
    fun change(change: suspend () -> Unit) {
        appScope.launch(Dispatchers.Main) {
            try {
                change()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, e.friendlyMessage(), Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Turns the app lock on with [pin]: the PIN seals the saved sign-ins from now on. */
    suspend fun enableLock(pin: String) {
        // Unlocked first, so the lock screen doesn't flash up while the PIN is being saved.
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
        settings.update { it.copy(appLock = true) }
        // The PIN counts from here on; what fails now is done at the next unlock.
        runCatching { sessions.sealTokens() }
    }

    /**
     * Turns the app lock off (after the PIN was confirmed): sign-ins go back to Keystore-only encryption. Throws, with the
     * lock still on, when they can't now.
     */
    suspend fun disableLock() {
        // Still on: sealed again at once. What can't be saved now either is sealed at the next unlock.
        sealNow.turnOff(vault, sealAgain = {
            withContext(NonCancellable) {
                runCatching { settings.update { it.copy(appLock = true) } }
                runCatching { sessions.sealTokens() }
            }
        }) {
            sessions.unsealTokens()
            settings.update { it.copy(appLock = false) }
        }
    }

    /**
     * The key behind the PIN can't be used any more and the fingerprint doesn't open the lock either. Unlike "Forgot
     * PIN?" everything stays but the saved sign-ins: those were sealed with the lost lock, so JellyCtrl asks you to sign in
     * again ([SessionManager.shut]). The old lock stays until [pin] is saved, so cut off before that, this can be done again.
     */
    suspend fun replaceLostLock(pin: String): Unit = withContext(Dispatchers.Default) { vault.setUp(pin) }

    /**
     * "Forgot PIN?": the sealed sign-ins can't be read any more, so every account and the downloads go and JellyCtrl starts over.
     * Started here, finished by the next start of the app ([LockReset]).
     */
    fun forgetEverything() = LockReset.start(appScope, context, vault) { sessions.endSessions() }

    /** Locked: wipe the key from memory and drop the session, unless music, a video or downloads need it. */
    fun onLocked() {
        vault.close()
        sessions.onLocked()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
        sessions.onUnlocked()
    }

    /** A link from another app (ArrCtrl's "Play in JellyCtrl") waiting to be opened once the UI is up. */
    val pendingLink = kotlinx.coroutines.flow.MutableStateFlow<com.vknxworks.jellyctrl.ui.nav.ExternalLink?>(null)

    /** Client for the signed-in account. Screens are only shown while signed in. */
    val api: JellyfinClient
        get() = sessions.active.value?.client ?: error(str(R.string.not_signed_in))

    init {
        AppLock.onLocked = { onLocked() }
        sessions.mediaBusy = { MusicService.running || PlayerActivity.visible > 0 || downloads.busy() }
        // The stored value, not the placeholder default: a cold start (music service, worker) may come before the
        // settings are read, and must not tell the server this phone can be controlled when that's switched off.
        sessions.remoteControl = { settings.stored.first().remoteControl }
        // The live connection is open only while it is of use: JellyCtrl is on screen (or its music service is
        // running) and either other devices may control this phone, or SyncPlay is in use. It follows the
        // signed-in session, so it closes when the app locks and drops that session.
        appScope.launch {
            combine(
                sessions.active,
                foreground,
                MusicService.runningFlow,
                // Stored values only: nothing connects before the settings are read.
                settings.stored.map { it.remoteControl }.distinctUntilChanged(),
                combine(syncPlay.group, syncPlay.screenOpen) { g, open -> g != null || open },
            ) { session, onScreen, music, remote, sync ->
                session?.client?.takeIf { (onScreen || music) && (remote || sync) }
            }.collect { client -> socket.connectTo(client) }
        }
        // Another account, signed out or locked: a SyncPlay group belonged to the session that is gone.
        appScope.launch {
            sessions.active.map { it?.account?.key }.distinctUntilChanged().collect { syncPlay.reset() }
        }
        // The switch was flipped: tell the server straight away whether this phone can be controlled.
        appScope.launch {
            settings.stored.map { it.remoteControl }.distinctUntilChanged().collect { on ->
                sessions.active.value?.client?.postCapabilities(on)
            }
        }
        appScope.launch(Dispatchers.Main) {
            socket.messages.collect { message ->
                runCatching { remoteTarget.handle(message) }
                runCatching { syncPlay.handle(message) }
            }
        }
        // Back after a dropped connection while in a group: ask the server for the group's state again.
        appScope.launch {
            var was = false
            socket.connected.collect { now ->
                if (now && !was) syncPlay.onReconnected()
                was = now
            }
        }
        // The last download finished while the app is locked: nothing needs the sign-in any more.
        appScope.launch {
            downloads.entries.map { downloads.busy() }.distinctUntilChanged().collect { busy -> if (!busy) sessions.mediaStopped() }
        }
    }

    fun isOnCellular(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

val Context.container: AppContainer
    get() = (applicationContext as JellyCtrlApp).container

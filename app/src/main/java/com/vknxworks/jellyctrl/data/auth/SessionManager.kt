package com.vknxworks.jellyctrl.data.auth

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vknxworks.jellyctrl.data.api.AuthenticationResult
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.PlainJson
import com.vknxworks.jellyctrl.data.api.logout
import com.vknxworks.jellyctrl.data.api.postCapabilities
import com.vknxworks.jellyctrl.data.NotSavedException
import com.vknxworks.jellyctrl.data.save
import com.vknxworks.jellyctrl.data.settings.SettingsRepository
import com.vknxworks.jellyctrl.data.lock.LockVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.UUID
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str

@Serializable
data class Account(
    val serverId: String,
    val serverName: String,
    val serverUrl: String,
    val userId: String,
    val userName: String,
    val userImageTag: String? = null,
    val tokenEnc: String,
    val deviceId: String,
    val isAdmin: Boolean = false,
) {
    val key: String get() = "$serverId:$userId"
}

data class ActiveSession(val account: Account, val client: JellyfinClient)

/** A saved sign-in that can't be opened. [busy]: the phone's secure storage only doesn't answer now; otherwise its key is lost. */
data class ShutSignIn(val account: Account, val busy: Boolean)

/** See [SessionManager.cantOpen]. [none]: the list was read, and there is no account in it. */
internal suspend fun cantOpen(active: Flow<ActiveSession?>, shut: Flow<ShutSignIn?>, none: Flow<Boolean>): Boolean =
    combine(active, shut, none) { a, s, n -> if (a != null) false else if (n || s != null && !s.busy) true else null }.filterNotNull().first()

/** The list as it is saved. Throws when it is damaged. */
internal fun savedAccounts(text: String): List<Account> = PlainJson.decodeFromString(ListSerializer(Account.serializer()), text)

/**
 * Saved servers/accounts and the currently active one. Tokens are stored encrypted with the Keystore and,
 * with the app lock on, also sealed with the app lock's key, so they can only be read while it's unlocked.
 */
class SessionManager(
    private val context: Context,
    private val settings: SettingsRepository,
    private val http: OkHttpClient,
    private val vault: LockVault,
    /** Whether a sign-in is sealed with the app lock now. Asked with [mutex] held, see [com.vknxworks.jellyctrl.data.lock.SealNow]. */
    private val sealNow: () -> Boolean,
    private val scope: CoroutineScope,
) {
    private val safe = settings.safe
    private val accountsKey = stringPreferencesKey("accounts")
    private val activeKey = stringPreferencesKey("active_account")

    /** The setting of the lock from before the PIN. See [LastList.find]. */
    private val oldLockKey = booleanPreferencesKey("app_lock")
    private val last = settings.lastAccounts

    /** The list came from the copy, and couldn't be saved in the settings yet. */
    private var rescued = false

    private fun mayKeep(prefs: Preferences) = vault.enabled || prefs[oldLockKey] != true
    private val installIdKey = stringPreferencesKey("install_id")

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private val _active = MutableStateFlow<ActiveSession?>(null)
    val active: StateFlow<ActiveSession?> = _active.asStateFlow()

    private val _shut = MutableStateFlow<ShutSignIn?>(null)

    /** The chosen account's sign-in can't be opened, and so there is no session. It stays saved until you sign in again. */
    val shut: StateFlow<ShutSignIn?> = _shut.asStateFlow()

    private val texts = SavedTexts(
        KeystoreCrypto,
        object : Sealer {
            override val isOpen get() = vault.isOpen
            override fun isSealed(plain: String) = LockVault.isSealed(plain)
            override fun seal(plain: String) = vault.seal(plain)
            override fun open(sealed: String) = vault.open(sealed)
        },
    )

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /**
     * Whether the saved sign-in certainly can't be opened, or was in a list that is damaged, so that no page of the app is
     * there. While the app is locked, or the phone's key is busy, that isn't known yet: waits for the answer.
     */
    suspend fun cantOpen(): Boolean = cantOpen(_active, _shut, _loaded.map { it && _accounts.value.isEmpty() })

    /** The saved accounts have been read (their tokens may still be sealed while the app is locked). */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Held while the saved accounts are read, changed or written, so no change gets lost. */
    private val mutex = Mutex()

    /** The app is locked (only ever true with the app lock on). */
    @Volatile private var locked = false

    /**
     * Set by the app: whether music or a video is playing or downloads are running. Those keep the
     * signed-in session (and so its token) in memory while the app is locked, so playback, media
     * controls and downloads carry on. Everything else drops it until the next unlock.
     */
    @Volatile var mediaBusy: () -> Boolean = { false }

    /** Set by the app: whether "Let other devices control this phone" is on (announced to the server at sign-in). */
    @Volatile var remoteControl: suspend () -> Boolean = { true }

    private var installId: String = ""

    /** Servers (scheme://host:port) the user agreed to reach over plain HTTP during this run of the app. */
    private val cleartextApproved = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun originOf(u: HttpUrl): String = "${u.scheme}://${u.host.lowercase()}:${u.port}"

    /** Lets the sign-in flow reach an http:// server once the user has confirmed the unencrypted connection. */
    fun approveCleartext(serverUrl: String) {
        JellyfinClient.normalizeBaseUrl(serverUrl).toHttpUrlOrNull()?.let { cleartextApproved += originOf(it) }
    }

    /**
     * Plain-HTTP requests that carry credentials are only allowed to a server the user explicitly chose to use
     * without encryption: a saved http:// account, or one approved in the sign-in flow.
     */
    fun isCleartextAllowed(url: HttpUrl): Boolean {
        if (url.isHttps) return true
        val origin = originOf(url)
        if (origin in cleartextApproved) return true
        return _accounts.value.any { a -> a.serverUrl.toHttpUrlOrNull()?.let { originOf(it) } == origin }
    }

    val deviceName: String = (Build.MODEL ?: "Android").trim()

    /** A saved list of accounts that couldn't be read. */
    @Volatile private var damaged: String? = null

    private suspend fun load() {
        // Not with the mutex: this waits while the settings can't be read, and "Forgot PIN?" has to work then too.
        // And for the settings themselves: they say how something is loaded, and with a session things are loaded.
        settings.real.first { it }
        mutex.withLock { read() }
    }

    private suspend fun read() {
        if (_loaded.value) return
        val prefs = safe.data.first()
        installId = prefs[installIdKey] ?: UUID.randomUUID().toString().also { id ->
            runCatching { safe.save { it[installIdKey] = id } }
        }
        val found = last.find(prefs[accountsKey], mayKeep(prefs), ::savedAccounts)
        // Damaged: kept, or the next change would take its place. With a full storage, together with that change.
        damaged = found.damaged
        found.damaged?.let { saved -> runCatching { safe.save { it.keepAside(ASIDE, saved, System.currentTimeMillis()) } } }
        val list = found.list
        rescued = found.fromCopy && runCatching { write(list, prefs[activeKey]) }.isFailure
        _accounts.value = list
        _loaded.value = true
        // With the app lock on, the token can only be decrypted after unlocking; onUnlocked() continues.
        if (vault.enabled && !vault.isOpen) {
            locked = true
            return
        }
        runCatching { sealAll() }
        activateSaved()
        _ready.value = true
    }

    /** Waits until the saved accounts have been read. False: they can't be now. */
    suspend fun loadedOrNot(): Boolean = combine(_loaded, safe.unreadable) { loaded, not -> if (loaded) true else if (not) false else null }.filterNotNull().first()

    /** A list of accounts couldn't be read once and is kept aside: one that is missing here may be in it. */
    suspend fun mayMissSome(): Boolean = safe.data.first().asMap().keys.any { it.name.startsWith(ASIDE) }

    private suspend fun activateSaved() {
        val activeId = safe.data.first()[activeKey]
        val list = _accounts.value
        val acc = list.firstOrNull { it.key == activeId } ?: list.firstOrNull()
        if (acc != null) activate(acc) else none()
    }

    private fun none() {
        _active.value = null
        _shut.value = null
    }

    /** "Try again": opens the chosen account once more. */
    suspend fun retry() = mutex.withLock { openShut() }

    private suspend fun openShut() {
        val acc = _shut.value?.account ?: return
        _accounts.value.firstOrNull { it.key == acc.key }?.let { activate(it) } ?: activateSaved()
    }

    /** The phone's secure storage was busy: asked again by itself, further and further apart. */
    private var asking: Job? = null

    init {
        scope.launch { load() }
    }

    private fun askAgain() {
        if (asking?.isActive == true) return
        asking = scope.launch {
            for (pause in PAUSES) {
                delay(pause)
                mutex.withLock { if (!locked && _shut.value?.busy == true) openShut() }
                if (_shut.value?.busy != true) break
            }
        }
    }

    /** What the saved token of [acc] says. While the app is locked and media plays, the session in memory still has it. */
    private fun tokenOf(acc: Account, wait: Boolean = false): Secret {
        val saved = texts.read(acc.tokenEnc, wait)
        if (saved is Secret.Text) return saved
        return _active.value?.takeIf { it.account.key == acc.key }?.client?.accessToken?.let(Secret::Text) ?: saved
    }

    /** Encrypts a token for saving: with the Keystore, and also with the app lock's key when it's on. Call with [mutex] held. */
    private fun storeToken(token: String): String = try {
        texts.write(token, seal = sealNow()).orEmpty()
    } catch (e: LockedException) {
        error(str(R.string.unlock_jellyctrl_first))
    }

    /** The app locked: forget the session and its token until the next unlock, unless media still needs it. */
    fun onLocked() {
        if (!vault.enabled) return
        locked = true
        if (!mediaBusy()) dropSession()
    }

    /** Music, a video or the downloads stopped: if the app is locked, nothing needs the session any more. */
    fun mediaStopped() {
        if (locked && vault.enabled && !mediaBusy()) dropSession()
    }

    private fun dropSession() {
        scope.launch {
            mutex.withLock {
                if (!locked || mediaBusy()) return@withLock
                _ready.value = false
                none()
            }
        }
    }

    /** The app unlocked: decrypt the token and open the session again. */
    fun onUnlocked() {
        locked = false
        scope.launch {
            mutex.withLock {
                if (!_loaded.value) return@withLock // load() is still running and will activate it
                // If the app stopped between turning the lock on and sealing the sign-ins, they are still only
                // Keystore-encrypted: seal them now.
                runCatching { sealAll() }
                if (_active.value == null) activateSaved()
                _ready.value = true
            }
        }
    }

    /**
     * Saves every token the way it should be now: sealed with the app lock's key when that is on, and with a key of today.
     * One that can't be opened or sealed now stays as it is and doesn't keep the others from it. Call with [mutex] held.
     */
    private suspend fun sealAll() {
        if (vault.enabled && !vault.isOpen) return
        val seal = sealNow()
        save(_accounts.value.map { acc -> runCatching { acc.with(texts.again(acc.tokenEnc, seal)) }.getOrDefault(acc) })
    }

    /** The app lock was turned on: seal every saved token with its key too. */
    suspend fun sealTokens() = mutex.withLock { sealAll() }

    /**
     * The app lock is being turned off (while unlocked): back to Keystore-only encryption. Throws when that can't be done
     * now; the lock has to stay on then, or the sign-ins would be lost with it.
     */
    suspend fun unsealTokens() = mutex.withLock {
        save(_accounts.value.map { acc -> acc.with(texts.again(acc.tokenEnc, seal = false)) })
    }

    private fun Account.with(text: String?) = if (text == null || text == tokenEnc) this else copy(tokenEnc = text)

    /** The same accounts with their tokens saved another way. */
    private suspend fun save(list: List<Account>) {
        if (list == _accounts.value) return
        persist(list, safe.data.first()[activeKey])
        _active.value?.let { s -> list.firstOrNull { it.key == s.account.key }?.let { _active.value = s.copy(account = it) } }
    }

    /**
     * "Forgot PIN?": ends the session of every account on its server. True when every server knows; the app lock can
     * have sealed the sign-in, and then there is nothing to tell it with. What's on the phone is erased right after.
     */
    suspend fun endSessions(): Boolean {
        _ready.first { it }
        return _accounts.value.map { acc ->
            runCatching { clientFor(acc)?.logout() ?: error("sealed") }.isSuccess
        }.all { it }
    }

    /** A client with no user, for probing a server and signing in. */
    fun anonymousClient(serverUrl: String, deviceId: String = provisionalDeviceId()): JellyfinClient =
        JellyfinClient(serverUrl, null, null, deviceId, deviceName, http)

    /**
     * Jellyfin keeps one session per DeviceId, so each account gets its own id derived from the install id.
     * Otherwise signing into a second account would sign the first one out.
     */
    fun deviceIdFor(serverUrl: String, userName: String): String =
        UUID.nameUUIDFromBytes("$installId|${JellyfinClient.normalizeBaseUrl(serverUrl)}|${userName.lowercase()}".toByteArray()).toString()

    fun provisionalDeviceId(): String = UUID.nameUUIDFromBytes("$installId|probe".toByteArray()).toString()

    suspend fun addAccount(
        serverUrl: String,
        serverName: String,
        auth: AuthenticationResult,
        deviceId: String,
    ): Account {
        val user = auth.user ?: error(str(R.string.server_returned_no_user))
        val token = auth.accessToken ?: error(str(R.string.server_returned_no_access_token))
        val account = Account(
            serverId = auth.serverId ?: user.serverId ?: serverUrl,
            serverName = serverName,
            serverUrl = JellyfinClient.normalizeBaseUrl(serverUrl),
            userId = user.id,
            userName = user.name ?: str(R.string.user),
            userImageTag = user.primaryImageTag,
            // Encrypted where it is saved, below.
            tokenEnc = "",
            deviceId = deviceId,
            isAdmin = user.policy?.isAdministrator == true,
        )
        return mutex.withLock {
            val saved = account.copy(tokenEnc = storeToken(token))
            persist(_accounts.value.filterNot { it.key == saved.key } + saved, saved.key)
            activate(saved)
            saved
        }
    }

    suspend fun switchTo(key: String) = mutex.withLock {
        val acc = _accounts.value.firstOrNull { it.key == key } ?: return@withLock
        safe.save { it[activeKey] = key }
        activate(acc)
    }

    /** Signs out of the server (revoking the token) and forgets the account. */
    suspend fun signOut(key: String) {
        val acc = _accounts.value.firstOrNull { it.key == key } ?: return
        // On the phone first, then at the server: a sign-in that can't be deleted would stay here and be worth nothing.
        val client = runCatching { clientFor(acc) }.getOrNull()
        mutex.withLock {
            val remaining = _accounts.value.filterNot { it.key == key }
            val nextActive = if (_active.value?.account?.key == key) remaining.firstOrNull() else _active.value?.account
            persist(remaining, nextActive?.key, signedOut = true)
            if (nextActive != null) activate(nextActive) else none()
        }
        clearCachedImages()
        // Without an answer you're still signed out here.
        runCatching { client?.logout() }
    }

    /** Posters, backdrops, profile pictures and trickplay frames of the account that was signed out. */
    private suspend fun clearCachedImages() = withContext(Dispatchers.IO) {
        runCatching {
            val loader = coil3.SingletonImageLoader.get(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        Unit
    }

    /** Called when the server rejects the token: drop the account so the user signs in again. */
    suspend fun invalidateActive() {
        mutex.withLock {
            val acc = _active.value?.account ?: return
            val remaining = _accounts.value.filterNot { it.key == acc.key }
            // With a full storage it is tried again the next time the server refuses.
            try {
                persist(remaining, remaining.firstOrNull()?.key)
            } catch (e: NotSavedException) {
                return
            }
            remaining.firstOrNull()?.let { activate(it) } ?: none()
        }
        clearCachedImages()
    }

    suspend fun updateAdminFlag(isAdmin: Boolean) = mutex.withLock {
        val acc = _active.value?.account ?: return@withLock
        if (acc.isAdmin == isAdmin) return@withLock
        val updated = acc.copy(isAdmin = isAdmin)
        persist(_accounts.value.map { if (it.key == acc.key) updated else it }, acc.key)
        _active.value = _active.value?.copy(account = updated)
    }

    /** A client for [acc], or null when its token can't be opened now: sealed by the app lock, or see [shut]. */
    fun clientFor(acc: Account): JellyfinClient? = (tokenOf(acc) as? Secret.Text)?.let { clientFor(acc, it.value) }

    private fun clientFor(acc: Account, token: String) = JellyfinClient(acc.serverUrl, token, acc.userId, acc.deviceId, deviceName, http)

    /** The token of [acc] isn't available for now (a download has to wait for the unlock, or for the sign-in to open). */
    fun isSealedNow(acc: Account): Boolean = tokenOf(acc) !is Secret.Text

    /** Opens [acc]; [shut] says so when that can't be done now. Call with [mutex] held. */
    private suspend fun activate(acc: Account) {
        val token = withContext(Dispatchers.IO) { tokenOf(acc, wait = true) }
        val shut = (token as? Secret.Unreadable)?.let { ShutSignIn(acc, it.busy) }
        // This one first, or the page for a first sign-in would show for a moment.
        if (shut != null) _shut.value = shut
        val client = (token as? Secret.Text)?.let { clientFor(acc, it.value) }
        _active.value = client?.let { ActiveSession(acc, it) }
        _shut.value = shut
        if (shut?.busy == true) askAgain()
        if (client != null) scope.launch { client.postCapabilities(remoteControl()) }
    }

    /** [signedOut]: you signed out yourself. With the last one what was set aside goes too: no other sign-in can be in it any more. */
    private suspend fun persist(list: List<Account>, activeId: String?, signedOut: Boolean = false) {
        // Not cut off halfway when the screen that asked for it is closed.
        withContext(NonCancellable) {
            val none = signedOut && list.isEmpty()
            if (none) withContext(Dispatchers.IO) { settings.dropAsides() }
            // Saved before the copy goes, or a stop in between would lose it.
            if (rescued) write(_accounts.value, activeId)
            rescued = false
            last.change(encode(list)) { write(list, activeId, dropAsides = none) }
            damaged = null
            _accounts.value = list
        }
    }

    private fun encode(list: List<Account>) = PlainJson.encodeToString(ListSerializer(Account.serializer()), list)

    /** Into the settings only. When that fails, everything stays as it was. True: there may be a copy, see [LastList.find]. */
    private suspend fun write(list: List<Account>, activeId: String?, dropAsides: Boolean = false): Boolean {
        var mayKeep = false
        safe.save { prefs ->
            if (dropAsides) prefs.dropAsides(ASIDE) else damaged?.let { prefs.keepAside(ASIDE, it, System.currentTimeMillis()) }
            prefs[accountsKey] = encode(list)
            mayKeep = mayKeep(prefs)
            if (activeId != null) {
                prefs[activeKey] = activeId
            } else {
                prefs.remove(activeKey)
            }
        }
        return mayKeep
    }

    private companion object {
        /** A list of accounts that couldn't be read is kept under this name and the time. */
        const val ASIDE = "accounts_unreadable_"
        val PAUSES = listOf(1_000L, 4_000L, 15_000L, 60_000L, 300_000L)
    }
}

/** Keeps a list that can't be read under a name of its own. Once: it is found again at every start until another list is saved. */
internal fun androidx.datastore.preferences.core.MutablePreferences.keepAside(name: String, saved: String, now: Long) {
    if (asMap().none { (key, text) -> key.name.startsWith(name) && text == saved }) this[stringPreferencesKey(name + now)] = saved
}

internal fun androidx.datastore.preferences.core.MutablePreferences.dropAsides(name: String) {
    asMap().keys.filter { it.name.startsWith(name) }.forEach { remove(it) }
}

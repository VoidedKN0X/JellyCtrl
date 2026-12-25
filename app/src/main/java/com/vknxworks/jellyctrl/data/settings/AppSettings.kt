package com.vknxworks.jellyctrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.data.appDataStore
import com.vknxworks.jellyctrl.data.NotSavedException
import com.vknxworks.jellyctrl.data.auth.LastList
import com.vknxworks.jellyctrl.data.auth.savedAccounts
import com.vknxworks.jellyctrl.data.save
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.vknxworks.jellyctrl.str

enum class PlayerEngineChoice(@StringRes private val labelRes: Int) {
    AUTO(R.string.engine_auto),
    MEDIA3(R.string.engine_media3),
    MPV(R.string.engine_mpv);

    val label: String get() = str(labelRes)
}

enum class ThemeChoice(@StringRes private val labelRes: Int) {
    SYSTEM(R.string.theme_system), DARK(R.string.theme_dark), LIGHT(R.string.theme_light), BLACK(R.string.theme_black);

    val label: String get() = str(labelRes)
}

enum class SkipSegmentMode(@StringRes private val labelRes: Int) {
    ASK(R.string.skip_mode_ask), AUTO(R.string.skip_mode_auto), OFF(R.string.skip_mode_off);

    val label: String get() = str(labelRes)
}

/** Colour of text subtitles in the video player (both engines). */
enum class SubtitleColor(@StringRes val label: Int, val argb: Int) {
    WHITE(R.string.sub_colour_white, 0xFFFFFFFF.toInt()),
    YELLOW(R.string.sub_colour_yellow, 0xFFFFE600.toInt()),
    GREEN(R.string.sub_colour_green, 0xFF7CFC6A.toInt()),
    CYAN(R.string.sub_colour_cyan, 0xFF7FE9FF.toInt()),
    GREY(R.string.sub_colour_grey, 0xFFBDBDBD.toInt()),
}

/** The subtitle sizes offered, in percent of the normal size. */
val SUBTITLE_SIZES = listOf(50, 75, 100, 125, 150, 200)

/** How long the app can be in the background before the app lock asks again. -1: only after a restart. */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

data class AppSettings(
    val engine: PlayerEngineChoice = PlayerEngineChoice.AUTO,
    /** 0 = no limit (direct play whenever possible). */
    val maxBitrateMbps: Int = 0,
    val cellularBitrateMbps: Int = 0,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val dynamicColor: Boolean = false,
    val skipIntro: SkipSegmentMode = SkipSegmentMode.ASK,
    val skipOutro: SkipSegmentMode = SkipSegmentMode.ASK,
    val autoplayNext: Boolean = true,
    val seekStepSeconds: Int = 10,
    val gestures: Boolean = true,
    val autoPip: Boolean = true,
    val downloadWifiOnly: Boolean = true,
    /** Mbps for video downloads; 0 = the original file. */
    val downloadVideoMbps: Int = 0,
    /** kbps for music downloads; 0 = the original file. */
    val downloadMusicKbps: Int = 0,
    /** GB that downloads may take up on the phone; 0 = no limit. */
    val downloadLimitGb: Int = 0,
    val musicBitrateKbps: Int = 320,
    val hwDecoding: Boolean = true,
    /** Text subtitle size in percent of the normal size (one of [SUBTITLE_SIZES]). */
    val subtitleSizePercent: Int = 100,
    val subtitleColor: SubtitleColor = SubtitleColor.WHITE,
    /** Send Dolby and DTS sound undecoded to an output that takes it (HDMI or USB receiver). */
    val audioPassthrough: Boolean = false,
    /** Other Jellyfin devices may control playback on this phone while JellyCtrl is open. */
    val remoteControl: Boolean = true,
    /** The Home screen's rows from top to bottom (always every [HomeSection] once). */
    val homeOrder: List<HomeSection> = HomeSection.entries,
    /** Rows of the Home screen that are switched off. */
    val homeHidden: Set<HomeSection> = emptySet(),
    /** The app lock is on (the PIN itself lives in LockVault). */
    val appLock: Boolean = false,
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** Hide in screenshots: FLAG_SECURE on the app's windows (which also blanks the recent-apps preview). */
    val hideScreenshots: Boolean = false,
    /** Hide in recent apps: the recent-apps view shows a blank card. Screenshots still work. */
    val hideRecents: Boolean = false,
) {
    fun maxBitrateBps(onCellular: Boolean): Long {
        val mbps = if (onCellular && cellularBitrateMbps > 0) cellularBitrateMbps else maxBitrateMbps
        return if (mbps <= 0) 200_000_000L else mbps * 1_000_000L
    }
}

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val engine = stringPreferencesKey("engine")
        val maxBitrate = intPreferencesKey("max_bitrate")
        val cellBitrate = intPreferencesKey("cell_bitrate")
        val theme = stringPreferencesKey("theme")
        val dynamic = booleanPreferencesKey("dynamic_color")
        val skipIntro = stringPreferencesKey("skip_intro")
        val skipOutro = stringPreferencesKey("skip_outro")
        val autoplay = booleanPreferencesKey("autoplay_next")
        val seekStep = intPreferencesKey("seek_step")
        val gestures = booleanPreferencesKey("gestures")
        val autoPip = booleanPreferencesKey("auto_pip")
        val wifiOnly = booleanPreferencesKey("download_wifi_only")
        val downloadVideo = intPreferencesKey("download_video_mbps")
        val downloadMusic = intPreferencesKey("download_music_kbps")
        val downloadLimit = intPreferencesKey("download_limit_gb")
        val musicBitrate = intPreferencesKey("music_bitrate")
        val hwDec = booleanPreferencesKey("hw_decoding")
        val subSize = intPreferencesKey("subtitle_size")
        val subColor = stringPreferencesKey("subtitle_color")
        val passthrough = booleanPreferencesKey("audio_passthrough")
        val remoteControl = booleanPreferencesKey("remote_control")
        val homeOrder = stringPreferencesKey("home_order")
        val homeHidden = stringPreferencesKey("home_hidden")
        val appLock = booleanPreferencesKey("app_lock")
        val lockTimeout = stringPreferencesKey("lock_timeout")
        /** The single "Hide in screenshots and recent apps" switch of the previous version: "on" carries over to both. */
        val hideScreens = booleanPreferencesKey("hide_screens")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
        /** Left over from the optional stats removed in 0.1.24; deleted at start and on every save. */
        val legacy = listOf(booleanPreferencesKey("usage_stats"), booleanPreferencesKey("usage_stats_asked"))
    }

    /** The copy of the list of accounts. */
    internal val lastAccounts = LastList(java.io.File(context.noBackupFilesDir, "accounts.copy"))

    /**
     * The settings and the accounts. While they can't be read, the settings are the defaults with everything that hides something
     * on, and the accounts aren't known: that is never "signed out". Nobody else reads or writes the file.
     */
    val safe = SafePrefs(
        context.appDataStore,
        java.io.File(context.filesDir, "datastore/jellyctrl.preferences_pb"),
        usable = { p -> lastAccounts.usable(p[stringPreferencesKey("accounts")], ::savedAccounts) },
    ) {
        it[K.hideScreenshots] = true
        it[K.hideRecents] = true
        it[K.remoteControl] = false
    }

    private val now = RealSettings(safe, scope) { it.toSettings() }
    val settings: StateFlow<AppSettings> = now.settings

    /** False while [settings] are only the careful ones. The accounts are read after this, and without them nothing is sent. */
    val real: StateFlow<Boolean> = now.real

    init {
        // Delete what the removed optional stats stored, so nothing of them stays on the phone.
        scope.launch { runCatching { safe.save { p -> K.legacy.forEach { p.remove(it) } } } }
    }

    /** The stored settings as they're read and changed, without [settings]' placeholder defaults at start-up. Waits while they can't be read. */
    val stored: Flow<AppSettings> = safe.data.map { it.toSettings() }

    private fun Preferences.toSettings() = AppSettings(
        engine = enumOr(this[K.engine], PlayerEngineChoice.AUTO),
        maxBitrateMbps = this[K.maxBitrate] ?: 0,
        cellularBitrateMbps = this[K.cellBitrate] ?: 0,
        theme = enumOr(this[K.theme], ThemeChoice.SYSTEM),
        dynamicColor = this[K.dynamic] ?: false,
        skipIntro = enumOr(this[K.skipIntro], SkipSegmentMode.ASK),
        skipOutro = enumOr(this[K.skipOutro], SkipSegmentMode.ASK),
        autoplayNext = this[K.autoplay] ?: true,
        seekStepSeconds = this[K.seekStep] ?: 10,
        gestures = this[K.gestures] ?: true,
        autoPip = this[K.autoPip] ?: true,
        downloadWifiOnly = this[K.wifiOnly] ?: true,
        downloadVideoMbps = (this[K.downloadVideo] ?: 0).coerceAtLeast(0),
        downloadMusicKbps = (this[K.downloadMusic] ?: 0).coerceAtLeast(0),
        downloadLimitGb = (this[K.downloadLimit] ?: 0).coerceAtLeast(0),
        musicBitrateKbps = this[K.musicBitrate] ?: 320,
        hwDecoding = this[K.hwDec] ?: true,
        subtitleSizePercent = (this[K.subSize] ?: 100).takeIf { it in SUBTITLE_SIZES } ?: 100,
        subtitleColor = enumOr(this[K.subColor], SubtitleColor.WHITE),
        audioPassthrough = this[K.passthrough] ?: false,
        remoteControl = this[K.remoteControl] ?: true,
        homeOrder = homeOrderFrom(this[K.homeOrder]),
        homeHidden = homeHiddenFrom(this[K.homeHidden]),
        appLock = this[K.appLock] ?: false,
        lockTimeout = enumOr(this[K.lockTimeout], LockTimeout.IMMEDIATELY),
        hideScreenshots = this[K.hideScreenshots] ?: this[K.hideScreens] ?: false,
        hideRecents = this[K.hideRecents] ?: this[K.hideScreens] ?: false,
    )

    /** The saved settings, or null while they can't be read: never what only counts meanwhile. Waits for the first read. */
    suspend fun saved(): AppSettings? = safe.dataOrCautious.first().takeIf { it !== safe.cautious }?.toSettings()

    /**
     * For decisions that can't wait: the stored settings, or the careful ones while those can't be read.
     */
    suspend fun current(): AppSettings = safe.dataOrCautious.first().toSettings()

    /** Signed out of the last one: settings that were set aside may still hold a sign-in, so they go. Throws when they don't. */
    fun dropAsides() {
        val left = java.io.File(context.filesDir, "datastore").listFiles().orEmpty().filter { ".unreadable-" in it.name }.filterNot { it.delete() }
        if (left.isNotEmpty()) throw NotSavedException(java.io.IOException("can't delete ${left.first().name}"))
    }

    /** Something that couldn't be read was set aside: what is missing now may be in it, so nothing is cleaned up for that. */
    fun hasAside(): Boolean = java.io.File(context.filesDir, "datastore").list().orEmpty().any { ".unreadable-" in it }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        safe.save { p ->
            val s = transform(p.toSettings())
            p[K.engine] = s.engine.name
            p[K.maxBitrate] = s.maxBitrateMbps
            p[K.cellBitrate] = s.cellularBitrateMbps
            p[K.theme] = s.theme.name
            p[K.dynamic] = s.dynamicColor
            p[K.skipIntro] = s.skipIntro.name
            p[K.skipOutro] = s.skipOutro.name
            p[K.autoplay] = s.autoplayNext
            p[K.seekStep] = s.seekStepSeconds
            p[K.gestures] = s.gestures
            p[K.autoPip] = s.autoPip
            p[K.wifiOnly] = s.downloadWifiOnly
            p[K.downloadVideo] = s.downloadVideoMbps
            p[K.downloadMusic] = s.downloadMusicKbps
            p[K.downloadLimit] = s.downloadLimitGb
            p[K.musicBitrate] = s.musicBitrateKbps
            p[K.hwDec] = s.hwDecoding
            p[K.subSize] = s.subtitleSizePercent
            p[K.subColor] = s.subtitleColor.name
            p[K.passthrough] = s.audioPassthrough
            p[K.remoteControl] = s.remoteControl
            p[K.homeOrder] = s.homeOrder.joinToString(",") { it.name }
            p[K.homeHidden] = s.homeHidden.joinToString(",") { it.name }
            // "Protect the server dashboard" (before 0.2.3) is covered by the two switches now.
            p.remove(booleanPreferencesKey("protect_admin_screens"))
            p[K.appLock] = s.appLock
            p[K.lockTimeout] = s.lockTimeout.name
            p[K.hideScreenshots] = s.hideScreenshots
            p[K.hideRecents] = s.hideRecents
            p.remove(K.hideScreens)
            K.legacy.forEach { p.remove(it) }
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}

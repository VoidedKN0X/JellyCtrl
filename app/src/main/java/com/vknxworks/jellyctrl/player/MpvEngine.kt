package com.vknxworks.jellyctrl.player

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import java.io.File
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str

/** libmpv-backed engine. Handles formats Media3 can't (styled ASS subtitles, DTS/TrueHD audio, odd containers) without transcoding. */
class MpvEngine(
    private val context: Context,
    hwDecoding: Boolean,
    /** Returns an HTTP header line ("Name: value") authenticating [url], or null when it isn't our server. */
    private val authHeaderFor: (url: String) -> String? = { null },
    /** mpv codec names (ac3, eac3, dts, dts-hd, truehd) to send undecoded to the sound output; empty: decode everything. */
    passthroughCodecs: List<String> = emptyList(),
) : PlayerEngine {
    override val name = "mpv"
    override val supportsSubtitleDelay = true

    // mpv does its own TLS. Never run it without certificate verification: no CA bundle, no mpv.
    private val caFile: File = caBundle(context)
        ?: throw IllegalStateException(str(R.string.mpv_can_t_verify_secure_connections))

    private val _state = MutableStateFlow(EngineState())
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    private val mpv: MPVLib = MPVLib.create(context) ?: throw IllegalStateException(str(R.string.libmpv_failed_to_start))
    private var released = false
    private var pending: LoadRequest? = null
    private var surfaceAttached = false

    /** From [load] until mpv begins with that file: what it still says about the one before isn't this one's place, length or end. */
    @Volatile private var opening = false
    private fun ofThisFile(change: (EngineState) -> EngineState) = _state.update { if (opening) it else change(it) }

    private val observer = object : MPVLib.EventObserver {
        override fun eventProperty(property: String) {}

        override fun eventProperty(property: String, value: Long) {
            when (property) {
                "dwidth" -> _state.update { it.copy(videoWidth = value.toInt()) }
                "dheight" -> _state.update { it.copy(videoHeight = value.toInt()) }
            }
        }

        override fun eventProperty(property: String, value: Double) {
            when (property) {
                "time-pos" -> {
                    val ms = (value * 1000).toLong()
                    ofThisFile { it.copy(positionMs = ms) }
                    // It got over it: what ends now ends where it is.
                    if (partRefused && playedOn.at(ms)) partRefused = false
                }
                "duration" -> ofThisFile { it.copy(durationMs = (value * 1000).toLong()) }
                "demuxer-cache-time" -> ofThisFile { it.copy(bufferedMs = (value * 1000).toLong()) }
                "speed" -> _state.update { it.copy(speed = value.toFloat()) }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            when (property) {
                "pause" -> _state.update { it.copy(playWhenReady = !value) }
                "paused-for-cache" -> _state.update { it.copy(buffering = value) }
                "eof-reached" -> ofThisFile { it.copy(ended = value) }
                "seeking" -> if (value) _state.update { it.copy(buffering = true) }
            }
        }

        override fun eventProperty(property: String, value: String) {}

        override fun event(eventId: Int) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_START_FILE -> opening = false
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    _state.update { it.copy(buffering = false, error = null) }
                    if (!released) pending?.let { onFileLoaded(it) }
                }
                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> _state.update { it.copy(buffering = false) }
            }
        }

        /** The end of a file comes here and not in [event]. Only a file that failed is an error, not one that was replaced or stopped. */
        override fun eventEndFile(reason: Int, error: Int) {
            if (reason != MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR || released) return
            _state.update { it.copy(error = lastError ?: str(R.string.mpv_couldn_t_open_this_file), buffering = false) }
        }
    }

    @Volatile private var lastError: String? = null

    /**
     * The server said it can send a part of the file and then didn't. mpv only says so in its log, and calls it the end.
     * The log doesn't tell the film from a subtitle file, so this only holds until the film plays on.
     */
    @Volatile var partRefused = false
        private set
    private val playedOn = PlayedOn()
    private val logObserver = object : MPVLib.LogObserver {
        override fun logMessage(prefix: String, level: Int, text: String) {
            if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR && ("unexpected reply with offset" in text || "ignored range request" in text)) {
                playedOn.reset()
                partRefused = true
            }
            // The network library's first line is the reason; after it comes advice for mpv's command line.
            if (level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR && lastError?.startsWith("curl:") != true) {
                lastError = JellyfinClient.redact("$prefix: ${text.trim()}")
            }
        }
    }

    init {
        val configDir = File(context.filesDir, "mpv").apply { mkdirs() }
        with(mpv) {
            setOptionString("config", "no")
            setOptionString("config-dir", configDir.path)
            setOptionString("vo", "gpu")
            setOptionString("gpu-context", "android")
            setOptionString("opengl-es", "yes")
            setOptionString("hwdec", if (hwDecoding) "mediacodec-copy" else "no")
            setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
            setOptionString("ao", "audiotrack,opensles")
            setOptionString("audio-set-media-role", "yes")
            // Audio passthrough: only the formats the connected output said it takes; mpv decodes the rest.
            if (passthroughCodecs.isNotEmpty()) setOptionString("audio-spdif", passthroughCodecs.joinToString(","))
            setOptionString("force-window", "no")
            setOptionString("idle", "yes")
            setOptionString("keep-open", "yes")
            setOptionString("save-position-on-quit", "no")
            setOptionString("input-default-bindings", "no")
            setOptionString("demuxer-max-bytes", (128 * 1024 * 1024).toString())
            setOptionString("demuxer-max-back-bytes", (64 * 1024 * 1024).toString())
            setOptionString("cache", "yes")
            setOptionString("sub-fonts-dir", "/system/fonts")
            setOptionString("osd-fonts-dir", "/system/fonts")
            setOptionString("sub-font", "Roboto")
            setOptionString("sub-scale-with-window", "yes")
            setOptionString("sub-use-margins", "no")
            setOptionString("user-agent", USER_AGENT)
            // No user scripts, no youtube-dl hook, and playlists fetched from the network can't point at local files.
            setOptionString("load-scripts", "no")
            setOptionString("ytdl", "no")
            setOptionString("load-unsafe-playlists", "no")
            setOptionString("tls-verify", "yes")
            setOptionString("tls-ca-file", caFile.path)
            init()
            // mpv writes its messages to the phone's log. Only errors: the others name what is played and from where.
            requestLogMessages("error")
            addObserver(observer)
            addLogObserver(logObserver)
            observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observeProperty("demuxer-cache-time", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observeProperty("speed", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            observeProperty("eof-reached", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            observeProperty("seeking", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            observeProperty("dwidth", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            observeProperty("dheight", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        }
    }

    override fun load(request: LoadRequest) {
        if (released) return
        if (!isAllowedSource(request.url)) {
            _state.value = EngineState(error = str(R.string.this_stream_address_isn_t_supported))
            return
        }
        pending = request
        lastError = null
        partRefused = false
        opening = true
        _state.value = EngineState()
        mpv.setPropertyString("start", if (request.startMs > 0) "%.3f".format(java.util.Locale.US, request.startMs / 1000.0) else "none")
        mpv.setPropertyBoolean("pause", false)
        setAuthFor(request.url)
        mpv.command(arrayOf("loadfile", request.url, "replace"))
        // Once more: at the end of a film mpv pauses by itself, and can still do so between the line above and this command.
        mpv.setPropertyBoolean("pause", false)
    }

    private fun onFileLoaded(request: LoadRequest) {
        mpv.setPropertyString("start", "none")
        // Server subtitles over http(s), or subtitle files saved with a download (inside the app's own folders).
        request.externalSubs.filter { isAllowedSource(it.url) }.forEach { s ->
            val title = s.title ?: s.language ?: "External"
            setAuthFor(s.url)
            mpv.command(arrayOf("sub-add", s.url, "auto", title, s.language ?: ""))
        }
        pending?.let { setAuthFor(it.url) }
        request.audioOrdinal?.let { selectAudio(it) }
        selectSubtitle(request.subtitle)
    }

    /**
     * mpv understands many protocols (file://, edl://, lavf://, memory://, ...). Streams and subtitles from the
     * server may only be http(s); the only local files it plays are this app's own downloads.
     */
    private fun isWebUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun isAllowedSource(url: String): Boolean {
        if (isWebUrl(url)) return true
        if (!url.startsWith("/")) return false
        val file = runCatching { File(url).canonicalFile }.getOrNull() ?: return false
        val roots = listOfNotNull(context.getExternalFilesDir(null), context.filesDir).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        return file.isFile && roots.any { file.path.startsWith(it + File.separator) }
    }

    /** The token goes in a request header, and only to the signed-in server - never into the URL. */
    private fun setAuthFor(url: String) {
        mpv.setPropertyString("http-header-fields", authHeaderFor(url) ?: "")
    }

    private data class Track(val id: Int, val type: String, val external: Boolean, val externalFile: String?)

    private fun tracks(): List<Track> {
        val count = mpv.getPropertyInt("track-list/count") ?: return emptyList()
        return (0 until count).mapNotNull { i ->
            val id = mpv.getPropertyInt("track-list/$i/id") ?: return@mapNotNull null
            val type = mpv.getPropertyString("track-list/$i/type") ?: return@mapNotNull null
            Track(
                id, type,
                mpv.getPropertyBoolean("track-list/$i/external") ?: false,
                mpv.getPropertyString("track-list/$i/external-filename"),
            )
        }
    }

    // libmpv is native: after release() every call would touch freed memory, so they all stop there.
    override fun play() { if (!released) mpv.setPropertyBoolean("pause", false) }
    override fun pause() { if (!released) mpv.setPropertyBoolean("pause", true) }

    override fun seekTo(ms: Long) {
        if (released) return
        _state.update { it.copy(positionMs = ms) }
        playedOn.reset()
        mpv.command(arrayOf("seek", "%.3f".format(java.util.Locale.US, ms.coerceAtLeast(0) / 1000.0), "absolute"))
    }

    override fun setSpeed(speed: Float) { if (!released) mpv.setPropertyDouble("speed", speed.toDouble()) }

    override fun selectAudio(ordinal: Int) {
        if (released) return
        val audio = tracks().filter { it.type == "audio" }
        audio.getOrNull(ordinal)?.let { mpv.setPropertyInt("aid", it.id) }
    }

    override fun selectSubtitle(selection: SubSelection) {
        if (released) return
        val subs = tracks().filter { it.type == "sub" }
        when (selection) {
            SubSelection.Off -> mpv.setPropertyString("sid", "no")
            is SubSelection.Embedded -> subs.filter { !it.external }.getOrNull(selection.ordinal)
                ?.let { mpv.setPropertyInt("sid", it.id) } ?: mpv.setPropertyString("sid", "no")
            is SubSelection.External -> {
                val url = pending?.externalSubs?.firstOrNull { it.jellyfinIndex == selection.jellyfinIndex }?.url
                subs.firstOrNull { it.external && it.externalFile == url }
                    ?.let { mpv.setPropertyInt("sid", it.id) }
            }
        }
    }

    override fun addExternalSubtitle(sub: ExternalSub) {
        if (released || !isWebUrl(sub.url)) return
        val req = pending ?: return
        pending = req.copy(externalSubs = req.externalSubs.filter { it.jellyfinIndex != sub.jellyfinIndex } + sub)
        val title = sub.title ?: sub.language ?: "External"
        // mpv adds and selects it straight away, without reopening the video.
        setAuthFor(sub.url)
        mpv.command(arrayOf("sub-add", sub.url, "select", title, sub.language ?: ""))
        setAuthFor(req.url)
    }

    override fun setSubtitleStyle(scale: Float, argb: Int) {
        if (released) return
        mpv.setPropertyDouble("sub-scale", scale.toDouble())
        mpv.setPropertyString("sub-color", "#%06X".format(java.util.Locale.US, argb and 0xFFFFFF))
    }

    override fun setSubtitleDelay(ms: Long) {
        if (released) return
        mpv.setPropertyDouble("sub-delay", ms / 1000.0)
    }

    override fun release() {
        if (released) return
        released = true
        runCatching {
            mpv.removeObserver(observer)
            mpv.removeLogObserver(logObserver)
            mpv.command(arrayOf("stop"))
            mpv.destroy()
        }
    }

    private fun attach(holder: SurfaceHolder) {
        if (released) return
        mpv.attachSurface(holder.surface)
        mpv.setOptionString("force-window", "yes")
        mpv.setPropertyString("vo", "gpu")
        surfaceAttached = true
    }

    private fun detach() {
        if (released || !surfaceAttached) return
        mpv.setPropertyString("vo", "null")
        mpv.setOptionString("force-window", "no")
        mpv.detachSurface()
        surfaceAttached = false
    }

    private fun applyResize(mode: ResizeMode) {
        if (released) return
        when (mode) {
            ResizeMode.FIT -> { mpv.setPropertyString("keepaspect", "yes"); mpv.setPropertyDouble("panscan", 0.0) }
            ResizeMode.ZOOM -> { mpv.setPropertyString("keepaspect", "yes"); mpv.setPropertyDouble("panscan", 1.0) }
            ResizeMode.FILL -> { mpv.setPropertyString("keepaspect", "no"); mpv.setPropertyDouble("panscan", 0.0) }
        }
    }

    @Composable
    override fun VideoSurface(modifier: Modifier, resizeMode: ResizeMode) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) = attach(holder)
                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            if (!released) mpv.setPropertyString("android-surface-size", "${width}x$height")
                        }
                        override fun surfaceDestroyed(holder: SurfaceHolder) = detach()
                    })
                }
            },
            modifier = modifier,
        )
        LaunchedEffect(resizeMode) { applyResize(resizeMode) }
    }

    companion object {
        /** Also the name of the looks ahead at what mpv is going to open. */
        const val USER_AGENT = "JellyCtrl mpv"

        private val USER_CA_DIR = File("/data/misc/user/0/cacerts-added")
        private const val PEM_BEGIN = "-----BEGIN CERTIFICATE-----"
        private const val PEM_END = "-----END CERTIFICATE-----"

        /** System CA files are PEM (with a text dump in front); user-added ones are stored as raw DER. */
        private fun toPem(bytes: ByteArray): String? {
            val text = String(bytes, Charsets.ISO_8859_1)
            val begin = text.indexOf(PEM_BEGIN)
            val end = text.indexOf(PEM_END)
            if (begin >= 0 && end > begin) return text.substring(begin, end + PEM_END.length)
            val cert = java.security.cert.CertificateFactory.getInstance("X.509")
                .generateCertificate(bytes.inputStream()) as java.security.cert.X509Certificate
            val b64 = android.util.Base64.encodeToString(cert.encoded, android.util.Base64.NO_WRAP).chunked(64).joinToString("\n")
            return "$PEM_BEGIN\n$b64\n$PEM_END"
        }

        /**
         * User-installed CAs, which the app's network security config trusts. Read through AndroidCAStore
         * (entries prefixed "user:"); the raw cacerts-added directory is tried too but is usually not readable.
         * Any failure just means no user CAs, never a weaker check.
         */
        private fun userCaPems(): List<String> {
            val fromStore = runCatching {
                val ks = java.security.KeyStore.getInstance("AndroidCAStore").apply { load(null) }
                ks.aliases().toList().filter { it.startsWith("user:") }.mapNotNull { alias ->
                    (ks.getCertificate(alias) as? java.security.cert.X509Certificate)?.let { runCatching { toPem(it.encoded) }.getOrNull() }
                }
            }.getOrNull().orEmpty()
            val fromDir = runCatching {
                USER_CA_DIR.listFiles()?.mapNotNull { f -> runCatching { toPem(f.readBytes()) }.getOrNull() }
            }.getOrNull().orEmpty()
            return (fromStore + fromDir).distinct()
        }

        /**
         * mpv uses its own TLS stack and can't see Android's trust store, so build a PEM bundle
         * from the system CA directory (plus user-installed CAs when readable, matching the app's
         * network security config) and point mpv at it.
         */
        fun caBundle(context: Context): File? {
            val out = File(context.filesDir, "mpv/cacert.pem")
            val stamp = File(context.filesDir, "mpv/cacert.user")
            val userPems = userCaPems()
            val userHash = userPems.sorted().joinToString("|").hashCode().toString()
            val sameUser = runCatching { stamp.readText() }.getOrNull() == userHash
            if (out.exists() && out.length() > 0 && sameUser && System.currentTimeMillis() - out.lastModified() < 30L * 24 * 3600 * 1000) return out
            val dirs = listOf(File("/apex/com.android.conscrypt/cacerts"), File("/system/etc/security/cacerts"))
            val certs = dirs.firstOrNull { it.isDirectory && (it.listFiles()?.isNotEmpty() == true) }?.listFiles() ?: return null
            return runCatching {
                out.parentFile?.mkdirs()
                val tmp = File(out.parentFile, "cacert.pem.tmp")
                tmp.bufferedWriter().use { w ->
                    certs.forEach { f ->
                        val pem = runCatching { toPem(f.readBytes()) }.getOrNull() ?: return@forEach
                        w.write(pem)
                        w.write("\n")
                    }
                    userPems.forEach { pem ->
                        w.write(pem)
                        w.write("\n")
                    }
                }
                if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
                runCatching { stamp.writeText(userHash) }
                out
            }.getOrNull()?.takeIf { it.length() > 0 }
        }
    }
}

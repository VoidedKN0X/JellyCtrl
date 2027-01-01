package com.vknxworks.jellyctrl.player

import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl

/**
 * Which servers an HLS list (.m3u8) sends the player to.
 *
 * mpv sends its request headers, and so the sign-in, with every piece of such a list, also when the piece lies on
 * another server. So a list is read here before mpv gets it, and mpv only plays it when everything in it lies on the
 * signed-in server. In doubt the answer is no: such a film plays with Media3, which signs in to that server only.
 */
internal object HlsPlaces {
    /** How much of the start of a film is looked at, to see whether it is a list. */
    const val HEAD_BYTES = 1024
    /** A longer list isn't read, and so not trusted. */
    const val MAX_LIST_BYTES = 1024 * 1024
    private const val MAX_SUBLISTS = 24
    const val TIME_PER_LIST_MS = 8_000L
    private const val TIME_ALL_MS = 12_000L

    enum class Start { FILM, LIST, OTHER_TEXT }

    class Names(val addresses: List<HttpUrl>, val areLists: Boolean)

    /**
     * What an answer starting with [head] is. A film is never plain text, so text that isn't a list (a DASH list, a
     * playlist of another kind) is something that could name other addresses too.
     */
    fun startOf(contentType: String?, head: ByteArray): Start {
        val type = contentType.orEmpty().lowercase()
        val text = String(head, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return when {
            "mpegurl" in type || text.startsWith("#EXTM3U", ignoreCase = true) -> Start.LIST
            text.isNotEmpty() && head.none { it in 0..8 || it in 14..31 } -> Start.OTHER_TEXT
            else -> Start.FILM
        }
    }

    // URI="..." or URI=... in any tag: keys, first pieces, other sound tracks, previews.
    private val URI_ATTRIBUTE = Regex("""[:,\s]URI\s*=\s*(?:"([^"]*)("?)|([^,]*))""", RegexOption.IGNORE_CASE)

    /** Every address in the list [text] that was read from [from], or null when it can't be read with certainty. */
    fun names(text: String, from: HttpUrl): Names? {
        val list = text.trimStart('\uFEFF')
        if (!list.trimStart().startsWith("#EXTM3U", ignoreCase = true) || '\u0000' in list) return null
        // Variables are put into addresses by some players and not by others.
        if ("#EXT-X-DEFINE" in list.uppercase()) return null
        val out = LinkedHashSet<HttpUrl>()
        var lists = false
        for (raw in list.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (!line.startsWith("#")) {
                out += from.resolve(line) ?: return null
                continue
            }
            if (!line.startsWith("#EXT", ignoreCase = true)) continue
            val tag = line.substringBefore(':').uppercase()
            if (tag == "#EXT-X-STREAM-INF" || tag == "#EXT-X-I-FRAME-STREAM-INF" || tag == "#EXT-X-MEDIA") lists = true
            if (tag == "#EXTINF") continue
            for (m in URI_ATTRIBUTE.findAll(line)) {
                val quoted = m.groups[1]
                if (quoted != null && m.groupValues[2].isEmpty()) return null
                val address = (quoted?.value ?: m.groupValues[3]).trim()
                // Players read a backslash in different ways.
                if (address.isEmpty() || '\\' in address) return null
                out += from.resolve(address) ?: return null
            }
        }
        return Names(out.toList(), lists)
    }

    /**
     * Whether the list at [url], and the lists it names, stay on the server that [own] knows. [read] gives a list's
     * text, or null when it can't be had: an error, a redirect, too long.
     */
    suspend fun staysOnServer(url: HttpUrl, own: (HttpUrl) -> Boolean, read: suspend (HttpUrl) -> String?): Boolean =
        withTimeoutOrNull(TIME_ALL_MS) {
            val first = read(url)?.let { names(it, url) } ?: return@withTimeoutOrNull false
            if (!first.addresses.all(own)) return@withTimeoutOrNull false
            if (!first.areLists) return@withTimeoutOrNull true
            if (first.addresses.size > MAX_SUBLISTS) return@withTimeoutOrNull false
            first.addresses.all { sub ->
                val names = read(sub)?.let { names(it, sub) }
                names != null && !names.areLists && names.addresses.all(own)
            }
        } ?: false
}

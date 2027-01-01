package com.vknxworks.jellyctrl.player

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsPlacesTest {
    private val at = "https://films.example.org:8920/videos/1/main.m3u8".toHttpUrl()
    private fun own(u: HttpUrl) = u.scheme == "https" && u.host == "films.example.org" && u.port == 8920

    private fun stays(vararg lists: Pair<String, String?>): Boolean = runBlocking {
        val byUrl = lists.toMap()
        HlsPlaces.staysOnServer(at, ::own) { byUrl[it.toString()] }
    }
    private fun one(body: String) = stays(at.toString() to "#EXTM3U\n$body")

    @Test fun `a list with its own pieces stays`() {
        assertTrue(one("#EXT-X-TARGETDURATION:4\n#EXTINF:4,\ns0.ts\n#EXTINF:4,\r\n/videos/1/s1.ts?x=1\r\n\r\nhttps://FILMS.example.org:8920/s2.ts\n#EXT-X-ENDLIST"))
        assertTrue(one("# only a remark http://other.example.org/\n#EXTINF:4,URI=\"http://other.example.org/\"\ns0.ts"))
        assertTrue(stays(at.toString() to "\uFEFF#EXTM3U\ns0.ts"))
    }

    @Test fun `a piece on another host, port or scheme leaves`() {
        for (piece in listOf("http://other.example.org/s0.ts", "https://other.example.org:8920/s0.ts", "//other.example.org/s0.ts", "HTTPS://other.example.org/s0.ts",
            "https://films.example.org/s0.ts", "https://films.example.org:8921/s0.ts", "http://films.example.org:8920/s0.ts", "https://films.example.org:8920@other.example.org/s0.ts",
            "\\\\other.example.org\\s0.ts", "  https://other.example.org/s0.ts", "file:///data/s0.ts", "data:text/plain,x")) {
            assertFalse(piece, one("#EXTINF:4,\ns0.ts\n#EXTINF:4,\n$piece\n#EXTINF:4,\ns2.ts"))
        }
    }

    @Test fun `addresses inside tags count`() {
        for (tag in listOf("#EXT-X-KEY:METHOD=AES-128,URI=\"%s\",IV=0x1", "#EXT-X-MAP:URI=\"%s\"", "#EXT-X-KEY:METHOD=AES-128,URI=%s", "#EXT-X-MAP:BYTERANGE=\"1@0\", uri = \"%s\"", "#EXT-X-PART:DURATION=1,URI=\"%s\"",
            "#EXT-X-PRELOAD-HINT:TYPE=PART,URI=\"%s\"", "#EXT-X-SESSION-KEY:METHOD=AES-128,URI=\"%s\"")) {
            assertFalse(tag, one(tag.format("https://other.example.org/k") + "\n#EXTINF:4,\ns0.ts"))
            assertTrue(tag, one(tag.format("k.bin") + "\n#EXTINF:4,\ns0.ts"))
        }
        // Two in one line, and quotes that don't close.
        assertFalse(one("#EXT-X-KEY:METHOD=AES-128,URI=\"k\",X=\"1\",URI=\"https://other.example.org/k\"\ns0.ts"))
        assertFalse(one("#EXT-X-KEY:METHOD=AES-128,URI=\"k\ns0.ts"))
        assertFalse(one("#EXT-X-KEY:METHOD=AES-128,URI=\"http:\\/\\/other.example.org/k\"\ns0.ts"))
    }

    @Test fun `the lists a list names are read too`() {
        val main = at.toString() to "#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",URI=\"audio.m3u8\"\n#EXT-X-STREAM-INF:BANDWIDTH=1,AUDIO=\"a\"\nlow.m3u8\n#EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=1,URI=\"i.m3u8\""
        val dir = "https://films.example.org:8920/videos/1/"
        val good = "#EXTM3U\n#EXTINF:4,\ns0.ts"
        val bad = "#EXTM3U\n#EXTINF:4,\nhttp://other.example.org/s0.ts"
        assertTrue(stays(main, dir + "audio.m3u8" to good, dir + "low.m3u8" to good, dir + "i.m3u8" to good))
        for (n in listOf("audio.m3u8", "low.m3u8", "i.m3u8")) {
            val all = mapOf(dir + "audio.m3u8" to good, dir + "low.m3u8" to good, dir + "i.m3u8" to good)
            assertFalse(n, stays(main, *(all + (dir + n to bad)).toList().toTypedArray()))
            assertFalse("$n can't be read", stays(main, *(all - (dir + n)).toList().toTypedArray()))
            // A third level.
            assertFalse("$n names lists", stays(main, *(all + (dir + n to main.second!!)).toList().toTypedArray()))
        }
        assertFalse(stays(at.toString() to "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nhttps://other.example.org/low.m3u8"))
    }

    @Test fun `what can't be read with certainty leaves`() {
        assertFalse(stays(at.toString() to null))
        assertFalse(stays(at.toString() to "<html>Sign in</html>"))
        assertFalse(stays(at.toString() to "#EXTM3U\ns0.ts\u0000http://other.example.org/"))
        assertFalse(one("#EXT-X-DEFINE:NAME=\"h\",VALUE=\"https://other.example.org\"\n{\$h}/s0.ts"))
        assertFalse(one((1..40).joinToString("\n") { "#EXT-X-STREAM-INF:BANDWIDTH=$it\n$it.m3u8" }))
        assertNull(HlsPlaces.names("", at))
        assertNotNull(HlsPlaces.names("#EXTM3U", at))
    }

    @Test fun `a server that doesn't answer in time counts as leaving`() = runBlocking {
        val t0 = System.nanoTime()
        assertFalse(HlsPlaces.staysOnServer(at, ::own) { delay(60_000); "#EXTM3U\ns0.ts" })
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 50_000)
    }

    @Test fun `films, lists and other text are told apart by their start`() {
        fun s(type: String?, b: ByteArray) = HlsPlaces.startOf(type, b)
        val film = HlsPlaces.Start.FILM; val list = HlsPlaces.Start.LIST; val text = HlsPlaces.Start.OTHER_TEXT
        assertEquals(list, s("video/mp4", "#EXTM3U\n#EXTINF".toByteArray()))
        assertEquals(list, s(null, "\uFEFF\n#extm3u".toByteArray()))
        assertEquals(list, s("application/vnd.apple.mpegurl; charset=utf-8", "x".toByteArray()))
        assertEquals(list, s("audio/x-mpegURL", ByteArray(0)))
        assertEquals(text, s("video/mp4", "<?xml version=\"1.0\"?><MPD>".toByteArray()))
        assertEquals(text, s(null, "[playlist]\nFile1=http://other.example.org/".toByteArray()))
        assertEquals(text, s(null, "# mpv EDL v0\nhttp://other.example.org/é".toByteArray(Charsets.ISO_8859_1)))
        assertEquals(film, s(null, ByteArray(0)))
        assertEquals(film, s("text/plain", byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 1)))
        assertEquals(film, s(null, byteArrayOf(0, 0, 0, 0x20) + "ftypisom".toByteArray()))
        assertEquals(film, s(null, "fLaC".toByteArray() + byteArrayOf(0, 0, 0, 34)))
        assertEquals(film, s(null, "ID3".toByteArray() + byteArrayOf(3, 0, 0)))
        assertEquals(film, s(null, "RIFF".toByteArray() + byteArrayOf(1, 2, 3, 4) + "AVI ".toByteArray()))
    }
}

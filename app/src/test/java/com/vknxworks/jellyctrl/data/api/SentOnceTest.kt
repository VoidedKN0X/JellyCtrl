package com.vknxworks.jellyctrl.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** A server that takes a change and ends the connection without an answer must have got it once. */
class SentOnceTest {
    /** How many times the server took a change ([kept]: over a connection that was used before). */
    private fun taken(kept: Boolean, change: suspend (Int, OkHttpClient) -> Unit): Int {
        val taken = AtomicInteger()
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (true) {
                val c = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    runCatching {
                        val r = c.getInputStream().bufferedReader()
                        while (true) {
                            val head = generateSequence { r.readLine()?.ifEmpty { null } }.toList().ifEmpty { break }
                            if (!head[0].startsWith("GET")) {
                                repeat(head.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0) { r.read() }
                                taken.incrementAndGet()
                                break
                            }
                            c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${PONG.length}\r\n\r\n$PONG".toByteArray())
                        }
                    }
                    runCatching { c.close() }
                }
            }
        }
        val http = OkHttpClient()
        try {
            runBlocking {
                if (kept) runCatching { (1..3).map { async(Dispatchers.IO) { client(server.localPort, http).getText("System/Info/Public") } }.awaitAll() }
                val error = runCatching { change(server.localPort, http) }.exceptionOrNull()
                assertTrue(error != null) // Its text needs the app, which a unit test has not.
            }
        } finally {
            server.close()
        }
        return taken.get()
    }

    private fun client(port: Int, http: OkHttpClient) = JellyfinClient("http://127.0.0.1:$port", "token", "u1", "d1", "phone", http)

    @Test fun aChangeGoesOutOnce() {
        for (kept in listOf(false, true)) {
            assertEquals(1, taken(kept) { port, http -> client(port, http).addToPlaylist("1", listOf("2")) })
            assertEquals(1, taken(kept) { port, http -> client(port, http).restartServer() })
            assertEquals(1, taken(kept) { port, http -> client(port, http).deleteItem("1") })
            assertEquals(1, taken(kept) { port, http -> client(port, http).setPlayed("1", true) })
            assertEquals(1, taken(kept) { port, http -> client(port, http).setPlayed("1", false) })
            assertEquals(1, taken(kept) { port, http -> client(port, http).setFavorite("1", true) })
            assertEquals(1, taken(kept) { port, http -> client(port, http).reportStart(PLACE) })
            assertEquals(1, taken(kept) { port, http -> client(port, http).reportStopped(PLACE) })
            for (path in listOf("Ready", "Buffering", "Pause", "Unpause", "Seek", "NextItem")) {
                assertEquals(path, 1, taken(kept) { port, http -> client(port, http).postUnit("SyncPlay/$path") })
            }
        }
    }

    /** The place while something plays, and SyncPlay's delay, use the kept connection; after the server ended it they still arrive. */
    @Test fun whatIsSaidAgainAndAgainKeepsItsConnection() {
        val connections = AtomicInteger()
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                while (true) {
                    val c = runCatching { server.accept() }.getOrNull() ?: break
                    connections.incrementAndGet()
                    thread(isDaemon = true) {
                        runCatching {
                            c.soTimeout = 1000 // Ends the connection after a second without a request.
                            val r = c.getInputStream().bufferedReader()
                            while (true) {
                                val head = generateSequence { r.readLine()?.ifEmpty { null } }.toList().ifEmpty { break }
                                repeat(head.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0) { r.read() }
                                seen += head[0].substringBeforeLast(' ')
                                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".toByteArray())
                            }
                        }
                        runCatching { c.close() }
                    }
                }
            }
            val api = client(server.localPort, OkHttpClient())
            runBlocking {
                repeat(5) { api.reportProgress(PLACE) }
                repeat(3) { api.postUnit("SyncPlay/Ping") }
                assertEquals(1, connections.get())
                Thread.sleep(2500)
                api.reportProgress(PLACE)
            }
        }
        assertEquals(2, connections.get())
        assertEquals(List(5) { "POST /Sessions/Playing/Progress" } + List(3) { "POST /SyncPlay/Ping" } + "POST /Sessions/Playing/Progress", seen.toList())
    }

    /** A proxy's sign-in page with "200 OK" isn't the server's answer; an empty one, {} and true are. */
    @Test fun aWebPageIsNoAnswer() {
        fun error(answer: String): Throwable? = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                val c = runCatching { server.accept() }.getOrNull() ?: return@thread
                val r = c.getInputStream().bufferedReader()
                val head = generateSequence { r.readLine()?.ifEmpty { null } }.toList()
                repeat(head.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0) { r.read() }
                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${answer.length}\r\n\r\n$answer".toByteArray())
                c.close()
            }
            runBlocking { runCatching { client(server.localPort, OkHttpClient()).deleteItem("1") }.exceptionOrNull() }
        }
        for (answer in listOf("", "{}", "true")) assertEquals(answer, null, error(answer))
        assertTrue(error("\n<!doctype html><html><body>Sign in</body></html>") != null)
    }

    private companion object {
        const val PONG = "{}"
        val PLACE = ProgressReport("1", null, null, 10, false, "DirectPlay", null, null)
    }
}

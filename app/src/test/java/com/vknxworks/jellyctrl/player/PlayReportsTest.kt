package com.vknxworks.jellyctrl.player

import com.sun.net.httpserver.HttpServer
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.ProgressReport
import com.vknxworks.jellyctrl.data.api.reportProgress
import com.vknxworks.jellyctrl.data.api.reportStart
import com.vknxworks.jellyctrl.data.api.reportStopped
import com.vknxworks.jellyctrl.player.PlayReports.Kind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** With a slow server: reports arrive in the order they happened, "stopped" last. */
class PlayReportsTest {
    private val got = Collections.synchronizedList(ArrayList<String>())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val threads = Executors.newCachedThreadPool()
    private val end = CountDownLatch(1)
    @Volatile private var slow: (String) -> Unit = { Thread.sleep(150) }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = threads
        createContext("/") { ex ->
            val body = ex.requestBody.readBytes().decodeToString()
            fun of(name: String) = Regex("\"$name\":\"?([^\",}]*)").find(body)!!.groupValues[1]
            val what = "${of("ItemId")} ${ex.requestURI.path.substringAfterLast('/')} ${of("PositionTicks")}"
            got += what
            runCatching {
                slow(what)
                ex.sendResponseHeaders(204, -1)
            }
            ex.close()
        }
        start()
    }
    private val client = JellyfinClient("http://127.0.0.1:${server.address.port}", "token", "u1", "d1", "phone", OkHttpClient())

    @After fun close() {
        scope.cancel()
        end.countDown()
        server.stop(0)
        threads.shutdownNow()
    }

    private fun PlayReports.tell(kind: Kind, id: String, at: Long, done: suspend () -> Unit = {}, failed: () -> Unit = {}) {
        val r = ProgressReport(itemId = id, mediaSourceId = id, playSessionId = null, positionTicks = at, isPaused = false, playMethod = "DirectPlay", audioStreamIndex = null, subtitleStreamIndex = null)
        send(kind, id, done, failed) {
            when (kind) {
                Kind.START -> client.reportStart(r)
                Kind.PROGRESS -> client.reportProgress(r)
                Kind.STOP -> client.reportStopped(r)
            }
        }
    }

    private suspend fun until(what: () -> Boolean) = withTimeout(10_000) { while (!what()) delay(5) }

    @Test fun onlyTheNewestPlaceIsSentAndStoppedComesLast() = runBlocking {
        val reports = PlayReports(scope)
        reports.tell(Kind.START, "a", 0)
        reports.tell(Kind.PROGRESS, "a", 10)
        reports.tell(Kind.PROGRESS, "a", 20)
        until { "a Progress 20" in got }
        reports.tell(Kind.PROGRESS, "a", 30)
        reports.tell(Kind.STOP, "a", 40)
        until { "a Stopped 40" in got }
        delay(400)
        assertEquals(listOf("a Playing 0", "a Progress 20", "a Stopped 40"), got.toList())
    }

    @Test fun theNextFilmStartsAfterTheFirstStopped() = runBlocking {
        repeat(20) { round ->
            got.clear()
            slow = { Thread.sleep(if ("Stopped" in it) 60 else 5) }
            val reports = PlayReports(scope)
            reports.tell(Kind.PROGRESS, "a", 10)
            reports.tell(Kind.STOP, "a", 20)
            reports.tell(Kind.START, "b", 0)
            reports.tell(Kind.PROGRESS, "b", 5)
            until { "b Progress 5" in got }
            assertEquals("round $round", listOf("a Stopped 20", "b Playing 0", "b Progress 5"), got.filter { it != "a Progress 10" })
            assertTrue(got.indexOf("a Progress 10") <= 0)
        }
    }

    @Test fun aReportWithoutAnAnswerHoldsStoppedUpForItsOwnTimeOnly() = runBlocking {
        slow = { if ("Progress" in it) end.await(20, TimeUnit.SECONDS) }
        val reports = PlayReports(scope, limitMs = 300)
        var failed = 0
        reports.tell(Kind.PROGRESS, "a", 10, failed = { failed++ })
        until { got.size == 1 }
        val from = System.nanoTime()
        reports.tell(Kind.STOP, "a", 20)
        until { "a Stopped 20" in got }
        assertTrue((System.nanoTime() - from) / 1_000_000 < 3_000)
        until { failed == 1 }
    }

    @Test fun aSlowStoppedIsNotGivenUpAndHoldsTheNextFilmForItsOwnTimeOnly() = runBlocking {
        val answer = CountDownLatch(1)
        slow = { if ("Stopped" in it) answer.await(20, TimeUnit.SECONDS) }
        val reports = PlayReports(scope, limitMs = 300)
        var done = 0
        reports.tell(Kind.STOP, "a", 20, done = { done++ })
        reports.tell(Kind.START, "b", 0)
        until { "b Playing 0" in got }
        assertEquals(listOf("a Stopped 20", "b Playing 0"), got.toList())
        assertEquals(0, done)
        answer.countDown()
        until { done == 1 }
    }
}

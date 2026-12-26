package com.vknxworks.jellyctrl.data.download

import com.vknxworks.jellyctrl.data.api.ApiException
import com.vknxworks.jellyctrl.data.crypto.DataKeyStore
import com.vknxworks.jellyctrl.data.crypto.KeyWrapper
import com.vknxworks.jellyctrl.player.PlayReports
import com.vknxworks.jellyctrl.player.PlayReports.Kind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

/** A place in a download that didn't reach the server is kept, but never goes over a newer one. */
class OfflineProgressStoreTest {
    private object Hardware : KeyWrapper {
        override fun wrap(plain: ByteArray) = plain.reversedArray()
        override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
    }

    private val dir = Files.createTempDirectory("progress").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private fun open() = OfflineProgressStore(dir, scope, DataKeyStore(dir, Hardware)) {}

    @After fun close() {
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
        dir.deleteRecursively()
    }

    private suspend fun until(what: () -> Boolean) = withTimeout(10_000) { while (!what()) delay(5) }
    private fun OfflineProgressStore.places() = pending.value.map { it.positionTicks }

    /** What the two players do with a report made at [at]. */
    private fun PlayReports.tell(store: OfflineProgressStore, kind: Kind, at: Long, failed: () -> Unit = {}, post: suspend () -> Unit) =
        send(kind, "film", failed = { store.record("a", "film", at, 100, at); failed() }) {
            post()
            store.arrived("a", "film", at)
        }

    @Test fun howFarHangsAndStoppedArrivesNothingIsKept() = runBlocking {
        for (cancelLate in listOf(false, true)) {
            val store = open()
            val reports = PlayReports(scope, limitMs = 100)
            val gaveUp = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            reports.tell(store, Kind.PROGRESS, 10, failed = { gaveUp.complete(Unit) }) {
                try { awaitCancellation() } finally { if (cancelLate) runBlocking { stopped.await(); delay(50) } }
            }
            reports.tell(store, Kind.STOP, 40) { }
            reports.send(Kind.STOP, "other") { stopped.complete(Unit) }
            withTimeout(10_000) { gaveUp.await(); stopped.await() }
            delay(150)
            assertEquals("late: $cancelLate", emptyList<Long>(), store.places())
        }
    }

    @Test fun bothFailTheLaterPlaceIsKeptInEitherOrder() = runBlocking {
        val store = open()
        val reports = PlayReports(scope)
        reports.tell(store, Kind.PROGRESS, 10) { throw IOException() }
        reports.tell(store, Kind.STOP, 40) { throw IOException() }
        until { store.places() == listOf(40L) }
        store.record("a", "other", 40, 100, at = 40)
        store.record("a", "other", 10, 100, at = 10)
        until { store.places().size == 2 }
        delay(100)
        assertEquals(listOf(40L, 40L), store.places())
    }

    @Test fun aProxysPageDropsNothing() = runBlocking {
        val store = open()
        store.record("a", "film", 40, 100, at = 40)
        until { store.places().size == 1 }
        for (code in listOf(400, 401, 403, 404)) assertFalse(store.flush("a") { _, _ -> throw ApiException(code, "", page = true) })
        delay(100)
        assertEquals(listOf(40L), store.places())
        assertTrue(store.flush("a") { _, _ -> throw ApiException(403, "") })
        until { store.places().isEmpty() }
    }

    @Test fun whatTheSyncSentCountsAsArrived() = runBlocking {
        val store = open()
        val sent = ArrayList<Long>()
        val told = ArrayList<Long>()
        store.onSent = { told += it.at }
        store.record("a", "film", 40, 100, at = 40)
        store.record("a", "gone", 40, 100, at = 40)
        until { store.places().size == 2 }
        assertTrue(store.flush("a") { p, u -> if (p.itemId == "gone") throw ApiException(404, "") else sent += u.positionTicks })
        assertEquals(listOf(40L), sent)
        assertEquals("a 404 isn't told as arrived", listOf(40L), told)
        until { store.places().isEmpty() }
        // An older report that only fails now.
        store.record("a", "film", 10, 100, at = 10)
        store.record("a", "gone", 10, 100, at = 10)
        until { store.places().isNotEmpty() }
        delay(100)
        assertEquals(listOf("gone"), store.pending.value.map { it.itemId })
    }

    @Test fun theSyncWaitsItsTurnAndLeavesOutWhatIsOldByThen() = runBlocking {
        val store = open()
        val reports = PlayReports(scope)
        store.inLine = reports::turn
        store.record("a", "film", 10, 100, at = 10)
        until { store.places().size == 1 }
        val answer = CompletableDeferred<Unit>()
        reports.tell(store, Kind.STOP, 40) { answer.await() }
        val sync = async(Dispatchers.Default) { store.flush("a") { _, _ -> error("an old place went over a newer one") } }
        delay(100)
        answer.complete(Unit)
        assertTrue(withTimeout(10_000) { sync.await() })
        assertEquals(emptyList<Long>(), store.places())
    }

    @Test fun watchedLaterOnAnotherDeviceHolds() = runBlocking {
        val store = open()
        val told = ArrayList<Long>()
        store.onSent = { told += it.at }
        store.record("a", "film", 40, 100, at = 40)
        store.record("a", "other", 40, 100, at = 40)
        until { store.places().size == 2 }
        val sent = ArrayList<String>()
        assertTrue(store.flush("a", playedAt = { if (it == "film") 60_041 else 60_040 }) { p, _ -> sent += p.itemId })
        assertEquals(listOf("other"), sent)
        assertEquals(1, told.size)
        assertEquals(emptyList<Long>(), store.places())
        // No answer to the question: nothing is sent and nothing dropped.
        store.record("a", "film", 50, 100, at = 50)
        until { store.places().size == 1 }
        assertFalse(store.flush("a", playedAt = { throw IOException() }) { p, _ -> sent += p.itemId })
        assertEquals(1, sent.size)
        assertEquals(listOf(50L), store.places())
    }

    @Test fun nothingIsKeptForAnAccountThatSignedOut() = runBlocking {
        val store = open()
        var out = false
        store.mayKeep = { it != "a" || !out }
        store.record("a", "film", 40, 100, at = 40)
        until { store.places().size == 1 }
        out = true
        store.forget("a")
        store.record("a", "film", 50, 100, at = 50)
        store.record("b", "film", 60, 100, at = 60)
        until { 60L in store.places() }
        delay(100)
        assertEquals(listOf(60L), store.places())
    }

    @Test fun whatWaitedFromBeforeGoesWhenANewerPlaceArrivesAndOnlyThat() = runBlocking {
        val store = open()
        store.record("a", "film", 10, 100, at = 10)
        store.record("a", "other", 20, 100, at = 20)
        store.record("b", "film", 30, 100, at = 30)
        until { store.places().size == 3 }
        store.arrived("a", "film", 5)
        delay(100)
        assertEquals(listOf(10L, 20L, 30L), store.places())
        store.arrived("a", "film", 40)
        until { store.places() == listOf(20L, 30L) }
        // One that is watched after that, and doesn't arrive, waits again.
        store.record("a", "film", 50, 100, at = 50)
        until { 50L in store.places() }
        until { dir.list()!!.contains("offline-progress.json") }
        delay(300)
        val again = open()
        until { again.places().isNotEmpty() }
        assertTrue(again.places().containsAll(listOf(20L, 30L, 50L)) && again.places().size == 3)
    }

    @Test fun aSongHeardToItsEndHoldsWhenItIsPlayedAgain() = runBlocking {
        val store = open()
        store.record("a", "song", 100, 100, at = 1_000, heard = true)
        until { store.places().size == 1 }
        // The connection is back while it plays again.
        store.arrived("a", "song", 200_000)
        delay(50)
        assertEquals(listOf(100L), store.places())
        val sent = ArrayList<Pair<Long, Boolean>>()
        assertTrue(store.flush("a", { 199_000 }) { p, u -> sent += p.at to u.played })
        // The time of the second time stays on the server.
        assertEquals(listOf(199_000L to true), sent)
        assertEquals(emptyList<Long>(), store.places())
    }

    @Test fun markedByHandGoesOverASongHeardToItsEnd() = runBlocking {
        val store = open()
        store.record("a", "song", 100, 100, at = 1_000, heard = true)
        until { store.places().size == 1 }
        store.arrived("a", "song", 2_000, hand = true)
        until { store.places().isEmpty() }
        // Heard again after that.
        store.record("a", "song", 100, 100, at = 3_000, heard = true)
        until { store.places().size == 1 }
    }
}

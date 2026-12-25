package com.vknxworks.jellyctrl.data.download

import com.vknxworks.jellyctrl.data.crypto.DataKeyStore
import com.vknxworks.jellyctrl.data.crypto.KeyWrapper
import com.vknxworks.jellyctrl.player.PlayReports
import com.vknxworks.jellyctrl.player.PlayReports.Kind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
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
}

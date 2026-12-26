package com.vknxworks.jellyctrl.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * What the server is told about playing (started, how far, stopped), one at a time and in the order it happened, for the
 * film player and the music together. Two reports side by side could overtake each other: the server then remembered an
 * older place, or heard "how far" after "stopped". Call [send] from the main thread.
 */
class PlayReports(private val scope: CoroutineScope, private val limitMs: Long = 20_000) {
    enum class Kind { START, PROGRESS, STOP }

    private val line = Mutex()
    /** The last report asked for, per item. */
    private val newest = HashMap<String, Long>()
    private var count = 0L

    /** Runs [post] in the same line, at most [limitMs]: what else is sent about playing can't overtake it. Throws what it throws. */
    suspend fun turn(post: suspend () -> Unit) = line.withLock { withTimeoutOrNull(limitMs) { post(); true } ?: throw IOException("no answer") }.let { }

    /**
     * Sends [post] when it's its turn; [done] after it arrived, not in line, [failed] when it didn't. "How far" is left out
     * when a newer report about [id] already waits, because that one knows better. A report without an answer holds the next
     * up for [limitMs] at most: "stopped" then goes on beside the others, anything else is given up.
     */
    fun send(kind: Kind, id: String, done: suspend () -> Unit = {}, failed: () -> Unit = {}, post: suspend () -> Unit) {
        val mine = synchronized(newest) { (++count).also { newest[id] = it } }
        // Up to its place in line at once, on the caller's thread: whoever calls first is first.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            line.withLock {
                if (kind == Kind.PROGRESS && synchronized(newest) { newest[id] } != mine) return@launch
                val sending = scope.launch {
                    runCatching { post() }.onSuccess { scope.launch { runCatching { done() } } }.onFailure { failed() }
                }
                if (withTimeoutOrNull(limitMs) { sending.join() } == null && kind != Kind.STOP) sending.cancel()
            }
            synchronized(newest) { if (newest[id] == mine) newest.remove(id) }
        }
    }
}

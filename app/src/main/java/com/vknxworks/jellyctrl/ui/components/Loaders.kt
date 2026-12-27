package com.vknxworks.jellyctrl.ui.components
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import com.vknxworks.jellyctrl.ui.theme.CtrlColors
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vknxworks.jellyctrl.data.api.ApiException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.UnknownHostException
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

fun Throwable.friendlyMessage(): String = com.vknxworks.jellyctrl.data.api.JellyfinClient.redact(rawFriendlyMessage())

private fun Throwable.rawFriendlyMessage(): String = when (this) {
    is ApiException -> message ?: str(R.string.server_error)
    is UnknownHostException -> str(R.string.can_t_reach_the_server_check)
    // Saving something encrypted failed: nothing to do with the server or the network.
    is java.security.GeneralSecurityException, is java.security.ProviderException, is com.vknxworks.jellyctrl.data.auth.StorageBusyException -> str(R.string.storage_no_save)
    is java.net.ConnectException -> str(R.string.connection_refused_is_the_server_running)
    is java.net.SocketTimeoutException -> str(R.string.the_server_took_too_long_to)
    is javax.net.ssl.SSLException -> str(R.string.tls_failed, message ?: str(R.string.certificate_problem))
    is com.vknxworks.jellyctrl.data.api.LeftOutException -> str(R.string.server_left_out)
    is com.vknxworks.jellyctrl.data.NotSavedException -> str(R.string.not_saved_on_phone)
    is IOException -> message ?: str(R.string.network_error)
    else -> message ?: this::class.simpleName ?: str(R.string.something_went_wrong)
}

/** Loads a value once and keeps it for the life of the screen's back stack entry. */
class Loader<T>(private val scope: CoroutineScope, private val block: suspend () -> T) {
    var state by mutableStateOf<Load<T>>(Load.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set
    private var job: Job? = null

    val value: T? get() = (state as? Load.Ok<T>)?.value

    init {
        reload()
    }

    /** Re-fetch. A silent reload keeps the current content on screen while it runs. */
    fun reload(silent: Boolean = false) {
        job?.cancel()
        if (!silent || state !is Load.Ok) state = Load.Loading
        refreshing = silent
        job = scope.launch {
            try {
                state = Load.Ok(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!silent || state !is Load.Ok) state = Load.Err(e.friendlyMessage())
            } finally {
                refreshing = false
            }
        }
    }

    fun set(value: T) {
        state = Load.Ok(value)
    }
}

/** Incrementally loaded list for big libraries. */
class PagedLoader<T>(
    private val scope: CoroutineScope,
    private val pageSize: Int = 100,
    private val fetch: suspend (start: Int, limit: Int) -> Pair<List<T>, Int>,
) {
    val items = mutableStateListOf<T>()
    var total by mutableStateOf(-1)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null
    // Bumped whenever a load starts or is cancelled, so a cancelled load can't clear the next one's busy flag.
    private var generation = 0

    val endReached: Boolean get() = total >= 0 && items.size >= total

    init {
        loadMore()
    }

    fun loadMore() {
        if (loading || endReached) return
        loading = true
        val gen = ++generation
        job = scope.launch {
            try {
                val (page, count) = fetch(items.size, pageSize)
                items.addAll(page)
                total = if (page.isEmpty()) items.size else count
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = e.friendlyMessage()
            } finally {
                if (gen == generation) loading = false
            }
        }
    }

    /**
     * Re-fetches everything already loaded and swaps it in at once, so the grid keeps its scroll position.
     * Used after a watched or favourite change, when a full [refresh] would jump back to the top.
     */
    fun reloadInPlace() {
        if (items.isEmpty()) {
            refresh()
            return
        }
        job?.cancel()
        val count = items.size
        loading = true
        val gen = ++generation
        job = scope.launch {
            try {
                val (page, total0) = fetch(0, count)
                items.clear()
                items.addAll(page)
                total = if (page.size < count) page.size else total0
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Keep what's on screen; the next scroll or pull will try again.
            } finally {
                if (gen == generation) loading = false
            }
        }
    }

    /** Changes matching items in place without a network call. */
    fun patch(transform: (T) -> T) {
        for (i in items.indices) {
            val next = transform(items[i])
            if (next != items[i]) items[i] = next
        }
    }

    fun refresh() {
        job?.cancel()
        generation++
        loading = false
        items.clear()
        total = -1
        error = null
        loadMore()
    }
}

class LoaderStore : ViewModel() {
    val map = mutableMapOf<String, Any>()
}

@Composable
fun <T> rememberLoader(key: String, block: suspend () -> T): Loader<T> {
    val store: LoaderStore = viewModel()
    @Suppress("UNCHECKED_CAST")
    return remember(key) { store.map.getOrPut("L:$key") { Loader(store.viewModelScope, block) } as Loader<T> }
}

@Composable
fun <T> rememberPagedLoader(key: String, pageSize: Int = 100, fetch: suspend (Int, Int) -> Pair<List<T>, Int>): PagedLoader<T> {
    val store: LoaderStore = viewModel()
    @Suppress("UNCHECKED_CAST")
    return remember(key) { store.map.getOrPut("P:$key") { PagedLoader(store.viewModelScope, pageSize, fetch) } as PagedLoader<T> }
}

@Composable
fun <T> LoadContent(
    loader: Loader<T>,
    modifier: Modifier = Modifier,
    /** Shown above the message when it couldn't be loaded: what works without the server. */
    withoutServer: (@Composable () -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    when (val s = loader.state) {
        is Load.Loading -> LoadingView(modifier)
        is Load.Err -> if (withoutServer == null) {
            ErrorView(s.message, modifier) { loader.reload() }
        } else {
            // One page that scrolls: with large text or in landscape there may be little room left for the message.
            Column(modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                withoutServer()
                ErrorView(s.message) { loader.reload() }
            }
        }
        is Load.Ok -> content(s.value)
    }
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.AccentText, trackColor = CtrlColors.ProgressTrack, strokeWidth = 3.dp) }
}

@Composable
fun ErrorView(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    MessageView(Icons.Outlined.ErrorOutline, stringResource(R.string.couldn_t_load_this), message, modifier, actionLabel = onRetry?.let { stringResource(R.string.retry) }, onAction = onRetry)
}

@Composable
fun MessageView(
    icon: ImageVector,
    title: String,
    body: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    // Clear of the floating bottom bar, and scrolling when large text or a short window doesn't fit it all.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().padding(bottom = LocalBottomClearance.current)) {
        // Inside a parent that already scrolls (unbounded height), no scrolling of its own: nested scrolling crashes.
        val minHeight = maxHeight
        val scroll = if (constraints.hasBoundedHeight) {
            Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).heightIn(min = minHeight)
        } else {
            Modifier
        }
    Box(Modifier.fillMaxWidth().then(scroll).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(CtrlColors.Surface).border(1.dp, CtrlColors.Outline, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (body != null) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (actionLabel != null && onAction != null) {
                CtrlSecondaryButton(actionLabel, onClick = onAction, minHeight = 48.dp)
            }
        }
    }
    }
}

/**
 * Calls [onChange] for watched or favourite changes this screen hasn't seen yet, including ones made on
 * another screen while this one was waiting in the back stack. [onChange] gets the change, or null when
 * several happened at once and the screen should simply reload.
 */
@Composable
fun OnUserDataChange(key: String, onChange: (com.vknxworks.jellyctrl.data.api.UserDataChange?) -> Unit) {
    val store: LoaderStore = viewModel()
    val latest by androidx.compose.runtime.rememberUpdatedState(onChange)
    val slot = "U:$key"
    remember(key) { store.map.getOrPut(slot) { com.vknxworks.jellyctrl.data.api.UserDataEvents.seq } }
    androidx.compose.runtime.LaunchedEffect(key) {
        com.vknxworks.jellyctrl.data.api.UserDataEvents.changes.collect { ch ->
            if (ch == null) return@collect
            val seen = store.map[slot] as? Long ?: 0L
            if (ch.seq <= seen) return@collect
            store.map[slot] = ch.seq
            latest(if (ch.seq == seen + 1) ch else null)
        }
    }
}

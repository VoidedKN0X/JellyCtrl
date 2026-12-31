package com.vknxworks.jellyctrl.ui.downloads

import com.vknxworks.jellyctrl.ui.components.textLines
import com.vknxworks.jellyctrl.ui.theme.pulseBackground
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.download.DownloadEntry
import com.vknxworks.jellyctrl.data.download.DownloadStatus
import com.vknxworks.jellyctrl.player.PlayerActivity
import com.vknxworks.jellyctrl.ui.components.ArtImage
import com.vknxworks.jellyctrl.ui.components.LoadingView
import com.vknxworks.jellyctrl.ui.components.MessageView
import com.vknxworks.jellyctrl.ui.components.ScreenTopBar
import com.vknxworks.jellyctrl.ui.nav.UnreadableData
import com.vknxworks.jellyctrl.ui.components.formatBytes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.ui.components.CtrlAlertDialog
import com.vknxworks.jellyctrl.ui.components.CtrlListItem
import com.vknxworks.jellyctrl.ui.components.CtrlProgressBar


@Composable
fun DownloadsScreen() {
    val context = LocalContext.current
    val c = context.container
    val entries by c.downloads.entries.collectAsStateWithLifecycle()
    val loaded by c.downloads.loaded.collectAsStateWithLifecycle()
    // The download list (or the saved offline positions) is encrypted and can't be opened.
    val unreadable by c.dataUnreadable.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<DownloadEntry?>(null) }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.pulseBackground(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            ScreenTopBar(stringResource(R.string.downloads)) {
                if (entries.isNotEmpty()) {
                    Text(
                        formatBytes(c.downloads.usedBytes()),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                }
            }
        },
    ) { padding ->
        // The list is still being read (and decrypted): not "nothing downloaded" yet.
        if (!loaded) {
            LoadingView(Modifier.padding(padding))
            return@Scaffold
        }
        // Not "nothing downloaded" either: say what happened, with "Try again" and "Start empty". Only this page
        // shows it; the rest of the app keeps working.
        if (unreadable) {
            UnreadableData(Modifier.padding(padding))
            return@Scaffold
        }
        if (entries.isEmpty()) {
            MessageView(
                Icons.Outlined.DownloadForOffline,
                stringResource(R.string.nothing_downloaded),
                stringResource(R.string.download_a_film_an_episode_a),
                Modifier.padding(padding),
            )
            return@Scaffold
        }
        val sorted = entries.sortedWith(compareBy<DownloadEntry> { it.status == DownloadStatus.DONE }.thenBy { it.seriesName ?: it.name }.thenBy { it.item.parentIndexNumber ?: 0 }.thenBy { it.item.indexNumber ?: 0 })
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(sorted, key = { it.itemId }) { e ->
                val item = e.item
                val poster = c.downloads.poster(e)?.takeIf { it.exists() }
                CtrlListItem(
                    headlineContent = { Text(if (e.seriesName != null) "${e.seriesName} · ${e.name}" else e.name, maxLines = textLines(2), overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            val status = when (e.status) {
                                DownloadStatus.DONE -> listOfNotNull(
                                    formatBytes(e.totalBytes),
                                    if (e.converted) stringResource(R.string.download_converted_x, formatBitrate(e.bitrate)) else stringResource(R.string.original_file),
                                    e.subtitles.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.x_subtitles, it, it) },
                                ).joinToString(" · ")
                                DownloadStatus.RUNNING -> stringResource(R.string.x_x_of_x, (e.progress * 100).toInt(), formatBytes(e.downloadedBytes), formatBytes(e.totalBytes))
                                DownloadStatus.QUEUED -> if (settings.downloadWifiOnly) stringResource(R.string.waiting_for_wi_fi_or_queue) else stringResource(R.string.queued)
                                DownloadStatus.PAUSED -> stringResource(R.string.paused)
                                DownloadStatus.FAILED -> stringResource(R.string.failed_x, e.error ?: stringResource(R.string.unknown_error))
                            }
                            Text(status, style = MaterialTheme.typography.bodySmall)
                            if (e.status == DownloadStatus.RUNNING) {
                                CtrlProgressBar(progress = { e.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), drawStopIndicator = {})
                            }
                        }
                    },
                    leadingContent = {
                        Box(Modifier.width(if (item.type == "Episode") 96.dp else 56.dp).aspectRatio(if (item.type == "Episode") 16f / 9f else if (item.mediaType == "Audio") 1f else 2f / 3f).clip(RoundedCornerShape(10.dp))) {
                            ArtImage(poster?.let { android.net.Uri.fromFile(it).toString() }, Modifier.fillMaxSize(), placeholderText = e.name)
                        }
                    },
                    trailingContent = {
                        Row {
                            if (e.status == DownloadStatus.FAILED || e.status == DownloadStatus.PAUSED) {
                                IconButton(onClick = { c.downloads.retry(e.itemId, settings.downloadWifiOnly) }) { Icon(Icons.Outlined.Refresh, stringResource(R.string.retry)) }
                            }
                            IconButton(onClick = { confirmDelete = e }) { Icon(Icons.Outlined.Delete, stringResource(R.string.delete)) }
                        }
                    },
                    modifier = Modifier.clickable(enabled = e.status == DownloadStatus.DONE) {
                        if (item.mediaType == "Audio") c.music.playItems(listOf(item), 0)
                        else PlayerActivity.start(context, e.itemId)
                    },
                )
            }
        }
    }

    confirmDelete?.let { e ->
        com.vknxworks.jellyctrl.ui.lock.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (e.status == DownloadStatus.DONE) stringResource(R.string.delete_download) else stringResource(R.string.cancel_download)) },
            scrolls = true,
            text = { Text(e.name) },
            confirmButton = { TextButton(onClick = { c.downloads.cancel(e.itemId); confirmDelete = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.keep)) } },
        )
    }
}

/** A download's bitrate for the list: Mbps for video, kbps for music. */
private fun formatBitrate(bps: Long): String =
    if (bps >= 1_000_000) com.vknxworks.jellyctrl.str(R.string.x_mbps, (bps / 1_000_000).toString()) else com.vknxworks.jellyctrl.str(R.string.x_kbps, bps / 1000)

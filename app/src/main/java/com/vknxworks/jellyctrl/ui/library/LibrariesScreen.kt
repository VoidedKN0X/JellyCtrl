package com.vknxworks.jellyctrl.ui.library

import com.vknxworks.jellyctrl.ui.components.textLines
import com.vknxworks.jellyctrl.ui.theme.CtrlShapes
import com.vknxworks.jellyctrl.ui.theme.CtrlColors
import com.vknxworks.jellyctrl.ui.components.CtrlSectionLabel
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.jellyctrl.ui.components.LocalBottomClearance
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.userViews
import com.vknxworks.jellyctrl.data.download.DownloadStatus
import com.vknxworks.jellyctrl.ui.components.ArtImage
import com.vknxworks.jellyctrl.ui.components.Group
import com.vknxworks.jellyctrl.ui.components.GroupRow
import com.vknxworks.jellyctrl.ui.components.LoadContent
import com.vknxworks.jellyctrl.ui.components.MessageView
import com.vknxworks.jellyctrl.ui.components.TabTitle
import com.vknxworks.jellyctrl.ui.components.rememberLoader
import com.vknxworks.jellyctrl.ui.nav.DownloadsRoute
import com.vknxworks.jellyctrl.ui.nav.FavoritesRoute
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import com.vknxworks.jellyctrl.ui.theme.Gutter
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import androidx.compose.ui.res.pluralStringResource

/** The Library tab: every library as a tile, plus favourites and downloads. */
@Composable
fun LibrariesScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val client = c.api
    val loader = rememberLoader("libraries") { client.userViews() }
    val downloads by c.downloads.entries.collectAsStateWithLifecycle()
    val ready = downloads.count { it.status == DownloadStatus.DONE }
    // The download list can't be opened: the row says so instead of "nothing saved"; its page explains.
    val downloadsUnreadable by c.dataUnreadable.collectAsStateWithLifecycle()

    val downloadsRow: @Composable () -> Unit = {
        GroupRow(
            stringResource(R.string.downloads),
            if (downloadsUnreadable) stringResource(R.string.unreadable_downloads_row) else if (ready == 0) stringResource(R.string.nothing_saved_for_offline_yet) else pluralStringResource(R.plurals.ready_to_watch_offline, ready, ready),
            icon = Icons.Outlined.Download,
            showChevron = true,
            onClick = { nav.navigate(DownloadsRoute) },
        )
    }

    PullToRefreshBox(loader.refreshing, onRefresh = { loader.reload(silent = true) }, modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        LoadContent(
            loader,
            withoutServer = {
                Column(Modifier.padding(horizontal = Gutter)) {
                    TabTitle(stringResource(R.string.library), padded = false)
                    Group(padded = false) { downloadsRow() }
                }
            },
        ) { views ->
            val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            com.vknxworks.jellyctrl.ui.nav.ScrollToTopOnReselect(com.vknxworks.jellyctrl.ui.nav.LibrariesRoute, grid)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(300.dp),
                state = grid,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 32.dp + LocalBottomClearance.current),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { TabTitle(stringResource(R.string.library), padded = false, label = pluralStringResource(R.plurals.count_libraries_label, views.size, views.size).uppercase()) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Group(padded = false) {
                            GroupRow(stringResource(R.string.favourites), icon = Icons.Filled.Favorite, showChevron = true, onClick = { nav.navigate(FavoritesRoute) })
                            downloadsRow()
                    }
                }
                if (views.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        MessageView(Icons.Outlined.VideoLibrary, stringResource(R.string.no_libraries_yet), stringResource(R.string.libraries_you_have_access_to_will))
                    }
                }
                items(views, key = { it.id }) { v ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(CtrlShapes.Card)
                            .border(1.dp, CtrlColors.Outline, CtrlShapes.Card)
                            .clickable { nav.openItem(v) },
                    ) {
                        ArtImage(
                            v.imageTags["Primary"]?.let { client.imageUrl(v.id, "Primary", it, 800) },
                            Modifier.fillMaxSize(),
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(0.35f to Color.Transparent, 1f to CtrlColors.Background.copy(alpha = 0.88f))
                            )
                        )
                        Column(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            libraryKindLabel(v.collectionType)?.let { CtrlSectionLabel(it, color = CtrlColors.Muted) }
                            Text(
                                v.name.orEmpty(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = CtrlColors.Text,
                                maxLines = textLines(1),
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The kind of library in the app's language ("Shows", not the server's "tvshows"); nothing for a kind the app doesn't know. */
@Composable
private fun libraryKindLabel(collectionType: String?): String? {
    val id = when (collectionType?.lowercase()) {
        "movies" -> R.string.kind_movies
        "tvshows" -> R.string.kind_shows
        "music" -> R.string.kind_music
        "musicvideos" -> R.string.kind_music_videos
        "playlists" -> R.string.kind_playlists
        "boxsets" -> R.string.kind_collections
        "books" -> R.string.kind_books
        "homevideos", "photos" -> R.string.kind_photos
        "livetv" -> R.string.live_tv
        "mixed" -> R.string.mixed
        else -> return null
    }
    return stringResource(id)
}

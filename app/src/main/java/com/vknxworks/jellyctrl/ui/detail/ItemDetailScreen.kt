package com.vknxworks.jellyctrl.ui.detail
import com.vknxworks.jellyctrl.ui.components.textLines
import com.vknxworks.jellyctrl.ui.theme.EggKind
import com.vknxworks.jellyctrl.ui.theme.rememberEgg

import com.vknxworks.jellyctrl.ui.theme.pulseBackground
import com.vknxworks.jellyctrl.ui.components.CtrlIconSquare
import com.vknxworks.jellyctrl.ui.components.CtrlSectionLabel
import com.vknxworks.jellyctrl.ui.components.CtrlStatusDot
import com.vknxworks.jellyctrl.ui.components.CtrlProgressBar
import com.vknxworks.jellyctrl.ui.components.ctrlSurface
import com.vknxworks.jellyctrl.ui.components.ctrlTopDivider
import com.vknxworks.jellyctrl.ui.theme.CtrlColors
import com.vknxworks.jellyctrl.ui.theme.CtrlShapes
import com.vknxworks.jellyctrl.ui.theme.CtrlType
import androidx.compose.foundation.border
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import com.vknxworks.jellyctrl.ui.components.SubtitleSearchSheet
import com.vknxworks.jellyctrl.ui.nav.ArrCtrlLink
import com.vknxworks.jellyctrl.ui.nav.SeerrCtrlLink
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.jellyctrl.MainActivity
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.data.api.BaseItemDto
import com.vknxworks.jellyctrl.data.api.ItemQuery
import com.vknxworks.jellyctrl.data.api.JellyfinClient
import com.vknxworks.jellyctrl.data.api.MediaSourceInfo
import com.vknxworks.jellyctrl.data.api.MediaStream
import com.vknxworks.jellyctrl.data.api.deleteItem
import com.vknxworks.jellyctrl.data.api.episodes
import com.vknxworks.jellyctrl.data.api.item
import com.vknxworks.jellyctrl.data.api.items
import com.vknxworks.jellyctrl.data.api.localTrailers
import com.vknxworks.jellyctrl.data.api.nextUp
import com.vknxworks.jellyctrl.data.api.playlistItems
import com.vknxworks.jellyctrl.data.api.refreshItem
import com.vknxworks.jellyctrl.data.api.removeFromPlaylist
import com.vknxworks.jellyctrl.data.api.seasons
import com.vknxworks.jellyctrl.data.api.setFavorite
import com.vknxworks.jellyctrl.ui.components.DownloadOptionsSheet
import com.vknxworks.jellyctrl.ui.components.askHowMuchToDownload
import com.vknxworks.jellyctrl.data.api.similar
import com.vknxworks.jellyctrl.data.api.specialFeatures
import com.vknxworks.jellyctrl.data.api.ticksToMs
import com.vknxworks.jellyctrl.data.download.DownloadStatus
import com.vknxworks.jellyctrl.player.PlayerActivity
import com.vknxworks.jellyctrl.ui.components.AddToPlaylistDialog
import com.vknxworks.jellyctrl.ui.components.ArtImage
import com.vknxworks.jellyctrl.ui.components.ArtProgress
import com.vknxworks.jellyctrl.ui.components.GroupRow
import com.vknxworks.jellyctrl.ui.components.ItemActionsSheet
import com.vknxworks.jellyctrl.ui.components.ItemRow
import com.vknxworks.jellyctrl.ui.components.LoadContent
import com.vknxworks.jellyctrl.ui.components.LoadingView
import com.vknxworks.jellyctrl.ui.components.MetaRow
import com.vknxworks.jellyctrl.ui.components.PillButton
import com.vknxworks.jellyctrl.ui.components.RoundAction
import com.vknxworks.jellyctrl.ui.components.RoundActionCell
import com.vknxworks.jellyctrl.ui.components.SectionHeader
import com.vknxworks.jellyctrl.ui.components.backdropImage
import com.vknxworks.jellyctrl.ui.components.downloadItemWith
import com.vknxworks.jellyctrl.ui.components.formatClock
import com.vknxworks.jellyctrl.ui.components.formatRuntime
import com.vknxworks.jellyctrl.ui.components.friendlyMessage
import com.vknxworks.jellyctrl.ui.components.landscapeImage
import com.vknxworks.jellyctrl.ui.components.logoImage
import com.vknxworks.jellyctrl.ui.components.primaryImage
import com.vknxworks.jellyctrl.ui.components.rememberLoader
import com.vknxworks.jellyctrl.ui.components.resumeProgress
import com.vknxworks.jellyctrl.ui.components.timeLeft
import com.vknxworks.jellyctrl.ui.nav.EditMetadataRoute
import com.vknxworks.jellyctrl.ui.nav.ItemRoute
import com.vknxworks.jellyctrl.ui.nav.ListRoute
import com.vknxworks.jellyctrl.ui.nav.LocalNavigator
import com.vknxworks.jellyctrl.ui.theme.ArtworkTint
import com.vknxworks.jellyctrl.ui.theme.Gutter
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str
import androidx.compose.ui.res.pluralStringResource
import com.vknxworks.jellyctrl.plural
import com.vknxworks.jellyctrl.ui.components.CtrlAlertDialog
import com.vknxworks.jellyctrl.ui.components.CtrlSheet


/** Everything a detail page shows, loaded in parallel. */
private data class Detail(
    val item: BaseItemDto,
    val seasons: List<BaseItemDto> = emptyList(),
    val episodes: List<BaseItemDto> = emptyList(),
    val nextUp: BaseItemDto? = null,
    val similar: List<BaseItemDto> = emptyList(),
    val extras: List<BaseItemDto> = emptyList(),
    val children: List<BaseItemDto> = emptyList(),
    val filmography: List<BaseItemDto> = emptyList(),
)

private suspend fun loadDetail(client: JellyfinClient, id: String): Detail = coroutineScope {
    val item = client.item(id)
    when (item.type) {
        "Series" -> {
            val seasons = async { client.seasons(id) }
            val next = async { runCatching { client.nextUp(1, seriesId = id).firstOrNull() }.getOrNull() }
            val similar = async { runCatching { client.similar(id) }.getOrDefault(emptyList()) }
            val extras = async { client.specialFeatures(id) }
            Detail(item, seasons = seasons.await(), nextUp = next.await(), similar = similar.await(), extras = extras.await())
        }
        "Season" -> Detail(item, episodes = client.episodes(item.seriesId ?: item.parentId ?: id, id))
        "Episode" -> {
            val eps = async {
                val sid = item.seriesId
                if (sid != null) runCatching { client.episodes(sid, item.seasonId) }.getOrDefault(emptyList()) else emptyList()
            }
            Detail(item, episodes = eps.await())
        }
        "MusicAlbum" -> {
            val tracks = client.items(
                ItemQuery(parentId = id, recursive = true, includeItemTypes = listOf("Audio"), sortBy = listOf("ParentIndexNumber", "IndexNumber", "SortName")),
                limit = 500,
            ).items
            val similar = async { runCatching { client.similar(id) }.getOrDefault(emptyList()) }
            Detail(item, children = tracks, similar = similar.await())
        }
        "MusicArtist" -> {
            val albums = async {
                client.items(
                    ItemQuery(albumArtistIds = listOf(id), includeItemTypes = listOf("MusicAlbum"), sortBy = listOf("ProductionYear", "SortName"), sortOrder = "Descending"),
                    limit = 200,
                ).items
            }
            val appears = async {
                client.items(
                    ItemQuery(artistIds = listOf(id), includeItemTypes = listOf("MusicAlbum"), sortBy = listOf("ProductionYear", "SortName"), sortOrder = "Descending"),
                    limit = 200,
                ).items
            }
            val similar = async { runCatching { client.similar(id) }.getOrDefault(emptyList()) }
            val own = albums.await()
            Detail(item, children = own, filmography = appears.await().filter { a -> own.none { it.id == a.id } }, similar = similar.await())
        }
        "Playlist" -> Detail(item, children = client.playlistItems(id))
        "BoxSet" -> Detail(
            item,
            children = client.items(ItemQuery(parentId = id, recursive = false, sortBy = listOf("ProductionYear", "SortName")), limit = 500).items,
        )
        "Person" -> Detail(
            item,
            filmography = client.items(
                ItemQuery(personIds = listOf(id), includeItemTypes = listOf("Movie", "Series", "MusicVideo"), sortBy = listOf("ProductionYear", "SortName"), sortOrder = "Descending"),
                limit = 300,
            ).items,
        )
        else -> {
            val similar = async { runCatching { client.similar(id) }.getOrDefault(emptyList()) }
            val extras = async { client.specialFeatures(id) + client.localTrailers(id) }
            Detail(item, similar = similar.await(), extras = extras.await())
        }
    }
}

private val SQUARE_TYPES = setOf("MusicAlbum", "MusicArtist", "Playlist", "Audio")
private val VIDEO_TYPES = setOf("Movie", "Episode", "Video", "MusicVideo", "Recording", "Trailer")

@Composable
fun ItemDetailScreen(id: String) {
    val c = LocalContext.current.container
    val client = c.api
    val nav = LocalNavigator.current
    val loader = rememberLoader("detail-$id") { loadDetail(client, id) }
    // Watched/favourite changes made here or on any other screen refresh the page (series progress, episode dots).
    com.vknxworks.jellyctrl.ui.components.OnUserDataChange("detail-$id") { loader.reload(silent = true) }
    val item = loader.value?.item
    val seed: androidx.compose.ui.graphics.Color? = null

    ArtworkTint(seed) {
        Box(Modifier.fillMaxSize().pulseBackground()) {
            LoadContent(loader) { d -> DetailBody(d, client) { loader.reload(silent = true) } }
            CtrlIconSquare(
                Icons.AutoMirrored.Outlined.ArrowBack,
                stringResource(R.string.back),
                onClick = nav::back,
                modifier = Modifier.statusBarsPadding().padding(start = Gutter, top = 8.dp),
                container = CtrlColors.Surface.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun DetailBody(d: Detail, client: JellyfinClient, reload: () -> Unit) {
    val cur = d.item
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    var menuItem by remember { mutableStateOf<BaseItemDto?>(null) }

    // Series pages show one season's episodes at a time, starting with the season you're up to.
    var seasonId by rememberSaveable(cur.id) { mutableStateOf(d.nextUp?.seasonId ?: d.seasons.firstOrNull()?.id) }
    val seasonEpisodes = if (cur.type == "Series" && seasonId != null) {
        rememberLoader("eps-${cur.id}-$seasonId") { client.episodes(cur.id, seasonId) }
    } else null
    // The season's episode list loads separately from the page, so it needs its own refresh after a change.
    if (seasonEpisodes != null) {
        com.vknxworks.jellyctrl.ui.components.OnUserDataChange("eps-${cur.id}-$seasonId") { seasonEpisodes.reload(silent = true) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        val widthDp = maxWidth.value
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item("hero") {
                when {
                    cur.type == "Person" -> PersonHeader(cur, client)
                    cur.type in SQUARE_TYPES -> SquareHeader(cur, client)
                    else -> Hero(cur, client, wide, widthDp)
                }
            }
            item("actions") {
                Column(Modifier.padding(horizontal = Gutter).widthIn(max = 760.dp)) {
                    ActionsBlock(d, reload)
                }
            }
            when (cur.type) {
                "Series" -> {
                    if (d.seasons.isNotEmpty()) {
                        item("season-chips") { SeasonChips(d.seasons, seasonId) { seasonId = it } }
                        val eps = seasonEpisodes?.value
                        if (eps == null) {
                            item("eps-loading") { Box(Modifier.fillMaxWidth().height(160.dp)) { LoadingView() } }
                        } else {
                            items(eps, key = { "sep-" + it.id }) { ep ->
                                EpisodeRow(ep, client, onClick = { nav.openItem(ep) }, onPlay = { nav.play(ep) }, onLong = { menuItem = ep })
                            }
                        }
                    }
                }
                "Season" -> {
                    item("eps-header") { SectionHeader(pluralStringResource(R.plurals.count_episodes, d.episodes.size, d.episodes.size)) }
                    items(d.episodes, key = { "ep-" + it.id }) { ep ->
                        EpisodeRow(ep, client, onClick = { nav.openItem(ep) }, onPlay = { nav.play(ep) }, onLong = { menuItem = ep })
                    }
                }
                "MusicAlbum", "Playlist" -> trackList(d, client, reload) { menuItem = it }
                "MusicArtist" -> {
                    item("albums") { ItemRow(stringResource(R.string.albums), d.children, client, nav::openItem, onLongItem = { menuItem = it }) }
                    item("appears") { ItemRow(stringResource(R.string.appears_on), d.filmography, client, nav::openItem) }
                }
                "BoxSet" -> item("children") { ItemRow(stringResource(R.string.in_this_collection), d.children, client, nav::openItem, onLongItem = { menuItem = it }) }
                "Person" -> item("films") { ItemRow(stringResource(R.string.known_for), d.filmography, client, nav::openItem, onLongItem = { menuItem = it }) }
                else -> {
                    if (cur.type == "Episode" && d.episodes.size > 1) {
                        item("season") {
                            ItemRow(
                                cur.seasonName ?: stringResource(R.string.more_from_this_season),
                                d.episodes.filter { it.id != cur.id }, client, nav::openItem, landscape = true,
                                onMore = { cur.seasonId?.let { nav.navigate(ItemRoute(it)) } },
                            )
                        }
                    }
                    item("chapters") {
                        ChaptersRow(cur.id, cur.chapters, client) { ch ->
                            PlayerActivity.start(ctx, cur.id, startMs = ch.startPositionTicks.ticksToMs())
                        }
                    }
                }
            }
            if (cur.type != "Person") {
                item("cast") { PeopleRow(stringResource(R.string.cast_and_crew), cur.people, client) { p -> nav.navigate(ItemRoute(p.id)) } }
            }
            item("extras") { ItemRow(stringResource(R.string.extras), d.extras, client, nav::openItem, landscape = true) }
            item("similar") { ItemRow(stringResource(R.string.more_like_this), d.similar, client, nav::openItem, onLongItem = { menuItem = it }) }
            item("info") {
                val source = cur.mediaSources.firstOrNull()
                if (source != null && cur.mediaType == "Video") MediaInfoBlock(source.mediaStreams, source.container, source.size)
            }
            if (cur.externalUrls.isNotEmpty()) {
                item("links") {
                    Column {
                        SectionHeader(stringResource(R.string.links))
                        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(cur.externalUrls.filter { it.url != null }.distinctBy { it.url }, key = { it.url.orEmpty() }) { link ->
                                Text(
                                    link.name ?: stringResource(R.string.link),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier
                                        .clip(CtrlShapes.Chip)
                                        .background(CtrlColors.Surface)
                                        .border(1.dp, CtrlColors.ControlOutline, CtrlShapes.Chip)
                                        .clickable { link.url?.let { u -> openWebLink(ctx, u) } }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    menuItem?.let { ItemActionsSheet(it, onDismiss = { menuItem = null }) }
}

// ---------- headers ----------

@Composable
private fun Hero(item: BaseItemDto, client: JellyfinClient, wide: Boolean, widthDp: Float) {
    val nav = LocalNavigator.current
    val bg = MaterialTheme.colorScheme.background
    val image = if (item.type == "Episode") client.landscapeImage(item, 1280) else client.backdropImage(item, if (wide) 1920 else 1280)
    val heightDp = if (wide) (widthDp * 0.45f).coerceIn(360f, 560f) else (widthDp * 1.05f).coerceIn(380f, 520f)
    Box(Modifier.fillMaxWidth().height(heightDp.dp)) {
        ArtImage(image ?: client.primaryImage(item, 900), Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.55f),
                    0.2f to Color.Transparent,
                    0.55f to bg.copy(alpha = 0.45f),
                    1f to bg,
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = Gutter).padding(bottom = 12.dp).widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (item.type == "Episode" || item.type == "Season") {
                CtrlSectionLabel(
                    item.seriesName.orEmpty(),
                    color = CtrlColors.AccentText,
                    modifier = Modifier.clickable { item.seriesId?.let { nav.navigate(ItemRoute(it)) } }.padding(vertical = 4.dp),
                )
            } else {
                item.type?.let { CtrlSectionLabel(typeLabel(it), color = CtrlColors.AccentText) }
            }
            val logo = if (item.type == "Episode") null else client.logoImage(item, 800)
            if (logo != null) {
                ArtImage(logo, Modifier.fillMaxWidth(if (wide) 0.55f else 0.7f).height(88.dp), contentScale = ContentScale.Fit)
            } else {
                Text(
                    item.name.orEmpty(),
                    style = if (wide) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineLarge,
                    maxLines = textLines(3),
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val episodeLine = if (item.type == "Episode") {
                listOfNotNull(
                    item.parentIndexNumber?.let { stringResource(R.string.season_x, it) },
                    item.indexNumber?.let { stringResource(R.string.episode_x, it) },
                ).joinToString(", ")
            } else null
            MetaRow(listOfNotNull(episodeLine) + metaParts(item))
        }
    }
}

@Composable
private fun SquareHeader(item: BaseItemDto, client: JellyfinClient) {
    val nav = LocalNavigator.current
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 56.dp, start = Gutter, end = Gutter, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth(0.68f)
                .aspectRatio(1f)
                .clip(CtrlShapes.Hero)
                .border(1.dp, CtrlColors.Outline, CtrlShapes.Hero),
        ) {
            ArtImage(client.primaryImage(item, 700), Modifier.fillMaxSize(), placeholderText = item.name)
        }
        Spacer(Modifier.height(8.dp))
        Text(item.name.orEmpty(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = textLines(3), overflow = TextOverflow.Ellipsis)
        if (item.type == "MusicAlbum") {
            val artist = item.albumArtists.firstOrNull()
            Text(
                (artist?.name ?: item.albumArtist.orEmpty()).uppercase(),
                style = CtrlType.LabelStrong.copy(fontSize = 12.sp),
                color = CtrlColors.AccentText,
                modifier = Modifier.clickable { artist?.id?.let { nav.navigate(ItemRoute(it)) } },
            )
        }
        MetaRow(metaParts(item, withEnd = false))
    }
}

@Composable
private fun PersonHeader(item: BaseItemDto, client: JellyfinClient) {
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 56.dp, start = Gutter, end = Gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(168.dp).clip(CtrlShapes.Hero).border(1.dp, CtrlColors.Outline, CtrlShapes.Hero)) {
            ArtImage(client.primaryImage(item, 400), Modifier.fillMaxSize(), placeholderText = item.name)
        }
        Spacer(Modifier.height(16.dp))
        Text(item.name.orEmpty(), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        airDateText(item)?.let {
            Text(stringResource(R.string.born_x, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- actions ----------

@Composable
private fun ActionsBlock(d: Detail, reload: () -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val item = d.item
    val scope = rememberCoroutineScope()
    val downloads by c.downloads.entries.collectAsStateWithLifecycle()
    val dl = downloads.firstOrNull { it.itemId == item.id }
    var more by remember { mutableStateOf(false) }
    var tracksOpen by remember { mutableStateOf(false) }
    var subSearch by remember { mutableStateOf(false) }

    val sources = item.mediaSources
    // The chosen version, audio and subtitles survive turning the phone and a change of language or text size:
    // kept as plain ids ("-1" = subtitles off), valid for the version they were chosen for.
    var keptSource by androidx.compose.runtime.saveable.rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var keptAudio by androidx.compose.runtime.saveable.rememberSaveable(item.id) { mutableStateOf<Int?>(null) }
    var keptSub by androidx.compose.runtime.saveable.rememberSaveable(item.id) { mutableStateOf<Int?>(null) }
    var source by remember(item.id) { mutableStateOf(sources.firstOrNull { it.id == keptSource } ?: sources.firstOrNull()) }
    // After a reload (a subtitle was just downloaded) the chosen version's streams come from the fresh item.
    val streams = (sources.firstOrNull { it.id == source?.id } ?: source)?.mediaStreams ?: item.mediaStreams
    val audioStreams = streams.filter { it.type == "Audio" }
    val subStreams = streams.filter { it.type == "Subtitle" }
    var audio by remember(item.id, source?.id) {
        val kept = keptAudio.takeIf { keptSource == source?.id }
        mutableStateOf(audioStreams.firstOrNull { it.index == (kept ?: source?.defaultAudioStreamIndex) } ?: audioStreams.firstOrNull())
    }
    var sub by remember(item.id, source?.id) {
        val kept = keptSub.takeIf { keptSource == source?.id }
        mutableStateOf(subStreams.firstOrNull { it.index == (kept ?: source?.defaultSubtitleStreamIndex) })
    }
    androidx.compose.runtime.SideEffect {
        keptSource = source?.id
        keptAudio = audio?.index
        keptSub = sub?.index ?: -1
    }

    // Shown straight away on tap; the server's answer (or an error) settles it.
    var played by remember(item.id, item.userData?.played) { mutableStateOf(item.userData?.played == true) }
    // Easter egg: marking a film as watched for the 10th time. Uses the play count already on this page: no request.
    val egg = rememberEgg()
    val popcorn = stringResource(R.string.egg_tenth_watch)
    var fav by remember(item.id, item.userData?.isFavorite) { mutableStateOf(item.userData?.isFavorite == true) }
    var busy by remember(item.id) { mutableStateOf(false) }
    val resumeMs = item.userData?.playbackPositionTicks?.ticksToMs() ?: 0L
    val isVideo = item.mediaType == "Video" || item.type in VIDEO_TYPES
    val isAudioSet = item.type in setOf("MusicAlbum", "Playlist") && d.children.firstOrNull()?.mediaType == "Audio"
    // Subtitle providers on the server work on movies, episodes and other videos that have a file.
    val canSearchSubs = isVideo && item.type !in setOf("TvChannel", "Program", "Recording") && item.locationType != "Virtual" && sources.isNotEmpty()
    val arrLink = remember(item.id, item.providerIds) { ArrCtrlLink.linkFor(item)?.takeIf { ArrCtrlLink.installed(context) } }
    // Only offered when SeerrCtrl is installed and Jellyfin knows the title's TMDB id.
    val seerrLink = remember(item.id, item.providerIds) { SeerrCtrlLink.linkFor(item)?.takeIf { SeerrCtrlLink.installed(context) } }

    // Success needs no reload here: setPlayed/setFavorite announce the change and the page refreshes itself.
    fun toggle(undo: () -> Unit, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { block() }
                .onFailure {
                    undo()
                    Toast.makeText(context, it.friendlyMessage(), Toast.LENGTH_SHORT).show()
                }
            busy = false
        }
    }

    fun playVideo(fromStart: Boolean) = PlayerActivity.start(
        context, item.id,
        startMs = if (fromStart) 0 else null,
        mediaSourceId = source?.id,
        audioIndex = audio?.index,
        subtitleIndex = sub?.index ?: -1,
    )

    var downloadOptions by remember { mutableStateOf(false) }

    fun download() {
        if (dl?.status == DownloadStatus.DONE) {
            Toast.makeText(context, str(R.string.already_downloaded), Toast.LENGTH_SHORT).show()
            return
        }
        // The download list can't be opened: nothing new can be saved in it. The Downloads page explains.
        if (com.vknxworks.jellyctrl.ui.components.downloadsUnreadable(context, c)) return
        if (askHowMuchToDownload(item)) {
            downloadOptions = true
            return
        }
        (context as? MainActivity)?.ensureNotificationPermission()
        scope.launch {
            val n = runCatching { downloadItemWith(c, item) }.getOrElse { 0 }
            Toast.makeText(context, if (n == 0) str(R.string.couldn_t_start_the_download) else plural(R.plurals.downloading_items, n, n), Toast.LENGTH_SHORT).show()
        }
    }

    com.vknxworks.jellyctrl.ui.components.KeepRow(more || tracksOpen || subSearch || downloadOptions)
    if (downloadOptions) DownloadOptionsSheet(item) { downloadOptions = false }

    Column(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 4.dp)) {
        if (item.type != "Person") {
            val label = when {
                item.type == "Series" && d.nextUp != null -> {
                    val n = d.nextUp
                    if (n.parentIndexNumber != null && n.indexNumber != null) stringResource(R.string.play_s_x_e_x, n.parentIndexNumber, n.indexNumber) else stringResource(R.string.play)
                }
                resumeMs > 0 && isVideo -> stringResource(R.string.resume_from_x, formatClock(resumeMs))
                isAudioSet || item.type == "MusicArtist" -> stringResource(R.string.play)
                else -> stringResource(R.string.play)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    label,
                    icon = Icons.Filled.PlayArrow,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        when {
                            isVideo -> playVideo(false)
                            item.type == "Series" && d.nextUp != null -> nav.play(d.nextUp)
                            isAudioSet -> c.music.playItems(d.children, 0)
                            else -> nav.play(item)
                        }
                    },
                )
                item.resumeProgress()?.let { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CtrlProgressBar({ p }, Modifier.weight(1f), color = CtrlColors.Accent)
                        Spacer(Modifier.width(12.dp))
                        Text(item.timeLeft().orEmpty(), style = CtrlType.Mono, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (item.type != "Person") {
                RoundActionCell(Icons.Outlined.Check, if (played) stringResource(R.string.watched) else stringResource(R.string.mark_watched), {
                    val target = !played
                    played = target
                    if (WatchEgg.fires(item.type, target, item.userData?.playCount ?: 0)) egg.fire(popcorn, EggKind.Confetti)
                    toggle({ played = !target }) { c.setPlayed(item.id, target) }
                }, active = played)
            }
            RoundActionCell(
                if (fav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                stringResource(R.string.favourite),
                {
                    val target = !fav
                    fav = target
                    toggle({ fav = !target }) { c.api.setFavorite(item.id, target) }
                },
                active = fav,
            )
            if ((isVideo && item.canDownload) || item.type in setOf("Season", "Series", "MusicAlbum")) {
                RoundActionCell(
                    if (dl?.status == DownloadStatus.DONE) Icons.Outlined.DownloadDone else Icons.Outlined.Download,
                    when (dl?.status) {
                        DownloadStatus.DONE -> stringResource(R.string.downloaded)
                        DownloadStatus.RUNNING, DownloadStatus.QUEUED -> stringResource(R.string.downloading)
                        else -> stringResource(R.string.download)
                    },
                    ::download,
                    active = dl?.status == DownloadStatus.DONE,
                )
            }
            if (item.remoteTrailers.isNotEmpty()) {
                RoundActionCell(Icons.Outlined.Movie, stringResource(R.string.trailer), {
                    item.remoteTrailers.firstOrNull()?.url?.let { openWebLink(context, it) }
                })
            }
            RoundActionCell(Icons.Outlined.MoreHoriz, stringResource(R.string.more), { more = true })
        }

        if (isVideo && source != null && (audioStreams.size > 1 || subStreams.isNotEmpty() || sources.size > 1 || canSearchSubs)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .ctrlSurface()
                    .clickable { tracksOpen = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Subtitles, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(audio?.label() ?: stringResource(R.string.default_audio), style = MaterialTheme.typography.bodyMedium, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                    Text(
                        sub?.let { stringResource(R.string.subtitles_x, it.label()) } ?: stringResource(R.string.subtitles_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = textLines(1),
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item.taglines.firstOrNull()?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        item.overview?.takeIf { it.isNotBlank() }?.let {
            ExpandableText(it.replace(Regex("<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), ""))
        }
        if (item.genres.isNotEmpty()) TagRow(item.genres) { g -> nav.navigate(ListRoute(g, "genre", g)) }

        val directors = item.people.filter { it.type == "Director" }.mapNotNull { it.name }
        val writers = item.people.filter { it.type == "Writer" }.mapNotNull { it.name }
        val credits = listOfNotNull(
            directors.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.directed_by_x, it.joinToString()) },
            writers.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.written_by_x, it.joinToString()) },
            item.studios.mapNotNull { it.name }.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.from_x, it.joinToString()) },
            if (item.type == "Episode") airDateText(item)?.let { stringResource(R.string.aired_x, it) } else null,
        )
        if (credits.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                credits.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }

    if (tracksOpen) {
        TracksSheet(
            sources, source, audioStreams, audio, subStreams, sub,
            onSource = { source = it },
            onAudio = { audio = it },
            onSub = { sub = it },
            onSearchSubtitles = if (canSearchSubs) ({ tracksOpen = false; subSearch = true }) else null,
            onDismiss = { tracksOpen = false },
        )
    }
    if (subSearch) {
        SubtitleSearchSheet(
            client = c.api,
            itemId = item.id,
            sourceId = source?.id,
            title = if (item.type == "Episode") listOfNotNull(item.seriesName, item.name).joinToString(" · ") else item.name,
            onDismiss = { subSearch = false },
            onDownloaded = { stream ->
                subSearch = false
                // Played with the new subtitle unless you pick another; the page reloads to list it.
                if (stream != null) sub = stream
                Toast.makeText(
                    context,
                    if (stream != null) str(R.string.subs_downloaded_x, stream.displayTitle ?: stream.language ?: "") else str(R.string.subs_downloaded_not_ready),
                    Toast.LENGTH_SHORT,
                ).show()
                reload()
            },
        )
    }
    if (more) {
        MoreSheet(
            d, resumeMs = resumeMs, isVideo = isVideo,
            onPlayFromStart = { playVideo(true) },
            onSearchSubtitles = if (canSearchSubs) ({ subSearch = true }) else null,
            onOpenInArr = if (arrLink == null) null else ({
                if (!ArrCtrlLink.open(context, arrLink)) Toast.makeText(context, str(R.string.arrctrl_open_failed), Toast.LENGTH_SHORT).show()
                Unit
            }),
            onRequestInSeerr = if (seerrLink == null) null else ({
                if (!SeerrCtrlLink.open(context, seerrLink)) Toast.makeText(context, str(R.string.seerrctrl_open_failed), Toast.LENGTH_SHORT).show()
                Unit
            }),
            onChanged = reload,
            onDismiss = { more = false },
        )
    }
}

@Composable
private fun TracksSheet(
    sources: List<MediaSourceInfo>,
    source: MediaSourceInfo?,
    audioStreams: List<MediaStream>,
    audio: MediaStream?,
    subStreams: List<MediaStream>,
    sub: MediaStream?,
    onSource: (MediaSourceInfo) -> Unit,
    onAudio: (MediaStream) -> Unit,
    onSub: (MediaStream?) -> Unit,
    onSearchSubtitles: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    CtrlSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            if (sources.size > 1) {
                SheetTitle(stringResource(R.string.version))
                sources.forEach { s -> CheckLine(s.name ?: stringResource(R.string.default_label), s.id == source?.id) { onSource(s) } }
            }
            if (audioStreams.isNotEmpty()) {
                SheetTitle(stringResource(R.string.audio))
                audioStreams.forEach { a ->
                    CheckLine(a.label(), a.index == audio?.index, a.channelLayout) { onAudio(a) }
                }
            }
            if (subStreams.isNotEmpty()) {
                SheetTitle(stringResource(R.string.subtitles))
                CheckLine(stringResource(R.string.off), sub == null) { onSub(null) }
                subStreams.forEach { s -> CheckLine(s.label(), s.index == sub?.index) { onSub(s) } }
            }
            if (onSearchSubtitles != null) {
                if (subStreams.isEmpty()) SheetTitle(stringResource(R.string.subtitles))
                SheetAction(Icons.Outlined.Search, stringResource(R.string.subs_search_action), onClick = onSearchSubtitles)
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun CheckLine(title: String, selected: Boolean, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Outlined.Check, stringResource(R.string.selected), tint = MaterialTheme.colorScheme.primary)
    }
}

/** Everything that isn't the main action: shuffle, playlists, admin tools. */
@Composable
private fun MoreSheet(
    d: Detail,
    resumeMs: Long,
    isVideo: Boolean,
    onPlayFromStart: () -> Unit,
    onSearchSubtitles: (() -> Unit)?,
    onOpenInArr: (() -> Unit)?,
    onRequestInSeerr: (() -> Unit)?,
    onChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val item = d.item
    val session by c.sessions.active.collectAsStateWithLifecycle()
    val isAdmin = session?.account?.isAdmin == true
    val scope = rememberCoroutineScope()
    var playlist by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (playlist) {
        AddToPlaylistDialog(item, onDismiss = { playlist = false; onDismiss() })
        return
    }

    CtrlSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                item.name.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                maxLines = textLines(2),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            fun act(block: () -> Unit) { block(); onDismiss() }
            if (resumeMs > 0 && isVideo) SheetAction(Icons.Filled.Replay, stringResource(R.string.play_from_the_beginning)) { act(onPlayFromStart) }
            if (item.isFolder && item.type != "Person") SheetAction(Icons.Filled.Shuffle, stringResource(R.string.shuffle)) { act { nav.shuffle(item) } }
            if (item.type in setOf("MusicArtist", "MusicAlbum", "Audio")) SheetAction(Icons.Outlined.AutoAwesome, stringResource(R.string.instant_mix)) { act { c.music.instantMix(item) } }
            if (item.type != "Playlist" && item.type != "Person") SheetAction(Icons.AutoMirrored.Outlined.PlaylistAdd, stringResource(R.string.add_to_playlist)) { playlist = true }
            if (item.type == "Episode" && item.seriesId != null) SheetAction(Icons.Outlined.Tv, stringResource(R.string.go_to_show)) { act { nav.navigate(ItemRoute(item.seriesId)) } }
            if (onSearchSubtitles != null) SheetAction(Icons.Outlined.Search, stringResource(R.string.subs_search_action)) { act(onSearchSubtitles) }
            if (onOpenInArr != null) SheetAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.open_in_arrctrl)) { act(onOpenInArr) }
            if (onRequestInSeerr != null) SheetAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.request_in_seerrctrl)) { act(onRequestInSeerr) }
            if (isAdmin) {
                SheetAction(Icons.Outlined.Edit, stringResource(R.string.edit_details)) { act { nav.navigate(EditMetadataRoute(item.id)) } }
                SheetAction(Icons.Outlined.Refresh, stringResource(R.string.refresh_metadata)) {
                    act {
                        scope.launch {
                            runCatching { c.api.refreshItem(item.id, replaceAll = false) }
                                .onSuccess { Toast.makeText(context, str(R.string.refreshing_metadata), Toast.LENGTH_SHORT).show(); onChanged() }
                                .onFailure { Toast.makeText(context, it.friendlyMessage(), Toast.LENGTH_SHORT).show() }
                        }
                    }
                }
            }
            if (item.canDelete) {
                SheetAction(Icons.Outlined.Delete, stringResource(R.string.delete_from_server), destructive = true) { confirmDelete = true }
            }
        }
    }

    if (confirmDelete) {
        com.vknxworks.jellyctrl.ui.lock.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_x, item.name.orEmpty())) },
            scrolls = true,
            text = { Text(stringResource(R.string.this_removes_the_files_from_the)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDismiss()
                    scope.launch {
                        runCatching { c.api.deleteItem(item.id) }
                            .onSuccess { Toast.makeText(context, str(R.string.deleted), Toast.LENGTH_SHORT).show(); nav.close(com.vknxworks.jellyctrl.ui.nav.ItemRoute::class) }
                            .onFailure { Toast.makeText(context, it.friendlyMessage(), Toast.LENGTH_SHORT).show() }
                    }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.keep)) } },
        )
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, destructive: Boolean = false, onClick: () -> Unit) {
    GroupRow(
        label,
        icon = icon,
        iconTint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        titleColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        onClick = onClick,
    )
}

// ---------- seasons, episodes, tracks ----------

@Composable
private fun SeasonChips(seasons: List<BaseItemDto>, selected: String?, onSelect: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 24.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(seasons, key = { it.id }) { s ->
            val isSel = s.id == selected
            Text(
                s.name ?: stringResource(R.string.season_x, s.indexNumber?.toString().orEmpty()),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSel) CtrlColors.OnAccent else CtrlColors.Text,
                modifier = Modifier
                    .clip(CtrlShapes.Chip)
                    .background(if (isSel) CtrlColors.Accent else CtrlColors.Surface)
                    .border(1.dp, if (isSel) CtrlColors.Accent else CtrlColors.ControlOutline, CtrlShapes.Chip)
                    .clickable { onSelect(s.id) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
fun EpisodeRow(ep: BaseItemDto, client: JellyfinClient, onClick: () -> Unit, onPlay: () -> Unit, onLong: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .ctrlTopDivider()
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(148.dp).aspectRatio(16f / 9f).clip(CtrlShapes.Poster).border(1.dp, CtrlColors.Outline, CtrlShapes.Poster).clickable(onClick = onPlay)) {
            ArtImage(client.landscapeImage(ep, 400), Modifier.fillMaxSize(), placeholderText = ep.name)
            Box(
                Modifier.align(Alignment.Center).size(36.dp).clip(CtrlShapes.Badge).background(CtrlColors.Dark.background.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, stringResource(R.string.play), tint = Color.White, modifier = Modifier.size(22.dp)) }
            ep.resumeProgress()?.let { ArtProgress(it, Modifier.align(Alignment.BottomCenter)) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ep.indexNumber?.let {
                    Text("%02d".format(it), style = CtrlType.Mono, color = CtrlColors.Muted)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    ep.name.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    maxLines = textLines(2),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (ep.userData?.played == true) {
                    Spacer(Modifier.width(6.dp))
                    CtrlStatusDot(CtrlColors.AccentText, Modifier.semantics { contentDescription = str(R.string.watched) })
                }
            }
            Text(
                listOfNotNull(ep.timeLeft() ?: formatRuntime(ep.runTimeTicks), airDateText(ep)).joinToString(" · ").uppercase(),
                style = CtrlType.Mono.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ep.overview?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = textLines(2), overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun LazyListScope.trackList(d: Detail, client: JellyfinClient, reload: () -> Unit, onLong: (BaseItemDto) -> Unit) {
    val isPlaylist = d.item.type == "Playlist"
    item("tracks-gap") { Spacer(Modifier.height(16.dp)) }
    itemsIndexed(d.children, key = { i, t -> "t-$i-" + t.id }) { i, track ->
        TrackRow(d, i, track, client, isPlaylist, reload, onLong)
    }
}

@Composable
private fun TrackRow(d: Detail, index: Int, track: BaseItemDto, client: JellyfinClient, isPlaylist: Boolean, reload: () -> Unit, onLong: (BaseItemDto) -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val music by c.music.state.collectAsStateWithLifecycle()
    val playing = music.itemId == track.id
    val multiDisc = d.children.mapNotNull { it.parentIndexNumber }.distinct().size > 1
    if (multiDisc && !isPlaylist && (index == 0 || d.children[index - 1].parentIndexNumber != track.parentIndexNumber)) {
        Text(
            stringResource(R.string.disc_x, track.parentIndexNumber ?: 1),
            style = CtrlType.Label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Gutter, top = 16.dp, bottom = 8.dp),
        )
    }
    val audioTracks = d.children.filter { it.mediaType == "Audio" }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter)
            .ctrlTopDivider()
            .heightIn(min = 60.dp)
            .combinedClickable(
                onClick = {
                    if (track.mediaType == "Audio") c.music.playItems(audioTracks, audioTracks.indexOf(track).coerceAtLeast(0))
                    else nav.play(track)
                },
                onLongClick = { onLong(track) },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isPlaylist) {
            Box(Modifier.size(44.dp).clip(CtrlShapes.Badge)) { ArtImage(client.primaryImage(track, 120), Modifier.fillMaxSize()) }
        } else {
            Text(
                "%02d".format(track.indexNumber ?: (index + 1)),
                style = CtrlType.Mono,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.name.orEmpty(),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = textLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            val sub = if (isPlaylist) track.artists.joinToString().ifBlank { track.seriesName ?: track.productionYear?.toString() ?: "" }
            else track.artists.joinToString().takeIf { it != d.item.albumArtist } ?: ""
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
            }
        }
        if (playing) {
            CtrlStatusDot(CtrlColors.AccentText)
            Spacer(Modifier.width(8.dp))
        }
        Text(formatClock((track.runTimeTicks ?: 0).ticksToMs()), style = CtrlType.Mono, color = if (playing) CtrlColors.AccentText else MaterialTheme.colorScheme.onSurfaceVariant)
        if (isPlaylist && track.playlistItemId != null) {
            IconButton(onClick = {
                scope.launch {
                    runCatching { c.api.removeFromPlaylist(d.item.id, listOf(track.playlistItemId)) }
                        .onSuccess { reload() }
                        .onFailure { Toast.makeText(context, it.friendlyMessage(), Toast.LENGTH_SHORT).show() }
                }
            }) { Icon(Icons.Outlined.Delete, stringResource(R.string.remove_from_playlist), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/**
 * Opens a link that came from the server (external IDs, trailers) in a browser. Only http/https web links
 * are opened, so server metadata can't launch other apps' deep links or local file/content URIs.
 */
private fun openWebLink(context: android.content.Context, url: String) {
    val uri = Uri.parse(url.trim())
    if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) return
    runCatching { com.vknxworks.jellyctrl.ui.lock.AppLock.expectReturn(); context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)) }
}

/** Mono label above a title on its page, e.g. "MOVIE", "SERIES". */
private fun typeLabel(type: String): String = when (type) {
    "Movie" -> str(R.string.type_movie)
    "Series" -> str(R.string.type_series)
    "BoxSet" -> str(R.string.type_collection)
    "MusicVideo" -> str(R.string.type_music_video)
    "Video" -> str(R.string.type_video)
    "TvChannel" -> str(R.string.type_channel)
    "Program" -> str(R.string.type_program)
    "Recording" -> str(R.string.type_recording)
    else -> type
}

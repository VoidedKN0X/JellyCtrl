package com.vknxworks.jellyctrl.ui.nav
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import com.vknxworks.jellyctrl.ui.theme.islandSource
import com.vknxworks.jellyctrl.ui.theme.glass

import com.vknxworks.jellyctrl.ui.theme.pulseBackground
import com.vknxworks.jellyctrl.ui.theme.PulseStatusBar
import com.vknxworks.jellyctrl.ui.theme.pulseGlow
import com.vknxworks.jellyctrl.ui.theme.LocalCtrlColors
import com.vknxworks.jellyctrl.ui.components.AskForNotificationsOnce
import kotlinx.coroutines.flow.filterNotNull
import com.vknxworks.jellyctrl.ui.components.friendlyMessage
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vknxworks.jellyctrl.container
import com.vknxworks.jellyctrl.music.MiniPlayer
import com.vknxworks.jellyctrl.music.NowPlayingScreen
import com.vknxworks.jellyctrl.ui.admin.AdminActivityScreen
import com.vknxworks.jellyctrl.ui.admin.AdminCatalogScreen
import com.vknxworks.jellyctrl.ui.admin.AdminConfigScreen
import com.vknxworks.jellyctrl.ui.admin.AdminDashboardScreen
import com.vknxworks.jellyctrl.ui.admin.AdminDevicesScreen
import com.vknxworks.jellyctrl.ui.admin.AdminKeysScreen
import com.vknxworks.jellyctrl.ui.admin.AdminLibrariesScreen
import com.vknxworks.jellyctrl.ui.admin.AdminLogScreen
import com.vknxworks.jellyctrl.ui.admin.AdminLogsScreen
import com.vknxworks.jellyctrl.ui.admin.AdminPluginsScreen
import com.vknxworks.jellyctrl.ui.admin.AdminTasksScreen
import com.vknxworks.jellyctrl.ui.admin.AdminUserScreen
import com.vknxworks.jellyctrl.ui.admin.AdminUsersScreen
import com.vknxworks.jellyctrl.ui.admin.EditMetadataScreen
import com.vknxworks.jellyctrl.ui.auth.ServerSetupFlow
import com.vknxworks.jellyctrl.ui.components.CtrlAlertDialog
import com.vknxworks.jellyctrl.ui.components.LoadingView
import com.vknxworks.jellyctrl.ui.components.MessageView
import kotlinx.coroutines.launch
import com.vknxworks.jellyctrl.ui.components.LocalBottomClearance
import com.vknxworks.jellyctrl.ui.components.CtrlBottomBar
import com.vknxworks.jellyctrl.ui.theme.CtrlColors
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import com.vknxworks.jellyctrl.ui.detail.ItemDetailScreen
import com.vknxworks.jellyctrl.ui.downloads.DownloadsScreen
import com.vknxworks.jellyctrl.ui.favorites.FavoritesScreen
import com.vknxworks.jellyctrl.ui.home.HomeScreen
import com.vknxworks.jellyctrl.ui.library.LibraryScreen
import com.vknxworks.jellyctrl.ui.library.ListScreen
import com.vknxworks.jellyctrl.ui.livetv.LiveTvScreen
import com.vknxworks.jellyctrl.ui.photo.PhotoViewerScreen
import com.vknxworks.jellyctrl.ui.remote.RemoteScreen
import com.vknxworks.jellyctrl.ui.search.SearchScreen
import com.vknxworks.jellyctrl.ui.settings.AccountsScreen
import com.vknxworks.jellyctrl.ui.settings.ProfileScreen
import com.vknxworks.jellyctrl.ui.library.LibrariesScreen
import com.vknxworks.jellyctrl.ui.settings.QuickConnectApproveScreen
import com.vknxworks.jellyctrl.ui.settings.SettingsScreen
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str
import androidx.compose.runtime.saveable.rememberSaveable
import com.vknxworks.jellyctrl.ui.auth.SavedSignInShut
import com.vknxworks.jellyctrl.data.auth.ShutSignIn

@Composable
fun AppRoot() {
    val c = LocalContext.current.container
    val ready by c.sessions.ready.collectAsStateWithLifecycle()
    val active by c.sessions.active.collectAsStateWithLifecycle()
    val shut by c.sessions.shut.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) {
        when {
            !ready -> LoadingView()
            active == null -> {
                shut?.let { SavedSignIn(it) } ?: ServerSetupFlow(onDone = {}, onCancel = null)
                com.vknxworks.jellyctrl.ui.lock.NotSignedOutNotice()
            }
            // An encrypted file of the app that can't be opened no longer stops the whole app: browsing and
            // streaming don't need it. The Downloads page says what happened (UnreadableData below).
            else -> key(active!!.account.key) { MainScaffold() }
        }
    }
}

/** You were signed in, and the saved sign-in can't be opened: what happened, or signing in again. */
@Composable
private fun SavedSignIn(shut: ShutSignIn) {
    val c = LocalContext.current.container
    val accounts by c.sessions.accounts.collectAsStateWithLifecycle()
    var again by rememberSaveable(shut.account.key) { mutableStateOf(false) }
    if (again) {
        ServerSetupFlow(onDone = {}, onCancel = { again = false }, known = shut.account)
        return
    }
    SavedSignInShut(
        server = shut.account.serverName,
        busy = shut.busy,
        others = accounts.filter { it.key != shut.account.key }.map { it.key to "${it.userName} (${it.serverName})" },
        onRetry = { c.sessions.retry() },
        onOpen = { c.change { c.sessions.switchTo(it) } },
        onSignIn = { again = true },
    )
}

/**
 * The download list (or the positions of downloads watched offline) is encrypted and can't be opened: the key in
 * the phone's secure storage is gone or changed, or the file is damaged. Nothing was deleted or changed: say so,
 * offer to try again, and only start empty when asked to, keeping the unreadable files aside.
 *
 * Shown where that data is used (the Downloads page), not over the whole app: the rest keeps working.
 */
@Composable
internal fun UnreadableData(modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    var confirm by remember { mutableStateOf(false) }
    val mayStartEmpty by c.dataMayStartEmpty.collectAsStateWithLifecycle()
    Box(modifier.fillMaxSize().padding(bottom = LocalBottomClearance.current)) {
        MessageView(
            Icons.Outlined.Lock,
            stringResource(R.string.unreadable_title),
            stringResource(R.string.unreadable_body),
            actionLabel = stringResource(R.string.unreadable_retry),
            // In the app's own scope: this message goes away as soon as the files open, which mustn't stop the work halfway.
            onAction = { c.retryUnreadableData() },
        )
        // Not while the phone only doesn't answer: after "Try again" failed too, or when the key is lost.
        if (mayStartEmpty) TextButton(onClick = { confirm = true }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.unreadable_start_empty), color = CtrlColors.Muted)
        }
    }
    if (confirm) {
        CtrlAlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.unreadable_start_empty_title)) },
            scrolls = true,
            text = { Text(stringResource(R.string.unreadable_start_empty_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    c.appScope.launch { c.startEmptyData() }
                }) { Text(stringResource(R.string.unreadable_start_empty)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private data class TopDest(val route: Any, val item: TabItem)

private val topDestinations: List<TopDest>
    get() = listOf(
    TopDest(HomeRoute, TabItem(str(R.string.tab_home), Icons.Outlined.Home, Icons.Outlined.Home)),
    TopDest(SearchRoute, TabItem(str(R.string.tab_search), Icons.Outlined.Search, Icons.Outlined.Search)),
    TopDest(LibrariesRoute, TabItem(str(R.string.tab_library), Icons.Outlined.VideoLibrary, Icons.Outlined.VideoLibrary)),
)

@Composable
private fun MainScaffold() {
    val navController = rememberNavController()
    // Ask once for notifications when the app's own screens are first shown: signed in, unlocked (nothing of the
    // app is composed while locked) and no PIN screen on top, so the dialog isn't hidden behind or dropped by the
    // lock. The music controls (and download progress) can't show without them. Settings can ask again later.
    AskForNotificationsOnce(ready = com.vknxworks.jellyctrl.ui.lock.AppLock.request == null)
    val context = LocalContext.current
    val navigator = remember(navController) { Navigator(navController, context) }
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val selectedIndex = topDestinations.indexOfFirst { top -> dest?.hierarchy?.any { it.hasRoute(top.route::class) } == true }
    val onNowPlaying = dest?.hasRoute(NowPlayingRoute::class) == true
    val settings by context.container.settings.settings.collectAsStateWithLifecycle()
    // Dashboard screens where API keys, passwords, credential settings or server logs are shown are always kept
    // out of screenshots and the recent-apps view; the rest follow "Hide in screenshots" and "Hide in recent apps".
    val onSecretScreen = dest != null && SECRET_ADMIN_ROUTES.any { dest.hasRoute(it) }
    ProtectWindow(onSecretScreen)

    // "Play in JellyCtrl" from ArrCtrl: find the movie or episode in this library and open its page.
    // One long-lived collector: clearing the pending link must not restart (and so cancel) a lookup in progress.
    LaunchedEffect(Unit) {
        context.container.pendingLink.filterNotNull().collect { l ->
            context.container.pendingLink.value = null
            val result = try {
                Result.success(context.container.api.resolve(l))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            val id = result.getOrNull()
            if (id != null) {
                navController.navigate(ItemRoute(id)) { launchSingleTop = true }
            } else {
                val message = when {
                    result.isFailure -> str(R.string.lookup_failed_x, result.exceptionOrNull()!!.friendlyMessage())
                    l.title != null -> str(R.string.not_in_library_x, l.title)
                    l is ExternalLink.Movie -> str(R.string.movie_not_in_library)
                    else -> str(R.string.series_not_in_library)
                }
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun selectTab(i: Int) {
        // The tab that is already showing: back to the top of its page.
        if (i == selectedIndex) {
            TabReselect.fire(topDestinations[i].route)
            return
        }
        navController.navigate(topDestinations[i].route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // One navigation host that moves between the two layouts below: turning the phone (side rail from 600 dp)
    // keeps every page, its scroll position and what was typed.
    val host = remember(navController) { movableContentOf { AppNavHost(navController) } }
    CompositionLocalProvider(LocalNavigator provides navigator) {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark).windowInsetsPadding(sideInsets())) {
            if (maxWidth >= 600.dp) {
                // Tablets and unfolded foldables: a side rail, with the mini player along the bottom.
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxHeight().statusBarsPadding(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        topDestinations.forEachIndexed { i, top ->
                            val selected = i == selectedIndex
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(i) },
                                icon = { Icon(if (selected) top.item.selectedIcon else top.item.icon, contentDescription = top.item.label) },
                                label = { Text(top.item.label, Modifier.padding(horizontal = 8.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CtrlColors.OnAccent,
                                    selectedTextColor = CtrlColors.Text,
                                    indicatorColor = CtrlColors.Accent,
                                    unselectedIconColor = CtrlColors.Muted,
                                    unselectedTextColor = CtrlColors.Muted,
                                ),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { host() }
                        if (!onNowPlaying) {
                            Box(Modifier.navigationBarsPadding()) { MiniPlayer(onOpen = { navigator.navigate(NowPlayingRoute) }) }
                        }
                    }
                }
            } else {
                PhoneLayout(
                    host = host,
                    showTabs = selectedIndex >= 0,
                    showMiniPlayer = !onNowPlaying,
                    selectedIndex = selectedIndex,
                    onSelect = ::selectTab,
                    onOpenNowPlaying = { navigator.navigate(NowPlayingRoute) },
                )
            }
            PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Phones: content runs edge to edge and scrolls under a floating glass island.
 * The island shows on the main tabs; pushed screens get the full height.
 */
@Composable
private fun PhoneLayout(
    host: @Composable () -> Unit,
    showTabs: Boolean,
    showMiniPlayer: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val density = LocalDensity.current
    var overlayHeight by remember { mutableStateOf(0.dp) }

    CompositionLocalProvider(
        LocalBottomClearance provides if (showTabs) overlayHeight else 0.dp,
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (showTabs) Modifier else Modifier.padding(bottom = overlayHeight)),
            ) {
                host()
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { overlayHeight = with(density) { it.height.toDp() } }
                    .navigationBarsPadding()
                    .padding(bottom = if (showTabs) 12.dp else 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showMiniPlayer) MiniPlayer(onOpen = onOpenNowPlaying)
                AnimatedVisibility(
                    visible = showTabs,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    CtrlBottomBar(
                        items = topDestinations.map { it.item },
                        selectedIndex = selectedIndex,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

/**
 * Server dashboard screens where API keys, user passwords or credential settings are typed or shown, and server
 * logs (tokens are masked there, but they still hold user names, IP addresses and file paths).
 */
private val SECRET_ADMIN_ROUTES = listOf(
    AdminUsersRoute::class, AdminUserRoute::class, AdminKeysRoute::class, AdminConfigRoute::class, AdminLogRoute::class,
)

/**
 * While [protect] is on, the window can't be captured (screenshots, screen recording, casting the screen)
 * and the recent-apps preview is blank. Dialogs opened from the screen inherit the flag.
 */
@Composable
private fun ProtectWindow(protect: Boolean) {
    // MainActivity sets FLAG_SECURE and blanks the recent-apps preview while any screen asks for it.
    com.vknxworks.jellyctrl.ui.lock.SecureScreen(protect)
}

@Composable
private fun AppNavHost(navController: androidx.navigation.NavHostController) {
    NavHost(navController, startDestination = HomeRoute, modifier = Modifier.islandSource()) {
        composable<HomeRoute> { HomeScreen() }
        composable<SearchRoute> { SearchScreen() }
        composable<FavoritesRoute> { FavoritesScreen() }
        composable<DownloadsRoute> { DownloadsScreen() }
        composable<LibrariesRoute> { LibrariesScreen() }
        composable<ProfileRoute> { ProfileScreen() }
        composable<LibraryRoute> { LibraryScreen(it.toRoute()) }
        composable<ListRoute> { ListScreen(it.toRoute()) }
        composable<ItemRoute> { ItemDetailScreen(it.toRoute<ItemRoute>().id) }
        composable<PhotoRoute> { val r = it.toRoute<PhotoRoute>(); PhotoViewerScreen(r.parentId, r.startId) }
        composable<LiveTvRoute> { LiveTvScreen() }
        composable<SettingsRoute> { SettingsScreen() }
        composable<HomeLayoutRoute> { com.vknxworks.jellyctrl.ui.settings.HomeLayoutScreen() }
        composable<AccountsRoute> { AccountsScreen() }
        composable<AddAccountRoute> {
            ServerSetupFlow(onDone = { navController.popBackStack(HomeRoute, false) }, onCancel = {
                // Same guard as Navigator.back(): ignore repeat taps mid-animation and never empty the stack.
                val top = navController.currentBackStackEntry
                if (navController.previousBackStackEntry != null && top?.destination?.hasRoute(AddAccountRoute::class) == true &&
                    top.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                ) navController.popBackStack()
            })
        }
        composable<RemoteRoute> { RemoteScreen() }
        composable<SyncPlayRoute> { com.vknxworks.jellyctrl.ui.remote.SyncPlayScreen() }
        composable<NowPlayingRoute> { NowPlayingScreen() }
        composable<QuickConnectApproveRoute> { QuickConnectApproveScreen() }
        composable<EditMetadataRoute> { EditMetadataScreen(it.toRoute<EditMetadataRoute>().id) }

        composable<AdminRoute> { AdminDashboardScreen() }
        composable<AdminUsersRoute> { AdminUsersScreen() }
        composable<AdminUserRoute> { AdminUserScreen(it.toRoute<AdminUserRoute>().id) }
        composable<AdminLibrariesRoute> { AdminLibrariesScreen() }
        composable<AdminTasksRoute> { AdminTasksScreen() }
        composable<AdminPluginsRoute> { AdminPluginsScreen() }
        composable<AdminCatalogRoute> { AdminCatalogScreen() }
        composable<AdminLogsRoute> { AdminLogsScreen() }
        composable<AdminLogRoute> { AdminLogScreen(it.toRoute<AdminLogRoute>().name) }
        composable<AdminActivityRoute> { AdminActivityScreen() }
        composable<AdminDevicesRoute> { AdminDevicesScreen() }
        composable<AdminKeysRoute> { AdminKeysScreen() }
        composable<AdminConfigRoute> { val r = it.toRoute<AdminConfigRoute>(); AdminConfigScreen(r.section, r.title) }
    }
}

/**
 * Sideways, the navigation buttons and the camera cutout sit at the left or right edge: the screens keep clear of
 * them (the background still runs edge to edge).
 */
@Composable
private fun sideInsets(): androidx.compose.foundation.layout.WindowInsets =
    androidx.compose.foundation.layout.WindowInsets.navigationBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
        .only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)

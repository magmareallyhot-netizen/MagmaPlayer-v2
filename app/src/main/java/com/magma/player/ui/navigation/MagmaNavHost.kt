package com.magma.player.ui.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.magma.player.data.model.Track
import com.magma.player.ui.theme.LocalDockBackdrop
import androidx.annotation.StringRes
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import com.magma.player.ui.feedback.tactileSelectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.magma.player.R
import com.magma.player.ui.atmosphere.AtmosphereScene
import com.magma.player.ui.atmosphere.AtmosphereSettingsScreen
import com.magma.player.ui.atmosphere.LocalMagmaMotion
import com.magma.player.ui.components.MiniPlayer
import com.magma.player.ui.components.FirstPlayerChoice
import com.magma.player.ui.components.LocalPlayerMode
import com.magma.player.ui.components.PlayerMode
import com.magma.player.ui.components.VinylTutorial
import com.magma.player.ui.feedback.LocalMagmaHaptics
import com.magma.player.ui.feedback.rememberMagmaHaptics
import androidx.compose.runtime.saveable.rememberSaveable
import com.magma.player.ui.player.PlayerViewModel
import com.magma.player.ui.screens.EqualizerScreen
import com.magma.player.ui.screens.FoldersScreen
import com.magma.player.ui.screens.HomeScreen
import com.magma.player.ui.screens.LibraryScreen
import com.magma.player.ui.screens.NowPlayingScreen
import com.magma.player.ui.screens.PlaylistDetailScreen
import com.magma.player.ui.screens.PlaylistsScreen
import com.magma.player.ui.screens.SettingsScreen
import com.magma.player.ui.theme.AppearancePreferences
import com.magma.player.ui.theme.LocalLiquidGlass
import com.magma.player.ui.theme.LiquidGlass
import com.magma.player.ui.theme.LocalMagmaStyle
import com.magma.player.ui.theme.LocalSceneBackdrop
import com.magma.player.ui.theme.MagmaDesign
import com.magma.player.ui.theme.MagmaMotionTokens
import com.magma.player.ui.theme.MagmaOrange
import com.magma.player.ui.theme.MagmaStyle
import com.magma.player.ui.theme.MagmaTextSecondary
import com.magma.player.ui.theme.MagmaTheme
import com.magma.player.ui.theme.magmaSurface
import com.magma.player.weather.MagmaWeatherManager
import com.magma.player.weather.WeatherUiState
import kotlinx.coroutines.flow.Flow

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val ATMOSPHERE = "atmosphere"
    const val LIBRARY = "library"
    const val PLAYLISTS = "playlists"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val FOLDERS = "folders"
    const val NOW_PLAYING = "now_playing"
    const val EQUALIZER = "equalizer"

    fun playlist(id: Long) = "playlist/$id"
}

private data class BottomItem(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem(Routes.HOME, R.string.nav_home, Icons.Filled.Home),
    BottomItem(Routes.LIBRARY, R.string.nav_library, Icons.Filled.LibraryMusic),
    BottomItem(Routes.PLAYLISTS, R.string.nav_playlists, Icons.AutoMirrored.Filled.QueueMusic),
    BottomItem(Routes.FOLDERS, R.string.nav_folders, Icons.Filled.Folder),
    BottomItem(Routes.SETTINGS, R.string.ui_settings_short, Icons.Filled.Settings),
)

private fun selectedTab(route: String?) = when {
    route?.startsWith(Routes.LIBRARY) == true -> Routes.LIBRARY
    route?.startsWith("playlist/") == true -> Routes.PLAYLISTS
    route == Routes.ATMOSPHERE || route == Routes.EQUALIZER -> Routes.SETTINGS
    else -> route
}

private fun pageDirection(from: String?, to: String?, back: Boolean): Int {
    val first = bottomItems.indexOfFirst { it.route == selectedTab(from) }
    val second = bottomItems.indexOfFirst { it.route == selectedTab(to) }
    return if (first < 0 || second < 0 || first == second) {
        if (back) -1 else 1
    } else {
        second.compareTo(first)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MagmaNavHost(playerRequests: Flow<Unit>, language: String, onLanguageChange: (String) -> Unit) {
    val manager: MagmaWeatherManager = viewModel()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val playing by playerViewModel.isPlaying.collectAsStateWithLifecycle()
    val scrollDepth = remember { mutableFloatStateOf(0f) }
    val weather by manager.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current.applicationContext
    val appearance = remember(context) { AppearancePreferences(context) }
    var style by remember(appearance) { mutableStateOf(appearance.read()) }
    var glass by remember(appearance) { mutableStateOf(appearance.readGlass()) }
    var chosenMode by remember(appearance) { mutableStateOf(appearance.readPlayerMode()) }
    var haptics by remember(appearance) { mutableStateOf(appearance.readHaptics()) }
    var tutorial by rememberSaveable { mutableStateOf(false) }
    val feedback = rememberMagmaHaptics(haptics)
    val choosePlayerMode: (PlayerMode) -> Unit = { mode ->
        if (mode == PlayerMode.VINYL && chosenMode != mode) tutorial = true
        chosenMode = mode
        appearance.savePlayerMode(mode)
    }
    val capture = rememberGraphicsLayer()
    val backdrop = capture.takeIf {
        style == MagmaStyle.LIQUID_GLASS
    }

    LaunchedEffect(lifecycle, manager) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { manager.foregroundUpdates() }
    }

    CompositionLocalProvider(LocalMagmaStyle provides style, LocalSceneBackdrop provides backdrop,
        LocalLiquidGlass provides glass, LocalPlayerMode provides (chosenMode ?: PlayerMode.CLASSIC),
        LocalMagmaHaptics provides feedback) {
        MagmaTheme {
            AtmosphereScene(weather, captureBackdrop = true, scroll = scrollDepth, playing = playing) {
                SharedTransitionLayout {
                    MagmaNavigation(manager, weather, playerViewModel, scrollDepth, style, this,
                        playerRequests, language, onLanguageChange,
                        haptics = haptics, onHaptics = { haptics = it; appearance.saveHaptics(it) },
                        onMode = choosePlayerMode, onTutorial = { tutorial = true },
                        onGlassChange = { glass = it },
                        saveGlass = { appearance.saveGlass(glass) }) { newStyle ->
                        style = newStyle
                        appearance.save(newStyle)
                    }
                }
            }
            if (chosenMode == null) FirstPlayerChoice(choosePlayerMode)
            if (tutorial) VinylTutorial { tutorial = false }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MagmaNavigation(
    manager: MagmaWeatherManager,
    weather: WeatherUiState,
    playerViewModel: PlayerViewModel,
    scrollDepth: MutableFloatState,
    style: MagmaStyle,
    sharedVinyl: SharedTransitionScope,
    playerRequests: Flow<Unit>,
    language: String,
    onLanguageChange: (String) -> Unit,
    haptics: Boolean,
    onHaptics: (Boolean) -> Unit,
    onMode: (PlayerMode) -> Unit,
    onTutorial: () -> Unit,
    onGlassChange: (LiquidGlass) -> Unit,
    saveGlass: () -> Unit,
    onStyleChange: (MagmaStyle) -> Unit,
) {
    val motion by rememberUpdatedState(LocalMagmaMotion.current)
    val currentWeather by rememberUpdatedState(weather)
    val slowVinyl by playerViewModel.controller.slowVinyl.collectAsStateWithLifecycle()
    val currentSlowVinyl by rememberUpdatedState(slowVinyl)
    val currentStyle by rememberUpdatedState(style)
    val currentHaptics by rememberUpdatedState(haptics)
    val changeHaptics by rememberUpdatedState(onHaptics)
    val changeMode by rememberUpdatedState(onMode)
    val showTutorial by rememberUpdatedState(onTutorial)
    val changeStyle by rememberUpdatedState(onStyleChange)
    val currentLanguage by rememberUpdatedState(language)
    val chooseLanguage by rememberUpdatedState(onLanguageChange)
    val changeGlass by rememberUpdatedState(onGlassChange)
    val commitGlass by rememberUpdatedState(saveGlass)
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    LaunchedEffect(currentRoute) { scrollDepth.floatValue = 0f }
    val density = LocalDensity.current
    val threshold = with(density) { 32.dp.toPx() }
    val keyboardOpen = WindowInsets.ime.getBottom(density) > 0
    val playerOpen = currentRoute == Routes.NOW_PLAYING
    val dockVisible = !playerOpen && !keyboardOpen
    val dockScroll = remember(threshold) {
        object : NestedScrollConnection {

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && consumed.y != 0f) {
                    scrollDepth.floatValue = (scrollDepth.floatValue + consumed.y / (threshold * 12f))
                        .coerceIn(-1f, 1f)
                }
                return Offset.Zero
            }
        }
    }
    var launchArtwork by remember { mutableStateOf<PlayerArtworkOrigin?>(null) }
    val openPlayer: () -> Unit = {
        launchArtwork = null
        openNowPlaying(navController)
    }
    LaunchedEffect(playerRequests, navController) { playerRequests.collect { openPlayer() } }
    val playTrack: (Track, List<Track>, String) -> Unit = { track, queue, source ->
        launchArtwork = PlayerArtworkOrigin(navController.currentDestination?.route, track.uri, source)
        playerViewModel.controller.playTrack(track, queue)
        openNowPlaying(navController)
    }
    var dockHeight by remember { mutableIntStateOf(0) }
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val inset = if (dockVisible) with(density) { dockHeight.toDp() } + navInset + 10.dp else 0.dp
    val pageLayer = rememberGraphicsLayer()
    val capturePage = dockVisible && style == MagmaStyle.LIQUID_GLASS && LocalView.current.isHardwareAccelerated
    var pageOrigin by remember { mutableStateOf(Offset.Zero) }
    val pageCapture = if (capturePage) Modifier.onGloballyPositioned { pageOrigin = it.positionInRoot() }
        .drawWithContent {
            pageLayer.record(size = androidx.compose.ui.unit.IntSize(
                (size.width + pageOrigin.x).toInt().coerceAtLeast(1),
                (size.height + pageOrigin.y).toInt().coerceAtLeast(1))) {
                translate(pageOrigin.x, pageOrigin.y) { this@drawWithContent.drawContent() }
            }
            translate(-pageOrigin.x, -pageOrigin.y) { drawLayer(pageLayer) }
        } else Modifier
    val direction = if (androidx.compose.ui.platform.LocalLayoutDirection.current ==
        androidx.compose.ui.unit.LayoutDirection.Ltr) 1 else -1

    Box(Modifier.fillMaxSize().imePadding()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        CompositionLocalProvider(LocalDockInset provides inset) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                enterTransition = {
                    val slide = pageDirection(initialState.destination.route, targetState.destination.route, false) * direction
                    fadeIn(tween(if (motion) MagmaMotionTokens.PageEnter else MagmaMotionTokens.ReducedFade)) +
                        slideInHorizontally(tween(if (motion) 360 else 0, easing = LinearOutSlowInEasing)) { if (motion) slide * it / 12 else 0 }
                },
                exitTransition = {
                    val slide = pageDirection(initialState.destination.route, targetState.destination.route, false) * direction
                    fadeOut(tween(if (motion) MagmaMotionTokens.PageExit else MagmaMotionTokens.ReducedFade)) +
                        slideOutHorizontally(tween(if (motion) 245 else 0, easing = FastOutSlowInEasing)) { if (motion) -slide * it / 16 else 0 }
                },
                popEnterTransition = {
                    val slide = pageDirection(initialState.destination.route, targetState.destination.route, true) * direction
                    fadeIn(tween(if (motion) MagmaMotionTokens.PageEnter else MagmaMotionTokens.ReducedFade)) +
                        slideInHorizontally(tween(if (motion) 360 else 0, easing = LinearOutSlowInEasing)) { if (motion) slide * it / 12 else 0 }
                },
                popExitTransition = {
                    val slide = pageDirection(initialState.destination.route, targetState.destination.route, true) * direction
                    fadeOut(tween(if (motion) MagmaMotionTokens.PageExit else MagmaMotionTokens.ReducedFade)) +
                        slideOutHorizontally(tween(if (motion) 245 else 0, easing = FastOutSlowInEasing)) { if (motion) -slide * it / 16 else 0 }
                },
                modifier = Modifier.fillMaxSize().then(pageCapture)
                    .then(if (playerOpen) Modifier.navigationBarsPadding() else Modifier).nestedScroll(dockScroll),
            ) {
                composable(Routes.HOME) {
                    val origin = launchArtwork?.takeIf { it.route == Routes.HOME }
                    CompositionLocalProvider(LocalTrackArtworkMotion provides origin?.let { TrackArtworkMotion(sharedVinyl, this, it) }) {
                        HomeScreen(
                            weather = currentWeather,
                            onOpenAtmosphere = { navController.navigate(Routes.ATMOSPHERE) { launchSingleTop = true } },
                            onPlayTrack = playTrack,
                            onOpenNowPlaying = openPlayer,
                            onOpenLibraryTab = { tab ->
                                if (tab == Routes.PLAYLISTS) navController.navigate(Routes.PLAYLISTS)
                                else navController.navigate("${Routes.LIBRARY}?tab=$tab")
                            },
                            onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                        )
                    }
                }
                composable(
                    route = "${Routes.LIBRARY}?tab={tab}",
                    arguments = listOf(navArgument("tab") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }),
                ) { entry ->
                    val origin = launchArtwork?.takeIf { it.route == entry.destination.route }
                    CompositionLocalProvider(LocalTrackArtworkMotion provides origin?.let { TrackArtworkMotion(sharedVinyl, this, it) }) {
                        LibraryScreen(
                            initialTab = entry.arguments?.getString("tab"),
                            onPlayTrack = { track, queue -> playTrack(track, queue, "row") },
                            onOpenNowPlaying = openPlayer,
                        )
                    }
                }
                composable(Routes.PLAYLISTS) {
                    PlaylistsScreen(
                        onOpenPlaylist = { id -> navController.navigate(Routes.playlist(id)) },
                        onOpenNowPlaying = openPlayer,
                    )
                }
                composable(
                    route = Routes.PLAYLIST_DETAIL,
                    arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
                ) { entry ->
                    val origin = launchArtwork?.takeIf { it.route == entry.destination.route }
                    CompositionLocalProvider(LocalTrackArtworkMotion provides origin?.let { TrackArtworkMotion(sharedVinyl, this, it) }) {
                        PlaylistDetailScreen(
                            playlistId = entry.arguments?.getLong("playlistId") ?: -1L,
                            onBack = { navController.popBackStack() },
                            onPlayTrack = { track, queue -> playTrack(track, queue, "row") },
                            onOpenNowPlaying = openPlayer,
                        )
                    }
                }
                composable(Routes.FOLDERS) { FoldersScreen(onOpenNowPlaying = openPlayer) }
                composable(
                    Routes.NOW_PLAYING,
                    enterTransition = { fadeIn(tween(if (motion) MagmaMotionTokens.PageEnter else MagmaMotionTokens.ReducedFade)) +
                        slideInVertically(tween(if (motion) 390 else 0, easing = LinearOutSlowInEasing)) { if (motion) it / 9 else 0 } +
                        scaleIn(tween(if (motion) 390 else 0), initialScale = if (motion) .97f else 1f) },
                    popExitTransition = { fadeOut(tween(if (motion) MagmaMotionTokens.PageExit else MagmaMotionTokens.ReducedFade)) +
                        slideOutVertically(tween(if (motion) 300 else 0, easing = FastOutSlowInEasing)) { if (motion) it / 9 else 0 } +
                        scaleOut(tween(if (motion) 300 else 0), targetScale = if (motion) .98f else 1f) },
                ) {
                    NowPlayingScreen(
                        shared = sharedVinyl,
                        visibility = this,
                        artworkKey = launchArtwork?.key,
                        onBack = { navController.popBackStack() },
                        onOpenEqualizer = { navController.navigate(Routes.EQUALIZER) },
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        style = currentStyle,
                        language = currentLanguage,
                        haptics = currentHaptics, onHaptics = changeHaptics,
                        onPlayerMode = changeMode, onVinylTutorial = showTutorial,
                        onLanguageChange = chooseLanguage,
                        slowVinyl = currentSlowVinyl,
                        onSlowVinylChange = playerViewModel.controller::setSlowVinyl,
                        onStyleChange = changeStyle,
                        onGlassChange = changeGlass,
                        saveGlass = commitGlass,
                        openAtmosphere = { navController.navigate(Routes.ATMOSPHERE) { launchSingleTop = true } },
                        openEqualizer = { navController.navigate(Routes.EQUALIZER) { launchSingleTop = true } },
                        openFolders = { navigateToTab(navController, Routes.FOLDERS) },
                    )
                }
                composable(Routes.ATMOSPHERE) {
                    AtmosphereSettingsScreen(manager, currentWeather, onBack = { navController.popBackStack() })
                }
                composable(Routes.EQUALIZER) { EqualizerScreen(onBack = { navController.popBackStack() }) }
            }
        }
        AnimatedVisibility(
            visible = dockVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(190)) + slideInVertically(tween(if (motion) 380 else 0, easing = LinearOutSlowInEasing)) { if (motion) it / 3 else 0 },
            exit = fadeOut(tween(if (keyboardOpen) 0 else 210)) +
                slideOutVertically(tween(if (motion && !keyboardOpen) 290 else 0, easing = FastOutSlowInEasing)) { if (motion) it / 3 else 0 },
        ) {
            val dockVisibility = this
            val glassShape = MagmaDesign.shape(style, large = true)
            CompositionLocalProvider(LocalDockBackdrop provides pageLayer.takeIf { capturePage }) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = MagmaDesign.DockInset, vertical = 7.dp)
                        .onSizeChanged { dockHeight = it.height }
                        .shadow(11.dp, glassShape, clip = false)
                        .magmaSurface(glassShape, sampleAtmosphere = true),
                ) {
                    MiniPlayer(viewModel = playerViewModel, onClick = openPlayer,
                        shared = sharedVinyl.takeIf { launchArtwork == null }, visibility = dockVisibility)
                    MagmaBottomBar(currentRoute, navController)
                }
            }
        }
    }
}

@Composable
private fun MagmaBottomBar(currentRoute: String?, navController: NavHostController) {
    val style = LocalMagmaStyle.current
    val tokens = MagmaDesign.surfaces(style)
    val motion by rememberUpdatedState(LocalMagmaMotion.current)
    val itemShape = MagmaDesign.nestedShape(style, 4.dp)
    val showSingleLabel = LocalDensity.current.fontScale >= 1.55f
    val selectedIndex = bottomItems.indexOfFirst { it.route == selectedTab(currentRoute) }
    val glide by animateFloatAsState(
        selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = when {
            !motion -> snap()
            style == MagmaStyle.MODERNISM -> MagmaMotionTokens.PreciseGlide
            else -> MagmaMotionTokens.Glide
        },
        label = "Active tab",
    )
    val indicator = Modifier.drawWithCache {
        val width = size.width / bottomItems.size
        val radius = if (style == MagmaStyle.LIQUID_GLASS) 24.dp.toPx() else 4.dp.toPx()
        onDrawBehind {
            if (selectedIndex >= 0 && !showSingleLabel) {
                val index = glide.coerceIn(0f, bottomItems.lastIndex.toFloat())
                val leading = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) index
                    else bottomItems.lastIndex - index
                drawRoundRect(tokens.selected, topLeft = Offset(width * leading, 0f),
                    size = Size(width, size.height), cornerRadius = CornerRadius(radius))
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().selectableGroup().padding(4.dp).then(indicator),
        horizontalArrangement = Arrangement.Center,
    ) {
        bottomItems.forEach { item ->
            val selected = selectedTab(currentRoute) == item.route
            val foreground = if (selected) MagmaOrange else MagmaTextSecondary
            val showLabel = !showSingleLabel || selected
            val label = stringResource(item.label)
            Column(
                Modifier.weight(if (showSingleLabel && selected) 2.45f else 1f).clip(itemShape)
                    .background(if (showSingleLabel && selected) tokens.selected else Color.Transparent)
                    .heightIn(min = MagmaDesign.TouchTarget)
                    .tactileSelectable(selected, role = Role.Tab) { navigateToTab(navController, item.route) }.padding(vertical = 7.dp, horizontal = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Icon(item.icon, contentDescription = if (showLabel) null else label,
                    tint = foreground, modifier = Modifier.size(22.dp))
                if (showLabel) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun openNowPlaying(nav: NavHostController) {
    if (nav.currentDestination?.route != Routes.NOW_PLAYING) {
        nav.navigate(Routes.NOW_PLAYING) { launchSingleTop = true }
    }
}

private fun navigateToTab(nav: NavHostController, route: String) {
    val current = nav.currentDestination?.route
    if (current == route || (route == Routes.LIBRARY && current?.startsWith(Routes.LIBRARY) == true)) return
    if (route == Routes.HOME) {
        nav.popBackStack(Routes.HOME, inclusive = false, saveState = true)
        return
    }
    if (selectedTab(current) == route && nav.popBackStack(route, inclusive = false)) return
    nav.navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

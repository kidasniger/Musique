package com.example.ui.navigation

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.model.Track
import com.example.permissions.AudioPermissionHelper
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.FloatingPillNavigationBar
import com.example.ui.components.GlassNavigationRail
import com.example.ui.components.NavTab
import com.example.ui.glass.LocalBackdrop
import com.example.ui.glass.LocalGlassConfig
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LyricsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.MusicProArtworkAccentScope
import com.example.ui.viewmodel.LyricsAiViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.util.TrackCardShareHelper
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object LibraryRoute
@Serializable data object SearchRoute
@Serializable data class AlbumDetailRoute(val albumId: Long)
@Serializable data class ArtistDetailRoute(val artistName: String)
@Serializable data class PlaylistDetailRoute(val playlistId: Long)
@Serializable data object PlayerRoute
@Serializable data object LyricsRoute
@Serializable data object QueueRoute
@Serializable data object EqualizerRoute
@Serializable data object StatsRoute
@Serializable data object SettingsRoute

@Composable
fun MusicProRoot(
    mainViewModel: MainViewModel,
    lyricsAiViewModel: LyricsAiViewModel,
    settingsViewModel: SettingsViewModel,
    initialShortcutAction: String?
) {
    val context = LocalContext.current
    val isPreferencesLoaded by mainViewModel.isPreferencesLoaded.collectAsStateWithLifecycle()
    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val allTracks by mainViewModel.allTracks.collectAsStateWithLifecycle()

    if (!isPreferencesLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }

    var hasAudioPermission by remember {
        mutableStateOf(AudioPermissionHelper.hasAudioPermission(context))
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) {
            mainViewModel.syncLibrary()
        }
    }

    if (!preferences.onboardingCompleted) {
        OnboardingScreen(
            selectedTheme = preferences.themeMode,
            onSelectTheme = { settingsViewModel.setThemeMode(it) },
            onPermissionGranted = {
                hasAudioPermission = true
                mainViewModel.syncLibrary()
            },
            onFinish = {
                hasAudioPermission = AudioPermissionHelper.hasAudioPermission(context)
                mainViewModel.completeOnboarding()
                if (hasAudioPermission) mainViewModel.syncLibrary()
            }
        )
        return
    }

    val navController = rememberNavController()
    val backdrop = rememberLayerBackdrop()
    val scope = rememberCoroutineScope()
    val glassConfig = LocalGlassConfig.current

    val playbackState by mainViewModel.playbackState.collectAsStateWithLifecycle()
    val eqState by mainViewModel.equalizerState.collectAsStateWithLifecycle()
    val homeFeed by mainViewModel.homeFeed.collectAsStateWithLifecycle()
    val filteredTracks by mainViewModel.filteredSortedTracks.collectAsStateWithLifecycle()
    val albums by mainViewModel.albums.collectAsStateWithLifecycle()
    val artists by mainViewModel.artists.collectAsStateWithLifecycle()
    val playlists by mainViewModel.playlists.collectAsStateWithLifecycle()
    val favoriteIds by mainViewModel.favoriteIds.collectAsStateWithLifecycle()
    val isOnline by mainViewModel.isOnline.collectAsStateWithLifecycle()
    val isScanning by mainViewModel.isScanning.collectAsStateWithLifecycle()
    val statsUi by mainViewModel.statsUi.collectAsStateWithLifecycle()
    val searchQuery by mainViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchHistory by mainViewModel.searchHistory.collectAsStateWithLifecycle()
    val searchTracks by mainViewModel.searchTrackResults.collectAsStateWithLifecycle()
    val searchAlbums by mainViewModel.searchAlbumResults.collectAsStateWithLifecycle()
    val searchArtists by mainViewModel.searchArtistResults.collectAsStateWithLifecycle()
    val searchPlaylists by mainViewModel.searchPlaylistResults.collectAsStateWithLifecycle()
    val cleanupRemovedCount by mainViewModel.cleanupMessageCount.collectAsStateWithLifecycle()

    val lyricsEntity by lyricsAiViewModel.currentLyricsEntity.collectAsStateWithLifecycle()
    val parsedLyrics by lyricsAiViewModel.parsedLyrics.collectAsStateWithLifecycle()
    val lyricsLoadState by lyricsAiViewModel.lyricsLoadState.collectAsStateWithLifecycle()
    val karaokeMode by lyricsAiViewModel.karaokeMode.collectAsStateWithLifecycle()
    val lyricsDisplayMode by lyricsAiViewModel.lyricsDisplayMode.collectAsStateWithLifecycle()
    val translatedLines by lyricsAiViewModel.translatedLines.collectAsStateWithLifecycle()
    val isTranslating by lyricsAiViewModel.isTranslating.collectAsStateWithLifecycle()
    val translationError by lyricsAiViewModel.translationError.collectAsStateWithLifecycle()
    val whisperState by lyricsAiViewModel.whisperState.collectAsStateWithLifecycle()
    val embedState by lyricsAiViewModel.embedState.collectAsStateWithLifecycle()
    val identifyState by lyricsAiViewModel.identifyState.collectAsStateWithLifecycle()
    val lyricsStatus by lyricsAiViewModel.lyricsStatus.collectAsStateWithLifecycle()
    val onlineLyricsResults by lyricsAiViewModel.onlineSearchResults.collectAsStateWithLifecycle()

    val updateState by settingsViewModel.updateState.collectAsStateWithLifecycle()
    val updateInstallState by settingsViewModel.updateInstallState.collectAsStateWithLifecycle()
    val groqModels by settingsViewModel.groqModels.collectAsStateWithLifecycle()
    val modelsLoading by settingsViewModel.modelsLoading.collectAsStateWithLifecycle()
    val modelsError by settingsViewModel.modelsError.collectAsStateWithLifecycle()
    val connectionTestState by settingsViewModel.connectionTestState.collectAsStateWithLifecycle()
    val batchLyricsProgress by settingsViewModel.batchLyricsProgress.collectAsStateWithLifecycle()
    val isBatchLyricsRunning by settingsViewModel.isBatchLyricsRunning.collectAsStateWithLifecycle()
    val batchLyricsCompletedResult by settingsViewModel.batchLyricsCompletedResult.collectAsStateWithLifecycle()

    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var homeReselectCount by remember { mutableIntStateOf(0) }
    var libraryReselectCount by remember { mutableIntStateOf(0) }
    var searchReselectCount by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) mainViewModel.syncLibrary()
    }

    // Handle App Shortcuts
    LaunchedEffect(initialShortcutAction, allTracks) {
        when (initialShortcutAction) {
            "com.example.action.SEARCH" -> {
                navController.navigate(SearchRoute) { launchSingleTop = true }
            }
            "com.example.action.SHUFFLE" -> {
                if (allTracks.isNotEmpty()) {
                    mainViewModel.playback.playTracks(allTracks, 0, shuffle = true)
                    navController.navigate(PlayerRoute) { launchSingleTop = true }
                }
            }
            "com.example.action.FAVORITES" -> {
                if (homeFeed.favoriteTracks.isNotEmpty()) {
                    mainViewModel.playback.playTracks(homeFeed.favoriteTracks, 0, shuffle = false)
                }
                navController.navigate(HomeRoute) { launchSingleTop = true }
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val selectedTab = when {
        currentDestination?.hasRoute<LibraryRoute>() == true ||
            currentDestination?.hasRoute<AlbumDetailRoute>() == true ||
            currentDestination?.hasRoute<ArtistDetailRoute>() == true ||
            currentDestination?.hasRoute<PlaylistDetailRoute>() == true -> NavTab.LIBRARY
        currentDestination?.hasRoute<SearchRoute>() == true -> NavTab.SEARCH
        else -> NavTab.HOME
    }

    val showMainChrome = currentDestination == null ||
        currentDestination.hasRoute<HomeRoute>() ||
        currentDestination.hasRoute<LibraryRoute>() ||
        currentDestination.hasRoute<SearchRoute>() ||
        currentDestination.hasRoute<AlbumDetailRoute>() ||
        currentDestination.hasRoute<ArtistDetailRoute>() ||
        currentDestination.hasRoute<PlaylistDetailRoute>()

    val shareChooserTitle = stringResource(R.string.action_share_card)

    val startWhisperOnTrack: (Track, List<Track>) -> Unit = { track, queue ->
        if (playbackState.currentTrack?.id != track.id) {
            mainViewModel.playback.playTrack(track, queue)
        }
        lyricsAiViewModel.generateWhisperLyrics(track)
        navController.navigate(LyricsRoute) { launchSingleTop = true }
    }

    fun navigateTopTab(tab: NavTab) {
        val route: Any = when (tab) {
            NavTab.HOME -> HomeRoute
            NavTab.LIBRARY -> LibraryRoute
            NavTab.SEARCH -> SearchRoute
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val reduceAnimations = glassConfig.reduceAnimations
    val enterAnim: EnterTransition = if (reduceAnimations) EnterTransition.None else fadeIn(tween(240)) + scaleIn(initialScale = 0.97f, animationSpec = tween(240))
    val exitAnim: ExitTransition = if (reduceAnimations) ExitTransition.None else fadeOut(tween(180)) + scaleOut(targetScale = 0.98f, animationSpec = tween(180))

    val useLiveBackdrop = showMainChrome &&
        !glassConfig.reduceTransparency &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTabletOrWide = maxWidth >= 680.dp
        val bottomOverlayPadding = when {
            !showMainChrome -> 24.dp
            isTabletOrWide -> if (playbackState.currentTrack != null) 92.dp else 24.dp
            else -> if (playbackState.currentTrack != null) 168.dp else 104.dp
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // Content layer recorded into backdrop for floating glass overlays outside this Box
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (useLiveBackdrop) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = { enterAnim },
                    exitTransition = { exitAnim },
                    popEnterTransition = { enterAnim },
                    popExitTransition = { exitAnim }
                ) {
                    composable<HomeRoute> {
                        HomeScreen(
                            feed = homeFeed,
                            allTracks = allTracks,
                            currentTrackId = playbackState.currentTrack?.id,
                            isPlaying = playbackState.isPlaying,
                            favoriteIds = favoriteIds,
                            isOnline = isOnline,
                            isScanning = isScanning,
                            hasAudioPermission = hasAudioPermission,
                            scrollToTopTrigger = homeReselectCount,
                            onRequestPermission = { permissionLauncher.launch(AudioPermissionHelper.audioPermission) },
                            onRescan = { mainViewModel.syncLibrary() },
                            onRetryNetwork = { mainViewModel.retryNetwork() },
                            onPlayTrack = { track, queue -> mainViewModel.playback.playTrack(track, queue) },
                            onShuffleAll = {
                                if (allTracks.isNotEmpty()) {
                                    mainViewModel.playback.playTracks(allTracks, 0, shuffle = true)
                                }
                            },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            onPlayNext = { mainViewModel.playback.playNext(it) },
                            onAddToQueue = { mainViewModel.playback.addToQueue(it) },
                            onAddToPlaylist = { trackForPlaylistSheet = it },
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            onOpenLyrics = { navController.navigate(LyricsRoute) { launchSingleTop = true } },
                            onGenerateWhisperLyrics = { track -> startWhisperOnTrack(track, allTracks) },
                            onShareCard = { t ->
                                scope.launch { TrackCardShareHelper.shareTrackCard(context, t, shareChooserTitle) }
                            },
                            onOpenEqualizer = { navController.navigate(EqualizerRoute) },
                            onOpenStats = { navController.navigate(StatsRoute) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            tracks = filteredTracks,
                            albums = albums,
                            artists = artists,
                            playlists = playlists,
                            preferences = preferences,
                            currentTrackId = playbackState.currentTrack?.id,
                            isPlaying = playbackState.isPlaying,
                            favoriteIds = favoriteIds,
                            isScanning = isScanning,
                            hasAudioPermission = hasAudioPermission,
                            scrollToTopTrigger = libraryReselectCount,
                            onRequestPermission = { permissionLauncher.launch(AudioPermissionHelper.audioPermission) },
                            onRescan = { mainViewModel.syncLibrary() },
                            onSortChange = { order, asc -> mainViewModel.setSortOrder(order, asc) },
                            onMinDurationChange = { mainViewModel.setMinDurationSec(it) },
                            onPlayTrack = { t, q -> mainViewModel.playback.playTrack(t, q) },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            onPlayNext = { mainViewModel.playback.playNext(it) },
                            onAddToQueue = { mainViewModel.playback.addToQueue(it) },
                            onAddToPlaylist = { trackForPlaylistSheet = it },
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            onOpenPlaylist = { navController.navigate(PlaylistDetailRoute(it)) },
                            onCreatePlaylist = { mainViewModel.createPlaylist(it) },
                            onRenamePlaylist = { pl, n -> mainViewModel.renamePlaylist(pl, n) },
                            onDeletePlaylist = { mainViewModel.deletePlaylist(it) },
                            onOpenLyrics = { navController.navigate(LyricsRoute) { launchSingleTop = true } },
                            onGenerateWhisperLyrics = { track -> startWhisperOnTrack(track, filteredTracks) },
                            onShareCard = { t ->
                                scope.launch { TrackCardShareHelper.shareTrackCard(context, t, shareChooserTitle) }
                            },
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    composable<SearchRoute> {
                        SearchScreen(
                            query = searchQuery,
                            searchHistory = searchHistory,
                            trackResults = searchTracks,
                            albumResults = searchAlbums,
                            artistResults = searchArtists,
                            playlistResults = searchPlaylists,
                            suggestedTracks = homeFeed.suggestions,
                            currentTrackId = playbackState.currentTrack?.id,
                            isPlaying = playbackState.isPlaying,
                            favoriteIds = favoriteIds,
                            scrollToTopTrigger = searchReselectCount,
                            onQueryChange = { mainViewModel.setSearchQuery(it) },
                            onCommitQuery = { mainViewModel.commitSearchQuery(it) },
                            onDeleteHistory = { mainViewModel.deleteSearchHistory(it) },
                            onClearHistory = { mainViewModel.clearSearchHistory() },
                            onPlayTrack = { t, q -> mainViewModel.playback.playTrack(t, q) },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            onPlayNext = { mainViewModel.playback.playNext(it) },
                            onAddToQueue = { mainViewModel.playback.addToQueue(it) },
                            onAddToPlaylist = { trackForPlaylistSheet = it },
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            onOpenPlaylist = { navController.navigate(PlaylistDetailRoute(it)) },
                            onOpenLyrics = { navController.navigate(LyricsRoute) { launchSingleTop = true } },
                            onGenerateWhisperLyrics = { track ->
                                startWhisperOnTrack(track, searchTracks.ifEmpty { allTracks })
                            },
                            onShareCard = { t ->
                                scope.launch { TrackCardShareHelper.shareTrackCard(context, t, shareChooserTitle) }
                            },
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    composable<AlbumDetailRoute> { entry ->
                        val args = entry.toRoute<AlbumDetailRoute>()
                        val album = albums.firstOrNull { it.albumId == args.albumId }
                        val tracks by mainViewModel.observeAlbumTracks(args.albumId)
                            .collectAsStateWithLifecycle(emptyList())
                        AlbumDetailScreen(
                            album = album,
                            tracks = tracks,
                            currentTrackId = playbackState.currentTrack?.id,
                            isPlaying = playbackState.isPlaying,
                            favoriteIds = favoriteIds,
                            onBack = { navController.popBackStack() },
                            onPlayTracks = { list, idx, shuf -> mainViewModel.playback.playTracks(list, idx, shuf) },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            onPlayNext = { mainViewModel.playback.playNext(it) },
                            onAddToQueue = { mainViewModel.playback.addToQueue(it) },
                            onAddToPlaylist = { trackForPlaylistSheet = it },
                            onOpenArtist = { navController.navigate(ArtistDetailRoute(it)) },
                            onOpenLyrics = { navController.navigate(LyricsRoute) { launchSingleTop = true } },
                            onGenerateWhisperLyrics = { track -> startWhisperOnTrack(track, tracks) },
                            onShareCard = { t ->
                                scope.launch { TrackCardShareHelper.shareTrackCard(context, t, shareChooserTitle) }
                            },
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    composable<ArtistDetailRoute> { entry ->
                        val args = entry.toRoute<ArtistDetailRoute>()
                        val tracks by mainViewModel.observeArtistTracks(args.artistName)
                            .collectAsStateWithLifecycle(emptyList())
                        ArtistDetailScreen(
                            artistName = args.artistName,
                            tracks = tracks,
                            albums = albums,
                            currentTrackId = playbackState.currentTrack?.id,
                            isPlaying = playbackState.isPlaying,
                            favoriteIds = favoriteIds,
                            onBack = { navController.popBackStack() },
                            onPlayTracks = { list, idx, shuf -> mainViewModel.playback.playTracks(list, idx, shuf) },
                            onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                            onPlayNext = { mainViewModel.playback.playNext(it) },
                            onAddToQueue = { mainViewModel.playback.addToQueue(it) },
                            onAddToPlaylist = { trackForPlaylistSheet = it },
                            onOpenAlbum = { navController.navigate(AlbumDetailRoute(it)) },
                            onOpenLyrics = { navController.navigate(LyricsRoute) { launchSingleTop = true } },
                            onGenerateWhisperLyrics = { track -> startWhisperOnTrack(track, tracks) },
                            onShareCard = { t ->
                                scope.launch { TrackCardShareHelper.shareTrackCard(context, t, shareChooserTitle) }
                            },
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    composable<PlaylistDetailRoute> { entry ->
                        val args = entry.toRoute<PlaylistDetailRoute>()
                        val playlist by mainViewModel.observePlaylist(args.playlistId)
                            .collectAsStateWithLifecycle(null)
                        val tracks by mainViewModel.observePlaylistTracks(args.playlistId)
                            .collectAsStateWithLifecycle(emptyList())
                        PlaylistDetailScreen(
                            playlist = playlist,
                            tracks = tracks,
                            allTracks = allTracks,
                            currentTrackId = playbackState.currentTrack?.id,
                            isPlaying = playbackState.isPlaying,
                            favoriteIds = favoriteIds,
                            onBack = { navController.popBackStack() },
                            onPlayTracks = { list, idx, shuf -> mainViewModel.playback.playTracks(list, idx, shuf) },
                            onRenamePlaylist = { pl, n -> mainViewModel.renamePlaylist(pl, n) },
                            onAddTrackToPlaylist = { mainViewModel.addTrackToPlaylist(args.playlistId, it) },
                            onRemoveTrackFromPlaylist = { mainViewModel.removeTrackFromPlaylist(args.playlistId, it) },
                            onReorderTracks = { ids -> mainViewModel.reorderPlaylistTracks(args.playlistId, ids) },
                            bottomContentPadding = bottomOverlayPadding
                        )
                    }

                    composable<PlayerRoute>(
                        enterTransition = {
                            if (reduceAnimations) EnterTransition.None else slideInVertically(tween(300)) { it / 2 } + fadeIn(tween(240))
                        },
                        exitTransition = {
                            if (reduceAnimations) ExitTransition.None else slideOutVertically(tween(240)) { it / 2 } + fadeOut(tween(180))
                        }
                    ) {
                        val currentId = playbackState.currentTrack?.id
                        MusicProArtworkAccentScope(artworkUri = playbackState.currentTrack?.artworkUri) {
                            PlayerScreen(
                                playbackState = playbackState,
                                positionMsFlow = mainViewModel.positionMs,
                                playerLayout = preferences.playerLayout,
                                isFavorite = currentId != null && currentId in favoriteIds,
                                onBack = { navController.popBackStack() },
                                onTogglePlayPause = { mainViewModel.playback.togglePlayPause() },
                                onSeekTo = { mainViewModel.playback.seekTo(it) },
                                onSeekBy = { mainViewModel.playback.seekBy(it) },
                                onPrevious = { mainViewModel.playback.skipPrevious() },
                                onNext = { mainViewModel.playback.skipNext() },
                                onToggleShuffle = { mainViewModel.playback.toggleShuffle() },
                                onCycleRepeat = { mainViewModel.playback.cycleRepeatMode() },
                                onToggleFavorite = { currentId?.let { mainViewModel.toggleFavorite(it) } },
                                onSetSleepTimer = { mainViewModel.playback.setSleepTimer(it) },
                                onRefreshAudioOutput = { mainViewModel.playback.refreshAudioOutput() },
                                onSelectLayout = { settingsViewModel.setPlayerLayout(it) },
                                onOpenQueue = { navController.navigate(QueueRoute) },
                                onOpenLyrics = { navController.navigate(LyricsRoute) { launchSingleTop = true } },
                                onOpenEqualizer = { navController.navigate(EqualizerRoute) },
                                onShareCard = {
                                    playbackState.currentTrack?.let { t ->
                                        scope.launch { TrackCardShareHelper.shareTrackCard(context, t, shareChooserTitle) }
                                    }
                                }
                            )
                        }
                    }

                    composable<LyricsRoute>(
                        enterTransition = {
                            if (reduceAnimations) EnterTransition.None
                            else slideInVertically(tween(260)) { it / 6 } + fadeIn(tween(220))
                        },
                        exitTransition = {
                            if (reduceAnimations) ExitTransition.None
                            else slideOutVertically(tween(200)) { it / 6 } + fadeOut(tween(180))
                        }
                    ) {
                        MusicProArtworkAccentScope(artworkUri = playbackState.currentTrack?.artworkUri) {
                            LyricsScreen(
                                playbackState = playbackState,
                                positionMsFlow = mainViewModel.positionMs,
                                lyricsEntity = lyricsEntity,
                                lines = parsedLyrics,
                                lyricsLoadState = lyricsLoadState,
                                karaokeMode = karaokeMode,
                                displayMode = lyricsDisplayMode,
                                translatedLines = translatedLines,
                                isTranslating = isTranslating,
                                translationError = translationError,
                                whisperState = whisperState,
                                embedState = embedState,
                                identifyState = identifyState,
                                status = lyricsStatus,
                                onlineResults = onlineLyricsResults,
                                onBack = { navController.popBackStack() },
                                onSeekTo = { mainViewModel.playback.seekTo(it) },
                                onTogglePlayPause = { mainViewModel.playback.togglePlayPause() },
                                onToggleKaraoke = { lyricsAiViewModel.toggleKaraokeMode() },
                                onRetryLoad = { lyricsAiViewModel.retryLoadLyrics(it) },
                                onImportLrcUri = { id, uri -> lyricsAiViewModel.importLrcFile(id, uri) },
                                onSaveManualLyrics = { id, text -> lyricsAiViewModel.saveManualLyrics(id, text) },
                                onSearchOnline = { lyricsAiViewModel.searchOnlineLyrics(it) },
                                onApplyOnlineResult = { id, dto -> lyricsAiViewModel.applyOnlineLyrics(id, dto) },
                                onGenerateWhisper = { lyricsAiViewModel.generateWhisperLyrics(it) },
                                onCancelWhisper = { lyricsAiViewModel.cancelWhisper() },
                                onClearWhisper = { lyricsAiViewModel.clearWhisperState() },
                                onTranslate = { lyricsAiViewModel.translateCurrentLyrics(it) },
                                onSelectDisplayMode = { lyricsAiViewModel.setDisplayMode(it) },
                                onClearTranslationError = { lyricsAiViewModel.clearTranslationError() },
                                onEmbedLyrics = { lyricsAiViewModel.embedLyricsIntoAudio(it) },
                                onEmbedPermissionResult = { lyricsAiViewModel.onEmbedWritePermissionResult(it) },
                                onExportSidecar = { lyricsAiViewModel.exportSidecarLrc(it) },
                                onResetEmbedState = { lyricsAiViewModel.resetEmbedState() },
                                onIdentifyTrack = { lyricsAiViewModel.identifyTrack(it) },
                                onApplyCandidate = { track, cand, writeTags ->
                                    lyricsAiViewModel.applyIdentifiedCandidate(track, cand, writeTags)
                                },
                                onDismissIdentify = { lyricsAiViewModel.dismissIdentify() },
                                onClearStatus = { lyricsAiViewModel.clearLyricsStatus() },
                                onOpenSettings = { navController.navigate(SettingsRoute) }
                            )
                        }
                    }

                    composable<QueueRoute> {
                        QueueScreen(
                            playbackState = playbackState,
                            onBack = { navController.popBackStack() },
                            onJumpToIndex = { mainViewModel.playback.jumpToQueueIndex(it) },
                            onMoveItem = { from, to -> mainViewModel.playback.moveQueueItem(from, to) },
                            onRemoveItem = { mainViewModel.playback.removeQueueItem(it) }
                        )
                    }

                    composable<EqualizerRoute> {
                        EqualizerScreen(
                            eqState = eqState,
                            isPlaying = playbackState.isPlaying,
                            onBack = { navController.popBackStack() },
                            onToggleEnabled = { mainViewModel.playback.setEqualizerEnabled(it) },
                            onSelectPreset = { mainViewModel.playback.selectEqualizerPreset(it) },
                            onChangeBand = { band, level -> mainViewModel.playback.setEqualizerBand(band, level) }
                        )
                    }

                    composable<StatsRoute> {
                        StatsScreen(
                            stats = statsUi,
                            onBack = { navController.popBackStack() },
                            onPlayTrack = { mainViewModel.playback.playTrack(it, listOf(it)) }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            preferences = preferences,
                            updateState = updateState,
                            updateInstallState = updateInstallState,
                            trackCount = allTracks.size,
                            isOnline = isOnline,
                            cleanupRemovedCount = cleanupRemovedCount,
                            groqModels = groqModels,
                            modelsLoading = modelsLoading,
                            modelsError = modelsError,
                            connectionTestState = connectionTestState,
                            batchLyricsProgress = batchLyricsProgress,
                            isBatchLyricsRunning = isBatchLyricsRunning,
                            batchLyricsCompletedResult = batchLyricsCompletedResult,
                            onBack = { navController.popBackStack() },
                            onSetThemeMode = { settingsViewModel.setThemeMode(it) },
                            onSetAccentTheme = { settingsViewModel.setAccentTheme(it) },
                            onSetLanguage = { settingsViewModel.setAppLanguage(it) },
                            onSetGlassStyle = { settingsViewModel.setGlassStyle(it) },
                            onSetGlassBlur = { settingsViewModel.setGlassBlurDp(it) },
                            onSetGlassVeil = { settingsViewModel.setGlassVeilOpacity(it) },
                            onSetGlassRefraction = { settingsViewModel.setGlassRefractionEnabled(it) },
                            onSetGlassLite = { settingsViewModel.setGlassLiteMode(it) },
                            onSetReduceTransparency = { settingsViewModel.setReduceTransparency(it) },
                            onSetHighContrast = { settingsViewModel.setHighContrastText(it) },
                            onSetPlayerLayout = { settingsViewModel.setPlayerLayout(it) },
                            onSaveGroqKey = { settingsViewModel.setGroqApiKey(it) },
                            onSetGroqTextModel = { settingsViewModel.setGroqTextModel(it) },
                            onSetGroqWhisperModel = { settingsViewModel.setGroqWhisperModel(it) },
                            onLoadGroqModels = { settingsViewModel.loadGroqModels() },
                            onTestGroqConnection = { settingsViewModel.testGroqConnection() },
                            onSetLyricsLanguage = { settingsViewModel.setLyricsLanguage(it) },
                            onSetTranslationLanguage = { settingsViewModel.setTranslationLanguage(it) },
                            onSetLyricsFolderUri = { settingsViewModel.setLyricsFolderTreeUri(it) },
                            onStartFillMissingLyrics = { settingsViewModel.startFillMissingLyrics() },
                            onCancelFillMissingLyrics = { settingsViewModel.cancelFillMissingLyrics() },
                            onRescanLibrary = { mainViewModel.syncLibrary() },
                            onCleanupUnavailable = { mainViewModel.cleanupUnavailableTracks() },
                            onCheckForUpdates = { settingsViewModel.checkForUpdates() },
                            onStartUpdateDownload = { settingsViewModel.startUpdateDownload() },
                            onCancelUpdateDownload = { settingsViewModel.cancelUpdateDownload() },
                            onInstallUpdate = { settingsViewModel.installDownloadedApk() },
                            onInstallPermissionReturned = { settingsViewModel.onInstallPermissionReturned() }
                        )
                    }
                }
            }
        }

        // Glass overlays drawn OUTSIDE the layerBackdrop Box!
        CompositionLocalProvider(LocalBackdrop provides if (useLiveBackdrop) backdrop else null) {
            if (isTabletOrWide && showMainChrome) {
                GlassNavigationRail(
                    selectedTab = selectedTab,
                    onSelectTab = ::navigateTopTab,
                    onReselectTab = { tab ->
                        when (tab) {
                            NavTab.HOME -> homeReselectCount++
                            NavTab.LIBRARY -> libraryReselectCount++
                            NavTab.SEARCH -> searchReselectCount++
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }

            AnimatedVisibility(
                visible = showMainChrome,
                enter = if (reduceAnimations) EnterTransition.None else fadeIn() + slideInVertically { it / 2 },
                exit = if (reduceAnimations) ExitTransition.None else fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (playbackState.currentTrack != null) {
                        MusicProArtworkAccentScope(artworkUri = playbackState.currentTrack?.artworkUri) {
                            FloatingMiniPlayer(
                                playbackState = playbackState,
                                positionMsFlow = mainViewModel.positionMs,
                                onOpenPlayer = { navController.navigate(PlayerRoute) { launchSingleTop = true } },
                                onTogglePlayPause = { mainViewModel.playback.togglePlayPause() },
                                onNext = { mainViewModel.playback.skipNext() },
                                modifier = Modifier.padding(
                                    bottom = if (isTabletOrWide) 16.dp else 0.dp,
                                    start = if (isTabletOrWide) 96.dp else 0.dp
                                )
                            )
                        }
                    }
                    if (!isTabletOrWide) {
                        FloatingPillNavigationBar(
                            selectedTab = selectedTab,
                            onSelectTab = ::navigateTopTab,
                            onReselectTab = { tab ->
                                when (tab) {
                                    NavTab.HOME -> homeReselectCount++
                                    NavTab.LIBRARY -> libraryReselectCount++
                                    NavTab.SEARCH -> searchReselectCount++
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    trackForPlaylistSheet?.let { track ->
        AddToPlaylistSheet(
            track = track,
            playlists = playlists,
            onSelectPlaylist = { plId -> mainViewModel.addTrackToPlaylist(plId, track.id) },
            onCreatePlaylist = { name -> mainViewModel.createPlaylist(name) },
            onDismiss = { trackForPlaylistSheet = null }
        )
    }
}

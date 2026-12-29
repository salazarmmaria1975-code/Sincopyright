package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.BluetoothScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.theme.AuraHiFiTheme
import com.example.viewmodel.AuraViewModel

private object Routes {
    const val LIBRARY = "library"
    const val PLAYER = "player"
    const val EQ = "eq"
    const val BLUETOOTH = "bluetooth"
}

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val mainDestinations = listOf(
    NavDestination(Routes.LIBRARY, "Biblioteca", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
    NavDestination(Routes.PLAYER, "Reproductor", Icons.Rounded.PlayCircle, Icons.Outlined.PlayCircle, "nav_player"),
    NavDestination(Routes.EQ, "Ecualizador", Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_eq"),
    NavDestination(Routes.BLUETOOTH, "Bluetooth", Icons.Rounded.BluetoothAudio, Icons.Outlined.BluetoothAudio, "nav_bluetooth")
)

private val allAudioMimeTypes = arrayOf(
    "audio/*",
    "application/ogg",
    "application/x-flac",
    "application/x-wav",
    "application/x-ape"
)

class MainActivity : ComponentActivity() {

    private val viewModel: AuraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        handleExternalAudioIntent(intent)

        setContent {
            AuraHiFiTheme {
                AuraHiFiRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalAudioIntent(intent)
    }

    private fun handleExternalAudioIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            intent.data?.let { uri ->
                viewModel.playFromExternalIntent(uri)
            }
        }
    }
}

@Composable
private fun AuraHiFiRoot(viewModel: AuraViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.LIBRARY

    val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val allUserTracks by viewModel.userTracks.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val btState by viewModel.bluetoothState.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val activeFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAudioUris(uris)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.importAudioFolder(it) }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshBluetoothState()
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showMiniPlayer = currentRoute != Routes.PLAYER && playbackState.currentTrack != null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 720.dp

        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    mainDestinations.forEach { dest ->
                        val selected = backStackEntry?.destination?.hierarchy?.any { it.route == dest.route } == true
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.15f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "rail_icon_scale"
                        )
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label,
                                    modifier = Modifier.scale(iconScale)
                                )
                            },
                            label = { Text(dest.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        AuraNavHost(
                            navController = navController,
                            filteredTracks = filteredTracks,
                            allUserTracks = allUserTracks,
                            playbackState = playbackState,
                            btState = btState,
                            engineState = engineState,
                            activeFilter = activeFilter,
                            searchQuery = searchQuery,
                            isImporting = isImporting,
                            statusBanner = statusBanner,
                            viewModel = viewModel,
                            onImportFiles = { filePickerLauncher.launch(allAudioMimeTypes) },
                            onImportFolder = { folderPickerLauncher.launch(null) },
                            onRequestBtPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    viewModel.refreshBluetoothState()
                                }
                            },
                            onNavigate = navigateTo,
                            bottomContentPadding = PaddingValues(bottom = if (showMiniPlayer) 80.dp else 12.dp)
                        )
                    }
                    if (showMiniPlayer) {
                        MiniPlayerBar(
                            playback = playbackState,
                            onOpenPlayer = { navigateTo(Routes.PLAYER) },
                            onTogglePlay = viewModel::togglePlayPause,
                            onNext = viewModel::nextTrack
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .background(Color.Transparent)
                            .navigationBarsPadding()
                            .padding(bottom = 8.dp)
                    ) {
                        if (showMiniPlayer) {
                            MiniPlayerBar(
                                playback = playbackState,
                                onOpenPlayer = { navigateTo(Routes.PLAYER) },
                                onTogglePlay = viewModel::togglePlayPause,
                                onNext = viewModel::nextTrack
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(30.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(30.dp))
                        ) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                mainDestinations.forEach { dest ->
                                    val selected = backStackEntry?.destination?.hierarchy?.any { it.route == dest.route } == true
                                    val iconScale by animateFloatAsState(
                                        targetValue = if (selected && engineState.smoothAnimations) 1.18f else 1f,
                                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                        label = "nav_icon_scale"
                                    )
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label,
                                                modifier = Modifier.scale(iconScale)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                AuraNavHost(
                    navController = navController,
                    filteredTracks = filteredTracks,
                    allUserTracks = allUserTracks,
                    playbackState = playbackState,
                    btState = btState,
                    engineState = engineState,
                    activeFilter = activeFilter,
                    searchQuery = searchQuery,
                    isImporting = isImporting,
                    statusBanner = statusBanner,
                    viewModel = viewModel,
                    onImportFiles = { filePickerLauncher.launch(allAudioMimeTypes) },
                    onImportFolder = { folderPickerLauncher.launch(null) },
                    onRequestBtPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            viewModel.refreshBluetoothState()
                        }
                    },
                    onNavigate = navigateTo,
                    bottomContentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
                    modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                )
            }
        }
    }
}

@Composable
private fun AuraNavHost(
    navController: androidx.navigation.NavHostController,
    filteredTracks: List<com.example.model.TrackItem>,
    allUserTracks: List<com.example.model.TrackItem>,
    playbackState: com.example.model.PlaybackUiState,
    btState: com.example.model.BluetoothAudioState,
    engineState: com.example.model.AudioEngineState,
    activeFilter: com.example.model.LibraryFilter,
    searchQuery: String,
    isImporting: Boolean,
    statusBanner: String?,
    viewModel: AuraViewModel,
    onImportFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onRequestBtPermission: () -> Unit,
    onNavigate: (String) -> Unit,
    bottomContentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Routes.LIBRARY,
        enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(240)) + fadeIn(tween(200))
        },
        exitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(240)) + fadeOut(tween(180))
        },
        popEnterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(240)) + fadeIn(tween(200))
        },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(240)) + fadeOut(tween(180))
        },
        modifier = modifier.fillMaxSize()
    ) {
        composable(Routes.LIBRARY) {
            LibraryScreen(
                tracks = filteredTracks,
                totalUserTrackCount = allUserTracks.size,
                playback = playbackState,
                btState = btState,
                activeFilter = activeFilter,
                searchQuery = searchQuery,
                isImporting = isImporting,
                statusBanner = statusBanner,
                onFilterChange = viewModel::setFilter,
                onSearchChange = viewModel::setSearchQuery,
                onImportFiles = onImportFiles,
                onImportFolder = onImportFolder,
                onTrackClick = { track ->
                    viewModel.playTrack(track)
                    onNavigate(Routes.PLAYER)
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onRemoveTrack = viewModel::removeTrack,
                onOpenBluetooth = { onNavigate(Routes.BLUETOOTH) },
                onDismissBanner = viewModel::clearStatusBanner,
                bottomContentPadding = bottomContentPadding
            )
        }

        composable(Routes.PLAYER) {
            PlayerScreen(
                playback = playbackState,
                btState = btState,
                userTracks = allUserTracks,
                smoothAnimations = engineState.smoothAnimations,
                onTogglePlayPause = viewModel::togglePlayPause,
                onNext = viewModel::nextTrack,
                onPrevious = viewModel::previousTrack,
                onSeekTo = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onToggleFavorite = viewModel::toggleFavorite,
                onSelectQueueTrack = viewModel::playTrack,
                onOpenBluetooth = { onNavigate(Routes.BLUETOOTH) },
                onOpenEq = { onNavigate(Routes.EQ) },
                onDismissError = viewModel::clearPlayerError,
                bottomContentPadding = bottomContentPadding
            )
        }

        composable(Routes.EQ) {
            EqualizerScreen(
                engineState = engineState,
                onToggleDsp = viewModel::setDspEnabled,
                onApplyPreset = viewModel::applyPreset,
                onBandChange = viewModel::updateBandLevel,
                onBassChange = viewModel::updateBassBoost,
                onVirtualizerChange = viewModel::updateVirtualizer,
                onLoudnessChange = viewModel::updateLoudnessGain,
                onToggleFloatOutput = viewModel::setPreferFloatOutput,
                onToggleSmoothAnimations = viewModel::setSmoothAnimations,
                bottomContentPadding = bottomContentPadding
            )
        }

        composable(Routes.BLUETOOTH) {
            BluetoothScreen(
                btState = btState,
                onRefresh = viewModel::refreshBluetoothState,
                onRequestBtPermission = onRequestBtPermission,
                onOpenBluetoothSettings = viewModel::openBluetoothSettings,
                onOpenDeveloperOptions = viewModel::openDeveloperOptions,
                bottomContentPadding = bottomContentPadding
            )
        }
    }
}

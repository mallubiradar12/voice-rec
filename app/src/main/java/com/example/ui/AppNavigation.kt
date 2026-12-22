package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import com.example.audio.RecordingPhase
import com.example.ui.components.RecordingStatusBanner
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AiConfigScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PinLockOverlay
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.RecordingModesScreen
import com.example.ui.screens.RecordingScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.viewmodel.AiConfigViewModel
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.VoxProViewModel

object Routes {
    const val SPLASH = "splash"
    const val MAIN = "main"
    const val HOME = "home"
    const val RECORDINGS = "recordings"
    const val STUDIO = "studio"
    const val AI = "ai"
    const val SETTINGS = "settings"
    const val AI_CONFIG = "ai_config"
    const val RECORDER = "recorder"
    const val MODES = "modes"
    const val PLAYER = "player/{id}"
    const val EDITOR = "editor/{id}"

    fun player(id: Long) = "player/$id"
    fun editor(id: Long) = "editor/$id"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(Routes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    BottomTab(Routes.RECORDINGS, "Clips", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    BottomTab(Routes.STUDIO, "Studio", Icons.Rounded.Tune, Icons.Outlined.Tune),
    BottomTab(Routes.AI, "AI", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    BottomTab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun VoxProApp(
    viewModel: VoxProViewModel,
    openRecorderRequested: Boolean,
    onConsumeOpenRecorder: () -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val activeRecordings by viewModel.activeRecordings.collectAsStateWithLifecycle()
    val filteredRecordings by viewModel.filteredRecordings.collectAsStateWithLifecycle()
    val totalDurationMs by viewModel.totalDurationMs.collectAsStateWithLifecycle()
    val totalStorageBytes by viewModel.totalStorageBytes.collectAsStateWithLifecycle()
    val activeCount by viewModel.activeCount.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val availableMics by viewModel.availableMics.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(openRecorderRequested, currentRoute) {
        if (openRecorderRequested && currentRoute != null && currentRoute != Routes.SPLASH) {
            onConsumeOpenRecorder()
            navController.navigate(Routes.RECORDER) { launchSingleTop = true }
        }
    }

    // Optional PIN lock gate
    if (settings.appLockEnabled && settings.appLockPinHash.isNotEmpty() && !isUnlocked && currentRoute != Routes.SPLASH) {
        PinLockOverlay(onUnlockAttempt = { viewModel.tryUnlock(it) })
        return
    }

    val isMainTab = currentRoute == Routes.MAIN
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { bottomTabs.size })
    val scope = rememberCoroutineScope()

    val studioViewModel: StudioViewModel = viewModel()
    val aiViewModel: AiViewModel = viewModel()
    val aiConfigViewModel: AiConfigViewModel = viewModel()
    val aiConfig by aiConfigViewModel.config.collectAsStateWithLifecycle()

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioFile(uri) { newId ->
                navController.navigate(Routes.player(newId)) { launchSingleTop = true }
            }
        }
    }

    val openAudioImporter = {
        importAudioLauncher.launch(arrayOf("audio/*"))
    }

    fun navigateToTab(route: String) {
        val targetIndex = bottomTabs.indexOfFirst { it.route == route }.coerceAtLeast(0)
        if (currentRoute != Routes.MAIN) {
            navController.navigate(Routes.MAIN) {
                popUpTo(Routes.MAIN) { inclusive = false }
                launchSingleTop = true
            }
        }
        scope.launch {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    BackHandler(enabled = isMainTab && pagerState.currentPage != 0) {
        scope.launch {
            pagerState.animateScrollToPage(0)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (isMainTab && !useRail) {
                    Column {
                        RecordingStatusBanner(
                            state = recordingState,
                            onOpenRecorder = { navController.navigate(Routes.RECORDER) },
                            onTogglePause = {
                                if (recordingState.phase == RecordingPhase.PAUSED) viewModel.resumeRecording()
                                else viewModel.pauseRecording()
                            },
                            onStop = { viewModel.stopAndSaveRecording() }
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            bottomTabs.forEachIndexed { index, tab ->
                                val selected = pagerState.currentPage == index
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
            ) {
                if (isMainTab && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        bottomTabs.forEachIndexed { index, tab ->
                            val selected = pagerState.currentPage == index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.MAIN
                    ) {
                        composable(Routes.SPLASH) {
                            SplashScreen(
                                onFinished = {
                                    navController.navigate(Routes.MAIN) {
                                        popUpTo(Routes.SPLASH) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.MAIN) {
                            val studioState by studioViewModel.state.collectAsStateWithLifecycle()
                            val aiState by aiViewModel.state.collectAsStateWithLifecycle()

                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 0,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                            ) { page ->
                                when (page) {
                                    0 -> HomeScreen(
                                        recordings = activeRecordings,
                                        totalDurationMs = totalDurationMs,
                                        totalStorageBytes = totalStorageBytes,
                                        activeCount = activeCount,
                                        selectedMode = selectedMode,
                                        playbackState = playbackState,
                                        onSelectMode = { viewModel.selectRecordingMode(it) },
                                        onRecordNow = { mode ->
                                            viewModel.selectRecordingMode(mode)
                                            navController.navigate(Routes.RECORDER)
                                        },
                                        onOpenModes = { navController.navigate(Routes.MODES) },
                                        onOpenRecordings = { filter ->
                                            viewModel.selectFilter(filter)
                                            navigateToTab(Routes.RECORDINGS)
                                        },
                                        onOpenPlayer = { id -> navController.navigate(Routes.player(id)) },
                                        onPlayPause = { rec -> viewModel.player.togglePlayPause(rec.filePath) },
                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                        onOpenStudio = { navigateToTab(Routes.STUDIO) },
                                        onOpenAi = { navigateToTab(Routes.AI) },
                                        onImportAudio = openAudioImporter
                                    )

                                    1 -> RecordingsScreen(
                                        recordings = filteredRecordings,
                                        searchQuery = searchQuery,
                                        selectedFilter = selectedFilter,
                                        sortOption = sortOption,
                                        playbackState = playbackState,
                                        onSearchChange = { viewModel.updateSearchQuery(it) },
                                        onSelectFilter = { viewModel.selectFilter(it) },
                                        onSelectSort = { viewModel.selectSort(it) },
                                        onPlayPause = { rec -> viewModel.player.togglePlayPause(rec.filePath) },
                                        onOpenPlayer = { id -> navController.navigate(Routes.player(id)) },
                                        onOpenEditor = { id -> navController.navigate(Routes.editor(id)) },
                                        onOpenStudio = { id ->
                                            studioViewModel.selectRecordingById(id)
                                            navigateToTab(Routes.STUDIO)
                                        },
                                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                                        onRename = { id, title -> viewModel.renameRecording(id, title) },
                                        onMoveToTrash = { viewModel.moveToTrash(it) },
                                        onRestore = { viewModel.restoreFromTrash(it) },
                                        onDeletePermanently = { viewModel.deletePermanently(it) },
                                        onBuildShareIntent = { viewModel.createShareIntent(it) },
                                        onImportAudio = openAudioImporter
                                    )

                                    2 -> StudioScreen(
                                        state = studioState,
                                        recordings = activeRecordings,
                                        playbackState = playbackState,
                                        onSelectRecording = { studioViewModel.selectRecording(it) },
                                        onApplyPreset = { studioViewModel.applyPreset(it) },
                                        onUpdateSettings = { studioViewModel.updateSettings(it) },
                                        onRenderPreview = { studioViewModel.renderPreview() },
                                        onSetCompareMode = { studioViewModel.setCompareMode(it) },
                                        onTogglePlayCompare = { studioViewModel.togglePlayCompare() },
                                        onSaveEnhancedCopy = { studioViewModel.saveEnhancedCopy() }
                                    )

                                    3 -> AiAssistantScreen(
                                        state = aiState,
                                        recordings = activeRecordings,
                                        onSelectRecording = { aiViewModel.selectRecording(it) },
                                        onRunPreviewAnalysis = { aiViewModel.runPreviewAnalysis() },
                                        onStartDictation = { aiViewModel.startOnDeviceDictation() },
                                        onStopDictation = { aiViewModel.stopOnDeviceDictation() },
                                        onSearchChange = { aiViewModel.updateSearchQuery(it) },
                                        onUpdateManualText = { aiViewModel.updateManualTranscriptText(it) },
                                        onExportTxtUri = { aiViewModel.exportTxtToUri(it) },
                                        onExportPdfUri = { aiViewModel.exportPdfToUri(it) },
                                        onShareTranscript = { asPdf, onReady ->
                                            aiViewModel.buildShareTranscriptIntent(asPdf, onReady)
                                        },
                                        onSelectTemplate = { aiViewModel.selectTemplate(it) },
                                        onGenerateTemplate = { aiViewModel.generateSelectedTemplate(it) },
                                        onExportTemplateTxtUri = { aiViewModel.exportTemplateTxtToUri(it) },
                                        onExportTemplatePdfUri = { aiViewModel.exportTemplatePdfToUri(it) },
                                        onShareTemplatePdf = { onReady -> aiViewModel.buildShareTemplateIntent(onReady) },
                                        playbackState = playbackState,
                                        onJumpToTimestamp = { rec, tsMs ->
                                            viewModel.player.loadAndPlay(rec.filePath, tsMs, true)
                                            navController.navigate(Routes.player(rec.id)) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenConfig = { navController.navigate(Routes.AI_CONFIG) }
                                    )

                                    4 -> SettingsScreen(
                                        settings = settings,
                                        availableMics = availableMics,
                                        appStorageUsedBytes = totalStorageBytes,
                                        deviceFreeBytes = viewModel.freeStorageBytes(),
                                        deviceTotalBytes = viewModel.totalDeviceStorageBytes(),
                                        onRefreshMics = { viewModel.refreshMicrophones() },
                                        onSetFormat = { viewModel.setAudioFormat(it) },
                                        onSetSampleRate = { viewModel.setSampleRate(it) },
                                        onSetQuality = { viewModel.setAudioQuality(it) },
                                        onSetStereo = { viewModel.setStereoEnabled(it) },
                                        onSetMic = { viewModel.setPreferredMic(it) },
                                        onSetTheme = { viewModel.setThemeOption(it) },
                                        onSetDefaultMode = { viewModel.setDefaultMode(it) },
                                        onSetBackgroundRecording = { viewModel.setBackgroundRecording(it) },
                                        onEnablePin = { viewModel.enablePinLock(it) },
                                        onDisablePin = { viewModel.disablePinLock() },
                                        aiStatusLabel = aiConfig.activeSummaryLabel(),
                                        onOpenAiConfig = { navController.navigate(Routes.AI_CONFIG) }
                                    )
                                }
                            }
                        }

                        composable(Routes.AI_CONFIG) {
                            val isTestingAll by aiConfigViewModel.isTestingAll.collectAsStateWithLifecycle()
                            val bannerMessage by aiConfigViewModel.bannerMessage.collectAsStateWithLifecycle()
                            AiConfigScreen(
                                config = aiConfig,
                                isTestingAll = isTestingAll,
                                bannerMessage = bannerMessage,
                                onSaveAndTestGroq = { aiConfigViewModel.saveAndTestGroq(it) },
                                onSaveAndTestOpenRouter = { aiConfigViewModel.saveAndTestOpenRouter(it) },
                                onSaveAndAutoConnectAll = { groq, or ->
                                    aiConfigViewModel.saveAllAndAutoConnect(groq, or)
                                },
                                onClearGroq = { aiConfigViewModel.clearGroqKey() },
                                onClearOpenRouter = { aiConfigViewModel.clearOpenRouterKey() },
                                onSetPreferredProvider = { aiConfigViewModel.setPreferredProvider(it) },
                                onSetGroqWhisperModel = { aiConfigViewModel.setGroqWhisperModel(it) },
                                onSetGroqChatModel = { aiConfigViewModel.setGroqChatModel(it) },
                                onSetOpenRouterModel = { aiConfigViewModel.setOpenRouterModel(it) },
                                onSetAutoConnectOnLaunch = { aiConfigViewModel.setAutoConnectOnLaunch(it) },
                                onSetAskBeforeAudioUpload = { aiConfigViewModel.setAskBeforeAudioUpload(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.RECORDER) {
                            RecordingScreen(
                                state = recordingState,
                                selectedMode = selectedMode,
                                settings = settings,
                                onStartRecording = { title, mode -> viewModel.startRecordingSession(title, mode) },
                                onPause = { viewModel.pauseRecording() },
                                onResume = { viewModel.resumeRecording() },
                                onStopAndSave = { viewModel.stopAndSaveRecording() },
                                onDiscard = { viewModel.discardRecording() },
                                onAddBookmark = { viewModel.addLiveBookmark() },
                                onRenameLive = { viewModel.renameLiveRecording(it) },
                                onOpenModes = { navController.navigate(Routes.MODES) },
                                onBack = { navController.popBackStack() },
                                onSavedNavigateToPlayer = { id ->
                                    navController.navigate(Routes.player(id)) {
                                        popUpTo(Routes.RECORDER) { inclusive = true }
                                    }
                                },
                                onConsumeSavedId = { viewModel.consumeLastSavedId() },
                                onClearNotice = { viewModel.clearRecordingNotice() }
                            )
                        }

                        composable(Routes.MODES) {
                            RecordingModesScreen(
                                selectedMode = selectedMode,
                                onSelectAndUse = {
                                    viewModel.selectRecordingMode(it)
                                    navController.popBackStack()
                                },
                                onStartWithMode = { mode ->
                                    viewModel.selectRecordingMode(mode)
                                    navController.navigate(Routes.RECORDER) {
                                        popUpTo(Routes.MODES) { inclusive = true }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = Routes.PLAYER,
                            arguments = listOf(navArgument("id") { type = NavType.LongType })
                        ) { entry ->
                            val id = entry.arguments?.getLong("id") ?: 0L
                            val recording by viewModel.observeRecording(id).collectAsStateWithLifecycle(null)
                            val bookmarks by viewModel.observeBookmarks(id).collectAsStateWithLifecycle(emptyList())
                            val transcript by viewModel.observeTranscript(id).collectAsStateWithLifecycle(null)

                            PlayerScreen(
                                recording = recording,
                                bookmarks = bookmarks,
                                transcript = transcript,
                                playbackState = playbackState,
                                onLoadAndPlay = { path, pos, auto -> viewModel.player.loadAndPlay(path, pos, auto) },
                                onTogglePlayPause = { path -> viewModel.player.togglePlayPause(path) },
                                onSeekTo = { viewModel.player.seekTo(it) },
                                onSkipBy = { viewModel.player.skipBy(it) },
                                onSetSpeed = { viewModel.player.setSpeed(it) },
                                onAddBookmark = { pos, label -> viewModel.addPlaybackBookmark(id, pos, label) },
                                onDeleteBookmark = { viewModel.deleteBookmark(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onRename = { recId, title -> viewModel.renameRecording(recId, title) },
                                onExportUri = { rec, uri -> viewModel.exportRecording(rec, uri) },
                                onBuildShareIntent = { viewModel.createShareIntent(it) },
                                onOpenEditor = { navController.navigate(Routes.editor(it)) },
                                onOpenStudio = { recId ->
                                    studioViewModel.selectRecordingById(recId)
                                    navigateToTab(Routes.STUDIO)
                                },
                                onOpenAi = { recId ->
                                    aiViewModel.selectRecordingById(recId)
                                    navigateToTab(Routes.AI)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = Routes.EDITOR,
                            arguments = listOf(navArgument("id") { type = NavType.LongType })
                        ) { entry ->
                            val id = entry.arguments?.getLong("id") ?: 0L
                            val editorViewModel: EditorViewModel = viewModel()
                            val editorState by editorViewModel.state.collectAsStateWithLifecycle()

                            LaunchedEffect(id) {
                                editorViewModel.loadRecording(id)
                            }

                            EditorScreen(
                                state = editorState,
                                allRecordings = activeRecordings,
                                playbackState = playbackState,
                                onRangeChange = { s, e -> editorViewModel.updateRange(s, e) },
                                onSplitPointChange = { editorViewModel.updateSplitPoint(it) },
                                onTrim = { editorViewModel.applyTrim() },
                                onCutSelection = { editorViewModel.applyCutSelection() },
                                onSplitAndSave = { editorViewModel.applySplitAndSaveBoth() },
                                onMergeWith = { editorViewModel.applyMergeWith(it) },
                                onUndo = { editorViewModel.undo() },
                                onRedo = { editorViewModel.redo() },
                                onTogglePreviewPlay = { path -> viewModel.player.togglePlayPause(path) },
                                onSaveCopy = { editorViewModel.saveAsCopy(it) },
                                onConfirmOverwrite = { editorViewModel.overwriteOriginalConfirmed() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

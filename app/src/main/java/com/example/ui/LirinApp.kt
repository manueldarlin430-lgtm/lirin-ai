package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.signOutUser
import com.example.core.DataSaverStore
import com.example.core.NetworkMonitor
import com.example.core.VoiceAudioController
import com.example.data.GeminiAiService
import com.example.data.LirinFirestoreRepository
import com.example.data.UiState
import com.example.ui.components.FriendlyNoticeCard
import com.example.ui.components.NetworkAndSaverBadge
import com.example.ui.screens.BrainScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StudiesScreen
import com.example.ui.screens.VideoScreen
import com.example.ui.screens.VoicesScreen
import com.example.ui.theme.LirinTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

sealed class LirinRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : LirinRoute("inicio", "Inicio", Icons.Rounded.Home, Icons.Outlined.Home)
    data object Brain : LirinRoute("cerebro", "Cerebro", Icons.Rounded.Psychology, Icons.Outlined.Psychology)
    data object Video : LirinRoute("video", "Video", Icons.Rounded.Movie, Icons.Outlined.Movie)
    data object Voices : LirinRoute("voces", "Voces", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq)
    data object Studies : LirinRoute("estudios", "Estudios", Icons.Rounded.School, Icons.Outlined.School)
    data object Profile : LirinRoute("perfil", "Perfil", Icons.Rounded.Person, Icons.Outlined.Person)
}

private val PRIMARY_TABS = listOf(
    LirinRoute.Home,
    LirinRoute.Brain,
    LirinRoute.Video,
    LirinRoute.Voices,
    LirinRoute.Studies
)

private val ALL_TABS = listOf(
    LirinRoute.Home,
    LirinRoute.Brain,
    LirinRoute.Video,
    LirinRoute.Voices,
    LirinRoute.Studies,
    LirinRoute.Profile
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LirinAuthenticatedShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: LirinViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LirinViewModel(
                    appContext = app.applicationContext,
                    currentUserId = currentUserId,
                    repository = LirinFirestoreRepository(db),
                    dataSaverStore = DataSaverStore(app.applicationContext),
                    networkMonitor = NetworkMonitor(app.applicationContext),
                    aiService = GeminiAiService(),
                    voiceAudioController = VoiceAudioController(app.applicationContext)
                )
            }
        }
    )

    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val settings by viewModel.dataSaverSettings.collectAsStateWithLifecycle()
    val drafts by viewModel.offlineDrafts.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val selectedBrainMode by viewModel.selectedBrainMode.collectAsStateWithLifecycle()
    val brainStreamState by viewModel.brainStreamState.collectAsStateWithLifecycle()
    val videosState by viewModel.videosState.collectAsStateWithLifecycle()
    val videoStudioState by viewModel.videoStudioState.collectAsStateWithLifecycle()
    val videoAnalysisState by viewModel.videoAnalysisState.collectAsStateWithLifecycle()
    val voicesState by viewModel.voicesState.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val ttsStudioState by viewModel.ttsStudioState.collectAsStateWithLifecycle()
    val studySessionsState by viewModel.studySessionsState.collectAsStateWithLifecycle()
    val activeStudySessionId by viewModel.activeStudySessionId.collectAsStateWithLifecycle()
    val studyActionState by viewModel.studyActionState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()
    val videos = (videosState as? UiState.Success)?.data ?: emptyList()
    val voices = (voicesState as? UiState.Success)?.data ?: emptyList()
    val studies = (studySessionsState as? UiState.Success)?.data ?: emptyList()
    val saverActive = settings.isDataSaverActive(networkStatus)

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: LirinRoute.Home.route

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LirinTheme(
        themeMode = settings.themeMode,
        largeText = settings.largeTextEnabled
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 660.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    val activeTitle = ALL_TABS.firstOrNull { it.route == currentRoute }?.label ?: "LIRIN AI"
                    CenterAlignedTopAppBar(
                        title = {
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                Text(
                                    text = if (currentRoute == LirinRoute.Home.route) "LIRIN AI" else activeTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        navigationIcon = {
                            NetworkAndSaverBadge(
                                networkStatus = networkStatus,
                                dataSaverActive = saverActive,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        },
                        actions = {
                            if (!useRail) {
                                IconButton(
                                    onClick = { navigateTo(LirinRoute.Profile.route) },
                                    modifier = Modifier.testTag("nav_profile_button")
                                ) {
                                    Icon(
                                        imageVector = if (currentRoute == LirinRoute.Profile.route) {
                                            Icons.Rounded.Person
                                        } else {
                                            Icons.Outlined.Person
                                        },
                                        contentDescription = "Perfil y Ahorro de datos",
                                        tint = if (currentRoute == LirinRoute.Profile.route) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            PRIMARY_TABS.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            ALL_TABS.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        verticalArrangement = Arrangement.Top
                    ) {
                        if (bannerMessage != null) {
                            FriendlyNoticeCard(
                                message = bannerMessage!!,
                                onDismiss = { viewModel.clearBanner() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            NavHost(
                                navController = navController,
                                startDestination = LirinRoute.Home.route
                            ) {
                                composable(LirinRoute.Home.route) {
                                    HomeScreen(
                                        profile = profile,
                                        networkStatus = networkStatus,
                                        settings = settings,
                                        drafts = drafts,
                                        conversationCount = conversations.size,
                                        videoCount = videos.size,
                                        voiceCount = voices.size,
                                        studyCount = studies.size,
                                        onNavigateToBrain = { navigateTo(LirinRoute.Brain.route) },
                                        onNavigateToVideo = { navigateTo(LirinRoute.Video.route) },
                                        onNavigateToVoices = { navigateTo(LirinRoute.Voices.route) },
                                        onNavigateToStudies = { navigateTo(LirinRoute.Studies.route) },
                                        onNavigateToProfile = { navigateTo(LirinRoute.Profile.route) },
                                        onSyncDraft = { viewModel.syncOfflineDraft(it) },
                                        onDeleteDraft = { viewModel.deleteOfflineDraft(it) }
                                    )
                                }

                                composable(LirinRoute.Brain.route) {
                                    BrainScreen(
                                        conversationsState = conversationsState,
                                        activeConversationId = activeConversationId,
                                        messagesState = activeMessagesState,
                                        selectedMode = selectedBrainMode,
                                        streamState = brainStreamState,
                                        networkStatus = networkStatus,
                                        playbackState = playbackState,
                                        onSelectMode = { viewModel.selectBrainMode(it) },
                                        onNewConversation = { viewModel.startNewConversation() },
                                        onSelectConversation = { viewModel.selectConversation(it) },
                                        onDeleteConversation = { viewModel.deleteConversation(it) },
                                        onSendMessage = { viewModel.sendBrainMessage(it) },
                                        onSpeakAloud = { viewModel.speakTextAloud(it) },
                                        onStopSpeaking = { viewModel.stopAudioPlayback() }
                                    )
                                }

                                composable(LirinRoute.Video.route) {
                                    VideoScreen(
                                        studioState = videoStudioState,
                                        analysisState = videoAnalysisState,
                                        videosState = videosState,
                                        networkStatus = networkStatus,
                                        settings = settings,
                                        onCreateVideo = { p, st, ar, dur, bypass ->
                                            viewModel.createVideoFromPrompt(p, st, ar, dur, bypass)
                                        },
                                        onAnalyzeVideo = { viewModel.analyzeSelectedVideo(it) },
                                        onDeleteVideo = { viewModel.deleteVideoProject(it) }
                                    )
                                }

                                composable(LirinRoute.Voices.route) {
                                    VoicesScreen(
                                        liveState = liveVoiceState,
                                        ttsState = ttsStudioState,
                                        playbackState = playbackState,
                                        voicesState = voicesState,
                                        dataSaverActive = saverActive,
                                        onSelectLiveVoice = { viewModel.selectLiveVoice(it) },
                                        onStartLive = { viewModel.startLiveVoiceConversation() },
                                        onStopLive = { viewModel.stopLiveVoiceConversation() },
                                        onSendLiveText = { viewModel.sendLiveTextMessage(it) },
                                        onSaveLiveTranscript = { viewModel.saveLiveTranscriptToLibrary() },
                                        onUpdateTtsConfig = { v, cloud, r, p ->
                                            viewModel.updateTtsConfig(v, cloud, r, p)
                                        },
                                        onSynthesizeAndPlay = { text, save ->
                                            viewModel.synthesizeAndPlayTts(text, save)
                                        },
                                        onPauseOrResume = { viewModel.pauseOrResumeAudioPlayback() },
                                        onStopPlayback = { viewModel.stopAudioPlayback() },
                                        onPlayClip = { viewModel.playSavedVoiceClip(it) },
                                        onDeleteClip = { id, fn -> viewModel.deleteVoiceClip(id, fn) }
                                    )
                                }

                                composable(LirinRoute.Studies.route) {
                                    StudiesScreen(
                                        sessionsState = studySessionsState,
                                        activeSessionId = activeStudySessionId,
                                        actionState = studyActionState,
                                        onCreateSession = { t, lvl -> viewModel.createStudySession(t, lvl) },
                                        onSelectSession = { viewModel.selectStudySession(it) },
                                        onDeleteSession = { viewModel.deleteStudySession(it) },
                                        onAskTutor = { s, q -> viewModel.askTutorQuestion(s, q) },
                                        onAnswerQuiz = { s, qi, oi -> viewModel.answerQuizQuestion(s, qi, oi) },
                                        onToggleTask = { s, ti -> viewModel.toggleStudyTask(s, ti) }
                                    )
                                }

                                composable(LirinRoute.Profile.route) {
                                    ProfileScreen(
                                        profile = profile,
                                        userEmail = Firebase.auth.currentUser?.email,
                                        networkStatus = networkStatus,
                                        settings = settings,
                                        onSaveProfile = { n, t -> viewModel.updateDisplayNameAndTone(n, t) },
                                        onSetDataSaverOnMobile = { viewModel.setDataSaverOnMobile(it) },
                                        onSetForceDataSaver = { viewModel.setForceDataSaver(it) },
                                        onSetShortResponses = { viewModel.setShortResponses(it) },
                                        onSetWifiOnlyHeavy = { viewModel.setWifiOnlyHeavyDownloads(it) },
                                        onSetLargeText = { viewModel.setLargeTextEnabled(it) },
                                        onSetThemeMode = { viewModel.setThemeMode(it) },
                                        onExportData = { cb -> viewModel.exportUserData(cb) },
                                        onSignOut = {
                                            signOutUser(credentialManager, scope)
                                        },
                                        onDeleteAccountAndData = { onOk, onErr ->
                                            viewModel.deleteAccountAndAllData(onOk, onErr)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.edgehybrid.agent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.edgehybrid.agent.data.local.LessonsDao
import com.edgehybrid.agent.data.local.SecureKeyStore
import com.edgehybrid.agent.mcp.McpServerRegistry
import com.edgehybrid.agent.tool.SkillLoader
import com.edgehybrid.agent.ui.chat.ChatRoute
import com.edgehybrid.agent.ui.chat.ChatViewModel
import com.edgehybrid.agent.ui.components.AuraBottomNavigationBar
import com.edgehybrid.agent.ui.components.AuraHeader
import com.edgehybrid.agent.ui.hub.WorkspaceHubScreen
import com.edgehybrid.agent.ui.settings.SettingsScreen
import com.edgehybrid.agent.ui.skills.SkillsScreen
import com.edgehybrid.agent.ui.theme.EdgeHybridTheme
import com.edgehybrid.agent.ui.tools.ToolsRoute
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var keyStore: SecureKeyStore

    @Inject
    lateinit var lessonsDao: LessonsDao

    @Inject
    lateinit var userSkillStore: com.edgehybrid.agent.skills.UserSkillStore

    @Inject
    lateinit var skillLoader: SkillLoader

    @Inject
    lateinit var mcpRegistry: McpServerRegistry

    @Inject
    lateinit var taskStore: com.edgehybrid.agent.scheduled.ScheduledTaskStore

    @Inject
    lateinit var libraryStore: com.edgehybrid.agent.library.LibraryStore

    @Inject
    lateinit var userMemoryDao: com.edgehybrid.agent.memory.UserMemoryDao

    @Inject
    lateinit var infoBoxStore: com.edgehybrid.agent.infobox.InfoBoxStore

    @Inject
    lateinit var localInferenceEngine: com.edgehybrid.agent.agent.LocalLiteRtEngine

    @Inject
    lateinit var deviceCapabilityProbe: com.edgehybrid.agent.agent.DeviceCapabilityProbe

    @Inject
    lateinit var textEmbedder: com.edgehybrid.agent.rag.MediaPipeTextEmbedder

    @Inject
    lateinit var mediaSearchStore: com.edgehybrid.agent.media.MediaSearchStore

    @Inject
    lateinit var cameraRollIndexer: com.edgehybrid.agent.media.CameraRollIndexer

    @Inject
    lateinit var thumbnailCache: com.edgehybrid.agent.media.ThumbnailCache

    @Inject
    lateinit var smartAlbumIndexScheduler: com.edgehybrid.agent.media.SmartAlbumIndexScheduler

    @Inject
    lateinit var decisionRunner: com.edgehybrid.agent.decisionlab.MediaPipeDecisionRunner

    @Inject
    lateinit var audioScribeTranscriber: com.edgehybrid.agent.audioscribe.AudioScribeTranscriber

    @Inject
    lateinit var videoFrameIndexer: com.edgehybrid.agent.videomomentfinder.VideoFrameIndexer

    @Inject
    lateinit var localTtsEngine: com.edgehybrid.agent.tts.LocalTtsEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EdgeHybridTheme {
                MainAppScreen(
                    keyStore = keyStore,
                    lessonsDao = lessonsDao,
                    skillLoader = skillLoader,
                    mcpRegistry = mcpRegistry,
                    userSkillStore = userSkillStore,
                    taskStore = taskStore,
                    libraryStore = libraryStore,
                    userMemoryDao = userMemoryDao,
                    infoBoxStore = infoBoxStore,
                    localInferenceEngine = localInferenceEngine,
                    deviceCapabilityProbe = deviceCapabilityProbe,
                    textEmbedder = textEmbedder,
                    mediaSearchStore = mediaSearchStore,
                    cameraRollIndexer = cameraRollIndexer,
                    thumbnailCache = thumbnailCache,
                    smartAlbumIndexScheduler = smartAlbumIndexScheduler,
                    decisionRunner = decisionRunner,
                    audioScribeTranscriber = audioScribeTranscriber,
                    videoFrameIndexer = videoFrameIndexer,
                    localTtsEngine = localTtsEngine
                )
            }
        }
    }
}

/** Tab indices */
private const val TAB_CHAT      = 0
private const val TAB_SKILLS    = 1
private const val TAB_TOOLS     = 2
private const val TAB_HUB       = 3
private const val TAB_SETTINGS  = 4
private const val TAB_SCHEDULED = 5
private const val TAB_LIBRARY   = 6
private const val TAB_MEMORY    = 7
private const val TAB_INFO_BOX  = 8
private const val TAB_MEDIA     = 9
private const val TAB_GALLERY_LAB = 10
private const val TAB_LOCAL_FEATURES = 11

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainAppScreen(
    keyStore: SecureKeyStore,
    lessonsDao: LessonsDao,
    skillLoader: SkillLoader,
    mcpRegistry: McpServerRegistry,
    userSkillStore: com.edgehybrid.agent.skills.UserSkillStore,
    taskStore: com.edgehybrid.agent.scheduled.ScheduledTaskStore,
    libraryStore: com.edgehybrid.agent.library.LibraryStore,
    userMemoryDao: com.edgehybrid.agent.memory.UserMemoryDao,
    infoBoxStore: com.edgehybrid.agent.infobox.InfoBoxStore,
    localInferenceEngine: com.edgehybrid.agent.agent.LocalLiteRtEngine,
    deviceCapabilityProbe: com.edgehybrid.agent.agent.DeviceCapabilityProbe,
    textEmbedder: com.edgehybrid.agent.rag.MediaPipeTextEmbedder,
    mediaSearchStore: com.edgehybrid.agent.media.MediaSearchStore,
    cameraRollIndexer: com.edgehybrid.agent.media.CameraRollIndexer,
    thumbnailCache: com.edgehybrid.agent.media.ThumbnailCache,
    smartAlbumIndexScheduler: com.edgehybrid.agent.media.SmartAlbumIndexScheduler,
    decisionRunner: com.edgehybrid.agent.decisionlab.MediaPipeDecisionRunner,
    audioScribeTranscriber: com.edgehybrid.agent.audioscribe.AudioScribeTranscriber,
    videoFrameIndexer: com.edgehybrid.agent.videomomentfinder.VideoFrameIndexer,
    localTtsEngine: com.edgehybrid.agent.tts.LocalTtsEngine
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_CHAT) }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val modelStore = remember(appCtx) {
        com.edgehybrid.agent.flags.ModelSelectionStore(
            com.edgehybrid.agent.flags.SharedPreferencesFlagStore(appCtx)
        )
    }
    val selectedLocalModel = modelStore.asrModelPath
    val backStack = remember { mutableStateListOf<Int>() }
    val forwardStack = remember { mutableStateListOf<Int>() }

    fun navigateTo(targetTab: Int) {
        if (targetTab == selectedTab) return
        backStack.add(selectedTab)
        forwardStack.clear()
        selectedTab = targetTab
    }

    fun goBack() {
        if (backStack.isNotEmpty()) {
            forwardStack.add(selectedTab)
            selectedTab = backStack.removeAt(backStack.lastIndex)
        } else if (selectedTab != TAB_CHAT) {
            forwardStack.add(selectedTab)
            selectedTab = TAB_CHAT
        }
    }

    fun goForward() {
        if (forwardStack.isNotEmpty()) {
            backStack.add(selectedTab)
            selectedTab = forwardStack.removeAt(forwardStack.lastIndex)
        }
    }

    BackHandler(enabled = backStack.isNotEmpty() || selectedTab != TAB_CHAT) {
        goBack()
    }

    val chatViewModel: ChatViewModel = hiltViewModel()
    val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()

    val tabTitle = when (selectedTab) {
        TAB_CHAT      -> "Chat"
        TAB_SKILLS    -> "Skills & Scripts"
        TAB_TOOLS     -> "Device Tools"
        TAB_HUB       -> "Workspaces"
        TAB_SETTINGS  -> "Settings"
        TAB_SCHEDULED -> "Scheduled"
        TAB_LIBRARY   -> "Library"
        TAB_MEMORY    -> "Memory & Personalization"
        TAB_INFO_BOX  -> "Info Box"
        TAB_MEDIA     -> "Media Search"
        TAB_GALLERY_LAB -> "Gallery Lab"
        TAB_LOCAL_FEATURES -> "Local Features"
        else          -> "Chat"
    }

    Scaffold(
        topBar = {
            if (selectedTab in 0..11) {
                AuraHeader(
                    title = if (selectedTab == TAB_CHAT) {
                        chatState.sessions.firstOrNull { it.id == chatState.currentSessionId }
                            ?.title
                            ?.takeIf { it.isNotBlank() }
                            ?: "New conversation"
                    } else {
                        tabTitle
                    },
                    subtitle = "Edge Hybrid Agent",
                    canGoBack = backStack.isNotEmpty() || selectedTab != TAB_CHAT,
                    onBackClick = ::goBack,
                    canGoForward = forwardStack.isNotEmpty(),
                    onForwardClick = ::goForward,
                    onProfileClick = { navigateTo(TAB_SETTINGS) },
                    actions = if (selectedTab == TAB_CHAT) {
                        {
                            IconButton(onClick = chatViewModel::toggleSessionDrawer) {
                                Icon(
                                    Icons.AutoMirrored.Filled.MenuOpen,
                                    contentDescription = "Conversations"
                                )
                            }
                            IconButton(onClick = chatViewModel::createNewSession) {
                                Icon(Icons.Default.Add, contentDescription = "New chat")
                            }
                            IconButton(onClick = chatViewModel::clearChat) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Clear chat history"
                                )
                            }
                        }
                    } else null
                )
            }
        },
        bottomBar = {
            if (selectedTab in 0..11 && !WindowInsets.isImeVisible) {
                AuraBottomNavigationBar(
                    selectedTab = selectedTab,
                    onTabSelected = ::navigateTo
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            when (selectedTab) {
                TAB_CHAT -> ChatRoute(
                    viewModel = chatViewModel,
                    onOpenSettings = { navigateTo(TAB_SETTINGS) },
                    onOpenScheduled = { navigateTo(TAB_SCHEDULED) },
                    onOpenLibrary = { navigateTo(TAB_LIBRARY) },
                    onOpenMemory = { navigateTo(TAB_MEMORY) },
                    onOpenInfoBox = { navigateTo(TAB_INFO_BOX) },
                    onOpenMedia = { navigateTo(TAB_MEDIA) },
                    onOpenGalleryLab = { navigateTo(TAB_GALLERY_LAB) }
                )

                TAB_SKILLS -> SkillsScreen(
                    skillLoader = skillLoader,
                    mcpRegistry = mcpRegistry,
                    userSkillStore = userSkillStore,
                    onNavigateBack = ::goBack
                )

                TAB_TOOLS -> ToolsRoute()

                TAB_HUB -> WorkspaceHubScreen(
                    onOpenScheduled = { navigateTo(TAB_SCHEDULED) },
                    onOpenLibrary = { navigateTo(TAB_LIBRARY) },
                    onOpenMemory = { navigateTo(TAB_MEMORY) },
                    onOpenInfoBox = { navigateTo(TAB_INFO_BOX) }
                )

                TAB_SETTINGS -> SettingsScreen(
                    keyStore = keyStore,
                    lessonsDao = lessonsDao,
                    onNavigateBack = ::goBack,
                    localInferenceEngine = localInferenceEngine,
                    deviceCapabilityProbe = deviceCapabilityProbe,
                    textEmbedder = textEmbedder
                )

                TAB_SCHEDULED -> com.edgehybrid.agent.ui.scheduled.ScheduledTasksScreen(
                    taskStore = taskStore,
                    onNavigateBack = ::goBack
                )

                TAB_LIBRARY -> com.edgehybrid.agent.ui.library.LibraryScreen(
                    libraryStore = libraryStore,
                    onNavigateBack = ::goBack
                )

                TAB_MEMORY -> com.edgehybrid.agent.ui.memory.MemoryManagerScreen(
                    userMemoryDao = userMemoryDao,
                    onNavigateBack = ::goBack
                )

                TAB_MEDIA -> com.edgehybrid.agent.ui.media.MediaSearchScreen(
                    embedder = textEmbedder,
                    store = mediaSearchStore,
                    indexer = cameraRollIndexer,
                    thumbnails = thumbnailCache,
                    scheduler = smartAlbumIndexScheduler,
                )

                TAB_GALLERY_LAB -> com.edgehybrid.agent.ui.gallerylab.GalleryLabScreen(
                    decisionRunner = decisionRunner,
                    audioTranscriber = audioScribeTranscriber,
                    videoIndexer = videoFrameIndexer,
                    embedder = textEmbedder,
                    localEngine = localInferenceEngine,
                    selectedModelPath = selectedLocalModel,
                    ttsEngine = localTtsEngine,
                    selectedTtsModelPath = modelStore.ttsModelPath,
                )

                TAB_LOCAL_FEATURES -> com.edgehybrid.agent.ui.settings.FeaturesAndModelsScreen()

                TAB_INFO_BOX -> com.edgehybrid.agent.ui.infobox.InfoBoxScreen(
                    infoBoxStore = infoBoxStore,
                    onNavigateBack = ::goBack,
                    onSendToChat = { prompt ->
                        chatViewModel.send(prompt, null)
                        navigateTo(TAB_CHAT)
                    }
                )
            }
        }
    }
}
package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.config.configureAppCheck
import com.example.data.CrewRepository
import com.example.data.UiState
import com.example.ui.CrewCallViewModel
import com.example.ui.CrewTab
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallDashboardScreen
import com.example.ui.screens.MemorySettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.screens.YouTubeStudioScreen
import com.example.ui.theme.NovaPrimary
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.CrewCallTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure Firebase App Check with launch intent before setContent, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CrewCallTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianVoid) {
                    AppNavigation()
                }
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedCrewShell(
                currentUserId = user.uid,
                displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Creator",
                userEmail = user.email.orEmpty()
            )
        }
    }
}

private fun CrewTab.icon(): ImageVector = when (this) {
    CrewTab.CALL -> Icons.Filled.VideoCall
    CrewTab.COLLAB -> Icons.Filled.Groups
    CrewTab.STUDIO -> Icons.Filled.PlayCircle
    CrewTab.MEMORY -> Icons.Filled.Memory
}

@Composable
private fun AuthenticatedCrewShell(
    currentUserId: String,
    displayName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: CrewCallViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                CrewCallViewModel(
                    app = app,
                    repository = CrewRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName
                )
            }
        }
    )

    val activeTab by vm.activeTab.collectAsStateWithLifecycle()
    val selectedAgent by vm.selectedAgent.collectAsStateWithLifecycle()
    val agentStatuses by vm.agentStatuses.collectAsStateWithLifecycle()
    val messagesState by vm.messagesState.collectAsStateWithLifecycle()
    val tasksState by vm.tasksState.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val auditsState by vm.auditsState.collectAsStateWithLifecycle()
    val workspacesState by vm.workspacesState.collectAsStateWithLifecycle()
    val voiceEnergy by vm.voiceEngine.amplitude.collectAsStateWithLifecycle()
    val partialTranscript by vm.voiceEngine.partialText.collectAsStateWithLifecycle()
    val isListening by vm.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by vm.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val callSeconds by vm.callSeconds.collectAsStateWithLifecycle()
    val callActive by vm.callActive.collectAsStateWithLifecycle()
    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()

    val studioTitle by vm.studioTitle.collectAsStateWithLifecycle()
    val studioNotes by vm.studioVideoNotes.collectAsStateWithLifecycle()
    val liveScore by vm.liveTitleScore.collectAsStateWithLifecycle()
    val thumbnailUri by vm.thumbnailUri.collectAsStateWithLifecycle()
    val channelInfo by vm.channelInfo.collectAsStateWithLifecycle()
    val channelLoading by vm.channelLoading.collectAsStateWithLifecycle()

    val loadedVideo by vm.loadedVideo.collectAsStateWithLifecycle()
    val videoThumb by vm.videoThumb.collectAsStateWithLifecycle()
    val trimStartMs by vm.trimStartMs.collectAsStateWithLifecycle()
    val trimEndMs by vm.trimEndMs.collectAsStateWithLifecycle()
    val trimProgress by vm.trimProgress.collectAsStateWithLifecycle()
    val exportedVideo by vm.exportedVideoFile.collectAsStateWithLifecycle()
    val exportedSrt by vm.exportedSrtFile.collectAsStateWithLifecycle()
    val captionDraft by vm.captionDraft.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMsg) {
        if (!toastMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toastMsg!!)
            vm.clearToast()
        }
    }

    if (activeTab != CrewTab.CALL) {
        BackHandler { vm.selectTab(CrewTab.CALL) }
    }

    val profile = (profileState as? UiState.Success)?.data
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val audits = (auditsState as? UiState.Success)?.data.orEmpty()
    val workspaces = (workspacesState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 760.dp

        Scaffold(
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianCard,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        CrewTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(tab) },
                                icon = { Icon(tab.icon(), contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NovaPrimary,
                                    selectedTextColor = NovaPrimary,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = ObsidianCardElevated
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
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
                    NavigationRail(containerColor = ObsidianCard) {
                        CrewTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = tab == activeTab,
                                onClick = { vm.selectTab(tab) },
                                icon = { Icon(tab.icon(), contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NovaPrimary,
                                    selectedTextColor = NovaPrimary,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = ObsidianCardElevated
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        CrewTab.CALL -> CallDashboardScreen(
                            selectedAgent = selectedAgent,
                            agentStatuses = agentStatuses,
                            messages = messages,
                            voiceEnergy = voiceEnergy,
                            partialTranscript = partialTranscript,
                            isListening = isListening,
                            isSpeaking = isSpeaking,
                            callSeconds = callSeconds,
                            callActive = callActive,
                            onSelectAgent = vm::selectAgent,
                            onStartVoice = vm::startVoiceInput,
                            onStopVoice = vm::stopVoiceInput,
                            onInterrupt = vm::interruptSpeaking,
                            onToggleCall = vm::toggleCallActive,
                            onSendText = { txt -> vm.sendPromptToAgent(selectedAgent, txt) },
                            onCancelAgent = vm::cancelAgentTask,
                            onShowPrivacyNote = {
                                scope.let {
                                    vm.interruptSpeaking()
                                }
                                // Surface clear privacy confirmation
                                android.widget.Toast.makeText(
                                    context,
                                    "Privacy Shield Active: Camera is off. Your face is never shown to AI agents.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        )

                        CrewTab.COLLAB -> WorkspaceScreen(
                            workspaces = workspaces,
                            activeWorkspaceId = profile?.activeWorkspaceId.orEmpty(),
                            onCreateRoom = vm::createWorkspaceRoom,
                            onJoinRoom = vm::joinWorkspaceRoom,
                            onSelectRoom = vm::setActiveWorkspace,
                            onPushLiveEdit = vm::pushWorkspaceEdit,
                            onAskAgentOnRoom = { agent, prompt ->
                                vm.selectTab(CrewTab.CALL)
                                vm.sendPromptToAgent(agent, prompt)
                            }
                        )

                        CrewTab.STUDIO -> YouTubeStudioScreen(
                            connectedHandle = profile?.youtubeHandle.orEmpty(),
                            channelInfo = channelInfo,
                            channelLoading = channelLoading,
                            studioTitle = studioTitle,
                            studioNotes = studioNotes,
                            liveScore = liveScore,
                            thumbnailUri = thumbnailUri,
                            audits = audits,
                            loadedVideo = loadedVideo,
                            videoThumb = videoThumb,
                            trimStartMs = trimStartMs,
                            trimEndMs = trimEndMs,
                            trimProgress = trimProgress,
                            exportedVideoFile = exportedVideo,
                            exportedSrtFile = exportedSrt,
                            captionDraft = captionDraft,
                            videoProcessor = vm.videoProcessor,
                            onConnectChannel = vm::connectYouTubeChannel,
                            onTitleChanged = vm::onStudioTitleChanged,
                            onNotesChanged = vm::onStudioVideoNotesChanged,
                            onThumbnailSelected = vm::onThumbnailSelected,
                            onAnalyzeNow = { vm.analyzeTitleNow(saveToHistory = false) },
                            onApplyAltTitle = vm::applyAlternativeTitle,
                            onSaveAudit = vm::saveCurrentAuditToHistory,
                            onDeleteAudit = vm::deleteAudit,
                            onChannelAudit = vm::askAiForChannelAudit,
                            onVideoPicked = vm::loadVideoFile,
                            onTrimRangeChanged = vm::updateTrimRange,
                            onCaptionChanged = vm::onCaptionDraftChanged,
                            onTrimMp4 = vm::trimAndExportMp4,
                            onExportSrt = vm::generateSrtExport,
                            onAskCutLab = vm::askCutLabToPlanLoadedVideo,
                            onNotify = { msg ->
                                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        )

                        CrewTab.MEMORY -> MemorySettingsScreen(
                            profile = profile,
                            tasks = tasks,
                            userEmail = userEmail,
                            videoProcessor = vm.videoProcessor,
                            onLanguageChanged = vm::updateLanguage,
                            onVoiceEnabledChanged = vm::updateVoiceEnabled,
                            onRememberHistoryChanged = vm::updateRememberHistory,
                            onTtsRateChanged = vm::updateTtsRate,
                            onExportMemory = vm::exportMemoryJson,
                            onClearMessages = vm::clearConversationHistory,
                            onClearTasks = vm::clearTaskHistory,
                            onSignOut = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            }
                        )
                    }
                }
            }
        }
    }
}

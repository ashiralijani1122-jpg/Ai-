package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AtlasResearchAgent
import com.example.ai.CutLabEditorAgent
import com.example.ai.MuseCreatorAgent
import com.example.ai.NovaCoordinatorAgent
import com.example.ai.WebResearchClient
import com.example.data.AgentActivityState
import com.example.data.AgentId
import com.example.data.AgentMessage
import com.example.data.AgentRuntimeStatus
import com.example.data.AgentTask
import com.example.data.CrewRepository
import com.example.data.LiveTitleScore
import com.example.data.PreferredLanguage
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VideoMetadata
import com.example.data.WorkspaceRoom
import com.example.data.YouTubeAudit
import com.example.data.YouTubeChannelInfo
import com.example.media.VideoProcessor
import com.example.media.VoiceEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "CrewCallVM"

enum class CrewTab(val label: String) {
    CALL("Call"),
    COLLAB("Collab"),
    STUDIO("Studio"),
    MEMORY("Memory")
}

class CrewCallViewModel(
    private val app: Application,
    private val repository: CrewRepository,
    val currentUserId: String,
    private val initialDisplayName: String
) : ViewModel() {

    private val novaAgent = NovaCoordinatorAgent()
    private val atlasAgent = AtlasResearchAgent()
    private val museAgent = MuseCreatorAgent()
    private val cutLabAgent = CutLabEditorAgent()
    private val webClient = WebResearchClient()
    val videoProcessor = VideoProcessor(app)

    private val _selectedAgent = MutableStateFlow(AgentId.COORDINATOR)
    val selectedAgent: StateFlow<AgentId> = _selectedAgent.asStateFlow()

    private val _activeTab = MutableStateFlow(CrewTab.CALL)
    val activeTab: StateFlow<CrewTab> = _activeTab.asStateFlow()

    private val _agentStatuses = MutableStateFlow(
        AgentId.entries.associateWith { AgentRuntimeStatus() }
    )
    val agentStatuses: StateFlow<Map<AgentId, AgentRuntimeStatus>> = _agentStatuses.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _callSeconds = MutableStateFlow(0L)
    val callSeconds: StateFlow<Long> = _callSeconds.asStateFlow()

    private val _callActive = MutableStateFlow(true)
    val callActive: StateFlow<Boolean> = _callActive.asStateFlow()

    // Live YouTube Studio Title Viral % Analyzer state
    private val _studioTitle = MutableStateFlow("")
    val studioTitle: StateFlow<String> = _studioTitle.asStateFlow()

    private val _studioVideoNotes = MutableStateFlow("")
    val studioVideoNotes: StateFlow<String> = _studioVideoNotes.asStateFlow()

    private val _liveTitleScore = MutableStateFlow(LiveTitleScore())
    val liveTitleScore: StateFlow<LiveTitleScore> = _liveTitleScore.asStateFlow()

    private val _lastCompletedViralScore = MutableStateFlow<Int?>(null)

    private val _thumbnailUri = MutableStateFlow<Uri?>(null)
    val thumbnailUri: StateFlow<Uri?> = _thumbnailUri.asStateFlow()

    private val _channelInfo = MutableStateFlow<YouTubeChannelInfo?>(null)
    val channelInfo: StateFlow<YouTubeChannelInfo?> = _channelInfo.asStateFlow()

    private val _channelLoading = MutableStateFlow(false)
    val channelLoading: StateFlow<Boolean> = _channelLoading.asStateFlow()

    // Real Video Editing state
    private val _loadedVideo = MutableStateFlow<VideoMetadata?>(null)
    val loadedVideo: StateFlow<VideoMetadata?> = _loadedVideo.asStateFlow()

    private val _videoThumb = MutableStateFlow<Bitmap?>(null)
    val videoThumb: StateFlow<Bitmap?> = _videoThumb.asStateFlow()

    private val _trimStartMs = MutableStateFlow(0L)
    val trimStartMs: StateFlow<Long> = _trimStartMs.asStateFlow()

    private val _trimEndMs = MutableStateFlow(10_000L)
    val trimEndMs: StateFlow<Long> = _trimEndMs.asStateFlow()

    private val _trimProgress = MutableStateFlow<Float?>(null)
    val trimProgress: StateFlow<Float?> = _trimProgress.asStateFlow()

    private val _exportedVideoFile = MutableStateFlow<File?>(null)
    val exportedVideoFile: StateFlow<File?> = _exportedVideoFile.asStateFlow()

    private val _exportedSrtFile = MutableStateFlow<File?>(null)
    val exportedSrtFile: StateFlow<File?> = _exportedSrtFile.asStateFlow()

    private val _captionDraft = MutableStateFlow("")
    val captionDraft: StateFlow<String> = _captionDraft.asStateFlow()

    private var activeJobs = mutableMapOf<AgentId, Job>()
    private var titleAnalyzeJob: Job? = null
    private var timerJob: Job? = null

    val voiceEngine = VoiceEngine(
        context = app,
        onTranscriptReady = { spoken -> sendPromptToAgent(_selectedAgent.value, spoken, fromVoice = true) },
        onSpeakingStateChanged = { speaking ->
            val current = _selectedAgent.value
            updateAgentStatus(current) { st ->
                if (speaking) st.copy(state = AgentActivityState.SPEAKING, currentTask = "Speaking reply...")
                else if (st.state == AgentActivityState.SPEAKING) st.copy(state = AgentActivityState.IDLE, currentTask = "Listening ready")
                else st
            }
        },
        onListeningStateChanged = { listening ->
            val current = _selectedAgent.value
            updateAgentStatus(current) { st ->
                if (listening) st.copy(state = AgentActivityState.LISTENING, currentTask = "Listening to your voice...")
                else if (st.state == AgentActivityState.LISTENING) st.copy(state = AgentActivityState.IDLE, currentTask = "Ready on voice standby")
                else st
            }
        },
        onVoiceError = { err -> _toastMessage.value = err }
    )

    // Firestore real-time flows with two-tier CancellationException unwrapping
    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val messagesState: StateFlow<UiState<List<AgentMessage>>> = repository.observeMessages(currentUserId)
        .map<List<AgentMessage>, UiState<List<AgentMessage>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val tasksState: StateFlow<UiState<List<AgentTask>>> = repository.observeTasks(currentUserId)
        .map<List<AgentTask>, UiState<List<AgentTask>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditsState: StateFlow<UiState<List<YouTubeAudit>>> = repository.observeYouTubeAudits(currentUserId)
        .map<List<YouTubeAudit>, UiState<List<YouTubeAudit>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val workspacesState: StateFlow<UiState<List<WorkspaceRoom>>> = repository.observeMyWorkspaces(currentUserId)
        .map<List<WorkspaceRoom>, UiState<List<WorkspaceRoom>>> { UiState.Success(it) }
        .catch { error -> emitStreamError(error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName)
        }
        startCallTimer()
    }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<UiState<T>>.emitStreamError(error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Firestore stream error", root)
        emit(UiState.Error(root.message ?: "Unable to sync with cloud."))
    }

    private fun startCallTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                if (_callActive.value) {
                    _callSeconds.value += 1L
                }
            }
        }
    }

    fun selectTab(tab: CrewTab) {
        _activeTab.value = tab
    }

    fun selectAgent(agentId: AgentId) {
        if (_selectedAgent.value != agentId) {
            voiceEngine.stopSpeaking()
            _selectedAgent.value = agentId
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun toggleCallActive() {
        val next = !_callActive.value
        _callActive.value = next
        if (!next) {
            voiceEngine.stopListening()
            voiceEngine.stopSpeaking()
            _toastMessage.value = "Call paused. Tap resume anytime."
        } else {
            _toastMessage.value = "CrewCall resumed."
        }
    }

    fun startVoiceInput() {
        _callActive.value = true
        val lang = currentLanguage()
        val locale = when (lang) {
            PreferredLanguage.URDU -> "ur-PK"
            PreferredLanguage.HINDI -> "hi-IN"
            PreferredLanguage.ENGLISH -> "en-US"
            else -> "en-IN"
        }
        voiceEngine.startListening(locale)
    }

    fun stopVoiceInput() {
        voiceEngine.stopListening()
    }

    fun interruptSpeaking() {
        voiceEngine.stopSpeaking()
        _toastMessage.value = "Interrupted."
    }

    fun cancelAgentTask(agentId: AgentId) {
        activeJobs[agentId]?.cancel()
        activeJobs.remove(agentId)
        updateAgentStatus(agentId) {
            it.copy(state = AgentActivityState.IDLE, currentTask = "Task cancelled", streamingText = "")
        }
        _toastMessage.value = "${agentId.displayName} task cancelled."
    }

    private fun currentProfile(): UserProfile? =
        (profileState.value as? UiState.Success)?.data

    private fun currentLanguage(): PreferredLanguage =
        PreferredLanguage.fromRaw(currentProfile()?.preferredLanguage ?: PreferredLanguage.AUTO.name)

    private fun allMessages(): List<AgentMessage> =
        (messagesState.value as? UiState.Success)?.data.orEmpty()

    private fun buildTeamBlackboard(): String {
        val statusLines = AgentId.entries.joinToString("\n") { id ->
            val st = _agentStatuses.value[id] ?: AgentRuntimeStatus()
            val preview = st.lastOutputPreview.take(180).replace('\n', ' ')
            "- ${id.displayName} (${id.shortRole}): ${st.state.label} | Task: ${st.currentTask}" +
                if (preview.isNotBlank()) " | Latest: $preview" else ""
        }
        val ytLine = currentProfile()?.youtubeHandle?.takeIf { it.isNotBlank() }?.let {
            "\nConnected YouTube Channel: $it (${currentProfile()?.youtubeChannelTitle.orEmpty()})"
        }.orEmpty()
        val studioLine = _studioTitle.value.takeIf { it.isNotBlank() }?.let {
            "\nCurrent Studio Video Title: \"$it\" (Viral Score: ${_liveTitleScore.value.viralPercent}%)"
        }.orEmpty()
        val videoLine = _loadedVideo.value?.let {
            "\nLoaded Video: ${it.displayName} (${VideoProcessor.formatDuration(it.durationMs)}, ${it.width}x${it.height})"
        }.orEmpty()
        return statusLines + ytLine + studioLine + videoLine
    }

    fun sendPromptToAgent(
        agentId: AgentId,
        rawPrompt: String,
        fromVoice: Boolean = false,
        allowAutoDelegation: Boolean = true
    ) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        _callActive.value = true
        _selectedAgent.value = agentId
        voiceEngine.stopSpeaking()

        activeJobs[agentId]?.cancel()
        val job = viewModelScope.launch {
            var taskId: String? = null
            try {
                if (currentProfile()?.rememberHistory != false) {
                    repository.addMessage(currentUserId, agentId, "USER", prompt)
                }
                taskId = repository.createTask(
                    userId = currentUserId,
                    agentId = agentId,
                    title = prompt.take(80),
                    summary = if (fromVoice) "Voice request received" else "Text request received",
                    status = "RUNNING"
                ).getOrNull()

                updateAgentStatus(agentId) {
                    it.copy(
                        state = AgentActivityState.THINKING,
                        currentTask = prompt.take(46),
                        streamingText = "",
                        errorMessage = null
                    )
                }

                val agentHistory = allMessages().filter { it.agentId == agentId.name }
                val lang = currentLanguage()
                val blackboard = buildTeamBlackboard()

                val reply = when (agentId) {
                    AgentId.COORDINATOR -> novaAgent.respondStream(
                        userPrompt = prompt,
                        agentHistory = agentHistory,
                        language = lang,
                        teamBlackboard = blackboard,
                        onPartialText = { partial ->
                            updateAgentStatus(agentId) { it.copy(state = AgentActivityState.WORKING, streamingText = partial) }
                        }
                    )
                    AgentId.RESEARCH -> atlasAgent.researchWithWeb(
                        userPrompt = prompt,
                        agentHistory = agentHistory,
                        language = lang,
                        teamBlackboard = blackboard,
                        onStatus = { statusText ->
                            updateAgentStatus(agentId) { it.copy(state = AgentActivityState.WORKING, currentTask = statusText) }
                        },
                        onPartialText = { partial ->
                            updateAgentStatus(agentId) { it.copy(state = AgentActivityState.WORKING, streamingText = partial) }
                        }
                    )
                    AgentId.CREATOR -> museAgent.respondStream(
                        userPrompt = prompt,
                        agentHistory = agentHistory,
                        language = lang,
                        teamBlackboard = blackboard,
                        onPartialText = { partial ->
                            updateAgentStatus(agentId) { it.copy(state = AgentActivityState.WORKING, streamingText = partial) }
                        }
                    )
                    AgentId.VIDEO_EDITOR -> cutLabAgent.respondWithVideoContext(
                        userPrompt = prompt,
                        agentHistory = agentHistory,
                        language = lang,
                        teamBlackboard = blackboard,
                        videoMetadata = _loadedVideo.value,
                        onPartialText = { partial ->
                            updateAgentStatus(agentId) { it.copy(state = AgentActivityState.WORKING, streamingText = partial) }
                        }
                    )
                }

                if (currentProfile()?.rememberHistory != false) {
                    repository.addMessage(
                        userId = currentUserId,
                        agentId = agentId,
                        role = "AGENT",
                        text = reply.text,
                        sources = reply.sources,
                        actionTag = reply.actionTag
                    )
                }
                if (taskId != null) {
                    repository.updateTask(currentUserId, taskId, "COMPLETED", reply.text.take(400))
                }

                updateAgentStatus(agentId) {
                    it.copy(
                        state = AgentActivityState.IDLE,
                        currentTask = "Completed • Ready",
                        lastOutputPreview = reply.text.take(220),
                        streamingText = "",
                        errorMessage = null
                    )
                }

                if (currentProfile()?.voiceEnabled != false) {
                    voiceEngine.speak(
                        rawText = reply.text,
                        speechRate = (currentProfile()?.ttsRate ?: 1.0).toFloat(),
                        preferredLocaleTag = agentId.speechLocaleTag
                    )
                }

                // Auto-push Creator scripts or Research summaries into active collaborative workspace
                syncAgentContributionToActiveWorkspace(agentId, reply.text)

                // If Nova is Coordinator, check if a specialist should run a real follow-up task
                if (agentId == AgentId.COORDINATOR && allowAutoDelegation) {
                    val delegation = novaAgent.detectDelegation(prompt)
                    if (delegation != null && delegation.first != AgentId.COORDINATOR) {
                        val (target, brief) = delegation
                        repository.addMessage(
                            userId = currentUserId,
                            agentId = AgentId.COORDINATOR,
                            role = "SYSTEM",
                            text = "Coordinating with ${target.displayName} (${target.shortRole}): $brief",
                            actionTag = "DELEGATED_${target.name}"
                        )
                        _toastMessage.value = "Nova delegated task to ${target.displayName}"
                        sendPromptToAgent(target, brief, fromVoice = false, allowAutoDelegation = false)
                    }
                }
            } catch (e: CancellationException) {
                if (taskId != null) {
                    viewModelScope.launch {
                        repository.updateTask(currentUserId, taskId, "CANCELLED", "Cancelled by user")
                    }
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent ${agentId.displayName} failed", e)
                val friendly = e.localizedMessage ?: "Agent request failed. Check connection and try again."
                if (taskId != null) {
                    repository.updateTask(currentUserId, taskId, "FAILED", friendly.take(300))
                }
                updateAgentStatus(agentId) {
                    it.copy(
                        state = AgentActivityState.ERROR,
                        currentTask = "Error — tap to retry",
                        streamingText = "",
                        errorMessage = friendly
                    )
                }
                _toastMessage.value = "${agentId.displayName}: $friendly"
            }
        }
        activeJobs[agentId] = job
    }

    private suspend fun syncAgentContributionToActiveWorkspace(agentId: AgentId, text: String) {
        val activeId = currentProfile()?.activeWorkspaceId.orEmpty()
        if (activeId.isBlank()) return
        val editorName = currentProfile()?.displayName ?: initialDisplayName
        when (agentId) {
            AgentId.RESEARCH -> repository.updateWorkspaceContent(
                workspaceId = activeId,
                editorName = editorName,
                agentName = agentId.displayName,
                researchNotes = text.take(11000)
            )
            AgentId.CREATOR -> repository.updateWorkspaceContent(
                workspaceId = activeId,
                editorName = editorName,
                agentName = agentId.displayName,
                activeScript = text.take(15000)
            )
            AgentId.VIDEO_EDITOR -> repository.updateWorkspaceContent(
                workspaceId = activeId,
                editorName = editorName,
                agentName = agentId.displayName,
                editPlan = text.take(7500)
            )
            AgentId.COORDINATOR -> Unit
        }
    }

    // ---- LIVE YOUTUBE STUDIO VIRAL % ANALYZER ----

    fun onStudioTitleChanged(newTitle: String) {
        _studioTitle.value = newTitle
        if (newTitle.trim().isEmpty()) {
            titleAnalyzeJob?.cancel()
            _liveTitleScore.value = LiveTitleScore()
            return
        }
        // 1. Instant real-time meter response as user edits title
        val preview = museAgent.quickLocalPreview(newTitle, _lastCompletedViralScore.value)
        _liveTitleScore.value = preview

        // 2. Debounced real Gemini AI deep analysis
        titleAnalyzeJob?.cancel()
        titleAnalyzeJob = viewModelScope.launch {
            delay(850L)
            runDeepTitleAnalysis(newTitle.trim(), saveToHistory = false)
        }
    }

    fun onStudioVideoNotesChanged(notes: String) {
        _studioVideoNotes.value = notes
    }

    fun onThumbnailSelected(uri: Uri?) {
        _thumbnailUri.value = uri
        if (uri != null && _studioTitle.value.isNotBlank()) {
            analyzeTitleNow(saveToHistory = false)
        }
    }

    fun analyzeTitleNow(saveToHistory: Boolean = true) {
        val title = _studioTitle.value.trim()
        if (title.isBlank()) {
            _toastMessage.value = "Enter a video title first."
            return
        }
        titleAnalyzeJob?.cancel()
        titleAnalyzeJob = viewModelScope.launch {
            runDeepTitleAnalysis(title, saveToHistory = saveToHistory)
        }
    }

    fun applyAlternativeTitle(title: String) {
        _lastCompletedViralScore.value = _liveTitleScore.value.viralPercent
        _studioTitle.value = title
        analyzeTitleNow(saveToHistory = false)
    }

    private suspend fun runDeepTitleAnalysis(title: String, saveToHistory: Boolean) {
        val prev = _lastCompletedViralScore.value
        _liveTitleScore.update { it.copy(title = title, analyzingWithAi = true) }
        try {
            val bitmap = _thumbnailUri.value?.let { decodeScaledBitmap(it) }
            val channelCtx = buildString {
                currentProfile()?.youtubeHandle?.takeIf { it.isNotBlank() }?.let { append("Handle: $it. ") }
                _channelInfo.value?.recentVideos?.takeIf { it.isNotEmpty() }?.let {
                    append("Recent videos: ${it.joinToString(" | ")}")
                }
            }
            val score = museAgent.analyzeTitleViralScore(
                title = title,
                channelContext = channelCtx,
                videoNotes = _studioVideoNotes.value,
                thumbnailBitmap = bitmap,
                language = currentLanguage(),
                previousScore = prev
            )
            _liveTitleScore.value = score
            _lastCompletedViralScore.value = score.viralPercent
            if (saveToHistory) {
                repository.saveYouTubeAudit(currentUserId, score)
                _toastMessage.value = "Saved viral score (${score.viralPercent}%) to Studio history."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Title viral analysis failed", e)
            _liveTitleScore.update { it.copy(analyzingWithAi = false, verdict = "AI check failed: ${e.localizedMessage ?: "retry"}") }
        }
    }

    fun saveCurrentAuditToHistory() {
        val current = _liveTitleScore.value
        if (current.title.isBlank() || !current.aiBacked) {
            analyzeTitleNow(saveToHistory = true)
            return
        }
        viewModelScope.launch {
            repository.saveYouTubeAudit(currentUserId, current)
                .onSuccess { _toastMessage.value = "Saved '${current.title.take(24)}...' (${current.viralPercent}%)" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to save audit." }
        }
    }

    fun deleteAudit(auditId: String) {
        viewModelScope.launch {
            repository.deleteYouTubeAudit(currentUserId, auditId)
        }
    }

    fun connectYouTubeChannel(handleOrUrl: String) {
        _channelLoading.value = true
        viewModelScope.launch {
            val res = webClient.fetchYouTubeChannelInfo(handleOrUrl)
            _channelLoading.value = false
            res.onSuccess { info ->
                _channelInfo.value = info
                repository.updateProfileSettings(
                    userId = currentUserId,
                    youtubeHandle = info.handle,
                    youtubeChannelTitle = info.title,
                    youtubeSubscribers = info.summary.take(60)
                )
                _toastMessage.value = "Connected ${info.title}"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not connect YouTube channel."
            }
        }
    }

    fun askAiForChannelAudit() {
        val handle = currentProfile()?.youtubeHandle?.ifBlank { _channelInfo.value?.handle.orEmpty() }.orEmpty()
        val recent = _channelInfo.value?.recentVideos?.joinToString("; ").orEmpty()
        val prompt = if (handle.isNotBlank()) {
            "Give me a VidIQ-style growth audit for my YouTube channel '$handle'. Recent videos: ${recent.ifBlank { "not fetched" }}. Tell me clearly what is right, what is wrong, and 3 high-CTR next video ideas with hooks."
        } else {
            "Act like a VidIQ YouTube strategist and give me a complete growth checklist for a new creator channel (title formula, thumbnail rules, first 3-second hook, upload timing, retention tips)."
        }
        _activeTab.value = CrewTab.CALL
        sendPromptToAgent(AgentId.CREATOR, prompt)
    }

    // ---- REAL ON-DEVICE VIDEO EDITOR ----

    fun loadVideoFile(uri: Uri) {
        viewModelScope.launch {
            videoProcessor.inspectVideo(uri).onSuccess { meta ->
                _loadedVideo.value = meta
                _trimStartMs.value = 0L
                _trimEndMs.value = meta.durationMs.coerceAtLeast(1000L)
                _exportedVideoFile.value = null
                _exportedSrtFile.value = null
                _videoThumb.value = videoProcessor.extractFrameThumbnail(uri, (meta.durationMs / 4).coerceAtLeast(500L))
                _toastMessage.value = "Loaded ${meta.displayName} (${VideoProcessor.formatDuration(meta.durationMs)})"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to read video metadata."
            }
        }
    }

    fun updateTrimRange(startMs: Long, endMs: Long) {
        _trimStartMs.value = startMs
        _trimEndMs.value = endMs.coerceAtLeast(startMs + 500L)
    }

    fun onCaptionDraftChanged(text: String) {
        _captionDraft.value = text
    }

    fun trimAndExportMp4() {
        val video = _loadedVideo.value ?: run {
            _toastMessage.value = "Pick a video first."
            return
        }
        viewModelScope.launch {
            _trimProgress.value = 0.05f
            val res = videoProcessor.trimVideoToMp4(
                sourceUri = video.uri,
                startMs = _trimStartMs.value,
                endMs = _trimEndMs.value,
                onProgress = { _trimProgress.value = it }
            )
            _trimProgress.value = null
            res.onSuccess { file ->
                _exportedVideoFile.value = file
                _toastMessage.value = "Trimmed MP4 ready (${file.length() / 1024} KB)! Tap Share / YouTube."
            }.onFailure { err ->
                _toastMessage.value = "Trim failed: ${err.localizedMessage ?: "Unsupported codec"}"
            }
        }
    }

    fun generateSrtExport() {
        val video = _loadedVideo.value
        val sourceText = _captionDraft.value.ifBlank { _studioVideoNotes.value }.ifBlank { _studioTitle.value }
        if (sourceText.isBlank()) {
            _toastMessage.value = "Add caption text or script first."
            return
        }
        viewModelScope.launch {
            videoProcessor.exportSrtFile(sourceText, video?.durationMs ?: 15_000L)
                .onSuccess { file ->
                    _exportedSrtFile.value = file
                    _toastMessage.value = "Generated SRT subtitles (${file.name})!"
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "SRT export failed." }
        }
    }

    fun askCutLabToPlanLoadedVideo() {
        val video = _loadedVideo.value
        val title = _studioTitle.value
        val prompt = if (video != null) {
            "Create a detailed editing plan for my loaded video '${video.displayName}' (${video.width}x${video.height}, ${VideoProcessor.formatDuration(video.durationMs)}). Title: '$title'. Suggest best trim range, transitions, music mood, text overlays, and captions."
        } else {
            "Give me a crisp YouTube editing checklist (pacing, hook cut, transitions, B-roll, captions, sound effects)."
        }
        _activeTab.value = CrewTab.CALL
        sendPromptToAgent(AgentId.VIDEO_EDITOR, prompt)
    }

    // ---- REAL-TIME COLLABORATIVE WORKSPACE ----

    fun createWorkspaceRoom(name: String) {
        viewModelScope.launch {
            val editorName = currentProfile()?.displayName ?: initialDisplayName
            repository.createWorkspace(
                userId = currentUserId,
                displayName = editorName,
                roomName = name,
                initialTitle = _studioTitle.value,
                initialScript = _studioVideoNotes.value
            ).onSuccess { room ->
                _toastMessage.value = "Created live room ${room.joinCode}"
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to create room."
            }
        }
    }

    fun joinWorkspaceRoom(code: String) {
        viewModelScope.launch {
            repository.joinWorkspaceByCode(currentUserId, code)
                .onSuccess { joined -> _toastMessage.value = "Joined collaborative room $joined" }
                .onFailure { err -> _toastMessage.value = err.localizedMessage ?: "Could not join room." }
        }
    }

    fun setActiveWorkspace(workspaceId: String) {
        viewModelScope.launch {
            repository.updateProfileSettings(currentUserId, activeWorkspaceId = workspaceId)
        }
    }

    fun pushWorkspaceEdit(
        workspaceId: String,
        videoTitle: String? = null,
        activeScript: String? = null,
        editPlan: String? = null,
        researchNotes: String? = null
    ) {
        val editorName = currentProfile()?.displayName ?: initialDisplayName
        viewModelScope.launch {
            repository.updateWorkspaceContent(
                workspaceId = workspaceId,
                editorName = editorName,
                agentName = "Live Edit",
                videoTitle = videoTitle,
                activeScript = activeScript,
                editPlan = editPlan,
                researchNotes = researchNotes
            ).onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Sync error."
            }
        }
    }

    // ---- SETTINGS & MEMORY ----

    fun updateLanguage(language: PreferredLanguage) {
        viewModelScope.launch {
            repository.updateProfileSettings(currentUserId, preferredLanguage = language)
        }
    }

    fun updateVoiceEnabled(enabled: Boolean) {
        if (!enabled) voiceEngine.stopSpeaking()
        viewModelScope.launch {
            repository.updateProfileSettings(currentUserId, voiceEnabled = enabled)
        }
    }

    fun updateRememberHistory(remember: Boolean) {
        viewModelScope.launch {
            repository.updateProfileSettings(currentUserId, rememberHistory = remember)
        }
    }

    fun updateTtsRate(rate: Double) {
        viewModelScope.launch {
            repository.updateProfileSettings(currentUserId, ttsRate = rate)
        }
    }

    fun exportMemoryJson(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val messages = allMessages()
            val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
            val root = JSONObject().apply {
                put("app", "CrewCall")
                put("exportedAtMs", System.currentTimeMillis())
                put("messages", JSONArray(messages.map {
                    JSONObject().apply {
                        put("agentId", it.agentId)
                        put("role", it.role)
                        put("text", it.text)
                        put("actionTag", it.actionTag)
                    }
                }))
                put("tasks", JSONArray(tasks.map {
                    JSONObject().apply {
                        put("agentId", it.agentId)
                        put("title", it.title)
                        put("status", it.status)
                        put("summary", it.summary)
                    }
                }))
            }
            videoProcessor.exportJsonFile("crewcall_memory_${System.currentTimeMillis()}.json", root.toString(2))
                .onSuccess(onReady)
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Export failed." }
        }
    }

    fun clearConversationHistory() {
        viewModelScope.launch {
            repository.clearAllMessages(currentUserId)
                .onSuccess { _toastMessage.value = "Conversation history cleared." }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun clearTaskHistory() {
        viewModelScope.launch {
            repository.deleteAllTasks(currentUserId)
                .onSuccess { _toastMessage.value = "Task history cleared." }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    private fun decodeScaledBitmap(uri: Uri): Bitmap? {
        return try {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 768 || bounds.outHeight / sample > 768) {
                    sample *= 2
                }
                app.contentResolver.openInputStream(uri)?.use { s2 ->
                    BitmapFactory.decodeStream(s2, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun updateAgentStatus(agentId: AgentId, transform: (AgentRuntimeStatus) -> AgentRuntimeStatus) {
        _agentStatuses.update { map ->
            map + (agentId to transform(map[agentId] ?: AgentRuntimeStatus()))
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        titleAnalyzeJob?.cancel()
        activeJobs.values.forEach { it.cancel() }
        voiceEngine.release()
    }
}

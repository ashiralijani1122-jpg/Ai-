package com.example.data

import android.net.Uri
import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AtlasGlow
import com.example.ui.theme.AtlasPrimary
import com.example.ui.theme.AtlasSecondary
import com.example.ui.theme.CutLabGlow
import com.example.ui.theme.CutLabPrimary
import com.example.ui.theme.CutLabSecondary
import com.example.ui.theme.MuseGlow
import com.example.ui.theme.MusePrimary
import com.example.ui.theme.MuseSecondary
import com.example.ui.theme.NovaGlow
import com.example.ui.theme.NovaPrimary
import com.example.ui.theme.NovaSecondary
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgentId(
    val displayName: String,
    val coreName: String,
    val roleTitle: String,
    val shortRole: String,
    val coreStyleLabel: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val glowColor: Color,
    val speechLocaleTag: String
) {
    COORDINATOR(
        displayName = "Nova",
        coreName = "Solar Neural Core",
        roleTitle = "Main AI Assistant & Team Coordinator",
        shortRole = "Coordinator",
        coreStyleLabel = "Plasma Sphere",
        primaryColor = NovaPrimary,
        secondaryColor = NovaSecondary,
        glowColor = NovaGlow,
        speechLocaleTag = "en-US"
    ),
    RESEARCH(
        displayName = "Atlas",
        coreName = "Quantum Astrolabe Core",
        roleTitle = "Live Web Research & Verification Specialist",
        shortRole = "Research",
        coreStyleLabel = "Hologram Globe",
        primaryColor = AtlasPrimary,
        secondaryColor = AtlasSecondary,
        glowColor = AtlasGlow,
        speechLocaleTag = "en-GB"
    ),
    CREATOR(
        displayName = "Muse",
        coreName = "Prismatic Aurora Core",
        roleTitle = "Scripts, Ideas, Titles & YouTube Growth",
        shortRole = "Creator",
        coreStyleLabel = "Fluid Nebula",
        primaryColor = MusePrimary,
        secondaryColor = MuseSecondary,
        glowColor = MuseGlow,
        speechLocaleTag = "en-US"
    ),
    VIDEO_EDITOR(
        displayName = "CutLab",
        coreName = "Kinetic Aperture Core",
        roleTitle = "Video Analyzer, Trimmer, Captions & Export",
        shortRole = "Video Editor",
        coreStyleLabel = "Cyber Shutter",
        primaryColor = CutLabPrimary,
        secondaryColor = CutLabSecondary,
        glowColor = CutLabGlow,
        speechLocaleTag = "en-US"
    );

    companion object {
        fun fromRaw(raw: String): AgentId =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COORDINATOR
    }
}

enum class AgentActivityState(val label: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("ANALYZING"),
    SPEAKING("SPEAKING"),
    WORKING("WORKING"),
    ERROR("ISSUE")
}

enum class PreferredLanguage(val label: String, val instructionHint: String) {
    AUTO("Auto (Match User)", "Automatically reply in the exact language the user writes or speaks (Roman Urdu, Urdu, Hindi, or English)."),
    ROMAN_URDU("Roman Urdu", "Reply naturally in Roman Urdu mixed with clean tech terms."),
    ENGLISH("English", "Reply clearly in English."),
    URDU("اردو (Urdu)", "Reply in Urdu script."),
    HINDI("हिन्दी (Hindi)", "Reply in Hindi.")
    ;

    companion object {
        fun fromRaw(raw: String): PreferredLanguage =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Creator",
    val preferredLanguage: String = PreferredLanguage.AUTO.name,
    val ttsRate: Double = 1.0,
    val voiceEnabled: Boolean = true,
    val rememberHistory: Boolean = true,
    val youtubeHandle: String = "",
    val youtubeChannelTitle: String = "",
    val youtubeSubscribers: String = "",
    val activeWorkspaceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = AgentId.COORDINATOR.name,
    val role: String = "USER",
    val text: String = "",
    val sources: List<String> = emptyList(),
    val actionTag: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun parsedAgentId(): AgentId = AgentId.fromRaw(agentId)

    fun parsedSources(): List<Pair<String, String>> = sources.mapNotNull { entry ->
        val parts = entry.split("|", limit = 2)
        if (parts.size == 2 && parts[1].startsWith("http")) {
            parts[0].trim() to parts[1].trim()
        } else null
    }
}

@Keep
@IgnoreExtraProperties
data class AgentTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = AgentId.COORDINATOR.name,
    val title: String = "",
    val summary: String = "",
    val status: String = "QUEUED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedAgentId(): AgentId = AgentId.fromRaw(agentId)
}

@Keep
@IgnoreExtraProperties
data class YouTubeAudit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoTitle: String = "",
    val seoScore: Long = 0L,
    val ctrScore: Long = 0L,
    val verdict: String = "",
    val whatsRight: List<String> = emptyList(),
    val whatsWrong: List<String> = emptyList(),
    val suggestedTitle: String = "",
    val suggestedTags: List<String> = emptyList(),
    val hookTip: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkspaceRoom(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "Video Project",
    val joinCode: String = "",
    val memberUids: List<String> = emptyList(),
    val activeScript: String = "",
    val videoTitle: String = "",
    val editPlan: String = "",
    val researchNotes: String = "",
    val lastEditedBy: String = "",
    val lastEditedAgent: String = "Nova",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class LiveTitleScore(
    val title: String = "",
    val viralPercent: Int = 0,
    val seoPercent: Int = 0,
    val ctrPercent: Int = 0,
    val retentionPercent: Int = 0,
    val deltaFromPrevious: Int? = null,
    val verdict: String = "Add title, description or thumbnail for full VidIQ-style audit",
    val whatsRight: List<String> = emptyList(),
    val whatsWrong: List<String> = emptyList(),
    val alternativeTitles: List<String> = emptyList(),
    val suggestedTags: List<String> = emptyList(),
    val hookTip: String = "",
    val thumbnailTip: String = "",
    val descriptionTip: String = "",
    val chaptersTip: String = "",
    val postUploadGuide: List<String> = emptyList(),
    val channelGrowthTip: String = "",
    val analyzingWithAi: Boolean = false,
    val aiBacked: Boolean = false
)

data class VideoMetadata(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val bitrateBps: Long,
    val mimeType: String,
    val sizeBytes: Long,
    val aspectLabel: String
)

data class YouTubeChannelInfo(
    val handle: String,
    val title: String,
    val summary: String,
    val recentVideos: List<String>,
    val channelUrl: String
)

data class ResearchSource(
    val title: String,
    val snippet: String,
    val url: String
)

data class AgentRuntimeStatus(
    val state: AgentActivityState = AgentActivityState.IDLE,
    val currentTask: String = "Ready on voice standby",
    val lastOutputPreview: String = "",
    val streamingText: String = "",
    val errorMessage: String? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

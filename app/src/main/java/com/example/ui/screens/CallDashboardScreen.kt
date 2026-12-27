package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AgentActivityState
import com.example.data.AgentId
import com.example.data.AgentMessage
import com.example.data.AgentRuntimeStatus
import com.example.ui.components.VoiceReactiveAgentCore
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CallDashboardScreen(
    selectedAgent: AgentId,
    agentStatuses: Map<AgentId, AgentRuntimeStatus>,
    messages: List<AgentMessage>,
    voiceEnergy: Float,
    partialTranscript: String,
    isListening: Boolean,
    isSpeaking: Boolean,
    callSeconds: Long,
    callActive: Boolean,
    onSelectAgent: (AgentId) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onInterrupt: () -> Unit,
    onToggleCall: () -> Unit,
    onSendText: (String) -> Unit,
    onCancelAgent: (AgentId) -> Unit,
    onShowPrivacyNote: () -> Unit
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    var filterSelectedAgentOnly by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoice()
    }

    val handleMicTap = {
        if (isListening) {
            onStopVoice()
        } else {
            val hasPerm = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                onStartVoice()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val visibleMessages = remember(messages, selectedAgent, filterSelectedAgentOnly) {
        if (filterSelectedAgentOnly) messages.filter { it.agentId == selectedAgent.name }
        else messages
    }

    val activeStatus = agentStatuses[selectedAgent] ?: AgentRuntimeStatus()
    val liveStageEnergy = if (isListening || isSpeaking) voiceEnergy.coerceAtLeast(0.32f) else voiceEnergy

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        val isWide = maxWidth >= 760.dp

        if (isWide) {
            // Expanded tablet/landscape dual-pane video call dashboard
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MainStageCoreWindow(
                        agent = selectedAgent,
                        status = activeStatus,
                        voiceEnergy = liveStageEnergy,
                        partialTranscript = partialTranscript,
                        callSeconds = callSeconds,
                        callActive = callActive,
                        isSpeaking = isSpeaking,
                        onCancel = { onCancelAgent(selectedAgent) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    AgentFourCardGrid(
                        selectedAgent = selectedAgent,
                        statuses = agentStatuses,
                        voiceEnergy = liveStageEnergy,
                        onSelectAgent = onSelectAgent
                    )
                    CallControlDeck(
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        callActive = callActive,
                        activeAgent = selectedAgent,
                        onMicTap = handleMicTap,
                        onPrivacyTap = onShowPrivacyNote,
                        onInterruptTap = onInterrupt,
                        onToggleCall = onToggleCall
                    )
                }

                TranscriptPanel(
                    selectedAgent = selectedAgent,
                    messages = visibleMessages,
                    streamingText = activeStatus.streamingText,
                    filterOnlySelected = filterSelectedAgentOnly,
                    onToggleFilter = { filterSelectedAgentOnly = !filterSelectedAgentOnly },
                    inputText = inputText,
                    onInputChanged = { inputText = it },
                    onSend = {
                        if (inputText.isNotBlank()) {
                            onSendText(inputText)
                            inputText = ""
                        }
                    },
                    onOpenUrl = { url ->
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                )
            }
        } else {
            // Compact vertical phone layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MainStageCoreWindow(
                    agent = selectedAgent,
                    status = activeStatus,
                    voiceEnergy = liveStageEnergy,
                    partialTranscript = partialTranscript,
                    callSeconds = callSeconds,
                    callActive = callActive,
                    isSpeaking = isSpeaking,
                    onCancel = { onCancelAgent(selectedAgent) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(214.dp)
                )

                AgentFourCardGrid(
                    selectedAgent = selectedAgent,
                    statuses = agentStatuses,
                    voiceEnergy = liveStageEnergy,
                    onSelectAgent = onSelectAgent
                )

                TranscriptPanel(
                    selectedAgent = selectedAgent,
                    messages = visibleMessages,
                    streamingText = activeStatus.streamingText,
                    filterOnlySelected = filterSelectedAgentOnly,
                    onToggleFilter = { filterSelectedAgentOnly = !filterSelectedAgentOnly },
                    inputText = inputText,
                    onInputChanged = { inputText = it },
                    onSend = {
                        if (inputText.isNotBlank()) {
                            onSendText(inputText)
                            inputText = ""
                        }
                    },
                    onOpenUrl = { url ->
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                CallControlDeck(
                    isListening = isListening,
                    isSpeaking = isSpeaking,
                    callActive = callActive,
                    activeAgent = selectedAgent,
                    onMicTap = handleMicTap,
                    onPrivacyTap = onShowPrivacyNote,
                    onInterruptTap = onInterrupt,
                    onToggleCall = onToggleCall
                )
            }
        }
    }
}

@Composable
private fun MainStageCoreWindow(
    agent: AgentId,
    status: AgentRuntimeStatus,
    voiceEnergy: Float,
    partialTranscript: String,
    callSeconds: Long,
    callActive: Boolean,
    isSpeaking: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(agent.primaryColor.copy(alpha = 0.78f), agent.secondaryColor.copy(alpha = 0.45f), ObsidianBorder)
            )
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(agent.primaryColor.copy(alpha = 0.14f), ObsidianVoid),
                        radius = 520f
                    )
                )
        ) {
            // Fantastical Living Voice-Reactive Core
            VoiceReactiveAgentCore(
                agentId = agent,
                activityState = if (callActive) status.state else AgentActivityState.IDLE,
                voiceEnergy = voiceEnergy,
                detailed = true,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 18.dp)
            )

            // Top HUD bar: Call timer + Face Hidden privacy chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.76f),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (callActive) LiveEmerald else TextMuted)
                        )
                        Text(
                            text = formatCallTime(callSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.76f),
                    border = BorderStroke(1.dp, LiveEmerald.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VideocamOff,
                            contentDescription = stringResource(R.string.cd_privacy_shield),
                            tint = LiveEmerald,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Face Hidden",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiveEmerald
                        )
                    }
                }
            }

            // Bottom HUD bar: Agent Core Name, live status & live captions
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.90f)))
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${agent.displayName} • ${agent.coreName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = status.currentTask,
                            style = MaterialTheme.typography.bodySmall,
                            color = agent.primaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (status.state == AgentActivityState.THINKING || status.state == AgentActivityState.WORKING) {
                            IconButton(
                                onClick = onCancel,
                                modifier = Modifier.testTag("cancel_agent_task_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Cancel running task",
                                    tint = DangerCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = agent.primaryColor.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, agent.primaryColor.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = if (isSpeaking) "SPEAKING" else status.state.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = agent.primaryColor,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = partialTranscript.isNotBlank()) {
                    Text(
                        text = "\"$partialTranscript\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentFourCardGrid(
    selectedAgent: AgentId,
    statuses: Map<AgentId, AgentRuntimeStatus>,
    voiceEnergy: Float,
    onSelectAgent: (AgentId) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AgentId.entries.forEach { agent ->
            val st = statuses[agent] ?: AgentRuntimeStatus()
            val isSelected = agent == selectedAgent
            val cardEnergy = if (isSelected) voiceEnergy else 0.12f

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(92.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectAgent(agent) }
                    .testTag("agent_card_${agent.name.lowercase()}"),
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) ObsidianCardElevated else ObsidianCard,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) agent.primaryColor else ObsidianBorder
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(modifier = Modifier.size(44.dp)) {
                        VoiceReactiveAgentCore(
                            agentId = agent,
                            activityState = st.state,
                            voiceEnergy = cardEnergy,
                            detailed = false
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = agent.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isSelected) agent.primaryColor else TextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = agent.shortRole,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptPanel(
    selectedAgent: AgentId,
    messages: List<AgentMessage>,
    streamingText: String,
    filterOnlySelected: Boolean,
    onToggleFilter: () -> Unit,
    inputText: String,
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingText.length) {
        val total = messages.size + if (streamingText.isNotBlank()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header + quick prompt chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE TRANSCRIPT",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                AssistChip(
                    onClick = onToggleFilter,
                    label = {
                        Text(
                            text = if (filterOnlySelected) "${selectedAgent.displayName} only" else "All 4 Agents",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (filterOnlySelected) selectedAgent.primaryColor.copy(alpha = 0.2f) else ObsidianCardElevated,
                        labelColor = if (filterOnlySelected) selectedAgent.primaryColor else TextSecondary
                    ),
                    border = BorderStroke(1.dp, if (filterOnlySelected) selectedAgent.primaryColor else ObsidianBorder),
                    modifier = Modifier.testTag("transcript_filter_chip")
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                if (messages.isEmpty() && streamingText.isBlank()) {
                    item {
                        EmptyTranscriptCard(
                            agent = selectedAgent,
                            onQuickPrompt = { prompt ->
                                onInputChanged(prompt)
                            }
                        )
                    }
                } else {
                    items(messages, key = { it.id.ifBlank { "${it.agentId}_${it.text.hashCode()}" } }) { msg ->
                        TranscriptBubble(msg = msg, onOpenUrl = onOpenUrl)
                    }
                }

                if (streamingText.isNotBlank()) {
                    item {
                        TranscriptBubble(
                            msg = AgentMessage(
                                id = "streaming",
                                agentId = selectedAgent.name,
                                role = "AGENT",
                                text = streamingText,
                                actionTag = "LIVE"
                            ),
                            onOpenUrl = onOpenUrl
                        )
                    }
                }
            }

            // Text input bar (Roman Urdu / Urdu / Hindi / English)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    placeholder = {
                        Text(
                            text = "Ask ${selectedAgent.displayName} (Roman Urdu / English)...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = selectedAgent.primaryColor,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = ObsidianCard,
                        unfocusedContainerColor = ObsidianCard
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                FilledIconButton(
                    onClick = onSend,
                    enabled = inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = selectedAgent.primaryColor,
                        contentColor = ObsidianVoid
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_message_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.cd_send_message)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTranscriptCard(
    agent: AgentId,
    onQuickPrompt: (String) -> Unit
) {
    val suggestions = when (agent) {
        AgentId.COORDINATOR -> listOf(
            "AI tools par YouTube video banana hai, team se kaam start karo",
            "Explain how viral hooks keep viewers watching"
        )
        AgentId.RESEARCH -> listOf(
            "Research top trending AI video editing tools 2026",
            "YouTube Shorts algorithm key facts with sources"
        )
        AgentId.CREATOR -> listOf(
            "Tech channel ke liye 5 viral YouTube titles aur hooks likho",
            "Write a 60-second Roman Urdu Reel script about AI"
        )
        AgentId.VIDEO_EDITOR -> listOf(
            "Create a fast-paced 30s YouTube Short edit plan",
            "Give me FFmpeg command to trim & add subtitles"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.GraphicEq,
            contentDescription = null,
            tint = agent.primaryColor,
            modifier = Modifier.size(30.dp)
        )
        Text(
            text = "${agent.displayName} is live on voice standby",
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )
        Text(
            text = "Tap the mic or try a prompt below:",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(suggestions) { tip ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianCardElevated,
                    border = BorderStroke(1.dp, agent.primaryColor.copy(alpha = 0.4f)),
                    modifier = Modifier.clickable { onQuickPrompt(tip) }
                ) {
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 2,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .width(210.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TranscriptBubble(
    msg: AgentMessage,
    onOpenUrl: (String) -> Unit
) {
    val isUser = msg.role == "USER"
    val isSystem = msg.role == "SYSTEM"
    val agent = msg.parsedAgentId()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = when {
                isUser -> ObsidianCardElevated
                isSystem -> agent.primaryColor.copy(alpha = 0.12f)
                else -> ObsidianSurface
            },
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> ObsidianBorder
                    else -> agent.primaryColor.copy(alpha = 0.45f)
                }
            ),
            modifier = Modifier.fillMaxWidth(if (isSystem) 0.98f else 0.92f)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUser) "You (Voice/Text)" else "${agent.displayName} • ${agent.shortRole}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) TextSecondary else agent.primaryColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (msg.actionTag.isNotBlank()) {
                        Text(
                            text = msg.actionTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                val sources = msg.parsedSources()
                if (sources.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    sources.forEach { (title, url) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianCardElevated,
                            border = BorderStroke(1.dp, agent.primaryColor.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .clickable { onOpenUrl(url) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = agent.primaryColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open source link",
                                    tint = agent.primaryColor,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlDeck(
    isListening: Boolean,
    isSpeaking: Boolean,
    callActive: Boolean,
    activeAgent: AgentId,
    onMicTap: () -> Unit,
    onPrivacyTap: () -> Unit,
    onInterruptTap: () -> Unit,
    onToggleCall: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Privacy Camera-Off Shield (always hidden)
            FilledIconButton(
                onClick = onPrivacyTap,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = LiveEmerald.copy(alpha = 0.16f),
                    contentColor = LiveEmerald
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("privacy_shield_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.VideocamOff,
                    contentDescription = stringResource(R.string.cd_privacy_shield)
                )
            }

            // Primary Voice Mic button
            FilledIconButton(
                onClick = onMicTap,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isListening) DangerCrimson else activeAgent.primaryColor,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("mic_toggle_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.cd_mic_toggle),
                    modifier = Modifier.size(26.dp)
                )
            }

            // Interrupt Speaking
            FilledIconButton(
                onClick = onInterruptTap,
                enabled = isSpeaking,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = ObsidianCardElevated,
                    contentColor = TextPrimary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("interrupt_speaking_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.StopCircle,
                    contentDescription = stringResource(R.string.cd_stop_speaking)
                )
            }

            // End / Resume Call
            FilledIconButton(
                onClick = onToggleCall,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (callActive) DangerCrimson else LiveEmerald,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("end_call_button")
            ) {
                Icon(
                    imageVector = if (callActive) Icons.Filled.CallEnd else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_end_call)
                )
            }
        }
    }
}

private fun formatCallTime(totalSeconds: Long): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}

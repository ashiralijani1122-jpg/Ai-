package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AgentId
import com.example.data.WorkspaceRoom
import com.example.ui.theme.AtlasPrimary
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.MusePrimary
import com.example.ui.theme.NovaPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun WorkspaceScreen(
    workspaces: List<WorkspaceRoom>,
    activeWorkspaceId: String,
    onCreateRoom: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onSelectRoom: (String) -> Unit,
    onPushLiveEdit: (
        workspaceId: String,
        videoTitle: String?,
        activeScript: String?,
        editPlan: String?,
        researchNotes: String?
    ) -> Unit,
    onAskAgentOnRoom: (AgentId, String) -> Unit
) {
    var newRoomName by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }

    val activeRoom = remember(workspaces, activeWorkspaceId) {
        workspaces.firstOrNull { it.id == activeWorkspaceId } ?: workspaces.firstOrNull()
    }

    var localTitle by remember(activeRoom?.id) { mutableStateOf(activeRoom?.videoTitle.orEmpty()) }
    var localScript by remember(activeRoom?.id) { mutableStateOf(activeRoom?.activeScript.orEmpty()) }
    var localEditPlan by remember(activeRoom?.id) { mutableStateOf(activeRoom?.editPlan.orEmpty()) }
    var localResearch by remember(activeRoom?.id) { mutableStateOf(activeRoom?.researchNotes.orEmpty()) }

    // Sync incoming remote collaborators' live edits cleanly
    LaunchedEffect(activeRoom?.videoTitle, activeRoom?.activeScript, activeRoom?.editPlan, activeRoom?.researchNotes) {
        if (activeRoom != null) {
            if (activeRoom.videoTitle != localTitle) localTitle = activeRoom.videoTitle
            if (activeRoom.activeScript != localScript) localScript = activeRoom.activeScript
            if (activeRoom.editPlan != localEditPlan) localEditPlan = activeRoom.editPlan
            if (activeRoom.researchNotes != localResearch) localResearch = activeRoom.researchNotes
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Live Collaborative Workspace",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Multiple teammates see each other's & all 4 AI agents' edits in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Create or Join Room
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newRoomName,
                            onValueChange = { newRoomName = it },
                            placeholder = { Text("New project room name", color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NovaPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workspace_name_input")
                        )
                        Button(
                            onClick = {
                                onCreateRoom(newRoomName.ifBlank { "Creator Room" })
                                newRoomName = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NovaPrimary, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("create_workspace_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Create")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase() },
                            placeholder = { Text("Join code (e.g. CREW-4821)", color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LiveEmerald,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("workspace_join_code_input")
                        )
                        OutlinedButton(
                            onClick = {
                                onJoinRoom(joinCode)
                                joinCode = ""
                            },
                            border = BorderStroke(1.dp, LiveEmerald),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("join_workspace_button")
                        ) {
                            Icon(Icons.Filled.Login, contentDescription = null, tint = LiveEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Join", color = LiveEmerald)
                        }
                    }
                }
            }
        }

        // Room selector chips
        if (workspaces.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(workspaces, key = { it.id }) { room ->
                        val selected = room.id == activeRoom?.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) NovaPrimary.copy(alpha = 0.2f) else ObsidianCard,
                            border = BorderStroke(1.dp, if (selected) NovaPrimary else ObsidianBorder),
                            modifier = Modifier.clickable { onSelectRoom(room.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Groups,
                                    contentDescription = null,
                                    tint = if (selected) NovaPrimary else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(room.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        text = "${room.joinCode} • ${room.memberUids.size} live",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) NovaPrimary else TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeRoom == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, tint = NovaPrimary, modifier = Modifier.size(36.dp))
                        Text("No Active Room Yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            "Create a room above and share its CREW-XXXX code with teammates. Everyone sees edits & AI drafts live.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianCardElevated,
                    border = BorderStroke(1.dp, LiveEmerald.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Room Code: ${activeRoom.joinCode}",
                                style = MaterialTheme.typography.titleSmall,
                                color = LiveEmerald,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Last edit: ${activeRoom.lastEditedBy} via ${activeRoom.lastEditedAgent}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Surface(shape = CircleShape, color = LiveEmerald.copy(alpha = 0.16f)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, tint = LiveEmerald, modifier = Modifier.size(14.dp))
                                Text("${activeRoom.memberUids.size} LIVE", style = MaterialTheme.typography.labelSmall, color = LiveEmerald)
                            }
                        }
                    }
                }
            }

            item {
                LiveDocFieldCard(
                    title = "Shared Video Title",
                    accent = MusePrimary,
                    value = localTitle,
                    minLines = 1,
                    onValueChange = {
                        localTitle = it
                        onPushLiveEdit(activeRoom.id, it, null, null, null)
                    },
                    actionLabel = "Ask Muse to improve",
                    onAction = { onAskAgentOnRoom(AgentId.CREATOR, "Improve this YouTube video title for higher CTR: $localTitle") }
                )
            }

            item {
                LiveDocFieldCard(
                    title = "Live Collaborative Script",
                    accent = NovaPrimary,
                    value = localScript,
                    minLines = 5,
                    onValueChange = {
                        localScript = it
                        onPushLiveEdit(activeRoom.id, null, it, null, null)
                    },
                    actionLabel = "Draft with Muse AI",
                    onAction = { onAskAgentOnRoom(AgentId.CREATOR, "Write a high-retention YouTube script for: ${localTitle.ifBlank { "my next video" }}") }
                )
            }

            item {
                LiveDocFieldCard(
                    title = "Shared Atlas Research Notes",
                    accent = AtlasPrimary,
                    value = localResearch,
                    minLines = 3,
                    onValueChange = {
                        localResearch = it
                        onPushLiveEdit(activeRoom.id, null, null, null, it)
                    },
                    actionLabel = "Search with Atlas",
                    onAction = { onAskAgentOnRoom(AgentId.RESEARCH, "Research verified facts and talking points for: ${localTitle.ifBlank { localScript.take(60) }}") }
                )
            }

            item {
                LiveDocFieldCard(
                    title = "Shared CutLab Edit Plan",
                    accent = AgentId.VIDEO_EDITOR.primaryColor,
                    value = localEditPlan,
                    minLines = 3,
                    onValueChange = {
                        localEditPlan = it
                        onPushLiveEdit(activeRoom.id, null, null, it, null)
                    },
                    actionLabel = "Plan with CutLab",
                    onAction = { onAskAgentOnRoom(AgentId.VIDEO_EDITOR, "Build a timestamped video edit plan for script: ${localScript.take(250)}") }
                )
            }
        }
    }
}

@Composable
private fun LiveDocFieldCard(
    title: String,
    accent: androidx.compose.ui.graphics.Color,
    value: String,
    minLines: Int,
    onValueChange: (String) -> Unit,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = accent)
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.clickable(onClick = onAction)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                        Text(actionLabel, style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                }
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                minLines = minLines,
                maxLines = 10,
                placeholder = { Text("Start typing — syncs live to teammates...", color = TextMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = ObsidianBorder,
                    focusedContainerColor = ObsidianSurface,
                    unfocusedContainerColor = ObsidianSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

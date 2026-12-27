package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentTask
import com.example.data.PreferredLanguage
import com.example.data.UserProfile
import com.example.media.VideoProcessor
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.NovaPrimary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemorySettingsScreen(
    profile: UserProfile?,
    tasks: List<AgentTask>,
    userEmail: String,
    videoProcessor: VideoProcessor,
    onLanguageChanged: (PreferredLanguage) -> Unit,
    onVoiceEnabledChanged: (Boolean) -> Unit,
    onRememberHistoryChanged: (Boolean) -> Unit,
    onTtsRateChanged: (Double) -> Unit,
    onExportMemory: ((File) -> Unit) -> Unit,
    onClearMessages: () -> Unit,
    onClearTasks: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showConfirmDelete by remember { mutableStateOf(false) }

    val activeLanguage = PreferredLanguage.fromRaw(profile?.preferredLanguage ?: PreferredLanguage.AUTO.name)
    val voiceEnabled = profile?.voiceEnabled ?: true
    val rememberHistory = profile?.rememberHistory ?: true
    val ttsRate = (profile?.ttsRate ?: 1.0).toFloat()

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = ObsidianCard,
            title = { Text("Delete Stored Memory?", color = TextPrimary) },
            text = { Text("This removes your saved agent conversations and task logs from Firestore. Your account stays active.", color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearMessages()
                        onClearTasks()
                        showConfirmDelete = false
                    }
                ) {
                    Text("Delete All", color = DangerCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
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
                Text("Memory, Tasks & Settings", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Text("Control language, voice output, stored AI memory & privacy.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        // Account & Privacy Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = LiveEmerald)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile?.displayName ?: "Creator", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(userEmail.ifBlank { "Google Account Connected" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Text(
                        "Voice-Only Privacy Active: Camera permission is not requested. No AI agent can ever see your face.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveEmerald
                    )
                    Text(
                        "Shared Zero-Key AI: All 4 agents run through one secure backend connection — no manual API key required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }

        // Language & Voice Controls
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Language & Voice Settings", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PreferredLanguage.entries.forEach { lang ->
                            val selected = lang == activeLanguage
                            Surface(
                                shape = CircleShape,
                                color = if (selected) NovaPrimary.copy(alpha = 0.22f) else ObsidianCardElevated,
                                border = BorderStroke(1.dp, if (selected) NovaPrimary else ObsidianBorder),
                                modifier = Modifier.clickable { onLanguageChanged(lang) }
                            ) {
                                Text(
                                    text = lang.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) NovaPrimary else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Speak Agent Replies (TTS)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Read replies aloud in Urdu, Hindi or English", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(
                            checked = voiceEnabled,
                            onCheckedChange = onVoiceEnabledChanged,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = NovaPrimary)
                        )
                    }

                    Column {
                        Text("Speech Speed: ${"%.1f".format(ttsRate)}x", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Slider(
                            value = ttsRate,
                            onValueChange = { onTtsRateChanged(it.toDouble()) },
                            valueRange = 0.7f..1.6f,
                            colors = SliderDefaults.colors(thumbColor = NovaPrimary, activeTrackColor = NovaPrimary)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Remember Agent Conversations", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Save independent memory per agent in Firestore", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(
                            checked = rememberHistory,
                            onCheckedChange = onRememberHistoryChanged,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = LiveEmerald)
                        )
                    }
                }
            }
        }

        // Data Export, Delete & Sign Out
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onExportMemory { file ->
                            val intent = videoProcessor.buildShareIntent(file, "application/json", "CrewCall Memory Export")
                            context.startActivity(intent)
                        }
                    },
                    border = BorderStroke(1.dp, NovaPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_memory_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = NovaPrimary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export JSON", color = NovaPrimary)
                }

                OutlinedButton(
                    onClick = { showConfirmDelete = true },
                    border = BorderStroke(1.dp, DangerCrimson.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("delete_memory_button")
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = DangerCrimson, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Memory", color = DangerCrimson)
                }
            }
        }

        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianCardElevated, contentColor = TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }

        // Recent Agent Task & Delegation Log
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.TaskAlt, contentDescription = null, tint = NovaPrimary, modifier = Modifier.size(18.dp))
                Text("Agent Task & Delegation Log (${tasks.size})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
        }

        if (tasks.isEmpty()) {
            item {
                Text(
                    "No tasks logged yet. Ask Nova, Atlas, Muse or CutLab to start collaborating.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        } else {
            items(tasks.take(25), key = { it.id }) { task ->
                val agent = task.parsedAgentId()
                val statusColor = when (task.status) {
                    "COMPLETED" -> LiveEmerald
                    "RUNNING" -> NovaPrimary
                    "FAILED", "CANCELLED" -> DangerCrimson
                    else -> WarningAmber
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${agent.displayName} • ${agent.shortRole}",
                                style = MaterialTheme.typography.labelSmall,
                                color = agent.primaryColor
                            )
                            Text(
                                text = task.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (task.summary.isNotBlank()) {
                            Text(
                                text = task.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

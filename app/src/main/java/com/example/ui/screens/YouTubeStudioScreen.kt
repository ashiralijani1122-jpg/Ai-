package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.LiveTitleScore
import com.example.data.VideoMetadata
import com.example.data.YouTubeAudit
import com.example.data.YouTubeChannelInfo
import com.example.media.VideoProcessor
import com.example.ui.theme.AtlasPrimary
import com.example.ui.theme.CutLabPrimary
import com.example.ui.theme.DangerCrimson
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
import com.example.ui.theme.WarningAmber
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouTubeStudioScreen(
    connectedHandle: String,
    channelInfo: YouTubeChannelInfo?,
    channelLoading: Boolean,
    studioTitle: String,
    studioNotes: String,
    liveScore: LiveTitleScore,
    thumbnailUri: Uri?,
    audits: List<YouTubeAudit>,
    loadedVideo: VideoMetadata?,
    videoThumb: Bitmap?,
    trimStartMs: Long,
    trimEndMs: Long,
    trimProgress: Float?,
    exportedVideoFile: File?,
    exportedSrtFile: File?,
    captionDraft: String,
    videoProcessor: VideoProcessor,
    onConnectChannel: (String) -> Unit,
    onTitleChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onThumbnailSelected: (Uri?) -> Unit,
    onAnalyzeNow: () -> Unit,
    onApplyAltTitle: (String) -> Unit,
    onSaveAudit: () -> Unit,
    onDeleteAudit: (String) -> Unit,
    onChannelAudit: () -> Unit,
    onVideoPicked: (Uri) -> Unit,
    onTrimRangeChanged: (Long, Long) -> Unit,
    onCaptionChanged: (String) -> Unit,
    onTrimMp4: () -> Unit,
    onExportSrt: () -> Unit,
    onAskCutLab: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var handleInput by remember(connectedHandle) { mutableStateOf(connectedHandle) }

    val thumbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onThumbnailSelected(uri) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onVideoPicked(uri) }

    val scoreColor = when {
        liveScore.viralPercent >= 75 -> LiveEmerald
        liveScore.viralPercent >= 50 -> WarningAmber
        liveScore.viralPercent > 0 -> DangerCrimson
        else -> TextMuted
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
                Text("YouTube Studio & Video Lab", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                Text(
                    "Full VidIQ-style live viral % scoring, description/thumbnail/tag/post-upload coaching & real MP4 editor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // 1. Live 360° Viral % Analyzer Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianCard,
                border = BorderStroke(1.5.dp, scoreColor.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header + 4-Metric Gauge Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(modifier = Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawArc(
                                    color = ObsidianBorder,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = 10f, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = scoreColor,
                                    startAngle = -90f,
                                    sweepAngle = (liveScore.viralPercent / 100f) * 360f,
                                    useCenter = false,
                                    style = Stroke(width = 10f, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${liveScore.viralPercent}%",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = scoreColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("VIRAL", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = liveScore.verdict,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val delta = liveScore.deltaFromPrevious
                                if (delta != null && delta != 0) {
                                    val deltaColor = if (delta > 0) LiveEmerald else DangerCrimson
                                    Surface(shape = CircleShape, color = deltaColor.copy(alpha = 0.18f)) {
                                        Text(
                                            text = if (delta > 0) "+$delta%" else "$delta%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = deltaColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            if (liveScore.analyzingWithAi) {
                                LinearProgressIndicator(
                                    color = MusePrimary,
                                    trackColor = ObsidianBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MiniScoreChip("SEO", liveScore.seoPercent, NovaPrimary)
                                MiniScoreChip("CTR", liveScore.ctrPercent, MusePrimary)
                                MiniScoreChip("RET", liveScore.retentionPercent, AtlasPrimary)
                            }
                        }
                    }

                    // Live Video Title input
                    OutlinedTextField(
                        value = studioTitle,
                        onValueChange = onTitleChanged,
                        label = { Text("Video Title (live viral % updates as you type)") },
                        placeholder = { Text("e.g. Maine Free AI Se 1 Din Mein Video Kaise Banayi!", color = TextMuted) },
                        singleLine = false,
                        maxLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = scoreColor,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_title_input")
                    )

                    // Description / Script / Video Topic input
                    OutlinedTextField(
                        value = studioNotes,
                        onValueChange = onNotesChanged,
                        label = { Text("Description / Script / Video Topic") },
                        placeholder = { Text("Describe your video, opening lines, CTA & target audience...", color = TextMuted) },
                        minLines = 2,
                        maxLines = 5,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MusePrimary,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = ObsidianSurface,
                            unfocusedContainerColor = ObsidianSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_notes_input")
                    )

                    // Thumbnail Picker + Preview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                thumbPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            border = BorderStroke(1.dp, MusePrimary.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_thumbnail_button")
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = null, tint = MusePrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (thumbnailUri != null) "Change Thumbnail" else "Audit Thumbnail", color = MusePrimary)
                        }

                        Button(
                            onClick = onAnalyzeNow,
                            colors = ButtonDefaults.buttonColors(containerColor = MusePrimary, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("full_audit_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("360° AI Audit")
                        }

                        IconButton(
                            onClick = onSaveAudit,
                            modifier = Modifier.testTag("save_audit_button")
                        ) {
                            Icon(Icons.Filled.Bookmark, contentDescription = "Save audit", tint = NovaPrimary)
                        }
                    }

                    if (thumbnailUri != null) {
                        AsyncImage(
                            model = thumbnailUri,
                            contentDescription = "Selected video thumbnail preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }

                    // Alternative clickable titles
                    if (liveScore.alternativeTitles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tap a stronger title to test its new Viral %:", style = MaterialTheme.typography.labelMedium, color = NovaPrimary)
                            liveScore.alternativeTitles.forEach { alt ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ObsidianCardElevated,
                                    border = BorderStroke(1.dp, NovaPrimary.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onApplyAltTitle(alt) }
                                ) {
                                    Text(
                                        text = alt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // What's Right vs What's Wrong
                    if (liveScore.whatsRight.isNotEmpty()) {
                        GuidanceBulletSection("What's Working Well", liveScore.whatsRight, LiveEmerald, true)
                    }
                    if (liveScore.whatsWrong.isNotEmpty()) {
                        GuidanceBulletSection("What To Fix Before / After Publishing", liveScore.whatsWrong, WarningAmber, false)
                    }

                    // 360° Elements: Hook, Thumbnail, Description, Chapters, Channel Growth
                    if (liveScore.hookTip.isNotBlank()) {
                        GuidanceTextBlock("First 3-Second Hook", liveScore.hookTip, MusePrimary)
                    }
                    if (liveScore.thumbnailTip.isNotBlank()) {
                        GuidanceTextBlock("Thumbnail Design & Text Tip", liveScore.thumbnailTip, CutLabPrimary)
                    }
                    if (liveScore.descriptionTip.isNotBlank()) {
                        GuidanceTextBlock("SEO Description Opening", liveScore.descriptionTip, NovaPrimary) {
                            clipboard.setText(AnnotatedString(liveScore.descriptionTip))
                            onNotify("Description copied!")
                        }
                    }
                    if (liveScore.chaptersTip.isNotBlank()) {
                        GuidanceTextBlock("Chapters & Pacing Structure", liveScore.chaptersTip, AtlasPrimary)
                    }
                    if (liveScore.channelGrowthTip.isNotBlank()) {
                        GuidanceTextBlock("Channel Growth Strategy", liveScore.channelGrowthTip, LiveEmerald)
                    }

                    // Tags
                    if (liveScore.suggestedTags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("High-Intent SEO Tags", style = MaterialTheme.typography.labelMedium, color = AtlasPrimary)
                                Text(
                                    text = "Copy All",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaPrimary,
                                    modifier = Modifier
                                        .clickable {
                                            clipboard.setText(AnnotatedString(liveScore.suggestedTags.joinToString(", ")))
                                            onNotify("Tags copied!")
                                        }
                                        .padding(6.dp)
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                liveScore.suggestedTags.forEach { tag ->
                                    Surface(shape = CircleShape, color = ObsidianCardElevated, border = BorderStroke(1.dp, ObsidianBorder)) {
                                        Text(tag, style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Post-upload optimization checklist
                    if (liveScore.postUploadGuide.isNotEmpty()) {
                        GuidanceBulletSection("After Upload — Growth Actions", liveScore.postUploadGuide, NovaPrimary, true)
                    }
                }
            }
        }

        // 2. Real On-Device Video Editor & Upload to YouTube
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ObsidianCard,
                border = BorderStroke(1.dp, CutLabPrimary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("CutLab On-Device Video Editor", style = MaterialTheme.typography.titleMedium, color = CutLabPrimary)
                            Text("Pick, inspect, trim MP4, export SRT & upload to YouTube", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Icon(Icons.Filled.MovieCreation, contentDescription = null, tint = CutLabPrimary)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                videoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CutLabPrimary, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_video_button")
                        ) {
                            Text(if (loadedVideo == null) "Pick Video" else "Change Video")
                        }
                        OutlinedButton(
                            onClick = onAskCutLab,
                            border = BorderStroke(1.dp, CutLabPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ask_cutlab_plan_button")
                        ) {
                            Text("AI Edit Plan", color = CutLabPrimary)
                        }
                    }

                    if (loadedVideo != null) {
                        if (videoThumb != null) {
                            Image(
                                bitmap = videoThumb.asImageBitmap(),
                                contentDescription = "Loaded video preview frame",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Text(
                            text = "${loadedVideo.displayName} • ${loadedVideo.width}x${loadedVideo.height} (${loadedVideo.aspectLabel}) • ${VideoProcessor.formatDuration(loadedVideo.durationMs)} • ${loadedVideo.sizeBytes / (1024 * 1024)} MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )

                        val maxDur = loadedVideo.durationMs.coerceAtLeast(1000L).toFloat()
                        Column {
                            Text(
                                text = "Trim Range: ${VideoProcessor.formatDuration(trimStartMs)} → ${VideoProcessor.formatDuration(trimEndMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                            RangeSlider(
                                value = trimStartMs.toFloat().coerceIn(0f, maxDur)..trimEndMs.toFloat().coerceIn(0f, maxDur),
                                onValueChange = { range ->
                                    onTrimRangeChanged(range.start.toLong(), range.endInclusive.toLong())
                                },
                                valueRange = 0f..maxDur,
                                colors = SliderDefaults.colors(
                                    thumbColor = CutLabPrimary,
                                    activeTrackColor = CutLabPrimary
                                )
                            )
                        }

                        if (trimProgress != null) {
                            LinearProgressIndicator(
                                progress = { trimProgress },
                                color = CutLabPrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onTrimMp4,
                                enabled = trimProgress == null,
                                colors = ButtonDefaults.buttonColors(containerColor = LiveEmerald, contentColor = ObsidianVoid),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("export_trimmed_mp4_button")
                            ) {
                                Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export MP4")
                            }
                            OutlinedButton(
                                onClick = {
                                    val cmd = VideoProcessor.buildFfmpegCommand(loadedVideo.displayName, trimStartMs, trimEndMs, captionDraft.isNotBlank())
                                    clipboard.setText(AnnotatedString(cmd))
                                    onNotify("FFmpeg command copied!")
                                },
                                border = BorderStroke(1.dp, ObsidianBorderBrightColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Copy FFmpeg", color = TextPrimary)
                            }
                        }

                        if (exportedVideoFile != null) {
                            Button(
                                onClick = {
                                    val intent = videoProcessor.buildShareIntent(
                                        file = exportedVideoFile,
                                        mimeType = "video/mp4",
                                        title = studioTitle.ifBlank { loadedVideo.displayName },
                                        preferYouTube = true
                                    )
                                    context.startActivity(intent)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson, contentColor = TextPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("upload_to_youtube_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload / Share Trimmed Video to YouTube")
                            }
                        }
                    }

                    // SRT Captions Export
                    OutlinedTextField(
                        value = captionDraft,
                        onValueChange = onCaptionChanged,
                        placeholder = { Text("Caption / subtitle text for .SRT export...", color = TextMuted) },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CutLabPrimary,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportSrt,
                            border = BorderStroke(1.dp, CutLabPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Filled.Subtitles, contentDescription = null, tint = CutLabPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate .SRT", color = CutLabPrimary)
                        }
                        if (exportedSrtFile != null) {
                            Button(
                                onClick = {
                                    val intent = videoProcessor.buildShareIntent(
                                        file = exportedSrtFile,
                                        mimeType = "application/x-subrip",
                                        title = "CrewCall Captions"
                                    )
                                    context.startActivity(intent)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NovaPrimary, contentColor = ObsidianVoid),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Share .SRT")
                            }
                        }
                    }
                }
            }
        }

        // 3. Connect YouTube Channel Card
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Link, contentDescription = null, tint = DangerCrimson)
                        Text("Connect YouTube Channel", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = handleInput,
                            onValueChange = { handleInput = it },
                            placeholder = { Text("@handle, UC... channel ID or video URL", color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = DangerCrimson,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("youtube_handle_input")
                        )
                        Button(
                            onClick = { onConnectChannel(handleInput) },
                            enabled = !channelLoading && handleInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson, contentColor = TextPrimary),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("connect_youtube_button")
                        ) {
                            if (channelLoading) CircularProgressIndicator(Modifier.size(18.dp), color = TextPrimary, strokeWidth = 2.dp)
                            else Text("Connect")
                        }
                    }

                    if (channelInfo != null || connectedHandle.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianCardElevated,
                            border = BorderStroke(1.dp, LiveEmerald.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = channelInfo?.title ?: connectedHandle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = LiveEmerald
                                )
                                Text(
                                    text = channelInfo?.summary ?: "Connected channel ready for AI coaching.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                channelInfo?.recentVideos?.take(3)?.forEach { vt ->
                                    Text("• $vt", style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onChannelAudit,
                        border = BorderStroke(1.dp, NovaPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("channel_audit_button")
                    ) {
                        Text("Ask AI Agents for Full Channel Strategy", color = NovaPrimary)
                    }
                }
            }
        }

        // 4. Saved Audit History
        if (audits.isNotEmpty()) {
            item {
                Text("Saved Video Audits", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
            }
            items(audits, key = { it.id }) { audit ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(audit.videoTitle, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("SEO ${audit.seoScore}% • CTR ${audit.ctrScore}% • ${audit.verdict}", style = MaterialTheme.typography.labelSmall, color = MusePrimary)
                        }
                        IconButton(onClick = { onDeleteAudit(audit.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete audit", tint = TextMuted)
                        }
                    }
                }
            }
        }
    }
}

private val ObsidianBorderBrightColor = Color(0xFF334A78)

@Composable
private fun MiniScoreChip(label: String, value: Int, color: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.14f)) {
        Text(
            text = "$label $value%",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun GuidanceBulletSection(
    title: String,
    items: List<String>,
    accent: Color,
    positive: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = accent)
        items.forEach { line ->
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (positive) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .size(15.dp)
                        .padding(top = 2.dp)
                )
                Text(line, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun GuidanceTextBlock(
    title: String,
    body: String,
    accent: Color,
    onCopy: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = accent)
                if (onCopy != null) {
                    Text(
                        text = "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaPrimary,
                        modifier = Modifier
                            .clickable(onClick = onCopy)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(body, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        }
    }
}

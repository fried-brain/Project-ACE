package com.example.ace.ui.screens

import android.net.Uri
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.rememberAsyncImagePainter
import com.example.ace.data.model.ApprovalStatus
import com.example.ace.data.model.ProductionAsset
import com.example.ace.data.model.SocialPlatform
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VideoFormat
import com.example.ace.data.model.VisibilityMode
import com.example.ace.ui.state.AceViewModel
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryAmber
import java.io.File
import java.util.Locale

// SECTION 3 — RESEARCH CENTRE (Agents 02 & 03)
@Composable
fun ResearchCentreScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel,
    onNavigateSection: (AceSection) -> Unit
) {
    val report by viewModel.researchReport.collectAsState()
    val opportunities by viewModel.opportunities.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    var query by remember { mutableStateOf(workspace.primaryNiche) }

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 03 • RESEARCH & CONTENT INTELLIGENCE",
                    title = "YouTube Research Centre",
                    subtitle = "Agents 02 & 03 discover niche velocity and distinguish measured YouTube API stats from AI estimates."
                )
            }

            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Niche or Topic Query") },
                            placeholder = { Text("e.g., AI Coding Agents, Camera Gear") },
                            modifier = Modifier.fillMaxWidth().testTag("research_query_input")
                        )
                        Button(
                            onClick = { viewModel.runNicheResearch(query) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_research_button")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Analyze Niche & Discover Gaps")
                        }
                    }
                }
            }

            val activeReport = report
            if (activeReport == null) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Search,
                        title = "Ready to Scan Niche Signals",
                        message = "Run an analysis above to inspect top-performing videos, engagement ratios, and original topic gaps."
                    )
                }
            } else {
                item {
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("RESEARCH REPORT: ${activeReport.niche}", style = MaterialTheme.typography.titleMedium)
                                StatusBadge(
                                    text = if (activeReport.hasMeasuredApiMetrics) "MEASURED API" else "AI ESTIMATED",
                                    color = if (activeReport.hasMeasuredApiMetrics) SignalEmerald else TelemetryAmber
                                )
                            }
                            Text(activeReport.disclaimer, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Top Structural Pattern: ${activeReport.topFormatPattern}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (opportunities.isNotEmpty()) {
                    item {
                        Text("AGENT 03 • ORIGINAL TOPIC OPPORTUNITIES", style = MaterialTheme.typography.titleMedium)
                    }
                    items(opportunities, key = { it.title }) { opp ->
                        AceSectionCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(opp.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusBadge(text = "SCORE ${opp.estimatedPotentialScore}", color = MaterialTheme.colorScheme.primary)
                                }
                                Text("Content Gap: ${opp.contentGapReason}", style = MaterialTheme.typography.bodyMedium)
                                Text("Original Angle: ${opp.originalAngle}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Uncertainty: ${opp.uncertaintyNote}", style = MaterialTheme.typography.labelSmall, color = TelemetryAmber)
                                Button(
                                    onClick = {
                                        viewModel.generateSingleScript(opp.title, opp.originalAngle, workspace.formatEnum())
                                        onNavigateSection(AceSection.SCRIPT_STUDIO)
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("draft_from_opp_${opp.title.take(12)}")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Draft 14-Part Script in Studio")
                                }
                            }
                        }
                    }
                }

                items(activeReport.videos, key = { it.videoId }) { vid ->
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(vid.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    text = if (vid.isMeasured) "YT API" else "EST",
                                    color = if (vid.isMeasured) SignalEmerald else TelemetryAmber
                                )
                            }
                            Text(vid.channelTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Views: ${vid.views} • Engagement: ${String.format(Locale.US, "%.2f", vid.engagementRatioPercent)}% • Views/Sub: ${String.format(Locale.US, "%.2f", vid.viewsPerSubRatio)}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

// SECTION 5 — SCRIPT STUDIO (Agents 04 & 05 — Complete 14 Components + Approval)
@Composable
fun ScriptStudioScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel,
    onNavigateSection: (AceSection) -> Unit
) {
    val scripts by viewModel.scripts.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    var topicInput by remember { mutableStateOf("") }
    var angleInput by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(workspace.formatEnum()) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 05 • SCRIPTWRITING & FACT-CHECK",
                    title = "14-Component Script Studio",
                    subtitle = "Agent 04 engineers retention-optimized scripts and Agent 05 verifies factual claims."
                )
            }

            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            label = { Text("New Video Topic") },
                            placeholder = { Text("e.g., Why Local Video Rendering Saves 90% Cost") },
                            modifier = Modifier.fillMaxWidth().testTag("script_topic_input")
                        )
                        OutlinedTextField(
                            value = angleInput,
                            onValueChange = { angleInput = it },
                            label = { Text("Original Thesis / Angle") },
                            modifier = Modifier.fillMaxWidth().testTag("script_angle_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(VideoFormat.YOUTUBE_SHORTS, VideoFormat.YOUTUBE_LANDSCAPE, VideoFormat.INSTAGRAM_REELS).forEach { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(fmt.name.replace("_", " ").take(12)) }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.generateSingleScript(topicInput, angleInput, selectedFormat)
                                topicInput = ""
                                angleInput = ""
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("generate_script_button")
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Generate & Fact-Check 14-Part Script")
                        }
                    }
                }
            }

            if (scripts.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.EditNote,
                        title = "No Scripts Drafted Yet",
                        message = "Enter a topic above or run Research Centre to generate your first retention-optimized script."
                    )
                }
            } else {
                items(scripts, key = { it.id }) { s ->
                    val expanded = expandedId == s.id
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.topic, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    text = s.approvalStatus,
                                    color = when (s.approvalEnum()) {
                                        ApprovalStatus.APPROVED -> SignalEmerald
                                        ApprovalStatus.REJECTED -> MaterialTheme.colorScheme.error
                                        else -> TelemetryAmber
                                    }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusBadge(
                                    text = "FACT-CHECK: ${s.factCheckStatus}",
                                    color = if (s.factCheckStatus == "VERIFIED") SignalEmerald else TelemetryAmber
                                )
                                StatusBadge(text = "${s.estimatedDurationSec}s • ${s.format}", color = MaterialTheme.colorScheme.primary)
                            }

                            Text("Opening Hook: ${s.openingHook}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                            Text("Fact-Check Audit: ${s.factCheckSummary}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            if (expanded) {
                                ScriptField("1. Premise", s.premise)
                                ScriptField("2. Target Audience", s.targetAudience)
                                ScriptField("3. Curiosity Gap", s.curiosityGap)
                                ScriptField("4. Introduction", s.introduction)
                                ScriptField("5. Main Narrative", s.mainNarrative)
                                ScriptField("6. Retention Mechanisms", s.retentionMechanisms)
                                ScriptField("7. Pattern Interrupts", s.patternInterrupts)
                                ScriptField("8. Emotional Engagement", s.emotionalEngagement)
                                ScriptField("9. Conclusion", s.conclusion)
                                ScriptField("10. Call to Action", s.cta)
                                ScriptField("11. Visual Directions", s.visualDirections)
                                ScriptField("12. Voiceover Narration", s.voiceoverNarration)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { expandedId = if (expanded) null else s.id },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_script_${s.id}")
                                ) {
                                    Text(if (expanded) "Collapse" else "Inspect All 14 Fields")
                                }
                                if (s.approvalEnum() != ApprovalStatus.APPROVED) {
                                    Button(
                                        onClick = { viewModel.approveScript(s) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("approve_script_${s.id}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Approve")
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.rejectScript(s) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("reject_script_${s.id}")
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            viewModel.renderProductionForScript(s)
                                            onNavigateSection(AceSection.VIDEO_PRODUCTION)
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("render_script_${s.id}")
                                    ) {
                                        Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Render MP4")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScriptField(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// SECTION 6 — VIDEO PRODUCTION (Media3 Transformer + Photo Picker + ExoPlayer Preview)
@Composable
fun VideoProductionScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val scripts by viewModel.scripts.collectAsState()
    val productions by viewModel.productions.collectAsState()
    val renderJobs by viewModel.renderJobs.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    var pickedPhotos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var activePreviewProd by remember { mutableStateOf<ProductionAsset?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) pickedPhotos = uris
    }

    val approvedScripts = scripts.filter { it.approvalEnum() == ApprovalStatus.APPROVED }

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 06 • MEDIA3 PRODUCTION & QA",
                    title = "On-Device Video Production",
                    subtitle = "Agents 06–10 synthesize voice, assemble visuals, render H.264/AAC MP4s via Media3, and run QA checks."
                )
            }

            // Custom Visual Asset Attachment via zero-permission Photo Picker
            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("CUSTOM VISUAL FRAMES (ANDROID PHOTO PICKER)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            if (pickedPhotos.isEmpty()) "Optional: Attach up to 5 photos from your device to blend into your next Media3 render, or let Agent 08 synthesize visuals automatically."
                            else "${pickedPhotos.size} custom photo(s) queued for next render.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pick_visual_media_button")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                                Spacer(Modifier.size(6.dp))
                                Text("Attach Device Media")
                            }
                            if (pickedPhotos.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { pickedPhotos = emptyList() },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Clear (${pickedPhotos.size})")
                                }
                            }
                        }

                        if (approvedScripts.isNotEmpty()) {
                            Text("Approved Scripts Ready for Rendering:", style = MaterialTheme.typography.titleMedium)
                            approvedScripts.take(3).forEach { script ->
                                Button(
                                    onClick = {
                                        viewModel.renderProductionForScript(script, pickedPhotos)
                                        pickedPhotos = emptyList()
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("produce_from_${script.id}")
                                ) {
                                    Icon(Icons.Rounded.Movie, contentDescription = null)
                                    Spacer(Modifier.size(8.dp))
                                    Text("Render MP4: ${script.topic.take(36)}")
                                }
                            }
                        }
                    }
                }
            }

            // Inline ExoPlayer MP4 Preview Player
            val preview = activePreviewProd
            if (preview != null && File(preview.localVideoPath).exists()) {
                item {
                    InlineExoPlayerCard(
                        production = preview,
                        onClose = { activePreviewProd = null }
                    )
                }
            }

            // Render Jobs Status
            if (renderJobs.isNotEmpty()) {
                item {
                    val latestJob = renderJobs.first()
                    AceSectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Latest Media3 Job (${latestJob.resolution})", style = MaterialTheme.typography.titleMedium)
                                Text(latestJob.errorDetail.ifBlank { "Status: ${latestJob.status}" }, style = MaterialTheme.typography.bodyMedium)
                            }
                            StatusBadge(
                                text = "${latestJob.progressPercent}%",
                                color = if (latestJob.status == "FAILED") MaterialTheme.colorScheme.error else SignalEmerald
                            )
                        }
                    }
                }
            }

            if (productions.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Movie,
                        title = "No Rendered Videos Yet",
                        message = "Approve a script in Script Studio and tap Render MP4 to assemble a local Media3 video."
                    )
                }
            } else {
                items(productions, key = { it.id }) { prod ->
                    val videoExists = File(prod.localVideoPath).exists()
                    val thumbFile = File(prod.localThumbnailPath)
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(prod.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    text = if (prod.qaPassed) "QA PASSED" else prod.status,
                                    color = if (prod.qaPassed) SignalEmerald else MaterialTheme.colorScheme.error
                                )
                            }

                            if (thumbFile.exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(thumbFile),
                                    contentDescription = "Generated video thumbnail for ${prod.title}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                )
                            }

                            Text(
                                "${prod.resolution} • ${prod.durationMs / 1000}s • ${prod.hashtags}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(prod.qaSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (videoExists) {
                                    Button(
                                        onClick = { activePreviewProd = prod },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("preview_video_${prod.id}")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.size(4.dp))
                                        Text("Preview")
                                    }
                                }
                                Button(
                                    onClick = {
                                        viewModel.publishProduction(prod, SocialPlatform.YOUTUBE, VisibilityMode.PRIVATE)
                                    },
                                    enabled = !isBusy && videoExists,
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("publish_yt_${prod.id}")
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Publish YT")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.shareExportProduction(prod) },
                                    enabled = videoExists,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("share_export_${prod.id}")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineExoPlayerCard(
    production: ProductionAsset,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(production.localVideoPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(production.localVideoPath))))
            prepare()
            playWhenReady = true
        }
    }
    var isPlaying by remember { mutableStateOf(true) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    AceSectionCard(borderColor = MaterialTheme.colorScheme.primary) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = SignalEmerald)
                    Text("ExoPlayer Preview: ${production.title}", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Text("Close")
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (production.resolution.startsWith("1920")) 16f / 9f else 9f / 16f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
            ) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).also { sv -> player.setVideoSurfaceView(sv) }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            Button(
                onClick = {
                    if (isPlaying) player.pause() else player.play()
                    isPlaying = !isPlaying
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("exoplayer_toggle_button")
            ) {
                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(if (isPlaying) "Pause Playback" else "Play MP4")
            }
        }
    }
}

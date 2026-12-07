package com.example.ace.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ace.data.model.PublicationStatus
import com.example.ace.data.model.SocialPlatform
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VisibilityMode
import com.example.ace.ui.state.AceViewModel
import com.example.ace.ui.state.ProviderCatalogItem
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryAmber
import java.util.Locale

// SECTION 7 — PUBLISHED CONTENT
@Composable
fun PublishedContentScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val context = LocalContext.current
    val publications by viewModel.publications.collectAsState()
    val productions by viewModel.productions.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 07 • MULTI-PLATFORM PUBLISHING",
                    title = "Published & Staged Content",
                    subtitle = "Agent 11 tracks deterministic idempotency keys to guarantee zero duplicate uploads."
                )
            }

            if (productions.isNotEmpty()) {
                item {
                    val latest = productions.first()
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("DISPATCH LATEST RENDER: ${latest.title}", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.publishProduction(latest, SocialPlatform.YOUTUBE, VisibilityMode.PRIVATE) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pub_dispatch_yt")
                                ) { Text("YouTube") }
                                OutlinedButton(
                                    onClick = { viewModel.publishProduction(latest, SocialPlatform.INSTAGRAM, VisibilityMode.PRIVATE) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pub_dispatch_ig")
                                ) { Text("IG Reels") }
                                OutlinedButton(
                                    onClick = { viewModel.publishProduction(latest, SocialPlatform.TIKTOK, VisibilityMode.PRIVATE) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pub_dispatch_tt")
                                ) { Text("TikTok") }
                            }
                        }
                    }
                }
            }

            if (publications.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Publish,
                        title = "No Publications Yet",
                        message = "Publish a QA-passed MP4 from Video Production or dispatch directly above."
                    )
                }
            } else {
                items(publications, key = { it.id }) { pub ->
                    val linkedProd = productions.firstOrNull { it.id == pub.productionId }
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${pub.platform} • ${pub.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    text = pub.status,
                                    color = when (pub.statusEnum()) {
                                        PublicationStatus.PUBLISHED -> SignalEmerald
                                        PublicationStatus.MANUAL_EXPORT_READY -> TelemetryAmber
                                        else -> MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            Text("Visibility: ${pub.visibility} • Idempotency: ${pub.idempotencyKey.take(12)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            if (pub.errorDetail.isNotBlank()) {
                                Text(pub.errorDetail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (pub.publishedUrl.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pub.publishedUrl)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                })
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_pub_${pub.id}")
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Open Link")
                                    }
                                }
                                if (linkedProd != null) {
                                    OutlinedButton(
                                        onClick = { viewModel.shareExportProduction(linkedProd) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("share_pub_${pub.id}")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Share Export")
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

// SECTION 8 — ANALYTICS
@Composable
fun AnalyticsScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val snapshots by viewModel.analytics.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    val totalViews = snapshots.sumOf { it.views }
    val totalWatchMin = snapshots.sumOf { it.watchTimeMinutes }
    val avgDur = if (snapshots.isNotEmpty()) snapshots.map { it.avgViewDurationSec }.average() else 0.0

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 08 • PERFORMANCE ANALYTICS",
                    title = "Measured Channel Telemetry",
                    subtitle = "Agent 12 queries real post-publication performance via your YouTube Analytics OAuth credentials."
                )
            }

            item {
                Button(
                    onClick = { viewModel.syncAnalytics() },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("sync_analytics_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Sync Live YouTube Analytics")
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TelemetryMetricTile(
                        label = "MEASURED VIEWS",
                        value = totalViews.toString(),
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.AutoGraph,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricTile(
                        label = "WATCH TIME",
                        value = "${String.format(Locale.US, "%.1f", totalWatchMin)} min",
                        accent = SignalEmerald,
                        icon = Icons.Rounded.AutoGraph,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (snapshots.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.AutoGraph,
                        title = "No Post-Publication Metrics Yet",
                        message = "Once videos are published with OAuth connected, tap Sync Live YouTube Analytics to chart real retention and watch time."
                    )
                }
            } else {
                item {
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("VIEWS BY PUBLICATION (AVG DURATION ${String.format(Locale.US, "%.1f", avgDur)}s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            val barColor = MaterialTheme.colorScheme.primary
                            val maxVal = snapshots.maxOf { it.views }.coerceAtLeast(1L)
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                            ) {
                                val count = snapshots.size.coerceAtMost(8)
                                val barWidth = (size.width / (count * 2f)).coerceAtLeast(14f)
                                snapshots.take(count).forEachIndexed { idx, snap ->
                                    val ratio = snap.views.toFloat() / maxVal.toFloat()
                                    val barH = (size.height - 16f) * ratio.coerceAtLeast(0.08f)
                                    val left = idx * (barWidth * 2f) + barWidth * 0.4f
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(left, size.height - barH),
                                        size = Size(barWidth, barH),
                                        cornerRadius = CornerRadius(6f, 6f)
                                    )
                                }
                            }
                        }
                    }
                }

                items(snapshots, key = { it.id }) { s ->
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(s.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Views: ${s.views} • Watch Min: ${String.format(Locale.US, "%.1f", s.watchTimeMinutes)} • Likes: ${s.likes} • Comments: ${s.comments} • Subs: +${s.subscribersGained}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// SECTION 9 — LEARNING INTELLIGENCE
@Composable
fun LearningIntelligenceScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val insights by viewModel.learningInsights.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 09 • SELF-IMPROVEMENT MEMORY",
                    title = "Channel Learning Intelligence",
                    subtitle = "Agent 13 runs isolated per-channel hypotheses on hooks, pacing, and formats without altering security or budget gates."
                )
            }

            item {
                Button(
                    onClick = { viewModel.runSelfImprovement() },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("run_self_improvement_button")
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Synthesize Next Optimization Experiments")
                }
            }

            if (insights.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Psychology,
                        title = "Learning Memory Initializing",
                        message = "Tap above to let Agent 13 propose baseline A/B hypotheses tailored to ${workspace.brandName}."
                    )
                }
            } else {
                items(insights, key = { it.id }) { ins ->
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatusBadge(text = ins.category, color = MaterialTheme.colorScheme.secondary)
                                StatusBadge(
                                    text = "${(ins.confidenceScore * 100).toInt()}% CONF • ${ins.experimentStatus}",
                                    color = SignalEmerald
                                )
                            }
                            Text(ins.hypothesis, style = MaterialTheme.typography.titleMedium)
                            Text("Evidence: ${ins.evidenceSummary}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Action: ${ins.recommendedAction}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

// SECTION 10 — INTEGRATIONS & CREDENTIALS VAULT
@Composable
fun IntegrationsScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val integrations by viewModel.integrations.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 10 • CUSTOMER-OWNED BYOK VAULT",
                    title = "Integrations & API Credentials",
                    subtitle = "Keys are encrypted at rest inside hardware-backed Android Keystore AES-256-GCM and scoped to your account."
                )
            }

            items(viewModel.providerCatalog, key = { it.providerId }) { item ->
                val record = integrations.firstOrNull { it.providerId == item.providerId }
                IntegrationCard(
                    item = item,
                    status = record?.status ?: if (!item.requiresSecret) "CONNECTED" else "DISCONNECTED",
                    maskedSuffix = record?.maskedSuffix.orEmpty(),
                    lastTestMsg = record?.lastTestMessage.orEmpty(),
                    initialLimit = record?.dailyLimitUsd ?: 5.0,
                    isBusy = isBusy,
                    onSaveAndTest = { p1, p2, lim -> viewModel.saveAndTestIntegration(item, p1, p2, lim) },
                    onRevoke = { viewModel.revokeIntegration(item) }
                )
            }
        }
    }
}

@Composable
private fun IntegrationCard(
    item: ProviderCatalogItem,
    status: String,
    maskedSuffix: String,
    lastTestMsg: String,
    initialLimit: Double,
    isBusy: Boolean,
    onSaveAndTest: (String, String, Double) -> Unit,
    onRevoke: () -> Unit
) {
    var primaryInput by remember { mutableStateOf("") }
    var secondaryInput by remember { mutableStateOf("") }
    var limitInput by remember { mutableStateOf(initialLimit.toString()) }

    AceSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(item.providerName, style = MaterialTheme.typography.titleMedium)
                }
                StatusBadge(
                    text = status,
                    color = when (status) {
                        "CONNECTED" -> SignalEmerald
                        "ERROR" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Text(item.capabilities, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (maskedSuffix.isNotBlank()) {
                Text("Stored Secret: $maskedSuffix", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (lastTestMsg.isNotBlank()) {
                Text("Verification: $lastTestMsg", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }

            if (item.requiresSecret) {
                OutlinedTextField(
                    value = primaryInput,
                    onValueChange = { primaryInput = it },
                    label = { Text(item.hint) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("secret_input_${item.providerId}")
                )
                if (item.secondaryVaultKey != null) {
                    OutlinedTextField(
                        value = secondaryInput,
                        onValueChange = { secondaryInput = it },
                        label = { Text(item.secondaryLabel ?: "Secondary Token / ID") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { limitInput = it },
                    label = { Text("Provider Daily Spend Limit (USD)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onSaveAndTest(primaryInput, secondaryInput, limitInput.toDoubleOrNull() ?: 5.0)
                        primaryInput = ""
                        secondaryInput = ""
                    },
                    enabled = !isBusy,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("test_integration_${item.providerId}")
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (item.requiresSecret) "Save & Test" else "Verify Connection")
                }
                if (item.requiresSecret && status != "DISCONNECTED") {
                    OutlinedButton(
                        onClick = onRevoke,
                        enabled = !isBusy,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("revoke_integration_${item.providerId}")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Revoke")
                    }
                }
            }
        }
    }
}

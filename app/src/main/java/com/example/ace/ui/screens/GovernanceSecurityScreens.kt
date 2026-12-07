package com.example.ace.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ace.data.model.AuditSeverity
import com.example.ace.data.model.ScheduleFrequency
import com.example.ace.data.model.UserWorkspace
import com.example.ace.ui.state.AceViewModel
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryAmber
import java.util.Locale

// SECTION 11 — API & USAGE MANAGEMENT
@Composable
fun ApiUsageScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val integrations by viewModel.integrations.collectAsState()
    val workflows by viewModel.workflows.collectAsState()
    val ratio = if (workspace.dailyBudgetUsd > 0.0) {
        (workspace.spentTodayUsd / workspace.dailyBudgetUsd).toFloat().coerceIn(0f, 1f)
    } else 0f

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 11 • COST GOVERNANCE",
                    title = "API Usage & Daily Caps",
                    subtitle = "ACE blocks runs before exceeding your daily spend limit unless you explicitly approve a one-time override."
                )
            }

            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("DAILY SPEND METER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "$${String.format(Locale.US, "%.3f", workspace.spentTodayUsd)} / $${String.format(Locale.US, "%.2f", workspace.dailyBudgetUsd)} USD",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (ratio >= 0.9f) MaterialTheme.colorScheme.error else SignalEmerald
                        )
                        Text(
                            "Monthly Cumulative: $${String.format(Locale.US, "%.3f", workspace.monthlySpentUsd)} USD • Media3 On-Device Render Cost: $0.00",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TelemetryMetricTile(
                        label = "ACTIVE AI ENGINE",
                        value = workspace.preferredAiProvider,
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricTile(
                        label = "VOICE ENGINE",
                        value = workspace.preferredVoiceProvider,
                        accent = SignalEmerald,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            items(integrations, key = { it.providerId }) { rec ->
                AceSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(rec.providerName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Cap: $${String.format(Locale.US, "%.2f", rec.dailyLimitUsd)} • Spent: $${String.format(Locale.US, "%.3f", rec.spentTodayUsd)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            text = rec.status,
                            color = if (rec.status == "CONNECTED") SignalEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(workflows.take(5), key = { it.id }) { run ->
                AceSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(run.cycleLabel.ifBlank { run.id }, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Est $${String.format(Locale.US, "%.2f", run.estimatedCostUsd)} • Act $${String.format(Locale.US, "%.3f", run.actualCostUsd)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

// SECTION 12 — AUTOMATION SETTINGS & SYSTEM CONSTRAINTS
@Composable
fun AutomationSettingsScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val context = LocalContext.current
    var scheduleTime by remember(workspace.scheduleTime) { mutableStateOf(workspace.scheduleTime) }
    var frequency by remember(workspace.frequency) { mutableStateOf(workspace.frequencyEnum()) }
    var shortsQuota by remember(workspace.dailyShortsQuota) { mutableStateOf(workspace.dailyShortsQuota.toString()) }
    var videoQuota by remember(workspace.dailyVideoQuota) { mutableStateOf(workspace.dailyVideoQuota.toString()) }
    var dailyBudget by remember(workspace.dailyBudgetUsd) { mutableStateOf(workspace.dailyBudgetUsd.toString()) }
    var requireScript by remember(workspace.requireScriptApproval) { mutableStateOf(workspace.requireScriptApproval) }
    var requirePublish by remember(workspace.requirePublishApproval) { mutableStateOf(workspace.requirePublishApproval) }
    var aiProvider by remember(workspace.preferredAiProvider) { mutableStateOf(workspace.preferredAiProvider) }
    var voiceProvider by remember(workspace.preferredVoiceProvider) { mutableStateOf(workspace.preferredVoiceProvider) }

    val exactAlarmAllowed = viewModel.canScheduleExactAlarms()

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 12 • SCHEDULER & OS CONSTRAINTS",
                    title = "Automation Settings",
                    subtitle = "WorkManager persists across device restarts and requires online connectivity for cloud synthesis."
                )
            }

            item {
                AceSectionCard(
                    borderColor = if (exactAlarmAllowed) SignalEmerald.copy(alpha = 0.5f) else TelemetryAmber
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Android Exact Alarm Readiness", style = MaterialTheme.typography.titleMedium)
                            StatusBadge(
                                text = if (exactAlarmAllowed) "GRANTED" else "DEGRADED",
                                color = if (exactAlarmAllowed) SignalEmerald else TelemetryAmber
                            )
                        }
                        Text(
                            if (exactAlarmAllowed) "Exact wake-up alarms and BootCompleted recovery are enabled."
                            else "Android Doze may defer background triggers slightly unless Exact Alarm access is granted.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!exactAlarmAllowed) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(viewModel.exactAlarmSettingsIntent().apply {
                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        })
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("grant_exact_alarm_button")
                            ) {
                                Icon(Icons.Rounded.Alarm, contentDescription = null)
                                Spacer(Modifier.size(6.dp))
                                Text("Open Exact Alarm Settings")
                            }
                        }
                    }
                }
            }

            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Cadence & Wake-Up", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScheduleFrequency.entries.forEach { freq ->
                                FilterChip(
                                    selected = frequency == freq,
                                    onClick = { frequency = freq },
                                    label = { Text(freq.name) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = scheduleTime,
                                onValueChange = { scheduleTime = it },
                                label = { Text("Trigger (HH:mm)") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = dailyBudget,
                                onValueChange = { dailyBudget = it },
                                label = { Text("Daily Cap ($)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = shortsQuota,
                                onValueChange = { shortsQuota = it.filter(Char::isDigit) },
                                label = { Text("Daily Shorts") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = videoQuota,
                                onValueChange = { videoQuota = it.filter(Char::isDigit) },
                                label = { Text("Daily Videos") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text("Preferred AI Engine", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("FIREBASE_AI_LOGIC", "OPENAI", "ANTHROPIC").forEach { p ->
                                FilterChip(
                                    selected = aiProvider == p,
                                    onClick = { aiProvider = p },
                                    label = { Text(p.take(12)) }
                                )
                            }
                        }
                        Text("Preferred Voice Engine", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ON_DEVICE_TTS", "ELEVENLABS", "OPENAI_TTS").forEach { v ->
                                FilterChip(
                                    selected = voiceProvider == v,
                                    onClick = { voiceProvider = v },
                                    label = { Text(v.take(12)) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Require Script Approval Gate")
                            Switch(checked = requireScript, onCheckedChange = { requireScript = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Require Publish Approval Gate")
                            Switch(checked = requirePublish, onCheckedChange = { requirePublish = it })
                        }
                        Button(
                            onClick = {
                                viewModel.updateAutomationSettings(
                                    scheduleTime = scheduleTime,
                                    frequency = frequency,
                                    dailyVideoQuota = videoQuota.toLongOrNull() ?: 0L,
                                    dailyShortsQuota = shortsQuota.toLongOrNull() ?: 1L,
                                    dailyBudgetUsd = dailyBudget.toDoubleOrNull() ?: 5.0,
                                    requireScriptApproval = requireScript,
                                    requirePublishApproval = requirePublish,
                                    preferredAiProvider = aiProvider,
                                    preferredVoiceProvider = voiceProvider
                                )
                            },
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_automation_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Save Schedule & Policy")
                        }
                    }
                }
            }
        }
    }
}

// SECTION 13 — NOTIFICATIONS
@Composable
fun NotificationsScreen(
    viewModel: AceViewModel,
    onNavigateSection: (AceSection) -> Unit
) {
    val notifications by viewModel.localNotifications.collectAsState()

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 13 • SYSTEM ALERTS & APPROVALS",
                    title = "Notifications & Action Queue",
                    subtitle = "Permission notices, offline pauses, budget gates, and pending human approvals."
                )
            }

            if (notifications.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Notifications,
                        title = "All Clear",
                        message = "No pending alerts, errors, or human approval interruptions."
                    )
                }
            } else {
                items(notifications, key = { it.id }) { n ->
                    AceSectionCard(
                        borderColor = if (n.acknowledged) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(n.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(text = n.category, color = if (n.acknowledged) SignalEmerald else TelemetryAmber)
                            }
                            Text(n.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatTimeMs(n.createdAtMs), style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!n.acknowledged) {
                                    OutlinedButton(
                                        onClick = { viewModel.acknowledgeNotification(n.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("ack_notif_${n.id}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Acknowledge")
                                    }
                                }
                                if (n.actionRoute == "scripts") {
                                    Button(onClick = { onNavigateSection(AceSection.SCRIPT_STUDIO) }) {
                                        Text("Open Script Studio")
                                    }
                                } else if (n.actionRoute == "production") {
                                    Button(onClick = { onNavigateSection(AceSection.VIDEO_PRODUCTION) }) {
                                        Text("Open Video Production")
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

// SECTION 14 — SECURITY & PRIVACY
@Composable
fun SecurityPrivacyScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel,
    onSignOut: () -> Unit
) {
    val auditLogs by viewModel.auditLogs.collectAsState()
    var showWipeConfirm by remember { mutableStateOf(false) }

    if (showWipeConfirm) {
        AceConfirmDialog(
            title = "Purge Encrypted Tenant Vault?",
            message = "This permanently deletes all locally encrypted BYOK API keys and OAuth tokens stored for this Google account on this device.",
            confirmLabel = "Wipe Vault",
            onConfirm = {
                showWipeConfirm = false
                viewModel.wipeTenantVault()
            },
            onDismiss = { showWipeConfirm = false }
        )
    }

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 14 • ZERO-TRUST GOVERNANCE",
                    title = "Security, Privacy & Audit Log",
                    subtitle = "Tenant-isolated Firestore rules, hardware-backed Android Keystore encryption, and immutable action history."
                )
            }

            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = SignalEmerald)
                            Text("Account Isolation Active (UID: ${workspace.userId.take(10)}...)", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Secrets are never logged or committed to Firestore. Only masked key suffixes sync to your profile.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showWipeConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("wipe_vault_button")
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Wipe Vault")
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }

            item {
                Text("IMMUTABLE AUDIT TRAIL (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
            }

            items(auditLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(30), key = { it.id }) { log ->
                val sevColor = when (log.severityEnum()) {
                    AuditSeverity.CRITICAL -> MaterialTheme.colorScheme.error
                    AuditSeverity.WARN -> TelemetryAmber
                    AuditSeverity.INFO -> MaterialTheme.colorScheme.primary
                }
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(log.action, style = MaterialTheme.typography.titleMedium)
                            StatusBadge(text = log.severity, color = sevColor)
                        }
                        Text("${log.agentId} • ${log.detail}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

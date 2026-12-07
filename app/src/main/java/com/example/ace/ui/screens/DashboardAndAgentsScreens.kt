package com.example.ace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ace.data.model.AgentId
import com.example.ace.data.model.EngineState
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.WorkflowStatus
import com.example.ace.ui.state.AceViewModel
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TelemetryAmber
import java.util.Locale

// SECTION 1 — HOME DASHBOARD + CENTRAL CONTROL PANEL
@Composable
fun HomeDashboardScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel,
    onNavigateSection: (AceSection) -> Unit
) {
    val workflows by viewModel.workflows.collectAsState()
    val scripts by viewModel.scripts.collectAsState()
    val productions by viewModel.productions.collectAsState()
    val publications by viewModel.publications.collectAsState()
    val integrations by viewModel.integrations.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val engineState = workspace.engineStateEnum()

    var showKillConfirm by remember { mutableStateOf(false) }

    if (showKillConfirm) {
        AceConfirmDialog(
            title = "Trigger Emergency Shutdown?",
            message = "This immediately stops active agent orchestration, cancels WorkManager & exact alarms, and locks autonomous triggers until manually resumed.",
            confirmLabel = "Emergency Stop",
            onConfirm = {
                showKillConfirm = false
                viewModel.emergencyShutdown()
            },
            onDismiss = { showKillConfirm = false }
        )
    }

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 01 • MISSION CONTROL",
                    title = workspace.brandName.ifBlank { "Project ACE Studio" },
                    subtitle = "${workspace.primaryNiche.ifBlank { "General Creator" }} • ${workspace.formatEnum().label} • ${workspace.frequency} @ ${workspace.scheduleTime}"
                )
            }

            // Central Control Panel Card
            item {
                val stateColor = when (engineState) {
                    EngineState.RUNNING -> SignalEmerald
                    EngineState.PAUSED -> TelemetryAmber
                    EngineState.EMERGENCY_SHUTDOWN -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
                AceSectionCard(borderColor = stateColor.copy(alpha = 0.5f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("CENTRAL CONTROL PANEL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("Autonomous Engine: ${engineState.name}", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusBadge(text = if (workspace.killSwitchActive) "KILL SWITCH" else engineState.name, color = stateColor)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (engineState == EngineState.PAUSED) viewModel.resumeEngine()
                                    else viewModel.startEngine()
                                },
                                enabled = !isBusy && engineState != EngineState.RUNNING,
                                colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("control_start_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (engineState == EngineState.PAUSED) "Resume" else "Start")
                            }
                            OutlinedButton(
                                onClick = { viewModel.pauseEngine() },
                                enabled = !isBusy && engineState == EngineState.RUNNING,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("control_pause_button")
                            ) {
                                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Pause")
                            }
                            OutlinedButton(
                                onClick = { viewModel.stopEngine() },
                                enabled = !isBusy && engineState != EngineState.STOPPED,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("control_stop_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Stop")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.runCycleNow() },
                                enabled = !isBusy && !workspace.killSwitchActive,
                                modifier = Modifier.weight(1.4f).minimumInteractiveComponentSize().testTag("run_cycle_now_button")
                            ) {
                                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Run Full 13-Agent Cycle Now")
                            }
                            Button(
                                onClick = { showKillConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("emergency_shutdown_button")
                            ) {
                                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Kill Switch")
                            }
                        }
                    }
                }
            }

            // Telemetry KPI Grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMetricTile(
                        label = "TODAY'S SPEND",
                        value = "$${String.format(Locale.US, "%.2f", workspace.spentTodayUsd)} / $${String.format(Locale.US, "%.2f", workspace.dailyBudgetUsd)}",
                        accent = MaterialTheme.colorScheme.primary,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricTile(
                        label = "CONNECTED APIS",
                        value = "${integrations.count { it.status == "CONNECTED" }} Active",
                        accent = SignalEmerald,
                        icon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryMetricTile(
                        label = "SCRIPTS / MP4S",
                        value = "${scripts.size} Scripts • ${productions.size} MP4s",
                        accent = MaterialTheme.colorScheme.secondary,
                        icon = Icons.Rounded.AutoAwesome,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricTile(
                        label = "PUBLICATIONS",
                        value = "${publications.size} Dispatched",
                        accent = TelemetryAmber,
                        icon = Icons.Rounded.Timeline,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Active & Recent Workflow Runs
            item {
                Text("LIVE PIPELINE RUNS & CHECKPOINTS", style = MaterialTheme.typography.titleMedium)
            }

            if (workflows.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.Timeline,
                        title = "No Autonomous Cycles Executed Yet",
                        message = "Tap 'Run Full 13-Agent Cycle Now' above or wait for your next scheduled ${workspace.scheduleTime} trigger.",
                        actionLabel = "Launch First Research Run",
                        onAction = { onNavigateSection(AceSection.RESEARCH_CENTRE) },
                        actionTestTag = "dashboard_empty_research_button"
                    )
                }
            } else {
                items(workflows.sortedByDescending { it.id }.take(6), key = { it.id }) { run ->
                    val wfStatus = run.statusEnum()
                    val badgeColor = when (wfStatus) {
                        WorkflowStatus.COMPLETED -> SignalEmerald
                        WorkflowStatus.RUNNING -> MaterialTheme.colorScheme.primary
                        WorkflowStatus.PAUSED_APPROVAL, WorkflowStatus.PAUSED_BUDGET -> TelemetryAmber
                        else -> MaterialTheme.colorScheme.error
                    }
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(run.cycleLabel.ifBlank { run.id }, style = MaterialTheme.typography.titleMedium)
                                StatusBadge(text = wfStatus.name, color = badgeColor)
                            }
                            Text(run.phaseName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                            LinearProgressIndicator(
                                progress = { (run.currentPhase.toFloat() / 10f).coerceIn(0.1f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                            if (run.summary.isNotBlank()) {
                                Text(run.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Cost: $${String.format(Locale.US, "%.3f", run.actualCostUsd)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (wfStatus == WorkflowStatus.PAUSED_BUDGET) {
                                    Button(
                                        onClick = { viewModel.resumeWorkflowRun(run.id, bypassBudgetOnce = true) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("override_budget_${run.id}")
                                    ) {
                                        Text("Approve Budget & Resume")
                                    }
                                } else if (wfStatus == WorkflowStatus.PAUSED_APPROVAL || wfStatus == WorkflowStatus.FAILED) {
                                    OutlinedButton(
                                        onClick = { viewModel.resumeWorkflowRun(run.id, bypassBudgetOnce = false) },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("resume_run_${run.id}")
                                    ) {
                                        Text("Resume Phase ${run.currentPhase}")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick 14-Section Directory Jump
            item {
                AceSectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("STUDIO MODULES", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onNavigateSection(AceSection.SCRIPT_STUDIO) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_jump_scripts")
                            ) { Text("Script Studio (${scripts.size})") }
                            OutlinedButton(
                                onClick = { onNavigateSection(AceSection.VIDEO_PRODUCTION) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_jump_production")
                            ) { Text("Production (${productions.size})") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onNavigateSection(AceSection.INTEGRATIONS) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_jump_integrations")
                            ) { Text("BYOK & OAuth Vault") }
                            OutlinedButton(
                                onClick = { onNavigateSection(AceSection.AI_AGENTS) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("quick_jump_agents")
                            ) { Text("13-Agent Monitor") }
                        }
                    }
                }
            }
        }
    }
}

// SECTION 2 — AI AGENTS MONITOR (All 13 Agents + Room Task History)
@Composable
fun AiAgentsScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel
) {
    val workflows by viewModel.workflows.collectAsState()
    val tasks by viewModel.agentTasks.collectAsState()
    val latestRun = workflows.maxByOrNull { it.id }

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 02 • MULTI-AGENT ENGINE",
                    title = "13 Autonomous AI Agents",
                    subtitle = "Live orchestration responsibilities, active phase pointer, and idempotency task history."
                )
            }

            items(AgentId.entries, key = { it.name }) { agent ->
                val isActive = latestRun?.statusEnum() == WorkflowStatus.RUNNING && latestRun.activeAgent == agent.name
                val lastTask = tasks.firstOrNull { it.agentId == agent.name }
                AceSectionCard(
                    borderColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("AGENT ${agent.code} • ${agent.displayName}", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusBadge(
                                text = when {
                                    isActive -> "ACTIVE"
                                    lastTask != null -> lastTask.status
                                    else -> "STANDBY"
                                },
                                color = when {
                                    isActive -> SignalEmerald
                                    lastTask?.status == "COMPLETED" -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(agent.roleSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (lastTask != null) {
                            Text(
                                "Last Task: ${lastTask.taskId} • ${formatTimeMs(lastTask.updatedAtMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

// SECTION 4 — CONTENT CALENDAR
@Composable
fun ContentCalendarScreen(
    workspace: UserWorkspace,
    viewModel: AceViewModel,
    onNavigateSection: (AceSection) -> Unit
) {
    val scripts by viewModel.scripts.collectAsState()
    val publications by viewModel.publications.collectAsState()
    val checkpoints by viewModel.checkpoints.collectAsState()

    CenteredColumnContainer {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    eyebrow = "SECTION 04 • EDITORIAL SCHEDULE",
                    title = "Content Calendar & Cadence",
                    subtitle = "Scheduled cadence: ${workspace.frequency} at ${workspace.scheduleTime} (${workspace.timezone}) • Quota: ${workspace.dailyShortsQuota} Shorts / ${workspace.dailyVideoQuota} Videos"
                )
            }

            item {
                AceSectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("NEXT SCHEDULED WAKE-UP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("${workspace.frequency} @ ${workspace.scheduleTime}", style = MaterialTheme.typography.headlineSmall)
                            Text("Format: ${workspace.formatEnum().label}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = { onNavigateSection(AceSection.AUTOMATION_SETTINGS) },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("calendar_edit_schedule_button")
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Edit Schedule")
                        }
                    }
                }
            }

            item {
                Text("UPCOMING & IN-FLIGHT ITEMS (${scripts.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (scripts.isEmpty() && publications.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Editorial Queue Empty",
                        message = "Draft a script in Script Studio or run an autonomous cycle to populate your calendar.",
                        actionLabel = "Open Script Studio",
                        onAction = { onNavigateSection(AceSection.SCRIPT_STUDIO) },
                        actionTestTag = "calendar_empty_script_button"
                    )
                }
            } else {
                items(scripts, key = { it.id }) { s ->
                    AceSectionCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateSection(AceSection.SCRIPT_STUDIO) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(s.topic, style = MaterialTheme.typography.titleMedium)
                                Text("${s.formatEnum().label} • ${s.estimatedDurationSec}s", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusBadge(
                                text = s.approvalStatus,
                                color = when (s.approvalStatus) {
                                    "APPROVED" -> SignalEmerald
                                    "REJECTED" -> MaterialTheme.colorScheme.error
                                    else -> TelemetryAmber
                                }
                            )
                        }
                    }
                }

                items(checkpoints, key = { it.runId }) { cp ->
                    AceSectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Recovery Checkpoint: ${cp.runId}", style = MaterialTheme.typography.titleMedium)
                            Text("${cp.phaseName} (${cp.status})", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Updated ${formatTimeMs(cp.updatedAtMs)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

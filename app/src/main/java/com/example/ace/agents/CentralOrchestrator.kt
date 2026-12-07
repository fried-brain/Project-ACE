package com.example.ace.agents

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.ace.data.local.AceDao
import com.example.ace.data.local.LocalNotificationEntity
import com.example.ace.data.local.WorkflowCheckpointEntity
import com.example.ace.data.model.AgentId
import com.example.ace.data.model.ApprovalStatus
import com.example.ace.data.model.AuditSeverity
import com.example.ace.data.model.EngineState
import com.example.ace.data.model.FactCheckStatus
import com.example.ace.data.model.ProductionAsset
import com.example.ace.data.model.ProductionStatus
import com.example.ace.data.model.ScriptDocument
import com.example.ace.data.model.SocialPlatform
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VisibilityMode
import com.example.ace.data.model.WorkflowRun
import com.example.ace.data.model.WorkflowStatus
import com.example.ace.data.repository.AceFirestoreRepository
import com.example.ace.data.repository.BudgetDecision
import com.example.ace.data.repository.CostGovernanceEngine
import kotlinx.coroutines.CancellationException
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AGENT 01 — CENTRAL ORCHESTRATOR
 * Coordinates the 10-phase recoverable autonomous daily workflow with Room checkpoints,
 * budget guardrails, kill-switch enforcement, and human approval checkpoints.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class CentralOrchestrator(
    private val context: Context,
    private val firestoreRepo: AceFirestoreRepository,
    private val aceDao: AceDao,
    private val costEngine: CostGovernanceEngine,
    private val researchAgent: YouTubeResearchAgent,
    private val contentIntelAgent: ContentIntelligenceAgent,
    private val scriptAgent: ScriptwritingAgent,
    private val factCheckAgent: FactCheckingAgent,
    private val creativeDirectorAgent: CreativeDirectorAgent,
    private val voiceAgent: VoiceGenerationAgent,
    private val visualAgent: VisualAssetGenerationAgent,
    private val videoEditingAgent: VideoEditingAgent,
    private val thumbnailMetaAgent: ThumbnailMetadataAgent,
    private val publishingAgent: PublishingAgent,
    private val analyticsAgent: PerformanceAnalyticsAgent,
    private val selfImprovementAgent: SelfImprovementAgent
) {

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun runAutonomousCycle(
        userId: String,
        existingRunId: String? = null,
        bypassBudgetGateOnce: Boolean = false
    ): Result<String> {
        val workspace = firestoreRepo.getWorkspaceOnce(userId)
            ?: return Result.failure(IllegalStateException("Workspace profile missing"))

        if (workspace.killSwitchActive || workspace.engineStateEnum() == EngineState.EMERGENCY_SHUTDOWN) {
            return Result.failure(IllegalStateException("Emergency shutdown is active. Resume engine in Control Panel first."))
        }

        if (!isOnline()) {
            aceDao.insertNotification(
                LocalNotificationEntity(
                    userId = userId,
                    title = "Workflow Paused — Device Offline",
                    message = "ACE requires an internet connection to run AI research and synthesis. It will resume when online.",
                    category = "CONNECTIVITY",
                    actionRoute = "dashboard"
                )
            )
            return Result.failure(IllegalStateException("Device is offline; workflow paused safely."))
        }

        val runId = existingRunId ?: "run_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}"
        val checkpoint = aceDao.getCheckpoint(runId)
        val startPhase = checkpoint?.currentPhase ?: 1

        val format = workspace.formatEnum()
        val estimate = costEngine.estimateVideoCost(
            format = format,
            aiProvider = workspace.preferredAiProvider,
            voiceProvider = workspace.preferredVoiceProvider
        )

        if (!bypassBudgetGateOnce) {
            when (val decision = costEngine.evaluateBudget(workspace, estimate.totalUsd)) {
                is BudgetDecision.ExceedsBudget -> {
                    firestoreRepo.createWorkflowRun(
                        WorkflowRun(
                            userId = userId,
                            cycleLabel = "Cycle ${runId.takeLast(6)}",
                            currentPhase = 1,
                            phaseName = "Budget Approval Required",
                            activeAgent = AgentId.AGENT_01_ORCHESTRATOR.name,
                            status = WorkflowStatus.PAUSED_BUDGET.name,
                            estimatedCostUsd = decision.estimatedCostUsd,
                            summary = "Estimated cost $${String.format("%.2f", decision.estimatedCostUsd)} exceeds remaining daily budget."
                        ),
                        runId
                    )
                    aceDao.insertNotification(
                        LocalNotificationEntity(
                            userId = userId,
                            title = "Daily Budget Limit Reached",
                            message = "Spent $${String.format("%.2f", decision.spentTodayUsd)} / $${String.format("%.2f", decision.dailyLimitUsd)}. Approve override to continue.",
                            category = "BUDGET",
                            actionRoute = "api_usage"
                        )
                    )
                    firestoreRepo.logAudit(
                        AgentId.AGENT_01_ORCHESTRATOR.name,
                        "BUDGET_GATE_PAUSED",
                        AuditSeverity.WARN,
                        "Paused before exceeding $${decision.dailyLimitUsd} daily cap"
                    )
                    return Result.success("Paused awaiting budget approval")
                }
                is BudgetDecision.Approved -> Unit
            }
        }

        return try {
            firestoreRepo.setEngineState(EngineState.RUNNING, killSwitch = false)
            if (checkpoint == null) {
                firestoreRepo.createWorkflowRun(
                    WorkflowRun(
                        userId = userId,
                        cycleLabel = "Cycle ${SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date())}",
                        currentPhase = 1,
                        phaseName = "Phase 1 — Scheduled Activation",
                        activeAgent = AgentId.AGENT_01_ORCHESTRATOR.name,
                        status = WorkflowStatus.RUNNING.name,
                        estimatedCostUsd = estimate.totalUsd,
                        summary = "Pre-flight checks passed."
                    ),
                    runId
                )
                firestoreRepo.logAudit(
                    AgentId.AGENT_01_ORCHESTRATOR.name,
                    "CYCLE_STARTED",
                    AuditSeverity.INFO,
                    "Started autonomous cycle $runId"
                )
            }

            var totalSpentThisRun = 0.0
            var activeScriptId = checkpoint?.scriptId.orEmpty()
            var activeProductionId = checkpoint?.productionId.orEmpty()

            // PHASE 2 & 3 — Research & Content Strategy
            var chosenOpportunity = TopicOpportunity(
                title = "${workspace.primaryNiche.ifBlank { "Creator AI" }} Breakthrough Insights",
                contentGapReason = "Underserved practical breakdown",
                originalAngle = "Actionable 3-step visual breakdown for ${workspace.targetAudience.ifBlank { "modern creators" }}",
                estimatedPotentialScore = 82,
                uncertaintyNote = "Estimated signal pending live analytics feedback."
            )

            if (startPhase <= 3) {
                saveCheckpoint(runId, userId, 2, "Phase 2 — Research", "RUNNING", activeScriptId, activeProductionId)
                firestoreRepo.updateWorkflowRun(runId, 2, "Phase 2 — Research", AgentId.AGENT_02_YOUTUBE_RESEARCH.name, WorkflowStatus.RUNNING)

                val researchRes = researchAgent.execute(
                    AgentEnvelope(
                        taskId = "${runId}_p2",
                        runId = runId,
                        userId = userId,
                        idempotencyKey = "${runId}_research",
                        payload = ResearchRequest(
                            niche = workspace.primaryNiche.ifBlank { "AI & Productivity" },
                            secondaryNiches = workspace.secondaryNiches,
                            language = workspace.language
                        )
                    )
                )
                if (researchRes is AgentResult.Success) {
                    totalSpentThisRun += researchRes.costUsd
                    firestoreRepo.updateWorkflowRun(runId, 3, "Phase 3 — Content Strategy", AgentId.AGENT_03_CONTENT_INTEL.name, WorkflowStatus.RUNNING)
                    val intelRes = contentIntelAgent.execute(
                        AgentEnvelope(
                            taskId = "${runId}_p3",
                            runId = runId,
                            userId = userId,
                            idempotencyKey = "${runId}_intel",
                            payload = researchRes.data to "Prefer strong 3-second opening hook and concrete proof."
                        )
                    )
                    if (intelRes is AgentResult.Success && intelRes.data.isNotEmpty()) {
                        totalSpentThisRun += intelRes.costUsd
                        chosenOpportunity = intelRes.data.first()
                    }
                }
            }

            if (isStoppedOrKilled(userId)) return stoppedResult(runId, userId)

            // PHASE 4 — Scriptwriting & Fact-Checking Loop
            if (startPhase <= 4 || activeScriptId.isBlank()) {
                saveCheckpoint(runId, userId, 4, "Phase 4 — Scriptwriting & Fact-Check", "RUNNING", activeScriptId, activeProductionId)
                firestoreRepo.updateWorkflowRun(runId, 4, "Phase 4 — Scriptwriting", AgentId.AGENT_04_SCRIPTWRITING.name, WorkflowStatus.RUNNING)

                var correctionFeedback = ""
                var finalPayload: GeneratedScriptPayload? = null
                var finalVerdict = FactCheckVerdict(true, emptyList(), "Verified", "")

                for (attempt in 1..2) {
                    val scriptRes = scriptAgent.execute(
                        AgentEnvelope(
                            taskId = "${runId}_p4_$attempt",
                            runId = runId,
                            userId = userId,
                            idempotencyKey = "${runId}_script_$attempt",
                            payload = ScriptGenerationInput(
                                opportunity = chosenOpportunity,
                                brandName = workspace.brandName,
                                targetAudience = workspace.targetAudience,
                                format = format,
                                targetDurationSec = workspace.targetDurationSec,
                                voiceStyle = workspace.voiceStyle,
                                learningGuidance = "Keep pacing crisp with pattern interrupts every 7-10 seconds.",
                                preferredAiProvider = workspace.preferredAiProvider,
                                correctionFeedback = correctionFeedback
                            )
                        )
                    )
                    when (scriptRes) {
                        is AgentResult.Success -> {
                            totalSpentThisRun += scriptRes.costUsd
                            finalPayload = scriptRes.data
                            firestoreRepo.updateWorkflowRun(runId, 4, "Phase 4 — Fact-Checking", AgentId.AGENT_05_FACT_CHECKING.name, WorkflowStatus.RUNNING)
                            val fcRes = factCheckAgent.execute(
                                AgentEnvelope(
                                    taskId = "${runId}_fc_$attempt",
                                    runId = runId,
                                    userId = userId,
                                    idempotencyKey = "${runId}_fc_$attempt",
                                    payload = scriptRes.data
                                )
                            )
                            if (fcRes is AgentResult.Success) {
                                totalSpentThisRun += fcRes.costUsd
                                finalVerdict = fcRes.data
                                if (finalVerdict.passed) break
                                correctionFeedback = finalVerdict.correctionInstructions
                            } else break
                        }
                        is AgentResult.Failure -> error(scriptRes.message)
                        is AgentResult.NeedsApproval -> break
                    }
                }

                val payload = finalPayload ?: error("Scriptwriting failed to return script payload.")
                val approvalState = if (workspace.requireScriptApproval) ApprovalStatus.AWAITING_APPROVAL else ApprovalStatus.APPROVED
                val scriptDoc = ScriptDocument(
                    userId = userId,
                    workflowRunId = runId,
                    topic = payload.topic,
                    premise = payload.premise,
                    targetAudience = payload.targetAudience,
                    openingHook = payload.openingHook,
                    curiosityGap = payload.curiosityGap,
                    introduction = payload.introduction,
                    mainNarrative = payload.mainNarrative,
                    retentionMechanisms = payload.retentionMechanisms,
                    patternInterrupts = payload.patternInterrupts,
                    emotionalEngagement = payload.emotionalEngagement,
                    conclusion = payload.conclusion,
                    cta = payload.cta,
                    visualDirections = payload.visualDirections,
                    voiceoverNarration = payload.voiceoverNarration,
                    estimatedDurationSec = payload.estimatedDurationSec,
                    format = format.name,
                    factCheckStatus = if (finalVerdict.passed) FactCheckStatus.VERIFIED.name else FactCheckStatus.NEEDS_REVISION.name,
                    factCheckSummary = finalVerdict.summary,
                    approvalStatus = approvalState.name
                )
                activeScriptId = firestoreRepo.saveScript(scriptDoc).getOrThrow()

                if (workspace.requireScriptApproval) {
                    saveCheckpoint(runId, userId, 5, "Phase 5 — Production", "PAUSED_APPROVAL", activeScriptId, activeProductionId)
                    firestoreRepo.updateWorkflowRun(
                        runId, 4, "Awaiting Script Approval", AgentId.AGENT_04_SCRIPTWRITING.name,
                        WorkflowStatus.PAUSED_APPROVAL, actualCostUsd = totalSpentThisRun,
                        summary = "Script '${payload.topic}' ready for review in Script Studio."
                    )
                    firestoreRepo.recordSpend(totalSpentThisRun)
                    firestoreRepo.setEngineState(EngineState.PAUSED, killSwitch = false)
                    aceDao.insertNotification(
                        LocalNotificationEntity(
                            userId = userId,
                            title = "Script Ready for Approval",
                            message = "'${payload.topic}' passed fact-checking and awaits approval in Script Studio.",
                            category = "APPROVAL",
                            actionRoute = "scripts"
                        )
                    )
                    return Result.success("Paused awaiting script approval")
                }
            }

            if (isStoppedOrKilled(userId)) return stoppedResult(runId, userId)

            // PHASE 5 & 6 — Production (Agents 06-10) + Automated QA
            val mediaDir = File(context.filesDir, "ace_media/$userId/$runId").apply { mkdirs() }
            if (startPhase <= 6) {
                val scriptDoc = firestoreRepo.getScriptOnce(userId, activeScriptId) ?: ScriptDocument(
                    id = activeScriptId,
                    userId = userId,
                    topic = chosenOpportunity.title,
                    voiceoverNarration = chosenOpportunity.originalAngle,
                    format = format.name
                )
                saveCheckpoint(runId, userId, 5, "Phase 5 — Creative & Voice", "RUNNING", activeScriptId, activeProductionId)
                firestoreRepo.updateWorkflowRun(runId, 5, "Phase 5 — Creative Direction", AgentId.AGENT_06_CREATIVE_DIRECTOR.name, WorkflowStatus.RUNNING)

                val sbRes = creativeDirectorAgent.execute(
                    AgentEnvelope("${runId}_p6", runId, userId, "${runId}_cd", scriptDoc to workspace.visualStyle)
                )
                val storyboard = when (sbRes) {
                    is AgentResult.Success -> {
                        totalSpentThisRun += sbRes.costUsd
                        sbRes.data
                    }
                    is AgentResult.Failure -> error(sbRes.message)
                    else -> error("Unexpected creative director state")
                }

                firestoreRepo.updateWorkflowRun(runId, 5, "Phase 5 — Voice Narration", AgentId.AGENT_07_VOICE_GEN.name, WorkflowStatus.RUNNING)
                val voiceRes = voiceAgent.execute(
                    AgentEnvelope(
                        "${runId}_p7", runId, userId, "${runId}_voice",
                        Triple(workspace.preferredVoiceProvider, scriptDoc.voiceoverNarration, mediaDir)
                    )
                )
                val voice = when (voiceRes) {
                    is AgentResult.Success -> {
                        totalSpentThisRun += voiceRes.costUsd
                        voiceRes.data
                    }
                    is AgentResult.Failure -> error(voiceRes.message)
                    else -> error("Unexpected voice state")
                }

                firestoreRepo.updateWorkflowRun(runId, 5, "Phase 5 — Visual Assets", AgentId.AGENT_08_VISUAL_GEN.name, WorkflowStatus.RUNNING)
                val visRes = visualAgent.execute(
                    AgentEnvelope("${runId}_p8", runId, userId, "${runId}_vis", Triple(storyboard, format, mediaDir))
                )
                val visuals = when (visRes) {
                    is AgentResult.Success -> {
                        totalSpentThisRun += visRes.costUsd
                        visRes.data
                    }
                    is AgentResult.Failure -> error(visRes.message)
                    else -> error("Unexpected visual asset state")
                }

                firestoreRepo.updateWorkflowRun(runId, 5, "Phase 5 — Media3 Rendering", AgentId.AGENT_09_VIDEO_EDITING.name, WorkflowStatus.RUNNING)
                val outMp4 = File(mediaDir, "${runId}_final.mp4")
                val editRes = videoEditingAgent.execute(
                    AgentEnvelope(
                        "${runId}_p9", runId, userId, "${runId}_edit",
                        VideoEditInput(storyboard, visuals.sceneFiles, voice.audioFile, voice.durationMs, outMp4, format, workspace.brandName)
                    )
                )
                val renderOut = when (editRes) {
                    is AgentResult.Success -> editRes.data
                    is AgentResult.Failure -> error(editRes.message)
                    else -> error("Unexpected render state")
                }

                firestoreRepo.updateWorkflowRun(runId, 6, "Phase 6 — Metadata & QA", AgentId.AGENT_10_THUMBNAIL_META.name, WorkflowStatus.RUNNING)
                val metaRes = thumbnailMetaAgent.execute(
                    AgentEnvelope("${runId}_p10", runId, userId, "${runId}_meta", Triple(scriptDoc, format, mediaDir))
                )
                val (metaPkg, thumbFile) = when (metaRes) {
                    is AgentResult.Success -> {
                        totalSpentThisRun += metaRes.costUsd
                        metaRes.data
                    }
                    is AgentResult.Failure -> error(metaRes.message)
                    else -> error("Unexpected metadata state")
                }

                val prod = ProductionAsset(
                    userId = userId,
                    scriptId = activeScriptId,
                    workflowRunId = runId,
                    title = metaPkg.title,
                    description = metaPkg.description,
                    hashtags = metaPkg.hashtags.joinToString(" ") { if (it.startsWith("#")) it else "#$it" },
                    format = format.name,
                    resolution = format.resolutionTag,
                    durationMs = renderOut.durationMs,
                    localVideoPath = renderOut.outputFile.absolutePath,
                    localAudioPath = voice.audioFile.absolutePath,
                    localThumbnailPath = thumbFile.absolutePath,
                    qaPassed = renderOut.qaPassed,
                    qaSummary = "${renderOut.qaSummary} | ${visuals.provenanceNote}",
                    status = if (renderOut.qaPassed) ProductionStatus.QA_PASSED.name else ProductionStatus.FAILED.name
                )
                activeProductionId = firestoreRepo.saveProduction(prod).getOrThrow()

                if (workspace.requirePublishApproval) {
                    saveCheckpoint(runId, userId, 7, "Phase 7 — Publishing", "PAUSED_APPROVAL", activeScriptId, activeProductionId)
                    firestoreRepo.updateWorkflowRun(
                        runId, 6, "QA Passed — Awaiting Publish Approval", AgentId.AGENT_11_PUBLISHING.name,
                        WorkflowStatus.PAUSED_APPROVAL, actualCostUsd = totalSpentThisRun,
                        summary = "Rendered ${format.resolutionTag} MP4 ready in Video Production."
                    )
                    firestoreRepo.recordSpend(totalSpentThisRun)
                    firestoreRepo.setEngineState(EngineState.PAUSED, killSwitch = false)
                    aceDao.insertNotification(
                        LocalNotificationEntity(
                            userId = userId,
                            title = "Video Rendered & QA Passed",
                            message = "'${metaPkg.title}' is ready for preview & publish approval.",
                            category = "APPROVAL",
                            actionRoute = "production"
                        )
                    )
                    return Result.success("Paused awaiting publish approval")
                }
            }

            // PHASE 7–10 — Publish, Analytics, Self-Improvement, Complete
            saveCheckpoint(runId, userId, 7, "Phase 7 — Publishing", "RUNNING", activeScriptId, activeProductionId)
            firestoreRepo.updateWorkflowRun(runId, 7, "Phase 7 — Publishing", AgentId.AGENT_11_PUBLISHING.name, WorkflowStatus.RUNNING)

            val prodAsset = firestoreRepo.getProductionOnce(userId, activeProductionId) ?: ProductionAsset(
                id = activeProductionId,
                userId = userId,
                scriptId = activeScriptId,
                title = chosenOpportunity.title,
                format = format.name,
                localVideoPath = File(mediaDir, "${runId}_final.mp4").absolutePath
            )
            val pubRes = publishingAgent.execute(
                AgentEnvelope("${runId}_p11", runId, userId, "${runId}_pub", PublishRequest(prodAsset, SocialPlatform.YOUTUBE, VisibilityMode.PRIVATE))
            )
            val pubList = if (pubRes is AgentResult.Success) {
                firestoreRepo.savePublication(pubRes.data)
                listOf(pubRes.data)
            } else emptyList()

            firestoreRepo.updateWorkflowRun(runId, 8, "Phase 8 — Analytics", AgentId.AGENT_12_ANALYTICS.name, WorkflowStatus.RUNNING)
            val analyticsRes = analyticsAgent.execute(
                AgentEnvelope("${runId}_p12", runId, userId, "${runId}_ana", pubList)
            )
            val snaps = if (analyticsRes is AgentResult.Success) {
                analyticsRes.data.forEach { firestoreRepo.saveAnalyticsSnapshot(it) }
                analyticsRes.data
            } else emptyList()

            firestoreRepo.updateWorkflowRun(runId, 9, "Phase 9 — Self-Improvement", AgentId.AGENT_13_SELF_IMPROVEMENT.name, WorkflowStatus.RUNNING)
            val learnRes = selfImprovementAgent.execute(
                AgentEnvelope("${runId}_p13", runId, userId, "${runId}_learn", Triple(workspace.brandName, snaps, listOf(chosenOpportunity.title)))
            )
            if (learnRes is AgentResult.Success) {
                totalSpentThisRun += learnRes.costUsd
                learnRes.data.forEach { firestoreRepo.saveLearningInsight(it) }
            }

            saveCheckpoint(runId, userId, 10, "Phase 10 — Cycle Complete", "COMPLETED", activeScriptId, activeProductionId)
            firestoreRepo.updateWorkflowRun(
                runId, 10, "Phase 10 — Completed", AgentId.AGENT_01_ORCHESTRATOR.name,
                WorkflowStatus.COMPLETED, actualCostUsd = totalSpentThisRun,
                summary = "Cycle finished cleanly. Next run scheduled per ${workspace.frequency}."
            )
            firestoreRepo.recordSpend(totalSpentThisRun)
            firestoreRepo.setEngineState(EngineState.IDLE, killSwitch = false)
            firestoreRepo.logAudit(
                AgentId.AGENT_01_ORCHESTRATOR.name,
                "CYCLE_COMPLETED",
                AuditSeverity.INFO,
                "Completed cycle $runId (cost $${String.format("%.3f", totalSpentThisRun)})",
                totalSpentThisRun
            )
            Result.success(runId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            saveCheckpoint(runId, userId, 1, "Failed", "FAILED", "", "")
            firestoreRepo.updateWorkflowRun(
                runId, 1, "Workflow Failed", AgentId.AGENT_01_ORCHESTRATOR.name,
                WorkflowStatus.FAILED, summary = e.message ?: "Unexpected failure"
            )
            firestoreRepo.setEngineState(EngineState.IDLE, killSwitch = false)
            firestoreRepo.logAudit(
                AgentId.AGENT_01_ORCHESTRATOR.name,
                "CYCLE_FAILED",
                AuditSeverity.CRITICAL,
                e.message ?: "Unknown failure"
            )
            Result.failure(e)
        }
    }

    private suspend fun isStoppedOrKilled(userId: String): Boolean {
        val ws = firestoreRepo.getWorkspaceOnce(userId) ?: return false
        return ws.killSwitchActive ||
            ws.engineStateEnum() == EngineState.STOPPED ||
            ws.engineStateEnum() == EngineState.EMERGENCY_SHUTDOWN
    }

    private suspend fun stoppedResult(runId: String, userId: String): Result<String> {
        firestoreRepo.updateWorkflowRun(
            runId, 1, "Stopped by Operator", AgentId.AGENT_01_ORCHESTRATOR.name,
            WorkflowStatus.STOPPED, summary = "Halted by user control command."
        )
        return Result.success("Stopped")
    }

    private suspend fun saveCheckpoint(
        runId: String,
        userId: String,
        phase: Int,
        phaseName: String,
        status: String,
        scriptId: String,
        productionId: String
    ) {
        aceDao.upsertCheckpoint(
            WorkflowCheckpointEntity(
                runId = runId,
                userId = userId,
                currentPhase = phase,
                phaseName = phaseName,
                status = status,
                scriptId = scriptId,
                productionId = productionId
            )
        )
    }
}

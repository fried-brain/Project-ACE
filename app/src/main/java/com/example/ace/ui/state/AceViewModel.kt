package com.example.ace.ui.state

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ace.agents.AgentEnvelope
import com.example.ace.agents.AgentResult
import com.example.ace.agents.GeneratedScriptPayload
import com.example.ace.agents.PublishRequest
import com.example.ace.agents.ResearchReport
import com.example.ace.agents.ResearchRequest
import com.example.ace.agents.ScriptGenerationInput
import com.example.ace.agents.TopicOpportunity
import com.example.ace.agents.VideoEditInput
import com.example.ace.core.UiState
import com.example.ace.data.local.AgentTaskEntity
import com.example.ace.data.local.KeystoreVault
import com.example.ace.data.local.LocalNotificationEntity
import com.example.ace.data.local.RenderJobEntity
import com.example.ace.data.local.WorkflowCheckpointEntity
import com.example.ace.data.model.AgentId
import com.example.ace.data.model.AnalyticsSnapshot
import com.example.ace.data.model.ApprovalStatus
import com.example.ace.data.model.AuditLogEntry
import com.example.ace.data.model.AuditSeverity
import com.example.ace.data.model.EngineState
import com.example.ace.data.model.FactCheckStatus
import com.example.ace.data.model.IntegrationCategory
import com.example.ace.data.model.IntegrationRecord
import com.example.ace.data.model.IntegrationStatus
import com.example.ace.data.model.LearningInsight
import com.example.ace.data.model.ProductionAsset
import com.example.ace.data.model.ProductionStatus
import com.example.ace.data.model.PublicationRecord
import com.example.ace.data.model.ScheduleFrequency
import com.example.ace.data.model.ScriptDocument
import com.example.ace.data.model.SocialPlatform
import com.example.ace.data.model.UserWorkspace
import com.example.ace.data.model.VideoFormat
import com.example.ace.data.model.VisibilityMode
import com.example.ace.data.model.WorkflowRun
import com.example.ace.data.model.WorkflowStatus
import com.example.ace.di.AceContainer
import com.example.ace.scheduler.AceScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ProviderCatalogItem(
    val providerId: String,
    val providerName: String,
    val category: IntegrationCategory,
    val capabilities: String,
    val requiresSecret: Boolean,
    val vaultKey: String?,
    val secondaryVaultKey: String? = null,
    val secondaryLabel: String? = null,
    val hint: String
)

class AceViewModel(
    private val appContext: Context,
    private val container: AceContainer,
    val currentUserId: String
) : ViewModel() {

    private val repo = container.firestoreRepo
    private val dao = container.aceDao
    private val vault = container.vault

    private var initializedAttempted = false

    val workspaceState: StateFlow<UiState<UserWorkspace?>> =
        repo.observeWorkspace(currentUserId)
            .onEach { ws ->
                if (ws == null && !initializedAttempted) {
                    initializedAttempted = true
                    val brand = Firebase.auth.currentUser?.displayName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "$it Studio" } ?: "ACE Creator Studio"
                    repo.ensureWorkspaceInitialized(brand)
                }
            }
            .map<UserWorkspace?, UiState<UserWorkspace?>> { UiState.Success(it) }
            .catch { err ->
                if (err is CancellationException) throw err
                val msg = unwrapError(err)
                emit(UiState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val integrations: StateFlow<List<IntegrationRecord>> = safeListState(repo.observeIntegrations(currentUserId))
    val workflows: StateFlow<List<WorkflowRun>> = safeListState(repo.observeWorkflows(currentUserId))
    val scripts: StateFlow<List<ScriptDocument>> = safeListState(repo.observeScripts(currentUserId))
    val productions: StateFlow<List<ProductionAsset>> = safeListState(repo.observeProductions(currentUserId))
    val publications: StateFlow<List<PublicationRecord>> = safeListState(repo.observePublications(currentUserId))
    val analytics: StateFlow<List<AnalyticsSnapshot>> = safeListState(repo.observeAnalytics(currentUserId))
    val learningInsights: StateFlow<List<LearningInsight>> = safeListState(repo.observeLearningInsights(currentUserId))
    val auditLogs: StateFlow<List<AuditLogEntry>> = safeListState(repo.observeAuditLogs(currentUserId))

    val checkpoints: StateFlow<List<WorkflowCheckpointEntity>> =
        dao.observeCheckpoints(currentUserId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val agentTasks: StateFlow<List<AgentTaskEntity>> =
        dao.observeAgentTasks(currentUserId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val renderJobs: StateFlow<List<RenderJobEntity>> =
        dao.observeRenderJobs(currentUserId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val localNotifications: StateFlow<List<LocalNotificationEntity>> =
        dao.observeNotifications(currentUserId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _researchReport = MutableStateFlow<ResearchReport?>(null)
    val researchReport: StateFlow<ResearchReport?> = _researchReport.asStateFlow()

    private val _opportunities = MutableStateFlow<List<TopicOpportunity>>(emptyList())
    val opportunities: StateFlow<List<TopicOpportunity>> = _opportunities.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyLabel = MutableStateFlow("")
    val busyLabel: StateFlow<String> = _busyLabel.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val providerCatalog: List<ProviderCatalogItem> = listOf(
        ProviderCatalogItem(
            providerId = "firebase_ai_logic",
            providerName = "Firebase AI Logic (Gemini)",
            category = IntegrationCategory.AI,
            capabilities = "LLM Research, Scriptwriting, Fact-Check & Scene Art (Included)",
            requiresSecret = false,
            vaultKey = null,
            hint = "Zero-key App Check verified Gemini synthesis"
        ),
        ProviderCatalogItem(
            providerId = "gemini_byok",
            providerName = "Google Gemini API (BYOK)",
            category = IntegrationCategory.AI,
            capabilities = "Customer-billed Gemini REST API",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_GEMINI_BYOK,
            hint = "AIza... customer API key"
        ),
        ProviderCatalogItem(
            providerId = "openai",
            providerName = "OpenAI API (BYOK)",
            category = IntegrationCategory.AI,
            capabilities = "GPT-4o-mini Scripts + OpenAI TTS Voice",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_OPENAI,
            hint = "sk-... customer secret key"
        ),
        ProviderCatalogItem(
            providerId = "anthropic",
            providerName = "Anthropic Claude (BYOK)",
            category = IntegrationCategory.AI,
            capabilities = "Claude Haiku Retention Scripting",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_ANTHROPIC,
            hint = "sk-ant-... customer API key"
        ),
        ProviderCatalogItem(
            providerId = "elevenlabs",
            providerName = "ElevenLabs Voice (BYOK)",
            category = IntegrationCategory.VOICE,
            capabilities = "Studio Neural Voiceover Narration",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_ELEVENLABS,
            hint = "xi-api-key customer secret"
        ),
        ProviderCatalogItem(
            providerId = "youtube",
            providerName = "YouTube Data & Upload API",
            category = IntegrationCategory.SOCIAL,
            capabilities = "Niche Research, Resumable MP4 Upload & Analytics",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_YOUTUBE_API_KEY,
            secondaryVaultKey = KeystoreVault.KEY_YOUTUBE_OAUTH_TOKEN,
            secondaryLabel = "YouTube OAuth Access Token (optional for upload)",
            hint = "AIza... YouTube Data API v3 Key"
        ),
        ProviderCatalogItem(
            providerId = "instagram",
            providerName = "Meta Instagram Reels Graph API",
            category = IntegrationCategory.SOCIAL,
            capabilities = "Reels publishing (requires HTTPS Staging URL)",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_META_IG_TOKEN,
            secondaryVaultKey = KeystoreVault.KEY_META_IG_USER_ID,
            secondaryLabel = "Instagram Business User ID",
            hint = "EAAB... Meta Graph Access Token"
        ),
        ProviderCatalogItem(
            providerId = "tiktok",
            providerName = "TikTok Content Posting API",
            category = IntegrationCategory.SOCIAL,
            capabilities = "PULL_FROM_URL posting (requires HTTPS Staging URL)",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_TIKTOK_OAUTH_TOKEN,
            hint = "act.... TikTok OAuth Bearer Token"
        ),
        ProviderCatalogItem(
            providerId = "staging_bucket",
            providerName = "Customer HTTPS Staging Endpoint",
            category = IntegrationCategory.STAGING,
            capabilities = "Public HTTPS pull host required by Meta & TikTok APIs",
            requiresSecret = true,
            vaultKey = KeystoreVault.KEY_STAGING_UPLOAD_URL,
            hint = "https://your-bucket.example.com/ace"
        )
    )

    private fun <T> safeListState(flow: Flow<List<T>>): StateFlow<List<T>> =
        flow.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun unwrapError(err: Throwable): String {
        val fs = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return fs?.localizedMessage ?: err.localizedMessage ?: "Unexpected error"
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun completeOnboarding(
        brandName: String,
        brandDescription: String,
        targetAudience: String,
        country: String,
        language: String,
        timezone: String,
        primaryNiche: String,
        secondaryNiches: String,
        format: VideoFormat,
        targetDurationSec: Long,
        voiceStyle: String,
        visualStyle: String,
        subtitleStyle: String,
        aiProvider: String,
        voiceProvider: String,
        scheduleTime: String,
        frequency: ScheduleFrequency,
        dailyVideoQuota: Long,
        dailyShortsQuota: Long,
        dailyBudgetUsd: Double,
        requireScriptApproval: Boolean,
        requirePublishApproval: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Activating ACE Studio..."
            val fields = mapOf(
                "brandName" to brandName.trim().ifBlank { "ACE Creator Studio" },
                "brandDescription" to brandDescription.trim(),
                "targetAudience" to targetAudience.trim(),
                "country" to country.trim().ifBlank { "US" },
                "language" to language.trim().ifBlank { "English" },
                "timezone" to timezone.trim().ifBlank { "UTC" },
                "primaryNiche" to primaryNiche.trim(),
                "secondaryNiches" to secondaryNiches.trim(),
                "preferredFormat" to format.name,
                "targetDurationSec" to targetDurationSec.coerceIn(15L, 3600L),
                "voiceStyle" to voiceStyle.trim(),
                "visualStyle" to visualStyle.trim(),
                "subtitleStyle" to subtitleStyle.trim(),
                "preferredAiProvider" to aiProvider,
                "preferredVoiceProvider" to voiceProvider,
                "scheduleTime" to scheduleTime.trim().ifBlank { "07:00" },
                "frequency" to frequency.name,
                "dailyVideoQuota" to dailyVideoQuota.coerceIn(0L, 10L),
                "dailyShortsQuota" to dailyShortsQuota.coerceIn(0L, 20L),
                "dailyBudgetUsd" to dailyBudgetUsd.coerceIn(0.5, 5000.0),
                "requireScriptApproval" to requireScriptApproval,
                "requirePublishApproval" to requirePublishApproval,
                "onboardingComplete" to true,
                "engineState" to if (frequency == ScheduleFrequency.MANUAL) EngineState.IDLE.name else EngineState.RUNNING.name,
                "killSwitchActive" to false
            )
            val res = repo.updateWorkspaceFields(fields)
            if (res.isSuccess) {
                AceScheduler.scheduleRecurringCycle(appContext, currentUserId, frequency, scheduleTime)
                repo.logAudit(
                    AgentId.AGENT_01_ORCHESTRATOR.name,
                    "ONBOARDING_COMPLETED",
                    AuditSeverity.INFO,
                    "Studio configured for niche '${primaryNiche.trim()}' (${frequency.name} @ $scheduleTime)"
                )
                _statusMessage.value = "ACE Mission Control activated and schedule armed."
            } else {
                _statusMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save onboarding settings"
            }
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    // --- Central Control Panel ---

    fun startEngine() = updateEngine(EngineState.RUNNING, killSwitch = false, armScheduler = true, msg = "Autonomous engine armed and running.")
    fun pauseEngine() = updateEngine(EngineState.PAUSED, killSwitch = false, armScheduler = false, msg = "Autonomous engine paused safely.")
    fun resumeEngine() = updateEngine(EngineState.RUNNING, killSwitch = false, armScheduler = true, msg = "Autonomous engine resumed.")
    fun stopEngine() = updateEngine(EngineState.STOPPED, killSwitch = false, armScheduler = false, cancelWork = true, msg = "Autonomous engine stopped.")

    fun emergencyShutdown() {
        viewModelScope.launch {
            AceScheduler.cancelAllWork(appContext, currentUserId)
            repo.setEngineState(EngineState.EMERGENCY_SHUTDOWN, killSwitch = true)
            repo.logAudit(
                AgentId.AGENT_01_ORCHESTRATOR.name,
                "EMERGENCY_SHUTDOWN",
                AuditSeverity.CRITICAL,
                "Operator triggered global kill switch; all scheduled WorkManager & AlarmManager jobs halted."
            )
            _statusMessage.value = "EMERGENCY SHUTDOWN ACTIVE: All background automation halted."
        }
    }

    private fun updateEngine(
        state: EngineState,
        killSwitch: Boolean,
        armScheduler: Boolean = false,
        cancelWork: Boolean = false,
        msg: String
    ) {
        viewModelScope.launch {
            val ws = (workspaceState.value as? UiState.Success)?.data
            repo.setEngineState(state, killSwitch)
            if (cancelWork) AceScheduler.cancelAllWork(appContext, currentUserId)
            if (armScheduler && ws != null) {
                AceScheduler.scheduleRecurringCycle(appContext, currentUserId, ws.frequencyEnum(), ws.scheduleTime)
            }
            repo.logAudit(AgentId.AGENT_01_ORCHESTRATOR.name, "ENGINE_${state.name}", AuditSeverity.INFO, msg)
            _statusMessage.value = msg
        }
    }

    fun runCycleNow() {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Running 13-Agent Autonomous Cycle..."
            val res = container.orchestrator.runAutonomousCycle(currentUserId)
            _statusMessage.value = res.fold(
                onSuccess = { outcome -> "Cycle result: $outcome" },
                onFailure = { err -> "Cycle halted: ${err.localizedMessage}" }
            )
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    fun resumeWorkflowRun(runId: String, bypassBudgetOnce: Boolean = false) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Resuming workflow $runId..."
            val res = container.orchestrator.runAutonomousCycle(
                userId = currentUserId,
                existingRunId = runId,
                bypassBudgetGateOnce = bypassBudgetOnce
            )
            _statusMessage.value = res.fold(
                onSuccess = { "Workflow resumed: $it" },
                onFailure = { "Resume failed: ${it.localizedMessage}" }
            )
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    // --- Research Centre (Agents 02 & 03) ---

    fun runNicheResearch(queryOverride: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Agent 02 & 03 analyzing niche..."
            val ws = (workspaceState.value as? UiState.Success)?.data
            val niche = queryOverride.trim().ifBlank { ws?.primaryNiche.orEmpty().ifBlank { "AI & Creator Economy" } }
            val runId = "research_${System.currentTimeMillis()}"
            val rRes = container.researchAgent.execute(
                AgentEnvelope(
                    taskId = "${runId}_r",
                    runId = runId,
                    userId = currentUserId,
                    idempotencyKey = runId,
                    payload = ResearchRequest(niche, ws?.secondaryNiches.orEmpty(), ws?.language.orEmpty())
                )
            )
            when (rRes) {
                is AgentResult.Success -> {
                    _researchReport.value = rRes.data
                    if (rRes.costUsd > 0.0) repo.recordSpend(rRes.costUsd)
                    val mem = learningInsights.value.take(3).joinToString("; ") { it.recommendedAction }
                    val cRes = container.contentIntelAgent.execute(
                        AgentEnvelope("${runId}_c", runId, currentUserId, "${runId}_c", rRes.data to mem)
                    )
                    if (cRes is AgentResult.Success) {
                        _opportunities.value = cRes.data
                        if (cRes.costUsd > 0.0) repo.recordSpend(cRes.costUsd)
                    }
                    repo.logAudit(AgentId.AGENT_02_YOUTUBE_RESEARCH.name, "RESEARCH_RUN", AuditSeverity.INFO, rRes.summary, rRes.costUsd)
                    _statusMessage.value = rRes.summary
                }
                is AgentResult.Failure -> _statusMessage.value = rRes.message
                is AgentResult.NeedsApproval -> _statusMessage.value = rRes.reason
            }
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    // --- Script Studio (Agents 04 & 05) ---

    fun generateSingleScript(topicTitle: String, originalAngle: String, format: VideoFormat) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Agent 04 drafting & Agent 05 fact-checking..."
            val ws = (workspaceState.value as? UiState.Success)?.data ?: UserWorkspace(userId = currentUserId)
            val runId = "script_${System.currentTimeMillis()}"
            val opp = TopicOpportunity(
                title = topicTitle.trim().ifBlank { "${ws.primaryNiche.ifBlank { "Creator" }} Deep Dive" },
                contentGapReason = "Operator-requested creative angle",
                originalAngle = originalAngle.trim().ifBlank { "Clear, actionable step-by-step breakdown" },
                estimatedPotentialScore = 85,
                uncertaintyNote = "Manual studio topic"
            )
            val sRes = container.scriptAgent.execute(
                AgentEnvelope(
                    taskId = "${runId}_s",
                    runId = runId,
                    userId = currentUserId,
                    idempotencyKey = runId,
                    payload = ScriptGenerationInput(
                        opportunity = opp,
                        brandName = ws.brandName,
                        targetAudience = ws.targetAudience,
                        format = format,
                        targetDurationSec = ws.targetDurationSec,
                        voiceStyle = ws.voiceStyle,
                        learningGuidance = learningInsights.value.firstOrNull()?.recommendedAction.orEmpty(),
                        preferredAiProvider = ws.preferredAiProvider
                    )
                )
            )
            when (sRes) {
                is AgentResult.Success -> {
                    val p: GeneratedScriptPayload = sRes.data
                    val fcRes = container.factCheckAgent.execute(
                        AgentEnvelope("${runId}_fc", runId, currentUserId, "${runId}_fc", p)
                    )
                    val verdict = (fcRes as? AgentResult.Success)?.data
                    val doc = ScriptDocument(
                        userId = currentUserId,
                        workflowRunId = runId,
                        topic = p.topic,
                        premise = p.premise,
                        targetAudience = p.targetAudience,
                        openingHook = p.openingHook,
                        curiosityGap = p.curiosityGap,
                        introduction = p.introduction,
                        mainNarrative = p.mainNarrative,
                        retentionMechanisms = p.retentionMechanisms,
                        patternInterrupts = p.patternInterrupts,
                        emotionalEngagement = p.emotionalEngagement,
                        conclusion = p.conclusion,
                        cta = p.cta,
                        visualDirections = p.visualDirections,
                        voiceoverNarration = p.voiceoverNarration,
                        estimatedDurationSec = p.estimatedDurationSec,
                        format = format.name,
                        factCheckStatus = if (verdict?.passed != false) FactCheckStatus.VERIFIED.name else FactCheckStatus.NEEDS_REVISION.name,
                        factCheckSummary = verdict?.summary ?: "Verified",
                        approvalStatus = if (ws.requireScriptApproval) ApprovalStatus.AWAITING_APPROVAL.name else ApprovalStatus.APPROVED.name
                    )
                    repo.saveScript(doc)
                    val totalCost = sRes.costUsd + ((fcRes as? AgentResult.Success)?.costUsd ?: 0.0)
                    if (totalCost > 0.0) repo.recordSpend(totalCost)
                    repo.logAudit(AgentId.AGENT_04_SCRIPTWRITING.name, "SCRIPT_DRAFTED", AuditSeverity.INFO, "Drafted '${doc.topic}'", totalCost)
                    _statusMessage.value = "Script '${doc.topic}' drafted and audited."
                }
                is AgentResult.Failure -> _statusMessage.value = sRes.message
                is AgentResult.NeedsApproval -> _statusMessage.value = sRes.reason
            }
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    fun approveScript(script: ScriptDocument) {
        viewModelScope.launch {
            repo.updateScriptReview(
                script.id,
                script.factCheckEnum(),
                script.factCheckSummary,
                ApprovalStatus.APPROVED
            )
            repo.logAudit(AgentId.AGENT_04_SCRIPTWRITING.name, "SCRIPT_APPROVED", AuditSeverity.INFO, "Approved '${script.topic}'")
            _statusMessage.value = "Approved '${script.topic}'. Ready for Video Production."
        }
    }

    fun rejectScript(script: ScriptDocument) {
        viewModelScope.launch {
            repo.updateScriptReview(
                script.id,
                FactCheckStatus.NEEDS_REVISION,
                script.factCheckSummary,
                ApprovalStatus.REJECTED
            )
            repo.logAudit(AgentId.AGENT_04_SCRIPTWRITING.name, "SCRIPT_REJECTED", AuditSeverity.WARN, "Rejected '${script.topic}'")
            _statusMessage.value = "Marked '${script.topic}' as Rejected."
        }
    }

    // --- Video Production (Agents 06-10 + Photo Picker + Media3 Transformer) ---

    fun renderProductionForScript(script: ScriptDocument, customPhotoUris: List<Uri> = emptyList()) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Rendering MP4 via Media3 Transformer..."
            val ws = (workspaceState.value as? UiState.Success)?.data ?: UserWorkspace(userId = currentUserId)
            val format = script.formatEnum()
            val jobKey = "prod_${System.currentTimeMillis()}"
            val mediaDir = File(appContext.filesDir, "ace_media/$currentUserId/$jobKey").apply { mkdirs() }

            dao.upsertRenderJob(
                RenderJobEntity(
                    jobId = jobKey,
                    userId = currentUserId,
                    productionId = script.id,
                    format = format.name,
                    resolution = format.resolutionTag,
                    outputPath = "",
                    status = "RENDERING",
                    progressPercent = 15
                )
            )

            try {
                val sbRes = container.creativeDirectorAgent.execute(
                    AgentEnvelope("${jobKey}_cd", jobKey, currentUserId, "${jobKey}_cd", script to ws.visualStyle)
                )
                val storyboard = (sbRes as? AgentResult.Success)?.data
                    ?: error((sbRes as? AgentResult.Failure)?.message ?: "Creative Director failed")

                val voiceRes = container.voiceAgent.execute(
                    AgentEnvelope(
                        "${jobKey}_v", jobKey, currentUserId, "${jobKey}_v",
                        Triple(ws.preferredVoiceProvider, script.voiceoverNarration.ifBlank { script.openingHook }, mediaDir)
                    )
                )
                val voice = (voiceRes as? AgentResult.Success)?.data
                    ?: error((voiceRes as? AgentResult.Failure)?.message ?: "Voice generation failed")

                val importedUserFiles = if (customPhotoUris.isNotEmpty()) {
                    importCustomPhotos(customPhotoUris, mediaDir, format)
                } else emptyList()

                val sceneFiles: List<File>
                val provenance: String
                var costUsd = (sbRes.costUsd) + (voiceRes.costUsd)

                if (importedUserFiles.isNotEmpty()) {
                    sceneFiles = importedUserFiles
                    provenance = "Operator Photo Picker media (${importedUserFiles.size} frames)"
                } else {
                    val visRes = container.visualAgent.execute(
                        AgentEnvelope("${jobKey}_vis", jobKey, currentUserId, "${jobKey}_vis", Triple(storyboard, format, mediaDir))
                    )
                    val bundle = (visRes as? AgentResult.Success)?.data
                        ?: error((visRes as? AgentResult.Failure)?.message ?: "Visual generation failed")
                    sceneFiles = bundle.sceneFiles
                    provenance = bundle.provenanceNote
                    costUsd += visRes.costUsd
                }

                val outMp4 = File(mediaDir, "${jobKey}_final.mp4")
                val editRes = container.videoEditingAgent.execute(
                    AgentEnvelope(
                        "${jobKey}_edit", jobKey, currentUserId, "${jobKey}_edit",
                        VideoEditInput(storyboard, sceneFiles, voice.audioFile, voice.durationMs, outMp4, format, ws.brandName)
                    )
                )
                val renderOut = (editRes as? AgentResult.Success)?.data
                    ?: error((editRes as? AgentResult.Failure)?.message ?: "Media3 render failed")

                val metaRes = container.thumbnailMetaAgent.execute(
                    AgentEnvelope("${jobKey}_meta", jobKey, currentUserId, "${jobKey}_meta", Triple(script, format, mediaDir))
                )
                val (metaPkg, thumbFile) = (metaRes as? AgentResult.Success)?.data
                    ?: error((metaRes as? AgentResult.Failure)?.message ?: "Metadata failed")
                costUsd += metaRes.costUsd

                val asset = ProductionAsset(
                    userId = currentUserId,
                    scriptId = script.id,
                    workflowRunId = jobKey,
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
                    qaSummary = "${renderOut.qaSummary} | $provenance",
                    status = if (renderOut.qaPassed) ProductionStatus.QA_PASSED.name else ProductionStatus.FAILED.name
                )
                val prodId = repo.saveProduction(asset).getOrThrow()
                dao.upsertRenderJob(
                    RenderJobEntity(
                        jobId = jobKey,
                        userId = currentUserId,
                        productionId = prodId,
                        format = format.name,
                        resolution = format.resolutionTag,
                        outputPath = renderOut.outputFile.absolutePath,
                        status = if (renderOut.qaPassed) "QA_PASSED" else "FAILED",
                        progressPercent = 100
                    )
                )
                if (costUsd > 0.0) repo.recordSpend(costUsd)
                repo.logAudit(AgentId.AGENT_09_VIDEO_EDITING.name, "MP4_RENDERED", AuditSeverity.INFO, "Rendered '${asset.title}' (${format.resolutionTag})", costUsd)
                _statusMessage.value = "Rendered ${format.resolutionTag} MP4: ${asset.title}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dao.upsertRenderJob(
                    RenderJobEntity(
                        jobId = jobKey,
                        userId = currentUserId,
                        productionId = script.id,
                        format = format.name,
                        resolution = format.resolutionTag,
                        outputPath = "",
                        status = "FAILED",
                        progressPercent = 0,
                        errorDetail = e.localizedMessage ?: "Render error"
                    )
                )
                _statusMessage.value = "Production failed: ${e.localizedMessage}"
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    private suspend fun importCustomPhotos(uris: List<Uri>, mediaDir: File, format: VideoFormat): List<File> =
        withContext(Dispatchers.IO) {
            uris.mapIndexedNotNull { idx, uri ->
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        val decoded = BitmapFactory.decodeStream(input) ?: return@runCatching null
                        val scaled = Bitmap.createScaledBitmap(decoded, format.width, format.height, true)
                        if (scaled != decoded) decoded.recycle()
                        val out = File(mediaDir, "user_media_$idx.png")
                        FileOutputStream(out).use { fos ->
                            scaled.compress(Bitmap.CompressFormat.PNG, 92, fos)
                        }
                        scaled.recycle()
                        out
                    }
                }.getOrNull()
            }
        }

    // --- Publishing & Analytics & Learning (Agents 11, 12, 13) ---

    fun publishProduction(prod: ProductionAsset, platform: SocialPlatform, visibility: VisibilityMode) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Publishing to ${platform.name}..."
            val runId = "pub_${System.currentTimeMillis()}"
            val res = container.publishingAgent.execute(
                AgentEnvelope(runId, runId, currentUserId, "${prod.id}_${platform.name}", PublishRequest(prod, platform, visibility))
            )
            when (res) {
                is AgentResult.Success -> {
                    repo.savePublication(res.data)
                    repo.logAudit(AgentId.AGENT_11_PUBLISHING.name, "PUBLISH_${res.data.status}", AuditSeverity.INFO, res.summary)
                    _statusMessage.value = res.summary
                }
                is AgentResult.Failure -> _statusMessage.value = res.message
                is AgentResult.NeedsApproval -> _statusMessage.value = res.reason
            }
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    fun shareExportProduction(prod: ProductionAsset) {
        val file = File(prod.localVideoPath)
        if (!file.exists()) {
            _statusMessage.value = "Local MP4 not found; re-render in Video Production first."
            return
        }
        val caption = "${prod.title}\n\n${prod.description}\n\n${prod.hashtags}"
        container.socialClient.launchManualShareWorkflow(file, caption)
    }

    fun syncAnalytics() {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Agent 12 syncing YouTube Analytics..."
            val res = container.analyticsAgent.execute(
                AgentEnvelope("ana_${System.currentTimeMillis()}", "manual_ana", currentUserId, "ana_${System.currentTimeMillis()}", publications.value)
            )
            when (res) {
                is AgentResult.Success -> {
                    res.data.forEach { repo.saveAnalyticsSnapshot(it) }
                    repo.logAudit(AgentId.AGENT_12_ANALYTICS.name, "ANALYTICS_SYNC", AuditSeverity.INFO, res.summary)
                    _statusMessage.value = res.summary
                }
                is AgentResult.Failure -> _statusMessage.value = res.message
                is AgentResult.NeedsApproval -> _statusMessage.value = res.reason
            }
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    fun runSelfImprovement() {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Agent 13 evaluating learning experiments..."
            val ws = (workspaceState.value as? UiState.Success)?.data
            val channelKey = ws?.brandName?.ifBlank { "default_channel" } ?: "default_channel"
            val recentTopics = scripts.value.take(5).map { it.topic }
            val res = container.selfImprovementAgent.execute(
                AgentEnvelope(
                    "learn_${System.currentTimeMillis()}",
                    "manual_learn",
                    currentUserId,
                    "learn_${System.currentTimeMillis()}",
                    Triple(channelKey, analytics.value, recentTopics)
                )
            )
            when (res) {
                is AgentResult.Success -> {
                    res.data.forEach { repo.saveLearningInsight(it) }
                    if (res.costUsd > 0.0) repo.recordSpend(res.costUsd)
                    repo.logAudit(AgentId.AGENT_13_SELF_IMPROVEMENT.name, "LEARNING_SYNTHESIS", AuditSeverity.INFO, res.summary, res.costUsd)
                    _statusMessage.value = res.summary
                }
                is AgentResult.Failure -> _statusMessage.value = res.message
                is AgentResult.NeedsApproval -> _statusMessage.value = res.reason
            }
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    // --- Integrations & Credentials (BYOK + Live Tests) ---

    fun saveAndTestIntegration(
        item: ProviderCatalogItem,
        primarySecret: String,
        secondarySecret: String,
        dailyLimitUsd: Double
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Encrypting & verifying ${item.providerName}..."
            if (item.vaultKey != null && primarySecret.isNotBlank()) {
                vault.saveSecret(currentUserId, item.vaultKey, primarySecret)
            }
            if (item.secondaryVaultKey != null && secondarySecret.isNotBlank()) {
                vault.saveSecret(currentUserId, item.secondaryVaultKey, secondarySecret)
            }

            val testResult: Result<String> = when (item.providerId) {
                "firebase_ai_logic", "gemini_byok", "openai", "anthropic" ->
                    container.aiRouter.testConnection(currentUserId, item.providerId)
                "elevenlabs" -> container.voiceClient.testElevenLabs(currentUserId)
                "youtube" -> container.youTubeClient.testConnection(currentUserId)
                else -> {
                    val savedPrimary = item.vaultKey?.let { vault.getSecret(currentUserId, it) }.orEmpty()
                    if (savedPrimary.isNotBlank()) Result.success("Encrypted & stored in Android Keystore")
                    else Result.failure(IllegalStateException("Provide a valid token or HTTPS URL first"))
                }
            }

            val savedSecret = item.vaultKey?.let { vault.getSecret(currentUserId, it) }.orEmpty()
            val masked = if (item.requiresSecret) vault.maskSecret(savedSecret) else "App Check Verified"
            val record = IntegrationRecord(
                userId = currentUserId,
                providerId = item.providerId,
                providerName = item.providerName,
                category = item.category.name,
                status = if (testResult.isSuccess) IntegrationStatus.CONNECTED.name else IntegrationStatus.ERROR.name,
                maskedSuffix = masked,
                capabilities = item.capabilities,
                dailyLimitUsd = dailyLimitUsd.coerceAtLeast(0.0),
                lastTestMessage = testResult.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Verification failed" })
            )
            repo.upsertIntegration(record)
            repo.logAudit(
                AgentId.AGENT_01_ORCHESTRATOR.name,
                "INTEGRATION_TEST_${item.providerId.uppercase()}",
                if (testResult.isSuccess) AuditSeverity.INFO else AuditSeverity.WARN,
                record.lastTestMessage
            )
            _statusMessage.value = "${item.providerName}: ${record.lastTestMessage}"
            _isBusy.value = false
            _busyLabel.value = ""
        }
    }

    fun revokeIntegration(item: ProviderCatalogItem) {
        viewModelScope.launch {
            item.vaultKey?.let { vault.revokeSecret(currentUserId, it) }
            item.secondaryVaultKey?.let { vault.revokeSecret(currentUserId, it) }
            repo.upsertIntegration(
                IntegrationRecord(
                    userId = currentUserId,
                    providerId = item.providerId,
                    providerName = item.providerName,
                    category = item.category.name,
                    status = IntegrationStatus.DISCONNECTED.name,
                    maskedSuffix = "",
                    capabilities = item.capabilities,
                    lastTestMessage = "Revoked by operator"
                )
            )
            repo.logAudit(AgentId.AGENT_01_ORCHESTRATOR.name, "INTEGRATION_REVOKED", AuditSeverity.WARN, "Revoked ${item.providerName}")
            _statusMessage.value = "Revoked and wiped credentials for ${item.providerName}."
        }
    }

    // --- Automation Settings, Notifications, Privacy ---

    fun updateAutomationSettings(
        scheduleTime: String,
        frequency: ScheduleFrequency,
        dailyVideoQuota: Long,
        dailyShortsQuota: Long,
        dailyBudgetUsd: Double,
        requireScriptApproval: Boolean,
        requirePublishApproval: Boolean,
        preferredAiProvider: String,
        preferredVoiceProvider: String
    ) {
        viewModelScope.launch {
            repo.updateWorkspaceFields(
                mapOf(
                    "scheduleTime" to scheduleTime.trim().ifBlank { "07:00" },
                    "frequency" to frequency.name,
                    "dailyVideoQuota" to dailyVideoQuota.coerceIn(0L, 10L),
                    "dailyShortsQuota" to dailyShortsQuota.coerceIn(0L, 20L),
                    "dailyBudgetUsd" to dailyBudgetUsd.coerceIn(0.5, 5000.0),
                    "requireScriptApproval" to requireScriptApproval,
                    "requirePublishApproval" to requirePublishApproval,
                    "preferredAiProvider" to preferredAiProvider,
                    "preferredVoiceProvider" to preferredVoiceProvider
                )
            )
            AceScheduler.scheduleRecurringCycle(appContext, currentUserId, frequency, scheduleTime)
            repo.logAudit(AgentId.AGENT_01_ORCHESTRATOR.name, "SETTINGS_UPDATED", AuditSeverity.INFO, "Updated schedule ($frequency @ $scheduleTime) and budget ($dailyBudgetUsd)")
            _statusMessage.value = "Automation schedule and governance guardrails saved."
        }
    }

    fun canScheduleExactAlarms(): Boolean = AceScheduler.canScheduleExactAlarms(appContext)

    fun exactAlarmSettingsIntent(): android.content.Intent =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            android.content.Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${appContext.packageName}")
            }
        } else {
            android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${appContext.packageName}")
            }
        }

    fun acknowledgeNotification(id: Long) {
        viewModelScope.launch { dao.acknowledgeNotification(id) }
    }

    fun wipeTenantVault() {
        viewModelScope.launch {
            vault.clearTenantSecrets(currentUserId)
            integrations.value.forEach { rec ->
                repo.upsertIntegration(
                    rec.copy(
                        status = IntegrationStatus.DISCONNECTED.name,
                        maskedSuffix = "",
                        lastTestMessage = "Wiped via Privacy Vault Purge"
                    )
                )
            }
            repo.logAudit(AgentId.AGENT_01_ORCHESTRATOR.name, "VAULT_WIPED", AuditSeverity.CRITICAL, "Operator purged Android Keystore tenant credentials.")
            _statusMessage.value = "All local encrypted secrets purged for this account."
        }
    }
}

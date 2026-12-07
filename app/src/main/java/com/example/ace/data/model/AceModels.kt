package com.example.ace.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VideoFormat(val label: String, val width: Int, val height: Int) {
    YOUTUBE_SHORTS("YouTube Shorts (9:16)", 1080, 1920),
    YOUTUBE_LANDSCAPE("YouTube Landscape (16:9)", 1920, 1080),
    INSTAGRAM_REELS("Instagram Reels (9:16)", 1080, 1920),
    SQUARE_SOCIAL("Square Social (1:1)", 1080, 1080);

    val resolutionTag: String get() = "${width}x${height}"
}

enum class ScheduleFrequency { DAILY, WEEKLY, MANUAL }
enum class EngineState { IDLE, RUNNING, PAUSED, STOPPED, EMERGENCY_SHUTDOWN }
enum class IntegrationCategory { AI, VOICE, IMAGE, SOCIAL, STAGING }
enum class IntegrationStatus { CONNECTED, DISCONNECTED, ERROR, TESTING }
enum class WorkflowStatus { RUNNING, PAUSED_BUDGET, PAUSED_APPROVAL, PAUSED_USER, COMPLETED, FAILED, STOPPED }
enum class FactCheckStatus { PENDING, VERIFIED, NEEDS_REVISION }
enum class ApprovalStatus { DRAFT, AWAITING_APPROVAL, APPROVED, REJECTED }
enum class ProductionStatus { QUEUED, VOICE_READY, VISUALS_READY, RENDERING, QA_PASSED, FAILED }
enum class SocialPlatform { YOUTUBE, INSTAGRAM, TIKTOK, FACEBOOK }
enum class VisibilityMode { PUBLIC, UNLISTED, PRIVATE, DRAFT }
enum class PublicationStatus { SCHEDULED, UPLOADING, PUBLISHED, MANUAL_EXPORT_READY, FAILED }
enum class LearningCategory { HOOK, DURATION, SCHEDULE, THUMBNAIL, TOPIC }
enum class ExperimentStatus { OBSERVING, VALIDATED, REJECTED }
enum class AuditSeverity { INFO, WARN, CRITICAL }

enum class AgentId(
    val code: String,
    val displayName: String,
    val roleSummary: String
) {
    AGENT_01_ORCHESTRATOR("01", "Central Orchestrator", "Coordinates workflows, dependencies, budget gates, and recovery."),
    AGENT_02_YOUTUBE_RESEARCH("02", "YouTube Research Agent", "Discovers niche videos, view velocity, and engagement ratios."),
    AGENT_03_CONTENT_INTEL("03", "Content Intelligence Agent", "Identifies content gaps and original topic opportunities."),
    AGENT_04_SCRIPTWRITING("04", "Scriptwriting Agent", "Writes 14-part retention-optimized scripts for Shorts & long-form."),
    AGENT_05_FACT_CHECKING("05", "Fact-Checking Agent", "Audits claims, dates, and citations before production."),
    AGENT_06_CREATIVE_DIRECTOR("06", "Creative Director Agent", "Produces scene breakdowns, camera movement, and sound design."),
    AGENT_07_VOICE_GEN("07", "Voice Generation Agent", "Generates consistent, emotion-matched voiceover narration."),
    AGENT_08_VISUAL_GEN("08", "Visual Asset Agent", "Creates scenes, backgrounds, and thumbnails with provenance."),
    AGENT_09_VIDEO_EDITING("09", "Video Editing Agent", "Assembles multi-format MP4 exports via Media3 Transformer."),
    AGENT_10_THUMBNAIL_META("10", "Thumbnail & Metadata Agent", "Crafts titles, descriptions, tags, hashtags, and thumbnails."),
    AGENT_11_PUBLISHING("11", "Publishing Agent", "Uploads via official APIs with duplicate prevention or Share export."),
    AGENT_12_ANALYTICS("12", "Performance Analytics Agent", "Measures views, watch time, retention, and age-adjusted benchmarks."),
    AGENT_13_SELF_IMPROVEMENT("13", "Self-Improvement Agent", "Runs isolated channel experiments to optimize hooks and timing.")
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default

@Keep
@IgnoreExtraProperties
data class UserWorkspace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val brandName: String = "My Creator Studio",
    val brandDescription: String = "",
    val targetAudience: String = "",
    val country: String = "US",
    val language: String = "English",
    val timezone: String = "UTC",
    val primaryNiche: String = "",
    val secondaryNiches: String = "",
    val preferredFormat: String = VideoFormat.YOUTUBE_SHORTS.name,
    val targetDurationSec: Long = 45L,
    val voiceStyle: String = "Crisp Documentary Narrator",
    val visualStyle: String = "High-Contrast Cinematic Neon",
    val subtitleStyle: String = "Bold Dynamic Word-Highlight",
    val scheduleTime: String = "07:00",
    val frequency: String = ScheduleFrequency.DAILY.name,
    val dailyVideoQuota: Long = 0L,
    val dailyShortsQuota: Long = 1L,
    val dailyBudgetUsd: Double = 5.0,
    val spentTodayUsd: Double = 0.0,
    val monthlySpentUsd: Double = 0.0,
    val requireScriptApproval: Boolean = true,
    val requirePublishApproval: Boolean = true,
    val onboardingComplete: Boolean = false,
    val engineState: String = EngineState.IDLE.name,
    val killSwitchActive: Boolean = false,
    val preferredAiProvider: String = "FIREBASE_AI_LOGIC",
    val preferredVoiceProvider: String = "ON_DEVICE_TTS",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formatEnum(): VideoFormat = safeEnum(preferredFormat, VideoFormat.YOUTUBE_SHORTS)
    fun frequencyEnum(): ScheduleFrequency = safeEnum(frequency, ScheduleFrequency.DAILY)
    fun engineStateEnum(): EngineState = safeEnum(engineState, EngineState.IDLE)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "brandName" to brandName.ifBlank { "My Creator Studio" }.take(120),
        "brandDescription" to brandDescription.take(1000),
        "targetAudience" to targetAudience.take(500),
        "country" to country.take(64),
        "language" to language.take(64),
        "timezone" to timezone.take(80),
        "primaryNiche" to primaryNiche.take(160),
        "secondaryNiches" to secondaryNiches.take(400),
        "preferredFormat" to formatEnum().name,
        "targetDurationSec" to targetDurationSec.coerceIn(10L, 7200L),
        "voiceStyle" to voiceStyle.take(200),
        "visualStyle" to visualStyle.take(200),
        "subtitleStyle" to subtitleStyle.take(200),
        "scheduleTime" to scheduleTime.take(16),
        "frequency" to frequencyEnum().name,
        "dailyVideoQuota" to dailyVideoQuota.coerceIn(0L, 50L),
        "dailyShortsQuota" to dailyShortsQuota.coerceIn(0L, 100L),
        "dailyBudgetUsd" to dailyBudgetUsd.coerceIn(0.0, 10000.0),
        "spentTodayUsd" to spentTodayUsd.coerceAtLeast(0.0),
        "monthlySpentUsd" to monthlySpentUsd.coerceAtLeast(0.0),
        "requireScriptApproval" to requireScriptApproval,
        "requirePublishApproval" to requirePublishApproval,
        "onboardingComplete" to onboardingComplete,
        "engineState" to engineStateEnum().name,
        "killSwitchActive" to killSwitchActive,
        "preferredAiProvider" to preferredAiProvider.take(80),
        "preferredVoiceProvider" to preferredVoiceProvider.take(80),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class IntegrationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val category: String = IntegrationCategory.AI.name,
    val status: String = IntegrationStatus.DISCONNECTED.name,
    val maskedSuffix: String = "",
    val capabilities: String = "",
    val dailyLimitUsd: Double = 5.0,
    val spentTodayUsd: Double = 0.0,
    val lastTestMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): IntegrationCategory = safeEnum(category, IntegrationCategory.AI)
    fun statusEnum(): IntegrationStatus = safeEnum(status, IntegrationStatus.DISCONNECTED)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "providerId" to providerId.take(80),
        "providerName" to providerName.take(100),
        "category" to categoryEnum().name,
        "status" to statusEnum().name,
        "maskedSuffix" to maskedSuffix.take(32),
        "capabilities" to capabilities.take(400),
        "dailyLimitUsd" to dailyLimitUsd.coerceAtLeast(0.0),
        "spentTodayUsd" to spentTodayUsd.coerceAtLeast(0.0),
        "lastTestMessage" to lastTestMessage.take(400),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class WorkflowRun(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cycleLabel: String = "",
    val currentPhase: Long = 1L,
    val phaseName: String = "Scheduled Activation",
    val activeAgent: String = AgentId.AGENT_01_ORCHESTRATOR.name,
    val status: String = WorkflowStatus.RUNNING.name,
    val estimatedCostUsd: Double = 0.0,
    val actualCostUsd: Double = 0.0,
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): WorkflowStatus = safeEnum(status, WorkflowStatus.RUNNING)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "cycleLabel" to cycleLabel.take(120),
        "currentPhase" to currentPhase.coerceIn(1L, 10L),
        "phaseName" to phaseName.take(120),
        "activeAgent" to activeAgent.take(100),
        "status" to statusEnum().name,
        "estimatedCostUsd" to estimatedCostUsd.coerceAtLeast(0.0),
        "actualCostUsd" to actualCostUsd.coerceAtLeast(0.0),
        "summary" to summary.take(2000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ScriptDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workflowRunId: String = "",
    val topic: String = "",
    val premise: String = "",
    val targetAudience: String = "",
    val openingHook: String = "",
    val curiosityGap: String = "",
    val introduction: String = "",
    val mainNarrative: String = "",
    val retentionMechanisms: String = "",
    val patternInterrupts: String = "",
    val emotionalEngagement: String = "",
    val conclusion: String = "",
    val cta: String = "",
    val visualDirections: String = "",
    val voiceoverNarration: String = "",
    val estimatedDurationSec: Long = 45L,
    val format: String = VideoFormat.YOUTUBE_SHORTS.name,
    val factCheckStatus: String = FactCheckStatus.PENDING.name,
    val factCheckSummary: String = "",
    val approvalStatus: String = ApprovalStatus.DRAFT.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formatEnum(): VideoFormat = safeEnum(format, VideoFormat.YOUTUBE_SHORTS)
    fun factCheckEnum(): FactCheckStatus = safeEnum(factCheckStatus, FactCheckStatus.PENDING)
    fun approvalEnum(): ApprovalStatus = safeEnum(approvalStatus, ApprovalStatus.DRAFT)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "workflowRunId" to workflowRunId.take(128),
        "topic" to topic.ifBlank { "Untitled Topic" }.take(240),
        "premise" to premise.take(1000),
        "targetAudience" to targetAudience.take(400),
        "openingHook" to openingHook.take(1000),
        "curiosityGap" to curiosityGap.take(1000),
        "introduction" to introduction.take(4000),
        "mainNarrative" to mainNarrative.take(30000),
        "retentionMechanisms" to retentionMechanisms.take(2000),
        "patternInterrupts" to patternInterrupts.take(2000),
        "emotionalEngagement" to emotionalEngagement.take(2000),
        "conclusion" to conclusion.take(3000),
        "cta" to cta.take(1000),
        "visualDirections" to visualDirections.take(10000),
        "voiceoverNarration" to voiceoverNarration.take(40000),
        "estimatedDurationSec" to estimatedDurationSec.coerceIn(5L, 7200L),
        "format" to formatEnum().name,
        "factCheckStatus" to factCheckEnum().name,
        "factCheckSummary" to factCheckSummary.take(4000),
        "approvalStatus" to approvalEnum().name,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ProductionAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val scriptId: String = "",
    val workflowRunId: String = "",
    val title: String = "",
    val description: String = "",
    val hashtags: String = "",
    val format: String = VideoFormat.YOUTUBE_SHORTS.name,
    val resolution: String = "1080x1920",
    val durationMs: Long = 0L,
    val localVideoPath: String = "",
    val localAudioPath: String = "",
    val localThumbnailPath: String = "",
    val qaPassed: Boolean = false,
    val qaSummary: String = "",
    val status: String = ProductionStatus.QUEUED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formatEnum(): VideoFormat = safeEnum(format, VideoFormat.YOUTUBE_SHORTS)
    fun statusEnum(): ProductionStatus = safeEnum(status, ProductionStatus.QUEUED)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "scriptId" to scriptId.take(128),
        "workflowRunId" to workflowRunId.take(128),
        "title" to title.ifBlank { "ACE Production" }.take(200),
        "description" to description.take(5000),
        "hashtags" to hashtags.take(1000),
        "format" to formatEnum().name,
        "resolution" to resolution.take(32),
        "durationMs" to durationMs.coerceIn(0L, 14400000L),
        "localVideoPath" to localVideoPath.take(500),
        "localAudioPath" to localAudioPath.take(500),
        "localThumbnailPath" to localThumbnailPath.take(500),
        "qaPassed" to qaPassed,
        "qaSummary" to qaSummary.take(2000),
        "status" to statusEnum().name,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class PublicationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productionId: String = "",
    val platform: String = SocialPlatform.YOUTUBE.name,
    val format: String = VideoFormat.YOUTUBE_SHORTS.name,
    val title: String = "",
    val publishedUrl: String = "",
    val platformVideoId: String = "",
    val visibility: String = VisibilityMode.PRIVATE.name,
    val idempotencyKey: String = "",
    val status: String = PublicationStatus.SCHEDULED.name,
    val errorDetail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun platformEnum(): SocialPlatform = safeEnum(platform, SocialPlatform.YOUTUBE)
    fun visibilityEnum(): VisibilityMode = safeEnum(visibility, VisibilityMode.PRIVATE)
    fun statusEnum(): PublicationStatus = safeEnum(status, PublicationStatus.SCHEDULED)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "productionId" to productionId.take(128),
        "platform" to platformEnum().name,
        "format" to format.take(64),
        "title" to title.ifBlank { "Untitled Video" }.take(200),
        "publishedUrl" to publishedUrl.take(500),
        "platformVideoId" to platformVideoId.take(160),
        "visibility" to visibilityEnum().name,
        "idempotencyKey" to idempotencyKey.take(128),
        "status" to statusEnum().name,
        "errorDetail" to errorDetail.take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AnalyticsSnapshot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val publicationId: String = "",
    val platform: String = SocialPlatform.YOUTUBE.name,
    val title: String = "",
    val views: Long = 0L,
    val watchTimeMinutes: Double = 0.0,
    val avgViewDurationSec: Double = 0.0,
    val retentionPercent: Double = 0.0,
    val ctrPercent: Double = 0.0,
    val likes: Long = 0L,
    val comments: Long = 0L,
    val shares: Long = 0L,
    val subscribersGained: Long = 0L,
    val videoAgeHours: Long = 0L,
    val benchmarkDeltaPercent: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "publicationId" to publicationId.take(128),
        "platform" to platform.take(40),
        "title" to title.take(200),
        "views" to views.coerceAtLeast(0L),
        "watchTimeMinutes" to watchTimeMinutes.coerceAtLeast(0.0),
        "avgViewDurationSec" to avgViewDurationSec.coerceAtLeast(0.0),
        "retentionPercent" to retentionPercent.coerceAtLeast(0.0),
        "ctrPercent" to ctrPercent.coerceAtLeast(0.0),
        "likes" to likes.coerceAtLeast(0L),
        "comments" to comments.coerceAtLeast(0L),
        "shares" to shares.coerceAtLeast(0L),
        "subscribersGained" to subscribersGained.coerceAtLeast(0L),
        "videoAgeHours" to videoAgeHours.coerceAtLeast(0L),
        "benchmarkDeltaPercent" to benchmarkDeltaPercent,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class LearningInsight(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelKey: String = "default_channel",
    val category: String = LearningCategory.HOOK.name,
    val hypothesis: String = "",
    val evidenceSummary: String = "",
    val confidenceScore: Double = 0.5,
    val experimentStatus: String = ExperimentStatus.OBSERVING.name,
    val recommendedAction: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): LearningCategory = safeEnum(category, LearningCategory.HOOK)
    fun experimentEnum(): ExperimentStatus = safeEnum(experimentStatus, ExperimentStatus.OBSERVING)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "channelKey" to channelKey.ifBlank { "default_channel" }.take(128),
        "category" to categoryEnum().name,
        "hypothesis" to hypothesis.take(1000),
        "evidenceSummary" to evidenceSummary.take(2000),
        "confidenceScore" to confidenceScore.coerceIn(0.0, 1.0),
        "experimentStatus" to experimentEnum().name,
        "recommendedAction" to recommendedAction.take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val agentId: String = AgentId.AGENT_01_ORCHESTRATOR.name,
    val action: String = "",
    val severity: String = AuditSeverity.INFO.name,
    val detail: String = "",
    val costUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun severityEnum(): AuditSeverity = safeEnum(severity, AuditSeverity.INFO)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "agentId" to agentId.take(80),
        "action" to action.take(160),
        "severity" to severityEnum().name,
        "detail" to detail.take(2000),
        "costUsd" to costUsd.coerceAtLeast(0.0),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

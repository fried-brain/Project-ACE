package com.example.ace.agents

import com.example.ace.data.model.AgentId
import com.example.ace.data.model.VideoFormat
import com.example.ace.data.remote.YouTubeVideoMetric

data class AgentEnvelope<T>(
    val taskId: String,
    val runId: String,
    val userId: String,
    val idempotencyKey: String,
    val payload: T
)

sealed interface AgentResult<out T> {
    data class Success<T>(
        val data: T,
        val summary: String,
        val costUsd: Double = 0.0,
        val providerUsed: String = "System"
    ) : AgentResult<T>

    data class NeedsApproval(
        val reason: String,
        val itemId: String
    ) : AgentResult<Nothing>

    data class Failure(
        val message: String,
        val retryable: Boolean = false
    ) : AgentResult<Nothing>
}

interface AceAgent<I, O> {
    val id: AgentId
    suspend fun execute(envelope: AgentEnvelope<I>): AgentResult<O>
}

data class ResearchRequest(
    val niche: String,
    val secondaryNiches: String,
    val language: String
)

data class ResearchReport(
    val niche: String,
    val videos: List<YouTubeVideoMetric>,
    val emergingTopics: List<String>,
    val topFormatPattern: String,
    val hasMeasuredApiMetrics: Boolean,
    val disclaimer: String
)

data class TopicOpportunity(
    val title: String,
    val contentGapReason: String,
    val originalAngle: String,
    val estimatedPotentialScore: Int,
    val uncertaintyNote: String
)

data class ScriptGenerationInput(
    val opportunity: TopicOpportunity,
    val brandName: String,
    val targetAudience: String,
    val format: VideoFormat,
    val targetDurationSec: Long,
    val voiceStyle: String,
    val learningGuidance: String,
    val preferredAiProvider: String,
    val correctionFeedback: String = ""
)

data class GeneratedScriptPayload(
    val topic: String,
    val premise: String,
    val targetAudience: String,
    val openingHook: String,
    val curiosityGap: String,
    val introduction: String,
    val mainNarrative: String,
    val retentionMechanisms: String,
    val patternInterrupts: String,
    val emotionalEngagement: String,
    val conclusion: String,
    val cta: String,
    val visualDirections: String,
    val voiceoverNarration: String,
    val estimatedDurationSec: Long
)

data class FactCheckVerdict(
    val passed: Boolean,
    val flaggedClaims: List<String>,
    val summary: String,
    val correctionInstructions: String
)

data class StoryboardScene(
    val sceneNumber: Int,
    val captionLine: String,
    val visualPrompt: String,
    val cameraDirection: String,
    val durationSec: Long
)

data class StoryboardPlan(
    val scriptId: String,
    val scenes: List<StoryboardScene>,
    val soundDesignNote: String
)

data class MetadataPackage(
    val title: String,
    val description: String,
    val hashtags: List<String>,
    val tags: List<String>,
    val thumbnailPrompt: String
)

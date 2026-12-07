package com.example.ace.agents

import com.example.ace.data.local.AceDao
import com.example.ace.data.local.AgentTaskEntity
import com.example.ace.data.model.AgentId
import com.example.ace.data.model.AnalyticsSnapshot
import com.example.ace.data.model.ExperimentStatus
import com.example.ace.data.model.LearningCategory
import com.example.ace.data.model.LearningInsight
import com.example.ace.data.model.ProductionAsset
import com.example.ace.data.model.PublicationRecord
import com.example.ace.data.model.PublicationStatus
import com.example.ace.data.model.SocialPlatform
import com.example.ace.data.model.VisibilityMode
import com.example.ace.data.remote.AiProviderRouter
import com.example.ace.data.remote.SocialPublishingClient
import com.example.ace.data.remote.YouTubeApiClient
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class PublishRequest(
    val production: ProductionAsset,
    val platform: SocialPlatform,
    val visibility: VisibilityMode
)

/**
 * AGENT 11 — PUBLISHING AGENT
 * Enforces deterministic idempotency locks to prevent duplicate publications on retries.
 */
class PublishingAgent(
    private val youTubeApiClient: YouTubeApiClient,
    private val socialPublishingClient: SocialPublishingClient,
    private val aceDao: AceDao
) : AceAgent<PublishRequest, PublicationRecord> {

    override val id = AgentId.AGENT_11_PUBLISHING

    override suspend fun execute(envelope: AgentEnvelope<PublishRequest>): AgentResult<PublicationRecord> {
        val req = envelope.payload
        val idempotencyKey = sha256("${envelope.userId}_${req.production.id}_${req.platform.name}")

        // Duplicate prevention guard
        val existingTask = aceDao.findCompletedByIdempotency(idempotencyKey)
        if (existingTask != null) {
            return AgentResult.Failure("Duplicate publication prevented (already uploaded with key $idempotencyKey)")
        }

        val videoFile = File(req.production.localVideoPath)
        if (!videoFile.exists()) {
            return AgentResult.Failure("Rendered video file not found at ${req.production.localVideoPath}")
        }

        val caption = "${req.production.title}\n\n${req.production.description}\n\n${req.production.hashtags}"

        val outcomeRecord: PublicationRecord = when (req.platform) {
            SocialPlatform.YOUTUBE -> {
                val uploadRes = youTubeApiClient.uploadVideoResumable(
                    userId = envelope.userId,
                    videoFile = videoFile,
                    title = req.production.title,
                    description = "${req.production.description}\n\n${req.production.hashtags}",
                    tags = req.production.hashtags.split(" ").map { it.removePrefix("#") }.filter { it.isNotBlank() },
                    visibility = req.visibility
                )
                uploadRes.fold(
                    onSuccess = { yt ->
                        aceDao.upsertTask(
                            AgentTaskEntity(
                                taskId = envelope.taskId,
                                runId = envelope.runId,
                                userId = envelope.userId,
                                agentId = id.name,
                                status = "COMPLETED",
                                idempotencyKey = idempotencyKey
                            )
                        )
                        PublicationRecord(
                            userId = envelope.userId,
                            productionId = req.production.id,
                            platform = SocialPlatform.YOUTUBE.name,
                            format = req.production.format,
                            title = req.production.title,
                            publishedUrl = yt.watchUrl,
                            platformVideoId = yt.videoId,
                            visibility = req.visibility.name,
                            idempotencyKey = idempotencyKey,
                            status = PublicationStatus.PUBLISHED.name
                        )
                    },
                    onFailure = { err ->
                        // Fall back cleanly to manual export ready so user can Share Sheet publish
                        PublicationRecord(
                            userId = envelope.userId,
                            productionId = req.production.id,
                            platform = SocialPlatform.YOUTUBE.name,
                            format = req.production.format,
                            title = req.production.title,
                            visibility = req.visibility.name,
                            idempotencyKey = idempotencyKey,
                            status = PublicationStatus.MANUAL_EXPORT_READY.name,
                            errorDetail = err.message ?: "YouTube OAuth not connected; ready for manual export."
                        )
                    }
                )
            }
            SocialPlatform.INSTAGRAM -> {
                val igRes = socialPublishingClient.publishInstagramReel(envelope.userId, videoFile, caption)
                igRes.fold(
                    onSuccess = { out ->
                        aceDao.upsertTask(
                            AgentTaskEntity(
                                taskId = envelope.taskId,
                                runId = envelope.runId,
                                userId = envelope.userId,
                                agentId = id.name,
                                status = "COMPLETED",
                                idempotencyKey = idempotencyKey
                            )
                        )
                        PublicationRecord(
                            userId = envelope.userId,
                            productionId = req.production.id,
                            platform = SocialPlatform.INSTAGRAM.name,
                            format = req.production.format,
                            title = req.production.title,
                            publishedUrl = out.publishedUrl,
                            platformVideoId = out.platformPostId,
                            visibility = req.visibility.name,
                            idempotencyKey = idempotencyKey,
                            status = PublicationStatus.PUBLISHED.name
                        )
                    },
                    onFailure = { err ->
                        PublicationRecord(
                            userId = envelope.userId,
                            productionId = req.production.id,
                            platform = SocialPlatform.INSTAGRAM.name,
                            format = req.production.format,
                            title = req.production.title,
                            visibility = req.visibility.name,
                            idempotencyKey = idempotencyKey,
                            status = PublicationStatus.MANUAL_EXPORT_READY.name,
                            errorDetail = err.message ?: "Use Share Sheet export to post to Instagram Reels."
                        )
                    }
                )
            }
            SocialPlatform.TIKTOK -> {
                val ttRes = socialPublishingClient.publishTikTokVideo(envelope.userId, videoFile, caption)
                ttRes.fold(
                    onSuccess = { out ->
                        aceDao.upsertTask(
                            AgentTaskEntity(
                                taskId = envelope.taskId,
                                runId = envelope.runId,
                                userId = envelope.userId,
                                agentId = id.name,
                                status = "COMPLETED",
                                idempotencyKey = idempotencyKey
                            )
                        )
                        PublicationRecord(
                            userId = envelope.userId,
                            productionId = req.production.id,
                            platform = SocialPlatform.TIKTOK.name,
                            format = req.production.format,
                            title = req.production.title,
                            platformVideoId = out.platformPostId,
                            visibility = req.visibility.name,
                            idempotencyKey = idempotencyKey,
                            status = PublicationStatus.PUBLISHED.name
                        )
                    },
                    onFailure = { err ->
                        PublicationRecord(
                            userId = envelope.userId,
                            productionId = req.production.id,
                            platform = SocialPlatform.TIKTOK.name,
                            format = req.production.format,
                            title = req.production.title,
                            visibility = req.visibility.name,
                            idempotencyKey = idempotencyKey,
                            status = PublicationStatus.MANUAL_EXPORT_READY.name,
                            errorDetail = err.message ?: "Use Share Sheet export to post to TikTok."
                        )
                    }
                )
            }
            SocialPlatform.FACEBOOK -> {
                PublicationRecord(
                    userId = envelope.userId,
                    productionId = req.production.id,
                    platform = SocialPlatform.FACEBOOK.name,
                    format = req.production.format,
                    title = req.production.title,
                    visibility = req.visibility.name,
                    idempotencyKey = idempotencyKey,
                    status = PublicationStatus.MANUAL_EXPORT_READY.name,
                    errorDetail = "Ready for Android Share Sheet / Meta Business Suite manual publish."
                )
            }
        }

        val summary = if (outcomeRecord.status == PublicationStatus.PUBLISHED.name) {
            "Published '${outcomeRecord.title}' to ${req.platform.name}"
        } else {
            "Prepared manual Share Sheet package for ${req.platform.name}: ${outcomeRecord.errorDetail}"
        }
        return AgentResult.Success(data = outcomeRecord, summary = summary, providerUsed = req.platform.name)
    }

    private fun sha256(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}

/**
 * AGENT 12 — PERFORMANCE ANALYTICS AGENT
 */
class PerformanceAnalyticsAgent(
    private val youTubeApiClient: YouTubeApiClient
) : AceAgent<List<PublicationRecord>, List<AnalyticsSnapshot>> {

    override val id = AgentId.AGENT_12_ANALYTICS

    override suspend fun execute(
        envelope: AgentEnvelope<List<PublicationRecord>>
    ): AgentResult<List<AnalyticsSnapshot>> {
        val publications = envelope.payload.filter {
            it.status == PublicationStatus.PUBLISHED.name && it.platformVideoId.isNotBlank()
        }
        if (publications.isEmpty()) {
            return AgentResult.Success(
                data = emptyList(),
                summary = "No published platform video IDs yet to measure",
                providerUsed = "YouTube Analytics API"
            )
        }

        val snapshots = mutableListOf<AnalyticsSnapshot>()
        for (pub in publications) {
            if (pub.platform == SocialPlatform.YOUTUBE.name) {
                val res = youTubeApiClient.fetchVideoAnalytics(envelope.userId, pub.platformVideoId)
                if (res.isSuccess) {
                    val m = res.getOrThrow()
                    snapshots.add(
                        AnalyticsSnapshot(
                            userId = envelope.userId,
                            publicationId = pub.id,
                            platform = pub.platform,
                            title = pub.title,
                            views = m.views,
                            watchTimeMinutes = m.watchTimeMinutes,
                            avgViewDurationSec = m.avgViewDurationSec,
                            likes = m.likes,
                            comments = m.comments,
                            shares = m.shares,
                            subscribersGained = m.subscribersGained,
                            videoAgeHours = 24L
                        )
                    )
                }
            }
        }
        return AgentResult.Success(
            data = snapshots,
            summary = "Collected ${snapshots.size} measured analytics snapshots",
            providerUsed = "YouTube Analytics API"
        )
    }
}

/**
 * AGENT 13 — SELF-IMPROVEMENT AGENT
 * Isolated per-channel learning engine. Never modifies permissions, budget caps, or approval rules.
 */
class SelfImprovementAgent(
    private val aiRouter: AiProviderRouter,
    private val preferredAiProvider: () -> String = { "FIREBASE_AI_LOGIC" }
) : AceAgent<Triple<String, List<AnalyticsSnapshot>, List<String>>, List<LearningInsight>> {

    override val id = AgentId.AGENT_13_SELF_IMPROVEMENT

    override suspend fun execute(
        envelope: AgentEnvelope<Triple<String, List<AnalyticsSnapshot>, List<String>>>
    ): AgentResult<List<LearningInsight>> {
        val (channelKey, snapshots, recentTopics) = envelope.payload
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "insights" to Schema.array(
                        Schema.obj(
                            properties = mapOf(
                                "category" to Schema.enumeration(listOf("HOOK", "DURATION", "SCHEDULE", "THUMBNAIL", "TOPIC")),
                                "hypothesis" to Schema.string(),
                                "evidenceSummary" to Schema.string(),
                                "confidenceScore" to Schema.double(),
                                "recommendedAction" to Schema.string()
                            )
                        )
                    )
                )
            )
            val perfSummary = if (snapshots.isEmpty()) {
                "No post-publication metrics yet; propose 2 baseline A/B experiments for upcoming videos."
            } else {
                snapshots.take(10).joinToString("\n") {
                    "- ${it.title}: ${it.views} views, avgDur=${it.avgViewDurationSec}s, likes=${it.likes}, comments=${it.comments}"
                }
            }
            val prompt = """
                Channel Key: $channelKey
                Recent Topics: ${recentTopics.joinToString(", ")}
                Observed Performance:
                $perfSummary

                Propose 2 channel-specific optimization hypotheses. Do NOT confuse correlation with causation; phrase recommendations as testable experiments.
            """.trimIndent()

            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = preferredAiProvider(),
                systemInstructionText = "You are Agent 13 (Self-Improvement). Generate rigorous A/B optimization hypotheses.",
                prompt = prompt,
                schema = schema
            )
            val arr = JSONObject(aiRes.text).getJSONArray("insights")
            val insights = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val cat = LearningCategory.entries.firstOrNull { it.name == o.optString("category") }
                    ?: LearningCategory.HOOK
                LearningInsight(
                    userId = envelope.userId,
                    channelKey = channelKey,
                    category = cat.name,
                    hypothesis = o.optString("hypothesis"),
                    evidenceSummary = o.optString("evidenceSummary"),
                    confidenceScore = o.optDouble("confidenceScore", 0.5).coerceIn(0.0, 1.0),
                    experimentStatus = ExperimentStatus.OBSERVING.name,
                    recommendedAction = o.optString("recommendedAction")
                )
            }
            AgentResult.Success(
                data = insights,
                summary = "Synthesized ${insights.size} learning hypotheses for '$channelKey'",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("Self-Improvement Agent failed: ${e.message}", retryable = true)
        }
    }
}

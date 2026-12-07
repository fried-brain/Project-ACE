package com.example.ace.agents

import com.example.ace.data.local.AceDao
import com.example.ace.data.local.ResearchCacheEntity
import com.example.ace.data.model.AgentId
import com.example.ace.data.remote.AiProviderRouter
import com.example.ace.data.remote.YouTubeApiClient
import com.example.ace.data.remote.YouTubeVideoMetric
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * AGENT 02 — YOUTUBE RESEARCH AGENT
 * Queries customer's YouTube Data API v3 (with Room cache to conserve 100-unit search quota).
 * Distinguishes measured YouTube API metrics from AI-estimated niche signals.
 */
class YouTubeResearchAgent(
    private val youTubeApiClient: YouTubeApiClient,
    private val aiRouter: AiProviderRouter,
    private val aceDao: AceDao,
    private val preferredAiProvider: () -> String = { "FIREBASE_AI_LOGIC" }
) : AceAgent<ResearchRequest, ResearchReport> {

    override val id = AgentId.AGENT_02_YOUTUBE_RESEARCH

    override suspend fun execute(envelope: AgentEnvelope<ResearchRequest>): AgentResult<ResearchReport> {
        val req = envelope.payload
        val query = req.niche.ifBlank { "Creator Economy & AI Productivity" }
        val cacheKey = "${envelope.userId}_${query.lowercase().trim()}"

        // Check Room cache (6h TTL) to avoid redundant 100-unit YouTube search calls
        val cached = aceDao.getResearchCache(cacheKey, envelope.userId)
        if (cached != null && (System.currentTimeMillis() - cached.cachedAtMs) < cached.ttlMs) {
            runCatching {
                val parsed = parseCachedReport(cached.responseJson)
                return AgentResult.Success(
                    data = parsed,
                    summary = "Loaded cached niche research (${parsed.videos.size} videos)",
                    costUsd = 0.0,
                    providerUsed = "Room Research Cache"
                )
            }
        }

        // Try real YouTube Data API v3 first
        val ytResult = youTubeApiClient.searchAndAnalyzeNiche(envelope.userId, query, maxResults = 8)
        if (ytResult.isSuccess) {
            val metrics = ytResult.getOrThrow()
            val report = ResearchReport(
                niche = query,
                videos = metrics,
                emergingTopics = metrics.take(4).map { it.title },
                topFormatPattern = "High-engagement retention hook + concise visual pacing",
                hasMeasuredApiMetrics = true,
                disclaimer = "Measured metrics fetched directly from YouTube Data API v3 (customer quota)."
            )
            aceDao.upsertResearchCache(
                ResearchCacheEntity(
                    cacheKey = cacheKey,
                    userId = envelope.userId,
                    niche = query,
                    responseJson = serializeReport(report)
                )
            )
            return AgentResult.Success(
                data = report,
                summary = "Analyzed ${metrics.size} live YouTube videos in '$query'",
                costUsd = 0.0,
                providerUsed = "YouTube Data API v3"
            )
        }

        // Honest AI-estimated trend synthesis when customer hasn't added a YouTube Data API key yet
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "emergingTopics" to Schema.array(Schema.string(), "4 emerging topic clusters"),
                    "topFormatPattern" to Schema.string("Dominant high-retention format pattern"),
                    "estimatedBenchmarks" to Schema.array(
                        Schema.obj(
                            properties = mapOf(
                                "title" to Schema.string(),
                                "channelTitle" to Schema.string(),
                                "estimatedViews" to Schema.integer(),
                                "estimatedEngagementPercent" to Schema.double()
                            )
                        )
                    )
                )
            )
            val prompt = """
                You are Agent 02 (YouTube Research Agent).
                The user has NOT connected a YouTube Data API v3 key yet, so clearly produce ESTIMATED market research signals (not fabricated live metrics) for niche: "$query" (secondary: "${req.secondaryNiches}", language: "${req.language}").
                Focus on genuine structural patterns and emerging sub-topics.
            """.trimIndent()
            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = preferredAiProvider(),
                systemInstructionText = "Produce honest, structured niche research estimates without claiming fake YouTube URLs.",
                prompt = prompt,
                schema = schema
            )
            val json = JSONObject(aiRes.text)
            val topicsArr = json.optJSONArray("emergingTopics") ?: JSONArray()
            val topics = (0 until topicsArr.length()).map { topicsArr.getString(it) }
            val benchArr = json.optJSONArray("estimatedBenchmarks") ?: JSONArray()
            val estimatedVideos = (0 until benchArr.length()).map { i ->
                val obj = benchArr.getJSONObject(i)
                YouTubeVideoMetric(
                    videoId = "est_$i",
                    title = obj.optString("title"),
                    channelId = "estimated",
                    channelTitle = obj.optString("channelTitle", "Niche Benchmark (Estimated)"),
                    publishedAt = "Estimated Signal",
                    views = obj.optLong("estimatedViews", 15000L),
                    likes = 0L,
                    comments = 0L,
                    subscriberCount = 0L,
                    engagementRatioPercent = obj.optDouble("estimatedEngagementPercent", 4.5),
                    viewsPerSubRatio = 1.2,
                    isMeasured = false
                )
            }
            val report = ResearchReport(
                niche = query,
                videos = estimatedVideos,
                emergingTopics = topics,
                topFormatPattern = json.optString("topFormatPattern", "Hook -> Curiosity Gap -> Fast Visual Proof"),
                hasMeasuredApiMetrics = false,
                disclaimer = "Estimated AI trend benchmarks (connect a YouTube Data API key in Integrations for measured channel metrics)."
            )
            AgentResult.Success(
                data = report,
                summary = "Generated AI-estimated trend analysis for '$query' (YouTube API key not set)",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("YouTube Research Agent failed: ${e.message}", retryable = true)
        }
    }

    private fun serializeReport(report: ResearchReport): String {
        val arr = JSONArray()
        report.videos.forEach { v ->
            arr.put(
                JSONObject().apply {
                    put("videoId", v.videoId)
                    put("title", v.title)
                    put("channelId", v.channelId)
                    put("channelTitle", v.channelTitle)
                    put("publishedAt", v.publishedAt)
                    put("views", v.views)
                    put("likes", v.likes)
                    put("comments", v.comments)
                    put("subscriberCount", v.subscriberCount)
                    put("engagementRatioPercent", v.engagementRatioPercent)
                    put("viewsPerSubRatio", v.viewsPerSubRatio)
                    put("isMeasured", v.isMeasured)
                }
            )
        }
        return JSONObject().apply {
            put("niche", report.niche)
            put("videos", arr)
            put("emergingTopics", JSONArray(report.emergingTopics))
            put("topFormatPattern", report.topFormatPattern)
            put("hasMeasuredApiMetrics", report.hasMeasuredApiMetrics)
            put("disclaimer", report.disclaimer)
        }.toString()
    }

    private fun parseCachedReport(raw: String): ResearchReport {
        val obj = JSONObject(raw)
        val vids = mutableListOf<YouTubeVideoMetric>()
        val arr = obj.optJSONArray("videos") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val v = arr.getJSONObject(i)
            vids.add(
                YouTubeVideoMetric(
                    videoId = v.optString("videoId"),
                    title = v.optString("title"),
                    channelId = v.optString("channelId"),
                    channelTitle = v.optString("channelTitle"),
                    publishedAt = v.optString("publishedAt"),
                    views = v.optLong("views"),
                    likes = v.optLong("likes"),
                    comments = v.optLong("comments"),
                    subscriberCount = v.optLong("subscriberCount"),
                    engagementRatioPercent = v.optDouble("engagementRatioPercent"),
                    viewsPerSubRatio = v.optDouble("viewsPerSubRatio"),
                    isMeasured = v.optBoolean("isMeasured", true)
                )
            )
        }
        val topicsArr = obj.optJSONArray("emergingTopics") ?: JSONArray()
        val topics = (0 until topicsArr.length()).map { topicsArr.getString(it) }
        return ResearchReport(
            niche = obj.optString("niche"),
            videos = vids,
            emergingTopics = topics,
            topFormatPattern = obj.optString("topFormatPattern"),
            hasMeasuredApiMetrics = obj.optBoolean("hasMeasuredApiMetrics"),
            disclaimer = obj.optString("disclaimer")
        )
    }
}

/**
 * AGENT 03 — CONTENT INTELLIGENCE AGENT
 * Converts research signals into original, non-derivative topic opportunities with stated uncertainty.
 */
class ContentIntelligenceAgent(
    private val aiRouter: AiProviderRouter,
    private val preferredAiProvider: () -> String = { "FIREBASE_AI_LOGIC" }
) : AceAgent<Pair<ResearchReport, String>, List<TopicOpportunity>> {

    override val id = AgentId.AGENT_03_CONTENT_INTEL

    override suspend fun execute(
        envelope: AgentEnvelope<Pair<ResearchReport, String>>
    ): AgentResult<List<TopicOpportunity>> {
        val (report, learningMemory) = envelope.payload
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "opportunities" to Schema.array(
                        Schema.obj(
                            properties = mapOf(
                                "title" to Schema.string("Original video concept title"),
                                "contentGapReason" to Schema.string("Why existing videos miss this angle"),
                                "originalAngle" to Schema.string("Distinctive thesis without copying competitors"),
                                "estimatedPotentialScore" to Schema.integer("1-100 estimated score"),
                                "uncertaintyNote" to Schema.string("Explicit uncertainty and risk factor")
                            )
                        )
                    )
                )
            )
            val researchSummary = report.videos.take(5).joinToString("\n") {
                "- ${it.title} (${it.views} views, engagement ${String.format("%.2f", it.engagementRatioPercent)}%)"
            }
            val prompt = """
                Niche: ${report.niche}
                Emerging topics: ${report.emergingTopics.joinToString(", ")}
                Top pattern: ${report.topFormatPattern}
                Observed videos:
                $researchSummary
                Channel Learning Memory:
                $learningMemory

                Generate 3 original, high-potential video topic opportunities that fill genuine audience gaps without copying competitor scripts or titles. State uncertainty honestly.
            """.trimIndent()

            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = preferredAiProvider(),
                systemInstructionText = "You are Agent 03 (Content Intelligence). Synthesize original content angles with explicit uncertainty.",
                prompt = prompt,
                schema = schema
            )
            val arr = JSONObject(aiRes.text).getJSONArray("opportunities")
            val opportunities = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TopicOpportunity(
                    title = o.getString("title"),
                    contentGapReason = o.getString("contentGapReason"),
                    originalAngle = o.getString("originalAngle"),
                    estimatedPotentialScore = o.optInt("estimatedPotentialScore", 75).coerceIn(1, 100),
                    uncertaintyNote = o.getString("uncertaintyNote")
                )
            }
            AgentResult.Success(
                data = opportunities,
                summary = "Identified ${opportunities.size} original content opportunities",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("Content Intelligence failed: ${e.message}", retryable = true)
        }
    }
}

/**
 * AGENT 04 — SCRIPTWRITING AGENT
 * Generates complete 14-component retention-optimized production scripts.
 */
class ScriptwritingAgent(
    private val aiRouter: AiProviderRouter
) : AceAgent<ScriptGenerationInput, GeneratedScriptPayload> {

    override val id = AgentId.AGENT_04_SCRIPTWRITING

    override suspend fun execute(
        envelope: AgentEnvelope<ScriptGenerationInput>
    ): AgentResult<GeneratedScriptPayload> {
        val input = envelope.payload
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "topic" to Schema.string(),
                    "premise" to Schema.string(),
                    "targetAudience" to Schema.string(),
                    "openingHook" to Schema.string(),
                    "curiosityGap" to Schema.string(),
                    "introduction" to Schema.string(),
                    "mainNarrative" to Schema.string(),
                    "retentionMechanisms" to Schema.string(),
                    "patternInterrupts" to Schema.string(),
                    "emotionalEngagement" to Schema.string(),
                    "conclusion" to Schema.string(),
                    "cta" to Schema.string(),
                    "visualDirections" to Schema.string(),
                    "voiceoverNarration" to Schema.string("Full spoken narration read aloud by TTS"),
                    "estimatedDurationSec" to Schema.integer()
                )
            )
            val prompt = """
                Brand: ${input.brandName}
                Topic: ${input.opportunity.title}
                Original Angle: ${input.opportunity.originalAngle}
                Target Audience: ${input.targetAudience.ifBlank { "Curious digital audience" }}
                Format: ${input.format.label}
                Target Duration: ${input.targetDurationSec} seconds
                Voice Style: ${input.voiceStyle}
                Learning Guidance: ${input.learningGuidance}
                ${if (input.correctionFeedback.isNotBlank()) "FACT-CHECK CORRECTIONS REQUIRED:\n${input.correctionFeedback}" else ""}

                Produce an original, high-retention script containing all 14 structured components. Keep voiceoverNarration natural, punchy, and timed to ~${input.targetDurationSec} seconds.
            """.trimIndent()

            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = input.preferredAiProvider,
                systemInstructionText = "You are Agent 04 (Scriptwriting). Craft factual, retention-engineered, original scripts with spoken voiceoverNarration.",
                prompt = prompt,
                schema = schema,
                maxTokens = 4096
            )
            val j = JSONObject(aiRes.text)
            val payload = GeneratedScriptPayload(
                topic = j.optString("topic", input.opportunity.title),
                premise = j.optString("premise"),
                targetAudience = j.optString("targetAudience", input.targetAudience),
                openingHook = j.optString("openingHook"),
                curiosityGap = j.optString("curiosityGap"),
                introduction = j.optString("introduction"),
                mainNarrative = j.optString("mainNarrative"),
                retentionMechanisms = j.optString("retentionMechanisms"),
                patternInterrupts = j.optString("patternInterrupts"),
                emotionalEngagement = j.optString("emotionalEngagement"),
                conclusion = j.optString("conclusion"),
                cta = j.optString("cta"),
                visualDirections = j.optString("visualDirections"),
                voiceoverNarration = j.optString("voiceoverNarration").ifBlank {
                    "${j.optString("openingHook")} ${j.optString("mainNarrative")} ${j.optString("cta")}"
                },
                estimatedDurationSec = j.optLong("estimatedDurationSec", input.targetDurationSec).coerceIn(10L, 7200L)
            )
            AgentResult.Success(
                data = payload,
                summary = "Drafted 14-part script '${payload.topic}' (${payload.estimatedDurationSec}s)",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("Scriptwriting Agent failed: ${e.message}", retryable = true)
        }
    }
}

/**
 * AGENT 05 — FACT-CHECKING AGENT
 * Audits factual claims, dates, figures, and citations before video production.
 */
class FactCheckingAgent(
    private val aiRouter: AiProviderRouter,
    private val preferredAiProvider: () -> String = { "FIREBASE_AI_LOGIC" }
) : AceAgent<GeneratedScriptPayload, FactCheckVerdict> {

    override val id = AgentId.AGENT_05_FACT_CHECKING

    override suspend fun execute(
        envelope: AgentEnvelope<GeneratedScriptPayload>
    ): AgentResult<FactCheckVerdict> {
        val script = envelope.payload
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "passed" to Schema.boolean("true if claims are accurate and free of fabricated citations"),
                    "flaggedClaims" to Schema.array(Schema.string(), "Claims needing verification or softening"),
                    "summary" to Schema.string("Concise verification report"),
                    "correctionInstructions" to Schema.string("Specific rewrite guidance if passed is false")
                )
            )
            val prompt = """
                Audit the following script for factual accuracy, historical/scientific precision, unsupported statistics, or fabricated citations.
                If any claim is uncertain or overstated, either set passed=false with correctionInstructions or confirm it is properly hedged.

                Topic: ${script.topic}
                Narration:
                ${script.voiceoverNarration}
            """.trimIndent()

            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = preferredAiProvider(),
                systemInstructionText = "You are Agent 05 (Fact-Checking). Reject fabricated citations and unverified claims.",
                prompt = prompt,
                schema = schema
            )
            val j = JSONObject(aiRes.text)
            val flaggedArr = j.optJSONArray("flaggedClaims") ?: JSONArray()
            val flagged = (0 until flaggedArr.length()).map { flaggedArr.getString(it) }
            val verdict = FactCheckVerdict(
                passed = j.optBoolean("passed", true),
                flaggedClaims = flagged,
                summary = j.optString("summary", "Factual review completed."),
                correctionInstructions = j.optString("correctionInstructions")
            )
            AgentResult.Success(
                data = verdict,
                summary = if (verdict.passed) "Fact-check verified" else "Returned for ${flagged.size} claim corrections",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("Fact-Checking Agent failed: ${e.message}", retryable = true)
        }
    }
}

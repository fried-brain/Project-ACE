package com.example.ace.agents

import android.graphics.Bitmap
import com.example.ace.data.model.AgentId
import com.example.ace.data.model.ScriptDocument
import com.example.ace.data.model.VideoFormat
import com.example.ace.data.remote.AiProviderRouter
import com.example.ace.data.remote.VoiceProviderClient
import com.example.ace.data.remote.VoiceSynthesisResult
import com.example.ace.media.Media3VideoEditor
import com.example.ace.media.RenderOutput
import com.example.ace.media.RenderSceneInput
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * AGENT 06 — CREATIVE DIRECTOR AGENT
 * Transforms a verified script into a scene-by-scene storyboard & sound specification.
 */
class CreativeDirectorAgent(
    private val aiRouter: AiProviderRouter,
    private val preferredAiProvider: () -> String = { "FIREBASE_AI_LOGIC" }
) : AceAgent<Pair<ScriptDocument, String>, StoryboardPlan> {

    override val id = AgentId.AGENT_06_CREATIVE_DIRECTOR

    override suspend fun execute(
        envelope: AgentEnvelope<Pair<ScriptDocument, String>>
    ): AgentResult<StoryboardPlan> {
        val (script, visualStyle) = envelope.payload
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "soundDesignNote" to Schema.string(),
                    "scenes" to Schema.array(
                        Schema.obj(
                            properties = mapOf(
                                "sceneNumber" to Schema.integer(),
                                "captionLine" to Schema.string("Short punchy subtitle phrase for this scene"),
                                "visualPrompt" to Schema.string("Detailed visual art direction prompt"),
                                "cameraDirection" to Schema.string(),
                                "durationSec" to Schema.integer()
                            )
                        )
                    )
                )
            )
            val prompt = """
                Break this script into 4 cohesive visual scenes matching style "$visualStyle" and format ${script.format}.
                Topic: ${script.topic}
                Visual Directions: ${script.visualDirections}
                Narration: ${script.voiceoverNarration}
            """.trimIndent()

            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = preferredAiProvider(),
                systemInstructionText = "You are Agent 06 (Creative Director). Create clear visual scene timelines.",
                prompt = prompt,
                schema = schema
            )
            val j = JSONObject(aiRes.text)
            val arr = j.getJSONArray("scenes")
            val scenes = (0 until arr.length()).map { i ->
                val s = arr.getJSONObject(i)
                StoryboardScene(
                    sceneNumber = s.optInt("sceneNumber", i + 1),
                    captionLine = s.optString("captionLine", script.topic),
                    visualPrompt = s.optString("visualPrompt", script.topic),
                    cameraDirection = s.optString("cameraDirection", "Slow push-in"),
                    durationSec = s.optLong("durationSec", 8L).coerceIn(3L, 30L)
                )
            }
            val plan = StoryboardPlan(
                scriptId = script.id,
                scenes = scenes,
                soundDesignNote = j.optString("soundDesignNote", "Clean vocal presence with subtle ambient bed")
            )
            AgentResult.Success(
                data = plan,
                summary = "Storyboarded ${scenes.size} scenes",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("Creative Director failed: ${e.message}", retryable = true)
        }
    }
}

/**
 * AGENT 07 — VOICE GENERATION AGENT
 */
class VoiceGenerationAgent(
    private val voiceClient: VoiceProviderClient
) : AceAgent<Triple<String, String, File>, VoiceSynthesisResult> {

    override val id = AgentId.AGENT_07_VOICE_GEN

    override suspend fun execute(
        envelope: AgentEnvelope<Triple<String, String, File>>
    ): AgentResult<VoiceSynthesisResult> {
        val (voiceProvider, narrationText, outputDir) = envelope.payload
        val result = voiceClient.synthesizeNarration(
            userId = envelope.userId,
            preferredVoiceProvider = voiceProvider,
            narrationText = narrationText,
            outputDir = outputDir,
            filePrefix = envelope.runId
        )
        return result.fold(
            onSuccess = { voice ->
                AgentResult.Success(
                    data = voice,
                    summary = "Generated ${voice.durationMs / 1000.0}s audio via ${voice.providerUsed}",
                    costUsd = voice.costUsd,
                    providerUsed = voice.providerUsed
                )
            },
            onFailure = { err ->
                AgentResult.Failure("Voice Generation failed: ${err.message}", retryable = true)
            }
        )
    }
}

data class VisualAssetBundle(
    val sceneFiles: List<File>,
    val provenanceNote: String
)

/**
 * AGENT 08 — VISUAL ASSET GENERATION AGENT
 * Uses Gemini Nano Banana 2.1 when available, with honest on-device editorial graphic plate fallback
 * and explicit provenance tracking.
 */
class VisualAssetGenerationAgent(
    private val aiRouter: AiProviderRouter,
    private val videoEditor: Media3VideoEditor
) : AceAgent<Triple<StoryboardPlan, VideoFormat, File>, VisualAssetBundle> {

    override val id = AgentId.AGENT_08_VISUAL_GEN

    override suspend fun execute(
        envelope: AgentEnvelope<Triple<StoryboardPlan, VideoFormat, File>>
    ): AgentResult<VisualAssetBundle> {
        val (plan, format, assetDir) = envelope.payload
        assetDir.mkdirs()
        val isPortrait = format.height > format.width
        val files = mutableListOf<File>()
        var aiSuccessCount = 0
        var plateFallbackCount = 0

        for (scene in plan.scenes) {
            val outFile = File(assetDir, "${envelope.runId}_scene_${scene.sceneNumber}.png")
            val aiAttempt = aiRouter.generateSceneBitmap(
                userId = envelope.userId,
                prompt = "${scene.visualPrompt}. Cinematic composition, no text overlays.",
                isPortrait = isPortrait
            )
            if (aiAttempt.isSuccess) {
                val bmp = aiAttempt.getOrThrow()
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                bmp.recycle()
                aiSuccessCount++
            } else {
                videoEditor.createGraphicPlate(
                    outFile = outFile,
                    width = format.width,
                    height = format.height,
                    headline = scene.captionLine,
                    subLabel = "SCENE ${scene.sceneNumber} • ${scene.cameraDirection}"
                )
                plateFallbackCount++
            }
            files.add(outFile)
        }

        val provenance = "AI Generated: $aiSuccessCount | On-Device Graphic Plates: $plateFallbackCount"
        return AgentResult.Success(
            data = VisualAssetBundle(files, provenance),
            summary = "Prepared ${files.size} scene assets ($provenance)",
            costUsd = aiSuccessCount * 0.02,
            providerUsed = if (aiSuccessCount > 0) "Gemini Nano Banana 2.1" else "On-Device Graphic Renderer"
        )
    }
}

data class VideoEditInput(
    val storyboard: StoryboardPlan,
    val sceneFiles: List<File>,
    val audioFile: File,
    val audioDurationMs: Long,
    val outputFile: File,
    val format: VideoFormat,
    val watermarkText: String
)

/**
 * AGENT 09 — VIDEO EDITING AGENT (Jetpack Media3 Transformer)
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class VideoEditingAgent(
    private val videoEditor: Media3VideoEditor
) : AceAgent<VideoEditInput, RenderOutput> {

    override val id = AgentId.AGENT_09_VIDEO_EDITING

    override suspend fun execute(envelope: AgentEnvelope<VideoEditInput>): AgentResult<RenderOutput> {
        val input = envelope.payload
        val sceneCount = input.sceneFiles.size.coerceAtLeast(1)
        val totalMs = input.audioDurationMs.coerceAtLeast(sceneCount * 3000L)
        val perSceneMs = (totalMs / sceneCount).coerceAtLeast(2000L)

        val sceneInputs = input.sceneFiles.mapIndexed { idx, file ->
            val caption = input.storyboard.scenes.getOrNull(idx)?.captionLine.orEmpty()
            RenderSceneInput(
                imageFile = file,
                captionText = caption,
                durationMs = perSceneMs
            )
        }

        val renderResult = videoEditor.renderVideo(
            scenes = sceneInputs,
            audioFile = input.audioFile,
            outputFile = input.outputFile,
            format = input.format,
            watermarkText = input.watermarkText
        )

        return renderResult.fold(
            onSuccess = { out ->
                if (out.qaPassed) {
                    AgentResult.Success(
                        data = out,
                        summary = out.qaSummary,
                        costUsd = 0.0,
                        providerUsed = "On-Device Media3 Transformer"
                    )
                } else {
                    AgentResult.Failure("QA validation failed: ${out.qaSummary}", retryable = false)
                }
            },
            onFailure = { err ->
                AgentResult.Failure("Media3 render failed: ${err.message}", retryable = false)
            }
        )
    }
}

/**
 * AGENT 10 — THUMBNAIL AND METADATA AGENT
 */
class ThumbnailMetadataAgent(
    private val aiRouter: AiProviderRouter,
    private val videoEditor: Media3VideoEditor,
    private val preferredAiProvider: () -> String = { "FIREBASE_AI_LOGIC" }
) : AceAgent<Triple<ScriptDocument, VideoFormat, File>, Pair<MetadataPackage, File>> {

    override val id = AgentId.AGENT_10_THUMBNAIL_META

    override suspend fun execute(
        envelope: AgentEnvelope<Triple<ScriptDocument, VideoFormat, File>>
    ): AgentResult<Pair<MetadataPackage, File>> {
        val (script, format, outDir) = envelope.payload
        return try {
            val schema = Schema.obj(
                properties = mapOf(
                    "title" to Schema.string("Clear high-CTR non-clickbait title <= 90 chars"),
                    "description" to Schema.string("SEO-clear video description"),
                    "hashtags" to Schema.array(Schema.string()),
                    "tags" to Schema.array(Schema.string()),
                    "thumbnailPrompt" to Schema.string("Bold thumbnail art prompt")
                )
            )
            val prompt = """
                Generate platform-optimized metadata and thumbnail concept for:
                Topic: ${script.topic}
                Hook: ${script.openingHook}
                Format: ${format.label}
                Ensure the title and thumbnail accurately reflect the script without misleading viewers.
            """.trimIndent()

            val aiRes = aiRouter.generateStructuredJson(
                userId = envelope.userId,
                preferredProvider = preferredAiProvider(),
                systemInstructionText = "You are Agent 10 (Thumbnail & Metadata). Optimize discoverability honestly.",
                prompt = prompt,
                schema = schema
            )
            val j = JSONObject(aiRes.text)
            val hashtagsArr = j.optJSONArray("hashtags") ?: JSONArray()
            val tagsArr = j.optJSONArray("tags") ?: JSONArray()
            val meta = MetadataPackage(
                title = j.optString("title", script.topic).take(100),
                description = j.optString("description", script.premise),
                hashtags = (0 until hashtagsArr.length()).map { hashtagsArr.getString(it) },
                tags = (0 until tagsArr.length()).map { tagsArr.getString(it) },
                thumbnailPrompt = j.optString("thumbnailPrompt", script.topic)
            )

            outDir.mkdirs()
            val thumbFile = File(outDir, "${envelope.runId}_thumb.png")
            videoEditor.createGraphicPlate(
                outFile = thumbFile,
                width = 1280,
                height = 720,
                headline = meta.title,
                subLabel = format.label
            )

            AgentResult.Success(
                data = meta to thumbFile,
                summary = "Generated metadata & thumbnail for '${meta.title}'",
                costUsd = aiRes.estimatedCostUsd,
                providerUsed = aiRes.providerUsed
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AgentResult.Failure("Thumbnail & Metadata failed: ${e.message}", retryable = true)
        }
    }
}

package com.example.ace.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.ace.data.local.KeystoreVault
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "AiProviderRouter"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiGenerationResult(
    val text: String,
    val providerUsed: String,
    val estimatedCostUsd: Double
)

class AiProviderRouter(
    private val vault: KeystoreVault
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runFirebaseWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase AI model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary Firebase AI model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateStructuredJson(
        userId: String,
        preferredProvider: String,
        systemInstructionText: String,
        prompt: String,
        schema: Schema,
        maxTokens: Int = 4096
    ): AiGenerationResult {
        return when (preferredProvider) {
            "OPENAI" -> {
                val key = vault.getSecret(userId, KeystoreVault.KEY_OPENAI)
                if (!key.isNullOrBlank()) {
                    callOpenAiJson(key, systemInstructionText, prompt)
                } else {
                    generateViaFirebaseJson(systemInstructionText, prompt, schema, maxTokens)
                }
            }
            "ANTHROPIC" -> {
                val key = vault.getSecret(userId, KeystoreVault.KEY_ANTHROPIC)
                if (!key.isNullOrBlank()) {
                    callAnthropicJson(key, systemInstructionText, prompt)
                } else {
                    generateViaFirebaseJson(systemInstructionText, prompt, schema, maxTokens)
                }
            }
            "GEMINI_BYOK" -> {
                val key = vault.getSecret(userId, KeystoreVault.KEY_GEMINI_BYOK)
                if (!key.isNullOrBlank()) {
                    callGeminiByokJson(key, systemInstructionText, prompt)
                } else {
                    generateViaFirebaseJson(systemInstructionText, prompt, schema, maxTokens)
                }
            }
            else -> generateViaFirebaseJson(systemInstructionText, prompt, schema, maxTokens)
        }
    }

    private suspend fun generateViaFirebaseJson(
        systemInstructionText: String,
        prompt: String,
        schema: Schema,
        maxTokens: Int
    ): AiGenerationResult {
        fun buildModel(name: String, level: ThinkingLevel): GenerativeModel =
            Firebase.ai.generativeModel(
                modelName = name,
                systemInstruction = com.google.firebase.ai.type.content { text(systemInstructionText) },
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = schema
                    maxOutputTokens = maxTokens
                    thinkingConfig = thinkingConfig { thinkingLevel = level }
                }
            )

        val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
        val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

        val jsonText = runFirebaseWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }
        if (jsonText.isBlank()) {
            error("Firebase AI returned an empty response.")
        }
        return AiGenerationResult(
            text = jsonText,
            providerUsed = "Firebase AI Logic (Gemini)",
            estimatedCostUsd = 0.0
        )
    }

    suspend fun generateSceneBitmap(
        userId: String,
        prompt: String,
        isPortrait: Boolean
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        try {
            val ratio = if (isPortrait) AspectRatio.PORTRAIT_9x16 else AspectRatio.LANDSCAPE_16x9
            val config = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratio)
                    .setImageSize(com.google.firebase.ai.type.ImageSize.SIZE_1K)
                    .build()
            }
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-nano-banana-2.1",
                generationConfig = config
            )
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val response = model.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) Result.success(bitmap)
            else Result.failure(IllegalStateException("Image model returned no image part."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Scene image generation failed", e)
            Result.failure(e)
        }
    }

    private suspend fun callOpenAiJson(
        apiKey: String,
        systemInstruction: String,
        prompt: String
    ): AiGenerationResult = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("model", "gpt-4o-mini")
            put("response_format", JSONObject().put("type", "json_object"))
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemInstruction))
                    put(JSONObject().put("role", "user").put("content", "$prompt\nRespond strictly with valid JSON."))
                }
            )
        }
        val req = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("OpenAI HTTP ${resp.code}: ${raw.take(200)}")
            val parsed = JSONObject(raw)
            val content = parsed.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
            AiGenerationResult(content, "OpenAI (BYOK)", 0.02)
        }
    }

    private suspend fun callAnthropicJson(
        apiKey: String,
        systemInstruction: String,
        prompt: String
    ): AiGenerationResult = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("model", "claude-3-5-haiku-latest")
            put("max_tokens", 4096)
            put("system", "$systemInstruction\nRespond strictly with raw JSON and no markdown fences.")
            put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", prompt))
            )
        }
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Anthropic HTTP ${resp.code}: ${raw.take(200)}")
            val parsed = JSONObject(raw)
            val text = parsed.getJSONArray("content").getJSONObject(0).getString("text")
            AiGenerationResult(text, "Anthropic (BYOK)", 0.03)
        }
    }

    private suspend fun callGeminiByokJson(
        apiKey: String,
        systemInstruction: String,
        prompt: String
    ): AiGenerationResult = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject().put("responseMimeType", "application/json")
            )
        }
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini BYOK HTTP ${resp.code}: ${raw.take(200)}")
            val parsed = JSONObject(raw)
            val text = parsed.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            AiGenerationResult(text, "Google Gemini (BYOK)", 0.01)
        }
    }

    suspend fun testConnection(userId: String, providerId: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            when (providerId) {
                "firebase_ai_logic" -> {
                    val model = Firebase.ai.generativeModel(
                        modelName = "gemini-3.5-flash-lite",
                        generationConfig = generationConfig {
                            thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                            maxOutputTokens = 32
                        }
                    )
                    val res = withTimeout(15_000L) { model.generateContent("Reply with OK") }
                    Result.success("App Check + Gemini ready (${res.text.orEmpty().trim().take(20)})")
                }
                "gemini_byok" -> {
                    val key = vault.getSecret(userId, KeystoreVault.KEY_GEMINI_BYOK)
                        ?: return@withContext Result.failure(IllegalStateException("No Gemini API key stored"))
                    val req = Request.Builder()
                        .url("https://generativelanguage.googleapis.com/v1beta/models")
                        .header("x-goog-api-key", key)
                        .get().build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) Result.success("Gemini API Key verified (HTTP ${resp.code})")
                        else Result.failure(IllegalStateException("Gemini API returned HTTP ${resp.code}"))
                    }
                }
                "openai" -> {
                    val key = vault.getSecret(userId, KeystoreVault.KEY_OPENAI)
                        ?: return@withContext Result.failure(IllegalStateException("No OpenAI API key stored"))
                    val req = Request.Builder()
                        .url("https://api.openai.com/v1/models")
                        .header("Authorization", "Bearer $key")
                        .get().build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) Result.success("OpenAI key verified (HTTP ${resp.code})")
                        else Result.failure(IllegalStateException("OpenAI returned HTTP ${resp.code}"))
                    }
                }
                "anthropic" -> {
                    val key = vault.getSecret(userId, KeystoreVault.KEY_ANTHROPIC)
                        ?: return@withContext Result.failure(IllegalStateException("No Anthropic API key stored"))
                    val body = JSONObject()
                        .put("model", "claude-3-5-haiku-latest")
                        .put("max_tokens", 8)
                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Hi")))
                    val req = Request.Builder()
                        .url("https://api.anthropic.com/v1/messages")
                        .header("x-api-key", key)
                        .header("anthropic-version", "2023-06-01")
                        .post(body.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) Result.success("Anthropic key verified (HTTP ${resp.code})")
                        else Result.failure(IllegalStateException("Anthropic returned HTTP ${resp.code}"))
                    }
                }
                else -> Result.failure(IllegalArgumentException("Unknown AI provider: $providerId"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

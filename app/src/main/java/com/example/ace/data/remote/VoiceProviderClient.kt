package com.example.ace.data.remote

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.ace.data.local.KeystoreVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VoiceSynthesisResult(
    val audioFile: File,
    val durationMs: Long,
    val providerUsed: String,
    val costUsd: Double
)

class VoiceProviderClient(
    private val context: Context,
    private val vault: KeystoreVault
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun synthesizeNarration(
        userId: String,
        preferredVoiceProvider: String,
        narrationText: String,
        outputDir: File,
        filePrefix: String
    ): Result<VoiceSynthesisResult> = withContext(Dispatchers.IO) {
        try {
            outputDir.mkdirs()
            when (preferredVoiceProvider) {
                "ELEVENLABS" -> {
                    val key = vault.getSecret(userId, KeystoreVault.KEY_ELEVENLABS)
                    if (!key.isNullOrBlank()) {
                        val file = File(outputDir, "${filePrefix}_elevenlabs.mp3")
                        callElevenLabs(key, narrationText, file)
                        val dur = probeAudioDurationMs(file)
                        val cost = (narrationText.length / 1000.0) * 0.30
                        return@withContext Result.success(
                            VoiceSynthesisResult(file, dur, "ElevenLabs (BYOK)", cost)
                        )
                    }
                }
                "OPENAI_TTS" -> {
                    val key = vault.getSecret(userId, KeystoreVault.KEY_OPENAI)
                    if (!key.isNullOrBlank()) {
                        val file = File(outputDir, "${filePrefix}_openai.mp3")
                        callOpenAiTts(key, narrationText, file)
                        val dur = probeAudioDurationMs(file)
                        val cost = (narrationText.length / 1000.0) * 0.015
                        return@withContext Result.success(
                            VoiceSynthesisResult(file, dur, "OpenAI TTS (BYOK)", cost)
                        )
                    }
                }
            }
            // Fallback or explicit ON_DEVICE_TTS: real WAV synthesis via Android TextToSpeech
            val wavFile = File(outputDir, "${filePrefix}_tts.wav")
            synthesizeWithAndroidTts(narrationText, wavFile)
            val dur = probeAudioDurationMs(wavFile).coerceAtLeast(3000L)
            Result.success(VoiceSynthesisResult(wavFile, dur, "On-Device Android TTS", 0.0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun callElevenLabs(apiKey: String, text: String, outFile: File) {
        val voiceId = "21m00Tcm4TlvDq8ikWAM" // Default Rachel studio voice
        val payload = JSONObject().apply {
            put("text", text.take(4500))
            put("model_id", "eleven_multilingual_v2")
        }
        val req = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
            .header("xi-api-key", apiKey)
            .header("Accept", "audio/mpeg")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("ElevenLabs HTTP ${resp.code}: ${resp.body?.string()?.take(200)}")
            }
            val bytes = resp.body?.bytes() ?: error("ElevenLabs returned empty audio body")
            outFile.writeBytes(bytes)
        }
    }

    private fun callOpenAiTts(apiKey: String, text: String, outFile: File) {
        val payload = JSONObject().apply {
            put("model", "tts-1")
            put("input", text.take(4096))
            put("voice", "onyx")
            put("response_format", "mp3")
        }
        val req = Request.Builder()
            .url("https://api.openai.com/v1/audio/speech")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("OpenAI TTS HTTP ${resp.code}: ${resp.body?.string()?.take(200)}")
            }
            val bytes = resp.body?.bytes() ?: error("OpenAI TTS returned empty audio body")
            outFile.writeBytes(bytes)
        }
    }

    private suspend fun synthesizeWithAndroidTts(text: String, outFile: File) {
        suspendCancellableCoroutine { cont ->
            var ttsRef: TextToSpeech? = null
            val utteranceId = UUID.randomUUID().toString()
            ttsRef = TextToSpeech(context.applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("Android TextToSpeech init failed ($status)"))
                    }
                    ttsRef?.shutdown()
                    return@TextToSpeech
                }
                val engine = ttsRef ?: return@TextToSpeech
                engine.language = Locale.US
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (id == utteranceId) {
                            engine.shutdown()
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            engine.shutdown()
                            if (cont.isActive) {
                                cont.resumeWithException(IllegalStateException("TTS synthesis failed"))
                            }
                        }
                    }
                })
                val res = engine.synthesizeToFile(text.take(3800), Bundle(), outFile, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    engine.shutdown()
                    if (cont.isActive) {
                        cont.resumeWithException(IllegalStateException("synthesizeToFile rejected ($res)"))
                    }
                }
            }
            cont.invokeOnCancellation {
                runCatching { ttsRef?.stop(); ttsRef?.shutdown() }
            }
        }
    }

    suspend fun testElevenLabs(userId: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val key = vault.getSecret(userId, KeystoreVault.KEY_ELEVENLABS)
                ?: return@withContext Result.failure(IllegalStateException("No ElevenLabs API key stored"))
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/user/subscription")
                .header("xi-api-key", key)
                .get().build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("ElevenLabs HTTP ${resp.code}"))
                val json = JSONObject(raw)
                val used = json.optInt("character_count", 0)
                val limit = json.optInt("character_limit", 0)
                Result.success("ElevenLabs verified ($used / $limit chars used)")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun probeAudioDurationMs(file: File): Long {
        if (!file.exists() || file.length() == 0L) return 0L
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}

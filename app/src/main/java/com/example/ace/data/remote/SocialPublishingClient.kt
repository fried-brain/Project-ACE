package com.example.ace.data.remote

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.ace.data.local.KeystoreVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class SocialPublishOutcome(
    val directPublished: Boolean,
    val platformPostId: String,
    val publishedUrl: String,
    val message: String
)

class SocialPublishingClient(
    private val context: Context,
    private val vault: KeystoreVault
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Stages local MP4 to customer's HTTPS bucket (if configured) and publishes an Instagram Reel
     * via the official Meta Graph API container flow. Returns a clear actionable failure if no
     * Business account token or public HTTPS staging endpoint is configured.
     */
    suspend fun publishInstagramReel(
        userId: String,
        videoFile: File,
        caption: String
    ): Result<SocialPublishOutcome> = withContext(Dispatchers.IO) {
        try {
            val igToken = vault.getSecret(userId, KeystoreVault.KEY_META_IG_TOKEN)
            val igUserId = vault.getSecret(userId, KeystoreVault.KEY_META_IG_USER_ID)
            val stagingEndpoint = vault.getSecret(userId, KeystoreVault.KEY_STAGING_UPLOAD_URL)
            if (igToken.isNullOrBlank() || igUserId.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Instagram Business OAuth token or IG User ID missing. Use manual Share Sheet export or connect Meta Business API.")
                )
            }
            if (stagingEndpoint.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Meta Graph API requires a publicly reachable HTTPS video URL. Configure an HTTPS Staging Endpoint or use Share Sheet export.")
                )
            }

            val publicVideoUrl = stageFileToCustomerEndpoint(stagingEndpoint, videoFile)
            val createReq = Request.Builder()
                .url("https://graph.facebook.com/v21.0/$igUserId/media")
                .post(
                    JSONObject().apply {
                        put("media_type", "REELS")
                        put("video_url", publicVideoUrl)
                        put("caption", caption.take(2100))
                        put("access_token", igToken)
                    }.toString().toRequestBody("application/json".toMediaType())
                ).build()

            val containerId = httpClient.newCall(createReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("IG media container HTTP ${resp.code}: ${raw.take(200)}")
                JSONObject(raw).getString("id")
            }

            // Poll container processing status up to 5 attempts
            repeat(5) {
                delay(3000L)
                val statusReq = Request.Builder()
                    .url("https://graph.facebook.com/v21.0/$containerId?fields=status_code&access_token=$igToken")
                    .get().build()
                httpClient.newCall(statusReq).execute().use { sResp ->
                    val sRaw = sResp.body?.string().orEmpty()
                    if (sResp.isSuccessful && JSONObject(sRaw).optString("status_code") == "FINISHED") {
                        return@repeat
                    }
                }
            }

            val pubReq = Request.Builder()
                .url("https://graph.facebook.com/v21.0/$igUserId/media_publish")
                .post(
                    JSONObject().apply {
                        put("creation_id", containerId)
                        put("access_token", igToken)
                    }.toString().toRequestBody("application/json".toMediaType())
                ).build()

            httpClient.newCall(pubReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("IG media_publish HTTP ${resp.code}: ${raw.take(200)}")
                val mediaId = JSONObject(raw).getString("id")
                Result.success(
                    SocialPublishOutcome(
                        directPublished = true,
                        platformPostId = mediaId,
                        publishedUrl = "https://www.instagram.com/reel/$mediaId/",
                        message = "Published Reel via Meta Graph API"
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishTikTokVideo(
        userId: String,
        videoFile: File,
        caption: String
    ): Result<SocialPublishOutcome> = withContext(Dispatchers.IO) {
        try {
            val token = vault.getSecret(userId, KeystoreVault.KEY_TIKTOK_OAUTH_TOKEN)
            val stagingEndpoint = vault.getSecret(userId, KeystoreVault.KEY_STAGING_UPLOAD_URL)
            if (token.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("TikTok Content Posting OAuth token missing. Connect TikTok or use Share Sheet export.")
                )
            }
            if (stagingEndpoint.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("TikTok Content Posting API requires a verified public HTTPS pull URL. Configure Staging URL or use Share Sheet export.")
                )
            }
            val publicUrl = stageFileToCustomerEndpoint(stagingEndpoint, videoFile)
            val payload = JSONObject().apply {
                put(
                    "post_info",
                    JSONObject().apply {
                        put("title", caption.take(2200))
                        put("privacy_level", "SELF_ONLY")
                    }
                )
                put(
                    "source_info",
                    JSONObject().apply {
                        put("source", "PULL_FROM_URL")
                        put("video_url", publicUrl)
                    }
                )
            }
            val req = Request.Builder()
                .url("https://open.tiktokapis.com/v2/post/publish/video/init/")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("TikTok Content Posting HTTP ${resp.code}: ${raw.take(200)}")
                val publishId = JSONObject(raw).optJSONObject("data")?.optString("publish_id").orEmpty()
                Result.success(
                    SocialPublishOutcome(
                        directPublished = true,
                        platformPostId = publishId,
                        publishedUrl = "",
                        message = "Submitted to TikTok Content Posting API (publish_id=$publishId)"
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun stageFileToCustomerEndpoint(endpointBase: String, videoFile: File): String {
        val targetUrl = "${endpointBase.trimEnd('/')}/${videoFile.name}"
        val req = Request.Builder()
            .url(targetUrl)
            .put(videoFile.asRequestBody("video/mp4".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Staging upload failed (HTTP ${resp.code}) at $targetUrl")
            }
        }
        return targetUrl
    }

    fun launchManualShareWorkflow(videoFile: File, caption: String) {
        if (!videoFile.exists()) return
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, videoFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Publish via Social App").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}

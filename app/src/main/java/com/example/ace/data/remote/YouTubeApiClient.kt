package com.example.ace.data.remote

import com.example.ace.data.local.KeystoreVault
import com.example.ace.data.model.VisibilityMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class YouTubeVideoMetric(
    val videoId: String,
    val title: String,
    val channelId: String,
    val channelTitle: String,
    val publishedAt: String,
    val views: Long,
    val likes: Long,
    val comments: Long,
    val subscriberCount: Long,
    val engagementRatioPercent: Double,
    val viewsPerSubRatio: Double,
    val isMeasured: Boolean = true
)

data class YouTubeUploadResult(
    val videoId: String,
    val watchUrl: String
)

data class YouTubeAnalyticsMetrics(
    val views: Long,
    val watchTimeMinutes: Double,
    val avgViewDurationSec: Double,
    val likes: Long,
    val comments: Long,
    val shares: Long,
    val subscribersGained: Long
)

class YouTubeApiClient(private val vault: KeystoreVault) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    suspend fun searchAndAnalyzeNiche(
        userId: String,
        query: String,
        maxResults: Int = 8
    ): Result<List<YouTubeVideoMetric>> = withContext(Dispatchers.IO) {
        try {
            val apiKey = vault.getSecret(userId, KeystoreVault.KEY_YOUTUBE_API_KEY)
                ?: return@withContext Result.failure(
                    IllegalStateException("Customer YouTube Data API key is not configured in Integrations.")
                )
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&order=viewCount&maxResults=$maxResults&q=$encodedQuery&key=$apiKey"
            val searchReq = Request.Builder().url(searchUrl).get().build()
            val videoIds = mutableListOf<String>()
            val channelIds = mutableSetOf<String>()

            httpClient.newCall(searchReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext Result.failure(
                    IllegalStateException("YouTube search.list HTTP ${resp.code}: ${raw.take(200)}")
                )
                val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val vid = item.optJSONObject("id")?.optString("videoId").orEmpty()
                    val cid = item.optJSONObject("snippet")?.optString("channelId").orEmpty()
                    if (vid.isNotBlank()) videoIds.add(vid)
                    if (cid.isNotBlank()) channelIds.add(cid)
                }
            }
            if (videoIds.isEmpty()) return@withContext Result.success(emptyList())

            // Batch channels.list for subscriber context (1 quota unit)
            val subMap = mutableMapOf<String, Long>()
            if (channelIds.isNotEmpty()) {
                val cUrl = "https://www.googleapis.com/youtube/v3/channels?part=statistics&id=${channelIds.joinToString(",")}&key=$apiKey"
                httpClient.newCall(Request.Builder().url(cUrl).get().build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val cItems = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items") ?: JSONArray()
                        for (i in 0 until cItems.length()) {
                            val ch = cItems.getJSONObject(i)
                            val cid = ch.optString("id")
                            val subs = ch.optJSONObject("statistics")?.optString("subscriberCount")?.toLongOrNull() ?: 0L
                            subMap[cid] = subs
                        }
                    }
                }
            }

            // Batch videos.list (1 quota unit for up to 50 videos)
            val vUrl = "https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&id=${videoIds.joinToString(",")}&key=$apiKey"
            val results = mutableListOf<YouTubeVideoMetric>()
            httpClient.newCall(Request.Builder().url(vUrl).get().build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext Result.failure(
                    IllegalStateException("YouTube videos.list HTTP ${resp.code}")
                )
                val items = JSONObject(raw).optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val v = items.getJSONObject(i)
                    val snippet = v.getJSONObject("snippet")
                    val stats = v.getJSONObject("statistics")
                    val views = stats.optString("viewCount").toLongOrNull() ?: 0L
                    val likes = stats.optString("likeCount").toLongOrNull() ?: 0L
                    val comments = stats.optString("commentCount").toLongOrNull() ?: 0L
                    val channelId = snippet.optString("channelId")
                    val subs = subMap[channelId] ?: 0L
                    val engagement = if (views > 0) ((likes + comments).toDouble() / views) * 100.0 else 0.0
                    val relPerf = if (subs > 0) views.toDouble() / subs else 0.0
                    results.add(
                        YouTubeVideoMetric(
                            videoId = v.getString("id"),
                            title = snippet.optString("title"),
                            channelId = channelId,
                            channelTitle = snippet.optString("channelTitle"),
                            publishedAt = snippet.optString("publishedAt"),
                            views = views,
                            likes = likes,
                            comments = comments,
                            subscriberCount = subs,
                            engagementRatioPercent = engagement,
                            viewsPerSubRatio = relPerf,
                            isMeasured = true
                        )
                    )
                }
            }
            Result.success(results.sortedByDescending { it.engagementRatioPercent })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadVideoResumable(
        userId: String,
        videoFile: File,
        title: String,
        description: String,
        tags: List<String>,
        visibility: VisibilityMode
    ): Result<YouTubeUploadResult> = withContext(Dispatchers.IO) {
        try {
            val oauthToken = vault.getSecret(userId, KeystoreVault.KEY_YOUTUBE_OAUTH_TOKEN)
                ?: return@withContext Result.failure(
                    IllegalStateException("YouTube OAuth 2.0 Bearer token not connected. Please connect OAuth in Integrations.")
                )
            if (!videoFile.exists() || videoFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("Rendered MP4 file missing"))
            }

            val privacy = when (visibility) {
                VisibilityMode.PUBLIC -> "public"
                VisibilityMode.UNLISTED -> "unlisted"
                else -> "private"
            }

            val metadata = JSONObject().apply {
                put(
                    "snippet",
                    JSONObject().apply {
                        put("title", title.take(100))
                        put("description", description.take(4900))
                        put("tags", JSONArray(tags.take(15)))
                        put("categoryId", "22")
                    }
                )
                put("status", JSONObject().put("privacyStatus", privacy))
            }

            val initReq = Request.Builder()
                .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
                .header("Authorization", "Bearer $oauthToken")
                .header("X-Upload-Content-Length", videoFile.length().toString())
                .header("X-Upload-Content-Type", "video/mp4")
                .post(metadata.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
                .build()

            val uploadUrl = httpClient.newCall(initReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("YouTube resumable init HTTP ${resp.code}: ${resp.body?.string()?.take(200)}")
                }
                resp.header("Location") ?: error("YouTube upload did not return Location header")
            }

            val putReq = Request.Builder()
                .url(uploadUrl.toHttpUrl())
                .header("Authorization", "Bearer $oauthToken")
                .put(videoFile.asRequestBody("video/mp4".toMediaType()))
                .build()

            httpClient.newCall(putReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("YouTube MP4 upload HTTP ${resp.code}: ${raw.take(200)}")
                val id = JSONObject(raw).getString("id")
                Result.success(YouTubeUploadResult(id, "https://www.youtube.com/watch?v=$id"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchVideoAnalytics(userId: String, videoId: String): Result<YouTubeAnalyticsMetrics> =
        withContext(Dispatchers.IO) {
            try {
                val oauthToken = vault.getSecret(userId, KeystoreVault.KEY_YOUTUBE_OAUTH_TOKEN)
                    ?: return@withContext Result.failure(IllegalStateException("YouTube OAuth token missing"))
                val url = "https://youtubeanalytics.googleapis.com/v2/reports" +
                    "?ids=channel==MINE&startDate=2025-01-01&endDate=2027-12-31" +
                    "&metrics=views,estimatedMinutesWatched,averageViewDuration,likes,comments,shares,subscribersGained" +
                    "&filters=video==$videoId"
                val req = Request.Builder().url(url).header("Authorization", "Bearer $oauthToken").get().build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) return@withContext Result.failure(
                        IllegalStateException("YouTube Analytics HTTP ${resp.code}")
                    )
                    val rows = JSONObject(raw).optJSONArray("rows")
                    if (rows == null || rows.length() == 0) {
                        return@withContext Result.success(YouTubeAnalyticsMetrics(0, 0.0, 0.0, 0, 0, 0, 0))
                    }
                    val row = rows.getJSONArray(0)
                    Result.success(
                        YouTubeAnalyticsMetrics(
                            views = row.optLong(0, 0L),
                            watchTimeMinutes = row.optDouble(1, 0.0),
                            avgViewDurationSec = row.optDouble(2, 0.0),
                            likes = row.optLong(3, 0L),
                            comments = row.optLong(4, 0L),
                            shares = row.optLong(5, 0L),
                            subscribersGained = row.optLong(6, 0L)
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun testConnection(userId: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val apiKey = vault.getSecret(userId, KeystoreVault.KEY_YOUTUBE_API_KEY)
            val oauth = vault.getSecret(userId, KeystoreVault.KEY_YOUTUBE_OAUTH_TOKEN)
            if (!oauth.isNullOrBlank()) {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true")
                    .header("Authorization", "Bearer $oauth")
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items")
                        val title = items?.optJSONObject(0)?.optJSONObject("snippet")?.optString("title") ?: "Channel"
                        return@withContext Result.success("YouTube OAuth verified ($title)")
                    }
                }
            }
            if (!apiKey.isNullOrBlank()) {
                val req = Request.Builder()
                    .url("https://www.googleapis.com/youtube/v3/videos?part=id&chart=mostPopular&maxResults=1&key=$apiKey")
                    .get().build()
                httpClient.newCall(req).execute().use { resp ->
                    return@withContext if (resp.isSuccessful) {
                        Result.success("YouTube Data API Key verified (Research enabled)")
                    } else {
                        Result.failure(IllegalStateException("YouTube Data API HTTP ${resp.code}"))
                    }
                }
            }
            Result.failure(IllegalStateException("No YouTube API key or OAuth token configured"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

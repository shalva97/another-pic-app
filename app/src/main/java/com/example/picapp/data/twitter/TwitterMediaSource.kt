package com.example.picapp.data.twitter

import com.example.picapp.data.MediaSource
import com.example.picapp.data.model.MediaItem
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Fetches bookmarks and liked tweets from X using cookie-based auth
 * against the internal GraphQL API — the same requests the web app makes.
 *
 * Auth: auth_token cookie + ct0 CSRF token (copy from browser DevTools).
 * API:  https://x.com/i/api/graphql/{queryId}/{operation}
 */
class TwitterMediaSource(
    private val authToken: String,
    private val ct0: String,
    private val mode: Mode = Mode.BOOKMARKS
) : MediaSource {

    enum class Mode { BOOKMARKS, LIKES }

    // Hardcoded fallback query IDs from twitter-cli's FALLBACK_QUERY_IDS
    private companion object {
        const val BEARER =
            "AAAAAAAAAAAAAAAAAAAAANRILgAAAAAAnNwIzUejRCOuH5E6I8xnZz4puTs" +
            "%3D1Zv7ttfk8LF81IUq16cHjhLTvJu4FA33AGWWjCpTnA"
        const val QUERY_ID_BOOKMARKS = "2neUNDqrrFzbLui8yallcQ"
        const val QUERY_ID_LIKES = "lIDpu_NWL7_VhimGGt0o6A"
        const val QUERY_ID_DELETE_BOOKMARK = "Wlmlj2-xzyS1GN3a6cj-mQ"
        const val CHROME_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"

        // Feature flags — compact (false values omitted) from twitter-cli's _DEFAULT_FEATURES
        val FEATURES = mapOf(
            "responsive_web_graphql_exclude_directive_enabled" to true,
            "creator_subscriptions_tweet_preview_api_enabled" to true,
            "responsive_web_graphql_timeline_navigation_enabled" to true,
            "c9s_tweet_anatomy_moderator_badge_enabled" to true,
            "tweetypie_unmention_optimization_enabled" to true,
            "responsive_web_edit_tweet_api_enabled" to true,
            "graphql_is_translatable_rweb_tweet_is_translatable_enabled" to true,
            "view_counts_everywhere_api_enabled" to true,
            "longform_notetweets_consumption_enabled" to true,
            "responsive_web_twitter_article_tweet_consumption_enabled" to true,
            "longform_notetweets_rich_text_read_enabled" to true,
            "longform_notetweets_inline_media_enabled" to true,
            "rweb_video_timestamps_enabled" to true,
            "responsive_web_media_download_video_enabled" to true,
            "freedom_of_speech_not_reach_fetch_enabled" to true,
            "standardized_nudges_misinfo" to true
        )
    }

    private val client: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()
    }

    /** Validates credentials by fetching the account list. Throws on failure. */
    fun validateCredentials() {
        fetchMyUserId() // throws if auth fails
    }

    /**
     * Removes a tweet from the authenticated user's bookmarks.
     * [tweetId] is the tweet's rest_id (sourcePostId on MediaItem).
     */
    fun deleteBookmark(tweetId: String) {
        val body = buildJsonObject {
            put("variables", buildJsonObject { put("tweet_id", tweetId) })
            put("queryId", QUERY_ID_DELETE_BOOKMARK)
        }
        makePostRequest(
            url = "https://x.com/i/api/graphql/$QUERY_ID_DELETE_BOOKMARK/DeleteBookmark",
            body = body.toString()
        )
    }

    // Cached user ID so we don't re-fetch it on every page
    private var cachedUserId: String? = null

    /**
     * Fetches a single page of media items.
     * Returns the items from this page plus the cursor to pass for the next page
     * (null if there are no more pages).
     */
    fun fetchNextPage(cursor: String?): Pair<List<MediaItem>, String?> {
        val userId = if (mode == Mode.LIKES) {
            cachedUserId ?: fetchMyUserId().also { cachedUserId = it }
        } else null
        val (tweets, nextCursor) = fetchPage(cursor, userId)
        val items = tweets.flatMap { it.toMediaItems() }
        return Pair(items, nextCursor)
    }

    override suspend fun fetchMediaItems(): Result<List<MediaItem>> = runCatching {
        val allItems = mutableListOf<MediaItem>()
        var cursor: String? = null
        val userId = if (mode == Mode.LIKES) fetchMyUserId() else null

        do {
            val (tweets, nextCursor) = fetchPage(cursor, userId)
            tweets.flatMap { it.toMediaItems() }.forEach { allItems.add(it) }
            cursor = nextCursor
        } while (cursor != null)

        allItems
    }

    private fun fetchMyUserId(): String {
        val url = "https://x.com/i/api/1.1/account/multi/list.json"
        val response = makeRequest(url)
        // New format: {"users": [{"screen_name": ..., "user_id": ...}]}
        // Old format: [{"user": {"id_str": ...}}]
        return try {
            val obj = JSONObject(response)
            val users = obj.optJSONArray("users")
            if (users != null && users.length() > 0) {
                val user = users.getJSONObject(0)
                user.optString("user_id").takeIf { it.isNotBlank() }
                    ?: error("user_id missing from account/multi/list response")
            } else {
                error("Unexpected account/multi/list format")
            }
        } catch (e: Exception) {
            // Try old list format
            val arr = JSONArray(response)
            arr.getJSONObject(0).getJSONObject("user").getString("id_str")
        }
    }

    private fun fetchPage(cursor: String?, userId: String?): Pair<List<ParsedTweet>, String?> {
        val url = buildUrl(cursor, userId)
        val responseBody = makeRequest(url)
        val json = JSONObject(responseBody)
        return parseGraphQLTimeline(json, cursor)
    }

    private fun buildUrl(cursor: String?, userId: String?): String {
        val (queryId, operation, variables) = when (mode) {
            Mode.BOOKMARKS -> Triple(
                QUERY_ID_BOOKMARKS,
                "Bookmarks",
                buildJsonObject {
                    put("count", if (cursor != null) 40 else 50)
                    if (cursor != null) put("cursor", cursor)
                }
            )
            Mode.LIKES -> Triple(
                QUERY_ID_LIKES,
                "Likes",
                buildJsonObject {
                    put("userId", userId!!)
                    put("count", if (cursor != null) 40 else 50)
                    put("includePromotedContent", false)
                    put("withClientEventToken", false)
                    put("withBirdwatchNotes", false)
                    put("withVoice", true)
                    if (cursor != null) put("cursor", cursor)
                }
            )
        }

        val featuresJson = JSONObject(FEATURES).toString()
        return "https://x.com/i/api/graphql/$queryId/$operation" +
            "?variables=${URLEncoder.encode(variables.toString(), "UTF-8")}" +
            "&features=${URLEncoder.encode(featuresJson, "UTF-8")}"
    }

    private fun makePostRequest(url: String, body: String) {
        val cookieStr = "auth_token=$authToken; ct0=$ct0"
        val requestBody = body.toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .header("Authorization", "Bearer $BEARER")
            .header("Cookie", cookieStr)
            .header("X-Csrf-Token", ct0)
            .header("X-Twitter-Active-User", "yes")
            .header("X-Twitter-Auth-Type", "OAuth2Session")
            .header("Content-Type", "application/json")
            .header("User-Agent", CHROME_UA)
            .header("Origin", "https://x.com")
            .header("Referer", "https://x.com/")
            .header("Accept", "*/*")
            .header("sec-ch-ua", "\"Chromium\";v=\"133\", \"Not(A:Brand\";v=\"99\", \"Google Chrome\";v=\"133\"")
            .header("sec-ch-ua-mobile", "?0")
            .header("sec-ch-ua-platform", "\"macOS\"")
            .header("Sec-Fetch-Dest", "empty")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Site", "same-origin")
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: error("Empty response body")
        if (!response.isSuccessful) error("HTTP ${response.code}: $responseBody")
    }

    private fun makeRequest(url: String): String {
        val cookieStr = "auth_token=$authToken; ct0=$ct0"
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Authorization", "Bearer $BEARER")
            .header("Cookie", cookieStr)
            .header("X-Csrf-Token", ct0)
            .header("X-Twitter-Active-User", "yes")
            .header("X-Twitter-Auth-Type", "OAuth2Session")
            .header("User-Agent", CHROME_UA)
            .header("Origin", "https://x.com")
            .header("Referer", "https://x.com/")
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("sec-ch-ua", "\"Chromium\";v=\"133\", \"Not(A:Brand\";v=\"99\", \"Google Chrome\";v=\"133\"")
            .header("sec-ch-ua-mobile", "?0")
            .header("sec-ch-ua-platform", "\"macOS\"")
            .header("Sec-Fetch-Dest", "empty")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Site", "same-origin")
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: error("Empty response body")
        if (!response.isSuccessful) error("HTTP ${response.code}: $body")
        return body
    }

    /**
     * Parses a GraphQL timeline response into tweets + next cursor.
     * Mirrors twitter-cli's parse_timeline_response() logic.
     */
    private fun parseGraphQLTimeline(json: JSONObject, currentCursor: String?): Pair<List<ParsedTweet>, String?> {
        val instructions = getInstructions(json) ?: return Pair(emptyList(), null)

        val tweets = mutableListOf<ParsedTweet>()
        var nextCursor: String? = null

        for (i in 0 until instructions.length()) {
            val instruction = instructions.getJSONObject(i)
            val entries = instruction.optJSONArray("entries") ?: continue

            for (j in 0 until entries.length()) {
                val entry = entries.getJSONObject(j)
                val content = entry.optJSONObject("content") ?: continue

                // Extract bottom cursor for pagination
                if (content.optString("cursorType") == "Bottom") {
                    nextCursor = content.optString("value").takeIf { it.isNotBlank() }
                }

                // Extract tweet from itemContent
                val itemContent = content.optJSONObject("itemContent")
                if (itemContent != null) {
                    parseTweetResult(
                        itemContent.optJSONObject("tweet_results")?.optJSONObject("result")
                    )?.let { tweets.add(it) }
                }

                // Handle module items (grouped entries)
                val items = content.optJSONArray("items")
                if (items != null) {
                    for (k in 0 until items.length()) {
                        val nested = items.getJSONObject(k)
                        parseTweetResult(
                            nested.optJSONObject("item")
                                ?.optJSONObject("itemContent")
                                ?.optJSONObject("tweet_results")
                                ?.optJSONObject("result")
                        )?.let { tweets.add(it) }
                    }
                }
            }
        }

        // Stop pagination if cursor didn't advance
        val resolvedNextCursor = if (nextCursor == currentCursor) null else nextCursor
        return Pair(tweets, resolvedNextCursor)
    }

    private fun getInstructions(json: JSONObject): JSONArray? {
        val data = json.optJSONObject("data") ?: return null
        return when (mode) {
            Mode.BOOKMARKS ->
                data.optJSONObject("bookmark_timeline")
                    ?.optJSONObject("timeline")
                    ?.optJSONArray("instructions")
                    ?: data.optJSONObject("bookmark_timeline_v2")
                        ?.optJSONObject("timeline")
                        ?.optJSONArray("instructions")
            Mode.LIKES ->
                data.optJSONObject("user")
                    ?.optJSONObject("result")
                    ?.optJSONObject("timeline")
                    ?.optJSONObject("timeline")
                    ?.optJSONArray("instructions")
                    ?: data.optJSONObject("user")
                        ?.optJSONObject("result")
                        ?.optJSONObject("timeline_v2")
                        ?.optJSONObject("timeline")
                        ?.optJSONArray("instructions")
        }
    }

    /**
     * Parses a TweetResult object. Handles TweetWithVisibilityResults wrapper.
     * Mirrors twitter-cli's parse_tweet_result().
     */
    private fun parseTweetResult(result: JSONObject?): ParsedTweet? {
        result ?: return null

        // Unwrap TweetWithVisibilityResults
        val tweetData = if (result.optString("__typename") == "TweetWithVisibilityResults") {
            result.optJSONObject("tweet") ?: return null
        } else {
            result
        }

        if (tweetData.optString("__typename") == "TweetTombstone") return null

        val legacy = tweetData.optJSONObject("legacy") ?: return null
        val tweetId = tweetData.optString("rest_id").takeIf { it.isNotBlank() } ?: return null

        // Handle retweets — use the original tweet's media
        val retweetResult = legacy.optJSONObject("retweeted_status_result")?.optJSONObject("result")
        val actualLegacy = if (retweetResult != null) {
            retweetResult.optJSONObject("legacy") ?: legacy
        } else {
            legacy
        }

        val media = extractMedia(actualLegacy)
        if (media.isEmpty()) return null  // Skip tweets without media

        val text = tweetData.optJSONObject("note_tweet")
            ?.optJSONObject("note_tweet_results")
            ?.optJSONObject("result")
            ?.optString("text")
            ?.takeIf { it.isNotBlank() }
            ?: actualLegacy.optString("full_text", "")

        return ParsedTweet(id = tweetId, text = text, media = media)
    }

    /**
     * Extracts media items from tweet legacy data.
     * Mirrors twitter-cli's _extract_media().
     */
    private fun extractMedia(legacy: JSONObject): List<ParsedMedia> {
        val mediaArray = legacy.optJSONObject("extended_entities")
            ?.optJSONArray("media")
            ?: return emptyList()

        val result = mutableListOf<ParsedMedia>()
        for (i in 0 until mediaArray.length()) {
            val item = mediaArray.getJSONObject(i)
            val type = item.optString("type")
            val originalInfo = item.optJSONObject("original_info")
            val width = originalInfo?.optInt("width") ?: 0
            val height = originalInfo?.optInt("height") ?: 0

            when (type) {
                "photo" -> {
                    val url = item.optString("media_url_https").takeIf { it.isNotBlank() }
                        ?: continue
                    result.add(ParsedMedia(
                        type = "photo",
                        thumbnailUrl = url,
                        videoUrl = null,
                        width = width,
                        height = height,
                        durationMs = 0L
                    ))
                }
                "video", "animated_gif" -> {
                    val thumbnailUrl = item.optString("media_url_https").takeIf { it.isNotBlank() }
                        ?: continue
                    val variants = item.optJSONObject("video_info")
                        ?.optJSONArray("variants")
                        ?: continue

                    // Pick highest-bitrate mp4 variant (mirrors twitter-cli logic)
                    var bestUrl: String? = null
                    var bestBitrate = -1
                    for (j in 0 until variants.length()) {
                        val v = variants.getJSONObject(j)
                        if (v.optString("content_type") == "video/mp4") {
                            val bitrate = v.optInt("bitrate", 0)
                            if (bitrate > bestBitrate) {
                                bestBitrate = bitrate
                                bestUrl = v.optString("url")
                            }
                        }
                    }
                    val videoUrl = bestUrl?.takeIf { it.isNotBlank() } ?: continue

                    val durationMs = item.optJSONObject("video_info")
                        ?.optLong("duration_millis") ?: 0L

                    result.add(ParsedMedia(
                        type = type,
                        thumbnailUrl = thumbnailUrl,
                        videoUrl = videoUrl,
                        width = width,
                        height = height,
                        durationMs = durationMs
                    ))
                }
            }
        }
        return result
    }

    private fun ParsedTweet.toMediaItems(): List<MediaItem> =
        media.map { m ->
            MediaItem(
                id = "twitter_${id}_${m.thumbnailUrl.hashCode()}",
                type = when (m.type) {
                    "video" -> MediaItem.MediaType.VIDEO
                    "animated_gif" -> MediaItem.MediaType.ANIMATED_GIF
                    else -> MediaItem.MediaType.PHOTO
                },
                thumbnailUrl = m.thumbnailUrl,
                videoUrl = m.videoUrl,
                sourceText = text,
                sourcePostId = id,
                source = MediaItem.Source.TWITTER,
                width = m.width,
                height = m.height,
                durationMs = m.durationMs,
                postUrl = "https://x.com/i/web/status/$id"
            )
        }
}

// Helper to build JSONObject with a DSL-like syntax
private fun buildJsonObject(block: JSONObject.() -> Unit): JSONObject =
    JSONObject().apply(block)

package com.example.picapp.data.twitter

// GraphQL response is deeply nested — we parse it manually with JsonObject
// rather than mapping to rigid data classes. These are lightweight helpers
// for the parts of the response we care about.

data class ParsedTweet(
    val id: String,
    val text: String,
    val media: List<ParsedMedia>
)

data class ParsedMedia(
    val type: String,           // "photo", "video", "animated_gif"
    val thumbnailUrl: String,   // direct URL for photo; preview_image_url for video/gif
    val videoUrl: String?,      // highest-bitrate mp4 for video/gif; null for photo
    val width: Int,
    val height: Int,
    val durationMs: Long
)

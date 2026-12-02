package com.example.picapp.data.model

data class MediaItem(
    val id: String,
    val type: MediaType,
    val thumbnailUrl: String,
    val videoUrl: String? = null,
    val sourceText: String? = null,
    val sourcePostId: String,
    val source: Source,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val postUrl: String? = null
) {
    enum class MediaType { PHOTO, VIDEO, ANIMATED_GIF }
    enum class Source { TWITTER, REDDIT, INSTAGRAM }
}

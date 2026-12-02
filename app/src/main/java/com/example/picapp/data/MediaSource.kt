package com.example.picapp.data

import com.example.picapp.data.model.MediaItem

interface MediaSource {
    suspend fun fetchMediaItems(): Result<List<MediaItem>>
}

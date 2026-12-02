package com.example.picapp.ui.viewer

import androidx.lifecycle.ViewModel
import com.example.picapp.data.MediaItemCache
import com.example.picapp.data.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class ViewerViewModel : ViewModel() {

    private val items: List<MediaItem> get() = MediaItemCache.items

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex

    val totalCount: Int get() = items.size

    fun initialize(startIndex: Int) {
        _currentIndex.value = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    }

    fun currentItem(): MediaItem? = items.getOrNull(_currentIndex.value)

    fun goToPrevious() {
        if (_currentIndex.value > 0) _currentIndex.value--
    }

    fun goToNext() {
        if (_currentIndex.value < items.lastIndex) _currentIndex.value++
    }
}

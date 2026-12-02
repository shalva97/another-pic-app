package com.example.picapp.ui.gallery

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.picapp.data.MediaItemCache
import com.example.picapp.data.TokenRepository
import com.example.picapp.data.model.MediaItem
import com.example.picapp.data.twitter.TwitterMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class GalleryUiState(
    val items: List<MediaItem> = emptyList(),
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val error: String? = null
)

class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenRepo = TokenRepository(application)

    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState

    private var nextCursor: String? = null
    private var source: TwitterMediaSource? = null

    init {
        loadInitial()
    }

    fun loadInitial() {
        val authToken = tokenRepo.getAuthToken()
        val ct0 = tokenRepo.getCt0()
        if (authToken == null || ct0 == null) {
            _uiState.value = GalleryUiState(error = "No credentials saved")
            return
        }
        source = TwitterMediaSource(authToken, ct0, TwitterMediaSource.Mode.LIKES)
        nextCursor = null
        _uiState.value = GalleryUiState(isLoadingInitial = true)

        viewModelScope.launch(Dispatchers.IO) {
            runCatching { source!!.fetchNextPage(null) }
                .onSuccess { (items, cursor) ->
                    nextCursor = cursor
                    MediaItemCache.items = items
                    _uiState.value = GalleryUiState(
                        items = items,
                        hasMore = cursor != null
                    )
                }
                .onFailure { e ->
                    _uiState.value = GalleryUiState(
                        error = e.message?.take(200) ?: "Failed to load"
                    )
                }
        }
    }

    fun deleteBookmark(tweetId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { source?.deleteBookmark(tweetId) }
                .onSuccess {
                    // Remove all items from this tweet immediately from the list
                    val updated = _uiState.value.items.filter { it.sourcePostId != tweetId }
                    MediaItemCache.items = updated
                    _uiState.value = _uiState.value.copy(items = updated)
                }
            // Silently ignore failures — item stays in list if delete fails
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoadingMore || state.isLoadingInitial || !state.hasMore) return
        val cursor = nextCursor ?: return

        _uiState.value = state.copy(isLoadingMore = true)

        viewModelScope.launch(Dispatchers.IO) {
            runCatching { source!!.fetchNextPage(cursor) }
                .onSuccess { (newItems, newCursor) ->
                    nextCursor = newCursor
                    val combined = _uiState.value.items + newItems
                    MediaItemCache.items = combined
                    _uiState.value = _uiState.value.copy(
                        items = combined,
                        isLoadingMore = false,
                        hasMore = newCursor != null
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingMore = false,
                        error = e.message?.take(200) ?: "Failed to load more"
                    )
                }
        }
    }
}

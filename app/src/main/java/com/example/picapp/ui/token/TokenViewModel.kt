package com.example.picapp.ui.token

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.picapp.data.TokenRepository
import com.example.picapp.data.twitter.TwitterMediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed class TokenUiState {
    object Idle : TokenUiState()
    object Loading : TokenUiState()
    object Success : TokenUiState()
    data class Error(val message: String) : TokenUiState()
}

class TokenViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenRepo = TokenRepository(application)

    private val _uiState = MutableStateFlow<TokenUiState>(TokenUiState.Idle)
    val uiState: StateFlow<TokenUiState> = _uiState

    private val _authTokenInput = MutableStateFlow("")
    val authTokenInput: StateFlow<String> = _authTokenInput

    private val _ct0Input = MutableStateFlow("")
    val ct0Input: StateFlow<String> = _ct0Input

    fun onAuthTokenChange(value: String) {
        _authTokenInput.value = value
        clearError()
    }

    fun onCt0Change(value: String) {
        _ct0Input.value = value
        clearError()
    }

    fun onSubmit() {
        val authToken = _authTokenInput.value.trim()
        val ct0 = _ct0Input.value.trim()

        if (authToken.isBlank() || ct0.isBlank()) {
            _uiState.value = TokenUiState.Error("Both fields are required")
            return
        }

        _uiState.value = TokenUiState.Loading
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                // Validate by trying to fetch the user account info
                val source = TwitterMediaSource(authToken, ct0)
                source.validateCredentials()
            }.onSuccess {
                tokenRepo.saveCredentials(authToken, ct0)
                _uiState.value = TokenUiState.Success
            }.onFailure { e ->
                _uiState.value = TokenUiState.Error(
                    e.message?.take(120) ?: "Invalid credentials"
                )
            }
        }
    }

    fun clearError() {
        if (_uiState.value is TokenUiState.Error) _uiState.value = TokenUiState.Idle
    }
}

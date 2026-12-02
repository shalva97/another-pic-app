package com.example.picapp

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.picapp.data.TokenRepository
import com.example.picapp.ui.theme.PicAppTheme
import com.example.picapp.ui.token.TokenViewModel

class MainActivity : ComponentActivity() {

    private val tokenViewModel: TokenViewModel by viewModels()

    // ViewerScreen registers a handler here; null when not in viewer
    var volumeKeyHandler: ((up: Boolean) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val tokenRepository = TokenRepository(applicationContext)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var darkMode by rememberSaveable { mutableStateOf(systemDark) }
            PicAppTheme(darkTheme = darkMode) {
                AppNavigation(
                    tokenRepository = tokenRepository,
                    tokenViewModel = tokenViewModel,
                    darkMode = darkMode,
                    onToggleDarkMode = { darkMode = !darkMode }
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val handler = volumeKeyHandler
        if (handler != null) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> { handler(true); return true }
                KeyEvent.KEYCODE_VOLUME_DOWN -> { handler(false); return true }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

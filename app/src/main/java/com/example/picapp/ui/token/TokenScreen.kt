package com.example.picapp.ui.token

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun TokenScreen(
    viewModel: TokenViewModel,
    onTokenSaved: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authTokenInput by viewModel.authTokenInput.collectAsStateWithLifecycle()
    val ct0Input by viewModel.ct0Input.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState is TokenUiState.Success) onTokenSaved()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(48.dp))

            Text("PicApp", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Enter your X cookies to sign in.\n\nOpen x.com in your browser → DevTools → Application → Cookies → copy auth_token and ct0.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))

            val isError = uiState is TokenUiState.Error
            val isLoading = uiState is TokenUiState.Loading

            OutlinedTextField(
                value = authTokenInput,
                onValueChange = viewModel::onAuthTokenChange,
                label = { Text("auth_token") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = isError,
                enabled = !isLoading
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = ct0Input,
                onValueChange = viewModel::onCt0Change,
                label = { Text("ct0") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = isError,
                enabled = !isLoading,
                supportingText = {
                    if (isError) {
                        Text((uiState as TokenUiState.Error).message)
                    }
                }
            )

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = viewModel::onSubmit,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Sign in")
                }
            }

            Spacer(Modifier.height(48.dp))
        }
    }
}

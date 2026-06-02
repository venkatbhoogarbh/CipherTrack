package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun PinSetupScreen(
    onSetupComplete: () -> Unit,
    viewModel: PinSetupViewModel = viewModel()
) {
    val uiState = viewModel.uiState

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Section: Header and Messages
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 48.dp)
        ) {
            Text(
                text = "CipherTrack",
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            
            Spacer(modifier = Modifier.height(24.dp))

            val message = when (uiState) {
                is PinSetupUiState.SetupMode -> uiState.message
                is PinSetupUiState.ConfirmMode -> uiState.message
                is PinSetupUiState.Error -> uiState.message
                PinSetupUiState.Success -> "Setup Successful!"
                PinSetupUiState.AlreadyConfigured -> "PIN is already configured."
                else -> ""
            }

            Text(
                text = message,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(32.dp))

            // PIN Dots / Visual Feedback
            PinVisualizer(pinLength = viewModel.currentPinInput.length)
        }

        // Bottom Section: Keypad and Continue
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 24.dp)
        ) {
            ScrambledKeypad(
                layout = viewModel.keypadLayout,
                onKeyClick = { viewModel.onKeyClick(it) },
                onBackspaceClick = { viewModel.onBackspace() },
                onResetClick = { viewModel.onResetLayout() }
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = { viewModel.onContinue(onSetupComplete) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = MaterialTheme.shapes.medium,
                enabled = viewModel.currentPinInput.length >= 4
            ) {
                Text(text = "Continue", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun PinVisualizer(pinLength: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(6) { index ->
            Surface(
                modifier = Modifier.size(16.dp),
                shape = androidx.compose.foundation.shape.CircleShape,
                color = if (index < pinLength) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {}
        }
    }
}

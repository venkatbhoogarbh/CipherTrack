package com.venkatbhoogarbh.CipherTrack

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

class AppLockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Prevent going back during security flow
            }
        })

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize().systemBarsPadding(),
                color = MaterialTheme.colorScheme.background
            ) {
                AppLockScreen(
                    onUnlockSuccess = { isRecovery ->
                        val intent = Intent(this@AppLockActivity, MainActivity::class.java)
                        // Bypassing forced PIN change as requested
                        startActivity(intent)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
fun AppLockScreen(
    onUnlockSuccess: (Boolean) -> Unit,
    viewModel: PinSetupViewModel = viewModel()
) {
    val uiState = viewModel.uiState

    // Auto-verify when 6 digits are reached in Lock mode
    LaunchedEffect(viewModel.currentPinInput) {
        if (viewModel.currentPinInput.length == 6) {
            // Trigger verification; the ViewModel will check if it matches the saved PIN
            viewModel.onContinue(onSuccess = { onUnlockSuccess(viewModel.isUnlockedViaRecovery) })
        }
    }

    LaunchedEffect(uiState) {
        if (uiState is PinSetupUiState.Success) {
            onUnlockSuccess(viewModel.isUnlockedViaRecovery)
        }
    }

    val headerText = when (uiState) {
        is PinSetupUiState.AlreadyConfigured -> "App Locked"
        is PinSetupUiState.RecoveryKeyMode -> "Recovery Setup"
        is PinSetupUiState.RecoveryEntryMode -> if (uiState.isForced) "Access Revoked" else "Account Recovery"
        is PinSetupUiState.LockoutMode -> "Temporary Lockout"
        else -> "Security Setup"
    }

    val messageText = when (uiState) {
        is PinSetupUiState.SetupMode -> uiState.message
        is PinSetupUiState.ConfirmMode -> uiState.message
        is PinSetupUiState.RecoveryKeyMode -> "Save this key in a safe place. You will need it if you forget your PIN."
        is PinSetupUiState.RecoveryEntryMode -> uiState.message
        is PinSetupUiState.LockoutMode -> "Too many failed attempts. Try again later."
        is PinSetupUiState.Error -> uiState.message
        is PinSetupUiState.AlreadyConfigured -> "Enter PIN to continue"
        else -> "Welcome to CipherTrack"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = when (uiState) {
                is PinSetupUiState.RecoveryKeyMode, is PinSetupUiState.RecoveryEntryMode -> Icons.Default.VpnKey
                is PinSetupUiState.SuccessPage -> Icons.Default.Lock // Keep it simple or hide it
                else -> Icons.Default.Lock
            },
            contentDescription = null,
            modifier = Modifier.size(if (uiState is PinSetupUiState.SuccessPage) 0.dp else 64.dp), // Hide icon in SuccessPage
            tint = MaterialTheme.colorScheme.primary
        )

        if (uiState !is PinSetupUiState.SuccessPage) {
            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = headerText,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = messageText,
                fontSize = 16.sp,
                color = if (uiState is PinSetupUiState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        
        if (uiState is PinSetupUiState.SetupMode) {
            Text(
                text = "Secure your local data vault! CipherTrack operates entirely offline to guarantee your absolute privacy, meaning your PIN safely stays right here on your device.\n" +
                        "\n" +
                        "⚠\uFE0F Quick Tip: The keypad layout randomizes on each screen to protect your PIN from shoulder-checking. Take your time entering your numbers during setup and confirmation!\n", // Or use stringResource(R.string.pin_setup_hint)
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(48.dp))

        when (uiState) {
            is PinSetupUiState.SuccessPage -> {
                SuccessScreen(onUnlockSuccess = { onUnlockSuccess(viewModel.isUnlockedViaRecovery) })
            }
            is PinSetupUiState.RecoveryKeyMode -> {
                RecoveryKeyLayout(viewModel)
            }
            is PinSetupUiState.RecoveryEntryMode -> {
                RecoveryEntryLayout(viewModel)
            }
            is PinSetupUiState.LockoutMode -> {
                LockoutLayout(viewModel)
            }
            else -> {
                PinEntryLayout(viewModel)
                
                if (uiState is PinSetupUiState.AlreadyConfigured || uiState is PinSetupUiState.Error) {
                    Spacer(modifier = Modifier.height(24.dp))
                    TextButton(onClick = { viewModel.onForgotPin() }) {
                        Text("Forgot PIN?")
                    }
                }
            }
        }
    }
}

@Composable
fun PinEntryLayout(viewModel: PinSetupViewModel) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PinVisualizer(pinLength = viewModel.currentPinInput.length)
        Spacer(modifier = Modifier.height(48.dp))
        ScrambledKeypad(
            layout = viewModel.keypadLayout,
            onKeyClick = { viewModel.onKeyClick(it) },
            onBackspaceClick = { viewModel.onBackspace() },
            onResetClick = { viewModel.onResetLayout() }
        )
    }
}

@Composable
fun RecoveryKeyLayout(viewModel: PinSetupViewModel) {
    val uiState = viewModel.uiState as? PinSetupUiState.RecoveryKeyMode ?: return
    val context = androidx.compose.ui.platform.LocalContext.current

    val isVerified = uiState.spotCheckPositions.indices.all { i ->
        val pos = uiState.spotCheckPositions[i]
        val expected = uiState.recoveryKey[pos - 1].toString()
        viewModel.recoveryVerificationInputs[i] == expected
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Your Recovery Key",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Text(
                text = uiState.hyphenatedKey,
                fontSize = 16.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp)
            )
        }

        Button(
            onClick = {
                SecurityUtils.saveKeyToFile(context, uiState.hyphenatedKey)
                viewModel.onDownloadComplete()
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Download Key")
        }

        Text(
            text = "Verify your download",
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Text(
            text = "Enter characters at positions: ${uiState.spotCheckPositions.joinToString(", ")}",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(bottom = 32.dp)
        ) {
            repeat(3) { i ->
                OutlinedTextField(
                    value = viewModel.recoveryVerificationInputs[i],
                    onValueChange = { 
                        if (it.length <= 1) viewModel.onRecoveryVerificationChange(i, it)
                    },
                    modifier = Modifier.width(64.dp),
                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Bold),
                    singleLine = true
                )
            }
        }

        Button(
            onClick = { viewModel.onContinue(onSuccess = {}) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            enabled = viewModel.isKeyDownloaded && isVerified
        ) {
            Text("Finish Setup")
        }
    }
}

@Composable
fun LockoutLayout(viewModel: PinSetupViewModel) {
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.updateLockoutTime()
            kotlinx.coroutines.delay(1000)
        }
    }

    val minutes = (viewModel.remainingLockoutTime / 1000) / 60
    val seconds = (viewModel.remainingLockoutTime / 1000) % 60
    val timeString = "%02d:%02d".format(minutes, seconds)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = timeString,
            fontSize = 48.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Text(
            text = "Please wait before trying again.",
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        )
    }
}

@Composable
fun RecoveryEntryLayout(viewModel: PinSetupViewModel) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OutlinedTextField(
            value = viewModel.recoveryKeyInput,
            onValueChange = { viewModel.onRecoveryKeyInputChange(it) },
            label = { Text("Recovery Key") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            maxLines = 3,
            placeholder = { Text("XXXXX-XXXXX-...") }
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = { viewModel.onContinue(onSuccess = {}) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            enabled = viewModel.recoveryKeyInput.isNotBlank()
        ) {
            Text("Login with Recovery Key")
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        TextButton(onClick = { viewModel.onBackToLogin() }) {
            Text("Back to PIN Login")
        }
    }
}

@Composable
fun SuccessScreen(onUnlockSuccess: () -> Unit) {
    var timeLeft by remember { mutableIntStateOf(3) }

    LaunchedEffect(Unit) {
        while (timeLeft > 0) {
            kotlinx.coroutines.delay(1000)
            timeLeft--
        }
        onUnlockSuccess()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "🎉 You're All Set!",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Your PIN has been successfully configured and your Recovery Key has been downloaded.",
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(32.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SuccessCheckItem("PIN secured")
            SuccessCheckItem("PIN confirmed")
            SuccessCheckItem("Recovery Key saved")
        }

        Spacer(modifier = Modifier.height(48.dp))

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Important: Keep your Recovery Key in a safe place. It may be required to login if you forget your PIN.",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(16.dp),
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(32.dp))


        Text(
            text = "Redirecting in $timeLeft...",
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun SuccessCheckItem(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = "✅",
            fontSize = 20.sp
        )
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}


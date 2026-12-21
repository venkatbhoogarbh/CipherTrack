package com.venkatbhoogarbh.CipherTrack

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/**
 * UI State for the PIN Setup and App Lock flow.
 */
sealed class PinSetupUiState {
    data class SetupMode(val message: String = "Create a 6-digit PIN") : PinSetupUiState()
    data class ConfirmMode(val message: String = "Confirm your 6-digit PIN") : PinSetupUiState()
    data class RecoveryKeyMode(val recoveryKey: String, val hyphenatedKey: String, val spotCheckPositions: List<Int>) : PinSetupUiState()
    data class RecoveryEntryMode(val message: String = "Enter your Recovery Key", val isForced: Boolean = false) : PinSetupUiState()
    data class LockoutMode(val lockoutUntilMs: Long) : PinSetupUiState()
    data class Error(val message: String) : PinSetupUiState()
    object Success : PinSetupUiState()
    object SuccessPage : PinSetupUiState()
    object AlreadyConfigured : PinSetupUiState()
}

class PinSetupViewModel : ViewModel() {

    // The current digits entered by the user (PIN) or Recovery Key
    var currentPinInput by mutableStateOf("")
        private set

    // Recovery Key input
    var recoveryKeyInput by mutableStateOf("")
        private set

    // Flag for recovery bypass
    var isUnlockedViaRecovery by mutableStateOf(false)
        private set

    // The state of the UI
    var uiState: PinSetupUiState by mutableStateOf(
        if (SecureStorage.isOnboardingComplete()) PinSetupUiState.AlreadyConfigured 
        else PinSetupUiState.SetupMode()
    )
        private set

    // Keypad layout
    private val keypadEngine = ScrambledKeypadEngine()
    var keypadLayout by mutableStateOf(emptyList<List<Char>>())
        private set

    var remainingLockoutTime by mutableStateOf(0L)
        private set

    init {
        checkLockoutStatus()
        // Initialize keypad layout based on settings
        val shouldShuffle = if (SecureStorage.isOnboardingComplete()) {
            SecureStorage.getUseRandomKeyboard()
        } else {
            true // Always shuffle during initial setup
        }
        keypadEngine.resetAndReshuffle(shouldShuffle)
        keypadLayout = keypadEngine.getLayout()
    }

    // Recovery Key state
    var recoveryVerificationInputs = mutableStateListOf("", "", "")
        private set
    var isKeyDownloaded by mutableStateOf(false)
        private set

    private var firstPinAttempt: String = ""

    private fun generateRecoveryKey(): RecoveryKeyData {
        val chars = ('0'..'9') + ('A'..'Z')
        val secureRandom = java.security.SecureRandom()
        val key = (1..40).map { chars[secureRandom.nextInt(chars.size)] }.joinToString("")
        
        // Format: XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXXX (8 blocks of 5)
        val hyphenated = key.chunked(5).joinToString("-")
        
        // Pick 3 random distinct 1-based positions
        val positions = (1..40).shuffled(secureRandom).take(3).sorted()
        
        return RecoveryKeyData(key, hyphenated, positions)
    }

    data class RecoveryKeyData(val rawKey: String, val hyphenatedKey: String, val positions: List<Int>)

    fun onKeyClick(digit: String) {
        if (uiState is PinSetupUiState.RecoveryKeyMode) return
        
        if (uiState is PinSetupUiState.RecoveryEntryMode) {
            // Keys from scrambled keypad are not used in RecoveryEntryMode which uses text input
            return
        }
        
        if (uiState is PinSetupUiState.Error) {
            uiState = if (SecureStorage.isOnboardingComplete()) 
                PinSetupUiState.AlreadyConfigured else PinSetupUiState.SetupMode()
            currentPinInput = ""
        }

        if (currentPinInput.length < 6) {
            currentPinInput += digit
        }
    }

    fun onBackspace() {
        if (uiState is PinSetupUiState.Error) {
            uiState = if (SecureStorage.isOnboardingComplete()) 
                PinSetupUiState.AlreadyConfigured else PinSetupUiState.SetupMode()
            currentPinInput = ""
            return
        }
        if (currentPinInput.isNotEmpty()) {
            currentPinInput = currentPinInput.dropLast(1)
        }
    }

    fun onResetLayout() {
        val shouldShuffle = if (SecureStorage.isOnboardingComplete()) {
            SecureStorage.getUseRandomKeyboard()
        } else {
            true
        }
        keypadEngine.resetAndReshuffle(shouldShuffle)
        keypadLayout = keypadEngine.getLayout()
    }

    fun onRecoveryVerificationChange(index: Int, value: String) {
        if (index in 0..2) {
            recoveryVerificationInputs[index] = value.uppercase()
        }
    }

    fun onDownloadComplete() {
        isKeyDownloaded = true
    }

    private fun checkLockoutStatus() {
        val remaining = SecureStorage.getRemainingLockoutMs()
        if (remaining > 0) {
            remainingLockoutTime = remaining
            uiState = PinSetupUiState.LockoutMode(System.currentTimeMillis() + remaining)
        } else if (SecureStorage.getFailedAttempts() >= 10) {
            uiState = PinSetupUiState.RecoveryEntryMode("Too many failed attempts. Use Recovery Key.", isForced = true)
        }
    }

    fun updateLockoutTime() {
        val remaining = SecureStorage.getRemainingLockoutMs()
        if (remaining > 0) {
            remainingLockoutTime = remaining
        } else {
            remainingLockoutTime = 0
            if (uiState is PinSetupUiState.LockoutMode) {
                uiState = PinSetupUiState.AlreadyConfigured
            }
        }
    }

    fun onForgotPin() {
        uiState = PinSetupUiState.RecoveryEntryMode()
    }

    fun onBackToLogin() {
        uiState = if (SecureStorage.isOnboardingComplete()) 
            PinSetupUiState.AlreadyConfigured else PinSetupUiState.SetupMode()
        currentPinInput = ""
        onResetLayout()
    }

    fun onRecoveryKeyInputChange(value: String) {
        recoveryKeyInput = value.uppercase()
    }

    fun onContinue(onSuccess: () -> Unit) {
        when (val state = uiState) {
            is PinSetupUiState.AlreadyConfigured -> {
                val remaining = SecureStorage.getRemainingLockoutMs()
                if (remaining > 0) {
                    uiState = PinSetupUiState.LockoutMode(System.currentTimeMillis() + remaining)
                    return
                }

                val savedPin = SecureStorage.getPin()
                if (currentPinInput == savedPin) {
                    SecureStorage.resetFailedAttempts()
                    onSuccess()
                } else {
                    val attempts = SecureStorage.incrementFailedAttempts()
                    when {
                        attempts >= 10 -> {
                            uiState = PinSetupUiState.RecoveryEntryMode("Too many failed attempts. Use Recovery Key.", isForced = true)
                        }
                        attempts >= 5 -> {
                            SecureStorage.setLockout(10 * 60 * 1000)
                            uiState = PinSetupUiState.LockoutMode(System.currentTimeMillis() + (10 * 60 * 1000))
                        }
                        else -> {
                            uiState = PinSetupUiState.Error("Incorrect PIN. ${5 - attempts} attempts left before lockout.")
                        }
                    }
                    currentPinInput = ""
                }
            }
            is PinSetupUiState.SetupMode -> {
                if (currentPinInput.length == 6) {
                    firstPinAttempt = currentPinInput
                    currentPinInput = ""
                    uiState = PinSetupUiState.ConfirmMode()
                    onResetLayout()
                } else {
                    uiState = PinSetupUiState.Error("PIN must be 6 digits.")
                    currentPinInput = ""
                }
            }
            is PinSetupUiState.ConfirmMode -> {
                if (currentPinInput == firstPinAttempt) {
                    SecureStorage.savePin(currentPinInput)
                    val keyData = generateRecoveryKey()
                    uiState = PinSetupUiState.RecoveryKeyMode(keyData.rawKey, keyData.hyphenatedKey, keyData.positions)
                    currentPinInput = ""
                } else {
                    uiState = PinSetupUiState.Error("PINs do not match. Restarting setup.")
                    currentPinInput = ""
                    uiState = PinSetupUiState.SetupMode()
                }
            }
            is PinSetupUiState.RecoveryKeyMode -> {
                val isVerified = state.spotCheckPositions.indices.all { i ->
                    val pos = state.spotCheckPositions[i]
                    val expected = state.recoveryKey[pos - 1].toString()
                    recoveryVerificationInputs[i] == expected
                }
                
                if (isKeyDownloaded && isVerified) {
                    SecureStorage.saveRecoveryKey(state.recoveryKey)
                    uiState = PinSetupUiState.SuccessPage
                    // onSuccess will be called by LaunchedEffect in the SuccessPage
                } else if (!isKeyDownloaded) {
                    uiState = PinSetupUiState.Error("Please download the recovery key first.")
                } else {
                    uiState = PinSetupUiState.Error("Verification failed. Please check the characters.")
                }
            }
            is PinSetupUiState.RecoveryEntryMode -> {
                val savedKey = SecureStorage.getRecoveryKey()
                // Normalize both for comparison (remove hyphens, uppercase)
                val normalizedInput = recoveryKeyInput.replace("-", "").trim()
                val normalizedSaved = savedKey?.replace("-", "")?.trim()
                
                if (normalizedInput.isNotEmpty() && normalizedInput == normalizedSaved) {
                    SecureStorage.resetFailedAttempts()
                    isUnlockedViaRecovery = true
                    uiState = PinSetupUiState.Success
                    onSuccess()
                } else {
                    uiState = PinSetupUiState.Error("Invalid Recovery Key. Please try again.")
                }
            }
            is PinSetupUiState.Error -> {
                // Return to appropriate mode based on where error happened
                uiState = if (SecureStorage.isOnboardingComplete()) 
                    PinSetupUiState.AlreadyConfigured else PinSetupUiState.SetupMode()
            }
            else -> {}
        }
    }
}

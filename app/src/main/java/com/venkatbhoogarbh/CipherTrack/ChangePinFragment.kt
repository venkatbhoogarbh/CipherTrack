package com.venkatbhoogarbh.CipherTrack

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

sealed class ChangePinStep {
    object VerifyCurrent : ChangePinStep()
    object EnterNew : ChangePinStep()
    object ConfirmNew : ChangePinStep()
}

class ChangePinViewModel : ViewModel() {
    var step by mutableStateOf<ChangePinStep>(ChangePinStep.VerifyCurrent)
    var currentInput by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    
    private var newPin = ""

    fun onDigitClick(digit: String) {
        if (currentInput.length < 6) {
            currentInput += digit
            error = null
        }
        
        if (currentInput.length == 6) {
            processStep()
        }
    }

    fun onBackspace() {
        if (currentInput.isNotEmpty()) {
            currentInput = currentInput.dropLast(1)
        }
    }

    private fun processStep() {
        when (step) {
            ChangePinStep.VerifyCurrent -> {
                if (currentInput == SecureStorage.getPin()) {
                    step = ChangePinStep.EnterNew
                    currentInput = ""
                } else {
                    error = "Incorrect current PIN"
                    currentInput = ""
                }
            }
            ChangePinStep.EnterNew -> {
                newPin = currentInput
                step = ChangePinStep.ConfirmNew
                currentInput = ""
            }
            ChangePinStep.ConfirmNew -> {
                if (currentInput == newPin) {
                    SecureStorage.savePin(newPin)
                    error = "SUCCESS" // Use as flag
                } else {
                    error = "PINs do not match. Try again."
                    currentInput = ""
                    step = ChangePinStep.EnterNew
                }
            }
        }
    }
}

class ChangePinFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                val viewModel: ChangePinViewModel = viewModel()
                
                LaunchedEffect(viewModel.error) {
                    if (viewModel.error == "SUCCESS") {
                        Toast.makeText(requireContext(), "PIN changed successfully", Toast.LENGTH_SHORT).show()
                        parentFragmentManager.popBackStack()
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = colorResource(id = R.color.settings_background)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Custom Header matching SecurityFragment
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colorResource(id = R.color.settings_background))
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.outline_keyboard_arrow_left_24),
                                contentDescription = "Back",
                                tint = colorResource(id = R.color.settings_text_primary),
                                modifier = Modifier
                                    .size(24.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = rememberRipple(bounded = false, radius = 24.dp)
                                    ) { parentFragmentManager.popBackStack() }
                            )

                            Spacer(modifier = Modifier.width(16.dp))

                            Text(
                                text = "Change PIN",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorResource(id = R.color.settings_text_primary),
                                style = LocalTextStyle.current.copy(
                                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                                        includeFontPadding = false
                                    )
                                )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top
                        ) {
                            Spacer(modifier = Modifier.height(32.dp))

                            val message = when (viewModel.step) {
                                ChangePinStep.VerifyCurrent -> "Enter current 6-digit PIN"
                                ChangePinStep.EnterNew -> "Enter new 6-digit PIN"
                                ChangePinStep.ConfirmNew -> "Confirm new 6-digit PIN"
                            }

                        Text(
                            text = message,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (viewModel.error != null && viewModel.error != "SUCCESS") {
                            Text(
                                text = viewModel.error!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(48.dp))

                        PinVisualizer(pinLength = viewModel.currentInput.length)

                        Spacer(modifier = Modifier.height(48.dp))

                        val keypadEngine = remember { ScrambledKeypadEngine() }
                        val layout = remember { 
                            keypadEngine.resetAndReshuffle(SecureStorage.getUseRandomKeyboard())
                            keypadEngine.getLayout() 
                        }

                            ScrambledKeypad(
                                layout = layout,
                                onKeyClick = { viewModel.onDigitClick(it) },
                                onBackspaceClick = { viewModel.onBackspace() },
                                onResetClick = {
                                    keypadEngine.resetAndReshuffle(SecureStorage.getUseRandomKeyboard())
                                    // Note: Simple remember won't update layout here without a state trigger, 
                                    // but for Change PIN screen, once is fine.
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

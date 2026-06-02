package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A secure, scrambled keypad UI built with Jetpack Compose.
 *
 * @param layout The 4-row matrix of digits from ScrambledKeypadEngine.
 * @param onKeyClick Callback when a digit is pressed. Returns the digit as a String.
 * @param onBackspaceClick Callback for the Clear/Backspace action.
 * @param onResetClick Callback for the Reset Layout action.
 */
@Composable
fun ScrambledKeypad(
    layout: List<List<Char>>,
    onKeyClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Render the first 3 rows (3 digits each)
        for (i in 0 until 3) {
            if (i < layout.size) {
                KeypadRow(
                    digits = layout[i],
                    onKeyClick = onKeyClick
                )
            }
        }

        // Render the 4th row (Backspace | Final Digit | Reset)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Backspace Button
            ActionButton(
                icon = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Backspace",
                onClick = onBackspaceClick
            )

            // Middle: The final shuffled digit (Row 4, index 0 in the engine's sublist)
            if (layout.size > 3 && layout[3].isNotEmpty()) {
                KeypadButton(
                    digit = layout[3][0],
                    onClick = onKeyClick
                )
            } else {
                // Spacer to maintain alignment if for some reason the digit is missing
                Spacer(modifier = Modifier.size(72.dp))
            }

            // Right: Reset/Shuffle Button
            ActionButton(
                icon = Icons.Default.Refresh,
                contentDescription = "Reset Layout",
                onClick = onResetClick
            )
        }
    }
}

/**
 * Helper composable for a row of standard digit buttons.
 */
@Composable
private fun KeypadRow(
    digits: List<Char>,
    onKeyClick: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        digits.forEach { digit ->
            KeypadButton(digit = digit, onClick = onKeyClick)
        }
    }
}

/**
 * A circular button for digits.
 */
@Composable
private fun KeypadButton(
    digit: Char,
    onClick: (String) -> Unit
) {
    FilledTonalButton(
        onClick = { onClick(digit.toString()) },
        modifier = Modifier.size(72.dp),
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(
            text = digit.toString(),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * A button for actions like Backspace or Reset.
 */
@Composable
private fun ActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.size(72.dp),
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ScrambledKeypadPreview() {
    val engine = ScrambledKeypadEngine()
    MaterialTheme {
        ScrambledKeypad(
            layout = engine.getLayout(),
            onKeyClick = {},
            onBackspaceClick = {},
            onResetClick = {}
        )
    }
}

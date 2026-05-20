package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.venkatbhoogarbh.CipherTrack.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(viewModel: ReportsViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val selectedPeriod by viewModel.selectedPeriod.collectAsState()
    val periodOffset by viewModel.periodOffset.collectAsState()
    
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val isDarkMode = isSystemInDarkTheme()
    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp
    val isTallDevice = screenHeight >= 600.dp

    if (isTallDevice) {
        // Fixed header + scrollable content for tall devices
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            // Fixed Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                ReportsHeader(
                    selectedPeriod = selectedPeriod,
                    onPeriodChange = { viewModel.setPeriod(it) },
                    periodOffset = periodOffset,
                    onOffsetChange = { viewModel.setOffset(it) },
                    dateRange = when (val state = uiState) {
                        is ReportsUiState.Success -> state.dateRange
                        is ReportsUiState.Empty -> state.dateRange
                        else -> ""
                    },
                    colors = colors,
                    typography = typography
                )
            }
            
            // Scrollable Content
            ReportsContent(
                uiState = uiState,
                selectedPeriod = selectedPeriod,
                periodOffset = periodOffset,
                colors = colors,
                typography = typography,
                isDarkMode = isDarkMode,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    } else {
        // Everything scrollable for small devices
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            ReportsHeader(
                selectedPeriod = selectedPeriod,
                onPeriodChange = { viewModel.setPeriod(it) },
                periodOffset = periodOffset,
                onOffsetChange = { viewModel.setOffset(it) },
                dateRange = when (val state = uiState) {
                    is ReportsUiState.Success -> state.dateRange
                    is ReportsUiState.Empty -> state.dateRange
                    else -> ""
                },
                colors = colors,
                typography = typography
            )
            
            ReportsContent(
                uiState = uiState,
                selectedPeriod = selectedPeriod,
                periodOffset = periodOffset,
                colors = colors,
                typography = typography,
                isDarkMode = isDarkMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 80.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportsHeader(
    selectedPeriod: String,
    onPeriodChange: (String) -> Unit,
    periodOffset: Int,
    onOffsetChange: (Int) -> Unit,
    dateRange: String,
    colors: ColorScheme,
    typography: Typography
) {
    // Header
    Text(
        text = "Reports",
        style = typography.headlineMedium,
        color = colors.onBackground,
        modifier = Modifier.padding(bottom = 16.dp)
    )

    // Period selector dropdown
    var expanded by remember { mutableStateOf(false) }
    val periods = listOf("This Week", "This Month", "This Year")

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        OutlinedTextField(
            value = selectedPeriod,
            onValueChange = {},
            readOnly = true,
            label = { Text("Select Period") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outline,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface
            ),
            shape = RoundedCornerShape(12.dp)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth()
        ) {
            periods.forEach { period ->
                DropdownMenuItem(
                    text = { Text(period) },
                    onClick = {
                        onPeriodChange(period)
                        expanded = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Date Range Navigation
    if (dateRange.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onOffsetChange(periodOffset + 1) },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.outline_keyboard_arrow_left_24),
                    contentDescription = "Previous",
                    tint = colors.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            Text(
                text = dateRange,
                style = typography.bodyMedium,
                color = colors.onSurface,
                fontWeight = FontWeight.Bold
            )
            
            IconButton(
                onClick = { if (periodOffset > 0) onOffsetChange(periodOffset - 1) },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.outline_keyboard_arrow_right_24),
                    contentDescription = "Next",
                    tint = if (periodOffset > 0) colors.onSurface else colors.onSurface.copy(alpha = 0.3f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun ReportsContent(
    uiState: ReportsUiState,
    selectedPeriod: String,
    periodOffset: Int,
    colors: ColorScheme,
    typography: Typography,
    isDarkMode: Boolean,
    modifier: Modifier = Modifier
) {
    when (val state = uiState) {
            is ReportsUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is ReportsUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "Error: ${state.message}", color = Color.Red)
                }
            }
            else -> {
                val successData = state as? ReportsUiState.Success
                val isEmpty = state is ReportsUiState.Empty

                Column(
                    modifier = modifier
                ) {
                    // Income and Expense cards
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val totalIncome = successData?.weeklyData?.sumOf { it.income } ?: 0.0
                        val totalExpense = successData?.weeklyData?.sumOf { it.expense } ?: 0.0

                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Income",
                                    style = typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text(
                                    text = "₹${String.format("%.2f", totalIncome)}",
                                    style = typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF4CAF50)
                                )
                            }
                        }

                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Expense",
                                    style = typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text(
                                    text = "₹${String.format("%.2f", totalExpense)}",
                                    style = typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF44336)
                                )
                            }
                        }
                    }

                    // Income vs Expense Chart
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Income vs Expense",
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                                modifier = Modifier.padding(bottom = 12.dp)
                                    .fillMaxWidth(),
                                textAlign = TextAlign.Start
                            )
                            
                            // Always show chart structure, even if data is empty
                            DoubleBarChart(
                                data = successData?.weeklyData ?: createEmptyWeeklyData(selectedPeriod, periodOffset),
                                isDarkMode = isDarkMode
                            )
                        }
                    }

                    // Spending by Category Chart
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Spending by Category",
                                style = typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface,
                                modifier = Modifier.padding(bottom = 12.dp)
                                    .fillMaxWidth(),
                                textAlign = TextAlign.Start
                            )
                            
                            if (isEmpty || successData?.categoryData.isNullOrEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No category data available",
                                        style = typography.bodyMedium,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            } else if (successData != null) {
                                DonutChart(data = successData.categoryData, isDarkMode = isDarkMode)
                            }
                        }
                    }
                }
            }
        }
}

/**
 * Creates dummy data for the bar chart so it still renders its axis/structure when empty
 */
private fun createEmptyWeeklyData(period: String, offset: Int): List<WeeklyFinancialData> {
    return when (period) {
        "This Week" -> {
            val days = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            days.map { WeeklyFinancialData(it, 0.0, 0.0) }
        }
        "This Month" -> (1..5).map { WeeklyFinancialData("W$it", 0.0, 0.0) }
        "This Year" -> {
            val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            months.map { WeeklyFinancialData(it, 0.0, 0.0) }
        }
        else -> emptyList()
    }
}

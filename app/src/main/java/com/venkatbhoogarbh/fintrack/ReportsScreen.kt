package com.venkatbhoogarbh.CipherTrack

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ReportsScreen(transactions: List<Transaction>) {
    var selectedPeriod by remember { mutableStateOf("This Month") }
    val periods = listOf("This Week", "This Month", "This Year")

    // Aggregate data based on selected period
    val (weeklyData, categoryData) = remember(selectedPeriod, transactions) {
        aggregateData(transactions, selectedPeriod)
    }

    val totalIncome = weeklyData.sumOf { it.income }
    val totalExpense = weeklyData.sumOf { it.expense }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1B2A))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Text(
            text = "Reports",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Period selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            periods.forEach { period ->
                FilterChip(
                    selected = selectedPeriod == period,
                    onClick = { selectedPeriod = period },
                    label = { Text(period, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF1B263B),
                        selectedLabelColor = Color(0xFF00C853),
                        containerColor = Color(0xFF1B263B),
                        labelColor = Color.White
                    ),
                    border = null,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Income and Expense cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B263B)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Income",
                        fontSize = 14.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        text = "₹${String.format("%.2f", totalIncome)}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00C853)
                    )
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B263B)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Expense",
                        fontSize = 14.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        text = "₹${String.format("%.2f", totalExpense)}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFF5252)
                    )
                }
            }
        }

        // Income vs Expense Chart
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B263B)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Income vs Expense",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                DoubleBarChart(data = weeklyData)
            }
        }

        // Spending by Category Chart
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B263B)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "Spending by Category",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                DonutChart(data = categoryData)
            }
        }

        // Part-Time Jobs Banner

    }
}

private fun aggregateData(
    transactions: List<Transaction>,
    period: String
): Pair<List<WeeklyFinancialData>, List<CategorySpending>> {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    val calendar = Calendar.getInstance()
    val now = calendar.time

    // Filter transactions based on period
    val filteredTransactions = when (period) {
        "This Week" -> {
            // Find Sunday (start of week) and Saturday (end of week)
            calendar.time = now
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            
            val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
            // Calendar.DAY_OF_WEEK: Sunday=1, Monday=2, ..., Saturday=7
            val daysToSunday = dayOfWeek - Calendar.SUNDAY // 0 for Sunday, 1 for Monday, etc.
            calendar.add(Calendar.DAY_OF_YEAR, -daysToSunday)
            val weekStart = calendar.time
            
            calendar.time = now
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val daysToSaturday = Calendar.SATURDAY - dayOfWeek // 0 for Saturday, positive for days before Saturday
            calendar.add(Calendar.DAY_OF_YEAR, daysToSaturday)
            calendar.set(Calendar.HOUR_OF_DAY, 23)
            calendar.set(Calendar.MINUTE, 59)
            calendar.set(Calendar.SECOND, 59)
            calendar.set(Calendar.MILLISECOND, 999)
            val weekEnd = calendar.time
            
            transactions.filter { transaction ->
                val date = dateFormat.parse(transaction.date) ?: return@filter false
                // Reset time component for comparison
                val dateCalendar = Calendar.getInstance()
                dateCalendar.time = date
                dateCalendar.set(Calendar.HOUR_OF_DAY, 0)
                dateCalendar.set(Calendar.MINUTE, 0)
                dateCalendar.set(Calendar.SECOND, 0)
                dateCalendar.set(Calendar.MILLISECOND, 0)
                val normalizedDate = dateCalendar.time
                
                !normalizedDate.before(weekStart) && !normalizedDate.after(weekEnd)
            }
        }
        "This Month" -> {
            calendar.time = now
            calendar.set(Calendar.DAY_OF_MONTH, 1)
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val monthStart = calendar.time
            
            calendar.time = now
            calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
            calendar.set(Calendar.HOUR_OF_DAY, 23)
            calendar.set(Calendar.MINUTE, 59)
            calendar.set(Calendar.SECOND, 59)
            calendar.set(Calendar.MILLISECOND, 999)
            val monthEnd = calendar.time
            
            transactions.filter { transaction ->
                val date = dateFormat.parse(transaction.date) ?: return@filter false
                val dateCalendar = Calendar.getInstance()
                dateCalendar.time = date
                dateCalendar.set(Calendar.HOUR_OF_DAY, 0)
                dateCalendar.set(Calendar.MINUTE, 0)
                dateCalendar.set(Calendar.SECOND, 0)
                dateCalendar.set(Calendar.MILLISECOND, 0)
                val normalizedDate = dateCalendar.time
                
                !normalizedDate.before(monthStart) && !normalizedDate.after(monthEnd)
            }
        }
        "This Year" -> {
            calendar.time = now
            calendar.set(Calendar.DAY_OF_YEAR, 1)
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val yearStart = calendar.time
            
            calendar.time = now
            calendar.set(Calendar.DAY_OF_YEAR, calendar.getActualMaximum(Calendar.DAY_OF_YEAR))
            calendar.set(Calendar.HOUR_OF_DAY, 23)
            calendar.set(Calendar.MINUTE, 59)
            calendar.set(Calendar.SECOND, 59)
            calendar.set(Calendar.MILLISECOND, 999)
            val yearEnd = calendar.time
            
            transactions.filter { transaction ->
                val date = dateFormat.parse(transaction.date) ?: return@filter false
                val dateCalendar = Calendar.getInstance()
                dateCalendar.time = date
                dateCalendar.set(Calendar.HOUR_OF_DAY, 0)
                dateCalendar.set(Calendar.MINUTE, 0)
                dateCalendar.set(Calendar.SECOND, 0)
                dateCalendar.set(Calendar.MILLISECOND, 0)
                val normalizedDate = dateCalendar.time
                
                !normalizedDate.before(yearStart) && !normalizedDate.after(yearEnd)
            }
        }
        else -> transactions
    }

    // Aggregate by week for bar chart
    val weeklyData = when (period) {
        "This Week" -> {
            val weekMap = mutableMapOf<String, Pair<Double, Double>>()
            val days = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            days.forEach { weekMap[it] = 0.0 to 0.0 }
            
            filteredTransactions.forEach { transaction ->
                val date = dateFormat.parse(transaction.date) ?: return@forEach
                val dateCalendar = Calendar.getInstance()
                dateCalendar.time = date
                val dayOfWeek = dateCalendar.get(Calendar.DAY_OF_WEEK)
                
                val dayAbbreviation = when (dayOfWeek) {
                    Calendar.SUNDAY -> "Sun"
                    Calendar.MONDAY -> "Mon"
                    Calendar.TUESDAY -> "Tue"
                    Calendar.WEDNESDAY -> "Wed"
                    Calendar.THURSDAY -> "Thu"
                    Calendar.FRIDAY -> "Fri"
                    Calendar.SATURDAY -> "Sat"
                    else -> "Unknown"
                }
                
                val (income, expense) = weekMap[dayAbbreviation] ?: (0.0 to 0.0)
                if (transaction.type == "Earn") {
                    weekMap[dayAbbreviation] = (income + transaction.amount) to expense
                } else {
                    weekMap[dayAbbreviation] = income to (expense + transaction.amount)
                }
            }
            
            days.map { day ->
                val (income, expense) = weekMap[day] ?: (0.0 to 0.0)
                WeeklyFinancialData(day, income, expense)
            }
        }
        "This Month" -> {
            val weekMap = mutableMapOf<Int, Pair<Double, Double>>()
            calendar.time = now
            calendar.set(Calendar.DAY_OF_MONTH, 1)
            val firstDayOfMonth = calendar.get(Calendar.DAY_OF_WEEK)
            
            for (i in 1..5) {
                weekMap[i] = 0.0 to 0.0
            }
            
            filteredTransactions.forEach { transaction ->
                val date = dateFormat.parse(transaction.date) ?: return@forEach
                calendar.time = date
                val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
                val weekNumber = ((dayOfMonth + firstDayOfMonth - 2) / 7) + 1
                val weekIndex = weekNumber.coerceIn(1, 5)
                
                val (income, expense) = weekMap[weekIndex] ?: (0.0 to 0.0)
                if (transaction.type == "Earn") {
                    weekMap[weekIndex] = (income + transaction.amount) to expense
                } else {
                    weekMap[weekIndex] = income to (expense + transaction.amount)
                }
            }
            
            (1..5).map { week ->
                val (income, expense) = weekMap[week] ?: (0.0 to 0.0)
                WeeklyFinancialData("W$week", income, expense)
            }
        }
        "This Year" -> {
            val monthMap = mutableMapOf<Int, Pair<Double, Double>>()
            val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            
            for (i in 1..12) {
                monthMap[i] = 0.0 to 0.0
            }
            
            filteredTransactions.forEach { transaction ->
                val date = dateFormat.parse(transaction.date) ?: return@forEach
                calendar.time = date
                val month = calendar.get(Calendar.MONTH) + 1
                
                val (income, expense) = monthMap[month] ?: (0.0 to 0.0)
                if (transaction.type == "Earn") {
                    monthMap[month] = (income + transaction.amount) to expense
                } else {
                    monthMap[month] = income to (expense + transaction.amount)
                }
            }
            
            monthNames.mapIndexed { index, name ->
                val (income, expense) = monthMap[index + 1] ?: (0.0 to 0.0)
                WeeklyFinancialData(name, income, expense)
            }
        }
        else -> emptyList()
    }

    // Aggregate by category for donut chart
    val categoryMap = mutableMapOf<String, Double>()
    val categoryColors = mapOf(
        "Food" to Color(0xFFFF6B6B),
        "Food & Drinks" to Color(0xFFFF6B6B),
        "Transport" to Color(0xFF4ECDC4),
        "Shopping" to Color(0xFF95E1D3),
        "Bills" to Color(0xFFF38181),
        "Entertainment" to Color(0xFFAA96DA),
        "Health" to Color(0xFFFCBAD3),
        "Other" to Color(0xFFFFE66D),
        "Other Expense" to Color(0xFFFFE66D)
    )
    
    filteredTransactions.filter { it.type == "Spent" }.forEach { transaction ->
        val category = extractCategory(transaction.title)
        categoryMap[category] = (categoryMap[category] ?: 0.0) + transaction.amount
    }
    
    val categoryData = categoryMap.map { (category, amount) ->
        CategorySpending(category, amount, categoryColors[category] ?: Color(0xFFA8A8A8))
    }.sortedByDescending { it.amount }

    return Pair(weeklyData, categoryData)
}

private fun extractCategory(title: String): String {
    val lowerTitle = title.lowercase()
    return when {
        lowerTitle.contains("food") || lowerTitle.contains("drink") || lowerTitle.contains("meal") || lowerTitle.contains("restaurant") || lowerTitle.contains("cafe") -> "Food & Drinks"
        lowerTitle.contains("transport") || lowerTitle.contains("travel") || lowerTitle.contains("uber") || lowerTitle.contains("taxi") || lowerTitle.contains("bus") || lowerTitle.contains("train") || lowerTitle.contains("fuel") || lowerTitle.contains("petrol") || lowerTitle.contains("gas") -> "Transport"
        lowerTitle.contains("shop") || lowerTitle.contains("mall") || lowerTitle.contains("clothes") || lowerTitle.contains("grocery") -> "Shopping"
        lowerTitle.contains("bill") || lowerTitle.contains("electricity") || lowerTitle.contains("water") || lowerTitle.contains("internet") || lowerTitle.contains("rent") -> "Bills"
        lowerTitle.contains("movie") || lowerTitle.contains("game") || lowerTitle.contains("music") || lowerTitle.contains("netflix") || lowerTitle.contains("spotify") -> "Entertainment"
        lowerTitle.contains("health") || lowerTitle.contains("medicine") || lowerTitle.contains("doctor") || lowerTitle.contains("hospital") || lowerTitle.contains("pharmacy") -> "Health"
        else -> "Other Expense"
    }
}

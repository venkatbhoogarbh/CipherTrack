package com.venkatbhoogarbh.CipherTrack

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

sealed class ReportsUiState {
    object Loading : ReportsUiState()
    data class Success(
        val weeklyData: List<WeeklyFinancialData>,
        val categoryData: List<CategorySpending>,
        val dateRange: String
    ) : ReportsUiState()
    data class Empty(val dateRange: String) : ReportsUiState()
    data class Error(val message: String) : ReportsUiState()
}

class ReportsViewModel(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao
) : ViewModel() {

    private val _selectedPeriod = MutableStateFlow("This Week")
    val selectedPeriod: StateFlow<String> = _selectedPeriod.asStateFlow()

    private val _periodOffset = MutableStateFlow(0)
    val periodOffset: StateFlow<Int> = _periodOffset.asStateFlow()

    private val _uiState = MutableStateFlow<ReportsUiState>(ReportsUiState.Loading)
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    init {
        observeData()
    }

    private fun observeData() {
        combine(
            transactionDao.getAll(),
            categoryDao.getAll(),
            _selectedPeriod,
            _periodOffset
        ) { transactions, categories, period, offset ->
            aggregateDataInBackground(transactions, categories, period, offset)
        }.onEach { state ->
            _uiState.value = state
        }.launchIn(viewModelScope)
    }

    fun setPeriod(period: String) {
        _selectedPeriod.value = period
        _periodOffset.value = 0
    }

    fun setOffset(offset: Int) {
        _periodOffset.value = offset
    }

    private suspend fun aggregateDataInBackground(
        transactions: List<Transaction>,
        categories: List<Category>,
        period: String,
        periodOffset: Int
    ): ReportsUiState = withContext(Dispatchers.Default) {
        try {
            val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            val calendar = Calendar.getInstance()
            val now = calendar.time

            // Filter transactions based on period with offset
            android.util.Log.d("ReportsViewModel", "Aggregating for period: $period, offset: $periodOffset")
            val (filteredTransactions, dateRange) = when (period) {
                "This Week" -> {
                    val startCal = Calendar.getInstance().apply {
                        time = now
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                        
                        // Force week to start on Sunday for consistency in reports
                        val dayOfWeek = get(Calendar.DAY_OF_WEEK)
                        val daysToSunday = dayOfWeek - Calendar.SUNDAY
                        add(Calendar.DAY_OF_YEAR, -daysToSunday - (periodOffset * 7))
                    }
                    val weekStart = startCal.time
                    
                    val endCal = Calendar.getInstance().apply {
                        time = weekStart
                        add(Calendar.DAY_OF_YEAR, 6)
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }
                    val weekEnd = endCal.time
                    
                    val rangeString = "${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(weekStart)} - ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(weekEnd)}"
                    android.util.Log.d("ReportsViewModel", "WEEK RANGE: $rangeString ($weekStart to $weekEnd)")

                    val filtered = transactions.filter { transaction ->
                        val date = try { dateFormat.parse(transaction.date) } catch (e: Exception) { null } ?: return@filter false
                        val dateCalendar = Calendar.getInstance()
                        dateCalendar.time = date
                        dateCalendar.set(Calendar.HOUR_OF_DAY, 0)
                        dateCalendar.set(Calendar.MINUTE, 0)
                        dateCalendar.set(Calendar.SECOND, 0)
                        dateCalendar.set(Calendar.MILLISECOND, 0)
                        val normalizedDate = dateCalendar.time
                        
                        val isInRange = (normalizedDate.after(weekStart) || normalizedDate.equals(weekStart)) && 
                                (normalizedDate.before(weekEnd) || normalizedDate.equals(weekEnd))
                        
                        if (isInRange) {
                            android.util.Log.d("ReportsViewModel", "MATCH FOUND: ${transaction.title} on ${transaction.date}")
                        } else {
                            // android.util.Log.d("ReportsViewModel", "NO MATCH: ${transaction.title} on ${transaction.date}")
                        }
                        isInRange
                    }
                    filtered to rangeString
                }
                "This Month" -> {
                    calendar.time = now
                    calendar.add(Calendar.MONTH, -periodOffset)
                    calendar.set(Calendar.DAY_OF_MONTH, 1)
                    calendar.set(Calendar.HOUR_OF_DAY, 0)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.set(Calendar.MILLISECOND, 0)
                    val monthStart = calendar.time
                    
                    calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
                    calendar.set(Calendar.HOUR_OF_DAY, 23)
                    calendar.set(Calendar.MINUTE, 59)
                    calendar.set(Calendar.SECOND, 59)
                    calendar.set(Calendar.MILLISECOND, 999)
                    val monthEnd = calendar.time
                    
                    val rangeString = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(monthStart)
                    
                    val filtered = transactions.filter { transaction ->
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
                    filtered to rangeString
                }
                "This Year" -> {
                    calendar.time = now
                    calendar.add(Calendar.YEAR, -periodOffset)
                    calendar.set(Calendar.DAY_OF_YEAR, 1)
                    calendar.set(Calendar.HOUR_OF_DAY, 0)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.set(Calendar.MILLISECOND, 0)
                    val yearStart = calendar.time
                    
                    calendar.set(Calendar.DAY_OF_YEAR, calendar.getActualMaximum(Calendar.DAY_OF_YEAR))
                    calendar.set(Calendar.HOUR_OF_DAY, 23)
                    calendar.set(Calendar.MINUTE, 59)
                    calendar.set(Calendar.SECOND, 59)
                    calendar.set(Calendar.MILLISECOND, 999)
                    val yearEnd = calendar.time
                    
                    val rangeString = SimpleDateFormat("yyyy", Locale.getDefault()).format(yearStart)
                    
                    val filtered = transactions.filter { transaction ->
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
                    filtered to rangeString
                }
                else -> transactions to "N/A"
            }

            if (filteredTransactions.isEmpty()) {
                return@withContext ReportsUiState.Empty(dateRange)
            }

            // Aggregate by week/month/year for bar chart
            val weeklyData = when (period) {
                "This Week" -> {
                    val weekMap = mutableMapOf<String, Pair<Double, Double>>()
                    val days = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                    days.forEach { weekMap[it] = 0.0 to 0.0 }
                    
                    filteredTransactions.forEach { transaction ->
                        val date = try { dateFormat.parse(transaction.date) } catch (e: Exception) { null } ?: return@forEach
                        calendar.time = date
                        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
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
                    
                    val calcCal = Calendar.getInstance()
                    days.mapIndexed { index, day ->
                        val (income, expense) = weekMap[day] ?: (0.0 to 0.0)
                        // Recalculate week start for each item to avoid accumulation
                        calcCal.time = now
                        calcCal.set(Calendar.HOUR_OF_DAY, 0)
                        calcCal.set(Calendar.MINUTE, 0)
                        calcCal.set(Calendar.SECOND, 0)
                        calcCal.set(Calendar.MILLISECOND, 0)
                        val dow = calcCal.get(Calendar.DAY_OF_WEEK)
                        calcCal.add(Calendar.DAY_OF_YEAR, -(dow - Calendar.SUNDAY) - (periodOffset * 7) + index)

                        val dateStr = String.format("%02d/%02d", calcCal.get(Calendar.DAY_OF_MONTH), calcCal.get(Calendar.MONTH) + 1)
                        WeeklyFinancialData(day, income, expense, dateStr)
                    }
                }
                "This Month" -> {
                    val weekMap = mutableMapOf<Int, Pair<Double, Double>>()
                    calendar.time = now
                    calendar.add(Calendar.MONTH, -periodOffset)
                    calendar.set(Calendar.DAY_OF_MONTH, 1)
                    val firstDayOfMonth = calendar.get(Calendar.DAY_OF_WEEK)
                    (1..5).forEach { weekMap[it] = 0.0 to 0.0 }
                    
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
                    (1..12).forEach { monthMap[it] = 0.0 to 0.0 }
                    
                    calendar.time = now
                    calendar.add(Calendar.YEAR, -periodOffset)
                    val selectedYear = calendar.get(Calendar.YEAR)
                    
                    filteredTransactions.forEach { transaction ->
                        val date = dateFormat.parse(transaction.date) ?: return@forEach
                        calendar.time = date
                        if (calendar.get(Calendar.YEAR) == selectedYear) {
                            val month = calendar.get(Calendar.MONTH) + 1
                            val (income, expense) = monthMap[month] ?: (0.0 to 0.0)
                            if (transaction.type == "Earn") {
                                monthMap[month] = (income + transaction.amount) to expense
                            } else {
                                monthMap[month] = income to (expense + transaction.amount)
                            }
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
            val categoryMap = mutableMapOf<Int, Pair<String, Double>>()
            val expenseCategories = categories.filter { it.type == CategoryType.EXPENSE }
            val categoryIdToName = expenseCategories.associateBy { it.id }
            val categoryColors = mapOf(
                "Food/Drinks" to Color(0xFFE53935),
                "Transport" to Color(0xFF1E88E5),
                "Shopping" to Color(0xFF43A047),
                "Bills/Utilities" to Color(0xFFFB8C00),
                "Entertainment" to Color(0xFF8E24AA),
                "Health" to Color(0xFF00ACC1),
                "Others" to Color(0xFF757575)
            )

            filteredTransactions.filter { it.type == "Spent" }.forEach { transaction ->
                val categoryId = transaction.categoryId ?: -1
                val categoryName = categoryIdToName[categoryId]?.name ?: "Others"
                val (name, amount) = categoryMap[categoryId] ?: (categoryName to 0.0)
                categoryMap[categoryId] = categoryName to (amount + transaction.amount)
            }

            val categoryData = categoryMap.map { (_, data) ->
                val (name, amount) = data
                CategorySpending(name, amount, categoryColors[name] ?: Color(0xFF757575))
            }.sortedByDescending { it.amount }

            ReportsUiState.Success(weeklyData, categoryData, dateRange)
        } catch (e: Exception) {
            ReportsUiState.Error(e.message ?: "Unknown error")
        }
    }
}

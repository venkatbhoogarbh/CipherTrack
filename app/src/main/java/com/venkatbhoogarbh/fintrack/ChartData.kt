package com.venkatbhoogarbh.CipherTrack

data class WeeklyFinancialData(
    val weekLabel: String,
    val income: Double,
    val expense: Double,
    val date: String = ""
)

data class CategorySpending(
    val category: String,
    val amount: Double,
    val color: androidx.compose.ui.graphics.Color
)

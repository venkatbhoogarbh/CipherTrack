package com.venkatbhoogarbh.CipherTrack

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "budget_goals", primaryKeys = ["monthId"])
data class BudgetGoal(
    val monthId: String, // Format: YYYY-MM
    val budgetAmount: Double,
    val savingsGoal: Double
)

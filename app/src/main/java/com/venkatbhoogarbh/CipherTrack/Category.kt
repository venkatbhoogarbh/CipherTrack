package com.venkatbhoogarbh.CipherTrack

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val type: CategoryType
)

enum class CategoryType {
    INCOME,
    EXPENSE
}

object CategoryConstants {
    val INCOME_CATEGORIES = listOf(
        "Salary",
        "Investment",
        "Freelance",
        "Gift",
        "Bonus",
        "Others"
    )
    
    val EXPENSE_CATEGORIES = listOf(
        "Food/Drinks",
        "Transport",
        "Shopping",
        "Bills/Utilities",
        "Entertainment",
        "Health",
        "Others"
    )
}

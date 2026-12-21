package com.venkatbhoogarbh.CipherTrack

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface BudgetGoalDao {
    @Query("SELECT * FROM budget_goals WHERE monthId = :monthId")
    fun getBudgetAndGoalForMonth(monthId: String): BudgetGoal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertOrUpdateBudgetAndGoal(entity: BudgetGoal)

    @Query("SELECT * FROM budget_goals ORDER BY monthId DESC LIMIT 1")
    fun getLastMonthBudget(): BudgetGoal?

    @Query("DELETE FROM budget_goals")
    fun deleteAll()
}
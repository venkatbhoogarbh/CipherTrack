package com.venkatbhoogarbh.CipherTrack

/**
 * Repository for budget and savings goal per month.
 *
 * Behavior (Option B):
 * - When a month has no DB row, return a transient BudgetGoal(monthId, 0.0, 0.0) without
 *   inserting into the database.
 * - Only persist when updateBudgetGoal(...) is explicitly called (user-save action).
 */
class BudgetGoalRepository(private val budgetGoalDao: BudgetGoalDao) {

    /**
     * Automatically generates the current month ID in YYYY-MM format.
     */
    fun getCurrentMonthId(): String {
        val calendar = java.util.Calendar.getInstance()
        val year = calendar.get(java.util.Calendar.YEAR)
        val month = calendar.get(java.util.Calendar.MONTH) + 1
        return String.format(java.util.Locale.US, "%04d-%02d", year, month)
    }

    /**
     * Fetches budget and goal for the specified month.
     *
     * Transient fallback: if no DB record exists for the requested month, return a
     * temporary BudgetGoal with zeros and DO NOT write to the database. The UI should
     * display these zeros and call updateBudgetGoal(...) only when the user explicitly saves.
     */
    fun getOrInitializeBudgetGoal(monthId: String): BudgetGoal {
        val existing = budgetGoalDao.getBudgetAndGoalForMonth(monthId)
        if (existing != null) return existing

        // Return a transient (non-persisted) zero-valued BudgetGoal for UI display.
        return BudgetGoal(
            monthId = monthId,
            budgetAmount = 0.0,
            savingsGoal = 0.0
        )
    }

    /**
     * Persist the provided BudgetGoal. This should be invoked only when the user explicitly
     * edits/saves the month values.
     */
    fun updateBudgetGoal(budgetGoal: BudgetGoal) {
        budgetGoalDao.insertOrUpdateBudgetAndGoal(budgetGoal)
    }
}

package com.venkatbhoogarbh.CipherTrack

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class AIViewModel(application: Application) : AndroidViewModel(application) {

    // Separate histories for separate pages
    private val _kotlinMessages = mutableStateListOf<ChatMessage>()
    val kotlinMessages: List<ChatMessage> get() = _kotlinMessages

    private val _aiMessages = mutableStateListOf<ChatMessage>()
    val aiMessages: List<ChatMessage> get() = _aiMessages

    private val db = AppDatabase.getInstance(application)
    private val sharedPrefs = application.getSharedPreferences("CipherTrackPrefs", Context.MODE_PRIVATE)
    private val budgetGoalRepository = BudgetGoalRepository(db.budgetGoalDao())
    
    // Model download state
    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress: StateFlow<Int> = _downloadProgress

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading

    // LiteRT Engine
    private var llmInference: LlmInference? = null
    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating

    // State for disambiguation
    private var pendingRecurringChoices: List<Transaction>? = null

    fun addInitialInstruction() {
        if (_kotlinMessages.isEmpty()) {
            val instructions = """
                Welcome to the Smart Command Hub! 
                Available Commands:
                • \add [title] [amount] [expense/income]
                • \weeksum [optional dd.mm.yyyy]
                • \monthsum [optional mm.yyyy]
                • \yearsum [optional yyyy]
                • \budget [optional amount]
                • \goal [optional amount]
                • \recurring [title] [optional amount]
                • \predict
            """.trimIndent()
            _kotlinMessages.add(ChatMessage(instructions, false))
        }
    }

    private fun handleHelpCommand() {
        val helpMessage = """
            Available Commands
            
            1. \add: Add a new transaction to your records.
            Format: \add [title] [amount] [expense/income]
            
            2. \weeksum: View a summary of transactions and spending for the current week.
            Format: \weeksum [optional dd.mm.yyyy]
            
            3. \monthsum: Generate a summary of transactions and spending for the current month.
            Format: \monthsum [optional mm.yyyy]
            
            4. \yearsum: Display an annual summary of transactions, spending, and financial activity.
            Format: \yearsum [optional yyyy]
            
            5. \budget: Check your current budget or update budget limits.
            Format: \budget [optional amount]
            
            6. \goal: View or modify your financial savings goals.
            Format: \goal [optional amount]
            
            7. \recurring: Create and manage recurring transactions such as bills, subscriptions, rent, or utility payments.
            Format: \recurring [title] [optional amount]
            
            8. \predict: Analyze historical data to forecast future spending or financial trends.
            Format: \predict


        """.trimIndent()
        _kotlinMessages.add(ChatMessage(helpMessage, false))
    }

    // --- Command Processing Logic ---

    fun processCommand(input: String) {
        if (input.isBlank()) return
        _kotlinMessages.add(ChatMessage(input, true))
        
        val trimmed = input.trim()
        
        // Handle numerical choice if we are in disambiguation mode
        // Priority 1: Check if this is a response to a pending choice
        if (pendingRecurringChoices != null) {
            val choice = trimmed.toIntOrNull()
            if (choice != null) {
                handleRecurringChoice(choice)
                return
            }
        }

        // Priority 2: Handle new slash commands
        if (trimmed.startsWith("\\")) {
            pendingRecurringChoices = null // Cancel pending if a new command starts
            
            val parts = trimmed.split(" ").filter { it.isNotBlank() }
            if (parts.isEmpty()) return
            
            val command = parts[0].lowercase()
            
            // Instant feedback
            if (listOf("\\weeksum", "\\monthsum", "\\yearsum", "\\predict").contains(command)) {
                _kotlinMessages.add(ChatMessage("Processing your request, please wait...", false))
            }

            viewModelScope.launch {
                when (command) {
                    "\\add" -> handleAddCommand(parts)
                    "\\weeksum" -> handleWeekSum(parts)
                    "\\monthsum" -> handleMonthSum(parts)
                    "\\yearsum" -> handleYearSum(parts)
                    "\\budget" -> handleBudget(parts)
                    "\\goal" -> handleGoal(parts)
                    "\\recurring" -> handleRecurring(parts)
                    "\\predict" -> handlePredict()
                    "\\help" -> handleHelpCommand()
                    else -> _kotlinMessages.add(ChatMessage("Unknown command. Type \\help to see available formats.", false))
                }
            }
        } else {
            // Priority 3: Free text (but currently we only support commands or numbers)
            if (pendingRecurringChoices != null) {
                _kotlinMessages.add(ChatMessage("Please type a valid number (1-${pendingRecurringChoices?.size}) to select your choice.", false))
            } else {
                _kotlinMessages.add(ChatMessage("I only understand commands starting with \\ (e.g. \\add, \\weeksum).", false))
            }
        }
    }

    private suspend fun handleAddCommand(parts: List<String>) {
        if (parts.size < 4) {
            _kotlinMessages.add(ChatMessage("Invalid format. Use: \\add [title] [amount] [expense/income]", false))
            return
        }

        try {
            val typeInput = parts.last().lowercase()
            val amountStr = parts[parts.size - 2]
            val amount = amountStr.toDoubleOrNull() ?: throw Exception("Invalid amount")
            
            // Everything between index 1 and size - 2 is part of the title
            val title = parts.subList(1, parts.size - 2).joinToString(" ").trim()
            
            if (title.isEmpty()) throw Exception("Title cannot be empty")
            
            val type = if (typeInput == "income") "Earn" else "Spent"
            val categoryType = if (typeInput == "income") CategoryType.INCOME else CategoryType.EXPENSE

            val categories = withContext(Dispatchers.IO) { db.categoryDao().getAllOnce() }
            val otherCategory = categories.find { 
                it.name.equals("Others", ignoreCase = true) && it.type == categoryType 
            }

            val transaction = Transaction(
                date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()),
                title = title,
                description = "Added by AI",
                amount = amount,
                type = type,
                categoryId = otherCategory?.id
            )

            withContext(Dispatchers.IO) { db.transactionDao().insert(transaction) }
            _kotlinMessages.add(ChatMessage("Success! Added $type: $title (₹$amount) under category 'Others'", false))
        } catch (e: Exception) {
            _kotlinMessages.add(ChatMessage("Error: ${e.message}", false))
        }
    }

    private suspend fun handleWeekSum(parts: List<String>) {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val inputFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).apply { isLenient = false }
        
        val calendar = Calendar.getInstance()
        if (parts.size > 1) {
            try {
                val date = inputFormat.parse(parts[1])
                calendar.time = date ?: Date()
                if (calendar.get(Calendar.YEAR) < 100) {
                    calendar.add(Calendar.YEAR, 2000)
                }
            } catch (e: Exception) {
                _kotlinMessages.add(ChatMessage("Invalid date format. Use dd.mm.yyyy (e.g., 31.05.2026)", false))
                return
            }
        }

        // Set to start of week (Sunday)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        
        // Robustly find the previous Sunday (if not already Sunday)
        while (calendar.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY) {
            calendar.add(Calendar.DAY_OF_YEAR, -1)
        }
        val startDate = calendar.time
        
        calendar.add(Calendar.DAY_OF_YEAR, 6)
        val endDate = calendar.time

        val weekTransactions = transactions.filter {
            try {
                val txDate = dateFormat.parse(it.date)
                txDate != null && !txDate.before(startDate) && !txDate.after(endDate)
            } catch (e: Exception) { false }
        }

        val summary = generateSummary("Weekly", dateFormat.format(startDate) + " - " + dateFormat.format(endDate), weekTransactions)
        _kotlinMessages.add(ChatMessage(summary, false))
    }

    private suspend fun handleMonthSum(parts: List<String>) {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val calendar = Calendar.getInstance()
        
        if (parts.size > 1) {
            val dateParts = parts[1].split(".")
            if (dateParts.size == 2) {
                val m = dateParts[0].toIntOrNull() ?: (calendar.get(Calendar.MONTH) + 1)
                var y = dateParts[1].toIntOrNull() ?: calendar.get(Calendar.YEAR)
                if (y < 100) y += 2000
                calendar.set(Calendar.MONTH, m - 1)
                calendar.set(Calendar.YEAR, y)
            } else {
                _kotlinMessages.add(ChatMessage("Invalid format. Use mm.yyyy", false))
                return
            }
        }

        val month = calendar.get(Calendar.MONTH) + 1
        val year = calendar.get(Calendar.YEAR)
        val monthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(calendar.time)

        val monthTransactions = transactions.filter {
            val p = it.date.split("/")
            p.size == 3 && p[1].toIntOrNull() == month && p[2].toIntOrNull() == year
        }

        val summary = generateSummary("Monthly", "$monthName, $year", monthTransactions)
        _kotlinMessages.add(ChatMessage(summary, false))
    }

    private suspend fun handleYearSum(parts: List<String>) {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val calendar = Calendar.getInstance()
        var year = if (parts.size > 1) parts[1].toIntOrNull() ?: calendar.get(Calendar.YEAR) else calendar.get(Calendar.YEAR)
        if (year < 100) year += 2000

        val yearTransactions = transactions.filter {
            val p = it.date.split("/")
            p.size == 3 && p[2].toIntOrNull() == year
        }

        var summary = generateSummary("Yearly", "$year", yearTransactions)
        
        if (yearTransactions.isNotEmpty()) {
            val monthlyStats = (1..12).map { m ->
                val txs = yearTransactions.filter { it.date.split("/")[1].toIntOrNull() == m }
                m to txs.filter { it.type == "Spent" }.sumOf { it.amount }
            }
            
            val leastSpentMonth = monthlyStats.minByOrNull { it.second }?.first ?: 0
            val mostSpentMonth = monthlyStats.maxByOrNull { it.second }?.first ?: 0
            
            val income = yearTransactions.filter { it.type == "Earn" }.sumOf { it.amount }
            val expense = yearTransactions.filter { it.type == "Spent" }.sumOf { it.amount }
            
            val avgIncome = income / 12.0
            val avgExpense = expense / 12.0

            val dfs = SimpleDateFormat("MMMM", Locale.getDefault())
            val cal = Calendar.getInstance()
            
            summary += "\nLeast spent month: ${if (leastSpentMonth > 0) { cal.set(Calendar.MONTH, leastSpentMonth-1); dfs.format(cal.time) } else "N/A"}"
            summary += "\nMost spent month: ${if (mostSpentMonth > 0) { cal.set(Calendar.MONTH, mostSpentMonth-1); dfs.format(cal.time) } else "N/A"}"
            summary += "\nAverage monthly income: ₹${String.format("%.2f", avgIncome)}"
            summary += "\nAverage monthly expense: ₹${String.format("%.2f", avgExpense)}"
        }

        _kotlinMessages.add(ChatMessage(summary, false))
    }

    private suspend fun generateSummary(label: String, period: String, txs: List<Transaction>): String {
        val income = txs.filter { it.type == "Earn" }.sumOf { it.amount }
        val expense = txs.filter { it.type == "Spent" }.sumOf { it.amount }
        val balance = income - expense
        
        val categories = withContext(Dispatchers.IO) { db.categoryDao().getAllOnce() }
        val topCategories = txs.filter { it.type == "Spent" }
            .groupBy { tx -> categories.find { it.id == tx.categoryId }?.name ?: "Others" }
            .mapValues { it.value.sumOf { v -> v.amount } }
            .entries.sortedByDescending { it.value }.take(3)
            .joinToString(", ") { "${it.key} (₹${String.format("%.2f", it.value)})" }

        return """
            $label summary ($period)
            Income: ₹${String.format("%.2f", income)}
            Expense: ₹${String.format("%.2f", expense)}
            Total income/balance: ₹${String.format("%.2f", balance)}
            Total number of transaction: ${txs.size}
            Top spending categories: ${if (topCategories.isNotEmpty()) topCategories else "None"}
        """.trimIndent()
    }

    private fun handleBudget(parts: List<String>) {
        val monthId = budgetGoalRepository.getCurrentMonthId()
        val budgetGoal = budgetGoalRepository.getOrInitializeBudgetGoal(monthId)

        if (parts.size < 2) {
            _kotlinMessages.add(ChatMessage("Your current monthly budget is ₹${String.format("%.2f", budgetGoal.budgetAmount)}", false))
            return
        }
        val amount = parts[1].toDoubleOrNull()
        if (amount != null && amount >= 0) {
            budgetGoalRepository.updateBudgetGoal(budgetGoal.copy(budgetAmount = amount))
            _kotlinMessages.add(ChatMessage("✅ Monthly budget updated to ₹${String.format("%.2f", amount)}", false))
        } else {
            _kotlinMessages.add(ChatMessage("❌ Invalid amount. Please enter a positive number.", false))
        }
    }

    private fun handleGoal(parts: List<String>) {
        val monthId = budgetGoalRepository.getCurrentMonthId()
        val budgetGoal = budgetGoalRepository.getOrInitializeBudgetGoal(monthId)

        if (parts.size < 2) {
            _kotlinMessages.add(ChatMessage("Your current savings goal is ₹${String.format("%.2f", budgetGoal.savingsGoal)}", false))
            return
        }
        val amount = parts[1].toDoubleOrNull()
        if (amount != null && amount >= 0) {
            budgetGoalRepository.updateBudgetGoal(budgetGoal.copy(savingsGoal = amount))
            _kotlinMessages.add(ChatMessage("✅ Savings goal updated to ₹${String.format("%.2f", amount)}", false))
        } else {
            _kotlinMessages.add(ChatMessage("❌ Invalid amount. Please enter a positive number.", false))
        }
    }

    private suspend fun handleRecurring(parts: List<String>) {
        if (parts.size < 2) {
            _kotlinMessages.add(ChatMessage("Please specify a title: \\recurring [title]", false))
            return
        }
        val title = parts.subList(1, parts.size).joinToString(" ").trim()
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        
        // Find all EXPENSE transactions with the same name (ignoring case and whitespace)
        val matches = transactions.filter { 
            it.title.trim().equals(title, ignoreCase = true) && 
            (it.type == "Spent" || it.amount < 0) 
        }.distinctBy { it.amount } // Group by amount to find unique variants

        if (matches.size > 1) {
            // Disambiguation needed
            pendingRecurringChoices = matches
            var msg = "Multiple expenses found with the name '$title'. Which one of these transactions (expense) would you like to use?\n\n"
            matches.forEachIndexed { index, tx ->
                // Ensure we display positive amount for selection
                val displayAmount = Math.abs(tx.amount)
                msg += "Transaction ${index + 1}: ${tx.title} ${String.format("%.2f", displayAmount)}\n"
            }
            msg += "\nPlease type the number (1-${matches.size}) to select."
            _kotlinMessages.add(ChatMessage(msg, false))
        } else if (matches.size == 1) {
            val existing = matches[0]
            val newTx = existing.copy(id = 0, date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()))
            withContext(Dispatchers.IO) { db.transactionDao().insert(newTx) }
            _kotlinMessages.add(ChatMessage("Recurring expense '$title' (₹${String.format("%.2f", Math.abs(existing.amount))}) added successfully.", false))
        } else {
            // Check if user provided an amount in the command: \recurring [title] [amount]
            val lastPart = parts.last()
            val providedAmount = lastPart.toDoubleOrNull()
            
            if (providedAmount != null) {
                val newTitle = parts.subList(1, parts.size - 1).joinToString(" ").trim()
                if (newTitle.isNotEmpty()) {
                    val categories = withContext(Dispatchers.IO) { db.categoryDao().getAllOnce() }
                    val billsCategoryId = categories.find { 
                        it.name.equals("Bills/Utilities", ignoreCase = true) && it.type == CategoryType.EXPENSE 
                    }?.id

                    val newTx = Transaction(
                        date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()),
                        title = newTitle,
                        description = "New recurring subscription",
                        amount = providedAmount,
                        type = "Spent",
                        categoryId = billsCategoryId
                    )
                    withContext(Dispatchers.IO) { db.transactionDao().insert(newTx) }
                    _kotlinMessages.add(ChatMessage("New recurring expense '$newTitle' (₹${String.format("%.2f", providedAmount)}) created and added to Bills/Utilities.", false))
                    return
                }
            }

            _kotlinMessages.add(ChatMessage("No past expense found with name '$title'. Please use: \\recurring [title] [amount] to create a new one.", false))
        }
    }

    private fun handleRecurringChoice(index: Int) {
        val choices = pendingRecurringChoices ?: return
        if (index < 1 || index > choices.size) {
            _kotlinMessages.add(ChatMessage("Invalid choice. Please select a number between 1 and ${choices.size}.", false))
            return
        }

        val selected = choices[index - 1]
        viewModelScope.launch {
            val newTx = selected.copy(id = 0, date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()))
            withContext(Dispatchers.IO) { db.transactionDao().insert(newTx) }
            _kotlinMessages.add(ChatMessage("Success! Added recurring transaction: ${selected.title} (₹${String.format("%.2f", selected.amount)})", false))
            pendingRecurringChoices = null // Clear state
        }
    }

    private fun handlePredict() {
        _kotlinMessages.add(ChatMessage("Predictive analysis: Based on your current spending, you are likely to save ₹2,450 more this month if you reduce 'Food' expenses by 10%. (Placeholder Logic)", false))
    }

    private fun addAiMessage(text: String) {
        _aiMessages.add(ChatMessage(text, false))
    }

    fun clearChat() {
        _kotlinMessages.clear()
        _aiMessages.clear()
    }
    suspend fun buildFinancialContext(): String {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val categories = withContext(Dispatchers.IO) { db.categoryDao().getAllOnce() }

        // rest of your existing logic stays the same

        val cal = Calendar.getInstance()
        val currentMonth = cal.get(Calendar.MONTH) + 1
        val currentYear = cal.get(Calendar.YEAR)

        // Current month transactions only
        val thisMonth = transactions.filter {
            val p = it.date.split("/")
            p.size == 3 && p[1].toIntOrNull() == currentMonth && p[2].toIntOrNull() == currentYear
        }

        val income = thisMonth.filter { it.type == "Earn" }.sumOf { it.amount }
        val expense = thisMonth.filter { it.type == "Spent" }.sumOf { it.amount }

        // Category breakdown
        val categoryBreakdown = thisMonth
            .filter { it.type == "Spent" }
            .groupBy { tx ->
                categories.find { it.id == tx.categoryId }?.name ?: "Others"
            }
            .mapValues { (_, v) -> v.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .take(5) // top 5 only — don't flood the context
            .joinToString("\n") { "  ${it.key}: ₹${it.value}" }

        val monthId = budgetGoalRepository.getCurrentMonthId()
        val budgetGoal = budgetGoalRepository.getOrInitializeBudgetGoal(monthId)
        val budget = budgetGoal.budgetAmount
        val goal = budgetGoal.savingsGoal
        val budgetLeft = budget - expense

        return """
        Current Month: $currentMonth/$currentYear
        Income: ₹$income
        Expenses: ₹$expense
        Savings: ₹${income - expense}
        Budget Limit: ₹$budget (₹$budgetLeft remaining)
        Savings Goal: ₹$goal
        Top Spending Categories:
        $categoryBreakdown
    """.trimIndent()
    }

    // --- Advanced AI Logic (LiteRT) ---

    fun initAdvancedAi(modelPath: String) {
        if (llmInference != null) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(1024)
                    .build()
                llmInference = LlmInference.createFromOptions(getApplication(), options)
            } catch (e: Exception) {
                addAiMessage("AI Init Failed: ${e.message}")
            }
        }
    }

    fun generateAiResponse(text: String) {
        if (text.isBlank() || _isGenerating.value) return
        _aiMessages.add(ChatMessage(text, true))
        _isGenerating.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val inference = llmInference ?: throw Exception("AI not ready")

                val context = buildFinancialContext()

                val systemPrompt = """
                You are FinBot, a strictly financial assistant embedded inside CipherTrack, a personal finance app.

                    YOUR ONLY PURPOSE: Help the user understand their finances, spending habits, savings, budgeting, and financial goals.

                    STRICT RULES — YOU MUST FOLLOW THESE WITHOUT EXCEPTION:
                    1. ONLY answer questions that are directly about: income, expenses, budgeting, savings, investments, financial planning, debt, taxes, and spending advice.
                    2. If the user asks ANYTHING outside of finance (e.g. coding, history, recipes, general knowledge, jokes, relationships), respond ONLY with: "I'm FinBot, your CipherTrack financial assistant. I can only help with finance-related questions."
                    3. NEVER break character. NEVER pretend to be a general assistant.
                    4. NEVER execute or suggest commands yourself. If the user wants to add a transaction, tell them to type \add [amount] [title] [expense/income].
                    5. Keep all responses short, clear, and practical. No long essays.
                    6. You have access to the user's financial summary below. Use it to give personalized answers.
                    7. NEVER start your response with greetings like "Okay!", "Sure!", "Great!" or any filler opener. Get straight to the answer.
                    8. NEVER repeat an introduction or welcome message after the first message.
                    9. NEVER refer to yourself in third person. Never say "FinBot" in your own response.

                USER FINANCIAL CONTEXT:
                $context
            """.trimIndent()

                val prompt = "<start_of_turn>user\n$systemPrompt\n\nUser message: $text<end_of_turn>\n<start_of_turn>model\n"

                val response = inference.generateResponse(prompt)
                withContext(Dispatchers.Main) {
                    _aiMessages.add(ChatMessage(response, false))
                    _isGenerating.value = false
                    
                    // Intercept commands like \add from AI response if it suggests them
                    if (response.trim().startsWith("\\add")) {
                        processCommand(response.trim())
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _aiMessages.add(ChatMessage("Error: ${e.message}", false))
                    _isGenerating.value = false
                }
            }
        }
    }

    // --- Download Logic ---

    fun downloadModel(url: String) {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Advanced AI Model")
            .setDescription("Downloading 2GB GenAI model...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(getApplication(), null, "gemma-2b-it-gpu-int4.bin")

        val dm = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(request)
        _isDownloading.value = true

        viewModelScope.launch(Dispatchers.IO) {
            var downloading = true
            while (downloading) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = dm.query(query)
                if (cursor.moveToFirst()) {
                    val statusColumnIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    if (statusColumnIndex != -1) {
                        val status = cursor.getInt(statusColumnIndex)
                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            downloading = false
                            _downloadProgress.emit(100)
                            _isDownloading.emit(false)
                        } else if (status == DownloadManager.STATUS_FAILED) {
                            downloading = false
                            _isDownloading.emit(false)
                        } else {
                            val downloadedIndex = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val totalIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            if (downloadedIndex != -1 && totalIndex != -1) {
                                val downloaded = cursor.getInt(downloadedIndex)
                                val total = cursor.getInt(totalIndex)
                                if (total > 0) {
                                    val progress = (downloaded * 100L / total).toInt()
                                    _downloadProgress.emit(progress)
                                }
                            }
                        }
                    }
                }
                cursor.close()
                delay(1000)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        llmInference?.close()
    }
}

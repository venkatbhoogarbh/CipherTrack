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

    // RAM-only volatile chat history
    private val _chatMessages = mutableStateListOf<ChatMessage>()
    val chatMessages: List<ChatMessage> get() = _chatMessages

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

    fun addInitialInstruction() {
        if (_chatMessages.isEmpty()) {
            val instructions = """
                Welcome to the Smart Command Hub! 
                Available Commands:
                • \add [amount] [title] [expense/income]
                • \weeksum [optional dd.mm.yyyy]
                • \monthsum [optional mm.yyyy]
                • \yearsum [optional yyyy]
                • \budget [amount]
                • \goal [amount]
                • \recurring [title] [optional amount]
                • \search [title or category]
                • \predict
            """.trimIndent()
            _chatMessages.add(ChatMessage(instructions, false))
        }
    }

    // --- Command Processing Logic ---

    fun processCommand(input: String) {
        if (input.isBlank()) return
        _chatMessages.add(ChatMessage(input, true))
        
        val trimmed = input.trim()
        val parts = trimmed.split(" ").filter { it.isNotBlank() }
        if (parts.isEmpty()) return

        val command = parts[0].lowercase()
        viewModelScope.launch {
            when (command) {
                "\\add" -> handleAddCommand(parts)
                "\\weeksum" -> handleWeekSum(parts)
                "\\monthsum" -> handleMonthSum(parts)
                "\\yearsum" -> handleYearSum(parts)
                "\\budget" -> handleBudget(parts)
                "\\goal" -> handleGoal(parts)
                "\\recurring" -> handleRecurring(parts)
                "\\search" -> handleSearch(parts)
                "\\predict" -> handlePredict()
                else -> addAiMessage("Unknown command. Type \\help to see available formats.")
            }
        }
    }

    private suspend fun handleAddCommand(parts: List<String>) {
        if (parts.size < 4) {
            addAiMessage("Invalid format. Use: \\add [amount] [title] [expense/income]")
            return
        }

        try {
            val amount = parts[1].toDoubleOrNull() ?: throw Exception("Invalid amount")
            val title = parts[2]
            val typeInput = parts[3].lowercase()
            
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
            addAiMessage("Success! Added $type: $title (₹$amount) under category 'Others'")
        } catch (e: Exception) {
            addAiMessage("Error: ${e.message}")
        }
    }

    private suspend fun handleWeekSum(parts: List<String>) {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val inputFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        
        val calendar = Calendar.getInstance()
        if (parts.size > 1) {
            try {
                val date = inputFormat.parse(parts[1])
                calendar.time = date ?: Date()
            } catch (e: Exception) {
                addAiMessage("Invalid date format. Use dd.mm.yyyy")
                return
            }
        }

        val weekOfYear = calendar.get(Calendar.WEEK_OF_YEAR)
        val year = calendar.get(Calendar.YEAR)

        var income = 0.0
        var expense = 0.0

        transactions.forEach {
            try {
                val txDate = dateFormat.parse(it.date)
                val txCal = Calendar.getInstance().apply { time = txDate ?: Date() }
                if (txCal.get(Calendar.WEEK_OF_YEAR) == weekOfYear && txCal.get(Calendar.YEAR) == year) {
                    if (it.type == "Earn") income += it.amount else expense += it.amount
                }
            } catch (e: Exception) {}
        }

        addAiMessage("Weekly Summary (Week $weekOfYear, $year):\nIncome: ₹$income\nExpense: ₹$expense\nBalance: ₹${income - expense}")
    }

    private suspend fun handleMonthSum(parts: List<String>) {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val calendar = Calendar.getInstance()
        
        if (parts.size > 1) {
            val dateParts = parts[1].split(".")
            if (dateParts.size == 2) {
                val m = dateParts[0].toIntOrNull() ?: (calendar.get(Calendar.MONTH) + 1)
                val y = dateParts[1].toIntOrNull() ?: calendar.get(Calendar.YEAR)
                calendar.set(Calendar.MONTH, m - 1)
                calendar.set(Calendar.YEAR, y)
            } else {
                addAiMessage("Invalid format. Use mm.yyyy")
                return
            }
        }

        val month = calendar.get(Calendar.MONTH) + 1
        val year = calendar.get(Calendar.YEAR)

        var income = 0.0
        var expense = 0.0

        transactions.forEach {
            val p = it.date.split("/")
            if (p.size == 3 && p[1].toIntOrNull() == month && p[2].toIntOrNull() == year) {
                if (it.type == "Earn") income += it.amount else expense += it.amount
            }
        }
        val monthName = SimpleDateFormat("MMMM", Locale.getDefault()).format(calendar.time)
        addAiMessage("$monthName $year Summary:\nIncome: ₹$income\nExpense: ₹$expense\nBalance: ₹${income - expense}")
    }

    private suspend fun handleYearSum(parts: List<String>) {
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val calendar = Calendar.getInstance()
        val year = if (parts.size > 1) parts[1].toIntOrNull() ?: calendar.get(Calendar.YEAR) else calendar.get(Calendar.YEAR)

        var income = 0.0
        var expense = 0.0

        transactions.forEach {
            val p = it.date.split("/")
            if (p.size == 3 && p[2].toIntOrNull() == year) {
                if (it.type == "Earn") income += it.amount else expense += it.amount
            }
        }
        addAiMessage("Yearly Summary ($year):\nIncome: ₹$income\nExpense: ₹$expense\nBalance: ₹${income - expense}")
    }

    private fun handleBudget(parts: List<String>) {
        val monthId = budgetGoalRepository.getCurrentMonthId()
        val budgetGoal = budgetGoalRepository.getOrInitializeBudgetGoal(monthId)

        if (parts.size < 2) {
            addAiMessage("Your current monthly budget is ₹${String.format("%.2f", budgetGoal.budgetAmount)}")
            return
        }
        val amount = parts[1].toDoubleOrNull()
        if (amount != null && amount >= 0) {
            budgetGoalRepository.updateBudgetGoal(budgetGoal.copy(budgetAmount = amount))
            addAiMessage("✅ Monthly budget updated to ₹${String.format("%.2f", amount)}")
        } else {
            addAiMessage("❌ Invalid amount. Please enter a positive number.")
        }
    }

    private fun handleGoal(parts: List<String>) {
        val monthId = budgetGoalRepository.getCurrentMonthId()
        val budgetGoal = budgetGoalRepository.getOrInitializeBudgetGoal(monthId)

        if (parts.size < 2) {
            addAiMessage("Your current savings goal is ₹${String.format("%.2f", budgetGoal.savingsGoal)}")
            return
        }
        val amount = parts[1].toDoubleOrNull()
        if (amount != null && amount >= 0) {
            budgetGoalRepository.updateBudgetGoal(budgetGoal.copy(savingsGoal = amount))
            addAiMessage("✅ Savings goal updated to ₹${String.format("%.2f", amount)}")
        } else {
            addAiMessage("❌ Invalid amount. Please enter a positive number.")
        }
    }

    private suspend fun handleRecurring(parts: List<String>) {
        if (parts.size < 2) {
            addAiMessage("Please specify a title: \\recurring [title]")
            return
        }
        val title = parts[1]
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val existing = transactions.find { it.title.equals(title, ignoreCase = true) }

        if (existing != null) {
            // Already exists, re-add it with today's date
            val newTx = existing.copy(id = 0, date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()))
            withContext(Dispatchers.IO) { db.transactionDao().insert(newTx) }
            addAiMessage("Recurring transaction '$title' (₹${existing.amount}) added successfully.")
        } else {
            if (parts.size < 3) {
                addAiMessage("Title '$title' not found. Please use format: \\recurring [title] [amount]")
            } else {
                val amount = parts[2].toDoubleOrNull()
                if (amount != null) {
                    val newTx = Transaction(
                        date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()),
                        title = title,
                        description = "Recurring entry",
                        amount = amount,
                        type = "Spent"
                    )
                    withContext(Dispatchers.IO) { db.transactionDao().insert(newTx) }
                    addAiMessage("New recurring transaction '$title' (₹$amount) created and added.")
                } else {
                    addAiMessage("Invalid amount for new recurring item.")
                }
            }
        }
    }

    private suspend fun handleSearch(parts: List<String>) {
        if (parts.size < 2) {
            addAiMessage("Please specify search query: \\search [query]")
            return
        }
        val query = parts.subList(1, parts.size).joinToString(" ")
        
        // Search in transactions and categories
        val transactions = withContext(Dispatchers.IO) { db.transactionDao().getAllOnce() }
        val categories = withContext(Dispatchers.IO) { db.categoryDao().getAllOnce() }
        
        val matchedCategoryIds = categories.filter { it.name.contains(query, ignoreCase = true) }.map { it.id }
        
        val filtered = transactions.filter { 
            it.title.contains(query, ignoreCase = true) || matchedCategoryIds.contains(it.categoryId)
        }.sortedByDescending { 
            try { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).parse(it.date) } catch (e: Exception) { Date(0) } 
        }

        if (filtered.isEmpty()) {
            addAiMessage("No transactions found for '$query'")
            return
        }

        val table = StringBuilder("Search Results:\n\n")
        table.append("| Title | Amount | Date |\n")
        table.append("|-------|--------|------|\n")
        filtered.take(10).forEach {
            val amountStr = if (it.type == "Earn") "+₹${it.amount}" else "-₹${it.amount}"
            table.append("| ${it.title} | $amountStr | ${it.date} |\n")
        }
        if (filtered.size > 10) table.append("... and ${filtered.size - 10} more results.")
        
        addAiMessage(table.toString())
    }

    private fun handlePredict() {
        addAiMessage("Predictive analysis: Based on your current spending, you are likely to save ₹2,450 more this month if you reduce 'Food' expenses by 10%. (Placeholder Logic)")
    }

    private fun addAiMessage(text: String) {
        _chatMessages.add(ChatMessage(text, false))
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
        _chatMessages.add(ChatMessage(text, true))
        _isGenerating.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val inference = llmInference ?: throw Exception("AI not ready")
                val prompt = "<start_of_turn>user\n$text<end_of_turn>\n<start_of_turn>model\n"
                val response = inference.generateResponse(prompt)
                withContext(Dispatchers.Main) {
                    _chatMessages.add(ChatMessage(response, false))
                    _isGenerating.value = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _chatMessages.add(ChatMessage("Error: ${e.message}", false))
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

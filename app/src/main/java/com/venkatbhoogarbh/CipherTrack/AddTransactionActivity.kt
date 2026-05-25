package com.venkatbhoogarbh.CipherTrack

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import android.widget.Toast
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AddTransactionActivity : AppCompatActivity() {

    private lateinit var btnEarn: Button
    private lateinit var btnSpent: Button
    private lateinit var btnSave: Button
    private lateinit var categoryChipGroup: com.google.android.material.chip.ChipGroup
    private lateinit var categorySection: android.view.View

    private var selectedType: String? = null
    private var selectedCategoryId: Int? = null
    private var allCategories: List<Category> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_transaction)

        val date = intent.getStringExtra("date") ?: return

        val titleInput = findViewById<EditText>(R.id.titleInput)
        val descriptionInput = findViewById<EditText>(R.id.descriptionInput)
        val amountInput = findViewById<EditText>(R.id.amountInput)
        categoryChipGroup = findViewById(R.id.categoryChipGroup)
        categorySection = findViewById(R.id.categorySection)

        btnEarn = findViewById(R.id.earnButton)
        btnSpent = findViewById(R.id.spentButton)
        btnSave = findViewById(R.id.saveButton)

        // Load categories and initialize default categories if needed
        loadCategoriesAndInitialize()

        // Set initial colors
        btnEarn.setBackgroundColor(Color.parseColor("#2A2D4A"))
        btnSpent.setBackgroundColor(Color.parseColor("#2A2D4A"))

        btnEarn.setOnClickListener {
            selectType("Earn")
        }

        btnSpent.setOnClickListener {
            selectType("Spent")
        }

        btnSave.setOnClickListener {
            saveTransaction(
                titleInput.text.toString(),
                descriptionInput.text.toString(),
                amountInput.text.toString(),
                date
            )
        }
    }

    private fun selectType(type: String) {
        selectedType = type
        categorySection.visibility = android.view.View.VISIBLE

        if (type == "Earn") {
            btnEarn.setBackgroundColor(Color.parseColor("#E57373"))
            btnSpent.setBackgroundColor(Color.parseColor("#2A2D4A"))
            populateCategoryChips(CategoryType.INCOME)
        } else {
            btnEarn.setBackgroundColor(Color.parseColor("#2A2D4A"))
            btnSpent.setBackgroundColor(Color.parseColor("#E57373"))
            populateCategoryChips(CategoryType.EXPENSE)
        }

        showCustomToast("$type selected", 750)
    }

    private fun loadCategoriesAndInitialize() {
        CoroutineScope(Dispatchers.IO).launch {
            val db = AppDatabase.getInstance(this@AddTransactionActivity)
            val existingCategories = db.categoryDao().getAllOnce()
            
            if (existingCategories.isEmpty()) {
                // Initialize default categories
                initializeDefaultCategories(db)
                allCategories = db.categoryDao().getAllOnce()
            } else {
                allCategories = existingCategories
            }
            
            withContext(Dispatchers.Main) {
                // Categories are loaded, but section is hidden until Earn/Spent is selected
            }
        }
    }

    private fun initializeDefaultCategories(db: AppDatabase) {
        val incomeCategories = CategoryConstants.INCOME_CATEGORIES.map { 
            Category(name = it, type = CategoryType.INCOME) 
        }
        val expenseCategories = CategoryConstants.EXPENSE_CATEGORIES.map { 
            Category(name = it, type = CategoryType.EXPENSE) 
        }
        db.categoryDao().insertAll(incomeCategories + expenseCategories)
    }

    private fun populateCategoryChips(categoryType: CategoryType) {
        categoryChipGroup.removeAllViews()
        selectedCategoryId = null

        val filteredCategories = allCategories.filter { it.type == categoryType }
        
        for (category in filteredCategories) {
            val chip = com.google.android.material.chip.Chip(this).apply {
                text = category.name
                isCheckable = true
                isClickable = true
                
                // Styling to match user request (similar to image)
                setChipBackgroundColorResource(R.color.chip_background_color)
                setChipStrokeColorResource(R.color.chip_stroke_color)
                chipStrokeWidth = 2f
                setTextColor(Color.WHITE)
                
                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        selectedCategoryId = category.id
                    } else if (categoryChipGroup.checkedChipId == android.view.View.NO_ID) {
                        selectedCategoryId = null
                    }
                }
            }
            categoryChipGroup.addView(chip)
        }
    }

    private fun saveTransaction(title: String, description: String, amountText: String, date: String) {
        val amount = amountText.toDoubleOrNull()
        if (title.trim().isBlank()) {
            showMessage("REQUIRED: Please enter a transaction title")
            return
        }

        if (amount == null || amount <= 0) {
            showMessage("REQUIRED: Please enter a valid amount")
            return
        }

        if (selectedType == null) {
            showMessage("REQUIRED: Please select Income or Expense")
            return
        }

        // DOUBLE CHECK: Ensure a category chip is actually selected
        if (selectedCategoryId == null) {
            showMessage("REQUIRED: You must select a category for this transaction")
            
            // Shake the category section or scroll to it to highlight the requirement
            categorySection.requestFocus()
            return
        }
        
        // Use a default title if empty
        val finalTitle = if (title.isBlank()) "Transaction" else title

        CoroutineScope(Dispatchers.IO).launch {
            val transaction = Transaction(
                date = date,
                title = finalTitle,
                description = description,
                amount = amount,
                type = selectedType!!,
                categoryId = selectedCategoryId
            )

            val db = AppDatabase.getInstance(this@AddTransactionActivity)
            db.transactionDao().insert(transaction)

            withContext(Dispatchers.Main) {
                Toast.makeText(this@AddTransactionActivity, "Transaction Saved Successfully", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun showMessage(message: String) {
        showCustomToast(message, 1500)
    }

    private fun showCustomToast(message: String, durationMs: Long) {
        val toast = Toast.makeText(this, message, Toast.LENGTH_SHORT)
        toast.show()

        Handler(Looper.getMainLooper()).postDelayed({
            toast.cancel()
        }, durationMs)
    }
}
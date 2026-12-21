package com.venkatbhoogarbh.CipherTrack

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import android.widget.Toast
import android.graphics.Color
import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AddTransactionActivity : AppCompatActivity() {

    private lateinit var btnEarn: Button
    private lateinit var btnSpent: Button
    private lateinit var btnSave: Button
    private lateinit var titleInputLayout: TextInputLayout
    private lateinit var descriptionInputLayout: TextInputLayout
    private lateinit var amountInputLayout: TextInputLayout
    private lateinit var categoryChipGroup: com.google.android.material.chip.ChipGroup
    private lateinit var categorySection: android.view.View

    private var selectedType: String? = null
    private var selectedCategoryId: Int? = null
    private var allCategories: List<Category> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_transaction)

        setupWindowInsets()

        val date = intent.getStringExtra("date") ?: return

        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        val tvDate = findViewById<TextView>(R.id.tvDate)
        val tvDayName = findViewById<TextView>(R.id.tvDayName)

        tvDate.text = date
        try {
            val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
            val parsedDate = sdf.parse(date)
            if (parsedDate != null) {
                val dayFormat = java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault())
                tvDayName.text = dayFormat.format(parsedDate)
            }
        } catch (e: Exception) {
            tvDayName.text = ""
        }

        val titleInput = findViewById<EditText>(R.id.titleInput)
        val descriptionInput = findViewById<EditText>(R.id.descriptionInput)
        val amountInput = findViewById<EditText>(R.id.amountInput)
        titleInputLayout = findViewById(R.id.titleInputLayout)
        descriptionInputLayout = findViewById(R.id.descriptionInputLayout)
        amountInputLayout = findViewById(R.id.amountInputLayout)
        categoryChipGroup = findViewById(R.id.categoryChipGroup)
        categorySection = findViewById(R.id.categorySection)

        btnEarn = findViewById(R.id.earnButton)
        btnSpent = findViewById(R.id.spentButton)
        btnSave = findViewById(R.id.saveButton)

        // Load categories and initialize default categories if needed
        loadCategoriesAndInitialize()

        // Inline Validation: Reset error state on typing
        titleInput.doAfterTextChanged { titleInputLayout.error = null }
        descriptionInput.doAfterTextChanged { descriptionInputLayout.error = null }
        amountInput.doAfterTextChanged { amountInputLayout.error = null }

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

        val selectedColor = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary, Color.CYAN)
        val unselectedColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceVariant, Color.LTGRAY)
        
        val selectedTextColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
        val unselectedTextColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.BLACK)

        if (type == "Earn") {
            btnEarn.backgroundTintList = ColorStateList.valueOf(selectedColor)
            btnEarn.setTextColor(selectedTextColor)
            
            btnSpent.backgroundTintList = ColorStateList.valueOf(unselectedColor)
            btnSpent.setTextColor(unselectedTextColor)
            
            populateCategoryChips(CategoryType.INCOME)
        } else {
            btnEarn.backgroundTintList = ColorStateList.valueOf(unselectedColor)
            btnEarn.setTextColor(unselectedTextColor)
            
            btnSpent.backgroundTintList = ColorStateList.valueOf(selectedColor)
            btnSpent.setTextColor(selectedTextColor)
            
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
                
                // Theme-aware text color
                val chipSelectedTextColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE)
                val chipUnselectedTextColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.BLACK)
                
                // Set initial text color
                setTextColor(chipUnselectedTextColor)
                
                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        selectedCategoryId = category.id
                        setTextColor(chipSelectedTextColor)
                    } else {
                        setTextColor(chipUnselectedTextColor)
                        if (categoryChipGroup.checkedChipId == android.view.View.NO_ID) {
                            selectedCategoryId = null
                        }
                    }
                }
            }
            categoryChipGroup.addView(chip)
        }
    }

    private fun saveTransaction(title: String, description: String, amountText: String, date: String) {
        val amount = amountText.toDoubleOrNull()
        var isValid = true

        if (title.trim().isBlank()) {
            titleInputLayout.error = "Transaction title is required"
            isValid = false
        }

        if (amount == null || amount <= 0) {
            amountInputLayout.error = "Please enter a valid amount"
            isValid = false
        }

        if (selectedType == null) {
            Toast.makeText(this, "Please select Income or Expense", Toast.LENGTH_SHORT).show()
            isValid = false
        }

        // DOUBLE CHECK: Ensure a category chip is actually selected
        if (selectedCategoryId == null) {
            Toast.makeText(this, "Please select a category", Toast.LENGTH_SHORT).show()
            
            // Shake the category section or scroll to it to highlight the requirement
            categorySection.requestFocus()
            isValid = false
        }
        
        if (!isValid) return

        // Use a default title if empty
        val finalTitle = if (title.isBlank()) "Transaction" else title

        CoroutineScope(Dispatchers.IO).launch {
            val transaction = Transaction(
                date = date,
                title = finalTitle,
                description = description,
                amount = amount!!,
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

    private fun showCustomToast(message: String, durationMs: Long) {
        val toast = Toast.makeText(this, message, Toast.LENGTH_SHORT)
        toast.show()

        Handler(Looper.getMainLooper()).postDelayed({
            toast.cancel()
        }, durationMs)
    }

    private fun setupWindowInsets() {
        val root = findViewById<View>(R.id.addTransactionContent)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = systemBars.top, bottom = systemBars.bottom)
            insets
        }
    }
}
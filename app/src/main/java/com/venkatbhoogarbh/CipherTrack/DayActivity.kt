package com.venkatbhoogarbh.CipherTrack

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

import android.util.TypedValue
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.snackbar.Snackbar
import java.text.SimpleDateFormat
import java.util.*

class DayActivity : AppCompatActivity() {

    private lateinit var transactionContainer: LinearLayout
    private lateinit var dayTotal: TextView
    private lateinit var dateText: TextView
    private lateinit var dayText: TextView
    private lateinit var addTransactionFab: FloatingActionButton
    private lateinit var manualFab: FloatingActionButton
    private lateinit var speechFab: FloatingActionButton
    private lateinit var manualFabContainer: LinearLayout
    private lateinit var speechFabContainer: LinearLayout
    private var currentDate: String = ""
    private var deletedTransaction: Transaction? = null
    private var isFabExpanded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_day)

        currentDate = intent.getStringExtra("date") ?: return

        dateText = findViewById<TextView>(R.id.dateText)
        dayText = findViewById<TextView>(R.id.dayText)
        addTransactionFab = findViewById<FloatingActionButton>(R.id.addTransaction)
        manualFab = findViewById<FloatingActionButton>(R.id.manualFab)
        speechFab = findViewById<FloatingActionButton>(R.id.speechFab)
        manualFabContainer = findViewById<LinearLayout>(R.id.manualFabContainer)
        speechFabContainer = findViewById<LinearLayout>(R.id.speechFabContainer)
        val backButton = findViewById<ImageView>(R.id.backButton)

        transactionContainer = findViewById(R.id.transactionContainer)
        dayTotal = findViewById(R.id.dayTotal)

        setupWindowInsets()

        // Force FAB icons to white
        addTransactionFab.setColorFilter(android.graphics.Color.WHITE)
        manualFab.setColorFilter(android.graphics.Color.WHITE)
        speechFab.setColorFilter(android.graphics.Color.WHITE)

        dateText.text = currentDate
        dayText.text = getDayOfWeek(currentDate)

        backButton.setOnClickListener {
            finish()
        }

        addTransactionFab.setOnClickListener {
            toggleFabMenu()
        }

        manualFab.setOnClickListener {
            val intent = Intent(this, AddTransactionActivity::class.java)
            intent.putExtra("date", currentDate)
            startActivity(intent)
            toggleFabMenu()
        }

        speechFab.setOnClickListener {
            val intent = Intent(this, VoiceInputActivity::class.java)
            intent.putExtra("date", currentDate)
            startActivity(intent)
            toggleFabMenu()
        }
    }





    override fun onResume() {
        super.onResume()
        displayTransactions()
    }
    private val expenseCategoryMap = mapOf(
        7 to "Food/Drinks",
        8 to "Transport",
        9 to "Shopping",
        10 to "Bills/Utilities",
        11 to "Entertainment",
        12 to "Health",
        13 to "Others"
    )
    private val incomeCategoryMap = mapOf(
        1 to "Salary",
        2 to "Investment",
        3 to "Freelance",
        4 to "Gift",
        5 to "Bonus",
        6 to "Others"
    )
    private fun displayTransactions() {
        transactionContainer.removeAllViews()

        var total = 0.0
        val db = AppDatabase.getInstance(this)
        val transactionList = db.transactionDao().getAllOnce()

        // Calculate children amounts for parent transactions
        val childrenAmounts = mutableMapOf<Int, Double>()
        transactionList.forEach { transaction ->
            val parentId = transaction.parentId
            if (parentId != null) {
                val currentAmount = childrenAmounts[parentId] ?: 0.0
                if (transaction.type == "Earn") {
                    childrenAmounts[parentId] = currentAmount + transaction.amount
                } else {
                    childrenAmounts[parentId] = currentAmount - transaction.amount
                }
            }
        }

        // Resolve theme colors
        val cardBgColor = ContextCompat.getColor(this, R.color.transaction_card_bg)
        val textColorPrimary = ContextCompat.getColor(this, R.color.transaction_text_primary)
        val textColorSecondary = ContextCompat.getColor(this, R.color.transaction_text_secondary)

        for ((_, transaction) in transactionList.withIndex()) {

            if (transaction.date != currentDate) continue

            // Skip sub-transactions from main list (they'll be shown under parents)
            if (transaction.parentId != null) continue

            // Parent transaction amount: if has children, show parent amount (which already includes total); otherwise show own amount
            childrenAmounts[transaction.id] ?: 0.0
            val hasChildren = transactionList.any { it.parentId == transaction.id }
            val displayAmount = if (hasChildren) transaction.amount else transaction.amount
            val displayType = transaction.type

            if (displayType == "Earn") {
                total += displayAmount
            } else if (displayType == "Spent") {
                total -= displayAmount
            }

            // Material 3 Card for each transaction
            val card = MaterialCardView(this)
            val cardParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            cardParams.setMargins(0, 0, 0, 12)
            card.layoutParams = cardParams
            card.cardElevation = 2f
            card.radius = 16f
            card.strokeWidth = 0
            card.setCardBackgroundColor(cardBgColor)

            val cardContent = LinearLayout(this)
            cardContent.orientation = LinearLayout.HORIZONTAL
            cardContent.setPadding(20, 16, 20, 16)

            val textContainer = LinearLayout(this)
            textContainer.orientation = LinearLayout.VERTICAL
            textContainer.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )

            val titleText = TextView(this)
            titleText.text = transaction.title
            titleText.textSize = 16f
            titleText.setTypeface(null, android.graphics.Typeface.BOLD)
            titleText.setTextColor(textColorPrimary)

            val amountText = TextView(this)
            amountText.text = if (displayType == "Earn") "+₹${String.format("%.2f", Math.abs(displayAmount))}" else "-₹${String.format("%.2f", Math.abs(displayAmount))}"
            amountText.textSize = 18f
            amountText.setTypeface(null, android.graphics.Typeface.BOLD)

            if (displayType == "Earn") {
                amountText.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
            } else {
                amountText.setTextColor(android.graphics.Color.parseColor("#F44336"))
            }
            // 1. Convert "Earn" to "Income" and anything else ("Spent") to "Expense" for map keys
            val categoryName = when (displayType) {
                "Earn" -> transaction.categoryId?.let { id ->
                    incomeCategoryMap[id]
                } ?: ""
                else -> transaction.categoryId?.let { id ->
                    expenseCategoryMap[id]
                } ?: ""
            }
            

            val displayTypeName = when (displayType) {
                "Earn" -> "Income"
                else -> "Expense"
            }

            val cleanDescription = if (transaction.description.isNotBlank()) transaction.description else "No description"
            val descriptionCategoryText = if (categoryName.isNotEmpty()) {
                "$cleanDescription  •  $displayTypeName ($categoryName)"
            } else {
                cleanDescription
            }

            val descriptionText = TextView(this)
            descriptionText.text = descriptionCategoryText
            descriptionText.textSize = 13f
            descriptionText.setTextColor(textColorSecondary)
            descriptionText.setPadding(0, 4, 0, 0)


            textContainer.addView(titleText)
            textContainer.addView(amountText)
            textContainer.addView(descriptionText) // Add this line to display the category

            val menuButton = ImageView(this)
            val sizeInDp = 24
            val scale = resources.displayMetrics.density
            val sizeInPx = (sizeInDp * scale + 0.5f).toInt()

            val params = LinearLayout.LayoutParams(sizeInPx, sizeInPx)
            params.gravity = android.view.Gravity.CENTER_VERTICAL
            menuButton.layoutParams = params
            menuButton.setImageResource(R.drawable.ic_more_vert)
            menuButton.setColorFilter(textColorSecondary)
            menuButton.setPadding(12, 0, 12, 0)
            menuButton.setOnClickListener {
                showPopupMenu(menuButton, transaction)
            }

            cardContent.addView(textContainer)
            cardContent.addView(menuButton)
            card.addView(cardContent)

            transactionContainer.addView(card)

            // Add sub-transactions with indentation
            val subTransactions = transactionList.filter { it.parentId == transaction.id }
            subTransactions.forEach { subTransaction ->
                val subCard = MaterialCardView(this)
                val subCardParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                subCardParams.setMargins(32, 0, 0, 8)
                subCard.layoutParams = subCardParams
                subCard.cardElevation = 1f
                subCard.radius = 12f
                subCard.strokeWidth = 0
                subCard.setCardBackgroundColor(cardBgColor)

                val subCardContent = LinearLayout(this)
                subCardContent.orientation = LinearLayout.HORIZONTAL
                subCardContent.setPadding(16, 12, 16, 12)

                val subTextContainer = LinearLayout(this)
                subTextContainer.orientation = LinearLayout.VERTICAL
                subTextContainer.layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )

                val subTitleText = TextView(this)
                subTitleText.text = "  → ${subTransaction.title}"
                subTitleText.textSize = 14f
                subTitleText.setTextColor(textColorPrimary)

                val subAmountText = TextView(this)
                subAmountText.text = if (subTransaction.type == "Earn") "+₹${subTransaction.amount}" else "-₹${subTransaction.amount}"
                subAmountText.textSize = 15f

                if (subTransaction.type == "Earn") {
                    subAmountText.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
                } else {
                    subAmountText.setTextColor(android.graphics.Color.parseColor("#F44336"))
                }

                val subDescriptionText = TextView(this)
                subDescriptionText.text = if (subTransaction.description.isNotBlank()) "  ${subTransaction.description}" else ""
                subDescriptionText.textSize = 12f
                subDescriptionText.setTextColor(textColorSecondary)
                subDescriptionText.setPadding(0, 2, 0, 0)

                subTextContainer.addView(subTitleText)
                subTextContainer.addView(subAmountText)
                subTextContainer.addView(subDescriptionText)

                val subMenuButton = ImageView(this)
                val subParams = LinearLayout.LayoutParams(sizeInPx, sizeInPx)
                subParams.gravity = android.view.Gravity.CENTER_VERTICAL
                subMenuButton.layoutParams = subParams
                subMenuButton.setImageResource(R.drawable.ic_more_vert)
                subMenuButton.setColorFilter(textColorSecondary)
                subMenuButton.setPadding(8, 0, 8, 0)
                subMenuButton.setOnClickListener {
                    showPopupMenu(subMenuButton, subTransaction)
                }

                subCardContent.addView(subTextContainer)
                subCardContent.addView(subMenuButton)
                subCard.addView(subCardContent)

                transactionContainer.addView(subCard)
            }
        }

        dayTotal.text = "₹${String.format("%.2f", total)}"

        // Update total color based on value
        val defaultColor = ContextCompat.getColor(this, R.color.transaction_text_primary)

        if (total < 0) {
            dayTotal.setTextColor(android.graphics.Color.parseColor("#F44336"))
        } else if (total > 0) {
            dayTotal.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
        } else {
            dayTotal.setTextColor(defaultColor)
        }
    }

    private fun getDayOfWeek(dateString: String): String {
        return try {
            val format = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            val date = format.parse(dateString)
            val dayFormat = SimpleDateFormat("EEEE", Locale.getDefault())
            dayFormat.format(date ?: Date())
        } catch (e: Exception) {
            ""
        }
    }

    private fun showPopupMenu(view: View, transaction: Transaction) {
        val db = AppDatabase.getInstance(this)
        val transactionList = db.transactionDao().getAllOnce()
        val hasChildren = transactionList.any { it.parentId == transaction.id }

        val popup = PopupMenu(this, view)
        popup.menu.add("Edit")
        popup.menu.add("Delete")

        // Only show "Nest under" if it's NOT a parent (doesn't have children)
        if (!hasChildren) {
            popup.menu.add("Nest under")
        }
        
        // Only show "Add sub item" for top-level transactions
        if (transaction.parentId == null) {
            popup.menu.add("Add sub item")
        }

        popup.setOnMenuItemClickListener { item ->
            when (item.title) {
                "Edit" -> showEditDialog(transaction)
                "Delete" -> deleteTransaction(transaction)
                "Nest under" -> showNestUnderDialog(transaction)
                "Add sub item" -> showAddSubItemDialog(transaction)
            }
            true
        }

        popup.show()
    }

    private fun deleteTransaction(transaction: Transaction) {
        val db = AppDatabase.getInstance(this)
        deletedTransaction = transaction
        db.transactionDao().delete(transaction)
        displayTransactions()

        Snackbar.make(transactionContainer, "Transaction deleted", Snackbar.LENGTH_LONG)
            .setAction("Undo") {
                undoDelete()
            }
            .show()
    }

    private fun undoDelete() {
        val transaction = deletedTransaction ?: return
        val db = AppDatabase.getInstance(this)
        db.transactionDao().insert(transaction)
        deletedTransaction = null
        displayTransactions()
    }

    private fun toggleFabMenu() {
        isFabExpanded = !isFabExpanded

        // Rotate main FAB
        val rotation = if (isFabExpanded) 45f else 0f
        ObjectAnimator.ofFloat(addTransactionFab, "rotation", rotation).apply {
            duration = 300
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        // Animate sub-FAB containers visibility
        val subFabContainers = listOf(manualFabContainer, speechFabContainer)
        subFabContainers.forEachIndexed { index, container ->
            if (isFabExpanded) {
                container.scaleX = 0f
                container.scaleY = 0f
                container.alpha = 0f
                container.visibility = View.VISIBLE
                val animatorSet = AnimatorSet()
                val scaleX = ObjectAnimator.ofFloat(container, "scaleX", 0f, 1f)
                val scaleY = ObjectAnimator.ofFloat(container, "scaleY", 0f, 1f)
                val alpha = ObjectAnimator.ofFloat(container, "alpha", 0f, 1f)
                animatorSet.playTogether(scaleX, scaleY, alpha)
                animatorSet.duration = 300
                animatorSet.interpolator = AccelerateDecelerateInterpolator()
                animatorSet.startDelay = (index * 50).toLong()
                animatorSet.start()
            } else {
                val animatorSet = AnimatorSet()
                val scaleX = ObjectAnimator.ofFloat(container, "scaleX", 1f, 0f)
                val scaleY = ObjectAnimator.ofFloat(container, "scaleY", 1f, 0f)
                val alpha = ObjectAnimator.ofFloat(container, "alpha", 1f, 0f)
                animatorSet.playTogether(scaleX, scaleY, alpha)
                animatorSet.duration = 200
                animatorSet.interpolator = AccelerateDecelerateInterpolator()
                animatorSet.startDelay = ((subFabContainers.size - 1 - index) * 30).toLong()
                animatorSet.start()
                animatorSet.addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        container.visibility = View.INVISIBLE
                        container.scaleX = 1f
                        container.scaleY = 1f
                        container.alpha = 1f
                    }
                })
            }
        }
    }

    private fun showEditDialog(transaction: Transaction) {
        val db = AppDatabase.getInstance(this)
        val transactionList = db.transactionDao().getAllOnce()
        val hasChildren = transactionList.any { it.parentId == transaction.id }

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(40, 20, 40, 10)

        // Title input with Material TextInputLayout
        val titleInputLayout = com.google.android.material.textfield.TextInputLayout(this)
        titleInputLayout.boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
        val titleInput = com.google.android.material.textfield.TextInputEditText(this)
        titleInput.hint = "Title"
        titleInput.setText(transaction.title)
        titleInputLayout.addView(titleInput)

        // Description input with Material TextInputLayout
        val descriptionInputLayout = com.google.android.material.textfield.TextInputLayout(this)
        descriptionInputLayout.boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
        val descriptionInput = com.google.android.material.textfield.TextInputEditText(this)
        descriptionInput.hint = "Description"
        descriptionInput.setText(transaction.description)
        descriptionInputLayout.addView(descriptionInput)

        // Amount input with Material TextInputLayout
        val amountInputLayout = com.google.android.material.textfield.TextInputLayout(this)
        amountInputLayout.boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
        val amountInput = com.google.android.material.textfield.TextInputEditText(this)
        amountInput.hint = "Amount"
        amountInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        amountInput.setText(transaction.amount.toString())
        amountInputLayout.addView(amountInput)

        // Disable amount input if this is a parent transaction
        if (hasChildren) {
            amountInput.isEnabled = false
            amountInputLayout.alpha = 0.5f
        }

        // Transaction type selector
        val typeLabel = TextView(this)
        typeLabel.text = "\nTransaction Type"
        typeLabel.textSize = 14f
        typeLabel.setPadding(0, 16, 0, 8)

        val segmentedButtonGroup = com.google.android.material.button.MaterialButtonToggleGroup(this)
        segmentedButtonGroup.orientation = com.google.android.material.button.MaterialButtonToggleGroup.HORIZONTAL
        segmentedButtonGroup.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        segmentedButtonGroup.isSelectionRequired = true
        segmentedButtonGroup.isSingleSelection = true

        val spentButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        spentButton.text = "Spent"
        spentButton.id = View.generateViewId()
        spentButton.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val earnButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        earnButton.text = "Earn"
        earnButton.id = View.generateViewId()
        earnButton.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        segmentedButtonGroup.addView(spentButton)
        segmentedButtonGroup.addView(earnButton)

        // Disable type selector if this is a parent transaction
        if (hasChildren) {
            spentButton.isEnabled = false
            earnButton.isEnabled = false
            segmentedButtonGroup.alpha = 0.5f
        }

        // Set teal color for selected state
        val tealColor = ContextCompat.getColor(this, R.color.transaction_text_primary)
        segmentedButtonGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                if (checkedId == spentButton.id) {
                    spentButton.setBackgroundColor(tealColor)
                    spentButton.setTextColor(android.graphics.Color.WHITE)
                    earnButton.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    earnButton.setTextColor(tealColor)
                } else {
                    earnButton.setBackgroundColor(tealColor)
                    earnButton.setTextColor(android.graphics.Color.WHITE)
                    spentButton.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    spentButton.setTextColor(tealColor)
                }
            }
        }

        // Initialize button colors based on current selection
        if (transaction.type == "Earn") {
            earnButton.setBackgroundColor(tealColor)
            earnButton.setTextColor(android.graphics.Color.WHITE)
            spentButton.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            spentButton.setTextColor(tealColor)
        } else {
            spentButton.setBackgroundColor(tealColor)
            spentButton.setTextColor(android.graphics.Color.WHITE)
            earnButton.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            earnButton.setTextColor(tealColor)
        }

        // Set current type
        if (transaction.type == "Earn") {
            segmentedButtonGroup.check(earnButton.id)
        } else {
            segmentedButtonGroup.check(spentButton.id)
        }

        layout.addView(titleInputLayout)
        layout.addView(descriptionInputLayout)
        layout.addView(amountInputLayout)
        layout.addView(typeLabel)
        layout.addView(segmentedButtonGroup)

        AlertDialog.Builder(this)
            .setTitle("Edit Transaction")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->

                val newTitle = titleInput.text.toString()
                val newDescription = descriptionInput.text.toString()
                val newAmount = if (hasChildren) transaction.amount else amountInput.text.toString().toDoubleOrNull()
                val newType = if (hasChildren) transaction.type else if (segmentedButtonGroup.checkedButtonId == earnButton.id) "Earn" else "Spent"

                if (newTitle.isNotEmpty() && newAmount != null) {
                    val db = AppDatabase.getInstance(this)
                    val updated = transaction.copy(
                        title = newTitle,
                        description = newDescription,
                        amount = newAmount,
                        type = newType
                    )
                    db.transactionDao().update(updated)
                    displayTransactions()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showNestUnderDialog(transaction: Transaction) {
        val db = AppDatabase.getInstance(this)
        val list = db.transactionDao().getAllOnce()

        // Get potential parent transactions from current day only (excluding current transaction and its descendants)
        val parentTransactions = list.filter { 
            it.id != transaction.id && 
            it.parentId != transaction.id &&
            it.date == currentDate
        }

        if (parentTransactions.isEmpty()) {
            Toast.makeText(this, "No parent transactions available for this day", Toast.LENGTH_SHORT).show()
            return
        }

        val titles = parentTransactions.map { it.title }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Nest under")
            .setItems(titles) { _, which ->
                val selectedParent = parentTransactions[which]
                val updated = transaction.copy(parentId = selectedParent.id)
                db.transactionDao().update(updated)
                displayTransactions()
                Toast.makeText(this, "Nested under ${selectedParent.title}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddSubItemDialog(parentTransaction: Transaction) {
        val db = AppDatabase.getInstance(this)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(40, 20, 40, 10)

        val titleInputLayout = com.google.android.material.textfield.TextInputLayout(this)
        titleInputLayout.boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
        val titleInput = com.google.android.material.textfield.TextInputEditText(this)
        titleInput.hint = "Title"
        titleInputLayout.addView(titleInput)

        val descriptionInputLayout = com.google.android.material.textfield.TextInputLayout(this)
        descriptionInputLayout.boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
        val descriptionInput = com.google.android.material.textfield.TextInputEditText(this)
        descriptionInput.hint = "Description"
        descriptionInputLayout.addView(descriptionInput)

        val amountInputLayout = com.google.android.material.textfield.TextInputLayout(this)
        amountInputLayout.boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
        val amountInput = com.google.android.material.textfield.TextInputEditText(this)
        amountInput.hint = "Amount"
        amountInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        amountInputLayout.addView(amountInput)

        val typeLabel = TextView(this)
        typeLabel.text = "\nTransaction Type"
        typeLabel.textSize = 14f
        typeLabel.setPadding(0, 16, 0, 8)

        val segmentedButtonGroup = com.google.android.material.button.MaterialButtonToggleGroup(this)
        segmentedButtonGroup.orientation = com.google.android.material.button.MaterialButtonToggleGroup.HORIZONTAL
        segmentedButtonGroup.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        segmentedButtonGroup.isSelectionRequired = true
        segmentedButtonGroup.isSingleSelection = true

        val spentButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        spentButton.text = "Spent"
        spentButton.id = View.generateViewId()
        spentButton.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val earnButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        earnButton.text = "Earn"
        earnButton.id = View.generateViewId()
        earnButton.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        segmentedButtonGroup.addView(spentButton)
        segmentedButtonGroup.addView(earnButton)

        val tealColor = ContextCompat.getColor(this, R.color.transaction_text_primary)
        segmentedButtonGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                if (checkedId == spentButton.id) {
                    spentButton.setBackgroundColor(tealColor)
                    spentButton.setTextColor(android.graphics.Color.WHITE)
                    earnButton.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    earnButton.setTextColor(tealColor)
                } else {
                    earnButton.setBackgroundColor(tealColor)
                    earnButton.setTextColor(android.graphics.Color.WHITE)
                    spentButton.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    spentButton.setTextColor(tealColor)
                }
            }
        }

        segmentedButtonGroup.check(spentButton.id)

        layout.addView(titleInputLayout)
        layout.addView(descriptionInputLayout)
        layout.addView(amountInputLayout)
        layout.addView(typeLabel)
        layout.addView(segmentedButtonGroup)

        AlertDialog.Builder(this)
            .setTitle("Add Sub Item to ${parentTransaction.title}")
            .setView(layout)
            .setPositiveButton("Add") { _, _ ->
                val title = titleInput.text.toString()
                val description = descriptionInput.text.toString()
                val amount = amountInput.text.toString().toDoubleOrNull()
                val type = if (segmentedButtonGroup.checkedButtonId == earnButton.id) "Earn" else "Spent"

                if (title.isNotEmpty() && amount != null) {
                    val subTransaction = Transaction(
                        date = parentTransaction.date,
                        title = title,
                        description = description,
                        amount = amount,
                        type = type,
                        parentId = parentTransaction.id
                    )
                    db.transactionDao().insert(subTransaction)
                    displayTransactions()
                    Toast.makeText(this, "Sub item added", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupWindowInsets() {
        val root = findViewById<View>(R.id.dayRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = systemBars.top, bottom = systemBars.bottom)
            insets
        }
    }
}
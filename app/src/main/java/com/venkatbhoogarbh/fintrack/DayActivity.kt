package com.venkatbhoogarbh.CipherTrack

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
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
    private lateinit var scanFab: FloatingActionButton
    private lateinit var manualFabContainer: LinearLayout
    private lateinit var speechFabContainer: LinearLayout
    private lateinit var scanFabContainer: LinearLayout
    private var currentDate: String = ""
    private var deletedTransaction: Transaction? = null
    private var isFabExpanded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_day)
        supportActionBar?.hide()

        currentDate = intent.getStringExtra("date") ?: return

        dateText = findViewById<TextView>(R.id.dateText)
        dayText = findViewById<TextView>(R.id.dayText)
        addTransactionFab = findViewById<FloatingActionButton>(R.id.addTransaction)
        manualFab = findViewById<FloatingActionButton>(R.id.manualFab)
        speechFab = findViewById<FloatingActionButton>(R.id.speechFab)
        scanFab = findViewById<FloatingActionButton>(R.id.scanFab)
        manualFabContainer = findViewById<LinearLayout>(R.id.manualFabContainer)
        speechFabContainer = findViewById<LinearLayout>(R.id.speechFabContainer)
        scanFabContainer = findViewById<LinearLayout>(R.id.scanFabContainer)
        val backButton = findViewById<ImageView>(R.id.backButton)

        transactionContainer = findViewById(R.id.transactionContainer)
        dayTotal = findViewById(R.id.dayTotal)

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

        scanFab.setOnClickListener {
            // TODO: Implement scan
            toggleFabMenu()
        }
    }





    override fun onResume() {
        super.onResume()
        displayTransactions()
    }

    private fun displayTransactions() {
        transactionContainer.removeAllViews()

        var total = 0.0
        val db = AppDatabase.getInstance(this)
        val transactionList = db.transactionDao().getAll()

        // Resolve theme colors
        val cardBgColor = ContextCompat.getColor(this, R.color.transaction_card_bg)
        val textColorPrimary = ContextCompat.getColor(this, R.color.transaction_text_primary)
        val textColorSecondary = ContextCompat.getColor(this, R.color.transaction_text_secondary)

        for ((index, transaction) in transactionList.withIndex()) {

            if (transaction.date != currentDate) continue

            if (transaction.type == "Earn") {
                total += transaction.amount
            } else if (transaction.type == "Spent") {
                total -= transaction.amount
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
            amountText.text = if (transaction.type == "Earn") "+₹${transaction.amount}" else "-₹${transaction.amount}"
            amountText.textSize = 18f
            amountText.setTypeface(null, android.graphics.Typeface.BOLD)

            if (transaction.type == "Earn") {
                amountText.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
            } else {
                amountText.setTextColor(android.graphics.Color.parseColor("#F44336"))
            }

            val descriptionText = TextView(this)
            descriptionText.text = if (transaction.description.isNotBlank()) transaction.description else "No description"
            descriptionText.textSize = 13f
            descriptionText.setTextColor(textColorSecondary)
            descriptionText.setPadding(0, 4, 0, 0)

            textContainer.addView(titleText)
            textContainer.addView(amountText)
            textContainer.addView(descriptionText)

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
                showPopupMenu(menuButton, index)
            }

            cardContent.addView(textContainer)
            cardContent.addView(menuButton)
            card.addView(cardContent)

            transactionContainer.addView(card)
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

    private fun showPopupMenu(view: View, index: Int) {
        val popup = PopupMenu(this, view)
        popup.menu.add("Edit")
        popup.menu.add("Delete")

        popup.setOnMenuItemClickListener { item ->
            when (item.title) {
                "Edit" -> showEditDialog(index)
                "Delete" -> deleteTransaction(index)
            }
            true
        }

        popup.show()
    }

    private fun deleteTransaction(index: Int) {
        val db = AppDatabase.getInstance(this)
        val list = db.transactionDao().getAll()

        if (index >= 0 && index < list.size) {
            val transaction = list[index]
            deletedTransaction = transaction
            db.transactionDao().delete(transaction)
            displayTransactions()

            Snackbar.make(transactionContainer, "Transaction deleted", Snackbar.LENGTH_LONG)
                .setAction("Undo") {
                    undoDelete()
                }
                .show()
        }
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
        val subFabContainers = listOf(manualFabContainer, speechFabContainer, scanFabContainer)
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

    private fun showEditDialog(index: Int) {
        val db = AppDatabase.getInstance(this)
        val list = db.transactionDao().getAll()

        if (index < 0 || index >= list.size) return

        val transaction = list[index]

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(40, 20, 40, 10)

        val titleInput = EditText(this)
        titleInput.hint = "Title"
        titleInput.setText(transaction.title)

        val descriptionInput = EditText(this)
        descriptionInput.hint = "Description"
        descriptionInput.setText(transaction.description)

        val amountInput = EditText(this)
        amountInput.hint = "Amount"
        amountInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
        amountInput.setText(transaction.amount.toString())

        layout.addView(titleInput)
        layout.addView(descriptionInput)
        layout.addView(amountInput)

        AlertDialog.Builder(this)
            .setTitle("Edit Transaction")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->

                val newTitle = titleInput.text.toString()
                val newDescription = descriptionInput.text.toString()
                val newAmount = amountInput.text.toString().toDoubleOrNull()

                if (newTitle.isNotEmpty() && newAmount != null) {
                    val db = AppDatabase.getInstance(this)
                    val updated = transaction.copy(
                        title = newTitle,
                        description = newDescription,
                        amount = newAmount
                    )
                    db.transactionDao().update(updated)
                    displayTransactions()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
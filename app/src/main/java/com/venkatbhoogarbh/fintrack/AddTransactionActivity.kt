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

class AddTransactionActivity : AppCompatActivity() {

    private lateinit var btnEarn: Button
    private lateinit var btnSpent: Button
    private lateinit var btnSave: Button

    private var selectedType: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_transaction)

        val date = intent.getStringExtra("date") ?: return

        val titleInput = findViewById<EditText>(R.id.titleInput)
        val descriptionInput = findViewById<EditText>(R.id.descriptionInput)
        val amountInput = findViewById<EditText>(R.id.amountInput)

        btnEarn = findViewById(R.id.earnButton)
        btnSpent = findViewById(R.id.spentButton)
        btnSave = findViewById(R.id.saveButton)

        // Set initial colors
        btnEarn.setBackgroundColor(Color.parseColor("#0CA3AA"))
        btnSpent.setBackgroundColor(Color.parseColor("#0CA3AA"))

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

        if (type == "Earn") {
            btnEarn.setBackgroundColor(Color.parseColor("#00838F"))
            btnSpent.setBackgroundColor(Color.parseColor("#0CA3AA"))
        } else {
            btnEarn.setBackgroundColor(Color.parseColor("#0CA3AA"))
            btnSpent.setBackgroundColor(Color.parseColor("#00838F"))
        }

        showCustomToast("$type selected", 750)
    }

    private fun saveTransaction(title: String, description: String, amountText: String, date: String) {
        val amount = amountText.toDoubleOrNull()

        if (title.isBlank()) {
            showMessage("Please enter title")
            return
        }

        if (amount == null) {
            showMessage("Please enter valid amount")
            return
        }

        if (selectedType == null) {
            showMessage("Please select Earn or Spent")
            return
        }

        val transaction = Transaction(
            date = date,
            title = title,
            description = description,
            amount = amount,
            type = selectedType!!
        )

        val db = AppDatabase.getInstance(this)
        db.transactionDao().insert(transaction)

        finish()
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
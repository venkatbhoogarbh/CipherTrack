package com.venkatbhoogarbh.CipherTrack

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import java.util.Calendar
import java.util.Locale

class HomeFragment : Fragment() {

    private lateinit var monthYearText: TextView
    private lateinit var calendarGrid: GridLayout
    private lateinit var monthTotal: TextView
    private lateinit var recentTransactionsContainer: LinearLayout
    private lateinit var searchBar: EditText
    private lateinit var searchResultsContainer: ScrollView
    private lateinit var searchResultsList: LinearLayout
    private lateinit var mainContent: ScrollView
    private var currentMonth = 0
    private var currentYear = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        monthYearText = view.findViewById(R.id.monthYearText)
        calendarGrid = view.findViewById(R.id.calendarGrid)
        monthTotal = view.findViewById(R.id.monthTotal)
        recentTransactionsContainer = view.findViewById(R.id.recentTransactionsContainer)
        searchBar = view.findViewById(R.id.searchBar)
        searchResultsContainer = view.findViewById(R.id.searchResultsContainer)
        searchResultsList = view.findViewById(R.id.searchResultsList)
        mainContent = view.findViewById(R.id.mainContent)
        val prevMonthBtn: ImageView = view.findViewById(R.id.prevMonth)
        val nextMonthBtn: ImageView = view.findViewById(R.id.nextMonth)

        val calendar = Calendar.getInstance()
        currentMonth = calendar.get(Calendar.MONTH)
        currentYear = calendar.get(Calendar.YEAR)

        generateCalendar()

        // Month navigation handlers
        prevMonthBtn.setOnClickListener {
            if (currentMonth == 0) {
                currentMonth = 11
                currentYear -= 1
            } else {
                currentMonth -= 1
            }
            generateCalendar()
        }

        nextMonthBtn.setOnClickListener {
            if (currentMonth == 11) {
                currentMonth = 0
                currentYear += 1
            } else {
                currentMonth += 1
            }
            generateCalendar()
        }

        // Search functionality
        val clearButton: ImageView = view.findViewById(R.id.clearSearchButton)
        clearButton.visibility = View.GONE

        searchBar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().trim()
                if (query.isNotEmpty()) {
                    performSearch(query)
                    searchResultsContainer.visibility = View.VISIBLE
                    mainContent.visibility = View.GONE
                    // show clear button only when the field has focus
                    if (searchBar.isFocused) clearButton.visibility = View.VISIBLE
                } else {
                    searchResultsContainer.visibility = View.GONE
                    mainContent.visibility = View.VISIBLE
                    clearButton.visibility = View.GONE
                }
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        // Clear button handling
        clearButton.setOnClickListener {
            searchBar.text.clear()
            searchResultsContainer.visibility = View.GONE
            mainContent.visibility = View.VISIBLE
            clearButton.visibility = View.GONE
        }

        // Show clear button only when searchBar has focus and contains text
        searchBar.setOnFocusChangeListener { _, hasFocus ->
            val hasText = searchBar.text?.toString()?.trim()?.isNotEmpty() == true
            clearButton.visibility = if (hasFocus && hasText) View.VISIBLE else View.GONE
        }
    }

    private fun performSearch(query: String) {
        val db = AppDatabase.getInstance(requireContext())
        val searchResults = db.transactionDao().searchTransactions("%$query%")
        displaySearchResults(searchResults)
    }

    private fun displaySearchResults(transactions: List<Transaction>) {
        searchResultsList.removeAllViews()

        if (transactions.isEmpty()) {
            val emptyText = TextView(requireContext())
            emptyText.text = getString(R.string.no_results)
            emptyText.textSize = 14f
            val textColorSecondary = ContextCompat.getColor(requireContext(), R.color.transaction_text_secondary)
            emptyText.setTextColor(textColorSecondary)
            emptyText.gravity = android.view.Gravity.CENTER
            searchResultsList.addView(emptyText)
            return
        }

        // Resolve theme colors
        val typedValue = TypedValue()
        requireContext().theme.resolveAttribute(android.R.attr.windowBackground, typedValue, true)
        val cardBgColor = ContextCompat.getColor(requireContext(), R.color.transaction_card_bg)

        requireContext().theme.resolveAttribute(android.R.attr.textColorPrimary, typedValue, true)
        val textColorPrimary = ContextCompat.getColor(requireContext(), R.color.transaction_text_primary)

        requireContext().theme.resolveAttribute(android.R.attr.textColorSecondary, typedValue, true)
        val textColorSecondary = ContextCompat.getColor(requireContext(), R.color.transaction_text_secondary)

        for (transaction in transactions) {
            val card = com.google.android.material.card.MaterialCardView(requireContext())
            val cardParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            cardParams.setMargins(0, 0, 0, 8)
            card.layoutParams = cardParams
            card.cardElevation = 0f
            card.radius = 12f
            card.strokeWidth = 0
            card.setCardBackgroundColor(cardBgColor)

            val cardContent = LinearLayout(requireContext())
            cardContent.orientation = LinearLayout.VERTICAL
            cardContent.setPadding(16, 12, 16, 12)

            val topRow = LinearLayout(requireContext())
            topRow.orientation = LinearLayout.HORIZONTAL

            val textContainer = LinearLayout(requireContext())
            textContainer.orientation = LinearLayout.VERTICAL
            textContainer.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )

            val titleText = TextView(requireContext())
            titleText.text = transaction.title
            titleText.textSize = 14f
            titleText.setTypeface(null, android.graphics.Typeface.BOLD)
            titleText.setTextColor(textColorPrimary)

            val descriptionText = TextView(requireContext())
            descriptionText.text = transaction.description
            descriptionText.textSize = 12f
            descriptionText.setTextColor(textColorSecondary)
            descriptionText.setPadding(0, 4, 0, 0)

            val amountText = TextView(requireContext())
            amountText.text = if (transaction.type == "Earn") "+ ₹${transaction.amount}" else "- ₹${transaction.amount}"
            amountText.textSize = 14f
            amountText.setTypeface(null, android.graphics.Typeface.BOLD)

            if (transaction.type == "Earn") {
                amountText.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
            } else {
                amountText.setTextColor(android.graphics.Color.parseColor("#F44336"))
            }

            val dateText = TextView(requireContext())
            dateText.text = transaction.date
            dateText.textSize = 12f
            dateText.setTextColor(textColorSecondary)
            dateText.setPadding(0, 4, 0, 0)

            textContainer.addView(titleText)
            textContainer.addView(descriptionText)
            topRow.addView(textContainer)
            topRow.addView(amountText)

            cardContent.addView(topRow)
            cardContent.addView(dateText)
            card.addView(cardContent)

            card.setOnClickListener {
                val intent = Intent(requireContext(), DayActivity::class.java)
                intent.putExtra("date", transaction.date)
                startActivity(intent)
            }

            searchResultsList.addView(card)
        }
    }

    private fun generateCalendar() {
        calendarGrid.removeAllViews()

        val calendar = Calendar.getInstance()
        calendar.set(currentYear, currentMonth, 1)

        val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) - 1

        monthYearText.text = "${getMonthName(currentMonth)}, $currentYear"

        for (i in 0 until firstDayOfWeek) {
            val emptyView = TextView(requireContext())
            val params = GridLayout.LayoutParams()
            params.width = 0
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            params.setMargins(5, 5, 5, 5)
            emptyView.layoutParams = params
            calendarGrid.addView(emptyView)
        }

        val todayCalendar = Calendar.getInstance()
        val todayDay = todayCalendar.get(Calendar.DAY_OF_MONTH)
        val todayMonth = todayCalendar.get(Calendar.MONTH)
        val todayYear = todayCalendar.get(Calendar.YEAR)

        for (day in 1..daysInMonth) {
            val dayContainer = LinearLayout(requireContext())
            dayContainer.orientation = LinearLayout.VERTICAL
            dayContainer.gravity = android.view.Gravity.CENTER
            dayContainer.setPadding(8, 12, 8, 12)

            val dayView = TextView(requireContext())
            dayView.text = day.toString()
            dayView.textSize = 14f
            dayView.gravity = android.view.Gravity.CENTER

            if (day == todayDay && currentMonth == todayMonth && currentYear == todayYear) {
                dayView.setTextColor(android.graphics.Color.parseColor("#00838F"))
                dayView.textSize = 16f
                dayView.setTypeface(null, android.graphics.Typeface.BOLD)
                dayContainer.setBackgroundResource(R.drawable.circle_background)
            }

            val dailyBalance = try {
                calculateDailyBalance(day, currentMonth, currentYear)
            } catch (e: Exception) {
                android.util.Log.e("HomeFragment", "Error in calculateDailyBalance: ${e.message}")
                0.0
            }

            val dotView = android.view.View(requireContext())
            val dotSize = 6
            val dotParams = LinearLayout.LayoutParams(dotSize, dotSize)
            dotParams.topMargin = 6
            dotView.layoutParams = dotParams

            if (dailyBalance > 0) {
                dotView.setBackgroundColor(android.graphics.Color.parseColor("#4CAF50"))
            } else if (dailyBalance < 0) {
                dotView.setBackgroundColor(android.graphics.Color.parseColor("#F44336"))
            } else {
                dotView.setBackgroundColor(android.graphics.Color.parseColor("#9E9E9E"))
            }

            dayContainer.addView(dayView)
            dayContainer.addView(dotView)

            val params = GridLayout.LayoutParams()
            params.width = 0
            params.height = GridLayout.LayoutParams.WRAP_CONTENT
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            params.setMargins(4, 8, 4, 8)
            dayContainer.layoutParams = params

            dayContainer.setOnClickListener {
                val formattedMonth = String.format("%02d", currentMonth + 1)
                val formattedDay = String.format("%02d", day)
                val date = "$formattedDay/$formattedMonth/$currentYear"

                val intent = Intent(requireContext(), DayActivity::class.java)
                intent.putExtra("date", date)
                startActivity(intent)
            }

            calendarGrid.addView(dayContainer)
        }

        val formattedMonth = String.format("%02d", currentMonth + 1)
        val formattedYear = currentYear.toString()
        calculateMonthlyExpense(formattedYear, formattedMonth)
        displayRecentTransactions()
    }

    private fun displayRecentTransactions() {
        recentTransactionsContainer.removeAllViews()

        val db = AppDatabase.getInstance(requireContext())
        val parentTransactions = db.transactionDao().getParentTransactions()
        val recentTransactions = parentTransactions.takeLast(5).reversed()

        // Resolve theme colors
        val typedValue = TypedValue()
        requireContext().theme.resolveAttribute(android.R.attr.windowBackground, typedValue, true)
        val cardBgColor = ContextCompat.getColor(requireContext(), R.color.transaction_card_bg)

        requireContext().theme.resolveAttribute(android.R.attr.textColorPrimary, typedValue, true)
        val textColorPrimary = ContextCompat.getColor(requireContext(), R.color.transaction_text_primary)

        requireContext().theme.resolveAttribute(android.R.attr.textColorSecondary, typedValue, true)
        val textColorSecondary = ContextCompat.getColor(requireContext(), R.color.transaction_text_secondary)

        for (transaction in recentTransactions) {
            val card = com.google.android.material.card.MaterialCardView(requireContext())
            val cardParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            cardParams.setMargins(0, 0, 0, 8)
            card.layoutParams = cardParams
            card.cardElevation = 0f
            card.radius = 12f
            card.strokeWidth = 0
            card.setCardBackgroundColor(cardBgColor)

            val cardContent = LinearLayout(requireContext())
            cardContent.orientation = LinearLayout.VERTICAL
            cardContent.setPadding(16, 12, 16, 12)

            val topRow = LinearLayout(requireContext())
            topRow.orientation = LinearLayout.HORIZONTAL

            val textContainer = LinearLayout(requireContext())
            textContainer.orientation = LinearLayout.VERTICAL
            textContainer.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )

            val titleText = TextView(requireContext())
            titleText.text = transaction.title
            titleText.textSize = 14f
            titleText.setTypeface(null, android.graphics.Typeface.BOLD)
            titleText.setTextColor(textColorPrimary)

            val amountText = TextView(requireContext())
            amountText.text = if (transaction.type == "Earn") "+ ₹${transaction.amount}" else "- ₹${transaction.amount}"
            amountText.textSize = 14f
            amountText.setTypeface(null, android.graphics.Typeface.BOLD)

            if (transaction.type == "Earn") {
                amountText.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
            } else {
                amountText.setTextColor(android.graphics.Color.parseColor("#F44336"))
            }

            val dateText = TextView(requireContext())
            dateText.text = transaction.date
            dateText.textSize = 12f
            dateText.setTextColor(textColorSecondary)
            dateText.setPadding(0, 4, 0, 0)

            textContainer.addView(titleText)
            topRow.addView(textContainer)
            topRow.addView(amountText)

            cardContent.addView(topRow)
            cardContent.addView(dateText)

            // Add child transactions if any
            val subTransactions = db.transactionDao().getSubTransactions(transaction.id)
            if (subTransactions.isNotEmpty()) {
                val divider = View(requireContext())
                divider.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1
                )
                divider.setBackgroundColor(textColorSecondary)
                divider.alpha = 0.3f
                divider.setPadding(0, 8, 0, 0)
                cardContent.addView(divider)

                for (subTx in subTransactions) {
                    val subRow = LinearLayout(requireContext())
                    subRow.orientation = LinearLayout.HORIZONTAL
                    subRow.setPadding(16, 4, 0, 4)

                    val subTitle = TextView(requireContext())
                    subTitle.text = getString(R.string.sub_title_format, subTx.title)
                    subTitle.textSize = 12f
                    subTitle.setTextColor(textColorSecondary)
                    subTitle.layoutParams = LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    )

                    val subAmount = TextView(requireContext())
                    subAmount.text = getString(R.string.amount_format, subTx.amount.toString())
                    subAmount.textSize = 12f
                    subAmount.setTextColor(textColorSecondary)

                    subRow.addView(subTitle)
                    subRow.addView(subAmount)
                    cardContent.addView(subRow)
                }
            }

            card.addView(cardContent)

            card.setOnClickListener {
                val intent = Intent(requireContext(), DayActivity::class.java)
                intent.putExtra("date", transaction.date)
                startActivity(intent)
            }

            recentTransactionsContainer.addView(card)
        }

        if (recentTransactions.isEmpty()) {
            val emptyText = TextView(requireContext())
            emptyText.text = getString(R.string.no_recent_transactions)
            emptyText.textSize = 14f
            emptyText.setTextColor(textColorSecondary)
            emptyText.gravity = android.view.Gravity.CENTER
            recentTransactionsContainer.addView(emptyText)
        }
    }

    private fun calculateDailyBalance(day: Int, month: Int, year: Int): Double {
        try {
            val db = AppDatabase.getInstance(requireContext())
            val transactionList = db.transactionDao().getAllOnce()
            var dailyBalance = 0.0

            val formattedMonth = String.format("%02d", month + 1)
            val formattedDay = String.format("%02d", day)
            val targetDate = "$formattedDay/$formattedMonth/$year"

            for (transaction in transactionList) {
                if (transaction.date == targetDate) {
                    if (transaction.type.equals("Earn", ignoreCase = true)) {
                        dailyBalance += transaction.amount
                    } else if (transaction.type.equals("Spent", ignoreCase = true)) {
                        dailyBalance -= transaction.amount
                    }
                }
            }

            return dailyBalance
        } catch (e: Exception) {
            android.util.Log.e("HomeFragment", "Error calculating daily balance: ${e.message}")
            return 0.0
        }
    }

    private fun calculateMonthlyExpense(selectedYear: String, selectedMonth: String) {
        val db = AppDatabase.getInstance(requireContext())
        val transactionList = db.transactionDao().getAllOnce()
        var totalExpense = 0.0

        for (transaction in transactionList) {
            val dateParts = transaction.date.split("/")
            if (dateParts.size < 3) continue

            val month = dateParts[1]
            val year = dateParts[2]

            if (year == selectedYear && month == selectedMonth) {
                if (transaction.type.equals("Earn", ignoreCase = true)) {
                    totalExpense += transaction.amount
                } else if (transaction.type.equals("Spent", ignoreCase = true)) {
                    totalExpense -= transaction.amount
                }
            }
        }

        updateMonthlyTotal(totalExpense)
    }

    private fun updateMonthlyTotal(amount: Double) {
        monthTotal.text = String.format(Locale.getDefault(), "₹ %.2f", amount)

        val defaultColor = ContextCompat.getColor(requireContext(), R.color.transaction_text_primary)

        if (amount < 0) {
            monthTotal.setTextColor(android.graphics.Color.parseColor("#F44336"))
        } else if (amount > 0) {
            monthTotal.setTextColor(android.graphics.Color.parseColor("#4CAF50"))
        } else {
            monthTotal.setTextColor(defaultColor)
        }
    }

    private fun getMonthName(month: Int): String {
        return arrayOf(
            "January", "February", "March", "April",
            "May", "June", "July", "August",
            "September", "October", "November", "December"
        )[month]
    }

    override fun onResume() {
        super.onResume()
        displayRecentTransactions()

        val formattedMonth = String.format("%02d", currentMonth + 1)
        val formattedYear = currentYear.toString()
        calculateMonthlyExpense(formattedYear, formattedMonth)
    }
}
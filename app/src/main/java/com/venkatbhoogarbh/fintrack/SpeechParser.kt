package com.venkatbhoogarbh.CipherTrack

/**
 * Data class representing a parsed transaction item from voice input
 */
data class TransactionItem(
    val name: String,
    val amount: Int,
    val type: String = "Spent" // Default to expense, can be "Earn" for income
)

/**
 * SpeechParser - Multilingual Voice-to-Transaction parser
 * Optimized for low-memory Android devices
 */
class SpeechParser {

    // Slang map for multilingual number words (case-insensitive lookup)
    private val slangMap = mapOf(
        "das" to 10,
        "so" to 100,
        "padi" to 10,
        "vanda" to 100
    )

    // Regex pattern to match numeric digits
    private val numberPattern = Regex("\\d+")

    // Income keywords (case-insensitive)
    private val incomeKeywords = setOf(
        "salary", "income", "earn", "earned", "earning",
        "bonus", "profit", "gain", "salary", "wages",
        "dividend", "interest", "refund", "return", "cashback",
        "stipend"
    )

    /**
     * Parses voice input string into a list of TransactionItem objects
     * Handles code-switching (mixing languages) with case-insensitive matching
     * Detects income keywords to mark transactions as "Earn" instead of "Spent"
     * 
     * @param input Raw text from Android Speech Recognizer
     * @return List of TransactionItem objects with name, amount, and type
     */
    fun parseInput(input: String): List<TransactionItem> {
        val items = mutableListOf<TransactionItem>()
        
        // Trim and normalize input
        val normalizedInput = input.trim().lowercase()
        
        // Split by whitespace
        val words = normalizedInput.split("\\s+".toRegex())
        
        var i = 0
        while (i < words.size) {
            val currentWord = words[i]
            
            // Try to get amount from slang map
            val slangAmount = slangMap[currentWord]
            
            if (slangAmount != null) {
                // Current word is a slang number, look back for the item name
                if (i > 0) {
                    val itemName = words[i - 1]
                    val type = determineTransactionType(itemName)
                    items.add(TransactionItem(itemName.capitalize(), slangAmount, type))
                }
                i++
            } else {
                // Check if current word is a numeric digit
                val numericMatch = numberPattern.find(currentWord)
                
                if (numericMatch != null) {
                    val amount = numericMatch.value.toInt()
                    
                    // Look back for the item name
                    if (i > 0) {
                        val itemName = words[i - 1]
                        val type = determineTransactionType(itemName)
                        items.add(TransactionItem(itemName.capitalize(), amount, type))
                    }
                    i++
                } else {
                    // Check if the next word is a number (numeric or slang)
                    if (i + 1 < words.size) {
                        val nextWord = words[i + 1]
                        val nextSlangAmount = slangMap[nextWord]
                        val nextNumericMatch = numberPattern.find(nextWord)
                        
                        if (nextSlangAmount != null || nextNumericMatch != null) {
                            // Current word is an item name, next word is the amount
                            val amount = nextSlangAmount ?: nextNumericMatch!!.value.toInt()
                            val type = determineTransactionType(currentWord)
                            items.add(TransactionItem(currentWord.capitalize(), amount, type))
                            i += 2
                        } else {
                            i++
                        }
                    } else {
                        i++
                    }
                }
            }
        }
        
        return items
    }

    /**
     * Determines if a transaction is income (Earn) or expense (Spent) based on keywords
     */
    private fun determineTransactionType(itemName: String): String {
        return if (incomeKeywords.contains(itemName.lowercase())) {
            "Earn"
        } else {
            "Spent"
        }
    }

    // Helper function to capitalize first letter
    private fun String.capitalize(): String {
        return if (isNotEmpty()) {
            this[0].uppercaseChar() + substring(1)
        } else {
            this
        }
    }
}

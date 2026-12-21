package com.venkatbhoogarbh.CipherTrack

import java.util.Locale

/**
 * Data class representing a parsed transaction item from voice input
 */
data class TransactionItem(
    val name: String,
    val amount: Double,
    val type: String // "Earn" or "Spent"
)

/**
 * Data class representing a group of transactions (Normal or Parent-Child)
 */
data class TransactionGroup(
    val parentTitle: String? = null,
    val items: List<TransactionItem> = emptyList(),
    val isParentChild: Boolean = false
)

/**
 * SpeechParser - Pattern-based Voice-to-Transaction parser
 * Supports standard format: [title] for [amount] [income/expense]
 * Supports parent-child format: parent [title] child [title] for [amount] [type] ... end
 */
class SpeechParser {

    /**
     * Parses voice input string into a list of TransactionGroup objects
     * 
     * @param input Raw text from Android Speech Recognizer
     * @return List of TransactionGroup objects
     */
    fun parseInput(input: String): List<TransactionGroup> {
        val groups = mutableListOf<TransactionGroup>()
        val normalizedInput = input.trim().lowercase(Locale.getDefault())
        
        // 1. Extract Parent-Child blocks: parent (...) child (...) end
        val parentPattern = Regex("parent\\s+(.+?)\\s+child\\s+(.+?)\\s+end")
        var remainingText = normalizedInput

        parentPattern.findAll(normalizedInput).forEach { match ->
            val pTitle = match.groupValues[1].trim()
            val childrenPart = match.groupValues[2].trim()
            val childItems = parseStandardItems(childrenPart)
            
            if (childItems.isNotEmpty()) {
                groups.add(TransactionGroup(
                    parentTitle = pTitle.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
                    items = childItems,
                    isParentChild = true
                ))
            }
            // Mark this part as processed to avoid double parsing in step 2
            remainingText = remainingText.replace(match.value, " [PROCESSED] ")
        }

        // 2. Handle remaining Normal transactions
        val normalItems = parseStandardItems(remainingText)
        normalItems.forEach { 
            groups.add(TransactionGroup(items = listOf(it), isParentChild = false))
        }

        return groups
    }

    /**
     * Helper to parse sequential standard items: [title] for [amount] [income/expense]
     */
    private fun parseStandardItems(input: String): List<TransactionItem> {
        val items = mutableListOf<TransactionItem>()
        // Pattern: capture (anything) followed by 'for' (numbers) and (income/expense)
        val pattern = Regex("(.+?)\\s+for\\s+(\\d+\\.?\\d*)\\s+(income|expense)")
        
        pattern.findAll(input).forEach { match ->
            val rawTitle = match.groupValues[1].trim()
            val amount = match.groupValues[2].toDoubleOrNull() ?: 0.0
            val typeStr = match.groupValues[3]
            
            // Cleanup title: remove markers and leading 'child' if it was part of a parent block
            val cleanTitle = rawTitle
                .replace("[processed]", "")
                .replace(Regex("^child\\s+"), "")
                .trim()
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            
            if (cleanTitle.isNotEmpty() && amount > 0) {
                val type = if (typeStr == "income") "Earn" else "Spent"
                items.add(TransactionItem(cleanTitle, amount, type))
            }
        }
        return items
    }
}

package com.venkatbhoogarbh.CipherTrack

/**
 * Data class representing a parsed transaction item from bill scanning
 */
data class BillTransactionItem(
    val name: String,
    val amount: Double
)

/**
 * BillParser - Parses OCR text from bills to extract transaction items
 * Optimized for low-memory Android devices
 */
class BillParser {

    // Regex pattern to match price formats (₹100, 100.00, etc.)
    private val pricePattern = Regex("₹?[0-9]+\\.?[0-9]*")

    // Common bill item keywords to filter out
    private val filterKeywords = setOf(
        "total", "subtotal", "tax", "discount", "gst", "vat",
        "amount", "payable", "bill", "invoice", "date", "time",
        "cash", "card", "credit", "debit", "change", "balance"
    )

    /**
     * Parses OCR text from a bill into a list of BillTransactionItem objects
     * 
     * @param ocrText Raw text from ML Kit Text Recognition
     * @return List of BillTransactionItem objects with name and amount
     */
    fun parseBill(ocrText: String): List<BillTransactionItem> {
        val items = mutableListOf<BillTransactionItem>()
        
        // Split by lines
        val lines = ocrText.lines()
        
        for (line in lines) {
            val trimmedLine = line.trim()
            if (trimmedLine.isEmpty()) continue
            
            // Try to extract price from line
            val priceMatch = pricePattern.find(trimmedLine)
            
            if (priceMatch != null) {
                val priceText = priceMatch.value.replace("₹", "").replace(",", "")
                val amount = priceText.toDoubleOrNull()
                
                if (amount != null && amount > 0) {
                    // Extract item name (everything before the price)
                    val itemText = trimmedLine.substring(0, priceMatch.range.first).trim()
                    
                    // Filter out common non-item lines
                    val lowerItemText = itemText.lowercase()
                    if (!filterKeywords.any { it in lowerItemText } && itemText.isNotEmpty()) {
                        // Clean up item name (remove extra spaces, special chars)
                        val cleanName = cleanItemName(itemText)
                        items.add(BillTransactionItem(cleanName, amount))
                    }
                }
            }
        }
        
        return items
    }

    /**
     * Cleans up item name by removing extra spaces and special characters
     */
    private fun cleanItemName(name: String): String {
        return name
            .replace(Regex("[^a-zA-Z0-9\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .capitalize()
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

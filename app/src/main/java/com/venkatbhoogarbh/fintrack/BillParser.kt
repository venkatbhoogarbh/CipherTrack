package com.venkatbhoogarbh.CipherTrack

/**
 * Data class representing a parsed transaction item from bill scanning
 */
data class BillTransactionItem(
    val name: String,
    val amount: Double,
    val quantity: String = "",
    val description: String = ""
)

/**
 * BillParser - Parses OCR text from bills to extract transaction items
 * Optimized for food bills with quantity, GST, and offer detection
 */
class BillParser {

    // Regex pattern to match price formats (₹100, 100.00, etc.)
    private val pricePattern = Regex("₹?[0-9,]+\\.?[0-9]*")
    
    // Regex to match quantity (e.g., "2x", "Qty: 2", "2 pcs", "2 nos")
    private val quantityPattern = Regex("(?i)(?:qty|quantity|\\bx\\b|pcs|nos|pieces)?\\s*([0-9]+)")
    
    // Regex to match GST/Tax (e.g., "GST 18%", "Tax: 5%")
    private val taxPattern = Regex("(?i)(?:gst|vat|tax|cgst|sgst)\\s*[:]?\\s*([0-9]+(?:\\.[0-9]+)?)%?")
    
    // Regex to match offers/discounts (e.g., "OFFER 10%", "Discount: ₹50")
    private val offerPattern = Regex("(?i)(?:offer|discount|off)\\s*[:]?\\s*(?:₹)?([0-9,]+(?:\\.[0-9]*)?)%?")

    // Common bill item keywords to filter out
    private val filterKeywords = setOf(
        "total", "subtotal", "amount", "payable", "bill", "invoice", "date", "time",
        "cash", "card", "credit", "debit", "change", "balance", "grand", "net"
    )
    
    // Food-related keywords to prioritize
    private val foodKeywords = setOf(
        "food", "meal", "rice", "curry", "biryani", "pizza", "burger", "chicken", "mutton",
        "fish", "veg", "non-veg", "drink", "beverage", "coffee", "tea", "juice", "water",
        "soda", "coke", "pepsi", "fries", "sandwich", "roll", "wrap", "noodle", "soup",
        "salad", "dessert", "cake", "ice cream", "chocolate", "bread", "butter", "cheese",
        "milk", "egg", "breakfast", "lunch", "dinner", "snack", "starter", "appetizer",
        "main", "course", "side", "dish", "menu", "order", "item", "plate", "bowl", "cup",
        "glass", "bottle", "can", "packet", "piece", "slice", "serving"
    )

    /**
     * Parses OCR text from a bill into a list of BillTransactionItem objects
     * 
     * @param ocrText Raw text from ML Kit Text Recognition
     * @return List of BillTransactionItem objects with name, amount, quantity, and description
     */
    fun parseBill(ocrText: String): List<BillTransactionItem> {
        val items = mutableListOf<BillTransactionItem>()
        val lines = ocrText.lines()
        
        // Extract GST and offers from the entire text
        val gstInfo = extractGST(ocrText)
        val offerInfo = extractOffers(ocrText)
        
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
                    
                    // Extract quantity from item text
                    val quantityMatch = quantityPattern.find(itemText)
                    val quantity = quantityMatch?.groupValues?.get(2) ?: ""
                    
                    // Remove quantity from item name for cleaner name
                    val itemNameWithoutQty = if (quantityMatch != null) {
                        itemText.substring(0, quantityMatch.range.first).trim()
                    } else {
                        itemText
                    }
                    
                    // Filter out common non-item lines
                    val lowerItemText = itemNameWithoutQty.lowercase()
                    if (!filterKeywords.any { it in lowerItemText } && itemNameWithoutQty.isNotEmpty()) {
                        // Clean up item name
                        val cleanName = cleanItemName(itemNameWithoutQty)
                        
                        // Build description with quantity, GST, and offer info
                        val description = buildDescription(quantity, gstInfo, offerInfo)
                        
                        items.add(BillTransactionItem(cleanName, amount, quantity, description))
                    }
                }
            }
        }
        
        return items
    }
    
    /**
     * Extracts GST information from the bill text
     */
    private fun extractGST(text: String): String {
        val gstMatches = taxPattern.findAll(text).toList()
        if (gstMatches.isNotEmpty()) {
            return gstMatches.joinToString(", ") { "GST ${it.groupValues[1]}%" }
        }
        return ""
    }
    
    /**
     * Extracts offer/discount information from the bill text
     */
    private fun extractOffers(text: String): String {
        val offerMatches = offerPattern.findAll(text).toList()
        if (offerMatches.isNotEmpty()) {
            return offerMatches.joinToString(", ") { "Offer ${it.groupValues[1]}${if (it.value.contains("%")) "%" else ""}" }
        }
        return ""
    }
    
    /**
     * Builds description string with quantity, GST, and offers
     */
    private fun buildDescription(quantity: String, gst: String, offer: String): String {
        val parts = mutableListOf<String>()
        
        if (quantity.isNotEmpty()) {
            parts.add("Qty: $quantity")
        }
        
        if (gst.isNotEmpty()) {
            parts.add(gst)
        }
        
        if (offer.isNotEmpty()) {
            parts.add(offer)
        }
        
        return if (parts.isNotEmpty()) parts.joinToString(", ") else "Bill scan"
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

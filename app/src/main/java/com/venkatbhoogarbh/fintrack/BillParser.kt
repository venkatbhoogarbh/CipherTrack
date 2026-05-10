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
 * BillParser - Advanced parser with noise rejection and line-joining heuristics.
 */
class BillParser {

    var detectedBusinessName: String = "Bill Scan"
        private set

    // Matches price formats: supports decimals or integers, handles commas and currencies
    private val pricePattern = Regex("(?:₹|Rs\\.?|INR|€|\\$|EUR)?\\s*([0-9,]+(?:\\.[0-9]{1,2})?)")
    
    // Matches standalone quantity prefixes or hints
    private val standaloneQtyPattern = Regex("^([0-9]{1,2})\\s+")
    private val quantityKeywordPattern = Regex("(?i)(?:qty|quantity|\\bx\\b|pcs|nos)\\s*[:\\-]?\\s*([0-9]+)")
    
    // Table header keywords
    private val headerKeywords = setOf("item", "price", "qty", "quantity", "total", "amount", "rate", "description")

    // Summary/Footer keywords (lines to skip entirely)
    private val footerKeywords = setOf(
        "total", "sub-total", "subtotal", "payable", "grand", "net", "amount due", 
        "cgst", "sgst", "gst", "tax", "vat", "round", "cash", "card", "change", "balance"
    )

    // Noise keywords (lines containing these should be scrutinized or skipped)
    private val noiseKeywords = setOf(
        "date", "time", "invoice", "bill", "tel", "phone", "welcome", "thank", "table", 
        "waiter", "host", "pax", "receipt", "pincode", "zip", "gstin", "address", 
        "service", "road", "layout", "lane", "street", "bengaluru", "karnataka", "india"
    )

    fun parseBill(ocrText: String): List<BillTransactionItem> {
        val items = mutableListOf<BillTransactionItem>()
        val lines = ocrText.lines().map { it.trim() }.filter { it.length > 2 }
        
        android.util.Log.d("BillParser", "Total lines after filtering: ${lines.size}")
        
        extractBusinessName(lines)
        android.util.Log.d("BillParser", "Detected business: $detectedBusinessName")
        
        var pendingName: String? = null
        
        for (line in lines) {
            val lowerLine = line.lowercase()
            android.util.Log.d("BillParser", "Processing line: $line")
            
            // 1. Structural Filtering
            if (headerKeywords.count { it in lowerLine } >= 2) {
                android.util.Log.d("BillParser", "Filtered: Header keyword match")
                continue
            }
            if (footerKeywords.any { it in lowerLine }) {
                android.util.Log.d("BillParser", "Filtered: Footer keyword match")
                pendingName = null // Reset on footer
                continue
            }
            if (isNoiseLine(line)) {
                android.util.Log.d("BillParser", "Filtered: Noise line")
                pendingName = null
                continue
            }

            // 2. Extract Prices
            val priceMatches = pricePattern.findAll(line).toList()
            android.util.Log.d("BillParser", "Price matches found: ${priceMatches.size}")
            
            if (priceMatches.isEmpty()) {
                // No price on this line? This might be a split-line item name.
                // Only remember it if it doesn't look like a noise line.
                if (line.split(" ").size >= 2 && !noiseKeywords.any { it in lowerLine }) {
                    pendingName = line
                    android.util.Log.d("BillParser", "Set pending name: $pendingName")
                }
                continue
            }

            // Pick the line total (usually the last price)
            val lineTotalMatch = priceMatches.last()
            val amountText = lineTotalMatch.groupValues[1].replace(",", "")
            val amount = amountText.toDoubleOrNull() ?: continue
            
            android.util.Log.d("BillParser", "Amount: $amount")
            
            // 3. Validation: Reject IDs/Pincodes misread as prices
            if (isLikelyIdNumber(amountText, amount)) {
                android.util.Log.d("BillParser", "Filtered: Likely ID number")
                pendingName = null
                continue
            }
            
            if (amount <= 5) { // Likely a false positive
                android.util.Log.d("BillParser", "Filtered: Amount <= 5")
                pendingName = null
                continue
            }

            // 4. Resolve Name and Quantity
            var itemName = ""
            var quantity = ""
            
            // Everything before the price on the current line
            val rawNamePart = line.substring(0, lineTotalMatch.range.first).trim()
            android.util.Log.d("BillParser", "Raw name part: $rawNamePart")
            
            if (rawNamePart.length < 3 && pendingName != null) {
                // If the name part on this line is empty or too short, use the pending name from the previous line
                itemName = pendingName
                android.util.Log.d("BillParser", "Using pending name: $itemName")
            } else {
                itemName = rawNamePart
            }
            
            // Extract quantity from either current line or prefixes
            val prefixMatch = standaloneQtyPattern.find(itemName)
            if (prefixMatch != null) {
                quantity = prefixMatch.groupValues[1]
                itemName = itemName.substring(prefixMatch.range.last).trim()
                android.util.Log.d("BillParser", "Quantity from prefix: $quantity")
            } else {
                val qtyKeywordMatch = quantityKeywordPattern.find(line)
                if (qtyKeywordMatch != null) {
                    quantity = qtyKeywordMatch.groupValues[1]
                    android.util.Log.d("BillParser", "Quantity from keyword: $quantity")
                } else if (priceMatches.size >= 2) {
                    // Middle column check for quantity
                    for (m in priceMatches.dropLast(1).reversed()) {
                        val valStr = m.groupValues[1].replace(",", "")
                        val value = valStr.toDoubleOrNull() ?: continue
                        if (value > 0 && value < 50 && !valStr.contains(".")) {
                            quantity = value.toInt().toString()
                            android.util.Log.d("BillParser", "Quantity from middle column: $quantity")
                            break
                        }
                    }
                }
            }

            val cleanName = cleanItemName(itemName)
            android.util.Log.d("BillParser", "Clean name: $cleanName")
            
            if (cleanName.isNotEmpty() && !noiseKeywords.any { it == cleanName.lowercase() }) {
                android.util.Log.d("BillParser", "Adding item: $cleanName, Amount: $amount, Qty: $quantity")
                items.add(BillTransactionItem(
                    name = cleanName, 
                    amount = amount, 
                    quantity = quantity, 
                    description = if (quantity.isNotEmpty()) "Quantity: $quantity" else "Bill scan"
                ))
            } else {
                android.util.Log.d("BillParser", "Filtered: Clean name empty or matches noise keyword")
            }
            
            // Reset state
            pendingName = null
        }
        
        android.util.Log.d("BillParser", "Total items parsed: ${items.size}")
        return items
    }

    private fun isNoiseLine(line: String): Boolean {
        val lower = line.lowercase()
        // Aggressively reject lines that look like address or metadata
        if (lower.contains("pincode") || lower.contains("inv no") || lower.contains("date:")) return true
        if (lower.contains("road") || lower.contains("layout") || lower.contains("service rd")) return true
        
        // Reject lines that are JUST numbers (could be phone numbers or pincodes)
        if (line.matches(Regex("^[0-9\\s+\\-]+$")) && line.length > 5) return true
        
        return false
    }

    private fun isLikelyIdNumber(text: String, value: Double): Boolean {
        // 6-digit number starting with 5 or 6 (Pincode)
        if (text.matches(Regex("[56][0-9]{5}"))) return true
        
        // Values like 2024, 2025, 2026 (Years)
        if (value >= 2020.0 && value <= 2030.0 && !text.contains(".")) return true
        
        // Likely an invoice number or phone suffix
        if (value > 5000 && !text.contains(".") && text.length >= 4) {
             // If we haven't found any items yet, a large integer is probably noise
             return true
        }
        
        return false
    }

    private fun extractBusinessName(lines: List<String>) {
        // Business names are usually in the first 3 lines and are bold/distinct
        for (i in 0 until minOf(3, lines.size)) {
            val line = lines[i].trim()
            val lower = line.lowercase()
            
            if (line.length > 3 && 
                !line.contains(Regex("[0-9]")) && // Names usually don't have numbers
                !noiseKeywords.any { it in lower } &&
                headerKeywords.none { it in lower }) {
                detectedBusinessName = line
                return
            }
        }
    }

    private fun cleanItemName(name: String): String {
        var cleaned = name
            .replace(pricePattern, "")
            .replace(standaloneQtyPattern, "")
            .replace(Regex("[^a-zA-Z0-9\\s/\\-]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        
        return if (cleaned.isNotEmpty()) {
            cleaned[0].uppercaseChar() + cleaned.substring(1)
        } else ""
    }
}

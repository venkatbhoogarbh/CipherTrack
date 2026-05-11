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
 * BillParser - Parser for multi-column bills where items and prices are on different lines
 */
class BillParser {


    var detectedBusinessName: String = "Bill Scan"
        private set

    // Matches price formats: supports decimals or integers, handles commas and currencies
    private val pricePattern = Regex("(?:₹|Rs\\.?|INR|€|\\$|EUR)?\\s*([0-9,]+(?:\\.[0-9]{1,2})?)")
    
    // Matches prices at the end of a line (for multi-column bills)
    private val priceAtEndPattern = Regex("(?:₹|Rs\\.?|INR|€|\\$|EUR)?\\s*([0-9,]+(?:\\.[0-9]{1,2})?)\\s*$")
    
    // Matches quantity patterns (e.g., "2x", "Qty: 2", "2 pcs") - more specific to avoid false matches
    private val quantityPattern = Regex("(?:qty|quantity)\\s*[:\\-]?\\s*(\\d+)|(\\d+)\\s*[×x]\\s*(?!\\d)|(\\d+)\\s*(?:pcs|pc|piece|items|nos)", RegexOption.IGNORE_CASE)
    
    // Matches item codes/SKUs (to ignore)
    private val itemCodePattern = Regex("^[A-Z]{2,}\\d{4,}$|^[0-9]{6,}$")
    
    // Keywords to skip (bill metadata, not actual items)
    private val skipKeywords = setOf(
        "gst", "cgst", "sgst", "vat", "tax", "total", "subtotal", "sub-total",
        "grand", "net", "payable", "due", "balance", "cash", "card", "change",
        "invoice", "inv", "bill", "receipt", "date", "time", "table", "pax",
        "round", "off", "discount", "offer", "service", "charge", "fee", "qty", "quantity",
        "price", "amount", "rate", "item", "description", "save", "paper", "nature",
        "thank", "you", "visit", "again", "eco", "friendly", "green", "environment",
        "no", "refund", "exchange", "terms", "conditions", "footer", "header",
        "name", "road", "layout", "bengaluru", "karnataka", "palace", "hotel",
        "restaurant", "cafe", "kitchen", "bar", "lounge", "court", "house",
        "service", "street", "area", "colony", "nagar", "main", "cross","time"
    )

    fun parseBill(textResult: com.google.mlkit.vision.text.Text): List<BillTransactionItem> {
        val items = mutableListOf<BillTransactionItem>()
        val lines = textResult.text.lines().map { it.trim() }.filter { it.length > 2 }
        
        android.util.Log.d("BillParser", "=== PARSE START ===")
        android.util.Log.d("BillParser", "Total lines: ${lines.size}")
        android.util.Log.d("BillParser", "Raw OCR text: ${textResult.text}")
        
        // Track which lines have been processed to avoid duplicates
        val processedLines = mutableSetOf<Int>()
        
        // Primary pass: Process each line - if it ends with a price, treat as multi-column item
        for ((index, line) in lines.withIndex()) {
            val lowerLine = line.lowercase()
            
            // Skip lines with bill metadata keywords
            if (skipKeywords.any { it in lowerLine }) {
                android.util.Log.d("BillParser", "Skipped (keyword): $line")
                continue
            }
            
            // Check if line ends with a price (multi-column format)
            val priceMatch = priceAtEndPattern.find(line)
            if (priceMatch != null) {
                val priceText = priceMatch.groupValues[1].replace(",", "")
                val amount = priceText.toDoubleOrNull()
                
                android.util.Log.d("BillParser", "Line $index: '$line' - Price match: $priceText -> $amount")
                
                if (amount != null && isValidPrice(amount)) {
                    val textBeforePrice = line.substring(0, priceMatch.range.first).trim()
                    android.util.Log.d("BillParser", "  Text before price: '$textBeforePrice'")
                    
                    // If there's meaningful text before the price, it's a multi-column item
                    if (textBeforePrice.isNotEmpty() && !textBeforePrice.matches(Regex("^[\\*\\{\\}\\d]+$"))) {
                        val quantity = extractQuantity(textBeforePrice)
                        val cleanName = cleanItemName(textBeforePrice)
                        android.util.Log.d("BillParser", "  Cleaned name: '$cleanName', Qty: '$quantity', Valid: ${isValidItemName(cleanName)}")
                        
                        if (cleanName.length >= 2 && isValidItemName(cleanName)) {
                            items.add(BillTransactionItem(
                                name = cleanName,
                                amount = amount,
                                quantity = quantity,
                                description = "Bill scan"
                            ))
                            processedLines.add(index)
                            android.util.Log.d("BillParser", "Multi-column at $index: $cleanName = $amount (Qty: $quantity)")
                            continue
                        } else {
                            android.util.Log.d("BillParser", "Rejected invalid item name: '$cleanName'")
                        }
                    } else {
                        android.util.Log.d("BillParser", "  Skipped - no meaningful text before price")
                    }
                } else {
                    android.util.Log.d("BillParser", "  Skipped - invalid price: $amount")
                }
            }
        }
        
        // Secondary pass: Handle single-column format (items and prices on separate lines)
        val itemLines = mutableListOf<Pair<Int, String>>() // (index, text)
        val priceLines = mutableListOf<Pair<Int, Double>>() // (index, price)
        
        for ((index, line) in lines.withIndex()) {
            if (index in processedLines) continue // Skip already processed lines
            
            val lowerLine = line.lowercase()
            
            // Skip lines with bill metadata keywords
            if (skipKeywords.any { it in lowerLine }) {
                continue
            }
            
            // Check if line is a price (only numbers, possibly with currency symbol)
            val priceMatch = pricePattern.find(line)
            if (priceMatch != null) {
                val priceText = priceMatch.groupValues[1].replace(",", "")
                val amount = priceText.toDoubleOrNull()
                
                if (amount != null && isValidPrice(amount)) {
                    // Check if the line ONLY contains the price (no text before it)
                    val textBeforePrice = line.substring(0, priceMatch.range.first).trim()
                    if (textBeforePrice.isEmpty() || textBeforePrice.matches(Regex("^[\\*\\{\\}]+$"))) {
                        priceLines.add(Pair(index, amount))
                        android.util.Log.d("BillParser", "Price line at $index: $amount")
                        continue
                    }
                }
            }
            
            // Otherwise, it's an item line
            if (line.length >= 3 && !line.matches(Regex("^\\d+$"))) {
                itemLines.add(Pair(index, line))
                android.util.Log.d("BillParser", "Item line at $index: $line")
            }
        }
        
        android.util.Log.d("BillParser", "Single-column - Item lines: ${itemLines.size}, Price lines: ${priceLines.size}")
        
        // Sequential one-to-one matching: match items to prices in order
        val usedPriceIndices = mutableSetOf<Int>()
        for ((itemIndex, itemText) in itemLines) {
            // Find the closest unused price line (within 15 lines)
            val closestPrice = priceLines
                .filter { it.first !in usedPriceIndices }
                .minByOrNull { kotlin.math.abs(it.first - itemIndex) }
            
            if (closestPrice != null && kotlin.math.abs(closestPrice.first - itemIndex) <= 15) {
                val quantity = extractQuantity(itemText)
                val cleanName = cleanItemName(itemText)
                android.util.Log.d("BillParser", "Attempting match: '$itemText' -> '$cleanName' with ${closestPrice.second} (distance: ${kotlin.math.abs(closestPrice.first - itemIndex)})")
                if (cleanName.length >= 2 && isValidItemName(cleanName)) {
                    items.add(BillTransactionItem(
                        name = cleanName,
                        amount = closestPrice.second,
                        quantity = quantity,
                        description = "Bill scan"
                    ))
                    usedPriceIndices.add(closestPrice.first)
                    android.util.Log.d("BillParser", "Matched single-column: $cleanName with ${closestPrice.second} (Qty: $quantity)")
                } else {
                    android.util.Log.d("BillParser", "Rejected invalid item name (single-column): '$cleanName'")
                }
            }
        }
        
        android.util.Log.d("BillParser", "Total items: ${items.size}")
        return items
    }

    private fun cleanItemName(name: String): String {
        var cleaned = name
            .replace(pricePattern, "")
            .replace(quantityPattern, "") // Remove quantity patterns
            .replace(Regex("[^a-zA-Z0-9\\s/\\-\\.]", RegexOption.IGNORE_CASE), "") // Allow letters, numbers, spaces, /, -, .
            .replace(Regex("\\s+"), " ")
            .trim()
        
        return if (cleaned.isNotEmpty()) {
            cleaned[0].uppercaseChar() + cleaned.substring(1)
        } else ""
    }

    private fun extractQuantity(name: String): String {
        val match = quantityPattern.find(name)
        return if (match != null) {
            match.groupValues[1]
        } else ""
    }

    private fun isValidPrice(amount: Double): Boolean {
        // Price should be reasonable: between ₹5 and ₹50,000
        return amount in 5.0..50000.0
    }

    private fun isValidItemName(name: String): Boolean {
        val lowerName = name.lowercase()
        
        // Reject if it's too short or just numbers
        if (name.length < 3 || name.matches(Regex("^\\d+$"))) return false
        
        // Reject if it matches item code pattern (SKUs, codes)
        if (itemCodePattern.matches(name)) return false
        
        // Reject if it contains skip keywords
        if (skipKeywords.any { it in lowerName }) return false
        
        // Reject if it's all uppercase (likely a header/slogan) - unless it's very short
        if (name == name.uppercase() && name.length > 8) return false
        
        // Reject if it's a common phrase that's not a product
        val invalidPatterns = listOf(
            Regex("^save\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^thank\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^please\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^visit\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^eco\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^green\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^no\\s+.+", RegexOption.IGNORE_CASE),
            Regex("^tel\\s*", RegexOption.IGNORE_CASE),
            Regex("^www\\.", RegexOption.IGNORE_CASE),
            Regex("^http", RegexOption.IGNORE_CASE),
            Regex("^@", RegexOption.IGNORE_CASE),
            Regex("^[\\d\\s.-]+$"), // Only numbers, spaces, dots, dashes
            Regex("^[A-Z][a-z]+\\s+[A-Z][a-z]+$"), // Likely a person's name (First Last)
            Regex("^[A-Z][a-z]+\\s+[A-Z][a-z]+\\s+[A-Z][a-z]+$"), // Full name
            Regex("^[A-Z][a-z]+\\s+\\d{6}$"), // Name + PIN code
            Regex("^[A-Z][a-z]+\\s+[Rr]d"), // Road
            Regex("^[A-Z][a-z]+\\s+[Ll]ayout"), // Layout
            Regex("^[A-Z][a-z]+\\s+[Aa]rea"), // Area
            Regex("^[A-Z][a-z]+\\s+[Nn]agar"), // Nagar
            Regex("^[A-Z][a-z]+\\s+[Cc]olony"), // Colony
            Regex("^[A-Z][a-z]+\\s+[Ss]treet"), // Street
            Regex("^[A-Z][a-z]+\\s+[Mm]ain"), // Main
            Regex("^[A-Z][a-z]+\\s+[Cc]ross"), // Cross
            Regex("^[A-Z][a-z]+\\s+[Pp]alace"), // Palace (business name)
            Regex("^[A-Z][a-z]+\\s+[Hh]otel"), // Hotel
            Regex("^[A-Z][a-z]+\\s+[Rr]estaurant"), // Restaurant
            Regex("^[A-Z][a-z]+\\s+[Cc]afe"), // Cafe
            Regex("^name\\s*:"), // Name: field
            Regex("^\\w+\\s*,\\s*\\w+.*") // Address format (City, State)
        )
        
        if (invalidPatterns.any { it.matches(name) }) return false
        
        // Reject if it looks like a phone number, email, or URL
        if (name.matches(Regex(".*\\d{10,}.*")) && name.length < 15) return false // Phone number
        if (name.contains("@") && name.contains(".")) return false // Email
        if (name.contains("www.") || name.contains(".com") || name.contains(".in")) return false // URL
        
        // Accept if it has at least one letter (including Unicode letters)
        val hasLetter = name.any { it.isLetter() }
        if (!hasLetter) return false
        
        // Accept if it's a reasonable length (2-50 chars)
        if (name.length > 50) return false
        
        // Accept if it doesn't have too many special characters (be more lenient with Unicode)
        val specialCharCount = name.count { !it.isLetterOrDigit() && !it.isWhitespace() }
        if (specialCharCount > 5) return false
        
        // Food-related validation: item should contain food-related words (soft validation)
        val foodKeywords = listOf(
            "chicken", "mutton", "biryani", "roti", "naan", "rice", "curry",
            "paneer", "dal", "sambar", "rasam", "idli", "dosa", "vada", "uttapam",
            "chilly", "chili", "pepper", "masala", "butter", "ghee", "fish", "prawn",
            "egg", "milk", "cheese", "bread", "bun", "cake", "pastry", "cookie",
            "burger", "pizza", "pasta", "noodle", "soup", "salad", "sandwich",
            "fry", "roast", "grill", "tandoori", "tikka", "kebab",
            "veg", "non-veg", "meal", "thali", "platter", "combo", "set",
            "juice", "shake", "smoothie", "coffee", "tea", "soda", "water",
            "ice", "cream", "chocolate", "sweet", "dessert", "fruit", "vegetable"
        )
        
        val hasFoodKeyword = foodKeywords.any { it in lowerName }
        val words = name.split(Regex("\\s+"))
        
        // Multi-word items: prefer food keywords, but allow if not obviously non-food
        if (words.size > 1) {
            if (!hasFoodKeyword) {
                // Multi-word without food keywords - check if it's clearly not food
                android.util.Log.d("BillParser", "Multi-word without food keyword: $name - allowing but logging")
                // Don't reject, just log - let other validations handle it
            }
        }
        
        // Single-word items: allow if they're not obviously names/addresses
        if (words.size == 1) {
            val word = words[0]
            // Reject if it's a common place/business name
            val placeNames = setOf("palace", "hotel", "restaurant", "cafe", "kitchen", "bar", "lounge", "court", "house")
            if (word.lowercase() in placeNames) return false
            // Reject if it's a person's name (starts with capital, no numbers, reasonable length)
            // But allow if it has food-like characteristics or is reasonably long
            if (word.matches(Regex("^[A-Z][a-z]+$")) && word.length >= 3 && word.length <= 8 && !hasFoodKeyword) {
                // Short capitalized word without food keyword - likely a name
                android.util.Log.d("BillParser", "Rejecting suspicious single word (likely name): $word")
                return false
            }
        }
        
        return true
    }
}

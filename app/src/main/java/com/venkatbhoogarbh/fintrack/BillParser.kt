package com.venkatbhoogarbh.CipherTrack

import com.google.mlkit.vision.text.Text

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
 * BillParser - Advanced spatial-aware parser that handles multi-column OCR results.
 */
class BillParser {

    var detectedBusinessName: String = "Bill Scan"
        private set

    private val pricePattern = Regex("(?:₹|Rs\\.?|INR|€|\\$|EUR)?\\s*([0-9,]+(?:\\.[0-9]{1,2})?)")
    private val headerKeywords = setOf("item", "price", "qty", "quantity", "total", "amount", "rate", "description")
    private val footerKeywords = setOf("total", "sub-total", "subtotal", "payable", "grand", "net", "amount due", "cgst", "sgst", "gst", "tax", "vat")
    private val noiseKeywords = setOf("date", "time", "invoice", "bill", "tel", "phone", "welcome", "pincode", "zip", "address")

    /**
     * Main entry point for ML Kit Text objects. 
     * Groups text by Y-coordinate to reconstruct horizontal lines.
     */
    fun parseSpatialBill(textResult: Text): List<BillTransactionItem> {
        val allLines = mutableListOf<Text.Line>()
        for (block in textResult.textBlocks) {
            allLines.addAll(block.lines)
        }

        if (allLines.isEmpty()) return emptyList()

        // 1. Group lines into "rows" based on their vertical (top) coordinate
        // We use a small threshold (15-20 pixels) to account for slight skews
        val rowThreshold = 20
        val rows = mutableListOf<MutableList<Text.Line>>()
        
        // Sort lines by their top coordinate first
        val sortedLines = allLines.sortedBy { it.boundingBox?.top ?: 0 }

        for (line in sortedLines) {
            val top = line.boundingBox?.top ?: 0
            var addedToRow = false
            
            for (row in rows) {
                val rowTop = row[0].boundingBox?.top ?: 0
                if (kotlin.math.abs(top - rowTop) < rowThreshold) {
                    row.add(line)
                    addedToRow = true
                    break
                }
            }
            
            if (!addedToRow) {
                rows.add(mutableListOf(line))
            }
        }

        // 2. Reconstruct strings for each row by sorting elements horizontally (left to right)
        val reconstructedLines = rows.map { row ->
            row.sortedBy { it.boundingBox?.left ?: 0 }
                .joinToString(" ") { it.text }
        }

        android.util.Log.d("BillParser", "Reconstructed Spatial Lines:\n${reconstructedLines.joinToString("\n")}")

        // 3. Extract business name (usually at the very top)
        extractBusinessName(reconstructedLines)

        // 4. Pass the reconstructed lines to the existing token-based logic
        return parseReconstructedLines(reconstructedLines)
    }

    private fun parseReconstructedLines(lines: List<String>): List<BillTransactionItem> {
        val items = mutableListOf<BillTransactionItem>()
        
        // Use existing block detection on reconstructed lines
        var startIndex = findItemBlockStart(lines)
        var endIndex = findItemBlockEnd(lines, startIndex)
        
        if (endIndex - startIndex < 0) {
            startIndex = 0
            endIndex = lines.size - 1
        }

        for (i in startIndex..endIndex) {
            if (i !in lines.indices) continue
            val line = lines[i]
            val lowerLine = line.lowercase()

            // Filtering
            if (headerKeywords.count { it in lowerLine } >= 2) continue
            if (isNoiseLine(line)) continue
            if (line.matches(Regex("^[\\s\\-_=*\\.+]{3,}$"))) continue

            // Token Analysis
            val tokens = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val priceTokens = tokens.filter { token ->
                token.any { it.isDigit() } && (
                    token.contains(Regex("\\d+[.,]\\d{2}")) || 
                    token.contains(Regex("[₹€$]")) ||
                    token.replace(Regex("[^0-9]"), "").length >= 3
                )
            }

            if (priceTokens.isEmpty()) continue

            // Amount (Last price token)
            val lastPriceToken = priceTokens.last()
            val amountText = lastPriceToken.replace(Regex("[^0-9.]"), "").replace(",", ".")
            val amount = amountText.toDoubleOrNull() ?: continue

            if (amount <= 1.0) continue

            // Quantity (First small integer)
            val qtyToken = tokens.find { token ->
                token != lastPriceToken && 
                token.matches(Regex("^\\d{1,2}$")) && 
                token.toIntOrNull()?.let { it in 1..99 } == true
            } ?: ""

            // Name
            val nameParts = tokens.filter { it != lastPriceToken && it != qtyToken }
            val cleanName = cleanItemName(nameParts.joinToString(" "))

            if (cleanName.length >= 2) {
                items.add(BillTransactionItem(
                    name = cleanName,
                    amount = amount,
                    quantity = qtyToken,
                    description = if (qtyToken.isNotEmpty()) "Quantity: $qtyToken" else "Bill scan"
                ))
            }
        }
        return items
    }

    private fun findItemBlockStart(lines: List<String>): Int {
        for (i in lines.indices) {
            val line = lines[i].lowercase()
            if (line.matches(Regex("^[\\s\\-_=*\\.+]{3,}$"))) return i + 1
            if (headerKeywords.count { it in line } >= 2) return i + 1
        }
        return 0
    }

    private fun findItemBlockEnd(lines: List<String>, start: Int): Int {
        for (i in start until lines.size) {
            val lower = lines[i].lowercase()
            if (footerKeywords.any { it in lower }) return i - 1
            if (lower.contains("total") || lower.contains("payable")) return i - 1
        }
        return lines.size - 1
    }

    private fun isNoiseLine(line: String): Boolean {
        val lower = line.lowercase()
        if (lower.contains("pincode") || lower.contains("date:")) return true
        if (line.matches(Regex("^[0-9\\s+\\-]+$")) && line.length > 5) return true
        return false
    }

    private fun extractBusinessName(lines: List<String>) {
        for (i in 0 until minOf(3, lines.size)) {
            val line = lines[i].trim()
            if (line.length > 3 && !line.contains(Regex("[0-9]")) && 
                !noiseKeywords.any { it in line.lowercase() } &&
                headerKeywords.none { it in line.lowercase() }) {
                detectedBusinessName = line
                return
            }
        }
    }

    private fun cleanItemName(name: String): String {
        val cleaned = name
            .replace(pricePattern, "")
            .replace(Regex("[^a-zA-Z0-9\\s/\\-]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.isNotEmpty()) cleaned[0].uppercaseChar() + cleaned.substring(1) else ""
    }
}

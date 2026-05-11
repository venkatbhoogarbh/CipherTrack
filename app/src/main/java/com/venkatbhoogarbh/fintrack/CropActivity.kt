package com.venkatbhoogarbh.CipherTrack

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream

class CropActivity : AppCompatActivity() {

    private lateinit var imageView: CropImageView
    private lateinit var cropButton: Button
    private lateinit var cancelButton: Button
    private lateinit var infoButton: ImageButton
    private lateinit var buttonContainer: LinearLayout
    private lateinit var loadingProgressBar: ProgressBar
    private lateinit var loadingText: TextView
    private lateinit var selectedBitmap: Bitmap
    private lateinit var currentDate: String

    companion object {
        const val EXTRA_IMAGE_URI = "image_uri"
        const val EXTRA_DATE = "date"
        const val RESULT_CROPPED_IMAGE = "cropped_image"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_crop)
        supportActionBar?.hide()

        currentDate = intent.getStringExtra(EXTRA_DATE) ?: return
        val imageUri = intent.getStringExtra(EXTRA_IMAGE_URI)

        imageView = findViewById(R.id.cropImageView)
        cropButton = findViewById(R.id.cropButton)
        cancelButton = findViewById(R.id.cancelButton)
        infoButton = findViewById(R.id.infoButton)
        buttonContainer = findViewById(R.id.buttonContainer)
        loadingProgressBar = findViewById(R.id.loadingProgressBar)
        loadingText = findViewById(R.id.loadingText)

        // Load the image
        try {
            val inputStream = contentResolver.openInputStream(android.net.Uri.parse(imageUri))
            selectedBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            
            if (selectedBitmap != null) {
                imageView.setImageBitmap(selectedBitmap)
            } else {
                Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show()
                finish()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error loading image", Toast.LENGTH_SHORT).show()
            finish()
        }

        cropButton.setOnClickListener {
            performCrop()
        }

        cancelButton.setOnClickListener {
            finish()
        }

        infoButton.setOnClickListener {
            showInfoDialog()
        }
    }

    private fun showInfoDialog() {
        val message = """
            Few important things:
            1. Focus on the List: Crop only the area showing the items and their prices.
            2. Keep it Level: Ensure the bill is not tilted. If the lines are horizontal, the app can accurately match every item to its correct price.
            3. High Contrast: For best results on low-end devices, avoid shadows and use a dark background behind the bill.
            4. Accuracy Check: We prioritize privacy and speed. Please verify the final amounts before saving them to your encrypted storage.
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Important Information")
            .setMessage(message)
            .setPositiveButton("Got it") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    private fun performCrop() {
        val cropRect = imageView.getCropRectInBitmap()
        if (cropRect == null || cropRect.isEmpty) {
            Toast.makeText(this, "Please select a crop area", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            // Crop the bitmap
            val croppedBitmap = Bitmap.createBitmap(
                selectedBitmap,
                cropRect.left,
                cropRect.top,
                cropRect.width(),
                cropRect.height()
            )

            // Show loading indicator
            loadingProgressBar.visibility = ProgressBar.VISIBLE
            loadingText.visibility = TextView.VISIBLE
            buttonContainer.visibility = Button.GONE

            // Perform OCR on cropped image
            performOCR(croppedBitmap)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Crop failed: ${e.message}", Toast.LENGTH_SHORT).show()
            hideLoading()
        }
    }

    private fun hideLoading() {
        loadingProgressBar.visibility = ProgressBar.GONE
        loadingText.visibility = TextView.GONE
        buttonContainer.visibility = Button.VISIBLE
    }

    private fun performOCR(bitmap: Bitmap) {
        android.util.Log.d("CropActivity", "Starting OCR on ${bitmap.width}x${bitmap.height} bitmap")
        
        // Preprocess image for better OCR
        val processedBitmap = preprocessImage(bitmap)
        
        val image = InputImage.fromBitmap(processedBitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        recognizer.process(image)
            .addOnSuccessListener { result ->
                val ocrText = result.text
                android.util.Log.d("CropActivity", "OCR Text: $ocrText")
                
                if (ocrText.isNotEmpty()) {
                    parseAndSaveTransactions(result)
                } else {
                    hideLoading()
                    Toast.makeText(this, "No text detected", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                hideLoading()
                Toast.makeText(this, "OCR failed: ${e.message}", Toast.LENGTH_SHORT).show()
                e.printStackTrace()
            }
    }

    private fun preprocessImage(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        // Create a new bitmap with ARGB_8888 config
        val processedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(processedBitmap)
        
        // Convert to grayscale
        val paint = android.graphics.Paint()
        val colorMatrix = android.graphics.ColorMatrix()
        colorMatrix.setSaturation(0f)
        paint.setColorFilter(android.graphics.ColorMatrixColorFilter(colorMatrix))
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        // Increase contrast
        val contrastMatrix = android.graphics.ColorMatrix()
        contrastMatrix.set(
            floatArrayOf(
                1.5f, 0f, 0f, 0f, -50f,
                0f, 1.5f, 0f, 0f, -50f,
                0f, 0f, 1.5f, 0f, -50f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        paint.setColorFilter(android.graphics.ColorMatrixColorFilter(contrastMatrix))
        canvas.drawBitmap(processedBitmap, 0f, 0f, paint)
        
        return processedBitmap
    }

    private fun parseAndSaveTransactions(textResult: com.google.mlkit.vision.text.Text) {
        val billParser = BillParser()
        val transactions = billParser.parseSpatialBill(textResult)
        
        android.util.Log.d("CropActivity", "Parsed ${transactions.size} transactions")
        
        if (transactions.isEmpty()) {
            hideLoading()
            Toast.makeText(this, "No transactions found", Toast.LENGTH_SHORT).show()
            return
        }

        val db = AppDatabase.getInstance(this)
        val businessName = billParser.detectedBusinessName

        if (transactions.size == 1) {
            val item = transactions[0]
            val transaction = Transaction(
                date = currentDate,
                title = item.name,
                description = if (item.description.isEmpty()) "Bill scan at $businessName" else item.description,
                amount = item.amount,
                type = "Spent",
                parentId = null
            )
            db.transactionDao().insert(transaction)
        } else {
            val totalAmount = transactions.sumOf { item -> item.amount }
            val parentTransaction = Transaction(
                date = currentDate,
                title = businessName,
                description = "Bill scan - ${transactions.size} items",
                amount = totalAmount,
                type = "Spent",
                parentId = null
            )
            val parentId = db.transactionDao().insert(parentTransaction).toInt()
            
            transactions.forEach { item ->
                val childTransaction = Transaction(
                    date = currentDate,
                    title = item.name,
                    description = item.description,
                    amount = item.amount,
                    type = "Spent",
                    parentId = parentId
                )
                db.transactionDao().insert(childTransaction)
            }
        }

        hideLoading()
        Toast.makeText(this, "Saved ${transactions.size} transactions", Toast.LENGTH_SHORT).show()
        
        // Redirect to DayActivity
        val intent = Intent(this, DayActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        startActivity(intent)
        finish()
    }
}

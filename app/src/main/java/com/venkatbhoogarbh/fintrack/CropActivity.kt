package com.venkatbhoogarbh.CipherTrack

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class CropActivity : AppCompatActivity() {

    private lateinit var imageView: CropImageView
    private lateinit var cropButton: Button
    private lateinit var cancelButton: Button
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

        currentDate = intent.getStringExtra(EXTRA_DATE) ?: return
        val imageUri = intent.getStringExtra(EXTRA_IMAGE_URI)

        imageView = findViewById(R.id.cropImageView)
        cropButton = findViewById(R.id.cropButton)
        cancelButton = findViewById(R.id.cancelButton)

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
    }

    private fun performCrop() {
        val cropRect = imageView.getCropRect()
        if (cropRect == null || cropRect.isEmpty) {
            Toast.makeText(this, "Please select a crop area", Toast.LENGTH_SHORT).show()
            return
        }

        // Crop the bitmap
        val croppedBitmap = Bitmap.createBitmap(
            selectedBitmap,
            cropRect.left,
            cropRect.top,
            cropRect.width(),
            cropRect.height()
        )

        // Return the cropped bitmap to ScanActivity
        val resultIntent = Intent()
        resultIntent.putExtra("cropped_bitmap", croppedBitmap)
        resultIntent.putExtra("date", currentDate)
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}

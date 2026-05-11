package com.venkatbhoogarbh.CipherTrack

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream

class ScanActivity : AppCompatActivity() {

    private lateinit var cameraPreview: TextureView
    private lateinit var backButton: ImageView
    private lateinit var captureButton: FloatingActionButton
    private lateinit var galleryButton: FloatingActionButton
    private lateinit var statusText: TextView
    private lateinit var currentDate: String

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var backgroundHandler: Handler? = null
    private var backgroundThread: HandlerThread? = null
    private var isScanning = false
    private lateinit var galleryPickerLauncher: ActivityResultLauncher<Intent>
    private lateinit var cropActivityLauncher: ActivityResultLauncher<Intent>

    companion object {
        private const val CAMERA_PERMISSION_CODE = 2
        private const val STORAGE_PERMISSION_CODE = 3
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_scan)
        supportActionBar?.hide()

        currentDate = intent.getStringExtra("date") ?: return

        cameraPreview = findViewById(R.id.cameraPreview)
        backButton = findViewById(R.id.backButton)
        captureButton = findViewById(R.id.captureButton)
        galleryButton = findViewById(R.id.galleryButton)
        statusText = findViewById(R.id.statusText)

        backButton.setOnClickListener {
            finish()
        }

        captureButton.setOnClickListener {
            captureAndScan()
        }

        galleryButton.setOnClickListener {
            openGallery()
        }

        // Launcher for CropActivity
        cropActivityLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK && result.data != null) {
                val croppedUriString = result.data?.getStringExtra("cropped_uri")
                if (croppedUriString != null) {
                    try {
                        val inputStream = contentResolver.openInputStream(Uri.parse(croppedUriString))
                        val croppedBitmap = BitmapFactory.decodeStream(inputStream)
                        inputStream?.close()
                        if (croppedBitmap != null) {
                            performOCR(croppedBitmap)
                        } else {
                            Toast.makeText(this, "Failed to decode cropped image", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(this, "Error loading cropped image", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            isScanning = false
        }

        // Initialize gallery picker launcher
        galleryPickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK && result.data != null) {
                val imageUri = result.data?.data
                if (imageUri != null) {
                    // Launch CropActivity instead of direct OCR
                    val cropIntent = Intent(this, CropActivity::class.java)
                    cropIntent.putExtra(CropActivity.EXTRA_IMAGE_URI, imageUri.toString())
                    cropIntent.putExtra(CropActivity.EXTRA_DATE, currentDate)
                    cropActivityLauncher.launch(cropIntent)
                }
            }
        }

        cameraPreview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                openCamera()
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                closeCamera()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
        }

        checkCameraPermission()
    }

    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_CODE)
        } else {
            startBackgroundThread()
        }
    }

    private fun openGallery() {
        // On Android 13+ (API 33+), use photo picker which doesn't require storage permission
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            try {
                val intent = Intent(android.provider.MediaStore.ACTION_PICK_IMAGES)
                galleryPickerLauncher.launch(intent)
            } catch (e: Exception) {
                // Fallback to traditional gallery if photo picker not available
                openTraditionalGallery()
            }
        } else {
            // On older versions, check storage permission
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), STORAGE_PERMISSION_CODE)
            } else {
                openTraditionalGallery()
            }
        }
    }

    private fun openTraditionalGallery() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT)
            intent.type = "image/*"
            intent.addCategory(Intent.CATEGORY_OPENABLE)
            
            // Verify the intent can be resolved
            if (intent.resolveActivity(packageManager) != null) {
                galleryPickerLauncher.launch(intent)
            } else {
                Toast.makeText(this, "No gallery app found", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error opening gallery: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startBackgroundThread()
            } else {
                Toast.makeText(this, "Camera permission denied", Toast.LENGTH_SHORT).show()
                statusText.text = "Permission denied. Please grant camera permission to scan bills."
            }
        } else if (requestCode == STORAGE_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openGallery()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            val croppedBitmap = data.getParcelableExtra<Bitmap>("cropped_bitmap")
            if (croppedBitmap != null) {
                performOCR(croppedBitmap)
            } else {
                Toast.makeText(this, "Failed to get cropped image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startBackgroundThread() {
        backgroundThread = HandlerThread("CameraBackground").also { it.start() }
        backgroundHandler = Handler(backgroundThread?.looper!!)
    }

    private fun openCamera() {
        val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            val cameraId = cameraManager.cameraIdList[0]
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        createCameraPreview()
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        cameraDevice = null
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        cameraDevice = null
                        Toast.makeText(this@ScanActivity, "Camera error", Toast.LENGTH_SHORT).show()
                    }
                }, backgroundHandler)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createCameraPreview() {
        try {
            val texture = cameraPreview.surfaceTexture
            val surface = Surface(texture)
            val captureRequest = cameraDevice?.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            captureRequest?.addTarget(surface)

            cameraDevice?.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    try {
                        captureRequest?.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                        captureSession?.setRepeatingRequest(captureRequest?.build()!!, null, backgroundHandler)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    Toast.makeText(this@ScanActivity, "Camera configuration failed", Toast.LENGTH_SHORT).show()
                }
            }, backgroundHandler)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun captureAndScan() {
        if (isScanning) return
        isScanning = true

        try {
            val fullBitmap = cameraPreview.getBitmap()
            if (fullBitmap != null) {
                // Crop to scanning region (center 280x380 area)
                val croppedBitmap = cropToScanningRegion(fullBitmap)
                performOCR(croppedBitmap)
            } else {
                isScanning = false
                Toast.makeText(this, "Failed to capture image", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            isScanning = false
            e.printStackTrace()
            Toast.makeText(this, "Error capturing image", Toast.LENGTH_SHORT).show()
        }
    }

    private fun cropToScanningRegion(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        // Calculate crop region (center area)
        // The overlay is 280x380 dp, convert to pixels
        val density = resources.displayMetrics.density
        val cropWidth = (280 * density).toInt()
        val cropHeight = (380 * density).toInt()
        
        val left = (width - cropWidth) / 2
        val top = (height - cropHeight) / 2
        
        // Ensure crop region is within bitmap bounds
        val safeLeft = left.coerceAtLeast(0)
        val safeTop = top.coerceAtLeast(0)
        val safeWidth = cropWidth.coerceAtMost(width - safeLeft)
        val safeHeight = cropHeight.coerceAtMost(height - safeTop)
        
        return Bitmap.createBitmap(bitmap, safeLeft, safeTop, safeWidth, safeHeight)
    }

    private fun performOCR(bitmap: Bitmap) {
        statusText.text = "Scanning bill..."
        
        // Log bitmap info
        android.util.Log.d("ScanActivity", "Bitmap for OCR: ${bitmap.width}x${bitmap.height}, config: ${bitmap.config}")
        
        // Preprocess image for better OCR
        val processedBitmap = preprocessImage(bitmap)
        
        val image = InputImage.fromBitmap(processedBitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        recognizer.process(image)
            .addOnSuccessListener { result ->
                val ocrText = result.text
                android.util.Log.d("ScanActivity", "OCR RAW RESULT:\n$ocrText")
                
                if (ocrText.isNotEmpty()) {
                    parseAndSaveTransactions(result)
                } else {
                    isScanning = false
                    statusText.text = "No text detected. Try again."
                    Toast.makeText(this, "No text detected", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                isScanning = false
                statusText.text = "Scanning failed. Try again."
                Toast.makeText(this, "OCR failed: ${e.message}", Toast.LENGTH_SHORT).show()
                e.printStackTrace()
            }
    }

    private fun parseAndSaveTransactions(textResult: com.google.mlkit.vision.text.Text) {
        val billParser = BillParser()
        // Pass the entire ML Kit result object to the parser for spatial analysis
        val transactions = billParser.parseSpatialBill(textResult)
        
        android.util.Log.d("ScanActivity", "Parsed ${transactions.size} transactions")
        transactions.forEach {
            android.util.Log.d("ScanActivity", "Item: ${it.name}, Amount: ${it.amount}")
        }

        if (transactions.isEmpty()) {
            isScanning = false
            statusText.text = "No transactions found. Try again."
            Toast.makeText(this, "No transactions found", Toast.LENGTH_SHORT).show()
            return
        }

        val db = AppDatabase.getInstance(this)
        val businessName = billParser.detectedBusinessName
        var savedCount = 0

        if (transactions.size == 1) {
            // Single item: No nesting
            val item = transactions[0]
            val transaction = Transaction(
                date = currentDate,
                title = item.name,
                description = item.description.ifEmpty { "Bill scan at $businessName" },
                amount = item.amount,
                type = "Spent",
                parentId = null
            )
            db.transactionDao().insert(transaction)
            savedCount = 1
        } else {
            // Multiple items: Nest under business name
            val totalAmount = transactions.sumOf { it.amount }
            val parentTransaction = Transaction(
                date = currentDate,
                title = businessName,
                description = "Bill scan - ${transactions.size} items",
                amount = totalAmount,
                type = "Spent",
                parentId = null
            )
            val parentId = db.transactionDao().insert(parentTransaction).toInt()

            for (item in transactions) {
                val transaction = Transaction(
                    date = currentDate,
                    title = item.name,
                    description = item.description.ifEmpty { "Bill scan" },
                    amount = item.amount,
                    type = "Spent",
                    parentId = parentId
                )
                db.transactionDao().insert(transaction)
                savedCount++
            }
        }

        isScanning = false
        statusText.text = "Scanned $savedCount items"
        Toast.makeText(this, "Saved $savedCount items from $businessName", Toast.LENGTH_SHORT).show()

        // Return to DayActivity after a short delay
        Handler().postDelayed({
            finish()
        }, 1500)
    }

    private fun preprocessImage(bitmap: Bitmap): Bitmap {
        // Convert to grayscale for better text recognition
        val grayBitmap = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.RGB_565)
        val canvas = android.graphics.Canvas(grayBitmap)
        val paint = android.graphics.Paint()
        val colorMatrix = android.graphics.ColorMatrix()
        colorMatrix.setSaturation(0f) // Remove color
        val filter = android.graphics.ColorMatrixColorFilter(colorMatrix)
        paint.colorFilter = filter
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        
        // Increase contrast
        val contrastBitmap = increaseContrast(grayBitmap)
        
        return contrastBitmap
    }

    private fun increaseContrast(bitmap: Bitmap): Bitmap {
        val contrast = 2.0f // Contrast factor
        val width = bitmap.width
        val height = bitmap.height
        
        val result = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(width * height)
        result.getPixels(pixels, 0, width, 0, 0, width, height)
        
        for (i in pixels.indices) {
            val color = pixels[i]
            val gray = (color shr 16 and 0xFF) // Red channel (grayscale)
            val newGray = ((gray - 128) * contrast + 128).toInt().coerceIn(0, 255)
            pixels[i] = (newGray shl 16) or (newGray shl 8) or newGray or 0xFF000000.toInt()
        }
        
        result.setPixels(pixels, 0, width, 0, 0, width, height)
        return result
    }

    private fun closeCamera() {
        captureSession?.close()
        captureSession = null
        cameraDevice?.close()
        cameraDevice = null
    }

    override fun onDestroy() {
        super.onDestroy()
        closeCamera()
        backgroundThread?.quitSafely()
        backgroundThread = null
        backgroundHandler = null
    }
}

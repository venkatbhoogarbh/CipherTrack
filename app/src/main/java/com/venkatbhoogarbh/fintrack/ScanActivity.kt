package com.venkatbhoogarbh.CipherTrack

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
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

        // Initialize gallery picker launcher
        galleryPickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK && result.data != null) {
                val imageUri = result.data?.data
                if (imageUri != null) {
                    try {
                        val inputStream = contentResolver.openInputStream(imageUri)
                        val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                        inputStream?.close()
                        if (bitmap != null) {
                            performOCR(bitmap)
                        } else {
                            Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(this, "Error loading image", Toast.LENGTH_SHORT).show()
                    }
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
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), STORAGE_PERMISSION_CODE)
        } else {
            val intent = Intent(Intent.ACTION_PICK)
            intent.type = "image/*"
            galleryPickerLauncher.launch(intent)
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
            val bitmap = cameraPreview.getBitmap()
            if (bitmap != null) {
                performOCR(bitmap)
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

    private fun performOCR(bitmap: Bitmap) {
        statusText.text = "Scanning bill..."
        
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        recognizer.process(image)
            .addOnSuccessListener { result ->
                val ocrText = result.text
                if (ocrText.isNotEmpty()) {
                    parseAndSaveTransactions(ocrText)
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

    private fun parseAndSaveTransactions(ocrText: String) {
        val billParser = BillParser()
        val transactions = billParser.parseBill(ocrText)

        if (transactions.isEmpty()) {
            isScanning = false
            statusText.text = "No transactions found. Try again."
            Toast.makeText(this, "No transactions found", Toast.LENGTH_SHORT).show()
            return
        }

        // Save transactions to database
        val db = AppDatabase.getInstance(this)
        var savedCount = 0

        for (item in transactions) {
            val transaction = Transaction(
                date = currentDate,
                title = item.name,
                description = "Bill scan",
                amount = item.amount,
                type = "Spent" // Default to expense for bill items
            )
            db.transactionDao().insert(transaction)
            savedCount++
        }

        isScanning = false
        statusText.text = "Scanned $savedCount transactions"
        Toast.makeText(this, "Saved $savedCount transactions", Toast.LENGTH_SHORT).show()

        // Return to DayActivity after a short delay
        Handler().postDelayed({
            finish()
        }, 1500)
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

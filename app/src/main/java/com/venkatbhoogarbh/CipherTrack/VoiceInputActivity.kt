package com.venkatbhoogarbh.CipherTrack

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.text.SimpleDateFormat
import java.util.*

class VoiceInputActivity : AppCompatActivity() {

    private lateinit var speechRecognizer: SpeechRecognizer
    private lateinit var micButton: FloatingActionButton
    private lateinit var statusText: TextView
    private lateinit var transcribedText: TextView
    private lateinit var backButton: ImageView
    private lateinit var previewContainer: View
    
    private var isListening = false
    private var currentDate: String = ""
    private val speechParser = SpeechParser()
    private var recognizedText = ""
    private var pauseTimer: android.os.Handler? = null
    private val PAUSE_DURATION = 3000L // 3 seconds

    companion object {
        private const val RECORD_AUDIO_PERMISSION_CODE = 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice_input)

        setupWindowInsets()

        currentDate = intent.getStringExtra("date") ?: getCurrentDate()

        micButton = findViewById(R.id.micButton)
        statusText = findViewById(R.id.statusText)
        transcribedText = findViewById(R.id.transcribedText)
        backButton = findViewById(R.id.backButton)
        previewContainer = findViewById(R.id.previewContainer)

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        micButton.setOnClickListener {
            toggleListening()
        }

        backButton.setOnClickListener {
            finish()
        }
    }

    private fun toggleListening() {
        if (isListening) {
            stopListening()
        } else {
            checkAndRequestPermission()
        }
    }

    private fun checkAndRequestPermission() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) 
            == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.RECORD_AUDIO),
                RECORD_AUDIO_PERMISSION_CODE
            )
        }
    }

    private fun startListening() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ENGLISH)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                statusText.text = "Listening..."
                isListening = true
                micButton.setImageResource(android.R.drawable.ic_media_pause)
                cancelPauseTimer()
            }

            override fun onBeginningOfSpeech() {
                statusText.text = "Speaking..."
                cancelPauseTimer()
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Sound detected, reset pause timer
                if (rmsdB > 0) {
                    resetPauseTimer()
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                statusText.text = "Processing..."
                // Start pause timer when speech ends
                startPauseTimer()
            }

            override fun onError(error: Int) {
                cancelPauseTimer()
                val errorMessage = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio error"
                    SpeechRecognizer.ERROR_CLIENT -> "Client error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
                    SpeechRecognizer.ERROR_NETWORK -> "Network error"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No match found"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy"
                    SpeechRecognizer.ERROR_SERVER -> "Server error"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout"
                    else -> "Unknown error"
                }
                statusText.text = "Error: $errorMessage"
                isListening = false
                micButton.setImageResource(android.R.drawable.ic_btn_speak_now)
            }

            override fun onResults(results: Bundle?) {
                cancelPauseTimer()
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    recognizedText = matches[0]
                    
                    // Check for non-English characters
                    if (containsNonEnglishCharacters(recognizedText)) {
                        statusText.text = "Error: Non-English language detected. Please speak in English."
                        isListening = false
                        micButton.setImageResource(android.R.drawable.ic_btn_speak_now)
                        return
                    }
                    
                    transcribedText.text = recognizedText
                    processAndSaveTransactions()
                }
                isListening = false
                micButton.setImageResource(android.R.drawable.ic_btn_speak_now)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val partialText = matches[0]
                    transcribedText.text = partialText
                    recognizedText = partialText
                    resetPauseTimer()
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer.startListening(intent)
    }

    private fun startPauseTimer() {
        cancelPauseTimer()
        pauseTimer = android.os.Handler(android.os.Looper.getMainLooper())
        pauseTimer?.postDelayed({
            if (isListening) {
                stopListening()
                if (recognizedText.isNotBlank()) {
                    processAndSaveTransactions()
                }
            }
        }, PAUSE_DURATION)
    }

    private fun resetPauseTimer() {
        if (isListening) {
            startPauseTimer()
        }
    }

    private fun cancelPauseTimer() {
        pauseTimer?.removeCallbacksAndMessages(null)
        pauseTimer = null
    }

    private fun stopListening() {
        cancelPauseTimer()
        speechRecognizer.stopListening()
        isListening = false
        micButton.setImageResource(android.R.drawable.ic_btn_speak_now)
        statusText.text = "Stopped"
    }

    private fun processAndSaveTransactions() {
        if (recognizedText.isBlank()) {
            Toast.makeText(this, "No speech detected", Toast.LENGTH_SHORT).show()
            return
        }

        val groups = speechParser.parseInput(recognizedText)
        
        if (groups.isEmpty()) {
            Toast.makeText(this, "No transactions recognized", Toast.LENGTH_SHORT).show()
            return
        }

        val db = AppDatabase.getInstance(this)
        val allCategories = db.categoryDao().getAllOnce()
        
        // Find "Others" category IDs for both types
        val defaultIncomeCategoryId = allCategories.find { it.name.equals("Others", ignoreCase = true) && it.type == CategoryType.INCOME }?.id
        val defaultExpenseCategoryId = allCategories.find { it.name.equals("Others", ignoreCase = true) && it.type == CategoryType.EXPENSE }?.id

        var savedCount = 0

        for (group in groups) {
            if (group.isParentChild) {
                // 1. Create the Parent Transaction
                val firstItem = group.items.first()
                val parentType = firstItem.type
                val parentCatId = if (parentType == "Earn") defaultIncomeCategoryId else defaultExpenseCategoryId
                
                val parentTransaction = Transaction(
                    date = currentDate,
                    title = group.parentTitle ?: "Group",
                    description = "Voice parent transaction",
                    amount = group.items.sumOf { it.amount },
                    type = parentType,
                    categoryId = parentCatId
                )
                
                val parentId = db.transactionDao().insert(parentTransaction).toInt()
                savedCount++

                // 2. Create and link all Child Transactions
                for (item in group.items) {
                    val childCatId = if (item.type == "Earn") defaultIncomeCategoryId else defaultExpenseCategoryId
                    val childTransaction = Transaction(
                        date = currentDate,
                        title = item.name,
                        description = "Voice child item",
                        amount = item.amount,
                        type = item.type,
                        categoryId = childCatId,
                        parentId = parentId // Link to parent
                    )
                    db.transactionDao().insert(childTransaction)
                    savedCount++
                }
            } else {
                // Normal sequential transaction
                val item = group.items.first()
                val catId = if (item.type == "Earn") defaultIncomeCategoryId else defaultExpenseCategoryId

                val transaction = Transaction(
                    date = currentDate,
                    title = item.name,
                    description = "Voice input",
                    amount = item.amount,
                    type = item.type,
                    categoryId = catId
                )
                db.transactionDao().insert(transaction)
                savedCount++
            }
        }

        Toast.makeText(this, "Saved $savedCount transactions", Toast.LENGTH_SHORT).show()
        
        // Return to DayActivity
        val resultIntent = Intent()
        resultIntent.putExtra("transactionsAdded", savedCount)
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    private fun getCurrentDate(): String {
        val format = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
        return format.format(Date())
    }

    private fun containsNonEnglishCharacters(text: String): Boolean {
        // Check if text contains non-ASCII characters (which might indicate non-English)
        return text.any { it.code > 127 }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == RECORD_AUDIO_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening()
            } else {
                Toast.makeText(this, "Microphone permission denied", Toast.LENGTH_SHORT).show()
                statusText.text = "Permission denied. Please grant microphone permission to use voice input."
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelPauseTimer()
        speechRecognizer.destroy()
    }

    private fun setupWindowInsets() {
        val root = findViewById<View>(R.id.voiceInputRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = systemBars.top, bottom = systemBars.bottom)
            insets
        }
    }
}

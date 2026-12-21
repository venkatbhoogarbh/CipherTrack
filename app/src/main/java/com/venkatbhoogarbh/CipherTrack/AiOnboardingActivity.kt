package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import okhttp3.*
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class AiOnboardingActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private val PREF_NAME = "CipherTrackAI"
    private val KEY_ENGINE = "engine_choice"
    
    // Engine Constants
    private val ENGINE_NONE = "NONE"
    private val ENGINE_STANDARD = "STANDARD"
    private val ENGINE_AI = "AI"

    private val MODEL_URL = "https://huggingface.co/venk1966/gemma3-1b-finance/resolve/main/gemma3-1B-it-int4.task?download=true" // Placeholder
    private val MODEL_FILENAME = "gemma_3_1b.bin"

    // UI Components
    private lateinit var selectionPanel: LinearLayout
    private lateinit var activeChatPanel: LinearLayout
    private lateinit var downloadGroup: LinearLayout
    private lateinit var downloadProgressBar: ProgressBar
    private lateinit var tvDownloadStatus: TextView
    private lateinit var tvEngineStatus: TextView
    private lateinit var btnSwapEngine: ImageButton
    private lateinit var btnSelectStandard: Button
    private lateinit var btnSelectAdvanced: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_onboarding)

        prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        initUi()

        val savedEngine = prefs.getString(KEY_ENGINE, ENGINE_NONE) ?: ENGINE_NONE
        
        if (savedEngine == ENGINE_NONE) {
            showSelectionScreen()
        } else {
            // Check if AI was selected but file is missing
            if (savedEngine == ENGINE_AI && !isModelDownloaded()) {
                showSelectionScreen()
                startAiDownloadFlow()
            } else {
                showActiveChat(savedEngine)
            }
        }
    }

    private fun initUi() {
        selectionPanel = findViewById(R.id.selectionPanel)
        activeChatPanel = findViewById(R.id.activeChatPanel)
        downloadGroup = findViewById(R.id.downloadGroup)
        downloadProgressBar = findViewById(R.id.downloadProgressBar)
        tvDownloadStatus = findViewById(R.id.tvDownloadStatus)
        tvEngineStatus = findViewById(R.id.tvEngineStatus)
        btnSwapEngine = findViewById(R.id.btnSwapEngine)
        btnSelectStandard = findViewById(R.id.btnSelectStandard)
        btnSelectAdvanced = findViewById(R.id.btnSelectAdvanced)

        btnSelectStandard.setOnClickListener {
            saveEngineChoice(ENGINE_STANDARD)
            showActiveChat(ENGINE_STANDARD)
        }

        btnSelectAdvanced.setOnClickListener {
            startAiDownloadFlow()
        }

        btnSwapEngine.setOnClickListener {
            toggleEngine()
        }

        // Rule: SDK < 35 (Android 15) -> Disable Advanced AI
        if (Build.VERSION.SDK_INT < 35) {
            btnSelectAdvanced.isEnabled = false
            btnSelectAdvanced.alpha = 0.5f
            btnSelectAdvanced.text = "Advanced AI (Requires Android 15+)"
        }
    }

    private fun showSelectionScreen() {
        selectionPanel.visibility = View.VISIBLE
        activeChatPanel.visibility = View.GONE
        btnSwapEngine.visibility = View.GONE
        downloadGroup.visibility = View.GONE
    }

    private fun showActiveChat(engine: String) {
        selectionPanel.visibility = View.GONE
        activeChatPanel.visibility = View.VISIBLE
        btnSwapEngine.visibility = View.VISIBLE
        
        if (engine == ENGINE_AI) {
            tvEngineStatus.text = "Local Gemma 3 AI Engine Enabled"
            tvEngineStatus.setTextColor(getColor(android.R.color.holo_blue_dark))
        } else {
            tvEngineStatus.text = "Standard Kotlin Parser Active"
            tvEngineStatus.setTextColor(getColor(android.R.color.darker_gray))
        }
    }

    private fun startAiDownloadFlow() {
        // UI Updates
        btnSelectStandard.visibility = View.GONE
        btnSelectAdvanced.visibility = View.GONE
        downloadGroup.visibility = View.VISIBLE
        
        downloadModel()
    }

    private fun downloadModel() {
        val client = OkHttpClient()
        val request = Request.Builder().url(MODEL_URL).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@AiOnboardingActivity, "Download Failed: ${e.message}", Toast.LENGTH_LONG).show()
                    showSelectionScreen()
                    btnSelectStandard.visibility = View.VISIBLE
                    btnSelectAdvanced.visibility = View.VISIBLE
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (!response.isSuccessful) {
                    runOnUiThread { Toast.makeText(this@AiOnboardingActivity, "Server Error", Toast.LENGTH_SHORT).show() }
                    return
                }

                val body = response.body ?: return
                val totalBytes = body.contentLength()
                val file = File(getExternalFilesDir(null), MODEL_FILENAME)

                try {
                    val inputStream = body.byteStream()
                    val outputStream = FileOutputStream(file)
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    var totalRead: Long = 0

                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        outputStream.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                        
                        val progress = ((totalRead * 100) / totalBytes).toInt()
                        runOnUiThread {
                            downloadProgressBar.progress = progress
                            tvDownloadStatus.text = "Downloading AI Core: $progress%"
                        }
                    }

                    outputStream.flush()
                    outputStream.close()
                    inputStream.close()

                    runOnUiThread {
                        saveEngineChoice(ENGINE_AI)
                        showActiveChat(ENGINE_AI)
                    }

                } catch (e: Exception) {
                    runOnUiThread { Toast.makeText(this@AiOnboardingActivity, "Storage Error", Toast.LENGTH_SHORT).show() }
                }
            }
        })
    }

    private fun toggleEngine() {
        val current = prefs.getString(KEY_ENGINE, ENGINE_STANDARD)
        if (current == ENGINE_STANDARD) {
            // Attempt to switch to AI
            if (Build.VERSION.SDK_INT < 35) {
                Toast.makeText(this, "AI requires Android 15+", Toast.LENGTH_SHORT).show()
                return
            }

            if (isModelDownloaded()) {
                saveEngineChoice(ENGINE_AI)
                showActiveChat(ENGINE_AI)
            } else {
                showSelectionScreen()
                startAiDownloadFlow()
            }
        } else {
            // Switch to Standard
            saveEngineChoice(ENGINE_STANDARD)
            showActiveChat(ENGINE_STANDARD)
        }
    }

    private fun saveEngineChoice(engine: String) {
        prefs.edit().putString(KEY_ENGINE, engine).apply()
    }

    private fun isModelDownloaded(): Boolean {
        val file = File(getExternalFilesDir(null), MODEL_FILENAME)
        return file.exists() && file.length() > 100 * 1024 * 1024 // Basic check > 100MB
    }
}

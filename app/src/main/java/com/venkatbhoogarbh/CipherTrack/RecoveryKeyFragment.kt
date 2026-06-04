package com.venkatbhoogarbh.CipherTrack

import android.content.ContentValues
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import java.security.SecureRandom
import java.util.Date

class RecoveryKeyFragment : Fragment() {

    private lateinit var rawKey: String
    private lateinit var hyphenatedKey: String
    private lateinit var positions: List<Int>
    private var isDownloaded = false

    private lateinit var tvRecoveryKey: TextView
    private lateinit var tvInstruction: TextView
    private lateinit var etChar1: EditText
    private lateinit var etChar2: EditText
    private lateinit var etChar3: EditText
    private lateinit var btnDownload: Button
    private lateinit var btnFinish: Button

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_recovery_key, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvRecoveryKey = view.findViewById(R.id.tvRecoveryKey)
        tvInstruction = view.findViewById(R.id.tvInstruction)
        etChar1 = view.findViewById(R.id.etChar1)
        etChar2 = view.findViewById(R.id.etChar2)
        etChar3 = view.findViewById(R.id.etChar3)
        btnDownload = view.findViewById(R.id.btnDownload)
        btnFinish = view.findViewById(R.id.btnFinish)

        generateKey()
        setupListeners()
    }

    private fun generateKey() {
        val chars = ('0'..'9') + ('A'..'Z')
        val secureRandom = SecureRandom()
        rawKey = (1..40).map { chars[secureRandom.nextInt(chars.size)] }.joinToString("")
        
        // Format: XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXXX-XXXXX (8 blocks of 5)
        hyphenatedKey = rawKey.chunked(5).joinToString("-")
        
        // Pick 3 random distinct 1-based positions
        positions = (1..40).shuffled(secureRandom).take(3).sorted()

        tvRecoveryKey.text = hyphenatedKey
        tvInstruction.text = "Enter characters at positions: ${positions.joinToString(", ")}"
    }

    private fun setupListeners() {
        btnDownload.setOnClickListener {
            saveKeyToFile()
            isDownloaded = true
            validate()
        }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { validate() }
            override fun afterTextChanged(s: Editable?) {}
        }

        etChar1.addTextChangedListener(watcher)
        etChar2.addTextChangedListener(watcher)
        etChar3.addTextChangedListener(watcher)

        btnFinish.setOnClickListener {
            SecureStorage.saveRecoveryKey(rawKey)
            Toast.makeText(requireContext(), "Setup Successful!", Toast.LENGTH_SHORT).show()
            // Navigate to MainActivity
            val intent = android.content.Intent(requireContext(), MainActivity::class.java)
            intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
        }
    }

    private fun validate() {
        val c1 = etChar1.text.toString().uppercase()
        val c2 = etChar2.text.toString().uppercase()
        val c3 = etChar3.text.toString().uppercase()

        val v1 = if (c1.isNotEmpty()) c1 == rawKey[positions[0] - 1].toString() else false
        val v2 = if (c2.isNotEmpty()) c2 == rawKey[positions[1] - 1].toString() else false
        val v3 = if (c3.isNotEmpty()) c3 == rawKey[positions[2] - 1].toString() else false

        btnFinish.isEnabled = isDownloaded && v1 && v2 && v3
    }

    private fun saveKeyToFile() {
        val fileName = "ciphertrack_backup_key.txt"
        val content = "CipherTrack Recovery Key\n\nGenerated on: ${Date()}\nKey: $hyphenatedKey\n\nKeep this file safe!"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = requireContext().contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            uri?.let {
                resolver.openOutputStream(it)?.use { outputStream ->
                    outputStream.write(content.toByteArray())
                }
                Toast.makeText(requireContext(), "Key saved to Downloads", Toast.LENGTH_SHORT).show()
            }
        } else {
            try {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) downloadsDir.mkdirs()
                val file = java.io.File(downloadsDir, fileName)
                file.writeText(content)
                Toast.makeText(requireContext(), "Key saved to Downloads folder", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Failed to save key: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

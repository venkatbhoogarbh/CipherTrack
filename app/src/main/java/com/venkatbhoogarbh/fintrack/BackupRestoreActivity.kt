package com.venkatbhoogarbh.CipherTrack

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.util.Log
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

fun Int.dpToPx(): Int {
    return (this * android.content.res.Resources.getSystem().displayMetrics.density).toInt()
}

class BackupRestoreActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase

    /**
     * Validates if a string is properly formatted Base64
     */
    private fun isValidBase64(str: String): Boolean {
        return try {
            android.util.Base64.decode(str, android.util.Base64.NO_WRAP)
            true
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_backup_restore)

        db = AppDatabase.getInstance(this)

        findViewById<Button>(R.id.btnBackup).setOnClickListener {
            backupData()
        }

        findViewById<Button>(R.id.btnRestore).setOnClickListener {
            pickFile.launch("*/*")
        }
    }

    private fun backupData() {
        // Show password dialog
        val passwordInput = EditText(this)
        passwordInput.hint = "Type password"
        passwordInput.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        passwordInput.layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        )
        passwordInput.setPadding(16.dpToPx(), 8.dpToPx(), 16.dpToPx(), 8.dpToPx())

        val dialog = AlertDialog.Builder(this)
            .setTitle("Encrypt your Backup")
            .setMessage("⚠\uFE0FWarning: Secure your backup with a strong password (8+ characters, including symbols and numbers). For your privacy, there is no way to recover your data if the password is forgotten.")
            .setView(passwordInput)
            .setPositiveButton("Encrypt") { dialog, _ ->
                val password = passwordInput.text.toString()
                if (password.isEmpty()) {
                    Toast.makeText(this, "Password cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                try {
                    val transactions = db.transactionDao().getAll()
                    val json = Gson().toJson(transactions)

                    // Encrypt the JSON data
                    val encryptedData = EncryptionUtil.encrypt(json, password)

                    val fileName = "CipherTrack_Backup_${System.currentTimeMillis()}.enc"
                    val contentValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }

                    val uri = contentResolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
                    uri?.let {
                        contentResolver.openOutputStream(it)?.use { stream ->
                            val dataBytes = encryptedData.toByteArray(Charsets.UTF_8)
                            stream.write(dataBytes)
                            stream.flush()
                            Log.d("BackupRestore", "Backup written successfully: ${dataBytes.size} bytes")
                        }
                        Toast.makeText(this, "Encrypted backup saved to Downloads!", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Encryption failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setBackgroundColor(android.graphics.Color.WHITE)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(android.graphics.Color.parseColor("#212121"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setBackgroundColor(android.graphics.Color.WHITE)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(android.graphics.Color.parseColor("#212121"))

            // Position buttons on either side
            val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)

            positiveButton?.layoutParams = (positiveButton?.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                weight = 1f
                marginStart = 24.dpToPx()
            }

            negativeButton?.layoutParams = (negativeButton?.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                weight = 1f
                marginEnd = 24.dpToPx()
            }
        }

        dialog.show()
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { restoreData(it) }
    }

    private fun restoreData(uri: Uri) {
        // Show password dialog for decryption
        val passwordInput = EditText(this)
        passwordInput.hint = "Type password"
        passwordInput.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        passwordInput.layoutParams = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        )
        passwordInput.setPadding(16.dpToPx(), 8.dpToPx(), 16.dpToPx(), 8.dpToPx())

        val dialog = AlertDialog.Builder(this)
            .setTitle("Decrypt and Restore Backup?")
            .setMessage("This will overwrite all existing data. Continue?")
            .setView(passwordInput)
            .setPositiveButton("Yes") { dialog, _ ->
                val password = passwordInput.text.toString()
                if (password.isEmpty()) {
                    Toast.makeText(this, "Password cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                try {
                    // Read the encrypted data from file
                    val encryptedData = contentResolver.openInputStream(uri)?.use { inputStream ->
                        val bytes = inputStream.readBytes()
                        String(bytes, Charsets.UTF_8).trim()
                    }

                    if (encryptedData == null) {
                        Toast.makeText(this, "Failed to read file", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    // Validate Base64 format before attempting decryption
                    if (!isValidBase64(encryptedData)) {
                        Toast.makeText(this, "Invalid backup file format", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    try {
                        // Decrypt the data
                        val json = EncryptionUtil.decrypt(encryptedData, password)

                        val type = object : TypeToken<List<Transaction>>() {}.type
                        val transactions: List<Transaction> = Gson().fromJson(json, type)

                        db.transactionDao().deleteAll()
                        db.transactionDao().insertAll(transactions)

                        Toast.makeText(this, "Data restored successfully!", Toast.LENGTH_SHORT).show()
                    } catch (decryptException: Exception) {
                        Log.e("BackupRestore", "Decryption error: ${decryptException.javaClass.simpleName} - ${decryptException.message}")
                        decryptException.printStackTrace()

                        // Provide more specific error messages
                        val errorMsg = when {
                            decryptException.message?.contains("AEADBadTagException") == true ->
                                "Wrong password or corrupted backup"
                            decryptException.message?.contains("IllegalStateException") == true ->
                                "Wrong password or corrupted backup"
                            decryptException.javaClass.simpleName == "AEADBadTagException" ->
                                "Wrong password or corrupted backup"
                            else -> decryptException.message ?: "Unknown error"
                        }
                        Toast.makeText(this, "Decryption failed: $errorMsg", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Decryption failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setBackgroundColor(android.graphics.Color.WHITE)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(android.graphics.Color.parseColor("#212121"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setBackgroundColor(android.graphics.Color.WHITE)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(android.graphics.Color.parseColor("#212121"))

            // Position buttons on either side
            val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)

            positiveButton?.layoutParams = (positiveButton?.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                weight = 1f
                marginStart = 24.dpToPx()
            }

            negativeButton?.layoutParams = (negativeButton?.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                weight = 1f
                marginEnd = 24.dpToPx()
            }
        }

        dialog.show()
    }
}
package com.venkatbhoogarbh.CipherTrack

import android.content.ContentValues
import android.net.Uri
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

class BackupRestoreActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase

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

        AlertDialog.Builder(this)
            .setTitle("Encrypt your Backup")
            .setMessage("⚠\uFE0FWarning: Secure your backup with a strong password (8+ characters, including symbols and numbers). For your privacy, there is no way to recover your data if the password is forgotten.")
            .setView(passwordInput)
            .setPositiveButton("Encrypt") { _, _ ->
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
                            stream.write(encryptedData.toByteArray())
                        }
                        Toast.makeText(this, "Encrypted backup saved to Downloads!", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Encryption failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { restoreData(it) }
    }

    private fun restoreData(uri: Uri) {
        // Show password dialog for decryption
        val passwordInput = EditText(this)
        passwordInput.hint = "Type password"
        passwordInput.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD

        AlertDialog.Builder(this)
            .setTitle("Decrypt and Restore Backup?")
            .setMessage("This will overwrite all existing data. Continue?")
            .setView(passwordInput)
            .setPositiveButton("Yes") { _, _ ->
                val password = passwordInput.text.toString()
                if (password.isEmpty()) {
                    Toast.makeText(this, "Password cannot be empty", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                try {
                    // Read the encrypted data from file
                    val encryptedData = contentResolver.openInputStream(uri)?.use { inputStream ->
                        inputStream.bufferedReader().readText()
                    }

                    if (encryptedData == null) {
                        Toast.makeText(this, "Failed to read file", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }

                    // Decrypt the data
                    val json = EncryptionUtil.decrypt(encryptedData, password)

                    val type = object : TypeToken<List<Transaction>>() {}.type
                    val transactions: List<Transaction> = Gson().fromJson(json, type)

                    db.transactionDao().deleteAll()
                    db.transactionDao().insertAll(transactions)

                    Toast.makeText(this, "Data restored successfully!", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Decryption failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
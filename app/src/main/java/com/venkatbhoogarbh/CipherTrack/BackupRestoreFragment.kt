package com.venkatbhoogarbh.CipherTrack

import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupRestoreFragment : Fragment() {

    private lateinit var db: AppDatabase

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_backup_restore, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        db = AppDatabase.getInstance(requireContext())
        val manager = BackupReminderManager.getInstance(requireContext())

        view.findViewById<View>(R.id.btnBack).setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        view.findViewById<View>(R.id.cardBackup).setOnClickListener {
            backupData(manager)
        }

        view.findViewById<View>(R.id.cardRestore).setOnClickListener {
            pickFile.launch("*/*")
        }

        // Interval Slider logic
        val intervalSlider = view.findViewById<Slider>(R.id.intervalSlider)
        val intervalLabel = view.findViewById<TextView>(R.id.tvIntervalLabel)
        
        val currentInterval = manager.getBackupIntervalDays()
        intervalSlider.value = currentInterval.toFloat()
        intervalLabel.text = "Remind me every $currentInterval days"
        
        intervalSlider.addOnChangeListener { _, value, _ ->
            val days = value.toInt()
            manager.setBackupIntervalDays(days)
            intervalLabel.text = "Remind me every $days days"
        }
    }

    private fun backupData(manager: BackupReminderManager) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_password_input, null)
        val passwordInputLayout = dialogView.findViewById<TextInputLayout>(R.id.passwordInputLayout)
        val passwordInput = dialogView.findViewById<TextInputEditText>(R.id.passwordInput)

        passwordInput.doAfterTextChanged { passwordInputLayout.error = null }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Encrypt your Backup")
            .setMessage("⚠\uFE0FWarning: Secure your backup with a strong password (6+ characters). Must include A-Z, a-z, 0-9, and a symbol (!\"#$%&'...). For your privacy, there is no way to recover your data if the password is forgotten.")
            .setView(dialogView)
            .setPositiveButton("Encrypt", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveButton.setOnClickListener {
                val password = passwordInput.text.toString()
                val error = validatePassword(password)
                if (error != null) {
                    passwordInputLayout.error = error
                    return@setOnClickListener
                }

                lifecycleScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            AppDatabase.closeDatabase()
                        }

                        val sdf = SimpleDateFormat("dd.MM.yyyy_HH.mm", Locale.getDefault())
                        val formattedDate = sdf.format(Date())
                        val fileName = "CipherTrack_Backup_$formattedDate.db.enc"
                        val contentValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }

                        val uri = requireContext().contentResolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
                        uri?.let {
                            DatabaseBackupUtil.exportDatabase(requireContext(), password, it)
                        }

                        manager.onBackupSuccess()
                        Toast.makeText(requireContext(), "Encrypted backup saved to Downloads!", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    } catch (e: Exception) {
                        Log.e("BackupRestore", "Backup error: ${e.javaClass.simpleName} - ${e.message}", e)
                        Toast.makeText(requireContext(), "Backup failed: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        dialog.show()
    }

    private fun validatePassword(password: String): String? {
        if (password.length < 6) return "Password must be at least 6 characters"
        if (!password.any { it.isUpperCase() }) return "Must have at least one uppercase letter (A-Z)"
        if (!password.any { it.isLowerCase() }) return "Must have at least one lowercase letter (a-z)"
        if (!password.any { it.isDigit() }) return "Must have at least one digit (0-9)"

        val symbols = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"
        if (!password.any { symbols.contains(it) }) return "Must have at least one symbol"

        return null // Valid
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { restoreData(it) }
    }

    private fun restoreData(uri: Uri) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_password_input, null)
        val passwordInputLayout = dialogView.findViewById<TextInputLayout>(R.id.passwordInputLayout)
        val passwordInput = dialogView.findViewById<TextInputEditText>(R.id.passwordInput)

        passwordInput.doAfterTextChanged { passwordInputLayout.error = null }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Decrypt and Restore Backup?")
            .setMessage("This will overwrite all existing data. Continue?")
            .setView(dialogView)
            .setPositiveButton("Yes", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveButton.setOnClickListener {
                val password = passwordInput.text.toString()
                if (password.isEmpty()) {
                    passwordInputLayout.error = "Password cannot be empty"
                    return@setOnClickListener
                }

                lifecycleScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            AppDatabase.closeDatabase()
                        }

                        DatabaseBackupUtil.importDatabase(requireContext(), password, uri)
                        Toast.makeText(requireContext(), "✅ Data restored successfully! Please restart the app.", Toast.LENGTH_LONG).show()
                        dialog.dismiss()
                    } catch (e: Exception) {
                        Log.e("BackupRestore", "Restore error: ${e.message}", e)
                        Toast.makeText(requireContext(), "Failed to restore: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        dialog.show()
    }
}
package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import com.google.android.material.switchmaterial.SwitchMaterial
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment

class SettingsFragment : Fragment() {

    private lateinit var sharedPreferences: SharedPreferences

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sharedPreferences = requireContext().getSharedPreferences("CipherTrackPrefs", Context.MODE_PRIVATE)

        // Dark Mode Switch
        val darkModeSwitch = view.findViewById<SwitchMaterial>(R.id.darkModeSwitch)
        val isDarkMode = sharedPreferences.getBoolean("dark_mode", false)
        darkModeSwitch.isChecked = isDarkMode

        darkModeSwitch.setOnCheckedChangeListener { _, isChecked ->
            sharedPreferences.edit().putBoolean("dark_mode", isChecked).apply()
            if (isChecked) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            } else {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
            // Recreate activity to apply theme changes
            requireActivity().recreate()
        }

        // Backup and Restore
        view.findViewById<LinearLayout>(R.id.settingBackup).setOnClickListener {
            startActivity(Intent(requireContext(), BackupRestoreActivity::class.java))
        }

        // Statistics

        // About
        view.findViewById<LinearLayout>(R.id.settingAbout).setOnClickListener {
            showAboutDialog()
        }

        // Support Development
        view.findViewById<LinearLayout>(R.id.settingDonate).setOnClickListener {
            showComingSoon("Support Development")
        }

        // Clear All Data
        view.findViewById<LinearLayout>(R.id.settingClear).setOnClickListener {
            showClearDataDialog()
        }
    }

    private fun showAboutDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("About CipherTrack")
            .setMessage("CipherTrack v1.0\n\nPersonal Finance Manager\n\nSimple, private, and easy to use.\n\nNo cloud sync. Your data stays with you.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showComingSoon(feature: String) {
        AlertDialog.Builder(requireContext())
            .setTitle("Coming Soon")
            .setMessage("$feature is coming soon!")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showClearDataDialog() {
        val editText = EditText(requireContext())
        editText.hint = "Type CONFIRM DELETE to proceed"
        editText.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_DONE ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                true // Consume the Enter key
            } else {
                false
            }
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Clear All Data")
            .setMessage("⚠️ This will delete ALL transactions. This cannot be undone!\n\nType 'CONFIRM DELETE' below to confirm.")
            .setView(editText)
            .setPositiveButton("Clear", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.show()

        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        positiveButton.isEnabled = false

        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                positiveButton.isEnabled = s.toString() == "CONFIRM DELETE"
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        positiveButton.setOnClickListener {
            val db = AppDatabase.getInstance(requireContext())
            db.transactionDao().deleteAll()
            Toast.makeText(requireContext(), "All data cleared", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }
    }
}

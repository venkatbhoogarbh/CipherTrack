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
import android.widget.LinearLayout
import com.google.android.material.materialswitch.MaterialSwitch
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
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

        // Update Backup Badge
        val manager = BackupReminderManager.getInstance(requireContext())
        view.findViewById<View>(R.id.badgeBackup).visibility = if (manager.isBackupOverdue()) View.VISIBLE else View.GONE

        // Dark Mode Switch
        val darkModeSwitch = view.findViewById<MaterialSwitch>(R.id.darkModeSwitch)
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

        // Security
        view.findViewById<LinearLayout>(R.id.settingSecurity).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, SecurityFragment())
                .addToBackStack(null)
                .commit()
        }

        // Backup and Restore
        view.findViewById<LinearLayout>(R.id.settingBackup).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, BackupRestoreFragment())
                .addToBackStack(null)
                .commit()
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
        val context = requireContext()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding / 4, padding, 0)
        }

        val inputLayout = com.google.android.material.textfield.TextInputLayout(
            context, null, com.google.android.material.R.attr.textInputOutlinedStyle
        ).apply {
            hint = "Type CONFIRM DELETE"
            isErrorEnabled = true
            boxBackgroundMode = com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxCornerRadii(
                12f * resources.displayMetrics.density,
                12f * resources.displayMetrics.density,
                12f * resources.displayMetrics.density,
                12f * resources.displayMetrics.density
            )
        }

        val editText = com.google.android.material.textfield.TextInputEditText(inputLayout.context).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(android.text.InputFilter.LengthFilter(20))
            setOnEditorActionListener { _, actionId, event ->
                actionId == EditorInfo.IME_ACTION_DONE ||
                        (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            }
        }

        inputLayout.addView(editText)
        container.addView(inputLayout)

        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
            .setTitle("Clear All Data")
            .setMessage("⚠️ This will delete ALL transactions. This cannot be undone!\n\nType 'CONFIRM DELETE' below to confirm.\n")
            .setView(container)
            .setPositiveButton("Clear", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.show()

        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        positiveButton.isEnabled = true
        positiveButton.setTextColor(ContextCompat.getColor(context, android.R.color.holo_red_dark))

        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                inputLayout.error = null // Clear errors as user types
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        positiveButton.setOnClickListener {
            val input = editText.text.toString()
            val target = "CONFIRM DELETE"
            
            if (input.isEmpty()) {
                inputLayout.error = "Input cannot be empty"
            } else if (input != target) {
                inputLayout.error = "Incorrect text. Must match '$target'"
            } else {
                val db = AppDatabase.getInstance(requireContext())
                db.transactionDao().deleteAll()
                db.budgetGoalDao().deleteAll()
                Toast.makeText(requireContext(), "All data cleared", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
    }
}

package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment

class MainActivity : AppCompatActivity() {

    private lateinit var navHome: LinearLayout
    private lateinit var navReports: LinearLayout
    private lateinit var navAI: LinearLayout
    private lateinit var navSettings: LinearLayout
    private lateinit var customBottomNav: LinearLayout
    private lateinit var mainHeader: View
    private lateinit var btnSwapEngine: View
    private lateinit var sharedPreferences: SharedPreferences
    private var selectedNavId: Int = R.id.navHome

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("CipherTrackPrefs", MODE_PRIVATE)
        val isDarkMode = prefs.getBoolean("dark_mode", false)
        AppCompatDelegate.setDefaultNightMode(
            if (isDarkMode) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )
        sharedPreferences = getSharedPreferences("CipherTrackPrefs", MODE_PRIVATE)
        super.onCreate(savedInstanceState) // super MUST be before enableEdgeToEdge
        enableEdgeToEdge()                 // enableEdgeToEdge AFTER super
        setContentView(R.layout.activity_main)

        
        navHome = findViewById(R.id.navHome)
        navReports = findViewById(R.id.navReports)
        navAI = findViewById(R.id.navAI)
        navSettings = findViewById(R.id.navSettings)
        customBottomNav = findViewById(R.id.customBottomNav)
        mainHeader = findViewById(R.id.mainHeader)
        btnSwapEngine = mainHeader.findViewById(R.id.btnSwapEngine)
        
        setupBottomNavigation()
        setupWindowInsets()
        checkBackupStatus()

        // Restore selected state if available
        if (savedInstanceState != null) {
            selectedNavId = savedInstanceState.getInt("SELECTED_NAV_ID", R.id.navHome)
            val selectedNav = findViewById<LinearLayout>(selectedNavId)
            if (selectedNav != null) {
                selectNavItem(selectedNav)
            }
        } else {
            // Load HomeFragment by default
            val forcePinChange = intent.getBooleanExtra("FORCE_PIN_CHANGE", false)
            if (forcePinChange) {
                loadFragment(ChangePinFragment())
            } else {
                loadFragment(HomeFragment())
                selectNavItem(navHome)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("SELECTED_NAV_ID", selectedNavId)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val forcePinChange = intent.getBooleanExtra("FORCE_PIN_CHANGE", false)
        if (forcePinChange) {
            loadFragment(ChangePinFragment())
        }
    }

    private fun setupWindowInsets() {
        val rootLayout = findViewById<View>(R.id.mainRoot)

        if (rootLayout != null) {
            ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

                v.updatePadding(top = systemBars.top)

                customBottomNav.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                    bottomMargin = systemBars.bottom
                }
                insets
            }
        }
    }


    private fun setupBottomNavigation() {
        navHome.setOnClickListener {
            loadFragment(HomeFragment())
            selectNavItem(navHome)
        }

        navReports.setOnClickListener {
            loadFragment(ReportsFragment())
            selectNavItem(navReports)
        }

        navAI.setOnClickListener {
            // AIHelperFragment now handles internal routing logic (SDK version, model file check)
            loadFragment(AIHelperFragment())
            selectNavItem(navAI)
        }

        navSettings.setOnClickListener {
            loadFragment(SettingsFragment())
            selectNavItem(navSettings)
        }
    }

    private fun selectNavItem(selectedNav: LinearLayout) {
        selectedNavId = selectedNav.id
        // Reset all navigation items to unselected color
        resetNavItems()
        
        // Apply highlight background to the selected container
        selectedNav.setBackgroundResource(R.drawable.nav_item_highlight)
        
        // Set selected item to selected color
        val iconId = when (selectedNav.id) {
            R.id.navHome -> R.id.navHomeIcon
            R.id.navReports -> R.id.navReportsIcon
            R.id.navAI -> R.id.navAIIcon
            R.id.navSettings -> R.id.navSettingsIcon
            else -> return
        }
        
        val labelId = when (selectedNav.id) {
            R.id.navHome -> R.id.navHomeLabel
            R.id.navReports -> R.id.navReportsLabel
            R.id.navAI -> R.id.navAILabel
            R.id.navSettings -> R.id.navSettingsLabel
            else -> return
        }
        
        val iconView = findViewById<ImageView>(iconId)
        val labelView = findViewById<TextView>(labelId)
        
        // Set selected color (teal)
        val selectedColor = ContextCompat.getColor(this, R.color.transaction_text_primary)
        iconView.setColorFilter(selectedColor)
        labelView.setTextColor(selectedColor)
    }

    private fun resetNavItems() {
        // Clear backgrounds
        navHome.background = null
        navReports.background = null
        navAI.background = null
        navSettings.background = null

        // Reset all icons and labels to unselected color (gray)
        val unselectedColor = ContextCompat.getColor(this, android.R.color.darker_gray)
        
        val icons = listOf(R.id.navHomeIcon, R.id.navReportsIcon, R.id.navAIIcon, R.id.navSettingsIcon)
        val labels = listOf(R.id.navHomeLabel, R.id.navReportsLabel, R.id.navAILabel, R.id.navSettingsLabel)
        
        icons.forEach { id ->
            findViewById<ImageView>(id)?.setColorFilter(unselectedColor)
        }
        
        labels.forEach { id ->
            findViewById<TextView>(id)?.setTextColor(unselectedColor)
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
            
        // Toggle header visibility based on fragment
        if (fragment is AIHelperFragment || fragment is AdvancedAiChatFragment || fragment is CommandConsoleFragment) {
            mainHeader.visibility = View.VISIBLE
        } else {
            mainHeader.visibility = View.GONE
        }
    }

    fun setSwapButtonVisible(visible: Boolean) {
        btnSwapEngine.visibility = if (visible) View.VISIBLE else View.GONE
    }

    fun setOnSwapClickListener(listener: View.OnClickListener) {
        btnSwapEngine.setOnClickListener(listener)
    }

    private fun showAndroidVersionWarning() {
        val releaseVersion = Build.VERSION.RELEASE
        val message = "AI Analysis is optimized for Android 15+. Your current device (Android $releaseVersion) supports core CipherTrack features, but advanced insights are disabled to ensure app stability."
        
        AlertDialog.Builder(this)
            .setTitle("AI Analysis Not Available")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun checkBackupStatus() {
        val manager = BackupReminderManager.getInstance(this)
        val badge = findViewById<View>(R.id.badgeSettings)
        
        if (manager.isBackupOverdue()) {
            badge.visibility = View.VISIBLE
            if (manager.shouldShowReminderPopup()) {
                showBackupReminderPopup(manager)
            }
        } else {
            badge.visibility = View.GONE
        }
    }

    private fun showBackupReminderPopup(manager: BackupReminderManager) {
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Backup Reminder")
            .setMessage("It's been a while since your last backup. Please backup your data to keep it safe.")
            .setPositiveButton("Back up now") { _, _ ->
                // Navigate to Settings then Backup
                loadFragment(SettingsFragment())
                selectNavItem(navSettings)
                
                supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, BackupRestoreFragment())
                    .addToBackStack(null)
                    .commit()
            }
            .setNegativeButton("Remind Me Later", null)
            .create()

        dialog.setOnShowListener {
            val snoozeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
            snoozeButton.setOnClickListener {
                showSnoozeOptions(manager, dialog)
            }
        }

        dialog.show()
    }

    private fun showSnoozeOptions(manager: BackupReminderManager, parentDialog: AlertDialog) {
        val options = arrayOf("30 Minutes", "1 Hour", "2 Hours", "Don't remind me again for this session")
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Remind me in...")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> manager.snooze(30)
                    1 -> manager.snooze(60)
                    2 -> manager.snooze(120)
                    3 -> manager.dismissForSession()
                }
                parentDialog.dismiss()
            }
            .show()
    }
}
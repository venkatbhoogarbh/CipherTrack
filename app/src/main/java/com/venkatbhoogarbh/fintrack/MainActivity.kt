package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment

class MainActivity : AppCompatActivity() {

    private lateinit var navHome: LinearLayout
    private lateinit var navReports: LinearLayout
    private lateinit var navAI: LinearLayout
    private lateinit var navSettings: LinearLayout
    private lateinit var customBottomNav: LinearLayout
    private lateinit var sharedPreferences: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        sharedPreferences = getSharedPreferences("CipherTrackPrefs", Context.MODE_PRIVATE)
        
        // Apply dark mode preference
        val isDarkMode = sharedPreferences.getBoolean("dark_mode", false)
        if (isDarkMode) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        }
        
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        navHome = findViewById(R.id.navHome)
        navReports = findViewById(R.id.navReports)
        navAI = findViewById(R.id.navAI)
        navSettings = findViewById(R.id.navSettings)
        customBottomNav = findViewById(R.id.customBottomNav)
        
        setupBottomNavigation()
        setupWindowInsets()

        // Load HomeFragment by default
        if (savedInstanceState == null) {
            loadFragment(HomeFragment())
            selectNavItem(navHome)
        }
    }

    private fun setupWindowInsets() {
        customBottomNav.setOnApplyWindowInsetsListener { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = systemBars.bottom
            }
            insets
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                loadFragment(ComingSoonFragment())
                selectNavItem(navAI)
            } else {
                showAndroidVersionWarning()
            }
        }

        navSettings.setOnClickListener {
            loadFragment(SettingsFragment())
            selectNavItem(navSettings)
        }
    }

    private fun selectNavItem(selectedNav: LinearLayout) {
        // Reset all navigation items to unselected color
        resetNavItems()
        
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
    }

    private fun showAndroidVersionWarning() {
        val releaseVersion = Build.VERSION.RELEASE
        val message = "AI Analysis is optimized for Android 14+. Your current device (Android $releaseVersion) supports core CipherTrack features, but advanced insights are disabled to ensure app stability."
        
        AlertDialog.Builder(this)
            .setTitle("AI Analysis Not Available")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
}
package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import java.io.File

/**
 * A Router fragment that decides which AI-related screen to show.
 * It replaces itself immediately with the appropriate Fragment.
 */
class AIHelperFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        // Simple placeholder while routing
        return View(context)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // New Compatibility Logic:
        // Android 12- -> Kotlin only
        // Android 13+ & <5GB RAM -> Kotlin only
        // Android 13+ & 5GB+ RAM -> AI + Kotlin
        if (!DeviceCompatibilityUtil.isAiSupported(requireContext())) {
            navigateTo(CommandConsoleFragment())
            return
        }

        // Case 2: AI Supported -> Check Preference
        val prefs = requireContext().getSharedPreferences("CipherTrackAI", Context.MODE_PRIVATE)
        val choice = prefs.getString("engine_choice", "NONE") ?: "NONE"
        
        val fragmentToLoad = when (choice) {
            "AI" -> {
                if (isModelDownloaded()) AdvancedAiChatFragment()
                else AiSelectionFragment()
            }
            "STANDARD" -> CommandConsoleFragment()
            else -> AiSelectionFragment()
        }

        navigateTo(fragmentToLoad)
    }

    private fun navigateTo(fragment: Fragment) {
        if (!isAdded || isStateSaved) return
        
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commitAllowingStateLoss()
    }

    private fun isModelDownloaded(): Boolean {
        val file = File(requireContext().filesDir, "gemma3-1B-it-int4.task")
        return file.exists() && file.length() > 100 * 1024 * 1024
    }
}

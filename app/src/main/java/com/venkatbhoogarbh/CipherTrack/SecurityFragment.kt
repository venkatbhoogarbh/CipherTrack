package com.venkatbhoogarbh.CipherTrack

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.fragment.app.Fragment
import com.google.android.material.materialswitch.MaterialSwitch

class SecurityFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_security, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Back Button
        view.findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // Randomize Keyboard Switch
        val randomSwitch = view.findViewById<MaterialSwitch>(R.id.randomizeKeyboardSwitch)
        
        // Load initial state from pre-initialized SecureStorage (Instant!)
        randomSwitch.isChecked = SecureStorage.getUseRandomKeyboard()

        randomSwitch.setOnCheckedChangeListener { _, isChecked ->
            SecureStorage.setUseRandomKeyboard(isChecked)
        }

        // Change PIN
        view.findViewById<View>(R.id.settingChangePin).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, ChangePinFragment())
                .addToBackStack(null)
                .commit()
        }

        // Download Recovery Key
        view.findViewById<View>(R.id.settingDownloadRecoveryKey).setOnClickListener {
            val recoveryKey = SecureStorage.getRecoveryKey()
            if (recoveryKey != null) {
                SecurityUtils.saveKeyToFile(requireContext(), recoveryKey)
            } else {
                android.widget.Toast.makeText(requireContext(), "Recovery key not found", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}

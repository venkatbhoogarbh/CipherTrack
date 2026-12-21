package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest

class CommandConsoleFragment : Fragment() {

    private val viewModel: AIViewModel by activityViewModels()
    private lateinit var adapter: ChatAdapter
    private lateinit var rvChat: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: ImageButton

    // Download UI components (reusing or adding to layout)
    private var downloadGroup: View? = null
    private var progressBar: ProgressBar? = null
    private var tvDownloadStatus: TextView? = null

    private val modelFilename = "gemma3-1B-it-int4.task"
    private val modelUrl = "https://huggingface.co/venk1966/gemma3-1b-finance/resolve/main/gemma3-1B-it-int4.task?download=true"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_command_console, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvChat = view.findViewById(R.id.rvChat)
        etInput = view.findViewById(R.id.etInput)
        btnSend = view.findViewById(R.id.btnSend)

        adapter = ChatAdapter(viewModel.kotlinMessages)
        rvChat.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        rvChat.adapter = adapter

        // Set swap button visibility and listener
        (requireActivity() as? MainActivity)?.let { main ->
            val isAiSupported = DeviceCompatibilityUtil.isAiSupported(requireContext())
            main.setSwapButtonVisible(isAiSupported)

            if (isAiSupported) {
                main.setOnSwapClickListener {
                    if (!isAdded || isStateSaved) return@setOnSwapClickListener

                    if (isModelDownloaded()) {
                        // Case 1: Model is downloaded -> Direct Swap
                        swapToAiChat()
                    } else {
                        // Case 2: Model is not downloaded -> Show Popup with confirmation
                        showDownloadConfirmationDialog()
                    }
                }
            }
        }

        viewModel.addInitialInstruction()

        btnSend.setOnClickListener {
            val text = etInput.text.toString().trim()
            if (text.isNotBlank()) {
                // Route to processCommand for both \commands and numeric choices
                viewModel.processCommand(text)
                etInput.setText("")
                // Scrolling and update is handled by the Flow observer below
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Observe chat list changes
                snapshotFlow { viewModel.kotlinMessages.size } // or kotlinMessages.size
                    .collectLatest {
                        adapter.notifyDataSetChanged()
                        if (it > 0) rvChat.scrollToPosition(it - 1)
                    }
            }
        }
    }

    private fun showDownloadConfirmationDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Download AI Model?")
            .setMessage("The Advanced AI Core requires a one-time download of approximately 600 MB. Swap now and download?")
            .setPositiveButton("Download & Swap") { _, _ ->
                if (!isAdded || isStateSaved) return@setPositiveButton

                val selectionFragment = AiSelectionFragment().apply {
                    arguments = Bundle().apply {
                        putBoolean("AUTO_DOWNLOAD", true)
                    }
                }
                parentFragmentManager.beginTransaction()
                    .setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left)
                    .replace(R.id.fragmentContainer, selectionFragment)
                    .commitAllowingStateLoss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun swapToAiChat() {
        if (!isAdded || isStateSaved) return

        requireContext().getSharedPreferences("CipherTrackAI", Context.MODE_PRIVATE)
            .edit().putString("engine_choice", "AI").apply()

        parentFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left)
            .replace(R.id.fragmentContainer, AdvancedAiChatFragment())
            .commitAllowingStateLoss()
    }

    private fun isModelDownloaded(): Boolean {
        val file = File(requireContext().filesDir, modelFilename)
        return file.exists() && file.length() > 100 * 1024 * 1024
    }
}

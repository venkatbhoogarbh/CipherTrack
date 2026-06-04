package com.venkatbhoogarbh.CipherTrack

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File

class AIHelperFragment : Fragment() {

    private val viewModel: AIViewModel by activityViewModels()
    private val modelFileName = "gemma-2b-it-gpu-int4.bin"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_ai_helper, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Rule 1: SDK < 35 -> Always Command Console
        if (Build.VERSION.SDK_INT < 35) {
            navigateToCommandConsole()
            return
        }

        val modelFile = File(requireContext().getExternalFilesDir(null), modelFileName)
        
        // Rule 2: If model exists -> Advanced AI
        if (modelFile.exists()) {
            navigateToAdvancedAi()
            return
        }

        // Rule 3: Gateway UI
        val btnDownload = view.findViewById<Button>(R.id.btnDownloadAi)
        val btnConsole = view.findViewById<Button>(R.id.btnCommandConsole)
        val progressBar = view.findViewById<ProgressBar>(R.id.downloadProgress)
        val statusText = view.findViewById<TextView>(R.id.downloadStatus)

        btnDownload.setOnClickListener {
            val url = "https://huggingface.co/google/gemma-2b-it-gpu-int4/resolve/main/gemma-2b-it-gpu-int4.bin" // Example placeholder
            viewModel.downloadModel(url)
        }

        btnConsole.setOnClickListener {
            navigateToCommandConsole()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.isDownloading.collectLatest { isDownloading ->
                        btnDownload.isEnabled = !isDownloading
                        progressBar.visibility = if (isDownloading) View.VISIBLE else View.GONE
                        statusText.visibility = if (isDownloading) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    viewModel.downloadProgress.collectLatest { progress ->
                        progressBar.progress = progress
                        statusText.text = "Downloading: $progress%"
                        if (progress == 100) {
                            navigateToAdvancedAi()
                        }
                    }
                }
            }
        }
    }

    private fun navigateToCommandConsole() {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, CommandConsoleFragment())
            .commit()
    }

    private fun navigateToAdvancedAi() {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, AdvancedAiChatFragment())
            .commit()
    }
}

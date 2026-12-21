package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class AiSelectionFragment : Fragment() {

    private val viewModel: AIViewModel by activityViewModels()
    private lateinit var prefs: SharedPreferences
    private val prefName = "CipherTrackAI"
    private val keyEngine = "engine_choice"
    private val engineAi = "AI"
    private val engineStandard = "STANDARD"
    private val modelFilename = "gemma3-1B-it-int4.task"
    private val modelUrl = "https://huggingface.co/venk1966/gemma3-1b-finance/resolve/main/gemma3-1B-it-int4.task?download=true"

    private lateinit var btnStandard: Button
    private lateinit var btnAdvanced: Button
    private lateinit var downloadGroup: View
    private lateinit var progressBar: ProgressBar
    private lateinit var tvDownloadStatus: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_ai_selection, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = requireContext().getSharedPreferences(prefName, Context.MODE_PRIVATE)

        btnStandard = view.findViewById(R.id.btnStandard)
        btnAdvanced = view.findViewById(R.id.btnAdvanced)
        downloadGroup = view.findViewById(R.id.downloadGroup)
        progressBar = view.findViewById(R.id.downloadProgress)
        tvDownloadStatus = view.findViewById(R.id.tvDownloadStatus)

        // Check if we were sent here specifically to download (e.g. from Swap button)
        val shouldAutoDownload = arguments?.getBoolean("AUTO_DOWNLOAD", false) ?: false
        if (shouldAutoDownload) {
            startDownload()
        }

        btnStandard.setOnClickListener {
            saveChoice(engineStandard)
            navigateToFragment(CommandConsoleFragment())
        }

        btnAdvanced.setOnClickListener {
            if (!DeviceCompatibilityUtil.isAiSupported(requireContext())) {
                Toast.makeText(context, "Device does not meet requirements for AI", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showDownloadConfirmation()
        }

        if (!DeviceCompatibilityUtil.isAiSupported(requireContext())) {
            btnAdvanced.isEnabled = false
            btnAdvanced.alpha = 0.5f
            btnAdvanced.text = "Advanced AI (Req: Android 13+ & 5GB RAM)"
        }
        
        // Hide swap button on selection screen
        (requireActivity() as? MainActivity)?.setSwapButtonVisible(false)
    }

    private fun showDownloadConfirmation() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Download AI Model?")
            .setMessage("The Advanced AI Core requires a ~600 MB download. Wi-Fi is recommended.")
            .setPositiveButton("Download") { _, _ -> startDownload() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun startDownload() {
        btnStandard.visibility = View.GONE
        btnAdvanced.visibility = View.GONE
        downloadGroup.visibility = View.VISIBLE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val url = URL(modelUrl)
                val connection = url.openConnection() as HttpURLConnection
                connection.connect()

                if (connection.responseCode != HttpURLConnection.HTTP_OK) throw Exception("HTTP ${connection.responseCode}")

                val fileLength = connection.contentLength
                val input: InputStream = connection.inputStream
                // Change this line:
                val file = File(requireContext().filesDir, modelFilename)
                val output = FileOutputStream(file)

                val data = ByteArray(4096)
                var total: Long = 0
                var count: Int
                while (input.read(data).also { count = it } != -1) {
                    total += count.toLong()
                    if (fileLength > 0) {
                        val progress = (total * 100 / fileLength).toInt()
                        withContext(Dispatchers.Main) {
                            progressBar.progress = progress
                            tvDownloadStatus.text = "Downloading: $progress%"
                        }
                    }
                    output.write(data, 0, count)
                }
                output.close(); input.close()

                withContext(Dispatchers.Main) {
                    saveChoice(engineAi)
                    navigateToFragment(AdvancedAiChatFragment())
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                    btnStandard.visibility = View.VISIBLE
                    btnAdvanced.visibility = View.VISIBLE
                    downloadGroup.visibility = View.GONE
                }
            }
        }
    }

    private fun saveChoice(engine: String) {
        prefs.edit().putString(keyEngine, engine).apply()
    }

    private fun navigateToFragment(fragment: Fragment) {
        parentFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}

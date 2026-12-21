package com.venkatbhoogarbh.CipherTrack

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.runtime.snapshotFlow
class AdvancedAiChatFragment : Fragment() {

    private val viewModel: AIViewModel by activityViewModels()
    private lateinit var adapter: ChatAdapter
    private lateinit var rvChat: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: ImageButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_advanced_ai, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvChat = view.findViewById(R.id.rvChat)
        etInput = view.findViewById(R.id.etInput)
        btnSend = view.findViewById(R.id.btnSend)

        adapter = ChatAdapter(viewModel.aiMessages)
        rvChat.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        rvChat.adapter = adapter

        // Set swap button visibility and listener
        (requireActivity() as? MainActivity)?.let { main ->
            main.setSwapButtonVisible(true)
            main.setOnSwapClickListener {
                if (!isAdded || isStateSaved) return@setOnSwapClickListener
                
                requireContext().getSharedPreferences("CipherTrackAI", Context.MODE_PRIVATE)
                    .edit().putString("engine_choice", "STANDARD").apply()
                
                parentFragmentManager.beginTransaction()
                    .setCustomAnimations(R.anim.slide_in_left, R.anim.slide_out_right)
                    .replace(R.id.fragmentContainer, CommandConsoleFragment())
                    .commitAllowingStateLoss()
            }
        }

        val modelFile = File(requireContext().filesDir, "gemma3-1B-it-int4.task")
        viewModel.initAdvancedAi(modelFile.absolutePath)

        btnSend.setOnClickListener {
            val text = etInput.text.toString()
            if (text.isNotBlank()) {
                viewModel.generateAiResponse(text)
                etInput.setText("")
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Observe chat list changes
                snapshotFlow { viewModel.aiMessages.size } // or kotlinMessages.size
                    .collectLatest {
                        adapter.notifyDataSetChanged()
                        if (it > 0) rvChat.scrollToPosition(it - 1)
                    }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.isGenerating.collectLatest { isGenerating ->
                    btnSend.isEnabled = !isGenerating
                    etInput.isEnabled = !isGenerating
                    if (!isGenerating && viewModel.aiMessages.isNotEmpty()) {
                        adapter.notifyDataSetChanged()
                        rvChat.smoothScrollToPosition(viewModel.aiMessages.size - 1)
                    }
                }
            }
        }
    }
}

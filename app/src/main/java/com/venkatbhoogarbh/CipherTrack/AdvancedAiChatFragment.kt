package com.venkatbhoogarbh.CipherTrack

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

        adapter = ChatAdapter(viewModel.chatMessages)
        rvChat.layoutManager = LinearLayoutManager(requireContext()).apply { stackFromEnd = true }
        rvChat.adapter = adapter

        val modelFile = File(requireContext().getExternalFilesDir(null), "gemma-2b-it-gpu-int4.bin")
        viewModel.initAdvancedAi(modelFile.absolutePath)

        btnSend.setOnClickListener {
            val text = etInput.text.toString()
            if (text.isNotBlank()) {
                viewModel.generateAiResponse(text)
                etInput.setText("")
                adapter.notifyDataSetChanged()
                rvChat.scrollToPosition(viewModel.chatMessages.size - 1)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.isGenerating.collectLatest { isGenerating ->
                    btnSend.isEnabled = !isGenerating
                    etInput.isEnabled = !isGenerating
                    if (!isGenerating && viewModel.chatMessages.isNotEmpty()) {
                        adapter.notifyDataSetChanged()
                        rvChat.smoothScrollToPosition(viewModel.chatMessages.size - 1)
                    }
                }
            }
        }
    }
}

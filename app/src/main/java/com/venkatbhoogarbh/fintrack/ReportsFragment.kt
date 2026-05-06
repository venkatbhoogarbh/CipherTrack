package com.venkatbhoogarbh.CipherTrack

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment

class ReportsFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val db = AppDatabase.getInstance(requireContext())
                val transactions = db.transactionDao().getAll()
                ReportsScreen(transactions = transactions)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh data when fragment resumes
        view?.let {
            (it as ComposeView).setContent {
                val db = AppDatabase.getInstance(requireContext())
                val transactions = db.transactionDao().getAll()
                ReportsScreen(transactions = transactions)
            }
        }
    }
}

package com.venkatbhoogarbh.CipherTrack

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.LocalContext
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
                CipherTrackTheme {
                    val db = AppDatabase.getInstance(LocalContext.current)
                    val transactions = db.transactionDao().getAll()
                    ReportsScreen(transactions = transactions)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh data when fragment resumes
        view?.let {
            (it as ComposeView).setContent {
                CipherTrackTheme {
                    val db = AppDatabase.getInstance(LocalContext.current)
                    val transactions = db.transactionDao().getAll()
                    ReportsScreen(transactions = transactions)
                }
            }
        }
    }
}
